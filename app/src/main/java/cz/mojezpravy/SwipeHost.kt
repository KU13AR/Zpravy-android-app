package cz.mojezpravy

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.abs

/** Sousední web pro přejetí prstem. page je null, dokud web nebyl otevřený (ukáže se jen jeho název). */
class Neighbor(val id: String, val name: String, val page: () -> SitePage?)

/**
 * Zobrazuje aktuální web a přejetím do strany přepíná na sousední.
 *
 * Gesto převezme od stránky, jen když je jasně vodorovné, nezačalo u kraje displeje (systémové Zpět),
 * stránku nejde posouvat do strany a prst není na galerii ani jiném vodorovném prvku webu.
 * Na poslední otázku odpovídá stránka přes JavaScript; dokud neodpoví, web se nepřepíná.
 */
@SuppressLint("ViewConstructor")
class SwipeHost(
    context: Context,
    private val onSwitch: (String) -> Unit,
    /** Posouvání stránky: true = čtu dál dolů, false = vracím se nahoru. */
    private val onRead: (down: Boolean) -> Unit,
) : FrameLayout(context) {
    private enum class Gesture { NONE, WATCHING, ASKING, ALLOWED, REJECTED, DRAGGING, FLUNG }

    private var page: SitePage? = null
    private var previous: Neighbor? = null
    private var next: Neighbor? = null

    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var gesture = Gesture.NONE
    private var gestureId = 0
    private var downX = 0f
    private var downY = 0f
    private var dragStartX = 0f
    private var offset = 0f
    private var velocity: VelocityTracker? = null
    /**
     * Místo, odkud se měří svislý pohyb. Posouvá se s prstem, aby zabrala i změna směru během tahu.
     * Vždy vůči displeji (rawY): stránka se při schování lišty sama posune a vůči ní by to vypadalo
     * jako tah opačným směrem, takže by lišta blikala.
     */
    private var readY = 0f
    private var readDownY = 0f
    private var lastRead: Boolean? = null
    private var lastReadChange = 0L
    private var flingDx = 0f
    private var upTime = 0L
    private var side: View? = null
    private var sideDirection = 0
    private var animator: ValueAnimator? = null

    fun bind(page: SitePage, previous: Neighbor?, next: Neighbor?) {
        this.previous = previous
        this.next = next
        if (this.page === page && page.parent === this) return
        // Po přejetí už je nový web na svém místě, neodpojovat ho (problikl by)
        if (side === page) side = null
        reset()
        this.page = page
        for (i in childCount - 1 downTo 0) if (getChildAt(i) !== page) removeViewAt(i)
        if (page.parent !== this) {
            page.detach()
            addView(page, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        page.translationX = 0f
    }

    fun release() {
        reset()
        removeAllViews()
        page = null
    }

    /** Zruší rozdělané gesto i animaci a schová sousední web. */
    private fun reset() {
        animator?.let { animator = null; it.cancel() }
        gesture = Gesture.NONE
        gestureId++
        velocity?.recycle()
        velocity = null
        offset = 0f
        page?.translationX = 0f
        removeSide()
    }

    private fun removeSide() {
        side?.let { it.translationX = 0f; if (it !== page) removeView(it) }
        side = null
        sideDirection = 0
    }

    /** Stránka si umí celé gesto vyhradit. Rozhodujeme sami, proto se zákaz ignoruje. */
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) = Unit

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (animator != null) return true
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gestureId++
                downX = ev.x
                downY = ev.y
                readY = ev.rawY
                readDownY = ev.rawY
                gesture = if (isSystemEdge(ev.x)) Gesture.REJECTED else Gesture.WATCHING
                velocity?.recycle()
                velocity = VelocityTracker.obtain()
            }
            MotionEvent.ACTION_POINTER_DOWN -> gesture = Gesture.REJECTED
            MotionEvent.ACTION_MOVE -> {
                watch(ev)
                watchReading(ev)
            }
            MotionEvent.ACTION_UP -> {
                watchReading(ev)
                velocity?.addMovement(ev)
                release(ev)
                return false
            }
            MotionEvent.ACTION_CANCEL -> gesture = Gesture.NONE
        }
        velocity?.addMovement(ev)
        if (gesture != Gesture.ALLOWED) return false
        gesture = Gesture.DRAGGING
        dragStartX = ev.x
        return true
    }

    /** Je tah od dotyku po zvednutí prstu dost dlouhý nebo rychlý na přepnutí webu? */
    private fun isSwitch(ev: MotionEvent): Boolean {
        val dx = ev.x - downX
        val v = velocity?.apply { computeCurrentVelocity(1000) }?.xVelocity ?: 0f
        if (v * dx < 0 && abs(v) > RETURN_SPEED * density) return false
        // Průměrná rychlost pro případ, že z krátkého tahu přišlo jen pár bodů
        val average = dx * 1000 / (ev.eventTime - ev.downTime).coerceAtLeast(1)
        val fast = maxOf(abs(v), abs(average)) > FLING_SPEED * density && abs(dx) > MIN_FLING * density
        return fast || abs(dx) > width * FAR
    }

    /** Prst se zvedl dřív, než stránka odpověděla: přepnutí se dokončí, až když odpoví. */
    private fun release(ev: MotionEvent) {
        watch(ev)
        val before = gesture
        gesture = Gesture.NONE
        if (!isSwitch(ev)) return
        flingDx = ev.x - downX
        upTime = ev.eventTime
        if (before == Gesture.ALLOWED) completeFling() else if (before == Gesture.ASKING) gesture = Gesture.FLUNG
    }

    private fun completeFling() {
        gesture = Gesture.NONE
        val neighbor = (if (flingDx < 0) next else previous) ?: return
        dragTo(flingDx.coerceIn(-MIN_FLING * density, MIN_FLING * density))
        settle(commit = neighbor)
    }

    private fun answered(usesSwipe: Boolean) {
        when (gesture) {
            Gesture.ASKING -> gesture = if (usesSwipe) Gesture.REJECTED else Gesture.ALLOWED
            Gesture.FLUNG ->
                if (!usesSwipe && SystemClock.uptimeMillis() - upTime < MAX_ANSWER_MS) completeFling() else gesture = Gesture.NONE
            else -> Unit
        }
    }

    private fun watch(ev: MotionEvent) {
        if (gesture != Gesture.WATCHING && gesture != Gesture.ASKING) return
        val dx = ev.x - downX
        val dy = ev.y - downY
        // Svislý nebo šikmý pohyb patří stránce
        if (abs(dy) > slop && abs(dx) < 2 * abs(dy)) {
            gesture = Gesture.REJECTED
            return
        }
        if (gesture == Gesture.ASKING || abs(dx) < slop * 1.5f) return
        if (abs(dx) < 2 * abs(dy)) return
        val current = page
        val web = current?.web
        gesture = when {
            web == null -> Gesture.REJECTED
            // Dlouhé podržení před tažením = označování textu
            ev.eventTime - ev.downTime > ViewConfiguration.getLongPressTimeout() -> Gesture.REJECTED
            web.failure != null -> Gesture.ALLOWED
            web.horizontalRoom(if (dx < 0) 1 else -1) > 4 * density -> Gesture.REJECTED
            else -> {
                val id = gestureId
                web.usesHorizontalSwipe(downX, downY) { uses -> if (id == gestureId) answered(uses) }
                Gesture.ASKING
            }
        }
    }

    /** Svislé posouvání stránky schovává a vysouvá horní lištu. */
    private fun watchReading(ev: MotionEvent) {
        if (ev.pointerCount > 1 || abs(ev.rawY - readDownY) < abs(ev.x - downX)) return
        val dy = ev.rawY - readY
        if (abs(dy) < READ_DISTANCE * density) return
        val down = dy < 0
        // Než se lišta po změně usadí, směr se znovu nemění
        if (down != lastRead && ev.eventTime - lastReadChange < READ_PAUSE_MS) return
        readY = ev.rawY
        // Krátkou stránku není kam posouvat, tam lišta zůstane
        if (down && page?.web?.canScrollVertically(1) != true) return
        if (down != lastRead) {
            lastRead = down
            lastReadChange = ev.eventTime
        }
        onRead(down)
    }

    /** Pruh u kraje displeje, kde systém čeká gesto Zpět. */
    private fun isSystemEdge(x: Float): Boolean {
        val insets = ViewCompat.getRootWindowInsets(this)?.getInsets(WindowInsetsCompat.Type.systemGestures()) ?: return false
        return x < insets.left || x > width - insets.right
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (animator != null) return true
        if (gesture != Gesture.DRAGGING) {
            // Dotyk na prázdném místě (chybová obrazovka) si nikdo nevzal, sledujeme ho dál tady
            if (ev.actionMasked != MotionEvent.ACTION_DOWN) onInterceptTouchEvent(ev)
            return true
        }
        velocity?.addMovement(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> dragTo(ev.x - dragStartX)
            MotionEvent.ACTION_UP -> finish(ev)
            MotionEvent.ACTION_CANCEL -> settle(commit = null)
        }
        return true
    }

    private fun dragTo(dx: Float) {
        val direction = if (dx < 0) 1 else -1
        val neighbor = if (direction > 0) next else previous
        if (sideDirection != direction) {
            removeSide()
            sideDirection = direction
            side = neighbor?.let { it.page()?.also { p -> p.detach() } ?: placeholder(it.name) }
                ?.also { addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }
        }
        // Na kraji seznamu stránka jen trochu povolí a vrátí se
        place(if (neighbor == null) dx * 0.2f else dx.coerceIn(-width.toFloat(), width.toFloat()))
    }

    private fun place(x: Float) {
        offset = x
        page?.translationX = x
        side?.translationX = x + sideDirection * width
    }

    private fun finish(ev: MotionEvent) {
        val dx = ev.x - downX
        val neighbor = if (dx < 0) next else previous
        if (neighbor == null || !isSwitch(ev)) return settle(commit = null)
        // Tah mohl být tak krátký, že se stránka ještě nepohnula
        if (offset * dx <= 0) dragTo(dx.coerceIn(-MIN_FLING * density, MIN_FLING * density))
        settle(commit = neighbor)
    }

    /** Dojede na sousední web, nebo se vrátí zpátky (commit = null). */
    private fun settle(commit: Neighbor?) {
        gesture = Gesture.NONE
        val target = if (commit != null) -sideDirection * width.toFloat() else 0f
        animator = ValueAnimator.ofFloat(offset, target).apply {
            duration = 200
            interpolator = DecelerateInterpolator()
            addUpdateListener { place(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (animator !== animation) return // zrušeno přes reset()
                    animator = null
                    if (commit != null) onSwitch(commit.id) else reset()
                }
            })
            start()
        }
    }

    private companion object {
        const val FLING_SPEED = 600 // dp/s
        const val RETURN_SPEED = 300 // dp/s zpátky = rozmyšleno
        const val FAR = 0.35f // podíl šířky, od kterého se přepne i bez švihnutí
        const val MIN_FLING = 24 // dp
        const val READ_DISTANCE = 24 // dp
        const val READ_PAUSE_MS = 250
        const val MAX_ANSWER_MS = 700
    }

    private fun placeholder(name: String) = TextView(context).apply {
        text = name
        textSize = 22f
        gravity = Gravity.CENTER
        setTextColor(if (Appearance.dark) Color.LTGRAY else Color.DKGRAY)
        setBackgroundColor(if (Appearance.dark) context.getColor(R.color.dark_background) else Color.WHITE)
    }
}
