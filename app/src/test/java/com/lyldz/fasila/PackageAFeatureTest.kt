package com.lyldz.fasila

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.notify.AlertScheduler
import com.lyldz.fasila.notify.Notifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class PackageAFeatureTest {
    private lateinit var context: Context
    private val zone: ZoneId = ZoneId.of("Europe/Istanbul")

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    private fun alarms() = shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms

    private fun eatingSession(
        startMs: Long,
        targetMinutes: Int = 120,
    ): SessionEntity =
        SessionEntity(
            id = 7L,
            startEpochMs = startMs,
            endEpochMs = null,
            targetMinutes = targetMinutes,
            protocolId = FastingProtocol.P16_8.id,
            phaseType = SessionKind.EATING.name,
        )

    @Test
    fun eatEndReminderIsScheduledAtSelectedLeadTime() {
        val start = 1_800_000_000_000L
        val now = start + 10 * 60_000L
        val target = start + 120 * 60_000L
        val active = eatingSession(start)
        val settings = FasilaSettings(eatEndReminderEnabled = true, eatEndReminderMinutes = 30)

        AlertScheduler.rescheduleAll(context, settings, active, now)

        assertTrue(alarms().any { it.triggerAtTime == target - 30 * 60_000L })
        assertFalse(alarms().any { it.triggerAtTime == target - 15 * 60_000L })

        AlertScheduler.rescheduleAll(
            context,
            settings.copy(eatEndReminderMinutes = 15),
            active,
            now,
        )
        assertTrue(alarms().any { it.triggerAtTime == target - 15 * 60_000L })
        assertFalse(alarms().any { it.triggerAtTime == target - 30 * 60_000L })
    }

    @Test
    fun eatEndReminderIsOffByDefaultAndNotScheduledForFasting() {
        val start = 1_800_000_000_000L
        val now = start + 10 * 60_000L
        val active = eatingSession(start)

        AlertScheduler.rescheduleAll(context, FasilaSettings(), active, now)
        val target = start + 120 * 60_000L
        assertFalse(alarms().any { it.triggerAtTime == target - 30 * 60_000L })

        val fasting = active.copy(phaseType = SessionKind.FASTING.name)
        AlertScheduler.rescheduleAll(
            context,
            FasilaSettings(eatEndReminderEnabled = true, eatEndReminderMinutes = 30),
            fasting,
            now,
        )
        assertFalse(alarms().any { it.triggerAtTime == target - 30 * 60_000L })
    }

    @Test
    fun circadianDayWindowSchedulesEatReminderBeforeSunset() {
        val day = LocalDate.of(2026, 6, 15)
        val now =
            day
                .atTime(10, 0)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        val sunset = SolarCalculator.calculate(day, 39.9334, 32.8597, zone).sunsetEpochMs
        val settings =
            FasilaSettings(
                protocolId = FastingProtocol.CIRCADIAN.id,
                latitude = 39.9334,
                longitude = 32.8597,
                eatEndReminderEnabled = true,
                eatEndReminderMinutes = 60,
            )
        AlertScheduler.rescheduleAll(context, settings, null, now)
        assertTrue(alarms().any { it.triggerAtTime == sunset - 60 * 60_000L })
    }

    @Test
    fun reminderTriggerIsNotScheduledWhenWindowClosesTooSoon() {
        val start = 1_800_000_000_000L
        val now = start + 110 * 60_000L
        val active = eatingSession(start)
        val settings = FasilaSettings(eatEndReminderEnabled = true, eatEndReminderMinutes = 30)
        AlertScheduler.rescheduleAll(context, settings, active, now)
        val target = start + 120 * 60_000L
        assertFalse(alarms().any { it.triggerAtTime == target - 30 * 60_000L })
    }

    @Test
    fun notificationChannelsUseWarmKorLightColor() {
        Notifier.ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels =
            listOf(
                Notifier.CHANNEL_ONGOING,
                Notifier.CHANNEL_ALERT_SOUND,
                Notifier.CHANNEL_ALERT_VIBRATE,
                Notifier.CHANNEL_ALERT_SILENT,
                Notifier.CHANNEL_PHASE,
                Notifier.CHANNEL_EAT_REMINDER,
            )
        for (id in channels) {
            val channel = nm.getNotificationChannel(id)
            assertEquals("channel $id", 0xFFE8845A.toInt(), channel.lightColor)
        }
        val reminder = nm.getNotificationChannel(Notifier.CHANNEL_EAT_REMINDER)
        assertEquals(null, reminder.sound)
        assertFalse(reminder.shouldVibrate())
    }

    @Test
    fun eatReminderNotificationIsSilentAndUsesOwnChannel() {
        val app = context as Application
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        Notifier.showEatEndReminder(context, FasilaSettings(eatEndReminderMinutes = 15))
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notif = shadowOf(nm).getNotification(Notifier.ID_EAT_REMINDER)
        assertEquals(Notifier.CHANNEL_EAT_REMINDER, notif.channelId)
        assertEquals(context.getString(R.string.notif_eat_reminder_title), notif.extras.getString("android.title"))
        assertEquals(
            context.getString(R.string.notif_eat_reminder_body, 15),
            notif.extras.getCharSequence("android.text").toString(),
        )
    }
}
