package com.personal.cameracoach.director

import kotlin.math.abs

/**
 * Temporally stabilizes [SceneGeometryState] across frames using EMA smoothing, a small deadzone,
 * and sticky dropout hysteresis so portals, keystone rails, vanishing points, and gravity orbs
 * glide calmly instead of flickering or jumping on minor line-detector noise.
 */
class GeometryStabilizer(
    private val emaAlpha: Float = 0.16f,
    private val deadzone: Float = 0.022f,
    private val holdDurationMs: Long = 800L,
    private val modeHoldDurationMs: Long = 1200L
) {
    private enum class ActiveMode { NONE, PORTAL, KEYSTONE, VP, ORB }

    private var activeMode: ActiveMode = ActiveMode.NONE
    private var modeSwitchedAtMs: Long = 0L

    private var lastPortal: PortalBounds? = null
    private var portalLastSeenMs = 0L

    private var lastKeystone: KeystoneState? = null
    private var keystoneLastSeenMs = 0L

    private var lastVp: VanishingPointState? = null
    private var vpLastSeenMs = 0L

    private var lastOrb: GravityOrbState? = null
    private var orbLastSeenMs = 0L

    fun update(raw: SceneGeometryState, nowMs: Long): SceneGeometryState {
        // Portal
        val portal = if (raw.portal != null) {
            portalLastSeenMs = nowMs
            val prev = lastPortal
            val smoothed = if (prev == null) {
                raw.portal
            } else {
                PortalBounds(
                    left = smooth(prev.left, raw.portal.left),
                    top = smooth(prev.top, raw.portal.top),
                    right = smooth(prev.right, raw.portal.right),
                    bottom = smooth(prev.bottom, raw.portal.bottom),
                    confidence = raw.portal.confidence
                )
            }
            lastPortal = smoothed
            smoothed
        } else if (lastPortal != null && nowMs - portalLastSeenMs <= holdDurationMs) {
            lastPortal
        } else {
            lastPortal = null
            null
        }

        // Keystone
        val keystone = if (raw.keystone != null) {
            keystoneLastSeenMs = nowMs
            val prev = lastKeystone
            val smoothed = if (prev == null) {
                raw.keystone
            } else {
                KeystoneState(
                    leanDegrees = smooth(prev.leanDegrees, raw.keystone.leanDegrees, dz = 0.45f),
                    isVerticalLocked = raw.keystone.isVerticalLocked,
                    leftRail = smoothSegment(prev.leftRail, raw.keystone.leftRail),
                    rightRail = smoothSegment(prev.rightRail, raw.keystone.rightRail)
                )
            }
            lastKeystone = smoothed
            smoothed
        } else if (lastKeystone != null && nowMs - keystoneLastSeenMs <= holdDurationMs) {
            lastKeystone
        } else {
            lastKeystone = null
            null
        }

        // Vanishing point (extra hysteresis so intersection jumps between diagonal pairs stay calm)
        val vp = if (raw.vanishingPoint != null) {
            vpLastSeenMs = nowMs
            val prev = lastVp
            val smoothed = if (prev == null) {
                raw.vanishingPoint
            } else {
                val dx = abs(raw.vanishingPoint.point.x - prev.point.x)
                val dy = abs(raw.vanishingPoint.point.y - prev.point.y)
                val a = if (dx > 0.18f || dy > 0.18f) 0.10f else emaAlpha
                val pt = NormalizedPoint(
                    smooth(prev.point.x, raw.vanishingPoint.point.x, alpha = a),
                    smooth(prev.point.y, raw.vanishingPoint.point.y, alpha = a)
                )
                val rays = if (prev.rays.size == raw.vanishingPoint.rays.size) {
                    prev.rays.zip(raw.vanishingPoint.rays) { p, r -> smoothSegment(p, r, alpha = a) }
                } else {
                    raw.vanishingPoint.rays
                }
                VanishingPointState(
                    point = pt,
                    targetRing = raw.vanishingPoint.targetRing,
                    isAligned = raw.vanishingPoint.isAligned,
                    rays = rays
                )
            }
            lastVp = smoothed
            smoothed
        } else if (lastVp != null && nowMs - vpLastSeenMs <= holdDurationMs) {
            lastVp
        } else {
            lastVp = null
            null
        }

        // Gravity orb
        val orb = if (raw.gravityOrb != null) {
            orbLastSeenMs = nowMs
            val prev = lastOrb
            val smoothed = if (prev == null) {
                raw.gravityOrb
            } else {
                GravityOrbState(
                    orb = NormalizedPoint(
                        smooth(prev.orb.x, raw.gravityOrb.orb.x),
                        smooth(prev.orb.y, raw.gravityOrb.orb.y)
                    ),
                    targetRing = raw.gravityOrb.targetRing,
                    isAligned = raw.gravityOrb.isAligned
                )
            }
            lastOrb = smoothed
            smoothed
        } else if (lastOrb != null && nowMs - orbLastSeenMs <= holdDurationMs) {
            lastOrb
        } else {
            lastOrb = null
            null
        }

        // Active mode hysteresis: prevent flipping between Portal / Keystone / VP / Orb every tick.
        val candidateMode = when {
            portal != null -> ActiveMode.PORTAL
            keystone != null -> ActiveMode.KEYSTONE
            vp != null -> ActiveMode.VP
            orb != null -> ActiveMode.ORB
            else -> ActiveMode.NONE
        }
        val activeStillPresent = when (activeMode) {
            ActiveMode.PORTAL -> portal != null
            ActiveMode.KEYSTONE -> keystone != null
            ActiveMode.VP -> vp != null
            ActiveMode.ORB -> orb != null
            ActiveMode.NONE -> false
        }
        val chosenMode = if (
            activeMode == ActiveMode.NONE ||
            !activeStillPresent ||
            nowMs - modeSwitchedAtMs >= modeHoldDurationMs
        ) {
            if (candidateMode != activeMode) {
                activeMode = candidateMode
                modeSwitchedAtMs = nowMs
            }
            candidateMode
        } else {
            activeMode
        }

        return SceneGeometryState(
            portal = if (chosenMode == ActiveMode.PORTAL) portal else null,
            keystone = if (chosenMode == ActiveMode.KEYSTONE) keystone else null,
            vanishingPoint = if (chosenMode == ActiveMode.VP) vp else null,
            gravityOrb = if (chosenMode == ActiveMode.ORB) orb else null,
            structuralLines = raw.structuralLines,
            isFallbackCv = raw.isFallbackCv
        )
    }

    fun reset() {
        activeMode = ActiveMode.NONE
        modeSwitchedAtMs = 0L
        lastPortal = null
        lastKeystone = null
        lastVp = null
        lastOrb = null
    }

    private fun smooth(prev: Float, target: Float, alpha: Float = emaAlpha, dz: Float = deadzone): Float {
        if (abs(target - prev) < dz) return prev
        return prev + (target - prev) * alpha
    }

    private fun smoothSegment(prev: LineSegment, target: LineSegment, alpha: Float = emaAlpha): LineSegment {
        return LineSegment(
            x0 = smooth(prev.x0, target.x0, alpha),
            y0 = smooth(prev.y0, target.y0, alpha),
            x1 = smooth(prev.x1, target.x1, alpha),
            y1 = smooth(prev.y1, target.y1, alpha),
            score = target.score
        )
    }
}
