package com.example.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.ExchangeSource
import com.example.data.model.PriceAlert
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.CryptoRepository
import com.example.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object PriceAlerts {
    private const val CHANNEL = "price_alerts"
    private const val JOB_ID = 4201
    private const val PERIOD_MS = 15 * 60_000L // 안드로이드가 허용하는 가장 짧은 주기

    /** 종목을 바로 여는 인텐트(알림·위젯 공용) */
    fun openIntent(context: Context, exchange: ExchangeSource, symbol: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_EXCHANGE, exchange.name)
            .putExtra(MainActivity.EXTRA_SYMBOL, symbol)
        return PendingIntent.getActivity(
            context, (exchange.name + symbol).hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun canNotify(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }

    fun notifyHit(context: Context, alert: PriceAlert, lastPrice: Double) {
        if (!canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "가격 알림", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val target = FormatUtils.formatPrice(alert.target, alert.exchange)
        val now = FormatUtils.formatPrice(lastPrice, alert.exchange)
        nm.notify(
            alert.key.hashCode(),
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_chart)
                .setContentTitle("${alert.symbol} $target ${if (alert.above) "위로 올라갔어요" else "아래로 내려갔어요"}")
                .setContentText("지금 $now · ${alert.exchange.displayName}")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(openIntent(context, alert.exchange, alert.symbol))
                .build()
        )
    }

    /** 알림이 하나라도 있을 때만 백그라운드 확인을 예약한다(없으면 배터리를 쓰지 않는다). */
    fun syncSchedule(context: Context, hasAlerts: Boolean) {
        val js = context.getSystemService(JobScheduler::class.java)
        if (!hasAlerts) {
            js.cancel(JOB_ID)
            return
        }
        if (js.getPendingJob(JOB_ID) != null) return
        js.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(context, PriceAlertJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(PERIOD_MS)
                .setPersisted(true) // 폰을 다시 켜도 유지
                .build()
        )
    }

    /** 마지막으로 확인한 뒤의 1분봉 고가·저가로 알림을 확인한다. 받지 못한 종목은 다음 번에 이어서 본다. */
    suspend fun checkAll(context: Context) {
        val prefs = UserPreferencesRepository(context)
        val repository = CryptoRepository()
        val checked = HashMap<String, Long>()
        prefs.settingsFlow.first().alerts.groupBy { it.exchange to it.symbol }.forEach { (coin, alerts) ->
            val candles = runCatching {
                repository.fetchMinuteCandlesSince(coin.first, coin.second, alerts.minOf { it.checkedUntilMs })
            }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return@forEach
            val last = candles.last()
            alerts.forEach { alert ->
                val seen = candles.filter { it.timestampMs >= alert.checkedUntilMs }
                if (seen.any { alert.isHit(it.low, it.high) }) {
                    if (prefs.removeAlert(alert)) notifyHit(context, alert, last.close)
                } else {
                    checked[alert.key] = last.timestampMs // 진행 중인 1분은 다음 번에 다시 본다
                }
            }
        }
        prefs.markAlertsChecked(checked)
        if (prefs.settingsFlow.first().alerts.isEmpty()) syncSchedule(context, false)
    }
}

class PriceAlertJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            runCatching { PriceAlerts.checkAll(applicationContext) }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
