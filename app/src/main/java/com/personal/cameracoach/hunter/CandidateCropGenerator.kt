package com.personal.cameracoach.hunter

import com.personal.cameracoach.director.DetectedSubject
import com.personal.cameracoach.director.NormalizedRect
import com.personal.cameracoach.director.PortalBounds

/**
 * Generates 6–8 smart candidate sub-crops (1.3x–2.4x tighter) anchored around detected subjects,
 * rule-of-thirds offsets, portal slices, and clean detail crops. Always returns clamped `0..1`
 * rectangles even when the room has no detected objects or portals.
 */
object CandidateCropGenerator {

    fun generateInstantCandidates(
        subjects: List<DetectedSubject>,
        portal: PortalBounds?,
        maxZoomRatio: Float = 3.0f
    ): List<CandidateCrop> {
        val safeMax = maxZoomRatio.coerceAtLeast(1.4f)
        val out = ArrayList<CandidateCrop>(8)

        val primary = subjects.maxByOrNull { it.box.area * it.confidence }
        if (primary != null) {
            val b = primary.box
            // 1. Tight rule-of-thirds left anchor (~1.7x)
            out.add(cropAround(b.centerX + 0.08f, b.centerY, zoom = 1.7f.coerceAtMost(safeMax), id = "s_left", tag = "Tight Thirds"))
            // 2. Tight rule-of-thirds right anchor (~1.7x)
            out.add(cropAround(b.centerX - 0.08f, b.centerY, zoom = 1.7f.coerceAtMost(safeMax), id = "s_right", tag = "Tight Thirds"))
            // 3. Clean breathing frame (~1.4x)
            out.add(cropAround(b.centerX, b.centerY, zoom = 1.4f.coerceAtMost(safeMax), id = "s_clean", tag = "Clean Frame"))
            // 4. Intimate detail (~2.2x)
            out.add(cropAround(b.centerX, b.centerY - b.height * 0.08f, zoom = 2.2f.coerceAtMost(safeMax), id = "s_detail", tag = "Detail"))
        }

        if (portal != null) {
            val cx = (portal.left + portal.right) * 0.5f
            val cy = (portal.top + portal.bottom) * 0.5f
            val span = maxOf(portal.right - portal.left, portal.bottom - portal.top).coerceIn(0.42f, 0.90f)
            val z = (1f / span).coerceIn(1.3f, minOf(2.4f, safeMax))
            out.add(cropAround(cx, cy, zoom = z, id = "portal_slice", tag = "Portal"))
        }

        // Classic negative-space / composition slices so every scene gets 6–8 diverse options.
        val fallbacks = listOf(
            Triple(0.38f, 0.42f, 1.5f) to "Clean Frame",
            Triple(0.62f, 0.42f, 1.5f) to "Tight Thirds",
            Triple(0.50f, 0.50f, 1.35f) to "Wide Balance",
            Triple(0.50f, 0.44f, 1.9f) to "Detail",
            Triple(0.35f, 0.58f, 2.0f) to "Detail",
            Triple(0.65f, 0.58f, 2.0f) to "Detail"
        )
        var idx = 0
        for ((triple, tag) in fallbacks) {
            if (out.size >= 8) break
            val z = triple.third.coerceIn(1.3f, safeMax)
            val candidate = cropAround(triple.first, triple.second, zoom = z, id = "fb_${idx++}", tag = tag)
            if (out.none { it.rect.iou(candidate.rect) > 0.72f }) {
                out.add(candidate)
            }
        }

        return out.take(8)
    }

    /**
     * Generates the 3 zoom candidates (`1.0x`, `1.5x`, `2.0x`) for each 360° Room Scout keyframe.
     */
    fun generateScoutZoomCrops(baseId: String, hasPortal: Boolean, maxZoomRatio: Float = 3.0f): List<CandidateCrop> {
        val safeMax = maxZoomRatio.coerceAtLeast(1.0f)
        val crops = mutableListOf(
            CandidateCrop(
                id = "${baseId}_1x",
                rect = NormalizedRect(0f, 0f, 1f, 1f),
                zoomRatio = 1.0f,
                styleTag = if (hasPortal) "Portal" else "Wide"
            ),
            cropAround(0.5f, 0.48f, zoom = 1.5f.coerceAtMost(safeMax), id = "${baseId}_15x", tag = "Clean Frame"),
            cropAround(0.5f, 0.45f, zoom = 2.0f.coerceAtMost(safeMax), id = "${baseId}_2x", tag = "Detail")
        )
        return crops
    }

    /**
     * Creates a square-aspect-preserving normalized rectangle zoomed by [zoom] around `(cx, cy)`,
     * shifting cleanly inside `[0, 1]` without clipping width/height.
     */
    fun cropAround(cx: Float, cy: Float, zoom: Float, id: String, tag: String): CandidateCrop {
        val z = zoom.coerceIn(1.0f, 3.0f)
        val size = (1f / z).coerceIn(0.30f, 1.0f)
        val half = size * 0.5f
        val safeCx = cx.coerceIn(half, 1f - half)
        val safeCy = cy.coerceIn(half, 1f - half)
        val rect = NormalizedRect(
            left = safeCx - half,
            top = safeCy - half,
            right = safeCx + half,
            bottom = safeCy + half
        ).clamped()
        return CandidateCrop(id = id, rect = rect, zoomRatio = kotlin.math.round(z * 10f) / 10f, styleTag = tag)
    }
}
