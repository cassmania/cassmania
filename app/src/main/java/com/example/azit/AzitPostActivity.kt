package com.example.azit

import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.data.model.Candle
import com.example.data.model.ChartLayer
import com.example.data.model.ChartMode
import com.example.data.model.CoinDefinition
import com.example.data.model.CoinTicker
import com.example.data.model.ExchangeSource
import com.example.data.model.SupportedCoins
import com.example.data.model.ThemeMode
import com.example.data.model.Timeframe
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserSettings
import com.example.data.repository.CryptoRepository
import com.example.ui.HeroCoinHeaderCard
import com.example.ui.components.ExecutiveBriefingCard
import com.example.ui.components.IndicatorBriefingDetailCard
import com.example.ui.components.InteractiveCoinChartCard
import com.example.ui.components.LocalCaptureLabel
import com.example.ui.theme.CoinChartTheme
import com.example.ui.theme.LocalMacPalette
import com.example.ui.theme.NumericPriceStyle
import com.example.util.FormatUtils
import com.example.util.IndicatorBriefingEngine
import com.example.util.IndicatorBriefingReport
import com.example.util.TechnicalIndicatorData
import com.example.util.TechnicalIndicators
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** 캡처에 함께 그리는 지표. 브리핑 카드에 싣는 항목과 맞춘다. */
private val CAPTURE_LAYERS = setOf(
    ChartLayer.SUPPORT_RESISTANCE, ChartLayer.MA, ChartLayer.BOLLINGER, ChartLayer.SUPERTREND,
    ChartLayer.RSI, ChartLayer.STOCHASTIC
)

/** 시간봉 하나의 브리핑 재료 */
internal class TimeframeBriefing(
    val timeframe: Timeframe,
    val candles: List<Candle>,
    val indicators: TechnicalIndicatorData,
    val report: IndicatorBriefingReport,
    val price: Double,
    val takenAt: String
)

/** 한 번에 불러온 재료: 가격 카드와 시간봉별 브리핑 */
internal class BriefingSet(
    val ticker: CoinTicker,
    val usdKrw: Double,
    val kimchi: Double?,
    val items: List<TimeframeBriefing>
)

/** 브리핑을 모아 캡처하고, 아지트 작성 화면으로 넘긴다. */
class AzitPostActivity : ComponentActivity() {
    private var auto by mutableStateOf(false)

    /** 화면이 떠 있는 채로 예약이나 단추로 다시 열리면 늘려서 시세부터 새로 받는다 */
    private var launch by mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        auto = intent.getBooleanExtra(EXTRA_AUTO, false)
        launch++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        auto = savedInstanceState == null && intent.getBooleanExtra(EXTRA_AUTO, false)
        setContent {
            val settings by produceState<UserSettings?>(null) {
                value = UserPreferencesRepository(applicationContext).settingsFlow.first()
            }
            val s = settings ?: return@setContent
            val dark = when (s.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            CoinChartTheme(darkTheme = dark, koreaColorStyle = s.koreaColorStyle) {
                key(launch) {
                    // 단추로 열면 지금 보던 종목, 예약이면 그 시각에 정한 종목
                    val symbol = intent.getStringExtra(EXTRA_SYMBOL) ?: "BTC"
                    val exchange = ExchangeSource.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_EXCHANGE) }
                        ?: ExchangeSource.BINANCE
                    AzitPostScreen(
                        SupportedCoins.bySymbol(symbol), exchange, auto,
                        onCoin = { intent.putExtra(EXTRA_SYMBOL, it.symbol); auto = false; launch++ },
                        onAutoUsed = { auto = false }, onClose = ::finish
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_AUTO = "auto"
        const val EXTRA_SYMBOL = "symbol"
        const val EXTRA_EXCHANGE = "exchange"
    }
}

internal suspend fun loadBriefings(coin: CoinDefinition, exchange: ExchangeSource): BriefingSet = coroutineScope {
    val repository = AzitPost.repository
    val takenAt = SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(Date())
    // 시세, 환율, 세 시간봉을 한꺼번에 받는다
    val tickerJob = async { repository.fetchSingleTicker(exchange, coin.symbol)?.takeIf { it.price > 0.0 } ?: error("현재가 불러오기 실패") }
    val fxJob = async { repository.fetchUsdKrwRateAndBtcCross() }
    val items = AzitPost.TIMEFRAMES.map { tf ->
        async(Dispatchers.Default) {
            val candles = repository.fetchCandles(exchange, coin.symbol, tf)
            // 봉이 모자라면 빈 지표로 글이 나가므로 여기서 멈춘다(MA99 가 가장 길다)
            check(candles.size >= 100) { "${tf.shortLabel} 시세 부족" }
            val indicators = TechnicalIndicators.calculateAll(candles)
            val ticker = tickerJob.await()
            TimeframeBriefing(
                tf, candles, indicators,
                IndicatorBriefingEngine.generateReport(coin.symbol, coin.nameKo, exchange, tf, ticker, candles, indicators, null),
                ticker.price, takenAt
            )
        }
    }.awaitAll()
    val (usdKrw, cross) = fxJob.await()
    val kimchi = cross?.takeIf { usdKrw > 0.0 }?.let { (upbit, binance) -> (upbit / (binance * usdKrw) - 1.0) * 100.0 }
    BriefingSet(tickerJob.await(), usdKrw, kimchi, items)
}

@Composable
private fun AzitPostScreen(
    coin: CoinDefinition,
    exchange: ExchangeSource,
    auto: Boolean,
    onCoin: (CoinDefinition) -> Unit,
    onAutoUsed: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalMacPalette.current
    val settings = remember { AzitSettings(context) }
    var briefings by remember { mutableStateOf<BriefingSet?>(null) }
    var captured by remember { mutableStateOf<Map<String, File>>(emptyMap()) }
    var shots by remember { mutableStateOf(settings.shots) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var serviceOn by remember { mutableStateOf(AzitPost.isServiceOn(context)) }
    LifecycleResumeEffect(Unit) {
        serviceOn = AzitPost.isServiceOn(context)
        onPauseOrDispose { }
    }

    LaunchedEffect(attempt) {
        error = null
        captured = emptyMap()
        briefings = null
        // 예약이면 화면이 열리는 동안 받기 시작한 시세를 먼저 쓴다
        val early = if (auto) AzitPost.takePrefetched(coin.symbol)?.let { runCatching { it.await() }.getOrNull() } else null
        runCatching { early ?: loadBriefings(coin, exchange) }
            .onSuccess { briefings = it }
            .onFailure { error = it.message ?: "시세 불러오기 실패" }
    }

    val list = briefings
    // 고른 장면만 그린다. 설정에서 새로 고르면 그 장면만 더 그린다
    val missing = shots.filter { it.key !in captured }
    val ready = list != null && missing.isEmpty()
    val openedAt = remember { SystemClock.elapsedRealtime() }
    LaunchedEffect(list, ready) {
        if (list != null) Log.i("AzitPost", "${if (ready) "캡처 끝" else "시세 끝"} ${SystemClock.elapsedRealtime() - openedAt}ms")
    }

    fun start() {
        val data = briefings ?: return
        if (!AzitPost.isServiceOn(context)) {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        val texts = data.items.map { AzitPost.briefingText(it.report, it.timeframe) }
        val drafts = if (settings.splitPosts) texts.indices.map { i ->
            // 코인 가격은 첫 글에 싣는다
            AzitDraft(coin.symbol, texts[i], shots.filter { it.timeframe == AzitPost.TIMEFRAMES[i] || (i == 0 && it.timeframe == null) }.mapNotNull { captured[it.key] })
        } else listOf(AzitDraft(coin.symbol, texts.joinToString("\n\n"), shots.mapNotNull { captured[it.key] }))
        settings.pendingSince = 0L
        AzitPost.clearNotification(context)
        AzitPostService.start(context, drafts, settings.azitName, settings.autoSubmit)
        onClose()
    }

    // 예약으로 열렸으면 캡처가 끝나는 즉시 넘어간다. 취소는 예약 10초 전 알림에서 한다
    val running = auto && serviceOn && error == null
    LaunchedEffect(running, ready) { if (running && ready) start() }

    Surface(Modifier.fillMaxSize(), color = palette.windowBackground) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(
                Modifier.fillMaxWidth().background(palette.sidebarSurface).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "아지트 올리기", Modifier.weight(1f), color = palette.textPrimary,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { settings.pendingSince = 0L; AzitPost.clearNotification(context); onClose() }) {
                    Icon(Icons.Rounded.Close, "닫기", tint = palette.textPrimary)
                }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!running) CoinPicker(coin, onCoin)
                val failed = error
                when {
                    failed != null -> Card {
                        Text(failed, color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
                        PillButton("다시 시도", true) { attempt++ }
                    }
                    list == null -> Card { Progress("시세 불러오는 중", 0f) }
                    missing.isNotEmpty() -> {
                        Card { Progress("캡처 중", 0.7f) }
                        key(missing) { CaptureShots(coin, exchange, list, missing) { captured = captured + it } }
                    }
                    running -> Card { Progress("아지트 여는 중", 1f) }
                    else -> {
                        Card {
                            PillButton(
                                if (serviceOn) "아지트에 올리기" else "접근성 권한 켜기", true, Modifier.testTag("azit_start")
                            ) { onAutoUsed(); start() }
                        }
                        Preview(list.items, shots.mapNotNull { captured[it.key] })
                    }
                }
                // 예약 실행 중에는 그릴 것을 줄인다
                if (!running) SettingsCard(settings, coin, shots) { settings.shots = it; shots = settings.shots }
            }
        }
    }
}

/** 고른 장면을 한꺼번에 그리고, 파일 저장은 동시에 한다. */
@Composable
private fun CaptureShots(
    coin: CoinDefinition,
    exchange: ExchangeSource,
    set: BriefingSet,
    shots: List<AzitShot>,
    onDone: (Map<String, File>) -> Unit
) {
    val context = LocalContext.current
    val layers = shots.map { rememberGraphicsLayer() }
    shots.forEachIndexed { i, shot -> ShotPage(layers[i], coin, exchange, set, shot) }
    LaunchedEffect(Unit) {
        repeat(3) { withFrameNanos { } }
        delay(60) // 차트가 자리를 잡을 때까지
        val dir = File(context.cacheDir, "azit").apply { mkdirs() }
        onDone(coroutineScope {
            shots.mapIndexed { i, shot ->
                val bitmap = layers[i].toImageBitmap().asAndroidBitmap()
                async(Dispatchers.IO) {
                    val file = File(dir, "${shot.key}.png")
                    val soft = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
                    file.outputStream().use { soft.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    shot.key to file
                }
            }.awaitAll().toMap()
        })
    }
}

@Composable
private fun ShotPage(layer: GraphicsLayer, coin: CoinDefinition, exchange: ExchangeSource, set: BriefingSet, shot: AzitShot) {
    val data = set.items.firstOrNull { it.timeframe == shot.timeframe } ?: set.items.first()
    CapturePage(layer, coin, exchange, data, showTimeframe = shot.timeframe != null) {
        when {
            shot.timeframe == null -> HeroCoinHeaderCard(
                coin = coin, ticker = set.ticker, exchange = exchange, isFavorite = false, spreadPercent = 0.0,
                usdKrwRate = set.usdKrw, kimchiPremiumPercent = set.kimchi,
                onToggleFavorite = {}, hasAlert = false, onOpenAlerts = {}
            )
            shot.cards.isEmpty() -> {
                InteractiveCoinChartCard(
                    candles = data.candles, indicators = data.indicators, exchange = exchange, timeframe = data.timeframe,
                    chartMode = ChartMode.CANDLE, layers = CAPTURE_LAYERS, isLoading = false,
                    onSelectTimeframe = {}, onSelectChartMode = {}, onToggleLayer = {}, onOpenBriefingRoom = {}, onOpenFullscreen = {}
                )
                ExecutiveBriefingCard(data.timeframe.shortLabel, data.report)
            }
            else -> shot.cards.forEach { id -> data.report.items.firstOrNull { it.id == id }?.let { IndicatorBriefingDetailCard(it) } }
        }
    }
}

@Composable
private fun CapturePage(
    layer: GraphicsLayer,
    coin: CoinDefinition,
    exchange: ExchangeSource,
    data: TimeframeBriefing,
    showTimeframe: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalMacPalette.current
    Column(
        Modifier
            // 화면 여백 안에 그리면 앱보다 좁아져 가격과 단추가 잘린다. 화면 폭 그대로 그린다
            .requiredWidth(LocalConfiguration.current.screenWidthDp.dp)
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            }
            .background(palette.windowBackground)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    append(coin.nameKo)
                    if (showTimeframe) withStyle(SpanStyle(color = CAPTURE_RED)) { append("  " + AzitPost.barLabel(data.timeframe)) }
                },
                Modifier.weight(1f), color = palette.textPrimary,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
            )
            Text(
                "${FormatUtils.formatPrice(data.price, exchange)} · ${data.takenAt}",
                color = palette.textSecondary, style = NumericPriceStyle.copy(fontSize = 11.sp)
            )
        }
        CompositionLocalProvider(LocalCaptureLabel provides CAPTURE_RED) { content() }
    }
}

/** 밝은 바탕과 어두운 바탕에서 모두 읽히는 붉은색 */
private val CAPTURE_RED = Color(0xFFE5202B)

@Composable
private fun Preview(list: List<TimeframeBriefing>, files: List<File>) {
    val context = LocalContext.current
    val palette = LocalMacPalette.current
    val text = remember(list) { list.joinToString("\n\n") { AzitPost.briefingText(it.report, it.timeframe) } }
    val thumbs by produceState(emptyList<Bitmap>(), files) {
        value = withContext(Dispatchers.IO) {
            files.mapNotNull { BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inSampleSize = 4 }) }
        }
    }
    Card {
        Label("캡처 ${files.size}장")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            thumbs.forEachIndexed { i, b ->
                Image(b.asImageBitmap(), "캡처 ${i + 1}", Modifier.height(220.dp).clip(RoundedCornerShape(10.dp)))
            }
        }
    }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("본문 ${text.length}자", Modifier.weight(1f))
            PillButton("복사", false) {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("briefing", text))
                Toast.makeText(context, "복사했습니다", Toast.LENGTH_SHORT).show()
            }
        }
        Text(text, color = palette.textPrimary, style = MaterialTheme.typography.bodySmall)
    }
}

/** 올릴 코인. 지금 코인을 맨 앞에 둔다 */
@Composable
private fun CoinPicker(coin: CoinDefinition, onCoin: (CoinDefinition) -> Unit) {
    val coins = remember(coin) { (listOf(coin) + SupportedCoins.all).distinctBy { it.symbol } }
    Card {
        Label("코인")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(coins, key = { it.symbol }) { c -> ShotChip(c.nameKo, c.symbol == coin.symbol) { if (c.symbol != coin.symbol) onCoin(c) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsCard(settings: AzitSettings, coin: CoinDefinition, shots: List<AzitShot>, onShots: (List<AzitShot>) -> Unit) {
    val context = LocalContext.current
    val palette = LocalMacPalette.current
    var autoSubmit by remember { mutableStateOf(settings.autoSubmit) }
    var split by remember { mutableStateOf(settings.splitPosts) }
    var times by remember { mutableStateOf(settings.schedule) }
    var name by remember { mutableStateOf(settings.azitName) }
    fun saveTimes(v: List<AzitTime>) {
        settings.schedule = v
        times = settings.schedule
        AzitPost.syncSchedule(context)
    }
    Card {
        Label("설정")
        Toggle("자동 등록", autoSubmit) { autoSubmit = it; settings.autoSubmit = it }
        Toggle("시간봉마다 글 나누기", split) { split = it; settings.splitPosts = it }
        Label("올릴 사진 ${shots.size}장")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AzitPost.SHOTS.forEach { shot -> ShotChip(shot.label, shot in shots) { on -> onShots(if (on) shots + shot else shots - shot) } }
        }
        Label("아지트 이름")
        BasicTextField(
            value = name,
            onValueChange = { name = it; settings.azitName = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.elevatedSurface)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(12.dp)
        )
        Label("예약 시각")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            times.forEach { t ->
                PillButton("%02d:%02d %s ✕".format(t.minute / 60, t.minute % 60, SupportedCoins.bySymbol(t.symbol).nameKo), false) { saveTimes(times - t) }
            }
            if (times.size < AzitSettings.MAX_TIMES) PillButton("${coin.nameKo} 시각 추가", false) {
                TimePickerDialog(context, { _, h, min ->
                    val minute = h * 60 + min
                    saveTimes(times.filter { it.minute != minute } + AzitTime(minute, coin.symbol))
                }, 9, 0, true).show()
            }
        }
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalMacPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.windowSurface)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = LocalMacPalette.current.textSecondary, style = MaterialTheme.typography.labelMedium)

@Composable
private fun Progress(label: String, value: Float) {
    val palette = LocalMacPalette.current
    Text(label, color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
    LinearProgressIndicator(progress = { value }, modifier = Modifier.fillMaxWidth(), color = palette.accent, trackColor = palette.elevatedSurface)
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalMacPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
        Switch(
            checked, onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = palette.windowSurface, checkedTrackColor = palette.accent)
        )
    }
}

@Composable
private fun ShotChip(label: String, selected: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalMacPalette.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        Modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(if (selected) palette.accent.copy(alpha = 0.14f) else palette.elevatedSurface)
            .border(1.dp, if (selected) palette.accent else palette.border, shape)
            .toggleable(selected, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label, color = if (selected) palette.accent else palette.textPrimary, style = MaterialTheme.typography.bodySmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun PillButton(label: String, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalMacPalette.current
    Row(
        modifier
            .then(if (primary) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (primary) palette.accent else palette.elevatedSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label, color = if (primary) Color.White else palette.textPrimary,
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold
        )
    }
}
