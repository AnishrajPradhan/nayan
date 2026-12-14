package com.example.vision

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class LiveOcrFrameResult(
    val hasText: Boolean,
    val lineCount: Int,
    val snippet: String = "",
    val rawOutput: RawOcrOutput? = null
)

class OcrTextRecognizer(private val context: Context) {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognizeFromUri(uri: Uri): RawOcrOutput = withContext(Dispatchers.IO) {
        val inputImage = InputImage.fromFilePath(context, uri)
        val result = processInputImage(inputImage)
        extractRawOutput(result)
    }

    @OptIn(ExperimentalGetImage::class)
    fun analyzeLiveFrame(
        imageProxy: ImageProxy,
        onFrameAnalyzed: (LiveOcrFrameResult) -> Unit
    ) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        val inputImage = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )
        recognizer.process(inputImage)
            .addOnSuccessListener { visionText ->
                val raw = extractRawOutput(visionText)
                val lineCount = raw.lines.size
                val alphanumericCount = raw.fullText.count { it.isLetterOrDigit() }
                val hasReadableText = alphanumericCount >= 3 && lineCount > 0
                val snippet = if (hasReadableText) {
                    raw.lines.take(2).joinToString(" ").replace(Regex("""\s+"""), " ").trim().take(48)
                } else {
                    ""
                }
                onFrameAnalyzed(
                    LiveOcrFrameResult(
                        hasText = hasReadableText,
                        lineCount = lineCount,
                        snippet = snippet,
                        rawOutput = if (hasReadableText) raw else null
                    )
                )
            }
            .addOnFailureListener {
                onFrameAnalyzed(LiveOcrFrameResult(hasText = false, lineCount = 0))
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    fun close() {
        recognizer.close()
    }

    private suspend fun processInputImage(image: InputImage): Text =
        suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { text ->
                    if (cont.isActive) cont.resume(text)
                }
                .addOnFailureListener { error ->
                    if (cont.isActive) cont.resumeWithException(error)
                }
        }

    private fun extractRawOutput(visionText: Text): RawOcrOutput {
        // Sort blocks top-to-bottom, then left-to-right so signboards, prescription labels,
        // and multi-paragraph documents read in natural order.
        val sortedBlocks = visionText.textBlocks.sortedWith(
            compareBy<Text.TextBlock> { it.boundingBox?.top ?: 0 }
                .thenBy { it.boundingBox?.left ?: 0 }
        )

        val lines = mutableListOf<String>()
        val confidences = mutableListOf<Float>()

        sortedBlocks.forEach { block ->
            val sortedLines = block.lines.sortedWith(
                compareBy<Text.Line> { it.boundingBox?.top ?: 0 }
                    .thenBy { it.boundingBox?.left ?: 0 }
            )
            sortedLines.forEach { line ->
                val lineText = line.text.trim()
                if (lineText.isNotEmpty()) {
                    lines.add(lineText)
                }
                line.confidence?.let { confidences.add(it) }
            }
        }

        val avgConfidence = if (confidences.isNotEmpty()) {
            confidences.average().toFloat()
        } else {
            null
        }

        return RawOcrOutput(
            fullText = visionText.text,
            lines = lines,
            averageConfidence = avgConfidence
        )
    }
}
