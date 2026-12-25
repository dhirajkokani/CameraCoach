package com.personal.cameracoach.director

/**
 * Exact coordinate mapper between upright `ImageAnalysis` buffers and `PreviewView` screen pixels
 * under [androidx.camera.view.PreviewView.ScaleType.FILL_CENTER], eliminating drift between
 * 4:3 camera sensors and tall 20:9 displays on both rear and horizontally mirrored front cameras.
 */
object ViewfinderCoordinateMapper {

    data class ScreenPoint(val x: Float, val y: Float)

    data class ScreenRect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        val width: Float get() = (right - left).coerceAtLeast(0f)
        val height: Float get() = (bottom - top).coerceAtLeast(0f)
        val centerX: Float get() = (left + right) * 0.5f
        val centerY: Float get() = (top + bottom) * 0.5f
    }

    data class FillCenterTransform(
        val scaledWidth: Float,
        val scaledHeight: Float,
        val offsetX: Float,
        val offsetY: Float
    )

    /**
     * Computes the upright image dimensions after applying [rotationDegrees].
     */
    fun uprightDimensions(rawWidth: Int, rawHeight: Int, rotationDegrees: Int): Pair<Float, Float> {
        val rot = ((rotationDegrees % 360) + 360) % 360
        return if (rot == 90 || rot == 270) {
            rawHeight.toFloat() to rawWidth.toFloat()
        } else {
            rawWidth.toFloat() to rawHeight.toFloat()
        }
    }

    /**
     * Computes the scale-and-center-crop transform used by PreviewView's FILL_CENTER mode.
     */
    fun computeFillCenterTransform(
        imageWidth: Float,
        imageHeight: Float,
        viewWidth: Float,
        viewHeight: Float
    ): FillCenterTransform {
        if (imageWidth <= 0f || imageHeight <= 0f || viewWidth <= 0f || viewHeight <= 0f) {
            return FillCenterTransform(viewWidth.coerceAtLeast(0f), viewHeight.coerceAtLeast(0f), 0f, 0f)
        }
        val scale = maxOf(viewWidth / imageWidth, viewHeight / imageHeight)
        val scaledW = imageWidth * scale
        val scaledH = imageHeight * scale
        val offsetX = (viewWidth - scaledW) * 0.5f
        val offsetY = (viewHeight - scaledH) * 0.5f
        return FillCenterTransform(scaledW, scaledH, offsetX, offsetY)
    }

    /**
     * Maps a normalized point `(nx, ny)` in upright UNMIRRORED `ImageAnalysis` coordinates (0..1)
     * to exact `PreviewView` pixel coordinates under `FILL_CENTER`.
     */
    fun mapNormalizedToView(
        nx: Float,
        ny: Float,
        rawImageWidth: Int,
        rawImageHeight: Int,
        rotationDegrees: Int,
        isFrontCamera: Boolean,
        viewWidth: Float,
        viewHeight: Float
    ): ScreenPoint {
        val (uprightW, uprightH) = uprightDimensions(rawImageWidth, rawImageHeight, rotationDegrees)
        val transform = computeFillCenterTransform(uprightW, uprightH, viewWidth, viewHeight)
        val screenNormX = if (isFrontCamera) 1f - nx else nx
        return ScreenPoint(
            x = transform.offsetX + screenNormX * transform.scaledWidth,
            y = transform.offsetY + ny * transform.scaledHeight
        )
    }

    /**
     * Maps a normalized rectangle in upright UNMIRRORED `ImageAnalysis` coordinates to `PreviewView` pixels.
     */
    fun mapRectToView(
        rect: NormalizedRect,
        rawImageWidth: Int,
        rawImageHeight: Int,
        rotationDegrees: Int,
        isFrontCamera: Boolean,
        viewWidth: Float,
        viewHeight: Float
    ): ScreenRect {
        val p1 = mapNormalizedToView(
            rect.left, rect.top, rawImageWidth, rawImageHeight, rotationDegrees, isFrontCamera, viewWidth, viewHeight
        )
        val p2 = mapNormalizedToView(
            rect.right, rect.bottom, rawImageWidth, rawImageHeight, rotationDegrees, isFrontCamera, viewWidth, viewHeight
        )
        return ScreenRect(
            left = minOf(p1.x, p2.x),
            top = minOf(p1.y, p2.y),
            right = maxOf(p1.x, p2.x),
            bottom = maxOf(p1.y, p2.y)
        )
    }

    /**
     * Inverse mapping: converts a tap position in `PreviewView` pixel coordinates back into upright
     * UNMIRRORED normalized `ImageAnalysis` coordinates (0..1) for accurate tap-to-lock hit testing.
     */
    fun mapViewToNormalized(
        viewX: Float,
        viewY: Float,
        rawImageWidth: Int,
        rawImageHeight: Int,
        rotationDegrees: Int,
        isFrontCamera: Boolean,
        viewWidth: Float,
        viewHeight: Float
    ): NormalizedPoint {
        val (uprightW, uprightH) = uprightDimensions(rawImageWidth, rawImageHeight, rotationDegrees)
        val transform = computeFillCenterTransform(uprightW, uprightH, viewWidth, viewHeight)
        if (transform.scaledWidth <= 0f || transform.scaledHeight <= 0f) {
            return NormalizedPoint(0.5f, 0.5f)
        }
        val screenNormX = ((viewX - transform.offsetX) / transform.scaledWidth).coerceIn(0f, 1f)
        val ny = ((viewY - transform.offsetY) / transform.scaledHeight).coerceIn(0f, 1f)
        val rawNormX = if (isFrontCamera) 1f - screenNormX else screenNormX
        return NormalizedPoint(rawNormX, ny)
    }

    /**
     * Converts an upright unmirrored [NormalizedRect] into screen-oriented normalized coordinates
     * (mirroring horizontally only when [isFrontCamera] is true).
     */
    fun toScreenNormalized(rect: NormalizedRect, isFrontCamera: Boolean): NormalizedRect {
        if (!isFrontCamera) return rect
        return NormalizedRect(
            left = 1f - rect.right,
            top = rect.top,
            right = 1f - rect.left,
            bottom = rect.bottom
        )
    }

    /**
     * Maps a screen-oriented normalized point `(sx, sy)` (already mirrored if front camera) to view pixels.
     */
    fun mapScreenNormalizedToView(
        sx: Float,
        sy: Float,
        rawImageWidth: Int,
        rawImageHeight: Int,
        rotationDegrees: Int,
        viewWidth: Float,
        viewHeight: Float
    ): ScreenPoint = mapNormalizedToView(
        nx = sx,
        ny = sy,
        rawImageWidth = rawImageWidth,
        rawImageHeight = rawImageHeight,
        rotationDegrees = rotationDegrees,
        isFrontCamera = false,
        viewWidth = viewWidth,
        viewHeight = viewHeight
    )

    fun mapScreenRectToView(
        rect: NormalizedRect,
        rawImageWidth: Int,
        rawImageHeight: Int,
        rotationDegrees: Int,
        viewWidth: Float,
        viewHeight: Float
    ): ScreenRect = mapRectToView(
        rect = rect,
        rawImageWidth = rawImageWidth,
        rawImageHeight = rawImageHeight,
        rotationDegrees = rotationDegrees,
        isFrontCamera = false,
        viewWidth = viewWidth,
        viewHeight = viewHeight
    )
}
