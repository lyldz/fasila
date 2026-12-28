package com.lyldz.fasila.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class BackupDocument(
    val documentId: String,
    val displayName: String,
    val lastModifiedMs: Long,
)

/** Kullanıcının SAF ile seçtiği klasöre JSON yedek yazar ve son 3 dosyayı tutar. */
object AutoBackup {
    const val FILE_PREFIX = "fasila-yedek-"
    const val FILE_SUFFIX = ".json"
    const val KEEP_COUNT = 3
    private const val MIME_JSON = "application/json"
    private val nameFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.ROOT)

    fun backupFileName(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = FILE_PREFIX + Instant.ofEpochMilli(epochMs).atZone(zoneId).format(nameFmt) + FILE_SUFFIX

    /**
     * Bizim yedek dosyalarımızdan en yeni [keep] tanesi dışında kalanlar (eskiler önce).
     *
     * Sıralama dosya adındaki `yyyy-MM-dd-HHmmss` zaman damgasına göre yapılır; `lastModified`
     * yalnızca eşit damgalarda (veya sağlayıcı 0 döndürdüğünde) yardımcıdır. [protectedDocumentId]
     * verilirse yeni oluşturulan doküman, damgası eski görünse bile asla silinmez.
     */
    fun documentsToPrune(
        docs: List<BackupDocument>,
        keep: Int = KEEP_COUNT,
        protectedDocumentId: String? = null,
    ): List<BackupDocument> {
        val ours =
            docs
                .filter {
                    it.displayName.startsWith(FILE_PREFIX) && it.displayName.endsWith(FILE_SUFFIX)
                }.sortedWith(
                    compareByDescending<BackupDocument> { backupTimestampKey(it.displayName) }
                        .thenByDescending { it.lastModifiedMs }
                        .thenByDescending { it.displayName },
                )
        return ours
            .drop(keep.coerceAtLeast(1))
            .filter { it.documentId != protectedDocumentId }
            .reversed()
    }

    /** Adın içindeki sabit genişlikli `yyyy-MM-dd-HHmmss` parçası (sözlüksel sıra = kronolojik sıra). */
    private fun backupTimestampKey(displayName: String): String =
        displayName.removePrefix(FILE_PREFIX).removeSuffix(FILE_SUFFIX).take(19)

    /**
     * SAF ağacı için kalıcı okuma+yazma izni ister. Başarısız olursa `false` döner; çağıran
     * klasörü/otomatik yedeği geçersiz saymalıdır.
     */
    fun persistTreePermission(
        context: Context,
        treeUri: Uri,
    ): Boolean =
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            true
        }.getOrDefault(false)

    /** [treeUri] için kalıcı yazma izni gerçekten mevcut mu (yeniden başlatma/başka cihaz sonrası). */
    fun hasPersistedPermission(
        context: Context,
        treeUri: Uri,
    ): Boolean =
        runCatching {
            context.contentResolver.persistedUriPermissions.any { perm ->
                perm.isWritePermission && perm.uri == treeUri
            }
        }.getOrDefault(false)

    fun writeBackup(
        context: Context,
        treeUri: String,
        json: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val tree = runCatching { Uri.parse(treeUri) }.getOrNull() ?: return false
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return false
        val resolver = context.contentResolver
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(tree, treeDocId)
        return writeBackupWithOps(
            json = json,
            nowMs = nowMs,
            createDocument = { fileName ->
                DocumentsContract.createDocument(resolver, parentDocUri, MIME_JSON, fileName)
            },
            writeDocument = { uri, content -> Backup.writeToUri(context, uri, content) },
            deleteDocument = { uri -> runCatching { DocumentsContract.deleteDocument(resolver, uri) } },
            documentIdOf = { uri ->
                runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: uri.lastPathSegment
            },
            pruneDocuments = { newDocumentId -> pruneOldBackups(context, tree, treeDocId, newDocumentId) },
            onPruneFailure = { android.util.Log.w("AutoBackup", "Eski yedekler budanamadı", it) },
        )
    }

    /**
     * [writeBackup]'ın test edilebilir çekirdeği. Yeni dokümanın kimliği budamaya korunan kimlik
     * olarak geçirilir; yazma başarısızsa oluşturulan doküman silinir; budama hatası yazımı
     * başarısız göstermez (loglanır, `true` dönülür).
     */
    internal inline fun <T> writeBackupWithOps(
        json: String,
        nowMs: Long,
        createDocument: (String) -> T?,
        writeDocument: (T, String) -> Boolean,
        deleteDocument: (T) -> Unit,
        documentIdOf: (T) -> String?,
        pruneDocuments: (String?) -> Unit,
        onPruneFailure: (Throwable) -> Unit = {},
    ): Boolean {
        val created = runCatching { createDocument(backupFileName(nowMs)) }.getOrNull() ?: return false
        val written = runCatching { writeDocument(created, json) }.getOrDefault(false)
        if (!written) {
            runCatching { deleteDocument(created) }
            return false
        }
        val newDocumentId = runCatching { documentIdOf(created) }.getOrNull()
        runCatching { pruneDocuments(newDocumentId) }.onFailure { onPruneFailure(it) }
        return true
    }

    private fun pruneOldBackups(
        context: Context,
        tree: Uri,
        treeDocId: String,
        protectedDocumentId: String?,
    ) {
        val resolver = context.contentResolver
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeDocId)
        val projection =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
        val docs = mutableListOf<BackupDocument>()
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                docs.add(
                    BackupDocument(
                        documentId = cursor.getString(0),
                        displayName = cursor.getString(1) ?: "",
                        lastModifiedMs = if (cursor.isNull(2)) 0L else cursor.getLong(2),
                    ),
                )
            }
        }
        for (old in documentsToPrune(docs, KEEP_COUNT, protectedDocumentId)) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(tree, old.documentId)
            runCatching { DocumentsContract.deleteDocument(resolver, docUri) }
        }
    }
}
