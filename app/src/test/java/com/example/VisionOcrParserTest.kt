package com.example

import com.example.viewmodel.VisionSubMode
import com.example.vision.RawOcrOutput
import com.example.vision.VisionOcrOutcome
import com.example.vision.VisionOcrParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionOcrParserTest {

    @Test
    fun `parses medicine bottle label into structured stats and sentences`() {
        val raw = RawOcrOutput(
            fullText = "Paracetamol 650 mg\nTake 1 tablet after meals. Do not exceed 4 doses in 24 hours.",
            lines = listOf(
                "Paracetamol 650 mg",
                "Take 1 tablet after meals.",
                "Do not exceed 4 doses in 24 hours."
            ),
            averageConfidence = 0.94f
        )

        val outcome = VisionOcrParser.parse(raw, VisionSubMode.READ, capturedUri = null)
        assertTrue(outcome is VisionOcrOutcome.Success)
        val result = (outcome as VisionOcrOutcome.Success).result

        assertEquals(3, result.sentences.size)
        assertEquals("Confirm with a pharmacist", result.advisoryText)
        assertEquals("Paracetamol", result.stats[0].value)
        assertEquals("650 mg", result.stats[1].value)
        assertEquals("1 tablet", result.stats[2].value)
        assertEquals("4", result.stats[3].value)
    }

    @Test
    fun `parses prescription label using drug suffix and timing extraction`() {
        val raw = RawOcrOutput(
            fullText = "Rx #40219\nLisinopril 10 mg\nTake 1 tablet once daily.",
            lines = listOf(
                "Rx #40219",
                "Lisinopril 10 mg",
                "Take 1 tablet once daily."
            ),
            averageConfidence = 0.93f
        )

        val outcome = VisionOcrParser.parse(raw, VisionSubMode.READ, capturedUri = null)
        assertTrue(outcome is VisionOcrOutcome.Success)
        val result = (outcome as VisionOcrOutcome.Success).result

        assertEquals("Confirm with a pharmacist", result.advisoryText)
        assertEquals("Lisinopril", result.stats[0].value)
        assertEquals("10 mg", result.stats[1].value)
        assertEquals("1 tablet", result.stats[2].value)
        assertEquals("Timing", result.stats[3].label)
        assertEquals("Once daily", result.stats[3].value)
    }

    @Test
    fun `parses safety, direction, place, and all-caps signboards offline`() {
        val safetyOutcome = VisionOcrParser.parse(
            RawOcrOutput(
                fullText = "CAUTION\nWET FLOOR",
                lines = listOf("CAUTION", "WET FLOOR"),
                averageConfidence = 0.95f
            ),
            VisionSubMode.READ,
            capturedUri = null
        )
        assertTrue(safetyOutcome is VisionOcrOutcome.Success)
        val safetyResult = (safetyOutcome as VisionOcrOutcome.Success).result
        assertEquals("Safety Sign", safetyResult.stats[0].value)
        assertEquals("Safety notice — check surroundings", safetyResult.advisoryText)

        val transitOutcome = VisionOcrParser.parse(
            RawOcrOutput(
                fullText = "Platform 4\nNorth Gate Exit",
                lines = listOf("Platform 4", "North Gate Exit"),
                averageConfidence = 0.92f
            ),
            VisionSubMode.READ,
            capturedUri = null
        )
        assertTrue(transitOutcome is VisionOcrOutcome.Success)
        val transitResult = (transitOutcome as VisionOcrOutcome.Success).result
        assertEquals("Direction Sign", transitResult.stats[0].value)
        assertEquals("Signboard read offline on-device", transitResult.advisoryText)

        val storeOutcome = VisionOcrParser.parse(
            RawOcrOutput(
                fullText = "Greenleaf Pharmacy\nOpen 9 AM to 9 PM",
                lines = listOf("Greenleaf Pharmacy", "Open 9 AM to 9 PM"),
                averageConfidence = 0.90f
            ),
            VisionSubMode.READ,
            capturedUri = null
        )
        assertTrue(storeOutcome is VisionOcrOutcome.Success)
        assertEquals("Place Sign", (storeOutcome as VisionOcrOutcome.Success).result.stats[0].value)

        val allCapsOutcome = VisionOcrParser.parse(
            RawOcrOutput(
                fullText = "BLUE LOTUS GALLERY",
                lines = listOf("BLUE LOTUS GALLERY"),
                averageConfidence = 0.91f
            ),
            VisionSubMode.READ,
            capturedUri = null
        )
        assertTrue(allCapsOutcome is VisionOcrOutcome.Success)
        assertEquals("Signboard", (allCapsOutcome as VisionOcrOutcome.Success).result.stats[0].value)
    }

    @Test
    fun `deduplicates substantially identical live signboard snippets`() {
        assertTrue(
            VisionOcrParser.isSubstantiallySameLiveText(
                "CAUTION WET FLOOR",
                "Caution: wet floor!"
            )
        )
        assertFalse(
            VisionOcrParser.isSubstantiallySameLiveText(
                "Platform 4 North Exit",
                "Paracetamol 650 mg"
            )
        )
    }

    @Test
    fun `parses general multi-sentence document with accurate word and sentence stats`() {
        val raw = RawOcrOutput(
            fullText = "Appointment Reminder\nDr. Patel will see you on Tuesday at 10:30 AM. Please bring your prescription list.",
            lines = listOf(
                "Appointment Reminder",
                "Dr. Patel will see you on Tuesday at 10:30 AM.",
                "Please bring your prescription list."
            ),
            averageConfidence = 0.91f
        )

        val outcome = VisionOcrParser.parse(raw, VisionSubMode.READ, capturedUri = null)
        assertTrue(outcome is VisionOcrOutcome.Success)
        val result = (outcome as VisionOcrOutcome.Success).result

        // "Dr." should not split mid-sentence
        assertEquals(3, result.sentences.size)
        assertTrue(result.sentences[1].startsWith("Dr. Patel"))
        assertEquals("Document", result.stats[0].value)
        assertEquals("Scanned offline on-device", result.advisoryText)
    }

    @Test
    fun `parses currency note denomination`() {
        val raw = RawOcrOutput(
            fullText = "RESERVE BANK OF INDIA\n₹500\nFIVE HUNDRED RUPEES",
            lines = listOf("RESERVE BANK OF INDIA", "₹500", "FIVE HUNDRED RUPEES"),
            averageConfidence = 0.88f
        )

        val outcome = VisionOcrParser.parse(raw, VisionSubMode.CURRENCY, capturedUri = null)
        assertTrue(outcome is VisionOcrOutcome.Success)
        val result = (outcome as VisionOcrOutcome.Success).result

        assertEquals("₹500", result.stats[0].value)
        assertEquals("INR", result.stats[1].value)
        assertEquals("Verify tactile security marks", result.advisoryText)
    }

    @Test
    fun `returns BlurryOrEmpty when OCR detects no readable characters`() {
        val raw = RawOcrOutput(
            fullText = "   ...  ",
            lines = emptyList(),
            averageConfidence = 0.1f
        )

        val outcome = VisionOcrParser.parse(raw, VisionSubMode.READ, capturedUri = null)
        assertTrue(outcome is VisionOcrOutcome.BlurryOrEmpty)
    }
}
