package br.com.nossacasa

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object BrazilDateTime {
    val zone: ZoneId = ZoneId.of("America/Sao_Paulo")
    private val chatFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm", Locale("pt", "BR"))

    fun formatChatTimestamp(value: String): String = runCatching {
        OffsetDateTime.parse(value).atZoneSameInstant(zone).format(chatFormatter)
    }.recoverCatching {
        Instant.parse(value).atZone(zone).format(chatFormatter)
    }.getOrDefault(value)
}
