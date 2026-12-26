package com.example.azit

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.InputMethod
import android.annotation.TargetApi
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.ContextCompat
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 사용자가 켠 접근성 권한으로 아지트 작성 화면에 글과 사진을 넣는다.
 * 아지트와 사진 선택기 화면에서만 움직이고, 예상과 다른 화면이면 그 자리에서 멈춘다.
 */
class AzitPostService : AccessibilityService() {
    private val scope = MainScope()
    private var job: Job? = null

    /** 잠겨 있어 미룬 예약을 잠금이 풀릴 때 잇는다 */
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            AzitPost.runPending(context)
        }
    }

    override fun onServiceConnected() {
        instance = this
        ContextCompat.registerReceiver(
            this, unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onDestroy() {
        instance = null
        scope.cancel()
        runCatching { unregisterReceiver(unlockReceiver) }
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    @TargetApi(33)
    private fun run(drafts: List<AzitDraft>, azitName: String, submit: Boolean) {
        if (job?.isActive == true) return
        job = scope.launch {
            softKeyboardController.showMode = SHOW_MODE_HIDDEN
            try {
                post(drafts, azitName, submit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "stopped", e)
                AzitPost.notify(this@AzitPostService, "아지트 올리기 중단", e.message ?: "알 수 없는 오류", open = false)
            } finally {
                softKeyboardController.showMode = SHOW_MODE_AUTO
            }
        }
    }

    @TargetApi(33)
    private suspend fun post(drafts: List<AzitDraft>, azitName: String, submit: Boolean) = coroutineScope {
        // 아지트를 여는 동안 사진첩에 저장한다
        val published = async {
            val from = System.currentTimeMillis()
            AzitPost.publishImages(this@AzitPostService, drafts.flatMap { it.images })
                .also { Log.i(TAG, "사진 저장 ${System.currentTimeMillis() - from}ms") }
        }
        startActivity(packageManager.getLaunchIntentForPackage(AzitPost.AZIT_PACKAGE) ?: error("아지트 앱 없음"))
        var used = 0
        drafts.forEachIndexed { i, draft ->
            val first = used
            used += draft.images.size
            fill(draft, azitName) { published.await().subList(first, first + draft.images.size) }
            val count = if (drafts.size > 1) " ${i + 1}/${drafts.size}" else ""
            if (submit) {
                // 누르기 전에 적어 둔다. 결과를 못 봐도 같은 글이 두 번 올라가지 않게
                AzitSettings(this@AzitPostService).markPosted(draft.symbol)
                click(await("등록 단추") { id("write-submit-button")?.takeIf { it.isEnabled } })
                await<AccessibilityNodeInfo>("작성 화면 닫힘", 120_000) { azit()?.takeIf { id("write-screen-root") == null } }
                if (!posted(draft.text)) {
                    AzitPost.notify(this@AzitPostService, "아지트 등록 확인 못 함$count", "아지트에서 확인", open = false)
                    return@coroutineScope
                }
            } else {
                AzitPost.notify(this@AzitPostService, "아지트 글 입력 완료$count", "확인 후 등록하기", open = false)
                if (i < drafts.lastIndex) awaitUserSubmit()
            }
        }
        if (submit) AzitPost.notify(this@AzitPostService, "아지트 등록 완료", "글 ${drafts.size}개", open = false)
    }

    @TargetApi(33)
    private suspend fun fill(draft: AzitDraft, azitName: String, photos: suspend () -> List<Long>) {
        check(draft.text.length <= BODY_LIMIT) { "본문 ${draft.text.length}자, 한도 초과" }
        // 다른 화면이 열려 있으면 하단 탭이 보일 때까지 뒤로 간다
        await("아지트 열기", 15_000) { azit() }
        for (i in 0 until 6) {
            val found = poll(1_200) { id("write-screen-root") ?: id("common-write-tab") ?: id("back-button") }
            if (found?.isId("back-button") == true) {
                // 글 보기 같은 안쪽 화면. 기다리지 않고 나가되, 닫힌 것을 본 뒤에 다음으로 간다
                performGlobalAction(GLOBAL_ACTION_BACK)
                poll(1_000) { azit()?.takeIf { id("back-button") == null } }
                continue
            }
            check(found?.isId("write-screen-root") != true) { "작성 중인 글 있음" }
            if (found != null) break
            check(azit() != null) { "아지트 화면 아님" }
            // 홈 피드가 내려가 있으면 하단 탭이 숨는다. 이때 뒤로 가면 앱을 나가므로 아래로 쓸어 되살린다
            if (id("feed-home-screen-root") != null) swipeDown() else performGlobalAction(GLOBAL_ACTION_BACK)
        }
        click(await("작성 단추") { id("common-write-tab") })
        await("작성 화면") { id("write-screen-root") }

        click(await("아지트 선택") { id("write-azit-select-button") })
        // 목록이 이어서 채워지는 중일 수 있어 두 번 연달아 같은 줄 수일 때 읽는다
        var rows = 0
        val names = await("아지트 목록") {
            val all = nodes().filter { it.isId("write-azit-select-item-name") }
            val settled = all.isNotEmpty() && all.size == rows
            rows = all.size
            if (settled) all.filter { it.text?.toString() == azitName } else null
        }
        check(names.size == 1) { "'$azitName' 아지트 ${names.size}개" }
        click(names.single())
        await("아지트 선택 확인") {
            id("write-azit-select-button")?.takeIf { b -> nodes(b).any { it.text?.toString() == azitName } }
        }

        if (draft.images.isNotEmpty()) attach(photos())

        // 본문 칸은 접근성 요소로 드러나지 않아 입력 연결로 넣고, 남은 글자 수로 확인한다
        // 연결이 막 바뀌는 때 넣은 글은 사라질 수 있다. 한 글자도 안 들어갔을 때만 다시 넣는다
        for (i in 0 until 4) {
            tap(await("본문 칸") { id("write-body-input") })
            val input = poll(1_500) {
                inputMethod?.takeIf { it.currentInputStarted && it.currentInputEditorInfo?.packageName == AzitPost.AZIT_PACKAGE }
                    ?.currentInputConnection
            } ?: continue
            input.commitText(draft.text, 1, null)
            if (poll(2_000) { bodyUsed()?.takeIf { it > 0 } } != null) break
            Log.w(TAG, "본문 다시 넣기")
        }
        await("본문 입력 확인") { bodyUsed()?.takeIf { it in draft.text.length * 9 / 10..draft.text.length * 11 / 10 } }
    }

    /** 본문에 들어간 글자 수. 아지트가 보여 주는 남은 글자 수로 센다 */
    private fun bodyUsed(): Int? =
        id("write-body-counter-label")?.text?.toString()?.filter(Char::isDigit)?.toIntOrNull()?.let { BODY_LIMIT - it }

    /** 본문이 길면 사진 줄이 화면 밖으로 밀리므로 본문보다 먼저 붙인다 */
    private suspend fun attach(taken: List<Long>) {
        click(await("갤러리 단추") { id("write-gallery-button") })
        // 개인 사진이 섞이면 안 된다. 날짜와 시각이 방금 저장한 캡처와 같고, 그런 사진이 하나뿐일 때만 누른다.
        val want = taken.map(::photoStamp)
        val mine = {
            val cells = nodes(picker()).mapNotNull { n -> photoStamp(n.contentDescription?.toString().orEmpty())?.let { it to n } }
            want.indices.mapNotNull { i ->
                cells.getOrNull(i)?.takeIf { it.first == want[i] && cells.count { c -> c.first == want[i] } == 1 }?.second
            }.takeIf { it.size == want.size }
        }
        await("사진 ${want.size}장 찾기") { mine() }.forEach(::click)
        // 고른 수가 정확히 맞고, 누르는 사이 목록이 바뀌지 않았는지 본다
        await("고른 사진 확인") {
            mine()?.takeIf { nodes(picker()).any { it.text?.toString() == "${want.size}" } }
        }
        click(await("사진 추가 단추") { nodes(picker()).firstOrNull { ADD_LABEL.matches(it.label()) } })
        await("사진 첨부", 30_000) {
            id("write-media-counter-label")?.takeIf { it.text?.toString()?.substringBefore('/')?.trim() == "${taken.size}" }
        }
    }

    /** 아지트는 작성 화면을 먼저 닫고 뒤에서 올린다. 피드를 새로 고쳐 방금 글이 보일 때만 올라간 것으로 본다. */
    private suspend fun posted(text: String): Boolean {
        val from = System.currentTimeMillis()
        repeat(20) {
            val card = poll(3_000) {
                nodes().firstOrNull { it.isId("feed-azit-card-body-label") && sameHead(it.text?.toString().orEmpty(), text) }
            }
            if (card != null) {
                Log.i(TAG, "피드 확인 ${System.currentTimeMillis() - from}ms")
                return true
            }
            if (azit() == null) return false // 아지트를 떠났으면 다른 앱 화면을 쓸지 않는다
            if (id("feed-home-screen-root") != null) swipeDown(0.78f) else id("common-home-tab")?.let(::click)
        }
        return false
    }

    /** 사용자가 등록해 작성 화면이 닫힐 때까지 기다린다. 아지트를 떠나면 남은 글은 멈춘다. */
    private suspend fun awaitUserSubmit() {
        val end = System.currentTimeMillis() + 10 * 60_000L
        while (System.currentTimeMillis() < end) {
            delay(500)
            val pkg = rootInActiveWindow?.packageName?.toString() ?: continue
            if (pkg == AzitPost.AZIT_PACKAGE && id("write-screen-root") == null) return
            check(pkg == AzitPost.AZIT_PACKAGE || pkg == PICKER_PACKAGE || pkg == "com.android.systemui") { "아지트를 벗어남" }
        }
        error("등록 대기 시간 초과")
    }

    // ---- 화면 읽기와 누르기 ----

    private suspend fun <T : Any> await(what: String, timeoutMs: Long = 8_000, find: () -> T?): T {
        val from = System.currentTimeMillis()
        val found = checkNotNull(poll(timeoutMs, find)) { "$what 실패" }
        Log.i(TAG, "$what ${System.currentTimeMillis() - from}ms")
        return found
    }

    /** 나타나는 즉시 돌려주고, 시간이 지나면 null */
    private suspend fun <T : Any> poll(timeoutMs: Long, find: () -> T?): T? {
        val end = System.currentTimeMillis() + timeoutMs
        while (true) {
            if (Build.VERSION.SDK_INT >= 33) clearCache()
            find()?.let { return it }
            if (System.currentTimeMillis() >= end) return null
            delay(16)
        }
    }

    /** 화면을 한 번에 넉넉히 읽어 온다. 하나씩 물으면 그만큼 느리다 */
    private fun root() =
        if (Build.VERSION.SDK_INT >= 33) getRootInActiveWindow(AccessibilityNodeInfo.FLAG_PREFETCH_DESCENDANTS_HYBRID) else rootInActiveWindow

    private fun azit() = root()?.takeIf { it.packageName == AzitPost.AZIT_PACKAGE }

    private fun picker() = root()?.takeIf { it.packageName == PICKER_PACKAGE }

    private fun nodes(root: AccessibilityNodeInfo? = azit()): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        fun walk(n: AccessibilityNodeInfo) {
            out += n
            for (i in 0 until n.childCount) n.getChild(i)?.let(::walk)
        }
        root?.let(::walk)
        return out
    }

    private fun AccessibilityNodeInfo.isId(id: String) = viewIdResourceName?.substringAfter(":id/") == id

    private fun AccessibilityNodeInfo.label() = (text ?: contentDescription ?: "").toString().trim()

    private fun id(id: String) = nodes().firstOrNull { it.isId(id) }

    private fun click(node: AccessibilityNodeInfo) {
        val target = generateSequence(node) { it.parent }.firstOrNull { it.isClickable }
        if (target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) != true) tap(node)
    }

    private fun tap(node: AccessibilityNodeInfo) {
        val r = Rect().also(node::getBoundsInScreen)
        gesture(Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }, 60)
    }

    private fun swipeDown(to: Float = 0.6f) {
        val m = resources.displayMetrics
        gesture(Path().apply {
            moveTo(m.widthPixels / 2f, m.heightPixels * 0.4f)
            lineTo(m.widthPixels / 2f, m.heightPixels * to)
        }, 250)
    }

    private fun gesture(path: Path, ms: Long) = dispatchGesture(
        GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, ms)).build(), null, null
    )

    companion object {
        private const val TAG = "AzitPost"
        private const val PICKER_PACKAGE = "com.google.android.photopicker"
        private const val BODY_LIMIT = 20_000
        private val ADD_LABEL = Regex("""(추가|완료|Add|Done)\s*(\(?\d+\)?)?""")
        // \b 는 안드로이드에서 한글도 낱말로 봐 "16:26에"에 맞지 않는다. 숫자가 이어지는지만 본다
        private val PHOTO_TIME = Regex("""(\d{4})\D+(\d{1,2})\D+(\d{1,2})\D+(\d{1,2}):(\d{2})(?!\d)""")

        private var instance: AzitPostService? = null

        /** 사진 선택기 이름표("2026. 12. 26. 11:10에 촬영한 사진")의 날짜와 시각. 12시간 표시와도 맞게 시는 12로 나눈 나머지 */
        fun photoStamp(label: String): List<Int>? = PHOTO_TIME.find(label)?.groupValues?.drop(1)?.map(String::toInt)
            ?.let { (y, m, d, h, min) -> listOf(y, m, d, h % 12, min) }

        fun photoStamp(time: Long): List<Int> = Calendar.getInstance().apply { timeInMillis = time }.let {
            listOf(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH), it.get(Calendar.HOUR), it.get(Calendar.MINUTE))
        }

        /** 피드는 본문 앞부분만 보여 준다. 첫 80자에 가격이 들어 있어 예전 글과 구분된다 */
        fun sameHead(card: String, text: String): Boolean {
            val head = text.filterNot(Char::isWhitespace).take(80)
            return head.isNotEmpty() && card.filterNot(Char::isWhitespace).startsWith(head)
        }

        fun start(context: Context, drafts: List<AzitDraft>, azitName: String, submit: Boolean) {
            val service = instance
            when {
                Build.VERSION.SDK_INT < 33 -> AzitPost.notify(context, "아지트 올리기 중단", "안드로이드 13 이상 필요", open = false)
                service == null -> AzitPost.notify(context, "아지트 올리기 중단", "접근성 권한 다시 켜기", open = false)
                else -> service.run(drafts, azitName, submit)
            }
        }
    }
}
