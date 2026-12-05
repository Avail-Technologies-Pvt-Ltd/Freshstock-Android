package com.freshstock.pos.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

private const val DEFAULT_G2_SMOOTHING = 0.60f

/**
 * Computed G2 curvature-continuous corner geometry for a quarter-turn corner of radius [r].
 *
 * The straight edge transitions at distance [p] from the sharp corner vertex along a cubic Bezier
 * whose first three control points (P0, P1, P2) are collinear along the straight edge so initial
 * curvature kappa(0) == 0 (exact G2 continuity with the straight line), and whose terminal point P3
 * meets a circular arc of radius [r] with exact tangent alignment and terminal curvature kappa(1) == 1/r.
 */
data class G2CornerGeometry(
    val r: Float,
    val p: Float,
    val y1: Float,
    val y2: Float,
    val xA: Float,
    val yA: Float,
    val phi1Deg: Float,
    val effectiveSmoothing: Float
)

fun computeG2CornerGeometry(
    radius: Float,
    maxExtent: Float,
    requestedSmoothing: Float = DEFAULT_G2_SMOOTHING
): G2CornerGeometry {
    val r = radius.coerceAtLeast(0f).coerceAtMost(maxExtent)
    if (r <= 0.5f || maxExtent <= 0.5f) {
        return G2CornerGeometry(r = 0f, p = 0f, y1 = 0f, y2 = 0f, xA = 0f, yA = r, phi1Deg = 0f, effectiveSmoothing = 0f)
    }

    val targetS = requestedSmoothing.coerceIn(0f, 0.72f)
    val maxS = ((maxExtent / r) - 1f).coerceAtLeast(0f)
    val effectiveS = min(targetS, maxS)

    // When container dimensions force pill/circle geometry (maxExtent ~= r), yield a clean circular quadrant.
    if (effectiveS < 0.04f) {
        return G2CornerGeometry(r = r, p = r, y1 = r, y2 = r, xA = 0f, yA = r, phi1Deg = 0f, effectiveSmoothing = 0f)
    }

    val phi1Deg = 45f * effectiveS
    val phi1Rad = phi1Deg * (PI / 180.0)
    val cosPhi = cos(phi1Rad).toFloat()
    val sinPhi = sin(phi1Rad).toFloat()

    val xA = r * (1f - cosPhi)
    val yA = r * (1f - sinPhi)

    // Exact tangent alignment to arc at angle phi1 requires P3 - P2 || (sin(phi1), -cos(phi1))
    val l2 = r * tan(phi1Rad / 2.0).toFloat()
    val y2 = yA + l2 * cosPhi

    // Exact curvature match kappa(1) == 1/r requires 2 * l1 * sin(phi1) / (3 * l2^2) == 1/r
    val l1 = (3f * l2 * l2) / (2f * r * sinPhi)
    val y1 = y2 + l1

    // Extend straight-line cubic handle smoothly up to p = (1 + effectiveS) * r (clamped to maxExtent)
    val p = maxOf(y1 + l1 * 0.55f, min(r * (1f + effectiveS), maxExtent))

    return G2CornerGeometry(
        r = r,
        p = p,
        y1 = y1,
        y2 = y2,
        xA = xA,
        yA = yA,
        phi1Deg = phi1Deg,
        effectiveSmoothing = effectiveS
    )
}

/**
 * Apple-style G2 curvature-continuous ("squircle") corner shape compatible with Material 3
 * [CornerBasedShape] slots (cards, buttons, text fields, sheets, dialogs, pills).
 */
class ContinuousRoundedCornerShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
    val smoothing: Float = DEFAULT_G2_SMOOTHING
) : CornerBasedShape(
    topStart = topStart,
    topEnd = topEnd,
    bottomEnd = bottomEnd,
    bottomStart = bottomStart
) {
    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection
    ): Outline {
        if (topStart + topEnd + bottomEnd + bottomStart == 0.0f) {
            return Outline.Rectangle(size.toRect())
        }

        val isLtr = layoutDirection == LayoutDirection.Ltr
        val tlR = if (isLtr) topStart else topEnd
        val trR = if (isLtr) topEnd else topStart
        val brR = if (isLtr) bottomEnd else bottomStart
        val blR = if (isLtr) bottomStart else bottomEnd

        val w = size.width
        val h = size.height

        fun availAlong(rSelf: Float, rNeighbor: Float, sideLen: Float): Float {
            val sum = rSelf + rNeighbor
            return if (sum <= 0f) sideLen else sideLen * (rSelf / sum)
        }

        val tlGeom = computeG2CornerGeometry(
            radius = tlR,
            maxExtent = min(availAlong(tlR, trR, w), availAlong(tlR, blR, h)),
            requestedSmoothing = smoothing
        )
        val trGeom = computeG2CornerGeometry(
            radius = trR,
            maxExtent = min(availAlong(trR, tlR, w), availAlong(trR, brR, h)),
            requestedSmoothing = smoothing
        )
        val brGeom = computeG2CornerGeometry(
            radius = brR,
            maxExtent = min(availAlong(brR, blR, w), availAlong(brR, trR, h)),
            requestedSmoothing = smoothing
        )
        val blGeom = computeG2CornerGeometry(
            radius = blR,
            maxExtent = min(availAlong(blR, brR, w), availAlong(blR, tlR, h)),
            requestedSmoothing = smoothing
        )

        val path = Path().apply {
            // Start on left edge entering Top-Left corner
            moveTo(0f, tlGeom.p)

            addG2Corner(
                vertex = Offset(0f, 0f),
                eIn = Offset(0f, -1f),
                eOut = Offset(1f, 0f),
                startAngleDeg = 180f,
                geom = tlGeom
            )

            // Top straight edge -> Top-Right corner
            lineTo(w - trGeom.p, 0f)
            addG2Corner(
                vertex = Offset(w, 0f),
                eIn = Offset(1f, 0f),
                eOut = Offset(0f, 1f),
                startAngleDeg = 270f,
                geom = trGeom
            )

            // Right straight edge -> Bottom-Right corner
            lineTo(w, h - brGeom.p)
            addG2Corner(
                vertex = Offset(w, h),
                eIn = Offset(0f, 1f),
                eOut = Offset(-1f, 0f),
                startAngleDeg = 0f,
                geom = brGeom
            )

            // Bottom straight edge -> Bottom-Left corner
            lineTo(blGeom.p, h)
            addG2Corner(
                vertex = Offset(0f, h),
                eIn = Offset(-1f, 0f),
                eOut = Offset(0f, -1f),
                startAngleDeg = 90f,
                geom = blGeom
            )

            close()
        }

        return Outline.Generic(path)
    }

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize
    ) = ContinuousRoundedCornerShape(
        topStart = topStart,
        topEnd = topEnd,
        bottomEnd = bottomEnd,
        bottomStart = bottomStart,
        smoothing = smoothing
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ContinuousRoundedCornerShape) return false
        return topStart == other.topStart &&
            topEnd == other.topEnd &&
            bottomEnd == other.bottomEnd &&
            bottomStart == other.bottomStart &&
            smoothing == other.smoothing
    }

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        result = 31 * result + smoothing.hashCode()
        return result
    }

    override fun toString(): String =
        "ContinuousRoundedCornerShape(topStart=$topStart, topEnd=$topEnd, bottomEnd=$bottomEnd, bottomStart=$bottomStart, smoothing=$smoothing)"
}

private fun Path.addG2Corner(
    vertex: Offset,
    eIn: Offset,
    eOut: Offset,
    startAngleDeg: Float,
    geom: G2CornerGeometry
) {
    if (geom.r <= 0.5f) {
        lineTo(vertex.x, vertex.y)
        return
    }

    fun pt(alongInBack: Float, alongOut: Float): Offset = Offset(
        x = vertex.x - eIn.x * alongInBack + eOut.x * alongOut,
        y = vertex.y - eIn.y * alongInBack + eOut.y * alongOut
    )

    val center = pt(geom.r, geom.r)
    val arcRect = Rect(
        left = center.x - geom.r,
        top = center.y - geom.r,
        right = center.x + geom.r,
        bottom = center.y + geom.r
    )

    if (geom.phi1Deg <= 0.01f) {
        arcTo(
            rect = arcRect,
            startAngleDegrees = startAngleDeg,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        return
    }

    // Incoming cubic (P0=pt(p,0) -> P1=pt(y1,0) -> P2=pt(y2,0) -> P3=pt(yA,xA))
    // P0, P1, P2 are strictly collinear along the straight edge so initial curvature == 0.
    val p1 = pt(geom.y1, 0f)
    val p2 = pt(geom.y2, 0f)
    val p3 = pt(geom.yA, geom.xA)
    cubicTo(p1.x, p1.y, p2.x, p2.y, p3.x, p3.y)

    // Middle constant-curvature circular arc segment
    arcTo(
        rect = arcRect,
        startAngleDegrees = startAngleDeg + geom.phi1Deg,
        sweepAngleDegrees = 90f - 2f * geom.phi1Deg,
        forceMoveTo = false
    )

    // Outgoing symmetric cubic (B=pt(xA,yA) -> Q1=pt(0,y2) -> Q2=pt(0,y1) -> Q3=pt(0,p))
    val q1 = pt(0f, geom.y2)
    val q2 = pt(0f, geom.y1)
    val q3 = pt(0f, geom.p)
    cubicTo(q1.x, q1.y, q2.x, q2.y, q3.x, q3.y)
}

fun ContinuousRoundedCornerShape(
    size: Dp,
    smoothing: Float = DEFAULT_G2_SMOOTHING
) = ContinuousRoundedCornerShape(
    topStart = CornerSize(size),
    topEnd = CornerSize(size),
    bottomEnd = CornerSize(size),
    bottomStart = CornerSize(size),
    smoothing = smoothing
)

fun ContinuousRoundedCornerShape(
    percent: Int,
    smoothing: Float = DEFAULT_G2_SMOOTHING
) = ContinuousRoundedCornerShape(
    topStart = CornerSize(percent),
    topEnd = CornerSize(percent),
    bottomEnd = CornerSize(percent),
    bottomStart = CornerSize(percent),
    smoothing = smoothing
)

fun ContinuousRoundedCornerShape(
    topStart: Dp = 0.dp,
    topEnd: Dp = 0.dp,
    bottomEnd: Dp = 0.dp,
    bottomStart: Dp = 0.dp,
    smoothing: Float = DEFAULT_G2_SMOOTHING
) = ContinuousRoundedCornerShape(
    topStart = CornerSize(topStart),
    topEnd = CornerSize(topEnd),
    bottomEnd = CornerSize(bottomEnd),
    bottomStart = CornerSize(bottomStart),
    smoothing = smoothing
)
