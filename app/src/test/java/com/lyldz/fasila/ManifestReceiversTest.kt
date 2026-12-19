package com.lyldz.fasila

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ManifestReceiversTest {
    private fun receiversFor(action: String): List<String> {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(action).setPackage(ctx.packageName)
        return ctx.packageManager.queryBroadcastReceivers(intent, 0).map { it.activityInfo.name }
    }

    @Test
    fun systemEventsReceiverHandlesAlarmRelevantActions() {
        val actions = listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        )
        for (a in actions) {
            assertTrue("$a için alıcı yok", receiversFor(a).any { it.endsWith("SystemEventsReceiver") })
        }
    }
}
