package com.lyldz.fasila

import com.lyldz.fasila.data.AutoBackup
import com.lyldz.fasila.data.BackupDocument
import org.junit.Assert.assertEquals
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
}
