package com.lyldz.fasila

import com.lyldz.fasila.data.AutoBackup
import com.lyldz.fasila.data.BackupDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class AutoBackupTest {
    private val zone = ZoneId.of("Europe/Istanbul")

    @Test
    fun backupFileNameUsesPrefixSuffixAndLocalTimestamp() {
        val ms =
            LocalDate
                .of(2026, 12, 27)
                .atTime(9, 5, 7)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        val name = AutoBackup.backupFileName(ms, zone)
        assertEquals("fasila-yedek-2026-12-27-090507.json", name)
        assertTrue(name.startsWith(AutoBackup.FILE_PREFIX))
        assertTrue(name.endsWith(AutoBackup.FILE_SUFFIX))
    }

    @Test
    fun pruneKeepsThreeNewestOwnBackupsAndIgnoresForeignFiles() {
        val docs =
            listOf(
                BackupDocument("1", "fasila-yedek-2026-12-24-100000.json", 100L),
                BackupDocument("2", "fasila-yedek-2026-12-25-100000.json", 200L),
                BackupDocument("3", "fasila-yedek-2026-12-26-100000.json", 300L),
                BackupDocument("4", "fasila-yedek-2026-12-27-100000.json", 400L),
                BackupDocument("5", "other.csv", 999L),
                BackupDocument("6", "fasila-yedek-notlar.txt", 999L),
            )
        val prune = AutoBackup.documentsToPrune(docs, keep = 3)
        assertEquals(listOf("1"), prune.map { it.documentId })
    }

    @Test
    fun pruneUsesDisplayNameAsTieBreakerForSameTimestamp() {
        val docs =
            listOf(
                BackupDocument("a", "fasila-yedek-2026-12-24-100000.json", 100L),
                BackupDocument("b", "fasila-yedek-2026-12-26-100000.json", 100L),
                BackupDocument("c", "fasila-yedek-2026-12-25-100000.json", 100L),
                BackupDocument("d", "fasila-yedek-2026-12-27-100000.json", 100L),
            )
        assertEquals(listOf("a"), AutoBackup.documentsToPrune(docs, keep = 3).map { it.documentId })
    }

    @Test
    fun pruneUsesFilenameTimestampEvenWhenLastModifiedIsZero() {
        // Bazı SAF sağlayıcıları yeni doküman için lastModified=0 döndürür; yeni yedek yine de en yeni sayılmalı.
        val docs =
            listOf(
                BackupDocument("1", "fasila-yedek-2026-12-24-100000.json", 300L),
                BackupDocument("2", "fasila-yedek-2026-12-25-100000.json", 200L),
                BackupDocument("3", "fasila-yedek-2026-12-26-100000.json", 100L),
                BackupDocument("new", "fasila-yedek-2026-12-27-100000.json", 0L),
            )
        val prune = AutoBackup.documentsToPrune(docs, keep = 3, protectedDocumentId = "new")
        assertEquals(listOf("1"), prune.map { it.documentId })
        assertFalse(prune.any { it.documentId == "new" })
    }

    @Test
    fun pruneNeverDeletesProtectedNewDocumentEvenWithOlderTimestamp() {
        // Saat geri alınmış/ileri gitmiş olabilir: yeni dokümanın adı eski görünse bile korunur.
        val docs =
            listOf(
                BackupDocument("old1", "fasila-yedek-2026-12-25-100000.json", 0L),
                BackupDocument("old2", "fasila-yedek-2026-12-26-100000.json", 0L),
                BackupDocument("old3", "fasila-yedek-2026-12-27-100000.json", 0L),
                BackupDocument("new", "fasila-yedek-2026-12-24-100000.json", 0L),
            )
        assertTrue(AutoBackup.documentsToPrune(docs, keep = 3).any { it.documentId == "new" })
        assertTrue(AutoBackup.documentsToPrune(docs, keep = 3, protectedDocumentId = "new").isEmpty())
    }

    @Test
    fun pruneUsesLastModifiedWhenNamesShareTheSameTimestamp() {
        val docs =
            listOf(
                BackupDocument("old", "fasila-yedek-2026-12-24-100000.json", 100L),
                BackupDocument("newer", "fasila-yedek-2026-12-24-100000.json", 500L),
                BackupDocument("d25", "fasila-yedek-2026-12-25-100000.json", 0L),
                BackupDocument("d26", "fasila-yedek-2026-12-26-100000.json", 0L),
            )
        assertEquals(listOf("old"), AutoBackup.documentsToPrune(docs, keep = 3).map { it.documentId })
    }

    @Test
    fun writeBackupReturnsTrueWhenPruneFailsAndStillProtectsNewDocumentId() {
        var pruneArg: String? = null
        var pruneFailureSeen = false
        var deleted = false
        val ok = AutoBackup.writeBackupWithOps(
            json = "{}",
            nowMs = 1_700_000_000_000L,
            createDocument = { name -> "doc:$name" },
            writeDocument = { _, _ -> true },
            deleteDocument = { deleted = true },
            documentIdOf = { "new-doc-id" },
            pruneDocuments = { newId ->
                pruneArg = newId
                throw IllegalStateException("prune patladı")
            },
            onPruneFailure = { pruneFailureSeen = true },
        )
        assertTrue(ok)
        assertFalse(deleted)
        assertTrue(pruneFailureSeen)
        assertEquals("new-doc-id", pruneArg)
    }

    @Test
    fun writeBackupDeletesCreatedDocumentWhenWriteFails() {
        var deletedId: String? = null
        var pruned = false
        val ok = AutoBackup.writeBackupWithOps(
            json = "{}",
            nowMs = 1_700_000_000_000L,
            createDocument = { "created" },
            writeDocument = { _, _ -> false },
            deleteDocument = { deletedId = it },
            documentIdOf = { "new-doc-id" },
            pruneDocuments = { pruned = true },
        )
        assertFalse(ok)
        assertEquals("created", deletedId)
        assertFalse(pruned)
    }

    @Test
    fun writeBackupReturnsFalseWhenCreateFails() {
        var pruned = false
        val ok = AutoBackup.writeBackupWithOps(
            json = "{}",
            nowMs = 1_700_000_000_000L,
            createDocument = { null },
            writeDocument = { _, _ -> true },
            deleteDocument = {},
            documentIdOf = { null },
            pruneDocuments = { pruned = true },
        )
        assertFalse(ok)
        assertFalse(pruned)
    }
}
