package br.com.nossacasa

import org.junit.Assert.assertEquals
import org.junit.Test

class BrazilDateTimeTest {
    @Test
    fun formatsUtcChatTimestampInBrasiliaTime() {
        assertEquals(
            "27/12/2026 às 14:26",
            BrazilDateTime.formatChatTimestamp("2026-12-27T17:26:24.867108+00:00")
        )
    }

    @Test
    fun formatsZuluTimestampInBrasiliaTime() {
        assertEquals(
            "27/12/2026 às 14:26",
            BrazilDateTime.formatChatTimestamp("2026-12-27T17:26:24Z")
        )
    }
}
