package br.com.nossacasa

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.functions.functions
import io.ktor.client.call.body
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayInputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private fun JsonObject.advString(key: String): String = this[key]?.jsonPrimitive?.contentOrNull ?: ""
private fun JsonObject.advArray(key: String): List<JsonObject> =
    (this[key] as? JsonArray)?.mapNotNull { runCatching { it.jsonObject }.getOrNull() }.orEmpty()
private fun JsonElement?.advText(): String = when (this) {
    null, JsonNull -> ""
    is JsonPrimitive -> this.contentOrNull ?: toString()
    else -> toString()
}


private fun adminLabel(value: String): String = when (value.lowercase()) {
    "draft" -> "Rascunho"
    "scheduled" -> "Agendada"
    "sent" -> "Enviada"
    "queued" -> "Na fila"
    "delivered" -> "Entregue"
    "failed" -> "Falhou"
    "canceled", "cancelled" -> "Cancelada"
    "all" -> "Todos os clientes"
    "active_subscribers" -> "Assinantes ativos"
    "free_users" -> "Clientes gratuitos"
    "new_users" -> "Novos clientes"
    "inactive_users" -> "Clientes inativos"
    "admins_only" -> "Equipe administrativa"
    "in_progress" -> "Em atendimento"
    "waiting_user" -> "Aguardando cliente"
    "resolved" -> "Resolvido"
    "closed" -> "Encerrado"
    "normal" -> "Normal"
    "high" -> "Alta"
    "urgent" -> "Urgente"
    "info" -> "Informativo"
    "warning" -> "Atenção"
    "critical" -> "Crítico"
    "admin" -> "Equipe"
    "user" -> "Cliente"
    else -> value.replace("_", " ").replaceFirstChar { it.uppercase() }
}
private fun adminEventName(value: String): String = when (value.lowercase()) {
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
private fun adminSettingName(key: String): String = when {
    key.contains("google_fee", true) -> "Taxa de referência da loja"
    key.contains("tax_reference", true) -> "Impostos de referência"
    key.contains("notification", true) -> "Configurações de notificações"
    key.contains("support", true) -> "Configurações de atendimento"
    key.contains("limit", true) -> "Limites operacionais"
    else -> "Parâmetro de operação"
}

internal data class PlayFinanceRow(
    val date: String?, val orderId: String?, val productId: String?, val currency: String,
    val gross: Long, val fee: Long, val tax: Long, val refund: Long, val net: Long, val raw: JsonObject
)

private fun normHeader(value: String): String =
    java.text.Normalizer.normalize(value.trim().lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
        .replace(Regex("[\\u0300-\\u036f]"), "").replace(Regex("[^a-z0-9]+"), " ").trim()

private fun parseCsvRows(source: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    val row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    while (i < source.length) {
        val ch = source[i]
        when {
            ch == '"' && quoted && i + 1 < source.length && source[i + 1] == '"' -> { cell.append('"'); i++ }
            ch == '"' -> quoted = !quoted
            ch == ',' && !quoted -> { row.add(cell.toString()); cell.setLength(0) }
            (ch == '\n' || ch == '\r') && !quoted -> {
                if (ch == '\r' && i + 1 < source.length && source[i + 1] == '\n') i++
                row.add(cell.toString()); cell.setLength(0)
                if (row.any { it.isNotBlank() }) rows.add(row.toList())
                row.clear()
            }
            else -> cell.append(ch)
        }
        i++
    }
    row.add(cell.toString())
    if (row.any { it.isNotBlank() }) rows.add(row)
    return rows
}

private fun decodeCsv(bytes: ByteArray): String = when {
    bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
        bytes.copyOfRange(2, bytes.size).toString(Charsets.UTF_16LE)
    bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
        bytes.copyOfRange(2, bytes.size).toString(Charsets.UTF_16BE)
    else -> bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
}

private fun extractCsv(bytes: ByteArray): ByteArray {
    if (bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && entry.name.lowercase(Locale.ROOT).endsWith(".csv")) {
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = zip.read(buffer)
                        if (count <= 0) break
                        out.write(buffer, 0, count)
                        require(out.size() <= 20 * 1024 * 1024) { "O CSV dentro do ZIP excede 20 MB." }
                    }
                    return out.toByteArray()
                }
            }
        }
        error("Não encontrei um CSV dentro do arquivo ZIP.")
    }
    return bytes
}

private fun moneyMinor(value: String): Long {
    val clean = value.trim().replace(" ", "").replace("$", "")
    if (clean.isBlank()) return 0L
    val normalized = if (clean.contains(',') && !clean.contains('.')) clean.replace(',', '.') else clean.replace(",", "")
    return BigDecimal(normalized).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
}

private fun playDate(value: String): String? {
    val raw = value.trim()
    if (raw.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return raw
    for (pattern in listOf("MMM d, yyyy", "MMMM d, yyyy", "dd/MM/yyyy")) {
        try {
            val parser = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(parser.parse(raw) ?: continue)
        } catch (_: Throwable) { }
    }
    return null
}

internal fun parsePlayEarnings(bytes: ByteArray): List<PlayFinanceRow> {
    require(bytes.size <= 25 * 1024 * 1024) { "O arquivo excede 25 MB." }
    val rows = parseCsvRows(decodeCsv(extractCsv(bytes)))
    require(rows.size >= 2) { "O relatório não contém transações." }
    val headers = rows.first().map(::normHeader)
    fun col(vararg names: String) = headers.indexOfFirst { it in names.map(::normHeader) }
    val typeCol = col("Transaction Type", "Tipo de transacao")
    val amountCol = col("Amount (Merchant Currency)", "Amount Merchant Currency", "Valor moeda do comerciante")
    val currencyCol = col("Merchant Currency", "Moeda do comerciante")
    require(typeCol >= 0 && amountCol >= 0 && currencyCol >= 0) {
        "Arquivo incompatível. Selecione o Relatório de ganhos do Google Play, não o relatório de vendas estimadas."
    }
    val dateCol = col("Transaction Date", "Data da transacao")
    val orderCol = col("Description", "Descricao")
    val skuCol = col("SKU ID", "ID do SKU")
    val titleCol = col("Product Title", "Titulo do produto")
    val packageCol = col("Package ID", "ID do pacote")
    require(packageCol >= 0) { "O relatório não contém a coluna Package ID. Não vou importar dados sem confirmar que pertencem a este aplicativo." }
    val result = mutableListOf<PlayFinanceRow>()
    for (line in rows.drop(1)) {
        fun field(index: Int) = if (index >= 0 && index < line.size) line[index].trim() else ""
        val packageId = field(packageCol)
        if (packageId.isNotBlank() && packageId != "br.com.nossacasa") continue
        val type = normHeader(field(typeCol))
        val amount = moneyMinor(field(amountCol))
        val gross = if (type == "charge" || type == "charge rebill" || type == "cobranca") amount else 0L
        val refund = if (type.startsWith("charge refund") || type.startsWith("reembolso de cobranca") || type.startsWith("chargeback")) kotlin.math.abs(amount) else 0L
        val fee = if (type.startsWith("google fee") || type.startsWith("taxa do google") || type.startsWith("chargeback fee")) -amount else 0L
        val tax = if (type.startsWith("tax") || type.startsWith("imposto")) -amount else 0L
        val raw = buildJsonObject {
            put("transaction_type", field(typeCol))
            put("product_title", field(titleCol))
            put("package_id", packageId)
            put("amount_merchant_currency", field(amountCol))
        }
        result.add(PlayFinanceRow(
            playDate(field(dateCol)), field(orderCol).ifBlank { null }, field(skuCol).ifBlank { null },
            field(currencyCol).uppercase(Locale.ROOT).ifBlank { "BRL" },
            gross, fee, tax, refund, amount, raw
        ))
        require(result.size <= 5000) { "O relatório tem mais de 5.000 linhas. Divida o período em arquivos menores." }
    }
    require(result.isNotEmpty()) { "Não encontrei transações do pacote br.com.nossacasa neste relatório." }
    return result
}

private fun playRowsJson(rows: List<PlayFinanceRow>) = JsonArray(rows.map { row ->
    buildJsonObject {
        row.date?.let { put("transaction_date", it) }
        row.orderId?.let { put("order_id", it) }
        row.productId?.let { put("product_id", it) }
        put("currency_code", row.currency)
        put("gross_minor", row.gross)
        put("fee_minor", row.fee)
        put("tax_minor", row.tax)
        put("refund_minor", row.refund)
        put("net_minor", row.net)
        put("original_data", row.raw)
    }
})

private fun exportData(section: String, data: JsonObject): Pair<List<String>, List<List<String>>> {
    val key = when (section) {
        "finance" -> "entries"
        "statistics" -> "daily_active_users"
        "notifications" -> "campaigns"
        "support" -> "tickets"
        "settings" -> "settings"
        else -> ""
    }
    val records = data.advArray(key)
    if (records.isNotEmpty()) {
        val columns = records.flatMap { it.keys }.distinct().take(16)
        return columns to records.map { item -> columns.map { item[it].advText() } }
    }
    val pairs = data.entries.map { it.key to it.value.advText() }
    return listOf("Indicador", "Valor") to pairs.map { listOf(it.first, it.second) }
}

private fun xmlSafe(value: String) = value.replace("&", "&amp;").replace("<", "&lt;")
    .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")

private fun excelColumn(index: Int): String {
    var n = index + 1
    var value = ""
    while (n > 0) {
        val rem = (n - 1) % 26
        value = ('A'.code + rem).toChar() + value
        n = (n - 1) / 26
    }
    return value
}

internal fun writeXlsx(output: OutputStream, title: String, headers: List<String>, rows: List<List<String>>) {
    ZipOutputStream(output).use { zip ->
        fun add(name: String, content: String) {
            zip.putNextEntry(java.util.zip.ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        add("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""")
        add("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
        add("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Relatorio" sheetId="1" r:id="rId1"/></sheets></workbook>""")
        add("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
        val sheet = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            (listOf(headers) + rows).forEachIndexed { rowIndex, row ->
                append("<row r=\"" + (rowIndex + 1) + "\">")
                row.forEachIndexed { colIndex, value ->
                    val ref = excelColumn(colIndex) + (rowIndex + 1)
                    append("<c r=\"" + ref + "\" t=\"inlineStr\"><is><t xml:space=\"preserve\">" + xmlSafe(value) + "</t></is></c>")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }
        add("xl/worksheets/sheet1.xml", sheet)
    }
}

private fun writePdf(output: OutputStream, title: String, headers: List<String>, rows: List<List<String>>) {
    val pdf = PdfDocument()
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 18f; isFakeBoldText = true }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f }
    val pages = (if (rows.isEmpty()) listOf(listOf("Sem registros")) else rows).chunked(38)
    pages.forEachIndexed { index, pageRows ->
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
        val canvas = page.canvas
        canvas.drawText("Nossa Casa | " + title, 32f, 42f, titlePaint)
        canvas.drawText("Gerado em " + SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt","BR")).format(Date()), 32f, 62f, bodyPaint)
        canvas.drawText(headers.joinToString(" | ").take(100), 32f, 90f, bodyPaint)
        var y = 112f
        pageRows.forEach { row ->
            val line = row.mapIndexed { i, v -> (headers.getOrNull(i) ?: "Campo") + ": " + v }
                .joinToString("   •   ").replace("\n", " ").take(145)
            canvas.drawText(line, 32f, y, bodyPaint)
            y += 18f
        }
        canvas.drawText("Página " + (index + 1) + " de " + pages.size, 32f, 818f, bodyPaint)
        pdf.finishPage(page)
    }
    pdf.writeTo(output)
    pdf.close()
}

private fun formatAdminMoney(minor: Long): String =
    java.text.NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(minor / 100.0)

private fun ledgerRowsCountLabel(count: Int): String =
    if (count == 1) "1 lançamento" else "$count lançamentos"

@Composable
private fun AdminFinanceMetric(label: String, value: String) {
    val background = when {
        label.contains("Bruto", true) || label.contains("Líquido", true) -> AdminSoftGreen
        label.contains("Taxa", true) || label.contains("Custos", true) -> AdminSoftNeutral
        label.contains("Imposto", true) || label.contains("Reembolso", true) -> AdminSoftRed
        else -> AdminSoftCream
    }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = background)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = AdminMuted)
            Text(value, fontWeight = FontWeight.Bold, color = AdminText, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun AdminFinanceTrendChart(series: List<JsonObject>, range: Int) {
    var selectedRange by remember { mutableStateOf(range) }
    val visible = series.takeLast(selectedRange)
    val maxValue = visible.maxOfOrNull {
        maxOf(
            it.advString("gross_minor").toLongOrNull() ?: 0L,
            it.advString("net_minor").toLongOrNull() ?: 0L,
            it.advString("operational_costs_minor").toLongOrNull() ?: 0L
        )
    }?.coerceAtLeast(1L) ?: 1L
    fun money(value: Long) = java.text.NumberFormat.getCurrencyInstance(Locale("pt","BR")).format(value / 100.0)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Evolução financeira", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Valores mensais importados do relatório oficial. Resultado considera as despesas cadastradas.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(3,6,12).forEach { count ->
                    FilterChip(selected = selectedRange == count, onClick = { selectedRange = count }, label = { Text("$count meses") })
                }
            }
            if (visible.isEmpty()) {
                Text("Adicione o relatório de ganhos da loja para visualizar a evolução por mês.")
            } else {
                visible.forEach { item ->
                    val month = item.advString("month")
                    val label = month.takeLast(2) + "/" + month.take(4)
                    val gross = item.advString("gross_minor").toLongOrNull() ?: 0L
                    val net = item.advString("net_minor").toLongOrNull() ?: 0L
                    val costs = item.advString("operational_costs_minor").toLongOrNull() ?: 0L
                    val result = item.advString("result_after_costs_minor").toLongOrNull() ?: (net-costs)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                        Text("Receita bruta • " + money(gross), style = MaterialTheme.typography.labelSmall)
                        LinearProgressIndicator(progress = { (gross.toFloat()/maxValue).coerceIn(0f,1f) }, modifier = Modifier.fillMaxWidth().height(7.dp))
                        Text("Valor líquido recebido • " + money(net), style = MaterialTheme.typography.labelSmall)
                        LinearProgressIndicator(progress = { (net.toFloat()/maxValue).coerceIn(0f,1f) }, modifier = Modifier.fillMaxWidth().height(7.dp), color = MaterialTheme.colorScheme.tertiary)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Despesas: " + money(costs), style = MaterialTheme.typography.labelSmall)
                            Text("Resultado: " + money(result), style = MaterialTheme.typography.labelSmall,
                                color = if (result < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                    if (item != visible.last()) androidx.compose.material3.HorizontalDivider()
                }
            }
        }
    }
}

@Composable
internal fun AdminAdvancedSection(section: String, role: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var payload by remember(section) { mutableStateOf<JsonObject?>(null) }
    var loading by remember(section) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableStateOf(0) }
    var campaignTitle by remember(section) { mutableStateOf("") }
    var campaignBody by remember(section) { mutableStateOf("") }
    var audience by remember(section) { mutableStateOf("all") }
    var scheduledAt by remember(section) { mutableStateOf("") }
    var settingKey by remember(section) { mutableStateOf("") }
    var settingValue by remember(section) { mutableStateOf("") }
    var settingDescription by remember(section) { mutableStateOf("") }
    var showRatesDialog by remember(section) { mutableStateOf(false) }
    var googleFeeRate by remember(section) { mutableStateOf("15") }
    var taxReferenceRate by remember(section) { mutableStateOf("6") }
    var financePeriod by remember(section) { mutableStateOf("all") }
    var showDemoData by remember(section) { mutableStateOf(false) }
    var loadingRates by remember { mutableStateOf(false) }

    suspend fun call(action: String, extra: JsonObject = JsonObject(emptyMap())): JsonObject {
        val response = SupabaseProvider.client.functions.invoke(
            function = "nossa-casa-admin-operations",
            body = buildJsonObject {
                put("action", action)
                extra.forEach { (key, value) -> put(key, value) }
            }
        )
        return response.body<JsonObject>()
    }

    suspend fun load() {
        loading = true
        error = null
        try {
            val action = if (section == "finance") "finance_imports" else section
            payload = if (section == "finance") call(action, buildJsonObject { put("period_filter", financePeriod) }) else call(action)
        } catch (_: Throwable) {
            error = "Não foi possível carregar este módulo. Verifique conexão e permissões."
        } finally { loading = false }
    }

    LaunchedEffect(section, refresh, financePeriod) { load() }
    val data = payload?.get("data") as? JsonObject ?: JsonObject(emptyMap())
    val table = exportData(section, data)

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { writePdf(it, section, table.first, table.second) }
            Toast.makeText(context, "PDF exportado.", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(context, "Falha ao exportar PDF.", Toast.LENGTH_LONG).show() }
    }
    val xlsxLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { writeXlsx(it, section, table.first, table.second) }
            Toast.makeText(context, "Planilha exportada.", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(context, "Falha ao exportar a planilha.", Toast.LENGTH_LONG).show() }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            saving = true
            message = null
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Não foi possível ler o arquivo.")
                val parsed = parsePlayEarnings(bytes)
                val dates = parsed.mapNotNull { it.date }.sorted()
                val filename = uri.lastPathSegment?.substringAfterLast('/')?.take(200)?.ifBlank { "google-play-earnings.csv" } ?: "google-play-earnings.csv"
                val result = call("save_finance_import", buildJsonObject {
                    put("source_file", filename)
                    put("report_type", "google_play_earnings")
                    if (dates.isNotEmpty()) { put("period_start", dates.first()); put("period_end", dates.last()) }
                    put("rows", playRowsJson(parsed))
                    put("notes", "Importado do Relatório de ganhos do Google Play.")
                })
                val resultData = result["data"] as? JsonObject
                val imported = resultData?.advString("rows_imported") ?: parsed.size.toString()
                val skipped = resultData?.advString("duplicate_rows_skipped") ?: "0"
                message = "Linhas importadas: " + imported + " • Duplicadas ignoradas: " + skipped
                refresh++
            } catch (e: Throwable) {
                message = e.message ?: "Não foi possível importar o relatório."
            } finally { saving = false }
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    "CENTRAL ADMINISTRATIVA",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = AdminGreen
                )
                Text(
                    when (section) {
                        "finance" -> "Financeiro e conciliação"
                        "statistics" -> "Estatísticas e atividade"
                        "notifications" -> "Campanhas de notificação"
                        "support" -> "Central de suporte"
                        "system" -> "Saúde do sistema"
                        "settings" -> "Configurações da plataforma"
                        else -> "Operações administrativas"
                    },
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = AdminText
                )
                Text(
                    when (section) {
                        "finance" -> "Importe o Relatório de ganhos do Google Play. Preços de catálogo não entram nos totais recebidos."
                        "statistics" -> "Indicadores calculados a partir dos eventos de uso registrados."
                        "notifications" -> "Crie comunicados, selecione o público e agende ou envie pela fila automática."
                        "support" -> "Acompanhe solicitações, responda usuários e atualize prioridades e status."
                        "system" -> "Resumo operacional de banco, dispositivos push e notificações pendentes."
                        "settings" -> "Parâmetros administrativos. Apenas OWNER pode alterar."
                        else -> ""
                    },
                    style = MaterialTheme.typography.bodySmall, color = AdminMuted
                )
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { scope.launch { load() } }) { Text("Atualizar") }
                TextButton(onClick = { pdfLauncher.launch("Nossa-Casa-" + section + ".pdf") }) { Text("PDF") }
                TextButton(onClick = { xlsxLauncher.launch("Nossa-Casa-" + section + ".xlsx") }) { Text("Planilha") }
            }
        }
        if (section == "statistics" || section == "finance") {
            FilterChip(selected = showDemoData, onClick = { showDemoData = !showDemoData }, label = { Text(if (showDemoData) "Ocultar demonstração" else "Ver dados demonstrativos") })
            if (showDemoData) {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFE8D8B5)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3D6))) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("DADOS DEMONSTRATIVOS • NÃO REAIS", fontWeight = FontWeight.Bold, color = Color(0xFF704B00))
                        if (section == "statistics") {
                            Text("Exemplo ilustrativo: 12 novas assinaturas, 3 cancelamentos e 2 contas em carência no mês.")
                            Text("Os números são fictícios e não são enviados ao banco de dados.")
                        } else {
                            Text("Exemplo ilustrativo: receita bruta R$ 1.000, taxas R$ 150, impostos R$ 60, custos R$ 200 e resultado R$ 590.")
                            Text("Valores fictícios. Não entram nos totais, gráficos, extratos nem exportações reais.")
                        }
                    }
                }
            }
        }
        if (loading) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
        } else if (error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { refresh++ }) { Text("Tentar novamente") }
        } else {
            when (section) {
                "finance" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("month" to "Este mês", "last_3_months" to "Últimos 3 meses", "year" to "Este ano", "all" to "Todo período").forEach { (key, label) ->
                            FilterChip(selected = financePeriod == key, onClick = { financePeriod = key }, label = { Text(label) })
                        }
                    }
                    Text("Período: " + data.advString("period_start") + " até " + data.advString("period_end"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val totals = data["totals"] as? JsonObject
                    fun money(key: String): String {
                        val minor = totals?.advString(key)?.toLongOrNull() ?: 0L
                        return java.text.NumberFormat.getCurrencyInstance(Locale("pt","BR")).format(minor / 100.0)
                    }
                    if (role == "owner") {
                        TextButton(onClick = {
                            showRatesDialog = true
                            loadingRates = true
                            scope.launch {
                                try {
                                    val settingsData = call("settings")["data"] as? JsonObject
                                    val settings = settingsData?.advArray("settings").orEmpty()
                                    googleFeeRate = settings.firstOrNull { it.advString("setting_key") == "finance_google_fee_reference_percent" }?.get("setting_value").advText().ifBlank { "15" }
                                    taxReferenceRate = settings.firstOrNull { it.advString("setting_key") == "finance_tax_reference_percent" }?.get("setting_value").advText().ifBlank { "6" }
                                } catch (_: Throwable) { message = "Não foi possível carregar as taxas salvas." }
                                finally { loadingRates = false }
                            }
                        }) { Text(if (loadingRates) "Carregando taxas..." else "Configurar taxas de referência") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) { AdminFinanceMetric("Bruto", money("gross_minor")) }
                        Column(Modifier.weight(1f)) { AdminFinanceMetric("Taxas Google", money("fees_minor")) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) { AdminFinanceMetric("Impostos", money("taxes_minor")) }
                        Column(Modifier.weight(1f)) { AdminFinanceMetric("Reembolsos", money("refunds_minor")) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) { AdminFinanceMetric("Custos do período", money("operational_costs_minor")) }
                        Column(Modifier.weight(1f)) { AdminFinanceMetric("Resultado após custos", money("net_after_costs_minor")) }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Valor líquido do relatório", fontWeight = FontWeight.SemiBold)
                            Text(money("net_minor"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(data.advString("note"), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    AdminFinanceTrendChart(data.advArray("monthly_series"), 12)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Movimentações", style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold, color = AdminText)
                            Text("Transações conciliadas no período", style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                        }
                        Text(ledgerRowsCountLabel(data.advArray("entries").size),
                            style = MaterialTheme.typography.labelMedium, color = AdminMuted)
                    }
                    val ledgerRows = data.advArray("entries")
                    if (ledgerRows.isEmpty()) {
                        AdminAdvancedEmptyState(
                            title = "Nenhuma movimentação neste período",
                            description = "As transações aparecerão aqui depois da importação e conciliação do relatório oficial."
                        )
                    }
                    ledgerRows.take(100).forEach { entry ->
                        val grossValue = entry.advString("gross_minor").toLongOrNull() ?: 0L
                        val feeValue = entry.advString("fee_minor").toLongOrNull() ?: 0L
                        val taxValue = entry.advString("tax_minor").toLongOrNull() ?: 0L
                        val refundValue = entry.advString("refund_minor").toLongOrNull() ?: 0L
                        val netValue = entry.advString("net_minor").toLongOrNull() ?: 0L
                        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(entry.advString("transaction_date").ifBlank { "Data não informada" },
                                            fontWeight = FontWeight.SemiBold, color = AdminText)
                                        Text("Moeda: " + entry.advString("currency_code").ifBlank { "Não informada" },
                                            style = MaterialTheme.typography.labelSmall, color = AdminMuted)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = AdminSoftGreen
                                    ) {
                                        Text(formatAdminMoney(netValue), modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = AdminGreen)
                                    }
                                }
                                androidx.compose.material3.HorizontalDivider(color = AdminSoftNeutral)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Valor bruto", style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                                    Text(formatAdminMoney(grossValue), style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold, color = AdminText)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Taxas da loja", style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                                    Text(formatAdminMoney(feeValue), style = MaterialTheme.typography.bodySmall, color = AdminText)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Impostos", style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                                    Text(formatAdminMoney(taxValue), style = MaterialTheme.typography.bodySmall, color = AdminText)
                                }
                                if (refundValue != 0L) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Reembolsos", style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                                        Text(formatAdminMoney(refundValue), style = MaterialTheme.typography.bodySmall, color = AdminRed)
                                    }
                                }
                            }
                        }
                    }
                    Text("Comparação de ganhos e perdas", fontWeight = FontWeight.SemiBold)
                    Text("As barras mostram receita bruta e valor líquido do Google. O resultado após despesas identifica meses positivos e negativos.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (role in setOf("owner","admin","finance")) {
                        Button(enabled = !saving, onClick = { importLauncher.launch(arrayOf("application/zip","text/csv","application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (saving) "Importando..." else "Importar relatório de ganhos (arquivo de dados)")
                        }
                    }
                    message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    Text("Relatórios importados", fontWeight = FontWeight.SemiBold)
                    val imports = data.advArray("imports")
                    if (imports.isEmpty()) Text("Nenhum relatório oficial importado ainda.")
                    imports.forEach { item ->
                        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.advString("source_file"), fontWeight = FontWeight.SemiBold)
                                Text("Período: " + item.advString("period_start") + " a " + item.advString("period_end"))
                                Text("Linhas: " + item.advString("row_count") + " • Importado: " + item.advString("imported_at").take(10))
                            }
                        }
                    }
                    if (showRatesDialog) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { if (!saving && !loadingRates) showRatesDialog = false },
                            title = { Text("Taxas de referência") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(googleFeeRate, { googleFeeRate = it }, label = { Text("Taxa Google estimada (%)") }, singleLine = true)
                                    OutlinedTextField(taxReferenceRate, { taxReferenceRate = it }, label = { Text("Impostos estimados (%)") }, singleLine = true)
                                    Text("Esses percentuais são apenas referências de planejamento. Os totais financeiros continuam usando os valores reais importados do relatório Google Play.", style = MaterialTheme.typography.bodySmall)
                                }
                            },
                            confirmButton = {
                                TextButton(enabled = !saving && (googleFeeRate.toDoubleOrNull() ?: -1.0) in 0.0..100.0 && (taxReferenceRate.toDoubleOrNull() ?: -1.0) in 0.0..100.0, onClick = {
                                    saving = true
                                    scope.launch {
                                        try {
                                            call("save_setting", buildJsonObject {
                                                put("setting_key", "finance_google_fee_reference_percent")
                                                put("setting_value", JsonPrimitive(googleFeeRate.toDouble()))
                                                put("description", "Taxa Google estimada para planejamento, não usada na conciliação.")
                                            })
                                            call("save_setting", buildJsonObject {
                                                put("setting_key", "finance_tax_reference_percent")
                                                put("setting_value", JsonPrimitive(taxReferenceRate.toDouble()))
                                                put("description", "Impostos estimados para planejamento, não usados na conciliação.")
                                            })
                                            message = "Taxas de referência salvas."
                                            showRatesDialog = false
                                            refresh++
                                        } catch (_: Throwable) { message = "Não foi possível salvar as taxas." }
                                        finally { saving = false }
                                    }
                                }) { Text(if (saving) "Salvando..." else "Salvar") }
                            },
                            dismissButton = { TextButton(onClick = { if (!saving) showRatesDialog = false }) { Text("Cancelar") } }
                        )
                    }
                }
                "statistics" -> {
                    val metrics = listOf(
                        "Usuários cadastrados" to data.advString("total_users"),
                        "Novos usuários (30 dias)" to data.advString("new_users_30d"),
                        "Usuários ativos hoje" to data.advString("active_users_1d"),
                        "Usuários ativos em 7 dias" to data.advString("active_users_7d"),
                        "Usuários ativos em 30 dias" to data.advString("active_users_30d"),
                        "Compradores" to data.advString("buyers"),
                        "Receita recorrente mensal estimada" to java.text.NumberFormat.getCurrencyInstance(Locale("pt","BR")).format((data.advString("mrr_minor").toLongOrNull() ?: 0L) / 100.0),
                        "Receita média mensal por cliente" to java.text.NumberFormat.getCurrencyInstance(Locale("pt","BR")).format((data.advString("arpu_minor").toLongOrNull() ?: 0L) / 100.0),
                        "Assinantes pagantes" to data.advString("paying_subscribers"),
                        "Cancelamentos (30 dias)" to data.advString("churned_subscriptions_30d"),
                        "Taxa de cancelamento estimada" to (data.advString("churn_rate_30d_percent").ifBlank { "Sem base suficiente" } + if (data.advString("churn_rate_30d_percent").isNotBlank()) "%" else ""),
                        "Conversão em compradores" to (data.advString("conversion_rate_percent").ifBlank { "Aguardando dados" } + if (data.advString("conversion_rate_percent").isNotBlank()) "%" else ""),
                        "Retenção no 7º dia" to (data.advString("d7_retention_percent").ifBlank { "Aguardando dados" } + if (data.advString("d7_retention_percent").isNotBlank()) "%" else ""),
                        "Eventos em 90 dias" to data.advString("events_recorded_90d"),
                        "Transações verificadas" to data.advString("verified_transactions"),
                        "Assinaturas ativas" to data.advString("active_subscriptions")
                    )
                    metrics.chunked(2).forEachIndexed { rowIndex, pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (label, value) ->
                                Card(
                                    Modifier.weight(1f),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = when {
                                            label.contains("Cancelamento", true) -> AdminSoftRed
                                            label.contains("MRR", true) || label.contains("Ativos", true) -> AdminSoftGreen
                                            else -> Color.White
                                        }
                                    )
                                ) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(13.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = AdminMuted,
                                            minLines = 2
                                        )
                                        Text(
                                            if (value.isBlank()) "Aguardando dados" else value,
                                            style = if (value.isBlank()) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (value.isBlank()) AdminMuted else AdminText
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    if (data.advString("subscription_metrics_note").isNotBlank()) {
                        Text(data.advString("subscription_metrics_note"),
                            style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Evolução de assinaturas", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, color = AdminText)
                        Text("Novas adesões, cancelamentos e situações de atraso nos últimos meses.",
                            style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                    }
                    val subscriptionSeries = data.advArray("subscription_monthly_series")
                    if (subscriptionSeries.isNotEmpty()) {
                        val maxSubscription = subscriptionSeries.maxOf { maxOf(
                            it.advString("new_subscriptions").toIntOrNull() ?: 0,
                            it.advString("cancellations").toIntOrNull() ?: 0,
                            it.advString("delinquent").toIntOrNull() ?: 0
                        ) }.coerceAtLeast(1)
                        subscriptionSeries.forEach { month ->
                            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(month.advString("month"), fontWeight = FontWeight.SemiBold)
                                    val newCount = month.advString("new_subscriptions").toIntOrNull() ?: 0
                                    val canceledCount = month.advString("cancellations").toIntOrNull() ?: 0
                                    val lateCount = month.advString("delinquent").toIntOrNull() ?: 0
                                    Text("Novas: $newCount")
                                    LinearProgressIndicator(progress = { newCount.toFloat() / maxSubscription }, modifier = Modifier.fillMaxWidth().height(6.dp))
                                    Text("Cancelamentos: $canceledCount")
                                    LinearProgressIndicator(progress = { canceledCount.toFloat() / maxSubscription }, modifier = Modifier.fillMaxWidth().height(6.dp))
                                    Text("Em atraso / carência: $lateCount")
                                    LinearProgressIndicator(progress = { lateCount.toFloat() / maxSubscription }, modifier = Modifier.fillMaxWidth().height(6.dp))
                                }
                            }
                        }
                    } else AdminAdvancedEmptyState(
                        title = "Histórico ainda não disponível",
                        description = "A evolução aparecerá aqui quando houver registros mensais suficientes de novas assinaturas, cancelamentos e pagamentos em atraso."
                    )
                    val planRows = data.advArray("plan_distribution")
                    if (planRows.isNotEmpty()) {
                        Text("Assinaturas por plano", fontWeight = FontWeight.SemiBold)
                        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                planRows.forEach { plan ->
                                    val count = plan.advString("subscriptions").toIntOrNull() ?: 0
                                    val share = (plan.advString("share_percent").toFloatOrNull() ?: 0f).coerceIn(0f,100f)
                                    Text(plan.advString("plan").replaceFirstChar { it.uppercase() } + " • $count")
                                    LinearProgressIndicator(progress = { share / 100f }, modifier = Modifier.fillMaxWidth().height(8.dp))
                                    Text(String.format(Locale("pt","BR"), "%.1f%% da base ativa", share), style = MaterialTheme.typography.labelSmall, color = AdminMuted)
                                }
                            }
                        }
                    } else {
                        Text("Ainda não há assinaturas recorrentes verificadas para distribuir por plano.", style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                    }
                    Text(data.advString("note"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Atividade diária", fontWeight = FontWeight.SemiBold, color = AdminText)
                    val dailyActivity = data.advArray("daily_active_users").takeLast(14)
                    val maxDaily = dailyActivity.maxOfOrNull { it.advString("active_users").toIntOrNull() ?: 0 }?.coerceAtLeast(1) ?: 1
                    if (dailyActivity.isEmpty()) {
                        AdminAdvancedEmptyState(
                            title = "Atividade ainda não registrada",
                            description = "Os dados diários serão apresentados aqui quando houver eventos de uso disponíveis."
                        )
                    } else {
                        Card(
                            Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Usuários ativos por dia", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                dailyActivity.forEach { day ->
                                    val active = day.advString("active_users").toIntOrNull() ?: 0
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(day.advString("date").takeLast(5), modifier = Modifier.width(52.dp), style = MaterialTheme.typography.labelSmall, color = AdminMuted)
                                        LinearProgressIndicator(
                                            progress = { (active.toFloat() / maxDaily).coerceIn(0f, 1f) },
                                            modifier = Modifier.weight(1f).height(7.dp),
                                            color = AdminGreen,
                                            trackColor = AdminSoftGreen
                                        )
                                        Text(active.toString(), modifier = Modifier.width(36.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = AdminText)
                                    }
                                }
                            }
                        }
                    }
                }
                "notifications" -> {
                    if (role in setOf("owner","admin")) {
                        Card(
                            Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("CRIAR COMUNICADO", style = MaterialTheme.typography.labelSmall, color = AdminGreen, fontWeight = FontWeight.Bold)
                                Text("Prepare a mensagem", style = MaterialTheme.typography.titleMedium, color = AdminText, fontWeight = FontWeight.SemiBold)
                                OutlinedTextField(campaignTitle, { campaignTitle = it }, Modifier.fillMaxWidth(), label = { Text("Título da notificação") }, singleLine = true)
                        OutlinedTextField(campaignBody, { campaignBody = it }, Modifier.fillMaxWidth(), label = { Text("Mensagem") }, minLines = 2)
                        Text("PÚBLICO-ALVO", style = MaterialTheme.typography.labelSmall, color = AdminMuted, fontWeight = FontWeight.Bold)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "all" to "Todos",
                                "active_subscribers" to "Assinantes",
                                "free_users" to "Gratuitos"
                            ).forEach { (key, label) ->
                                FilterChip(selected = audience == key, onClick = { audience = key }, label = { Text(label) })
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "new_users" to "Novos",
                                "inactive_users" to "Inativos",
                                "admins_only" to "Equipe"
                            ).forEach { (key, label) ->
                                FilterChip(selected = audience == key, onClick = { audience = key }, label = { Text(label) })
                            }
                        }
                        Text(
                            "A opção Equipe é indicada para testar comunicados antes de alcançar clientes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminMuted
                        )
                        OutlinedTextField(scheduledAt, { scheduledAt = it }, Modifier.fillMaxWidth(), label = { Text("Data e horário do envio (opcional)") }, singleLine = true)
                        Button(enabled = !saving && campaignTitle.length >= 2 && campaignBody.length >= 2, onClick = {
                        saving = true
                        scope.launch {
                            try {
                                call("save_campaign", buildJsonObject {
                                    put("title", campaignTitle.trim()); put("body", campaignBody.trim()); put("audience", audience)
                                    if (scheduledAt.isNotBlank()) put("scheduled_at", scheduledAt.trim())
                                })
                                campaignTitle = ""; campaignBody = ""; scheduledAt = ""
                                message = "Campanha salva."; refresh++
                            } catch (_: Throwable) { message = "Não foi possível salvar a campanha." }
                            finally { saving = false }
                        }
                        }, modifier = Modifier.fillMaxWidth()) { Text(if (saving) "Salvando..." else "Salvar campanha") }
                            }
                        }
                    }
                    message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    val campaigns = data.advArray("campaigns")
                    if (campaigns.isEmpty()) AdminAdvancedEmptyState(
                        title = "Nenhuma campanha criada",
                        description = "Quando um comunicado for criado, ele aparecerá aqui com público, agendamento e situação de entrega."
                    )
                    campaigns.forEach { campaign ->
                        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text(campaign.advString("title"), fontWeight = FontWeight.SemiBold)
                                Text(campaign.advString("body"))
                                Text("Público: " + adminLabel(campaign.advString("audience")) + " • Situação: " + adminLabel(campaign.advString("status")))
                                Text("Destinatários: " + campaign.advString("recipient_count") + " • Agendamento: " + campaign.advString("scheduled_at"))
                                val delivery = campaign["delivery"] as? JsonObject
                                if (delivery != null) Text("Entrega confirmada: " + delivery.advString("delivered") + " • Na fila: " + delivery.advString("queued") + " • Falhas: " + delivery.advString("failed"), style = MaterialTheme.typography.bodySmall)
                                if (role in setOf("owner","admin")) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(enabled = campaign.advString("status") == "draft" || campaign.advString("status") == "scheduled", onClick = {
                                            scope.launch {
                                                runCatching { call("send_campaign", buildJsonObject { put("id", campaign.advString("id")) }); message = "Campanha colocada na fila."; refresh++ }
                                                    .onFailure { message = "Falha ao enfileirar campanha." }
                                            }
                                        }) { Text("Enviar agora") }
                                        TextButton(enabled = campaign.advString("status") == "draft" || campaign.advString("status") == "scheduled", onClick = {
                                            scope.launch {
                                                runCatching { call("cancel_campaign", buildJsonObject { put("id", campaign.advString("id")) }); message = "Campanha cancelada."; refresh++ }
                                                    .onFailure { message = "Falha ao cancelar campanha." }
                                            }
                                        }) { Text("Cancelar") }
                                    }
                                }
                            }
                        }
                    }
                }
                "support" -> {
                    val tickets = data.advArray("tickets")
                    val unresolvedCount = tickets.count { it.advString("status") !in setOf("resolved", "closed") }
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Central de atendimento", style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold, color = AdminText)
                                Text("Acompanhe solicitações e responda aos usuários.",
                                    style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(unresolvedCount.toString(), style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold, color = if (unresolvedCount > 0) AdminGreen else AdminText)
                                Text("em aberto", style = MaterialTheme.typography.labelSmall, color = AdminMuted)
                            }
                        }
                    }
                    if (tickets.isEmpty()) {
                        AdminAdvancedEmptyState(
                            title = "Nenhum chamado recebido",
                            description = "Quando um usuário entrar em contato, a solicitação aparecerá aqui para acompanhamento."
                        )
                    } else {
                        tickets.forEach { ticket ->
                            AdminSupportTicketCard(ticket, canManage = role in setOf("owner","admin","support"), onReply = { reply ->
                                scope.launch {
                                    runCatching {
                                        call("reply_ticket", buildJsonObject { put("id", ticket.advString("id")); put("message", reply) })
                                        message = "Resposta enviada."; refresh++
                                    }.onFailure { message = "Não foi possível enviar a resposta." }
                                }
                            }, onStatus = { status ->
                                scope.launch {
                                    runCatching {
                                        call("update_ticket", buildJsonObject { put("id", ticket.advString("id")); put("status", status) })
                                        message = "Chamado atualizado."; refresh++
                                    }.onFailure { message = "Não foi possível atualizar o chamado." }
                                }
                            }, onPriority = { priority ->
                                scope.launch {
                                    runCatching {
                                        call("update_ticket", buildJsonObject { put("id", ticket.advString("id")); put("priority", priority) })
                                        message = "Prioridade atualizada."; refresh++
                                    }.onFailure { message = "Não foi possível atualizar a prioridade." }
                                }
                            })
                        }
                    }
                    message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                }
                "system" -> {
                    listOf(
                        "Banco de dados" to data.advString("database"),
                        "Usuários cadastrados" to data.advString("registered_users"),
                        "Dispositivos push ativos" to data.advString("active_push_devices"),
                        "Notificações pendentes ou sem dispositivo" to data.advString("notifications_waiting_or_without_device"),
                        "Lotes financeiros" to data.advString("financial_import_batches")
                    ).forEach { (label, value) ->
                        Card(
                            Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(34.dp).clip(CircleShape).background(AdminSoftGreen),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("•", color = AdminGreen, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                                }
                                Text(label, modifier = Modifier.weight(1f), color = AdminMuted, style = MaterialTheme.typography.bodySmall)
                                Text(value.ifBlank { "0" }, fontWeight = FontWeight.Bold, color = AdminText, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                    Text(data.advString("note"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Ocorrências recentes", fontWeight = FontWeight.SemiBold, color = AdminText)
                    val systemEvents = data.advArray("recent_events")
                    if (systemEvents.isEmpty()) AdminAdvancedEmptyState(
                        title = "Nenhuma ocorrência registrada",
                        description = "Quando o sistema registrar um alerta ou falha, os detalhes aparecerão nesta área."
                    )
                    systemEvents.forEach { event ->
                        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(adminEventName(event.advString("event_name")) + " • " + adminLabel(event.advString("severity")), fontWeight = FontWeight.SemiBold)
                                Text(event.advString("message"), style = MaterialTheme.typography.bodySmall)
                                Text(event.advString("created_at").replace("T", " ").take(16), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                "settings" -> {
                    if (role == "owner") {
                        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("PARÂMETRO DE OPERAÇÃO", style = MaterialTheme.typography.labelSmall,
                                    color = AdminGreen, fontWeight = FontWeight.Bold)
                                Text("Escolha o ajuste que deseja atualizar.", style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = settingKey == "finance_google_fee_reference_percent",
                                        onClick = { settingKey = "finance_google_fee_reference_percent" },
                                        label = { Text("Taxa da loja") })
                                    FilterChip(selected = settingKey == "finance_tax_reference_percent",
                                        onClick = { settingKey = "finance_tax_reference_percent" },
                                        label = { Text("Impostos") })
                                }
                                OutlinedTextField(settingValue, { settingValue = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                    Modifier.fillMaxWidth(), label = { Text("Percentual") }, singleLine = true)
                                OutlinedTextField(settingDescription, { settingDescription = it },
                                    Modifier.fillMaxWidth(), label = { Text("Observação (opcional)") }, singleLine = true)
                                Button(enabled = !saving && settingKey.isNotBlank() && settingValue.replace(',', '.').toDoubleOrNull() != null,
                                    onClick = {
                                        saving = true
                                        scope.launch {
                                            try {
                                                call("save_setting", buildJsonObject {
                                                    put("setting_key", settingKey)
                                                    put("setting_value", JsonPrimitive(settingValue.replace(',', '.').toDouble()))
                                                    put("description", settingDescription.trim())
                                                })
                                                settingKey = ""; settingValue = ""; settingDescription = ""
                                                message = "Parâmetro atualizado."; refresh++
                                            } catch (_: Throwable) { message = "Não foi possível atualizar o parâmetro." }
                                            finally { saving = false }
                                        }
                                    }, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (saving) "Salvando..." else "Salvar ajuste")
                                }
                            }
                        }
                    }
                    message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    val configuredSettings = data.advArray("settings")
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Ajustes cadastrados", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, color = AdminText)
                        Text("Parâmetros atualmente registrados no sistema.",
                            style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                    }
                    if (configuredSettings.isEmpty()) {
                        AdminAdvancedEmptyState(
                            title = "Nenhum parâmetro cadastrado",
                            description = "Os ajustes disponíveis aparecerão aqui depois de serem configurados."
                        )
                    } else {
                        configuredSettings.forEach { item ->
                            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(adminSettingName(item.advString("setting_key")), fontWeight = FontWeight.SemiBold,
                                        color = AdminText)
                                    Text(if (item.advString("setting_key").contains("percent", true)) item["setting_value"].advText() + "%" else "Configurado",
                                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = AdminGreen)
                                    if (item.advString("description").isNotBlank()) {
                                        Text(item.advString("description"), style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSupportTicketCard(ticket: JsonObject, canManage: Boolean, onReply: (String) -> Unit, onStatus: (String) -> Unit, onPriority: (String) -> Unit) {
    var reply by remember(ticket.advString("id")) { mutableStateOf("") }
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(ticket.advString("subject"), fontWeight = FontWeight.Bold, color = AdminText,
                style = MaterialTheme.typography.titleSmall)
            Text(
                ticket.advString("user_email").ifBlank { "Cliente sem e-mail disponível" },
                style = MaterialTheme.typography.bodySmall,
                color = AdminMuted
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(9.dp),
                    color = AdminSoftGreen
                ) {
                    Text(
                        adminLabel(ticket.advString("status")),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = AdminGreen
                    )
                }
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (ticket.advString("priority") in setOf("high", "urgent")) AdminSoftRed else AdminSoftNeutral
                ) {
                    Text(
                        "Prioridade: " + adminLabel(ticket.advString("priority")),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (ticket.advString("priority") in setOf("high", "urgent")) Color(0xFFB93838) else AdminMuted
                    )
                }
            }
            ticket.advArray("messages").takeLast(4).forEach { item ->
                Text((if (item.advString("author_kind") == "admin") "Equipe: " else "Cliente: ") + item.advString("message"), style = MaterialTheme.typography.bodySmall)
            }
            if (canManage) {
                OutlinedTextField(reply, { reply = it }, Modifier.fillMaxWidth(), label = { Text("Responder ao usuário") }, minLines = 2)
                Button(enabled = reply.isNotBlank(), onClick = { onReply(reply); reply = "" }) { Text("Enviar resposta") }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onStatus("in_progress") }) { Text("Em atendimento") }
                    TextButton(onClick = { onStatus("waiting_user") }) { Text("Aguardar resposta") }
                    TextButton(onClick = { onStatus("resolved") }) { Text("Resolver") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onPriority("normal") }) { Text("Normal") }
                    TextButton(onClick = { onPriority("high") }) { Text("Alta") }
                    TextButton(onClick = { onPriority("urgent") }) { Text("Urgente") }
                }
            }
        }
    }
}


@Composable
internal fun SupportCenterCard() {
    val scope = rememberCoroutineScope()
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("general") }
    var tickets by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableStateOf(0) }

    suspend fun invoke(action: String, extra: JsonObject = JsonObject(emptyMap())): JsonObject {
        val response = SupabaseProvider.client.functions.invoke(
            function = "nossa-casa-support",
            body = buildJsonObject {
                put("action", action)
                extra.forEach { (key, value) -> put(key, value) }
            }
        )
        return response.body<JsonObject>()
    }

    LaunchedEffect(refresh) {
        loading = true
        runCatching { invoke("list") }
            .onSuccess { response -> tickets = response.advArray("tickets") }
            .onFailure { statusMessage = "Não foi possível carregar seus chamados." }
        loading = false
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Fale com o suporte", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Envie sua solicitação e acompanhe as respostas por aqui.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(subject, { subject = it }, Modifier.fillMaxWidth(), label = { Text("Assunto") }, singleLine = true)
        Text("TIPO DE SOLICITAÇÃO", style = MaterialTheme.typography.labelSmall, color = AdminMuted, fontWeight = FontWeight.Bold)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("general" to "Dúvida geral", "billing" to "Pagamento", "account" to "Conta").forEach { (key, label) ->
                    FilterChip(selected = category == key, onClick = { category = key }, label = { Text(label) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("bug" to "Problema técnico", "suggestion" to "Sugestão", "other" to "Outro").forEach { (key, label) ->
                    FilterChip(selected = category == key, onClick = { category = key }, label = { Text(label) })
                }
            }
        }
        OutlinedTextField(message, { message = it }, Modifier.fillMaxWidth(), label = { Text("Descreva o que aconteceu") }, minLines = 3)
        Button(enabled = !saving && subject.trim().length >= 4 && message.isNotBlank(), onClick = {
            saving = true
            scope.launch {
                runCatching {
                    invoke("create", buildJsonObject {
                        put("subject", subject.trim())
                        put("category", category)
                        put("message", message.trim())
                    })
                }.onSuccess {
                    subject = ""; message = ""; statusMessage = "Chamado enviado. Você receberá a resposta nesta tela."; refresh++
                }.onFailure { statusMessage = "Não foi possível enviar. Confira os dados e tente novamente." }
                saving = false
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (saving) "Enviando..." else "Enviar chamado") }
        statusMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        Text("Meus chamados", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (loading) CircularProgressIndicator()
        else if (tickets.isEmpty()) Text("Você ainda não abriu nenhum chamado.", style = MaterialTheme.typography.bodySmall)
        else tickets.forEach { ticket -> UserSupportTicketCard(ticket) { reply ->
            scope.launch {
                runCatching {
                    invoke("reply", buildJsonObject {
                        put("ticket_id", ticket.advString("id"))
                        put("message", reply)
                    })
                }.onSuccess { statusMessage = "Mensagem enviada."; refresh++ }
                    .onFailure { statusMessage = "Não foi possível enviar a mensagem." }
            }
        } }
    }
}

@Composable
private fun UserSupportTicketCard(ticket: JsonObject, onReply: (String) -> Unit) {
    var reply by remember(ticket.advString("id")) { mutableStateOf("") }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(ticket.advString("subject"), fontWeight = FontWeight.SemiBold)
            Text("Situação: " + adminLabel(ticket.advString("status")) + " • Prioridade: " + adminLabel(ticket.advString("priority")), style = MaterialTheme.typography.labelSmall)
            ticket.advArray("messages").takeLast(5).forEach { item ->
                Text((if (item.advString("author_kind") == "admin") "Equipe de atendimento: " else "Você: ") + item.advString("message"), style = MaterialTheme.typography.bodySmall)
            }
            if (ticket.advString("status") != "closed") {
                OutlinedTextField(reply, { reply = it }, Modifier.fillMaxWidth(), label = { Text("Enviar complemento") }, minLines = 2)
                TextButton(enabled = reply.isNotBlank(), onClick = { onReply(reply); reply = "" }) { Text("Enviar mensagem") }
            }
        }
    }
}


@Composable
internal fun AdminExportActions(title: String, headers: List<String>, rows: List<List<String>>) {
    val context = LocalContext.current
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { writePdf(it, title, headers, rows) }
            Toast.makeText(context, "PDF exportado.", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(context, "Falha ao exportar PDF.", Toast.LENGTH_LONG).show() }
    }
    val xlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { writeXlsx(it, title, headers, rows) }
            Toast.makeText(context, "Planilha exportada.", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(context, "Falha ao exportar a planilha.", Toast.LENGTH_LONG).show() }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { pdf.launch("Nossa-Casa-" + title + ".pdf") }) { Text("Exportar PDF") }
        TextButton(onClick = { xlsx.launch("Nossa-Casa-" + title + ".xlsx") }) { Text("Exportar planilha") }
    }
}
@Composable
private fun AdminAdvancedEmptyState(title: String, description: String) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = AdminText)
            Text(description, style = MaterialTheme.typography.bodySmall, color = AdminMuted)
        }
    }
}
