package com.example

import com.example.face.FaceGestureConfig
import com.example.face.FaceGestureEngine
import com.example.face.FaceGestureEvent
import com.example.face.FaceGestureObservation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceGestureEngineTest {

    @Test
    fun browRaiseTriggersAfterTwoConsecutiveFramesAndRespectsCooldown() {
        val engine = FaceGestureEngine()
        val config = FaceGestureConfig(eyebrowEnabled = true, eyebrowSensitivity = 3)

        // Baseline neutral frame
        val baseline = engine.processFrame(
            FaceGestureObservation(
                faceDetected = true,
                browRaiseRatio = 0.090f,
                mouthOpenRatio = 0.010f,
                headYawDegrees = 0f,
                timestampMs = 10_000L
            ),
            config = config,
            isPaused = false
        )
        assertNull(baseline.triggeredEvent)

        // Frame 1 of brow raise (delta = +0.025 >= 0.020) should not trigger yet
        val frame1 = engine.processFrame(
            FaceGestureObservation(
                faceDetected = true,
                browRaiseRatio = 0.115f,
                mouthOpenRatio = 0.010f,
                headYawDegrees = 0f,
                timestampMs = 10_120L
            ),
            config = config,
            isPaused = false
        )
        assertNull(frame1.triggeredEvent)
        assertTrue(frame1.browIntensity >= 0.99f)

        // Frame 2 confirms BrowRaiseNext
        val frame2 = engine.processFrame(
            FaceGestureObservation(
                faceDetected = true,
                browRaiseRatio = 0.116f,
                mouthOpenRatio = 0.010f,
                headYawDegrees = 0f,
                timestampMs = 10_240L
            ),
            config = config,
            isPaused = false
        )
        assertEquals(FaceGestureEvent.BrowRaiseNext, frame2.triggeredEvent)

        // Immediate follow-up frames inside 950ms cooldown must not retrigger
        engine.processFrame(
            FaceGestureObservation(
                faceDetected = true,
                browRaiseRatio = 0.118f,
                mouthOpenRatio = 0.010f,
                headYawDegrees = 0f,
                timestampMs = 10_500L
            ),
            config = config,
            isPaused = false
        )
        val withinCooldown = engine.processFrame(
            FaceGestureObservation(
                faceDetected = true,
                browRaiseRatio = 0.118f,
                mouthOpenRatio = 0.010f,
                headYawDegrees = 0f,
                timestampMs = 10_700L
            ),
            config = config,
            isPaused = false
        )
        assertNull(withinCooldown.triggeredEvent)

        // After cooldown elapses (10_240 + 950 = 11_190), 2 frames trigger again
        engine.processFrame(
            FaceGestureObservation(
                faceDetected = true,
                browRaiseRatio = 0.116f,
                mouthOpenRatio = 0.010f,
                headYawDegrees = 0f,
                timestampMs = 11_200L
            ),
            config = config,
            isPaused = false
        )
        val afterCooldown = engine.processFrame(
            FaceGestureObservation(
                faceDetected = true,
                browRaiseRatio = 0.117f,
                mouthOpenRatio = 0.010f,
                headYawDegrees = 0f,
                timestampMs = 11_320L
            ),
            config = config,
            isPaused = false
        )
        assertEquals(FaceGestureEvent.BrowRaiseNext, afterCooldown.triggeredEvent)
    }

    @Test
    fun mouthOpenRespectsSensitivityAndEnabledFlag() {
        val engine = FaceGestureEngine()
        val lowSensitivity = FaceGestureConfig(mouthEnabled = true, mouthSensitivity = 1)
        val highSensitivity = FaceGestureConfig(mouthEnabled = true, mouthSensitivity = 5)
        val disabledMouth = FaceGestureConfig(mouthEnabled = false, mouthSensitivity = 5)

        // Moderate mouth opening (0.045): below sensitivity 1 (0.095), above sensitivity 5 (0.036)
        engine.processFrame(
            FaceGestureObservation(faceDetected = true, mouthOpenRatio = 0.045f, timestampMs = 20_000L),
            config = lowSensitivity,
            isPaused = false
        )
        val lowResult = engine.processFrame(
            FaceGestureObservation(faceDetected = true, mouthOpenRatio = 0.045f, timestampMs = 20_120L),
            config = lowSensitivity,
            isPaused = false
        )
        assertNull(lowResult.triggeredEvent)

        // Disabled mouth must never trigger even at high opening
        engine.processFrame(
            FaceGestureObservation(faceDetected = true, mouthOpenRatio = 0.120f, timestampMs = 20_240L),
            config = disabledMouth,
            isPaused = false
        )
        val disabledResult = engine.processFrame(
            FaceGestureObservation(faceDetected = true, mouthOpenRatio = 0.120f, timestampMs = 20_360L),
            config = disabledMouth,
            isPaused = false
        )
        assertNull(disabledResult.triggeredEvent)

        // High sensitivity triggers after 2 frames
        engine.processFrame(
            FaceGestureObservation(faceDetected = true, mouthOpenRatio = 0.045f, timestampMs = 20_500L),
            config = highSensitivity,
            isPaused = false
        )
        val highResult = engine.processFrame(
            FaceGestureObservation(faceDetected = true, mouthOpenRatio = 0.046f, timestampMs = 20_620L),
            config = highSensitivity,
            isPaused = false
        )
        assertEquals(FaceGestureEvent.MouthOpenSpeak, highResult.triggeredEvent)
    }

    @Test
    fun headTurnSosRequiresSustainedHoldAndCancelsOnBriefTurn() {
        val engine = FaceGestureEngine()
        val config = FaceGestureConfig(headTurnEnabled = true, headTurnSensitivity = 3) // 24 deg

        // Brief head turn (300ms < 650ms) then return to center -> must NOT trigger SOS
        val startBrief = engine.processFrame(
            FaceGestureObservation(faceDetected = true, headYawDegrees = 30f, timestampMs = 30_000L),
            config = config,
            isPaused = false
        )
        assertNull(startBrief.triggeredEvent)

        val midBrief = engine.processFrame(
            FaceGestureObservation(faceDetected = true, headYawDegrees = 30f, timestampMs = 30_300L),
            config = config,
            isPaused = false
        )
        assertNull(midBrief.triggeredEvent)
        assertTrue(midBrief.sosHoldProgress > 0.3f)

        val canceled = engine.processFrame(
            FaceGestureObservation(faceDetected = true, headYawDegrees = 4f, timestampMs = 30_450L),
            config = config,
            isPaused = false
        )
        assertNull(canceled.triggeredEvent)
        assertEquals(0f, canceled.sosHoldProgress, 0.001f)

        // Sustained head turn (>= 650ms) triggers HeadTurnSos
        engine.processFrame(
            FaceGestureObservation(faceDetected = true, headYawDegrees = -28f, timestampMs = 31_000L),
            config = config,
            isPaused = false
        )
        val midway = engine.processFrame(
            FaceGestureObservation(faceDetected = true, headYawDegrees = -28f, timestampMs = 31_400L),
            config = config,
            isPaused = false
        )
        assertNull(midway.triggeredEvent)
        assertTrue(midway.sosHoldProgress > 0.5f)

        val sustained = engine.processFrame(
            FaceGestureObservation(faceDetected = true, headYawDegrees = -28f, timestampMs = 31_700L),
            config = config,
            isPaused = false
        )
        assertEquals(FaceGestureEvent.HeadTurnSos, sustained.triggeredEvent)
        assertEquals(1f, sustained.sosHoldProgress, 0.001f)
    }

    @Test
    fun pausedWakeupRequiresLookLeftThenLookRightWithinWindow() {
        val engine = FaceGestureEngine()
        val config = FaceGestureConfig()

        // Looking right first should not resume
        val rightFirst = engine.processFrame(
            FaceGestureObservation(faceDetected = true, headYawDegrees = -22f, timestampMs = 40_000L),
            config = config,
            isPaused = true
        )
        assertNull(rightFirst.triggeredEvent)

        // Looking left arms wakeup
        val lookLeft = engine.processFrame(
            FaceGestureObservation(faceDetected = true, headYawDegrees = 20f, timestampMs = 41_000L),
            config = config,
            isPaused = true
        )
        assertEquals(FaceGestureEvent.PausedLookLeft, lookLeft.triggeredEvent)

        // Looking right within 4.5s window resumes tracking
        val lookRight = engine.processFrame(
            FaceGestureObservation(faceDetected = true, headYawDegrees = -20f, timestampMs = 42_500L),
            config = config,
            isPaused = true
        )
        assertEquals(FaceGestureEvent.PausedResume, lookRight.triggeredEvent)

        // Expired window (> 4.5s) does not resume on right turn
        val lookLeftAgain = engine.processFrame(
            FaceGestureObservation(faceDetected = true, headYawDegrees = 22f, timestampMs = 50_000L),
            config = config,
            isPaused = true
        )
        assertEquals(FaceGestureEvent.PausedLookLeft, lookLeftAgain.triggeredEvent)

        val expiredRight = engine.processFrame(
            FaceGestureObservation(faceDetected = true, headYawDegrees = -22f, timestampMs = 55_000L),
            config = config,
            isPaused = true
        )
        assertNull(expiredRight.triggeredEvent)
    }
}
