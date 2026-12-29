package br.com.nossacasa

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.functions.functions
import io.ktor.client.call.body
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private fun JsonObject.homeText(key: String): String =
    this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

private fun JsonObject.homeRows(key: String): List<JsonObject> =
    (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

@Composable
internal fun AdminDashboardInsights(onOpenStatistics: () -> Unit, onOpenSystem: () -> Unit) {
    var statistics by remember { mutableStateOf<JsonObject?>(null) }
    var system by remember { mutableStateOf<JsonObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }

    LaunchedEffect(refresh) {
        loading = true
        failed = false
        statistics = runCatching {
            SupabaseProvider.client.functions.invoke(
                function = "nossa-casa-admin-operations",
                body = buildJsonObject { put("action", "statistics") }
            ).body<JsonObject>().get("data") as? JsonObject
        }.getOrNull()
        system = runCatching {
            SupabaseProvider.client.functions.invoke(
                function = "nossa-casa-admin-operations",
                body = buildJsonObject { put("action", "system") }
            ).body<JsonObject>().get("data") as? JsonObject
        }.getOrNull()
        failed = statistics == null && system == null
        loading = false
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Crescimento e conversão", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, color = AdminText)
                        Text("Indicadores calculados a partir dos eventos registrados.",
                            style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                    }
                    TextButton(onClick = onOpenStatistics) { Text("Detalhes") }
                }
                if (loading) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    val data = statistics
                    val metrics = listOf(
                        "Ativos hoje" to data?.homeText("active_users_1d").orEmpty(),
                        "Ativos em 7 dias" to data?.homeText("active_users_7d").orEmpty(),
                        "Ativos em 30 dias" to data?.homeText("active_users_30d").orEmpty(),
                        "Cancelamentos (30 dias)" to data?.homeText("churned_subscriptions_30d").orEmpty()
                    )
                    metrics.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (label, value) ->
                                Column(Modifier.weight(1f).background(AdminBg, RoundedCornerShape(12.dp)).padding(11.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = AdminMuted)
                                    Text(value.ifBlank { "Aguardando dados" }, style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold, color = if (value.isBlank()) AdminMuted else AdminText)
                                }
                            }
                        }
                    }
                    val series = data?.homeRows("subscription_monthly_series").orEmpty().takeLast(6)
                    Text("Evolução das assinaturas", style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold, color = AdminText)
                    if (series.isEmpty()) {
                        Text("O histórico mensal aparecerá quando houver registros suficientes.",
                            style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                    } else {
                        val maxValue = series.maxOf { row ->
                            maxOf(row.homeText("new_subscriptions").toIntOrNull() ?: 0,
                                row.homeText("cancellations").toIntOrNull() ?: 0,
                                row.homeText("delinquent").toIntOrNull() ?: 0)
                        }.coerceAtLeast(1)
                        series.forEach { row ->
                            val newCount = row.homeText("new_subscriptions").toIntOrNull() ?: 0
                            val canceled = row.homeText("cancellations").toIntOrNull() ?: 0
                            val late = row.homeText("delinquent").toIntOrNull() ?: 0
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(row.homeText("month"), style = MaterialTheme.typography.labelMedium,
                                    color = AdminText, fontWeight = FontWeight.SemiBold)
                                HomeSeriesBar("Novas", newCount, maxValue, AdminGreen)
                                HomeSeriesBar("Cancelamentos", canceled, maxValue, AdminRed)
                                HomeSeriesBar("Em atraso", late, maxValue, Color(0xFFB58A52))
                            }
                        }
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Atividade recente", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, color = AdminText)
                        Text("Ocorrências registradas pelo sistema", style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                    }
                    TextButton(onClick = onOpenSystem) { Text("Ver alertas") }
                }
                if (loading) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
                } else {
                    val events = system?.homeRows("recent_events").orEmpty().take(5)
                    if (events.isEmpty()) {
                        Text(if (failed) "Não foi possível carregar a atividade. Tente atualizar o painel."
                            else "Nenhuma atividade recente foi registrada.",
                            style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                    } else {
                        events.forEachIndexed { index, event ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(homeEventLabel(event.homeText("event_name")),
                                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = AdminText)
                                if (event.homeText("message").isNotBlank()) {
                                    Text(event.homeText("message"), style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                                }
                                Text(event.homeText("created_at").replace("T", " ").take(16),
                                    style = MaterialTheme.typography.labelSmall, color = AdminMuted)
                            }
                            if (index != events.lastIndex) androidx.compose.material3.HorizontalDivider(color = AdminSoftNeutral)
                        }
                    }
                }
                if (failed) TextButton(onClick = { refresh++ }) { Text("Tentar novamente") }
            }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Saúde da operação", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, color = AdminText)
                val alerts = system?.homeRows("recent_events").orEmpty().filter {
                    it.homeText("severity").lowercase() in setOf("warning", "critical", "error")
                }
                Text(if (loading) "Verificando ocorrências..." else "${alerts.size} ocorrência(s) de atenção recente(s)",
                    style = MaterialTheme.typography.bodyMedium, color = if (alerts.isNotEmpty()) AdminRed else AdminMuted)
                Text("Os alertas detalhados e ações de diagnóstico ficam na área Saúde do sistema.",
                    style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                TextButton(onClick = onOpenSystem) { Text("Abrir saúde do sistema") }
            }
        }
    }
}

@Composable
private fun HomeSeriesBar(label: String, count: Int, maximum: Int, accent: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$label: $count", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = AdminMuted)
        LinearProgressIndicator(progress = { count.toFloat() / maximum.toFloat() },
            modifier = Modifier.weight(1.2f).height(6.dp), color = accent, trackColor = AdminSoftNeutral)
    }
}

private fun homeEventLabel(value: String): String = when (value.lowercase()) {
    "user_created", "signup_completed" -> "Novo cadastro"
    "subscription_created" -> "Nova assinatura"
    "subscription_renewed" -> "Assinatura renovada"
    "subscription_canceled", "subscription_cancelled" -> "Assinatura cancelada"
    "payment_failed" -> "Falha no pagamento"
    "notification_failed" -> "Falha no envio de notificação"
    "login_failed" -> "Falha de acesso"
    "database_error" -> "Falha no banco de dados"
    "sync_failed" -> "Falha de sincronização"
    "app_crash" -> "Falha no aplicativo"
    else -> "Ocorrência do sistema"
}
