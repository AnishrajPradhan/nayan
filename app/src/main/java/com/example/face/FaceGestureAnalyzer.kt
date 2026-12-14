package com.example.face

import android.graphics.PointF
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlin.math.max

/**
 * On-device ML Kit Face Detection analyzer extracting real-time eyebrow raise, mouth open,
 * head yaw angle, and 7 mirrored normalized landmark dots from front-camera CameraX frames.
 */
class FaceGestureAnalyzer {
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .setMinFaceSize(0.18f)
            .enableTracking()
            .build()
    )

    @OptIn(ExperimentalGetImage::class)
    fun analyzeFrame(
        imageProxy: ImageProxy,
        mirrorHorizontally: Boolean = true,
        onObservation: (FaceGestureObservation) -> Unit
    ) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val rotation = imageProxy.imageInfo.rotationDegrees
        val uprightWidth = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
        val uprightHeight = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height
        val aspectRatio = if (uprightHeight > 0) uprightWidth.toFloat() / uprightHeight.toFloat() else 0.75f

        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                val primaryFace = faces.maxByOrNull { face ->
                    face.boundingBox.width() * face.boundingBox.height()
                }
                if (primaryFace == null) {
                    onObservation(
                        FaceGestureObservation(
                            faceDetected = false,
                            imageAspectRatio = aspectRatio,
                            timestampMs = SystemClock.elapsedRealtime()
                        )
                    )
                } else {
                    onObservation(
                        extractObservation(
                            face = primaryFace,
                            uprightWidth = uprightWidth.coerceAtLeast(1),
                            uprightHeight = uprightHeight.coerceAtLeast(1),
                            mirrorHorizontally = mirrorHorizontally,
                            aspectRatio = aspectRatio
                        )
                    )
                }
            }
            .addOnFailureListener {
                onObservation(
                    FaceGestureObservation(
                        faceDetected = false,
                        imageAspectRatio = aspectRatio,
                        timestampMs = SystemClock.elapsedRealtime()
                    )
                )
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    fun close() {
        detector.close()
    }

    private fun extractObservation(
        face: Face,
        uprightWidth: Int,
        uprightHeight: Int,
        mirrorHorizontally: Boolean,
        aspectRatio: Float
    ): FaceGestureObservation {
        val faceHeight = max(face.boundingBox.height().toFloat(), 1f)

        val leftBrow = face.getContour(FaceContour.LEFT_EYEBROW_TOP)?.points.orEmpty()
        val rightBrow = face.getContour(FaceContour.RIGHT_EYEBROW_TOP)?.points.orEmpty()
        val leftEye = face.getContour(FaceContour.LEFT_EYE)?.points.orEmpty()
        val rightEye = face.getContour(FaceContour.RIGHT_EYE)?.points.orEmpty()
        val upperLipBottom = face.getContour(FaceContour.UPPER_LIP_BOTTOM)?.points.orEmpty()
        val lowerLipTop = face.getContour(FaceContour.LOWER_LIP_TOP)?.points.orEmpty()

        // Compute normalized brow-to-eye vertical lift ratio
        val leftBrowDist = if (leftBrow.isNotEmpty() && leftEye.isNotEmpty()) {
            (averageY(leftEye) - averageY(leftBrow)) / faceHeight
        } else {
            0f
        }
        val rightBrowDist = if (rightBrow.isNotEmpty() && rightEye.isNotEmpty()) {
            (averageY(rightEye) - averageY(rightBrow)) / faceHeight
        } else {
            0f
        }
        val browRaiseRatio = when {
            leftBrowDist > 0f && rightBrowDist > 0f -> (leftBrowDist + rightBrowDist) / 2f
            leftBrowDist > 0f -> leftBrowDist
            rightBrowDist > 0f -> rightBrowDist
            else -> 0f
        }

        // Compute normalized inner lip vertical separation ratio
        val mouthOpenRatio = if (upperLipBottom.isNotEmpty() && lowerLipTop.isNotEmpty()) {
            val upperMidY = centerPoint(upperLipBottom).y
            val lowerMidY = centerPoint(lowerLipTop).y
            ((lowerMidY - upperMidY) / faceHeight).coerceAtLeast(0f)
        } else {
            0f
        }

        // Build the 7 iconic Nayan orange tracking dots (4 brow points + 3 mouth points)
        val landmarks = mutableListOf<NormalizedFacePoint>()
        if (leftBrow.size >= 2) {
            landmarks.add(toNormalized(leftBrow.first(), uprightWidth, uprightHeight, mirrorHorizontally, emphasized = true))
            landmarks.add(toNormalized(leftBrow.last(), uprightWidth, uprightHeight, mirrorHorizontally, emphasized = false))
        }
        if (rightBrow.size >= 2) {
            landmarks.add(toNormalized(rightBrow.first(), uprightWidth, uprightHeight, mirrorHorizontally, emphasized = false))
            landmarks.add(toNormalized(rightBrow.last(), uprightWidth, uprightHeight, mirrorHorizontally, emphasized = true))
        }
        if (upperLipBottom.isNotEmpty() && lowerLipTop.isNotEmpty()) {
            landmarks.add(toNormalized(upperLipBottom.first(), uprightWidth, uprightHeight, mirrorHorizontally, emphasized = false))
            landmarks.add(toNormalized(centerPoint(lowerLipTop), uprightWidth, uprightHeight, mirrorHorizontally, emphasized = true))
            landmarks.add(toNormalized(upperLipBottom.last(), uprightWidth, uprightHeight, mirrorHorizontally, emphasized = false))
        }

        return FaceGestureObservation(
            faceDetected = true,
            headYawDegrees = face.headEulerAngleY,
            browRaiseRatio = browRaiseRatio,
            mouthOpenRatio = mouthOpenRatio,
            normalizedLandmarks = landmarks,
            imageAspectRatio = aspectRatio,
            timestampMs = SystemClock.elapsedRealtime()
        )
    }

    private fun toNormalized(
        pt: PointF,
        width: Int,
        height: Int,
        mirrorHorizontally: Boolean,
        emphasized: Boolean
    ): NormalizedFacePoint {
        val rawX = (pt.x / width.toFloat()).coerceIn(0f, 1f)
        val finalX = if (mirrorHorizontally) 1f - rawX else rawX
        val finalY = (pt.y / height.toFloat()).coerceIn(0f, 1f)
        return NormalizedFacePoint(x = finalX, y = finalY, emphasized = emphasized)
    }

    private fun averageY(points: List<PointF>): Float {
        if (points.isEmpty()) return 0f
        return points.sumOf { it.y.toDouble() }.toFloat() / points.size.toFloat()
    }

    private fun centerPoint(points: List<PointF>): PointF {
        return points[points.size / 2]
    }
}
