package com.example.util

import kotlin.math.abs

data class Point2D(val x: Float, val y: Float)

data class GoalLineSegment(
    val p1: Point2D,
    val p2: Point2D
)

enum class GoalSide {
    LEFT, RIGHT
}

/**
 * Pure Kotlin ball position tracker with:
 * - Short-occlusion velocity prediction (simplified 2D Kalman-style constant-velocity filter)
 * - Segment crossing detection against calibrated left/right goal lines
 * - Anti-double-goal cooldown window
 *
 * Designed to be 100% unit-testable on the JVM without Android/Camera dependencies.
 */
class BallGoalTracker(
    private val goalCooldownMs: Long = 3_500L,
    private val maxPredictionFrames: Int = 5
) {
    private var lastPos: Point2D? = null
    private var velX: Float = 0f
    private var velY: Float = 0f
    private var missedFrames: Int = 0
    private var lastGoalTimestampMs: Long = -100_000L

    var leftGoalLine: GoalLineSegment? = null
    var rightGoalLine: GoalLineSegment? = null

    fun reset() {
        lastPos = null
        velX = 0f
        velY = 0f
        missedFrames = 0
        lastGoalTimestampMs = -100_000L
    }

    /**
     * Feeds a new observed normalized position `(0..1, 0..1)` or `null` if occluded.
     * Returns the detected [GoalSide] if the ball crossed a goal line outside cooldown.
     */
    fun update(observed: Point2D?, timestampMs: Long): GoalSide? {
        val prev = lastPos
        val current: Point2D = if (observed != null) {
            missedFrames = 0
            if (prev != null) {
                // Smoothed constant-velocity gain (Kalman-like alpha=0.65)
                val dx = observed.x - prev.x
                val dy = observed.y - prev.y
                velX = velX * 0.35f + dx * 0.65f
                velY = velY * 0.35f + dy * 0.65f
            }
            observed
        } else {
            missedFrames++
            if (prev == null || missedFrames > maxPredictionFrames) {
                velX *= 0.5f
                velY *= 0.5f
                return null
            }
            // Predict across short occlusion window with mild velocity damping
            velX *= 0.88f
            velY *= 0.88f
            Point2D(
                x = (prev.x + velX).coerceIn(0f, 1f),
                y = (prev.y + velY).coerceIn(0f, 1f)
            )
        }

        lastPos = current
        if (prev == null) return null

        if (timestampMs - lastGoalTimestampMs < goalCooldownMs) {
            return null
        }

        val leftLine = leftGoalLine
        if (leftLine != null && segmentsIntersect(prev, current, leftLine.p1, leftLine.p2)) {
            lastGoalTimestampMs = timestampMs
            return GoalSide.LEFT
        }
        val rightLine = rightGoalLine
        if (rightLine != null && segmentsIntersect(prev, current, rightLine.p1, rightLine.p2)) {
            lastGoalTimestampMs = timestampMs
            return GoalSide.RIGHT
        }
        return null
    }

    fun getCurrentEstimate(): Point2D? = lastPos

    private fun segmentsIntersect(a1: Point2D, a2: Point2D, b1: Point2D, b2: Point2D): Boolean {
        val d1 = cross(b1, b2, a1)
        val d2 = cross(b1, b2, a2)
        val d3 = cross(a1, a2, b1)
        val d4 = cross(a1, a2, b2)

        if (((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
        ) {
            return true
        }
        return (abs(d1) < 1e-5f && onSegment(b1, b2, a1)) ||
            (abs(d2) < 1e-5f && onSegment(b1, b2, a2)) ||
            (abs(d3) < 1e-5f && onSegment(a1, a2, b1)) ||
            (abs(d4) < 1e-5f && onSegment(a1, a2, b2))
    }

    private fun cross(o: Point2D, a: Point2D, b: Point2D): Float {
        return (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    }

    private fun onSegment(p: Point2D, q: Point2D, r: Point2D): Boolean {
        return r.x in minOf(p.x, q.x)..maxOf(p.x, q.x) &&
            r.y in minOf(p.y, q.y)..maxOf(p.y, q.y)
    }
}
