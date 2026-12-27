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

    /** Bizim yedek dosyalarımızdan en yeni [keep] tanesi dışında kalanlar (eskiler önce). */
    fun documentsToPrune(
        docs: List<BackupDocument>,
        keep: Int = KEEP_COUNT,
    ): List<BackupDocument> {
        val ours =
            docs
                .filter {
                    it.displayName.startsWith(FILE_PREFIX) && it.displayName.endsWith(FILE_SUFFIX)
                }.sortedWith(
                    compareByDescending<BackupDocument> { it.lastModifiedMs }.thenByDescending { it.displayName },
                )
        return ours.drop(keep.coerceAtLeast(1)).reversed()
    }

    fun persistTreePermission(
        context: Context,
        treeUri: Uri,
    ) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }

    fun writeBackup(
        context: Context,
        treeUri: String,
        json: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean =
        runCatching {
            val tree = Uri.parse(treeUri)
            val resolver = context.contentResolver
            val treeDocId = DocumentsContract.getTreeDocumentId(tree)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(tree, treeDocId)
            val created =
                DocumentsContract.createDocument(
                    resolver,
                    parentDocUri,
                    MIME_JSON,
                    backupFileName(nowMs),
                ) ?: return false
            val written = Backup.writeToUri(context, created, json)
            if (!written) {
                runCatching { DocumentsContract.deleteDocument(resolver, created) }
                return false
            }
            pruneOldBackups(context, tree, treeDocId)
            true
        }.getOrDefault(false)

    private fun pruneOldBackups(
        context: Context,
        tree: Uri,
        treeDocId: String,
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
        for (old in documentsToPrune(docs)) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(tree, old.documentId)
            runCatching { DocumentsContract.deleteDocument(resolver, docUri) }
        }
    }
}
