// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.*

internal const val PILL_FLASH_MILLIS=180
internal const val PILL_SHELL_DAMPING=.30f
internal const val PILL_HEAD_DAMPING=.57f
internal const val PILL_TAIL_DAMPING=.47f

internal data class PillVisualGeometry(val capsule: Rect,val inflationCenterX: Float,val inflationWidth: Float)

/** One frame supplies both shapes: the outer bulge cannot jump ahead to a target tab. */
internal fun pillVisualGeometry(width: Float,height: Float,slots: Int,inset: Float,
    head: Float,tail: Float,squash: Float): PillVisualGeometry {
    val capsule=elasticCapsuleRect(width,height,slots,inset,head,tail,squash)
    val slot=(width-2*inset)/slots.coerceAtLeast(1)
    return PillVisualGeometry(capsule,capsule.center.x,maxOf(slot,capsule.width*1.2f))
}

/** Fast leading edge and slower trailing edge form a travelling elastic body. */
internal fun elasticCapsuleRect(width: Float,height: Float,slots: Int,inset: Float,
    head: Float,tail: Float,squash: Float): Rect {
    val slot=(width-2*inset)/slots.coerceAtLeast(1)
    // Build 180: soft limits instead of hard ones. A hard limit held the stretch at its ceiling for a few frames
    // (the capsule stood still in the middle of its motion), and abs() turned every reversal into a kink.
    val stretch=softCeiling(smoothAbs(head-tail)*.72f,.78f)
    val pressed=softRange(squash,-.22f,.14f)
    val w=(slot*.82f*(1+stretch+pressed)).coerceIn(slot*.6f,minOf(width-2*inset,slot*1.5f))
    // Build 181: a compressed body rises visibly (liquid keeps its volume), a stretched one flattens a little.
    val h=((height-2*inset)*.70f/(1+stretch*.18f+pressed*.4f)).coerceAtMost(height-2*inset-8f)
    val cx=(inset+slot*((head+tail)/2+.5f)).coerceIn(inset+w/2,width-inset-w/2)
    return Rect(cx-w/2,(height-h)/2,cx+w/2,(height+h)/2)
}

/** |x| without the kink at zero: a reversal of direction passes smoothly through rest. */
internal fun smoothAbs(x:Float,soft:Float=.02f)=sqrt(x*x+soft*soft)-soft
/** Grows like x and approaches [ceiling] without ever stopping at it. */
internal fun softCeiling(x:Float,ceiling:Float)=ceiling*tanh(x/ceiling)
/** Like x near zero, approaching [low] and [high] smoothly. */
internal fun softRange(x:Float,low:Float,high:Float)=if(x<0f) low*tanh(x/low) else high*tanh(x/high)

/**
 * Build 180 · the navigation capsule as one physical body. Before, two independent springs (a fast
 * front, a slow back), an inflation that was switched on and off and a landing impulse fired when the
 * pages had settled followed each other as stages: stretch, pause, contract, pause, bulge. Here one
 * small simulation carries everything, so every part of the motion grows out of the one before:
 *
 * - The middle is pulled towards its target like a drop through a viscous liquid (build 181): the pull grows
 *   with the distance only up to [PILL_REACH] tabs and then stays constant, against a drag proportional to
 *   the speed. A far jump therefore glides at an even speed instead of shooting off, and every jump arrives
 *   with about the same small overshoot (4–6 % of a tab) before it settles. The target itself is eased over
 *   [PILL_AIM_LAG] s, so the capsule starts with growing instead of sudden acceleration.
 * - Its length comes from its speed (a fast body is drawn long: [PILL_LEAD] · tanh(v / [PILL_LEAD_SPEED])),
 *   signed, so front and back exchange without a kink. The length follows that speed through its own
 *   small spring, so it grows and shrinks in an S-curve instead of jumping with the first frame.
 * - Its squash is a lightly damped oscillator driven by inertia: speeding up lengthens it, braking
 *   compresses it (to about 87 % of its length, taller), and it springs back past its rest length once –
 *   the landing is no longer a separate impulse. Stretch, compression, overshoot and rebound overlap, so
 *   the sequence reads as one liquid motion without a pause.
 * - The bar's bulge is a third, slower spring that follows the capsule's speed (and the finger while it
 *   holds the pages) and its squash with the same sign (build 181): the bar swells while the capsule
 *   stretches on its way (up to about 8 dp), is pressed in as the capsule is compressed on arrival (about
 *   3–4 dp) and swings back a little past rest – the whole pill moves like a liquid, a moment behind the
 *   capsule, like a shell that gives way.
 *
 * The integration runs in fixed small steps, so the result does not depend on the display's frame rate.
 * Units: positions in tabs, time in seconds.
 */
@Stable internal class PillBody(start:Float) {
    var position by mutableFloatStateOf(start); private set
    var velocity by mutableFloatStateOf(0f); private set
    var squash by mutableFloatStateOf(0f); private set
    var bulge by mutableFloatStateOf(0f); private set
    /** Counts outside pushes ([kick]) so a resting body wakes up for them. */
    var kicks by mutableIntStateOf(0); private set
    /** Signed length difference of front and back (in tabs); follows the speed with a little inertia. */
    var lead by mutableFloatStateOf(0f); private set
    private var aim=start
    private var leadSpeed=0f
    private var squashSpeed=0f
    private var bulgeSpeed=0f
    val head get()=position+lead/2
    val tail get()=position-lead/2

    private fun bulgeTarget(held:Boolean)=maxOf(PILL_BULGE_SPEED_SHARE*tanh(abs(velocity)/PILL_BULGE_SPEED),if(held) PILL_HELD_BULGE else 0f)+
        PILL_SQUASH_BULGE*squash

    fun snap(target:Float) {
        aim=target;position=target;velocity=0f;lead=0f;leadSpeed=0f;squash=0f;squashSpeed=0f;bulge=0f;bulgeSpeed=0f
    }

    /** An outside impact (a drop landing on the bar): the capsule is pressed flat and springs back. */
    fun kick(strength:Float=1f) {squashSpeed-=PILL_KICK*strength;kicks++}

    fun resting(target:Float,held:Boolean):Boolean =
        abs(target-position)<.001f && abs(target-aim)<.001f && abs(velocity)<.01f && abs(lead)<.002f && abs(leadSpeed)<.05f && abs(squash)<.002f && abs(squashSpeed)<.05f &&
            abs(bulge-bulgeTarget(held))<.003f && abs(bulgeSpeed)<.05f

    /** At rest the last invisible remainder is dropped, so the shapes take their exact resting form. */
    fun settle(target:Float,held:Boolean) {
        aim=target;position=target;velocity=0f;lead=0f;leadSpeed=0f;squash=0f;squashSpeed=0f;bulge=bulgeTarget(held);bulgeSpeed=0f
    }

    fun step(seconds:Float,target:Float,held:Boolean) {
        if(seconds<=0f) return
        val steps=ceil(seconds/PILL_STEP).toInt().coerceIn(1,64);val h=seconds/steps
        var x=position;var v=velocity;var l=lead;var s=squash;var b=bulge
        val k=PILL_STIFFNESS;val damping=2*PILL_DAMPING*sqrt(k)
        val wl=PILL_LEAD_RATE;val ws=PILL_SQUASH_RATE;val wb=PILL_BULGE_RATE
        repeat(steps) {
            // A finger moves the target smoothly already; only jumps (a tapped tab) are eased.
            aim=if(held) target else aim+(target-aim)*(h/PILL_AIM_LAG).coerceAtMost(1f)
            val a=k*PILL_REACH*tanh((aim-x)/PILL_REACH)-damping*v
            // Inertia along the direction of travel: positive while speeding up, negative while braking.
            val push=PILL_SQUASH_FORCE*tanh(a*tanh(v/PILL_SQUASH_SPEED)/PILL_SQUASH_ACCELERATION)
            val la=wl*wl*(PILL_LEAD*tanh(v/PILL_LEAD_SPEED)-l)-2*PILL_LEAD_DAMPING*wl*leadSpeed
            val sa=-ws*ws*s-2*PILL_SQUASH_DAMPING*ws*squashSpeed+push
            // The bar shares the capsule's rhythm: it swells while the body stretches and is pressed in while it is compressed.
            val goal=maxOf(PILL_BULGE_SPEED_SHARE*tanh(abs(v)/PILL_BULGE_SPEED),if(held) PILL_HELD_BULGE else 0f)+PILL_SQUASH_BULGE*s
            val ba=wb*wb*(goal-b)-2*PILL_BULGE_DAMPING*wb*bulgeSpeed
            // Semi-implicit Euler: velocities first, then positions – stable for these stiff springs at this step.
            v+=a*h;x+=v*h
            leadSpeed+=la*h;l+=leadSpeed*h
            squashSpeed+=sa*h;s+=squashSpeed*h
            bulgeSpeed+=ba*h;b+=bulgeSpeed*h
        }
        position=x;velocity=v;lead=l;squash=s;bulge=b
    }
}

internal const val PILL_STEP=1f/480f
internal const val PILL_STIFFNESS=600f
internal const val PILL_DAMPING=.6f
/** Distance (tabs) up to which the pull grows; beyond it the pull stays constant (liquid glide). */
internal const val PILL_REACH=.5f
internal const val PILL_AIM_LAG=.035f
internal const val PILL_LEAD=.55f
internal const val PILL_LEAD_SPEED=10f
internal const val PILL_LEAD_RATE=40f
internal const val PILL_LEAD_DAMPING=.85f
internal const val PILL_SQUASH_RATE=17f
internal const val PILL_SQUASH_DAMPING=.4f
internal const val PILL_SQUASH_FORCE=280f
internal const val PILL_SQUASH_ACCELERATION=300f
internal const val PILL_SQUASH_SPEED=4f
internal const val PILL_BULGE_RATE=15f
internal const val PILL_BULGE_DAMPING=.55f
internal const val PILL_BULGE_SPEED=6f
internal const val PILL_BULGE_SPEED_SHARE=.9f
internal const val PILL_HELD_BULGE=.55f
internal const val PILL_SQUASH_BULGE=3f
/** A drop landing on the bar presses the capsule by about 12 %. */
internal const val PILL_KICK=4f

/** Signed return amplitude is intentional: a damped spring crosses zero into local compression. */
@Stable internal class PillShellMotion {
    val amount=Animatable(0f)
    val landing=Animatable(0f)
    suspend fun inflate()=amount.animateTo(1f,spring(dampingRatio=.65f,stiffness=620f))
    suspend fun settle()=amount.animateTo(0f,spring(dampingRatio=PILL_SHELL_DAMPING,stiffness=330f))
    /** Build 106: an impulse instead of a jump to -16 %: the squash grows out of rest and swings back,
     * with no frame where the capsule changes size at once. */
    suspend fun land(strength:Float=1f) {
        landing.animateTo(0f,spring(dampingRatio=.38f,stiffness=430f),initialVelocity=-PILL_LANDING_IMPULSE*strength)
    }
}

/** Gives a landing squash of about 16 % (spring .38/430: peak ≈ 0.03 × the impulse). */
internal const val PILL_LANDING_IMPULSE=5.4f
/** A symbol counts as hit while the capsule's middle is this close (in slots). */
internal const val PILL_HIT_RADIUS=.3f
/** Build 156: the colour of symbols and words follows the capsule in steps of 1/16 of a tab (composing per step, not per frame). */
internal const val PILL_INK_STEPS=16f
/** A symbol's hop (spring .42/520): this impulse lifts it by one full hop height. */
internal const val PILL_HOP_VELOCITY=38f
/** A symbol the capsule only passes on its way hops lower. */
internal const val PILL_PASS_HOP=.45f

/** Draw-phase pose of a symbol that hops: up and slim while in the air, flat and wide when it lands. */
internal data class HopPose(val lift:Float,val scaleX:Float,val scaleY:Float)
internal fun hopPose(hop:Float,press:Float=1f):HopPose =
    HopPose(lift=hop.coerceAtLeast(0f),scaleX=press*(1f-.08f*hop),scaleY=press*(1f+.14f*hop))

/**
 * Build 113 · how far the outline of [shape] (a capsule of [width] × [height] px) lies inside its box
 * at [edgeDistance] px from its upper or lower edge – on the side where it lies furthest inside. A
 * label that reaches that low must stay this far from both sides to stay inside a round, cut or
 * hexagonal capsule. Cut corners recede in a straight line, all others like a circle (the most
 * receding of the convex corners the designs use).
 */
internal fun capsuleSideInset(shape: CornerBasedShape, width: Float, height: Float, density: Density, edgeDistance: Float): Float {
    val box = Size(width, height)
    val cut = shape is CutCornerShape
    return listOf(shape.topStart, shape.topEnd, shape.bottomEnd, shape.bottomStart).maxOf { corner ->
        val r = corner.toPx(box, density).coerceIn(0f, min(width, height) / 2f)
        val dy = edgeDistance.coerceAtLeast(0f)
        when {
            dy >= r -> 0f
            cut -> r - dy
            else -> r - sqrt(r * r - (r - dy) * (r - dy))
        }
    }
}

/**
 * Build 113 · one size for all labels of the pill: the largest (at most the style's own size) at which
 * every label fits on one line – measured in the selected (wider) weight, so a tap never changes the
 * size. [widthFor] gives the room a label has at a given line height (a lower label sits nearer the
 * capsule's receding lower corners); [maxHeight] is the room below the symbol. The longest word
 * decides, so "Suchen" never stands larger than "Übersicht" beside it.
 */
internal fun sharedLabelSize(measurer: TextMeasurer, labels: List<String>, style: TextStyle, maxHeight: Int,
    widthFor: (lineHeight: Int) -> Int): TextUnit {
    fun fits(label: String, size: Float): Boolean {
        val layout = measurer.measure(label, style.copy(fontSize = size.sp), maxLines = 1, softWrap = false)
        return layout.size.height <= maxHeight && layout.size.width <= widthFor(layout.size.height)
    }
    var size = style.fontSize.value
    for (label in labels) {
        if (fits(label, size)) continue
        // Largest fitting size below the current one, in steps of 0.25 sp.
        var low = 0; var high = ((size - .5f) / .25f).toInt() - 1
        if (high < 0 || !fits(label, .5f)) { size = .5f; continue }
        while (low < high) { val mid = (low + high + 1) / 2; if (fits(label, .5f + mid * .25f)) low = mid else high = mid - 1 }
        size = .5f + low * .25f
    }
    return size.sp
}
