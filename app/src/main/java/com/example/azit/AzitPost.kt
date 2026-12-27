package com.example.azit

import android.annotation.TargetApi
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.ExifInterface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import com.example.R
import com.example.alerts.PriceAlerts
import com.example.data.model.SupportedCoins
import com.example.data.model.Timeframe
import com.example.data.repository.CryptoRepository
import com.example.util.IndicatorBriefingReport
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

/** 알림 하나: 하루 중 분과 코인 */
data class AzitTime(val minute: Int, val symbol: String)

/** 만들 수 있는 사진 하나. timeframe 이 없으면 코인 가격, card 가 있으면 브리핑 룸의 그 카드, 아니면 차트 */
data class AzitShot(val key: String, val label: String, val timeframe: Timeframe?, val card: String? = null)

/** 아지트 글 준비 설정. 앱 백업에 함께 들어가는 작은 값뿐이라 SharedPreferences 를 쓴다. */
class AzitSettings(context: Context) {
    private val p = context.getSharedPreferences("azit_post", Context.MODE_PRIVATE)

    /** 만들 사진(AzitPost.SHOTS 의 순서). 기본은 8장 전부 */
    var shots: List<AzitShot>
        get() = p.getStringSet("photo_set", null)?.let { saved -> AzitPost.SHOTS.filter { it.key in saved } } ?: AzitPost.SHOTS
        set(v) = p.edit { putStringSet("photo_set", v.map { it.key }.toSet()) }

    /** 알림. "540:BTC,1260:ETH" 로 적는다. 코인이 없으면 비트코인. 비어 있으면 알림 없음 */
    var schedule: List<AzitTime>
        get() = p.getString("times", "").orEmpty().split(',').mapNotNull { s ->
            val minute = s.substringBefore(':').toIntOrNull()?.takeIf { it in 0 until 1440 }
            minute?.let { AzitTime(it, s.substringAfter(':', "BTC")) }
        }
        set(v) = p.edit {
            putString("times", v.distinctBy { it.minute }.sortedBy { it.minute }.take(MAX_TIMES).joinToString(",") { "${it.minute}:${it.symbol}" })
        }

    companion object {
        const val MAX_TIMES = 12
    }
}

/** 아지트에 올릴 글과 사진을 만든다. 아지트 화면은 건드리지 않고, 붙여 넣기와 등록은 사용자가 직접 한다. */
object AzitPost {
    const val AZIT_PACKAGE = "io.citadel"

    /** 글에 싣는 순서: 1시간 → 12시간 → 일봉 */
    val TIMEFRAMES = listOf(Timeframe.H1, Timeframe.H12, Timeframe.D1)

    /** 종합 브리핑 카드. 나머지 카드는 브리핑 항목의 id 를 그대로 쓴다 */
    const val SUMMARY = "summary"

    /** 고를 수 있는 사진 전부, 올리는 순서대로. 브리핑 룸 카드는 겹치지 않게 일봉 하나로만 만든다 */
    val SHOTS = listOf(AzitShot("price", "코인 가격", null)) +
        TIMEFRAMES.reversed().map { AzitShot("${it.name}_chart", "${barLabel(it)} 차트", it) } +
        listOf(SUMMARY to "실시간 종합 브리핑", "sr" to "지지선·저항선", "ma" to "이동평균선", "bb" to "볼린저 밴드")
            .map { (card, label) -> AzitShot(card, label, Timeframe.D1, card) }

    private const val CHANNEL = "azit_post"
    private const val NOTIFICATION_ID = 4301
    private const val ALARM_ACTION = "com.example.azit.POST"
    private const val EXTRA_AT = "at"

    /** 맺어 둔 연결을 다시 쓰려고 하나만 둔다 */
    val repository by lazy { CryptoRepository() }

    /** 1시간봉, 12시간봉, 일봉 */
    fun barLabel(timeframe: Timeframe) = timeframe.shortLabel.removeSuffix("봉") + "봉"

    /** 핵심만 적은 본문. 지표마다의 설명은 사진에 있다 */
    fun postText(coin: String, price: String, takenAt: String, reports: List<Pair<Timeframe, IndicatorBriefingReport>>): String =
        (listOf("$coin $price\n$takenAt 기준") + reports.map { (tf, r) ->
            listOfNotNull(
                "🔴 ${barLabel(tf)}: ${r.headlineSummary}",
                "강세 ${r.bullishCount} · 중립 ${r.neutralCount} · 약세 ${r.bearishCount}",
                r.items.firstOrNull { it.id == "sr" }?.liveValueText?.replace("  ·  ", " · ")
            ).joinToString("\n")
        } + "보조지표 분석은 사진 참고").joinToString("\n\n")

    // ---- 알림 ----

    /** 다음 알림 시각(ms). times 가 비어 있으면 null */
    fun nextTime(times: List<Int>, now: Long): Long? = times.map { minute ->
        Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, minute / 60)
            set(Calendar.MINUTE, minute % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
    }.minOrNull()

    fun syncSchedule(context: Context, after: Long = System.currentTimeMillis()) {
        val am = context.getSystemService(AlarmManager::class.java)
        val next = nextTime(AzitSettings(context).schedule.map { it.minute }, after)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, AzitAlarmReceiver::class.java).setAction(ALARM_ACTION).putExtra(EXTRA_AT, next ?: 0L),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // 부정확한 알람은 몇 분씩 밀린다. 고른 시각 정각에 울리게 한다
        when {
            next == null -> am.cancel(intent)
            Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms() -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, intent)
            else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, intent)
        }
    }

    fun onReceive(context: Context, intent: Intent) {
        val at = intent.getLongExtra(EXTRA_AT, 0L)
        if (intent.action != ALARM_ACTION || at == 0L) return syncSchedule(context)
        syncSchedule(context, maxOf(System.currentTimeMillis(), at))
        val minute = Calendar.getInstance().apply { timeInMillis = at }.let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
        AzitSettings(context).schedule.firstOrNull { it.minute == minute }?.let { notify(context, it.symbol) }
    }

    /** 누르면 그 코인의 글과 사진을 만드는 화면이 열린다 */
    private fun notify(context: Context, symbol: String) {
        if (!PriceAlerts.canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "아지트 글 알림", NotificationManager.IMPORTANCE_HIGH))
        }
        val open = Intent(context, AzitPostActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(AzitPostActivity.EXTRA_SYMBOL, symbol)
        nm.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_chart)
                .setContentTitle("아지트 글 만들기")
                .setContentText(SupportedCoins.bySymbol(symbol).nameKo)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                .build()
        )
    }

    // ---- 사진첩 ----

    private val album = Environment.DIRECTORY_PICTURES + "/CoinChart 아지트"

    /**
     * 이 앱이 전에 넣은 사진만 지우고 새 사진을 넣는다(사진첩에 끝없이 쌓이지 않게).
     * 첫 장이 가장 최근 사진이 되게 1초씩 앞당겨 적어, 사진 고르는 화면에서 순서대로 보인다.
     */
    @TargetApi(29)
    suspend fun publishImages(context: Context, images: List<File>): Unit = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val table = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        resolver.query(
            table, arrayOf(MediaStore.Images.Media._ID),
            MediaStore.Images.Media.RELATIVE_PATH + "=? AND " + MediaStore.Images.Media.OWNER_PACKAGE_NAME + "=?",
            arrayOf("$album/", context.packageName), null
        )?.use { c ->
            while (c.moveToNext()) resolver.delete(ContentUris.withAppendedId(table, c.getLong(0)), null, null)
        }
        val base = System.currentTimeMillis()
        images.mapIndexed { i, file -> async {
            val taken = base - i * 1_000L
            // PNG 에 촬영 시각을 적는 기능은 안드로이드 12부터
            if (Build.VERSION.SDK_INT >= 31) ExifInterface(file.path).apply {
                setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(taken)))
                setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, SimpleDateFormat("XXX", Locale.US).format(Date(taken)))
                saveAttributes()
            }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "azit_${base}_${i + 1}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, album)
                put(MediaStore.Images.Media.DATE_TAKEN, taken)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(table, values) ?: error("사진 저장 실패")
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } }.awaitAll()
    }
}

/** 알림 시각, 폰 다시 켜짐, 앱 업데이트 뒤에 알림을 잇는다. */
class AzitAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = AzitPost.onReceive(context, intent)
}
