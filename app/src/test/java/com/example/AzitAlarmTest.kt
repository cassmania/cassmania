package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.azit.AzitAlarmReceiver
import com.example.azit.AzitPost
import com.example.azit.AzitPostActivity
import com.example.azit.AzitSettings
import com.example.azit.AzitTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AzitAlarmTest {
    @Test
    fun alarmShowsTheCoinPickedForThatTimeAndSchedulesTheNext() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java))
        AzitSettings(app).schedule = listOf(AzitTime(9 * 60, "BTC"), AzitTime(21 * 60, "ETH"))
        AzitPost.syncSchedule(app)

        // 걸린 알람을 그대로 두 번 울려 두 코인이 차례로 나오는지 본다
        val seen = List(2) {
            val alarm = alarms.scheduledAlarms.single()
            AzitAlarmReceiver().onReceive(app, shadowOf(alarm.operation).savedIntent)
            val open: Intent = shadowOf(shown.allNotifications.single().contentIntent).savedIntent
            open.getStringExtra(AzitPostActivity.EXTRA_SYMBOL)
        }
        assertEquals(setOf("BTC", "ETH"), seen.toSet())

        AzitSettings(app).schedule = emptyList()
        AzitPost.syncSchedule(app)
        assertNull(alarms.scheduledAlarms.firstOrNull())
    }
}
