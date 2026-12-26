package com.example.azit

import android.annotation.TargetApi
import android.app.AlarmManager
import android.app.KeyguardManager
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
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import com.example.R
import com.example.alerts.PriceAlerts
import com.example.data.model.ExchangeSource
import com.example.data.model.SupportedCoins
import com.example.data.model.Timeframe
import com.example.data.repository.CryptoRepository
import com.example.util.IndicatorBriefingReport
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 아지트에 올릴 글 하나: 본문과 캡처 파일(올릴 순서대로) */
data class AzitDraft(val symbol: String, val text: String, val images: List<File>)

/** 예약 하나: 하루 중 분과 코인 */
data class AzitTime(val minute: Int, val symbol: String)

/** 올릴 수 있는 장면 하나. timeframe 이 없으면 코인 가격 카드, cards 가 없으면 차트와 종합 브리핑 */
data class AzitShot(val key: String, val label: String, val timeframe: Timeframe?, val cards: List<String>)

/** 아지트 자동 게시 설정. 앱 백업에 함께 들어가는 작은 값뿐이라 SharedPreferences 를 쓴다. */
class AzitSettings(context: Context) {
    private val p = context.getSharedPreferences("azit_post", Context.MODE_PRIVATE)

    /** 마지막 '등록'까지 누를지. 끄면 글과 사진만 채우고 멈춘다. */
    var autoSubmit: Boolean
        get() = p.getBoolean("auto_submit", false)
        set(v) = p.edit { putBoolean("auto_submit", v) }

    /** 시간봉마다 글을 나눌지 */
    var splitPosts: Boolean
        get() = p.getBoolean("split_posts", false)
        set(v) = p.edit { putBoolean("split_posts", v) }

    /** 올릴 장면(AzitPost.SHOTS 의 순서). 기본은 코인 가격 1장과 시간봉별 차트 3장 */
    var shots: List<AzitShot>
        get() = p.getStringSet("shots", null)?.let { saved -> AzitPost.SHOTS.filter { it.key in saved } }
            ?: AzitPost.SHOTS.filter { it.cards.isEmpty() }
        set(v) = p.edit { putStringSet("shots", v.map { it.key }.toSet()) }

    /** 예약. "540:BTC,1260:ETH" 로 적는다. 코인이 없으면 비트코인. 비어 있으면 예약 없음 */
    var schedule: List<AzitTime>
        get() = p.getString("times", "").orEmpty().split(',').mapNotNull { s ->
            val minute = s.substringBefore(':').toIntOrNull()?.takeIf { it in 0 until 1440 }
            minute?.let { AzitTime(it, s.substringAfter(':', "BTC")) }
        }
        set(v) = p.edit {
            putString("times", v.distinctBy { it.minute }.sortedBy { it.minute }.take(MAX_TIMES).joinToString(",") { "${it.minute}:${it.symbol}" })
        }

    /** 올릴 아지트 이름 */
    var azitName: String
        get() = p.getString("azit_name", null) ?: "비트코인아지트"
        set(v) = p.edit { putString("azit_name", v.trim()) }

    /** 잠금 화면 때문에 미뤄 둔 예약의 시각(ms). 0이면 없음 */
    var pendingSince: Long
        get() = p.getLong("pending_since", 0L)
        set(v) = p.edit { putLong("pending_since", v) }

    /** 미뤄 둔 예약의 코인 */
    var pendingSymbol: String
        get() = p.getString("pending_symbol", null) ?: "BTC"
        set(v) = p.edit { putString("pending_symbol", v) }

    /** 코인마다 마지막으로 등록을 누른 시각. 예약이 겹쳐 같은 글을 두 번 올리는 것을 막는다. */
    fun lastPostedAt(symbol: String): Long = p.getLong("last_posted_$symbol", 0L)
    fun markPosted(symbol: String) = p.edit(commit = true) { putLong("last_posted_$symbol", System.currentTimeMillis()) }

    /** 알림에서 취소한 예약 시각(ms) */
    var skipAt: Long
        get() = p.getLong("skip_at", 0L)
        set(v) = p.edit(commit = true) { putLong("skip_at", v) }

    companion object {
        const val MAX_TIMES = 12
    }
}

object AzitPost {
    const val AZIT_PACKAGE = "io.citadel"

    /** 글에 싣는 순서: 1시간 → 12시간 → 일봉 */
    val TIMEFRAMES = listOf(Timeframe.H1, Timeframe.H12, Timeframe.D1)

    /** 캡처 한 장에 담는 지표 카드 묶음 */
    val CARD_PAGES = listOf(listOf("sr", "ma", "bb"), listOf("rsi", "stoch", "supertrend"))

    /** 고를 수 있는 장면 전부. 아지트 한도와 같은 10장 */
    val SHOTS = listOf(AzitShot("price", "코인 가격", null, emptyList())) + TIMEFRAMES.flatMap { tf ->
        listOf(
            AzitShot("${tf.name}_chart", "${tf.shortLabel} 차트", tf, emptyList()),
            AzitShot("${tf.name}_trend", "${tf.shortLabel} 지지저항·이평·볼린저", tf, CARD_PAGES[0]),
            AzitShot("${tf.name}_osc", "${tf.shortLabel} RSI·스토캐스틱·슈퍼트렌드", tf, CARD_PAGES[1])
        )
    }

    /** 예약이 겹쳐도 같은 코인은 이 간격 안에 다시 올리지 않는다 */
    private const val MIN_GAP_MS = 30 * 60_000L

    /** 잠금 때문에 미룬 글은 이 시간이 지나면 버린다(낡은 시세) */
    private const val PENDING_LIMIT_MS = 3 * 60 * 60_000L

    /** 예약보다 먼저 깨어 시세 서버 연결을 맺어 둔다. 이 사이에는 알림에서 취소할 수 있다 */
    private const val WARM_MS = 10_000L

    /** 미리 받은 시세는 이보다 오래되면 쓰지 않는다 */
    private const val PREFETCH_LIMIT_MS = 15_000L

    private const val CHANNEL = "azit_post"
    private const val NOTIFICATION_ID = 4301
    private const val ALARM_ACTION = "com.example.azit.POST"
    private const val CANCEL_ACTION = "com.example.azit.CANCEL"
    private const val WARM_ACTION = "com.example.azit.WARM"
    private const val EXTRA_AT = "at"

    private val scope = MainScope()
    private var prefetched: Triple<Long, String, Deferred<BriefingSet>>? = null

    /** 맺어 둔 연결을 다시 쓰려고 하나만 둔다 */
    val repository by lazy { CryptoRepository() }

    /** 브리핑 룸의 문구로 본문을 만든다. 아지트 본문에는 글자 색이 없어 시간봉과 지표를 붉은 기호로 나눈다 */
    fun briefingText(report: IndicatorBriefingReport, timeframe: Timeframe): String {
        val wanted = CARD_PAGES.flatten()
        return (listOf("🔴 ${barLabel(timeframe)} ━━━━━━━━━━\n" + report.copyText(timeframe.shortLabel)) +
            wanted.mapNotNull { id -> report.items.firstOrNull { it.id == id }?.copyText()?.replaceFirst("■", "🟥") }).joinToString("\n\n")
    }

    /** 1시간봉, 12시간봉, 일봉 */
    fun barLabel(timeframe: Timeframe) = timeframe.shortLabel.removeSuffix("봉") + "봉"

    // ---- 예약 ----

    private fun receiverIntent(context: Context, action: String, at: Long = 0L) = PendingIntent.getBroadcast(
        context, 0, Intent(context, AzitAlarmReceiver::class.java).setAction(action).putExtra(EXTRA_AT, at),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** 다음 예약 시각(ms). times 가 비어 있으면 null */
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

    /** 정각 알람과 10초 전 준비 알람을 따로 건다. 뒤에 있는 앱은 몇 초 만에 얼려져 스스로 정각까지 기다리지 못한다 */
    fun syncSchedule(context: Context, after: Long = System.currentTimeMillis()) {
        val am = context.getSystemService(AlarmManager::class.java)
        val next = nextTime(AzitSettings(context).schedule.map { it.minute }, after)
        fun set(at: Long, intent: PendingIntent) =
            // 부정확한 알람은 몇 분씩 밀린다(16:45 예약이 16:49 까지 밀릴 수 있었다). 정각에 울리게 한다
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        am.cancel(receiverIntent(context, WARM_ACTION))
        if (next == null) {
            am.cancel(receiverIntent(context, ALARM_ACTION))
        } else {
            set(next, receiverIntent(context, ALARM_ACTION, next))
            if (next - WARM_MS > System.currentTimeMillis()) set(next - WARM_MS, receiverIntent(context, WARM_ACTION, next))
        }
    }

    fun onReceive(context: Context, intent: Intent) {
        val at = intent.getLongExtra(EXTRA_AT, 0L)
        when (intent.action) {
            WARM_ACTION -> warm(context, at)
            CANCEL_ACTION -> {
                AzitSettings(context).skipAt = at
                clearNotification(context)
            }
            ALARM_ACTION -> onAlarm(context, at)
            else -> syncSchedule(context)
        }
    }

    private fun postedRecently(context: Context, symbol: String) =
        System.currentTimeMillis() - AzitSettings(context).lastPostedAt(symbol) < MIN_GAP_MS

    private fun symbolAt(context: Context, at: Long): String {
        val minute = Calendar.getInstance().apply { timeInMillis = at }.let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
        return AzitSettings(context).schedule.firstOrNull { it.minute == minute }?.symbol ?: "BTC"
    }

    /** 예약 10초 전: 연결을 데우고 취소할 수 있는 알림을 보여 준다 */
    private fun warm(context: Context, at: Long) {
        val symbol = symbolAt(context, at)
        if (postedRecently(context, symbol) || !canRun(context)) return
        val coin = SupportedCoins.bySymbol(symbol)
        notify(context, "아지트 올리기 예약", "${coin.nameKo} · 눌러서 취소", open = false, cancelAt = at)
        scope.launch { runCatching { loadBriefings(coin, ExchangeSource.BINANCE) } }
    }

    /** 예약 시각: 바로 시작한다. 잠겨 있으면 알림을 남기고 잠금을 풀 때 이어 간다. */
    private fun onAlarm(context: Context, at: Long) {
        val symbol = symbolAt(context, at)
        syncSchedule(context, maxOf(System.currentTimeMillis(), at))
        if (AzitSettings(context).skipAt == at || postedRecently(context, symbol)) return
        due(context, symbol)
    }

    private fun due(context: Context, symbol: String) {
        val settings = AzitSettings(context)
        settings.pendingSymbol = symbol
        settings.pendingSince = System.currentTimeMillis()
        if (!runPending(context)) notify(context, "아지트 글 준비", "${SupportedCoins.bySymbol(symbol).nameKo} · 눌러서 올리기", open = true)
    }

    private fun canRun(context: Context) =
        !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked && isServiceOn(context)

    /** 예약 시각에 화면이 열리는 동안 먼저 받기 시작한 시세. 한 번만 쓴다 */
    internal fun takePrefetched(symbol: String): Deferred<BriefingSet>? = prefetched
        ?.takeIf { it.second == symbol && System.currentTimeMillis() - it.first < PREFETCH_LIMIT_MS }?.third
        .also { prefetched = null }

    /** 미뤄 둔 예약이 있고 폰이 풀려 있으면 시작한다. 접근성 서비스가 켜져 있어야 뒤에서 화면을 열 수 있다. */
    fun runPending(context: Context): Boolean {
        val settings = AzitSettings(context)
        val since = settings.pendingSince
        if (since == 0L) return false
        if (System.currentTimeMillis() - since > PENDING_LIMIT_MS) {
            settings.pendingSince = 0L
            return false
        }
        if (!canRun(context)) return false
        val coin = SupportedCoins.bySymbol(settings.pendingSymbol)
        prefetched = Triple(System.currentTimeMillis(), coin.symbol, scope.async { loadBriefings(coin, ExchangeSource.BINANCE) })
        context.startActivity(postIntent(context))
        return true
    }

    fun postIntent(context: Context): Intent = Intent(context, AzitPostActivity::class.java)
        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(AzitPostActivity.EXTRA_AUTO, true)
        .putExtra(AzitPostActivity.EXTRA_SYMBOL, AzitSettings(context).pendingSymbol)

    fun isServiceOn(context: Context): Boolean =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').any { it.startsWith(context.packageName + "/") && it.endsWith("AzitPostService") }

    fun notify(context: Context, title: String, text: String, open: Boolean, cancelAt: Long = 0L) {
        if (!PriceAlerts.canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "아지트 자동 게시", NotificationManager.IMPORTANCE_HIGH))
        }
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_chart)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
        if (open) {
            builder.setContentIntent(
                PendingIntent.getActivity(
                    context, 0, postIntent(context),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        }
        if (cancelAt > 0L) {
            builder.setContentIntent(receiverIntent(context, CANCEL_ACTION, cancelAt))
            builder.setTimeoutAfter(2 * WARM_MS)
        }
        nm.notify(NOTIFICATION_ID, builder.build())
    }

    fun clearNotification(context: Context) =
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)

    // ---- 사진첩 ----

    private val album = Environment.DIRECTORY_PICTURES + "/CoinChart 아지트"

    /**
     * 이 앱이 전에 넣은 캡처만 지우고 새 캡처를 넣는다(사진첩에 끝없이 쌓이지 않게).
     * 첫 장이 가장 최근 사진이 되게 1분씩 앞당겨 적고, 사진 선택기에서 알아볼 수 있게 각 장의 시각을 돌려준다.
     */
    @TargetApi(33)
    suspend fun publishImages(context: Context, images: List<File>): List<Long> = withContext(Dispatchers.IO) {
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
            val taken = base - i * 60_000L
            ExifInterface(file.path).apply {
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
            taken
        } }.awaitAll()
    }
}

/** 예약 시각, 폰 다시 켜짐, 앱 업데이트 뒤에 예약을 잇는다. */
class AzitAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = AzitPost.onReceive(context, intent)
}
