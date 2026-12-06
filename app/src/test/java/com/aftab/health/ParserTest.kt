package com.aftab.health

import org.junit.Assert.assertEquals
import org.junit.Test

class ParserTest {
    @Test fun parsesEnglishWeightAndSteps() {
        val result = parseSummary("Weight: 68.5 kg, 7300 steps")
        assertEquals(listOf("Weight", "Steps"), result.map { it.type })
        assertEquals(68.5, result[0].value, 0.001)
        assertEquals(7300.0, result[1].value, 0.001)
    }
    @Test fun parsesPersianDigits() {
        val result = parseSummary("وزن: ۶۸ کیلو")
        assertEquals(68.0, result.single().value, 0.001)
    }
    @Test fun returnsNoValuesForUnstructuredText() {
        assertEquals(0, parseSummary("Today I felt good").size)
    }
}
