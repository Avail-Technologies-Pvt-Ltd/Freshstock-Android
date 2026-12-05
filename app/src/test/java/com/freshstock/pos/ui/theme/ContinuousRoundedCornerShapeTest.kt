package com.freshstock.pos.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class ContinuousRoundedCornerShapeTest {

    @Test
    fun g2CornerGeometry_satisfiesExactG2ContinuityBoundsAndCurvature() {
        val r = 24f
        val geom = computeG2CornerGeometry(radius = r, maxExtent = 100f, requestedSmoothing = 0.60f)

        // Straight edge transitions further out than r (p > y1 > y2 > yA > 0)
        assertTrue(geom.p > geom.y1)
        assertTrue(geom.y1 > geom.y2)
        assertTrue(geom.y2 > geom.yA)
        assertTrue(geom.xA > 0f)
        assertEquals(27f, geom.phi1Deg, 0.01f)

        // Verify terminal curvature at P3 equals 1/r:
        // kappa(1) = (2 * l1 * sin(phi1)) / (3 * l2^2)
        val l1 = geom.y1 - geom.y2
        val dx = geom.xA
        val dy = geom.yA - geom.y2
        val l2Sq = dx * dx + dy * dy
        val sinPhi = sin(geom.phi1Deg * PI / 180.0).toFloat()
        val kappaEnd = (2f * l1 * sinPhi) / (3f * l2Sq)
        assertTrue(abs(kappaEnd - (1f / r)) < 0.001f)
    }

    @Test
    fun g2CornerGeometry_clampsCleanlyToPillWhenMaxExtentEqualsRadius() {
        val geom = computeG2CornerGeometry(radius = 24f, maxExtent = 24f, requestedSmoothing = 0.60f)
        assertEquals(0f, geom.effectiveSmoothing, 0.001f)
        assertEquals(24f, geom.r, 0.01f)
        assertEquals(24f, geom.p, 0.01f)
    }
}
