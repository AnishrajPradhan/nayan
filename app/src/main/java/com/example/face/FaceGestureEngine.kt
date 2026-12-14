package com.example.face

import kotlin.math.abs

data class NormalizedFacePoint(
    val x: Float,
    val y: Float,
    val emphasized: Boolean = false
)

data class FaceGestureConfig(
    val eyebrowEnabled: Boolean = true,
    val eyebrowSensitivity: Int = 3,
    val mouthEnabled: Boolean = true,
    val mouthSensitivity: Int = 4,
    val headTurnEnabled: Boolean = true,
    val headTurnSensitivity: Int = 2
)

data class FaceGestureObservation(
    val faceDetected: Boolean,
    val headYawDegrees: Float = 0f,
    val browRaiseRatio: Float = 0f,
    val mouthOpenRatio: Float = 0f,
    val normalizedLandmarks: List<NormalizedFacePoint> = emptyList(),
    val imageAspectRatio: Float = 0.75f,
    val timestampMs: Long = System.currentTimeMillis()
)

sealed class FaceGestureEvent {
    data object BrowRaiseNext : FaceGestureEvent()
    data object MouthOpenSpeak : FaceGestureEvent()
    data object HeadTurnSos : FaceGestureEvent()
    data object PausedLookLeft : FaceGestureEvent()
    data object PausedResume : FaceGestureEvent()
}

data class FaceGestureFrameResult(
    val faceDetected: Boolean,
    val browIntensity: Float,
    val mouthIntensity: Float,
    val headTurnNormalized: Float, // -1f (left) .. 0f (center) .. +1f (right)
    val sosHoldProgress: Float,
    val normalizedLandmarks: List<NormalizedFacePoint>,
    val imageAspectRatio: Float,
    val triggeredEvent: FaceGestureEvent?
)

/**
 * Pure-Kotlin state machine converting ML Kit facial contour metrics and head yaw angles
 * into debounced, sensitivity-calibrated assistive gestures.
 */
class FaceGestureEngine {
    private var baselineBrowRatio: Float? = null
    private var browConsecutiveFrames = 0
    private var mouthConsecutiveFrames = 0
    private var headTurnStartMs: Long? = null

    private var lastBrowTriggerMs = 0L
    private var lastMouthTriggerMs = 0L
    private var lastSosTriggerMs = 0L

    private var pausedLeftSeenMs: Long? = null

    fun reset() {
        baselineBrowRatio = null
        browConsecutiveFrames = 0
        mouthConsecutiveFrames = 0
        headTurnStartMs = null
        pausedLeftSeenMs = null
    }

    fun processFrame(
        observation: FaceGestureObservation,
        config: FaceGestureConfig,
        isPaused: Boolean
    ): FaceGestureFrameResult {
        if (!observation.faceDetected) {
            browConsecutiveFrames = 0
            mouthConsecutiveFrames = 0
            headTurnStartMs = null
            return FaceGestureFrameResult(
                faceDetected = false,
                browIntensity = 0f,
                mouthIntensity = 0f,
                headTurnNormalized = 0f,
                sosHoldProgress = 0f,
                normalizedLandmarks = emptyList(),
                imageAspectRatio = observation.imageAspectRatio,
                triggeredEvent = null
            )
        }

        val now = observation.timestampMs
        val yaw = observation.headYawDegrees

        // Handle Paused snooze wakeup sequence: Look Left -> Look Right within 4.5s
        if (isPaused) {
            val wakeYawThreshold = 16f
            val normalizedYaw = (yaw / 30f).coerceIn(-1f, 1f)
            var event: FaceGestureEvent? = null

            // On front camera, looking left vs right produces opposite yaw signs.
            // Positive yaw (> +16 deg) = user turned head left; negative yaw (< -16 deg) = user turned head right.
            val leftSeenAt = pausedLeftSeenMs
            if (leftSeenAt != null && now - leftSeenAt > PAUSED_SEQUENCE_WINDOW_MS) {
                pausedLeftSeenMs = null
            }

            if (pausedLeftSeenMs == null) {
                if (yaw >= wakeYawThreshold) {
                    pausedLeftSeenMs = now
                    event = FaceGestureEvent.PausedLookLeft
                }
            } else {
                if (yaw <= -wakeYawThreshold) {
                    pausedLeftSeenMs = null
                    lastBrowTriggerMs = now
                    lastMouthTriggerMs = now
                    lastSosTriggerMs = now
                    event = FaceGestureEvent.PausedResume
                }
            }

            return FaceGestureFrameResult(
                faceDetected = true,
                browIntensity = 0f,
                mouthIntensity = 0f,
                headTurnNormalized = normalizedYaw,
                sosHoldProgress = 0f,
                normalizedLandmarks = observation.normalizedLandmarks,
                imageAspectRatio = observation.imageAspectRatio,
                triggeredEvent = event
            )
        }

        // Active mode: calculate sensitivity-calibrated thresholds
        val browDeltaThreshold = browThresholdForSensitivity(config.eyebrowSensitivity)
        val mouthThreshold = mouthThresholdForSensitivity(config.mouthSensitivity)
        val headTurnThreshold = headTurnThresholdForSensitivity(config.headTurnSensitivity)

        // Adaptive resting brow baseline (updates only when head is mostly straight and face is neutral)
        val currentBaseline = baselineBrowRatio ?: observation.browRaiseRatio.also {
            baselineBrowRatio = it
        }
        val browDelta = (observation.browRaiseRatio - currentBaseline).coerceAtLeast(0f)
        val isNeutralPose = abs(yaw) < 12f && observation.mouthOpenRatio < mouthThreshold * 0.7f
        if (isNeutralPose && browDelta < browDeltaThreshold * 0.75f && observation.browRaiseRatio > 0f) {
            baselineBrowRatio = currentBaseline * 0.92f + observation.browRaiseRatio * 0.08f
        }

        val browIntensity = (browDelta / browDeltaThreshold).coerceIn(0f, 1f)
        val mouthIntensity = (observation.mouthOpenRatio / mouthThreshold).coerceIn(0f, 1f)
        val headTurnNormalized = (yaw / headTurnThreshold).coerceIn(-1f, 1f)

        var triggered: FaceGestureEvent? = null
        var sosProgress = 0f

        // 1. Sustained Head Turn -> SOS (highest safety priority, requires 650ms sustained hold)
        if (config.headTurnEnabled && abs(yaw) >= headTurnThreshold) {
            val start = headTurnStartMs ?: now.also { headTurnStartMs = it }
            val heldMs = (now - start).coerceAtLeast(0L)
            sosProgress = (heldMs.toFloat() / SOS_HOLD_DURATION_MS.toFloat()).coerceIn(0f, 1f)
            if (heldMs >= SOS_HOLD_DURATION_MS && now - lastSosTriggerMs >= SOS_COOLDOWN_MS) {
                lastSosTriggerMs = now
                headTurnStartMs = null
                sosProgress = 1f
                triggered = FaceGestureEvent.HeadTurnSos
            }
        } else {
            headTurnStartMs = null
        }

        // 2. Mouth Open -> Speak / Select (2 consecutive frames + 1400ms cooldown)
        if (triggered == null && config.mouthEnabled && abs(yaw) < headTurnThreshold * 0.9f &&
            now - lastMouthTriggerMs >= MOUTH_COOLDOWN_MS
        ) {
            if (observation.mouthOpenRatio >= mouthThreshold) {
                mouthConsecutiveFrames++
                if (mouthConsecutiveFrames >= REQUIRED_CONSECUTIVE_FRAMES) {
                    lastMouthTriggerMs = now
                    mouthConsecutiveFrames = 0
                    triggered = FaceGestureEvent.MouthOpenSpeak
                }
            } else {
                mouthConsecutiveFrames = 0
            }
        } else {
            mouthConsecutiveFrames = 0
        }

        // 3. Brow Raise -> Next Focus (2 consecutive frames + 950ms cooldown)
        if (triggered == null && config.eyebrowEnabled && abs(yaw) < headTurnThreshold * 0.85f &&
            observation.mouthOpenRatio < mouthThreshold * 0.85f &&
            now - lastBrowTriggerMs >= BROW_COOLDOWN_MS
        ) {
            if (browDelta >= browDeltaThreshold) {
                browConsecutiveFrames++
                if (browConsecutiveFrames >= REQUIRED_CONSECUTIVE_FRAMES) {
                    lastBrowTriggerMs = now
                    browConsecutiveFrames = 0
                    triggered = FaceGestureEvent.BrowRaiseNext
                }
            } else {
                browConsecutiveFrames = 0
            }
        } else {
            browConsecutiveFrames = 0
        }

        return FaceGestureFrameResult(
            faceDetected = true,
            browIntensity = browIntensity,
            mouthIntensity = mouthIntensity,
            headTurnNormalized = headTurnNormalized,
            sosHoldProgress = sosProgress,
            normalizedLandmarks = observation.normalizedLandmarks,
            imageAspectRatio = observation.imageAspectRatio,
            triggeredEvent = triggered
        )
    }

    companion object {
        const val REQUIRED_CONSECUTIVE_FRAMES = 2
        const val BROW_COOLDOWN_MS = 950L
        const val MOUTH_COOLDOWN_MS = 1_400L
        const val SOS_HOLD_DURATION_MS = 650L
        const val SOS_COOLDOWN_MS = 3_000L
        const val PAUSED_SEQUENCE_WINDOW_MS = 4_500L

        fun browThresholdForSensitivity(sensitivity: Int): Float = when (sensitivity.coerceIn(1, 5)) {
            1 -> 0.032f
            2 -> 0.026f
            3 -> 0.020f
            4 -> 0.015f
            else -> 0.011f
        }

        fun mouthThresholdForSensitivity(sensitivity: Int): Float = when (sensitivity.coerceIn(1, 5)) {
            1 -> 0.095f
            2 -> 0.078f
            3 -> 0.062f
            4 -> 0.048f
            else -> 0.036f
        }

        fun headTurnThresholdForSensitivity(sensitivity: Int): Float = when (sensitivity.coerceIn(1, 5)) {
            1 -> 34f
            2 -> 29f
            3 -> 24f
            4 -> 20f
            else -> 16f
        }
    }
}
