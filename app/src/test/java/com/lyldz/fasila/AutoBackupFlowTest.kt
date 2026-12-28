package com.lyldz.fasila

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.data.AutoBackup
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.SettingsStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** P0-7: otomatik yedek izin/backoff/hata durumları ve SAF kalıcı izni. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class AutoBackupFlowTest {

    private lateinit var context: Context
    private lateinit var db: FasilaDatabase
    private lateinit var store: SettingsStore
    private lateinit var repo: FasilaRepository
    private val treeUri = "content://com.lyldz.fasila.test/tree/primary%3ADocuments%2FFasila"
    private val treeUri2 = "content://com.lyldz.fasila.test/tree/primary%3ADocuments%2FYedek2"

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        for (u in listOf(treeUri, treeUri2)) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(u),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        db = Room.inMemoryDatabaseBuilder(context, FasilaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = SettingsStore(context)
        repo = FasilaRepository(db.dao(), store)
        runBlocking {
            store.resetToDefaults(keepOnboarded = false)
            store.update {
                it.copy(
                    onboarded = true,
                    protocolId = FastingProtocol.P16_8.id,
                    autoBackupEnabled = true,
                    autoBackupTreeUri = treeUri,
                    lastAutoBackupFastEndMs = 0L,
                    lastAutoBackupOkMs = 0L,
                    lastAutoBackupAttemptMs = 0L,
                    lastAutoBackupError = ""
                )
            }
        }
    }

    @After
    fun teardown() {
        runBlocking { store.resetToDefaults(keepOnboarded = false) }
        db.close()
    }

    private fun seedCompletedFast() = runBlocking {
        val now = System.currentTimeMillis()
        db.dao().upsertSession(
            SessionEntity(
                startEpochMs = now - 10 * 3_600_000L,
                endEpochMs = now - 2 * 3_600_000L,
                targetMinutes = 8 * 60,
                protocolId = FastingProtocol.P16_8.id,
                phaseType = SessionKind.FASTING.name,
                completedTarget = true
            )
        )
    }

    @Test
    fun persistTreePermissionReturnsResultAndHasPersistedPermissionSeesWriteAccess() {
        val uri = Uri.parse(treeUri)
        assertFalse(AutoBackup.hasPersistedPermission(context, uri))
        val persisted = AutoBackup.persistTreePermission(context, uri)
        try {
            assertTrue(persisted)
            assertTrue(AutoBackup.hasPersistedPermission(context, uri))
        } finally {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
    }

    @Test
    fun missingPersistedPermissionRecordsPermissionErrorAndBacksOff() = runBlocking {
        seedCompletedFast()
        val now = 1_800_000_000_000L
        val settings = store.current()
        assertFalse(AutoBackup.hasPersistedPermission(context, Uri.parse(treeUri)))

        FasilaApp.maybeAutoBackup(context, store, repo, db.dao(), settings, nowMs = now)
        var s = store.current()
        assertEquals("permission", s.lastAutoBackupError)
        assertEquals(now, s.lastAutoBackupAttemptMs)
        assertEquals(0L, s.lastAutoBackupOkMs)
        assertEquals(0L, s.lastAutoBackupFastEndMs)

        // 15 dk dolmadan tekrar deneme yok (attempt güncellenmez).
        FasilaApp.maybeAutoBackup(context, store, repo, db.dao(), store.current(), nowMs = now + 5 * 60_000L)
        s = store.current()
        assertEquals(now, s.lastAutoBackupAttemptMs)
        assertEquals("permission", s.lastAutoBackupError)

        // Klasör değişince hata/backoff temizlenir.
        store.update { it.copy(autoBackupTreeUri = treeUri2) }
        s = store.current()
        assertEquals("", s.lastAutoBackupError)
        assertEquals(0L, s.lastAutoBackupAttemptMs)
        assertEquals(treeUri2, s.autoBackupTreeUri)

        // Yeni klasörde de izin yoksa yeni deneme anı yazılır.
        val retryAt = now + 6 * 60_000L
        FasilaApp.maybeAutoBackup(context, store, repo, db.dao(), store.current(), nowMs = retryAt)
        s = store.current()
        assertEquals("permission", s.lastAutoBackupError)
        assertEquals(retryAt, s.lastAutoBackupAttemptMs)
    }

    @Test
    fun writeFailureRecordsWriteErrorAndBacksOff() = runBlocking {
        seedCompletedFast()
        val now = 1_800_000_000_000L
        val uri = Uri.parse(treeUri)
        assertTrue(AutoBackup.persistTreePermission(context, uri))
        try {
            FasilaApp.maybeAutoBackup(context, store, repo, db.dao(), store.current(), nowMs = now)
            var s = store.current()
            // SAF sağlayıcısı yok: yazma başarısız ("write").
            assertEquals("write", s.lastAutoBackupError)
            assertEquals(now, s.lastAutoBackupAttemptMs)
            assertEquals(0L, s.lastAutoBackupOkMs)
            assertEquals(0L, s.lastAutoBackupFastEndMs)

            FasilaApp.maybeAutoBackup(context, store, repo, db.dao(), store.current(), nowMs = now + 5 * 60_000L)
            s = store.current()
            assertEquals(now, s.lastAutoBackupAttemptMs)
            assertEquals("write", s.lastAutoBackupError)

            // Backoff dolunca yeniden denenir.
            val retryAt = now + 16 * 60_000L
            FasilaApp.maybeAutoBackup(context, store, repo, db.dao(), store.current(), nowMs = retryAt)
            s = store.current()
            assertEquals(retryAt, s.lastAutoBackupAttemptMs)
        } finally {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
    }
}
