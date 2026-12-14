package com.example.vision

import android.net.Uri
import com.example.viewmodel.VisionReadingResult
import com.example.viewmodel.VisionStatTile
import com.example.viewmodel.VisionSubMode
import kotlin.math.ceil

sealed class VisionOcrOutcome {
    data class Success(val result: VisionReadingResult) : VisionOcrOutcome()
    data class BlurryOrEmpty(val message: String) : VisionOcrOutcome()
}

data class RawOcrOutput(
    val fullText: String,
    val lines: List<String>,
    val averageConfidence: Float? = null
)

object VisionOcrParser {

    private val MEDICINE_KEYWORDS = Regex(
        """\b(mg|mcg|ml|tablet|tablets|capsule|capsules|dose|doses|dosage|syrup|drops|ointment|rx|refill|refills|pharmacist|prescribed|paracetamol|acetaminophen|ibuprofen|aspirin|amoxicillin|metformin|atorvastatin|omeprazole|vitamin|antibiotic|take\s+\d|[a-z]{4,}(?:cillin|pril|statin|olol|prazole|mycin|sartan|dipine|fenac|zepam))\b""",
        RegexOption.IGNORE_CASE
    )
    private val STRENGTH_REGEX = Regex(
        """\b(\d+(?:\.\d+)?\s?(?:mg|mcg|g|ml|iu|%))\b""",
        RegexOption.IGNORE_CASE
    )
    private val DOSE_REGEX = Regex(
        """\b(\d+(?:-\d+)?\s?(?:tablet|tablets|cap|caps|capsule|capsules|drop|drops|ml|tsp|teaspoon|pill|pills))\b""",
        RegexOption.IGNORE_CASE
    )
    private val MAX_PER_DAY_REGEX = Regex(
        """(?:not\s+exceed|max(?:imum)?(?:\s+of)?|up\s+to)\s+(\d+)\s*(?:doses?|tablets?|capsules?|pills?|times?)?""",
        RegexOption.IGNORE_CASE
    )
    private val TIMES_DAILY_REGEX = Regex(
        """\b(\d+)\s*(?:times?\s+(?:a\s+day|daily)|x\s*daily)\b""",
        RegexOption.IGNORE_CASE
    )
    private val TIMING_REGEX = Regex(
        """\b(after\s+meals?|before\s+meals?|with\s+food|at\s+bedtime|once\s+daily|twice\s+daily|every\s+\d+\s+hours?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val SIGNBOARD_SAFETY_REGEX = Regex(
        """\b(caution|danger|warning|stop|no\s+parking|no\s+smoking|no\s+entry|authorized\s+personnel|wet\s+floor|fire\s+exit|keep\s+clear|do\s+not\s+enter|emergency\s+exit|slow\s+down|one\s+way)\b""",
        RegexOption.IGNORE_CASE
    )
    private val SIGNBOARD_TRANSIT_REGEX = Regex(
        """\b(exit|entrance|platform|gate|terminal|departures?|arrivals?|bus\s+stop|metro|subway|station|elevator|lift|stairs|escalator|restrooms?|toilets?|floor|ward|wing|block|parking|reception|information|check-?in|road|street|ave|avenue|blvd|lane|junction|highway|km|meters?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val SIGNBOARD_STORE_REGEX = Regex(
        """\b(open|closed|hours|pharmacy|chemist|hospital|clinic|bank|atm|bakery|cafe|restaurant|market|supermarket|clinic|library|post\s+office|police)\b""",
        RegexOption.IGNORE_CASE
    )
    private val CURRENCY_SYMBOL_REGEX = Regex(
        """(₹|Rs\.?|INR|\$|USD|€|EUR|£|GBP)\s*(\d[\d,]*(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val CURRENCY_WORD_REGEX = Regex(
        """\b(five hundred|two hundred|one hundred|fifty|twenty|ten|five|one|500|200|100|50|20|10|2000)\s+(rupees?|dollars?|euros?|pounds?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val RECEIPT_KEYWORDS = Regex(
        """\b(total|subtotal|tax|receipt|invoice|qty|price|amount|due|paid)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(
        raw: RawOcrOutput,
        mode: VisionSubMode,
        capturedUri: Uri?,
        speechRate: Float = 1.0f
    ): VisionOcrOutcome {
        val cleanedLines = raw.lines
            .map { it.replace(Regex("""\s+"""), " ").trim() }
            .filter { it.isNotEmpty() }

        val normalizedText = if (cleanedLines.isNotEmpty()) {
            joinLinesIntoParagraph(cleanedLines)
        } else {
            raw.fullText.replace(Regex("""\s+"""), " ").trim()
        }

        val alphanumericCount = normalizedText.count { it.isLetterOrDigit() }
        if (normalizedText.isBlank() || alphanumericCount < 2) {
            return VisionOcrOutcome.BlurryOrEmpty("Text is blurry. Move closer")
        }

        if (raw.averageConfidence != null && raw.averageConfidence < 0.25f && alphanumericCount < 8) {
            return VisionOcrOutcome.BlurryOrEmpty("Text is blurry. Move closer")
        }

        val sentences = splitIntoSentences(normalizedText)
        if (sentences.isEmpty()) {
            return VisionOcrOutcome.BlurryOrEmpty("Text is blurry. Move closer")
        }

        val words = normalizedText.split(Regex("""\s+""")).filter { it.any { c -> c.isLetterOrDigit() } }
        val wordCount = words.size.coerceAtLeast(1)

        val isMedicine = MEDICINE_KEYWORDS.containsMatchIn(normalizedText)
        val currencyMatch = CURRENCY_SYMBOL_REGEX.find(normalizedText)
        val currencyWordMatch = CURRENCY_WORD_REGEX.find(normalizedText)
        val isSignboard = !isMedicine && looksLikeSignboard(normalizedText, cleanedLines, wordCount)

        val (advisory, stats) = when {
            mode == VisionSubMode.CURRENCY || (currencyMatch != null || currencyWordMatch != null) && !isMedicine -> {
                buildCurrencySummary(normalizedText, cleanedLines, raw.averageConfidence, currencyMatch, currencyWordMatch)
            }
            isMedicine -> {
                buildMedicineSummary(normalizedText, cleanedLines)
            }
            isSignboard -> {
                buildSignboardSummary(normalizedText, cleanedLines, wordCount, speechRate)
            }
            else -> {
                buildDocumentSummary(normalizedText, sentences, cleanedLines, speechRate)
            }
        }

        val firstWord = extractFirstWord(sentences.first())
        return VisionOcrOutcome.Success(
            VisionReadingResult(
                mode = mode,
                sentences = sentences,
                defaultHighlightWord = firstWord,
                advisoryText = advisory,
                stats = stats,
                capturedImageUri = capturedUri
            )
        )
    }

    /**
     * Normalizes live OCR snippets to prevent repeating the same signboard continuously
     * while the camera is pointed at it.
     */
    fun normalizeForLiveComparison(text: String): String {
        return text.lowercase()
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun isSubstantiallySameLiveText(previous: String, current: String): Boolean {
        val prevNorm = normalizeForLiveComparison(previous)
        val currNorm = normalizeForLiveComparison(current)
        if (prevNorm.isEmpty() || currNorm.isEmpty()) return false
        if (prevNorm == currNorm) return true
        val prevWords = prevNorm.split(" ").toSet()
        val currWords = currNorm.split(" ").toSet()
        val overlap = prevWords.intersect(currWords).size
        val denom = maxOf(prevWords.size, currWords.size).coerceAtLeast(1)
        return overlap.toFloat() / denom.toFloat() >= 0.72f
    }

    internal fun looksLikeSignboard(
        text: String,
        lines: List<String>,
        wordCount: Int
    ): Boolean {
        if (wordCount > 24 || lines.size > 6) return false
        if (RECEIPT_KEYWORDS.containsMatchIn(text)) return false

        val hasSafety = SIGNBOARD_SAFETY_REGEX.containsMatchIn(text)
        val hasTransit = SIGNBOARD_TRANSIT_REGEX.containsMatchIn(text)
        val hasStore = SIGNBOARD_STORE_REGEX.containsMatchIn(text)
        if (hasSafety || hasTransit || hasStore) return true

        // Short high-impact ALL-CAPS text (typical of street/building signboards)
        val letters = text.filter { it.isLetter() }
        if (letters.length >= 4 && wordCount <= 8) {
            val uppercaseRatio = letters.count { it.isUpperCase() }.toFloat() / letters.length.toFloat()
            if (uppercaseRatio >= 0.75f) return true
        }
        return false
    }

    internal fun joinLinesIntoParagraph(lines: List<String>): String {
        val builder = StringBuilder()
        lines.forEachIndexed { index, line ->
            if (index > 0) {
                val prev = lines[index - 1]
                val lastChar = prev.lastOrNull()
                if (prev.endsWith("-")) {
                    // Rejoin hyphenated word split across lines
                    builder.deleteCharAt(builder.length - 1)
                } else if (lastChar != null && lastChar in charArrayOf('.', '!', '?', ':', ';')) {
                    builder.append(' ')
                } else {
                    // Preserve short heading/label line breaks as sentence breaks
                    val looksLikeHeading = prev.length <= 28 && line.firstOrNull()?.isUpperCase() == true
                    builder.append(if (looksLikeHeading) ". " else " ")
                }
            }
            builder.append(line)
        }
        return builder.toString().replace(Regex("""\.\s*\."""), ".").trim()
    }

    internal fun splitIntoSentences(text: String): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()

        // Split on sentence-ending punctuation followed by whitespace, avoiding title/prefix abbreviations
        val abbreviations = setOf("dr", "mr", "mrs", "ms", "no", "rs", "st", "vs", "approx")
        val results = mutableListOf<String>()
        val current = StringBuilder()

        var i = 0
        while (i < trimmed.length) {
            val ch = trimmed[i]
            current.append(ch)
            val isEndPunct = ch == '.' || ch == '!' || ch == '?'
            val nextIsSpace = i + 1 < trimmed.length && trimmed[i + 1].isWhitespace()
            if (isEndPunct && nextIsSpace) {
                val tokenBeforeDot = current.toString()
                    .dropLast(1)
                    .substringAfterLast(' ')
                    .lowercase()
                val isDecimal = ch == '.' && i > 0 && trimmed[i - 1].isDigit() &&
                    i + 2 < trimmed.length && trimmed[i + 2].isDigit()
                if (!isDecimal && tokenBeforeDot !in abbreviations) {
                    val sentence = current.toString().trim()
                    if (sentence.isNotEmpty()) {
                        results.add(sentence)
                    }
                    current.clear()
                    while (i + 1 < trimmed.length && trimmed[i + 1].isWhitespace()) {
                        i++
                    }
                }
            }
            i++
        }

        val tail = current.toString().trim()
        if (tail.isNotEmpty()) {
            results.add(tail)
        }
        return results
    }

    private fun buildMedicineSummary(
        text: String,
        lines: List<String>
    ): Pair<String, List<VisionStatTile>> {
        val strength = STRENGTH_REGEX.find(text)?.groupValues?.get(1)?.replace(Regex("""\s+"""), " ")
        val dose = DOSE_REGEX.find(text)?.groupValues?.get(1)?.replace(Regex("""\s+"""), " ")
        val maxOrTiming = MAX_PER_DAY_REGEX.find(text)?.groupValues?.get(1)
            ?: TIMES_DAILY_REGEX.find(text)?.groupValues?.get(1)?.let { "$it / day" }
            ?: TIMING_REGEX.find(text)?.groupValues?.get(1)?.replaceFirstChar { it.uppercase() }

        val medicineName = extractMedicineName(lines, strength)
        val fourthLabel = if (MAX_PER_DAY_REGEX.containsMatchIn(text) || TIMES_DAILY_REGEX.containsMatchIn(text)) {
            "Max per day"
        } else {
            "Timing"
        }

        val stats = listOf(
            VisionStatTile("Medicine", medicineName, "medication", 0),
            VisionStatTile("Strength", strength ?: "See label", "science", 1),
            VisionStatTile("Dose", dose ?: "As directed", "pill", 2),
            VisionStatTile(fourthLabel, maxOrTiming ?: "Check label", "schedule", 3)
        )
        return "Confirm with a pharmacist" to stats
    }

    private fun buildSignboardSummary(
        text: String,
        lines: List<String>,
        wordCount: Int,
        speechRate: Float
    ): Pair<String, List<VisionStatTile>> {
        val category = when {
            SIGNBOARD_SAFETY_REGEX.containsMatchIn(text) -> "Safety Sign"
            SIGNBOARD_TRANSIT_REGEX.containsMatchIn(text) -> "Direction Sign"
            SIGNBOARD_STORE_REGEX.containsMatchIn(text) -> "Place Sign"
            else -> "Signboard"
        }
        val keyLine = lines.firstOrNull { it.count { c -> c.isLetterOrDigit() } >= 2 }
            ?.take(20)
            ?: text.take(20)

        val effectiveWpm = (150f * speechRate.coerceIn(0.5f, 2.0f))
        val seconds = ceil((wordCount / effectiveWpm) * 60f).toInt().coerceAtLeast(1)
        val advisory = if (category == "Safety Sign") {
            "Safety notice — check surroundings"
        } else {
            "Signboard read offline on-device"
        }

        val stats = listOf(
            VisionStatTile("Sign Type", category, "visibility", 0),
            VisionStatTile("Headline", keyLine, "info", 1),
            VisionStatTile("Lines", lines.size.coerceAtLeast(1).toString(), "check", 2),
            VisionStatTile("Read time", "$seconds sec", "schedule", 3)
        )
        return advisory to stats
    }

    private fun extractMedicineName(lines: List<String>, strength: String?): String {
        val candidateLine = lines.firstOrNull { line ->
            val letters = line.count { it.isLetter() }
            letters >= 3 &&
                !line.startsWith("take ", ignoreCase = true) &&
                !line.startsWith("do not", ignoreCase = true) &&
                !line.startsWith("rx", ignoreCase = true) &&
                !line.startsWith("refill", ignoreCase = true)
        } ?: lines.firstOrNull().orEmpty()

        var cleaned = candidateLine
        if (strength != null) {
            cleaned = cleaned.replace(strength, "", ignoreCase = true)
        }
        cleaned = cleaned
            .replace(Regex("""\b(rx|usp|bp|ip|tablets?|capsules?|syrup)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[^A-Za-z0-9\s-]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        val shortName = cleaned.split(" ").take(2).joinToString(" ").trim()
        return if (shortName.length >= 2) shortName.take(18) else "Medicine label"
    }

    private fun buildCurrencySummary(
        text: String,
        lines: List<String>,
        confidence: Float?,
        symbolMatch: MatchResult?,
        wordMatch: MatchResult?
    ): Pair<String, List<VisionStatTile>> {
        val (denomination, currencyCode) = when {
            symbolMatch != null -> {
                val rawSym = symbolMatch.groupValues[1].uppercase()
                val amount = symbolMatch.groupValues[2]
                val code = when {
                    rawSym.contains("₹") || rawSym.startsWith("RS") || rawSym == "INR" -> "INR"
                    rawSym.contains("$") || rawSym == "USD" -> "USD"
                    rawSym.contains("€") || rawSym == "EUR" -> "EUR"
                    rawSym.contains("£") || rawSym == "GBP" -> "GBP"
                    else -> rawSym
                }
                val prefix = when (code) {
                    "INR" -> "₹"
                    "USD" -> "$"
                    "EUR" -> "€"
                    "GBP" -> "£"
                    else -> ""
                }
                "$prefix$amount" to code
            }
            wordMatch != null -> {
                val value = wordMatch.groupValues[1].replaceFirstChar { it.uppercase() }
                val unit = wordMatch.groupValues[2].lowercase()
                val code = when {
                    unit.startsWith("rupee") -> "INR"
                    unit.startsWith("dollar") -> "USD"
                    unit.startsWith("euro") -> "EUR"
                    unit.startsWith("pound") -> "GBP"
                    else -> "Note"
                }
                value to code
            }
            else -> {
                val fallbackNum = Regex("""\b(2000|500|200|100|50|20|10|5|1)\b""").find(text)?.value
                (fallbackNum ?: "Detected") to "Check note"
            }
        }

        val confLabel = when {
            confidence == null -> "High"
            confidence >= 0.8f -> "High"
            confidence >= 0.55f -> "Medium"
            else -> "Low"
        }

        val stats = listOf(
            VisionStatTile("Denomination", denomination, "currency", 0),
            VisionStatTile("Currency", currencyCode, "info", 1),
            VisionStatTile("Confidence", confLabel, "check", 2),
            VisionStatTile("Lines read", lines.size.coerceAtLeast(1).toString(), "visibility", 3)
        )
        return "Verify tactile security marks" to stats
    }

    private fun buildDocumentSummary(
        text: String,
        sentences: List<String>,
        lines: List<String>,
        speechRate: Float
    ): Pair<String, List<VisionStatTile>> {
        val words = text.split(Regex("""\s+""")).filter { it.any { c -> c.isLetterOrDigit() } }
        val wordCount = words.size.coerceAtLeast(1)
        val effectiveWpm = (150f * speechRate.coerceIn(0.5f, 2.0f))
        val seconds = ceil((wordCount / effectiveWpm) * 60f).toInt().coerceAtLeast(1)
        val readTime = if (seconds >= 60) {
            "${seconds / 60}m ${seconds % 60}s"
        } else {
            "$seconds sec"
        }

        val docType = when {
            RECEIPT_KEYWORDS.containsMatchIn(text) -> "Receipt"
            wordCount <= 14 && lines.size <= 4 -> "Label"
            else -> "Document"
        }

        val stats = listOf(
            VisionStatTile("Type", docType, "visibility", 0),
            VisionStatTile("Words", wordCount.toString(), "info", 1),
            VisionStatTile("Sentences", sentences.size.toString(), "check", 2),
            VisionStatTile("Est. read", readTime, "schedule", 3)
        )
        return "Scanned offline on-device" to stats
    }

    private fun extractFirstWord(sentence: String): String {
        return sentence.split(Regex("""\s+"""))
            .map { it.trim('.', ',', ';', ':', '!', '?', '"', '\'', '(', ')') }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
    }
}
