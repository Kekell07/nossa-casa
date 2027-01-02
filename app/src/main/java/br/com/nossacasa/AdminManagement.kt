package br.com.nossacasa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.functions.functions
import io.ktor.client.call.body
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private fun JsonObject.string(key: String): String =
    this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

private fun JsonObject.array(key: String): List<JsonObject> =
    (this[key] as? JsonArray)?.mapNotNull { runCatching { it.jsonObject }.getOrNull() }.orEmpty()


private fun adminDisplayValue(value: String): String = when (value.lowercase()) {
    "google_play" -> "Google Play"
    "manual" -> "Manual"
    "monthly" -> "Mensal"
    "yearly", "annual" -> "Anual"
    "one_time" -> "Único"
    "platform" -> "Plataforma"
    "email" -> "E-mail"
    "tools" -> "Ferramentas"
    "infrastructure" -> "Infraestrutura"
    "marketing" -> "Marketing"
    "other" -> "Outros"
    "verified" -> "Verificada"
    "pending" -> "Pendente"
    "failed" -> "Falhou"
    "refunded" -> "Reembolsada"
    "true" -> "Sim"
    "false" -> "Não"
    "couple" -> "Casal"
    "family" -> "Família"
    "subscription" -> "Assinatura"
    "in_app" -> "Compra no aplicativo"
    "recurring" -> "Recorrente"
    "prepaid" -> "Pré-pago"
    else -> value.replace("_", " ").replaceFirstChar { it.uppercase() }
}
private fun adminPlanName(value: String): String = when {
    value.contains("family", true) || value.contains("familia", true) -> "Plano Família"
    value.contains("couple", true) || value.contains("casal", true) -> "Plano Casal"
    value.isBlank() -> "Plano não identificado"
    else -> "Plano contratado"
}

@Composable
internal fun AdminManagementSection(section: String, role: String = "viewer") {
    var payload by remember(section) { mutableStateOf<JsonObject?>(null) }
    var loading by remember(section) { mutableStateOf(true) }
    var error by remember(section) { mutableStateOf<String?>(null) }
    var description by remember(section) { mutableStateOf("") }
    var amount by remember(section) { mutableStateOf("") }
    var category by remember(section) { mutableStateOf("other") }
    var recurrence by remember(section) { mutableStateOf("monthly") }
    var editingId by remember(section) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingUserId by remember { mutableStateOf<String?>(null) }
    var pendingUserName by remember { mutableStateOf("") }
    var pendingUserIsBanned by remember { mutableStateOf(false) }
    var selectedUser by remember { mutableStateOf<JsonObject?>(null) }
    var courtesyTargetUser by remember { mutableStateOf<JsonObject?>(null) }
    var courtesyPlanCode by remember { mutableStateOf("casal") }
    var courtesyDurationDays by remember { mutableStateOf("30") }
    var courtesyReason by remember { mutableStateOf("") }
    var courtesyHouseholdId by remember { mutableStateOf("") }
    var revokeCourtesy by remember { mutableStateOf<JsonObject?>(null) }
    var revokeReason by remember { mutableStateOf("") }
    var currentPage by remember(section) { mutableStateOf(1) }
    var searchQuery by remember(section) { mutableStateOf("") }
    var statusFilter by remember(section) { mutableStateOf("all") }
    var showPushDialog by remember(section) { mutableStateOf(false) }
    var pushTitle by remember(section) { mutableStateOf("") }
    var pushMessage by remember(section) { mutableStateOf("") }
    var pushAudience by remember(section) { mutableStateOf("all") }
    var adminEmail by remember(section) { mutableStateOf("") }
    var adminRole by remember(section) { mutableStateOf("viewer") }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        loading = true
        error = null
        try {
            val response = SupabaseProvider.client.functions.invoke(
                function = "nossa-casa-admin-manage",
                body = buildJsonObject {
                    put("action", if (section == "access") "admin_roles" else section)
                    put("page", currentPage)
                    put("per_page", if (section == "users") 12 else 50)
                }
            )
            payload = response.body<JsonObject>()
        } catch (_: Throwable) {
            error = "Não foi possível carregar os dados. Verifique a conexão e tente novamente."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(section, currentPage) { load() }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                        "users" -> "Usuários cadastrados"
                        "subscriptions" -> "Assinaturas e pagamentos"
                        "finance" -> "Atividade financeira"
                        "costs" -> "Custos operacionais"
                        "audit" -> "Atividades administrativas"
                        "access" -> "Equipe administrativa"
                        "plans" -> "Catálogo de planos e produtos"
                        else -> "Gestão administrativa"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = AdminText
                )
                Text(
                    when (section) {
                        "users" -> "Contas, e-mails, data de cadastro e residências vinculadas."
                        "subscriptions" -> "Situação informada pela loja e validade das assinaturas. Alterações de cobrança são feitas pela loja."
                        "finance" -> "Transações registradas e custos operacionais. Valores de catálogo não são receita conciliada."
                        "costs" -> "Registre os custos do produto para acompanhar as despesas operacionais."
                        "audit" -> "Resumo de acessos e mudanças importantes. Consulte os detalhes apenas quando precisar investigar uma ação."
                        "access" -> "Somente o administrador principal pode conceder, alterar ou desativar permissões. A pessoa precisa ter uma conta no Nossa Casa."
                        "plans" -> "Produtos cadastrados na loja, periodicidade e compras registradas. Alterações comerciais precisam ser sincronizadas com a Google Play."
                        else -> ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = AdminMuted
                )
            }
        }

        if (section == "users" || section == "subscriptions") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("PESQUISAR E FILTRAR", style = MaterialTheme.typography.labelSmall, color = AdminGreen, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(if (section == "users") "Nome ou e-mail" else "Cliente ou referência da compra") },
                        singleLine = true
                    )
                    if (section == "subscriptions" || section == "users") {
                        Text("SITUAÇÃO", style = MaterialTheme.typography.labelSmall, color = AdminMuted, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "all" to "Todos",
                                "active" to "Ativos",
                                "attention" to "Atenção",
                                "trial" to "Trial",
                                "cancelled" to "Cancelados"
                            ).let { options ->
                                (if (section == "users") listOf(
                                    "all" to "Todos",
                                    "active" to "Ativos",
                                    "subscribers" to "Assinantes",
                                    "free" to "Gratuitos",
                                    "suspended" to "Suspensos"
                                ) else options)
                            }.forEach { (key, label) ->
                                FilterChip(
                                    selected = statusFilter == key,
                                    onClick = { statusFilter = key },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (section == "users" && role in setOf("owner", "admin")) {
            Button(
                onClick = { showPushDialog = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = AdminGreen, contentColor = Color.White)
            ) { Text("Nova notificação") }
            message?.let { Text(it, color = AdminGreen, fontWeight = FontWeight.Medium) }
        }

        if (section == "access") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Conceder acesso", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, color = AdminText)
                    Text("Informe o e-mail já cadastrado no Nossa Casa e escolha somente as permissões necessárias.",
                        style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                    OutlinedTextField(
                        value = adminEmail, onValueChange = { adminEmail = it },
                        modifier = Modifier.fillMaxWidth(), label = { Text("E-mail da conta") }, singleLine = true
                    )
                    Text("PERFIL DE ACESSO", style = MaterialTheme.typography.labelSmall,
                        color = AdminMuted, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "admin" to "Administrador",
                            "finance" to "Financeiro",
                            "support" to "Suporte",
                            "viewer" to "Somente leitura"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = adminRole == key,
                                onClick = { adminRole = key },
                                label = { Text(label) }
                            )
                        }
                    }
                    Text(
                        when (adminRole) {
                            "admin" -> "Acesso amplo às áreas administrativas, exceto controles exclusivos do responsável principal."
                            "finance" -> "Acesso às informações financeiras, custos e assinaturas."
                            "support" -> "Acesso aos usuários, assinaturas e atendimento."
                            else -> "Consulta às áreas permitidas, sem conceder funções de gerenciamento."
                        },
                        style = MaterialTheme.typography.bodySmall, color = AdminMuted
                    )
                    Button(
                        enabled = !saving && adminEmail.contains("@") && adminRole in setOf("admin", "finance", "support", "viewer"),
                        onClick = {
                            saving = true
                            message = null
                            scope.launch {
                                try {
                                    val response = SupabaseProvider.client.functions.invoke(
                                        function = "nossa-casa-admin-manage",
                                        body = buildJsonObject {
                                            put("action", "set_admin_role")
                                            put("email", adminEmail.trim())
                                            put("role", adminRole)
                                            put("active", true)
                                        }
                                    )
                                    response.body<JsonObject>()
                                    message = "Permissão atualizada."
                                    adminEmail = ""
                                    load()
                                } catch (_: Throwable) {
                                    message = "Não foi possível atualizar. Confirme se a conta já existe e se você é OWNER."
                                } finally { saving = false }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (saving) "Salvando..." else "Conceder / atualizar acesso") }
                    message?.let { Text(it, color = AdminGreen, fontWeight = FontWeight.Medium) }
                }
            }
        }

        if (section == "costs") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("NOVO LANÇAMENTO", style = MaterialTheme.typography.labelSmall, color = AdminGreen, fontWeight = FontWeight.Bold)
                    Text(
                        if (editingId != null) "Atualize o custo operacional" else "Registre uma despesa",
                        style = MaterialTheme.typography.titleMedium, color = AdminText, fontWeight = FontWeight.SemiBold
                    )
            OutlinedTextField(
                value = description, onValueChange = { description = it },
                modifier = Modifier.fillMaxWidth(), label = { Text("Descrição do custo") }, singleLine = true
            )
            OutlinedTextField(
                value = amount, onValueChange = { amount = it },
                modifier = Modifier.fillMaxWidth(), label = { Text("Valor em reais") }, singleLine = true
            )
            Text("CATEGORIA", style = MaterialTheme.typography.labelSmall, color = AdminMuted, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "platform" to "Plataforma",
                    "email" to "E-mail",
                    "tools" to "Ferramentas",
                    "infrastructure" to "Infraestrutura",
                    "marketing" to "Marketing",
                    "other" to "Outros"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = category == key,
                        onClick = { category = key },
                        label = { Text(label) }
                    )
                }
            }
            Text("RECORRÊNCIA", style = MaterialTheme.typography.labelSmall, color = AdminMuted, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "one_time" to "Único",
                    "monthly" to "Mensal",
                    "annual" to "Anual"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = recurrence == key,
                        onClick = { recurrence = key },
                        label = { Text(label) }
                    )
                }
            }
            Button(
                enabled = !saving && description.trim().length >= 2 && amount.replace(",", ".").toDoubleOrNull() != null,
                onClick = {
                    val cents = ((amount.replace(",", ".").toDoubleOrNull() ?: 0.0) * 100).toLong()
                    saving = true
                    message = null
                    scope.launch {
                        try {
                            val response = SupabaseProvider.client.functions.invoke(
                                function = "nossa-casa-admin-manage",
                                body = buildJsonObject {
                                    put("action", "save_cost")
                                    editingId?.let { put("id", it) }
                                    put("description", description.trim())
                                    put("amount_minor", cents)
                                    put("category", category.trim())
                                    put("recurrence", recurrence.trim())
                                }
                            )
                            response.body<JsonObject>()
                            description = ""
                            amount = ""
                            editingId = null
                            message = "Custo salvo."
                            load()
                        } catch (_: Throwable) {
                            message = "Não foi possível salvar. Confira categoria, valor e recorrência."
                        } finally { saving = false }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (saving) "Salvando..." else if (editingId != null) "Atualizar custo" else "Adicionar custo") }
            selectedUser?.let { user ->
            val subscription = user["current_subscription"] as? JsonObject
            val suspended = user.string("is_banned") == "true"
            val owned = user.array("owned_households")
            val transactions = user.array("transaction_history")
            val courtesies = user.array("plan_courtesies")
            val activeCourtesy = courtesies.firstOrNull {
                it.string("revoked_at").isBlank() && adminDateIsFuture(it.string("ends_at"))
            }
            AlertDialog(
                onDismissRequest = { selectedUser = null },
                title = { Text("Perfil do usuário") },
                text = {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Text(user.string("display_name").ifBlank { "Usuário" },
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(user.string("email"), color = AdminMuted)
                        AdminInfoLine("Cadastro", user.string("created_at").take(10))
                        AdminInfoLine("Último acesso", user.string("last_sign_in_at").ifBlank { "Ainda não registrado" }.replace("T", " ").take(16))
                        AdminInfoLine("Residências", user.string("households").ifBlank { "0" })
                        if (owned.isNotEmpty()) AdminInfoLine("Residência própria", owned.joinToString { it.string("name") })

                        Text("PLANO CONTRATADO", color = AdminGreen,
                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        if (subscription != null) {
                            AdminInfoLine("Plano", adminPlanName(subscription.string("plan_code")))
                            AdminInfoLine("Situação", readableAdminStatus(subscription.string("status")))
                            AdminInfoLine("Início", subscription.string("started_at").take(10))
                            AdminInfoLine("Validade", subscription.string("expires_at").ifBlank { "Não informada" }.take(10))
                            AdminInfoLine("Origem", adminDisplayValue(subscription.string("store")))
                        } else {
                            Text("Nenhuma compra ou assinatura registrada.", color = AdminMuted,
                                style = MaterialTheme.typography.bodySmall)
                        }

                        Text("CORTESIA VIP", color = AdminGreen,
                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        if (courtesies.isEmpty()) {
                            Text("Nenhuma cortesia concedida.", color = AdminMuted, style = MaterialTheme.typography.bodySmall)
                        } else {
                            courtesies.forEach { grant ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                                    colors = CardDefaults.cardColors(containerColor = AdminSoftGreen),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                                ) {
                                    Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(adminPlanName(grant.string("plan_code")), fontWeight = FontWeight.SemiBold, color = AdminText)
                                        val grantStatus = when {
                                            grant.string("revoked_at").isNotBlank() -> "Cancelada antecipadamente"
                                            adminDateIsFuture(grant.string("ends_at")) -> "Ativa"
                                            else -> "Expirada"
                                        }
                                        AdminInfoLine("Situação", grantStatus)
                                        AdminInfoLine("Início", grant.string("starts_at").replace("T", " ").take(16))
                                        AdminInfoLine("Término", grant.string("ends_at").replace("T", " ").take(16))
                                        AdminInfoLine("Motivo", grant.string("reason"))
                                        if (grant.string("revoked_at").isNotBlank()) {
                                            AdminInfoLine("Cancelada em", grant.string("revoked_at").replace("T", " ").take(16))
                                            AdminInfoLine("Motivo do cancelamento", grant.string("revoke_reason"))
                                        }
                                        if (grant.string("granted_by").isNotBlank()) AdminInfoLine("Concedida por", grant.string("granted_by").take(8))
                                        if (grant.string("revoked_at").isBlank() && adminDateIsFuture(grant.string("ends_at"))) {
                                            TextButton(
                                                enabled = !saving,
                                                onClick = {
                                                    revokeCourtesy = grant
                                                    revokeReason = ""
                                                }
                                            ) { Text("Cancelar cortesia agora", color = AdminRed) }
                                        }
                                    }
                                }
                            }
                        }
                        if (owned.isNotEmpty() && role in setOf("owner", "admin") && activeCourtesy == null) {
                            Button(
                                enabled = !saving,
                                onClick = {
                                    courtesyTargetUser = user
                                    courtesyHouseholdId = owned.first().string("id")
                                    courtesyPlanCode = "casal"
                                    courtesyDurationDays = "30"
                                    courtesyReason = ""
                                    selectedUser = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = AdminGreen, contentColor = Color.White)
                            ) { Text("Conceder cortesia VIP") }
                        } else if (owned.isEmpty()) {
                            Text("A cortesia é concedida à residência da qual a conta é proprietária. Este usuário não possui residência própria cadastrada.",
                                color = AdminMuted, style = MaterialTheme.typography.bodySmall)
                        }

                        Text("HISTÓRICO DE TRANSAÇÕES", color = AdminGreen,
                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        if (transactions.isEmpty()) {
                            Text("Nenhuma transação registrada para esta conta.", color = AdminMuted,
                                style = MaterialTheme.typography.bodySmall)
                        } else {
                            transactions.forEach { tx ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                                ) {
                                    Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        val product = tx["product"] as? JsonObject
                                        Text(
                                            adminPlanName(product?.string("plan_code").orEmpty()).takeUnless { it == "Plano não identificado" }
                                                ?: tx.string("product_id"),
                                            fontWeight = FontWeight.SemiBold, color = AdminText
                                        )
                                        val transactionStatus = when {
                                            tx.string("refunded_at").isNotBlank() || tx.string("status") == "refunded" -> "Reembolsada"
                                            tx.string("subscription_status").lowercase() in setOf("canceled", "cancelled") -> "Cancelada"
                                            else -> readableAdminStatus(tx.string("subscription_status").ifBlank { tx.string("status") })
                                        }
                                        AdminInfoLine("Situação", transactionStatus)
                                        AdminInfoLine("Data", tx.string("created_at").replace("T", " ").take(16))
                                        AdminInfoLine("Loja", adminDisplayValue(tx.string("store")))
                                        val amountMinor = tx.string("amount_minor").toLongOrNull()
                                        AdminInfoLine("Valor de catálogo", amountMinor?.let {
                                            "R$ " + String.format(java.util.Locale("pt", "BR"), "%.2f", it / 100.0)
                                        } ?: "Não disponível")
                                        if (tx.string("verified_at").isNotBlank()) AdminInfoLine("Confirmada em", tx.string("verified_at").replace("T", " ").take(16))
                                        if (tx.string("expires_at").isNotBlank()) AdminInfoLine("Validade", tx.string("expires_at").replace("T", " ").take(16))
                                        if (tx.string("refunded_at").isNotBlank()) AdminInfoLine("Reembolso", tx.string("refunded_at").replace("T", " ").take(16))
                                        if (tx.string("order_id").isNotBlank()) AdminInfoLine("Pedido", tx.string("order_id"))
                                        Text("O valor exibido é o preço cadastrado no produto, não necessariamente o valor efetivamente liquidado pela loja.",
                                            color = AdminMuted, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        Text("AÇÕES DA CONTA", color = AdminGreen,
                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Text("Suspender ou reativar altera somente o acesso ao aplicativo. Não altera cobrança, assinatura nem histórico financeiro.",
                            color = AdminMuted, style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !saving,
                        onClick = {
                            pendingUserId = user.string("id")
                            pendingUserName = user.string("display_name").ifBlank { user.string("email") }
                            pendingUserIsBanned = suspended
                            selectedUser = null
                        }
                    ) { Text(if (suspended) "Reativar usuário" else "Suspender usuário") }
                },
                dismissButton = {
                    TextButton(onClick = { selectedUser = null }) { Text("Fechar") }
                }
            )
        }

        courtesyTargetUser?.let { user ->
            val households = user.array("owned_households")
            AlertDialog(
                onDismissRequest = { if (!saving) courtesyTargetUser = null },
                title = { Text("Conceder cortesia VIP") },
                text = {
                    Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("A cortesia libera os benefícios do plano escolhido até o vencimento. Depois, o acesso retorna automaticamente ao Básico, sem cobrança.",
                            color = AdminMuted, style = MaterialTheme.typography.bodySmall)
                        Text("RESIDÊNCIA", color = AdminGreen, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        households.forEach { home ->
                            FilterChip(
                                selected = courtesyHouseholdId == home.string("id"),
                                onClick = { courtesyHouseholdId = home.string("id") },
                                label = { Text(home.string("name").ifBlank { "Minha casa" }) }
                            )
                        }
                        Text("PLANO VIP", color = AdminGreen, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = courtesyPlanCode == "casal", onClick = { courtesyPlanCode = "casal" }, label = { Text("Casal") })
                            FilterChip(selected = courtesyPlanCode == "familia", onClick = { courtesyPlanCode = "familia" }, label = { Text("Família") })
                        }
                        OutlinedTextField(
                            value = courtesyDurationDays, onValueChange = { courtesyDurationDays = it.filter(Char::isDigit).take(4) },
                            modifier = Modifier.fillMaxWidth(), label = { Text("Duração em dias") }, singleLine = true
                        )
                        OutlinedTextField(
                            value = courtesyReason, onValueChange = { courtesyReason = it.take(500) },
                            modifier = Modifier.fillMaxWidth(), label = { Text("Motivo da cortesia") }, minLines = 2
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !saving && courtesyHouseholdId.isNotBlank() &&
                            (courtesyDurationDays.toIntOrNull() ?: 0) in 1..3650 && courtesyReason.trim().length >= 3,
                        onClick = {
                            saving = true
                            scope.launch {
                                try {
                                    val response = SupabaseProvider.client.functions.invoke(
                                        function = "nossa-casa-admin-manage",
                                        body = buildJsonObject {
                                            put("action", "grant_plan_courtesy")
                                            put("user_id", user.string("id"))
                                            put("household_id", courtesyHouseholdId)
                                            put("plan_code", courtesyPlanCode)
                                            put("duration_days", courtesyDurationDays.toInt())
                                            put("reason", courtesyReason.trim())
                                        }
                                    )
                                    response.body<JsonObject>()
                                    courtesyTargetUser = null
                                    message = "Cortesia VIP concedida. O vencimento fará o retorno automático ao Básico."
                                    load()
                                } catch (_: Throwable) {
                                    message = "Não foi possível conceder. Verifique se já existe plano pago ou cortesia ativa nesta residência."
                                } finally { saving = false }
                            }
                        }
                    ) { Text(if (saving) "Concedendo..." else "Confirmar cortesia") }
                },
                dismissButton = { TextButton(onClick = { if (!saving) courtesyTargetUser = null }) { Text("Cancelar") } }
            )
        }

        revokeCourtesy?.let { grant ->
            AlertDialog(
                onDismissRequest = { if (!saving) revokeCourtesy = null },
                title = { Text("Cancelar cortesia VIP?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("O acesso Casal/Família será encerrado imediatamente e a residência voltará ao plano Básico, salvo se possuir outra assinatura paga válida.",
                            color = AdminMuted, style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = revokeReason, onValueChange = { revokeReason = it.take(500) },
                            modifier = Modifier.fillMaxWidth(), label = { Text("Motivo do cancelamento") }, minLines = 2
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !saving && revokeReason.trim().length >= 3,
                        onClick = {
                            saving = true
                            scope.launch {
                                try {
                                    SupabaseProvider.client.functions.invoke(
                                        function = "nossa-casa-admin-manage",
                                        body = buildJsonObject {
                                            put("action", "revoke_plan_courtesy")
                                            put("grant_id", grant.string("id"))
                                            put("reason", revokeReason.trim())
                                        }
                                    ).body<JsonObject>()
                                    revokeCourtesy = null
                                    selectedUser = null
                                    message = "Cortesia cancelada. O acesso VIP foi encerrado."
                                    load()
                                } catch (_: Throwable) {
                                    message = "Não foi possível cancelar a cortesia."
                                } finally { saving = false }
                            }
                        }
                    ) { Text(if (saving) "Cancelando..." else "Confirmar cancelamento") }
                },
                dismissButton = { TextButton(onClick = { if (!saving) revokeCourtesy = null }) { Text("Voltar") } }
            )
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                }
            }
        }

        if (loading) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator()
            }
        } else if (error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { scope.launch { load() } }) { Text("Tentar novamente") }
        } else {
            val data = payload?.get("data") as? JsonObject
            val rows = when (section) {
                "users" -> data?.array("users").orEmpty()
                "subscriptions" -> data?.array("subscriptions").orEmpty()
                "finance" -> data?.array("transactions").orEmpty()
                "costs" -> data?.array("costs").orEmpty()
                "audit" -> data?.array("events").orEmpty() + data?.array("operations").orEmpty()
                "access" -> data?.array("administrators").orEmpty()
                "plans" -> data?.array("plans").orEmpty()
                else -> emptyList()
            }
            val visibleRows = rows.filter { row ->
                val query = searchQuery.trim().lowercase()
                val matchesQuery = query.isBlank() || when (section) {
                    "users" -> row.string("email").lowercase().contains(query) || row.string("display_name").lowercase().contains(query)
                    "subscriptions" -> row.string("display_name").lowercase().contains(query) ||
                        row.string("user_id").lowercase().contains(query) || row.string("product_id").lowercase().contains(query) ||
                        row.string("order_id").lowercase().contains(query) || row.string("latest_order_id").lowercase().contains(query)
                    else -> true
                }
                val status = row.string("subscription_status").ifBlank { row.string("status") }.lowercase()
                val userSubscription = row["current_subscription"] as? JsonObject
                val userIsSuspended = row.string("is_banned") == "true"
                val userIsSubscriber = userSubscription?.string("status") == "active"
                val matchesStatus = when (statusFilter) {
                    "all" -> true
                    "active" -> !userIsSuspended
                    "subscribers" -> !userIsSuspended && userIsSubscriber
                    "free" -> !userIsSuspended && !userIsSubscriber
                    "suspended" -> userIsSuspended
                    "attention" -> status in setOf("grace_period", "on_hold", "expired", "past_due")
                    "trial" -> status in setOf("trial", "trialing", "in_trial")
                    "cancelled" -> status in setOf("cancelled", "canceled")
                    else -> true
                }
                matchesQuery && (section != "subscriptions" || matchesStatus) &&
                    (section != "users" || matchesStatus)
            }
            val financeCostsForSummary = data?.array("costs").orEmpty()
            val activeCostsForSummary = financeCostsForSummary.filter { it.string("active") == "true" }
            val activeCostTotal = activeCostsForSummary.sumOf { it.string("amount_minor").toLongOrNull() ?: 0L }
            val summary = when (section) {
                "users" -> listOf(
                    "Clientes nesta página" to rows.size.toString(),
                    "Assinantes" to rows.count { (it["current_subscription"] as? JsonObject)?.string("status") == "active" }.toString(),
                    "Suspensos" to rows.count { it.string("is_banned") == "true" }.toString()
                )
                "subscriptions" -> listOf("Ativas" to rows.count { it.string("subscription_status") == "active" }.toString(), "Precisam de atenção" to rows.count { it.string("subscription_status") in setOf("grace_period", "on_hold", "expired") }.toString())
                "finance" -> listOf("Transações" to rows.size.toString(), "Verificadas" to rows.count { it.string("status") == "verified" }.toString(), "Custos ativos" to activeCostsForSummary.size.toString())
                "costs" -> listOf("Custos ativos" to activeCostsForSummary.size.toString(), "Total cadastrado" to java.text.NumberFormat.getCurrencyInstance(java.util.Locale("pt", "BR")).format(activeCostTotal / 100.0))
                "audit" -> listOf("Atividades recentes" to rows.size.toString(), "Uso" to "Consultar quando investigar")
                "access" -> listOf("Equipe ativa" to rows.count { it.string("active") == "true" }.toString(), "Membros listados" to rows.size.toString())
                "plans" -> listOf("Produtos ativos" to rows.count { it.string("active") == "true" }.toString(), "Produtos cadastrados" to rows.size.toString())
                else -> emptyList()
            }
            if (summary.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    summary.take(2).forEach { metric ->
                        Card(Modifier.weight(1f), shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            colors = CardDefaults.cardColors(containerColor = when (section) {
                                "users", "subscriptions" -> AdminSoftGreen
                                "finance" -> AdminSoftNeutral
                                else -> AdminSoftCream
                            })) {
                            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(metric.first, style = MaterialTheme.typography.labelMedium)
                                Text(metric.second, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (summary.size > 2) {
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        colors = CardDefaults.cardColors(containerColor = if (section == "subscriptions") AdminSoftRed else AdminSoftCream)) {
                        Row(Modifier.padding(13.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(summary[2].first, style = MaterialTheme.typography.labelMedium)
                            Text(summary[2].second, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (rows.isNotEmpty()) {
                val exportHeaders = rows.flatMap { it.keys }.distinct().take(20)
                val exportRows = rows.map { row -> exportHeaders.map { row[it]?.toString().orEmpty() } }
                AdminExportActions(section, exportHeaders, exportRows)
            }
            if (section == "finance") {
                val financeCosts = data?.array("costs").orEmpty()
                val activeCosts = financeCosts.filter { it.string("active") == "true" }
                val registeredCostTotal = activeCosts.sumOf { it.string("amount_minor").toLongOrNull() ?: 0L }
                Text("Movimentações: " + rows.size + " • Verificadas: " + rows.count { it.string("status") == "verified" })
                Text("Custos ativos: " + activeCosts.size + " • Soma dos lançamentos: " + String.format(java.util.Locale("pt","BR"), "R$ %.2f", registeredCostTotal / 100.0))
                Text(data?.string("note").orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (section == "subscriptions") {
                val attempts = data?.array("payment_attempts").orEmpty()
                Text("Tentativas de pagamento", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (attempts.isEmpty()) {
                    Text("Nenhuma tentativa de pagamento registrada.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    attempts.forEach { attempt ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(attempt.string("display_name").ifBlank { "Usuário" }, fontWeight = FontWeight.SemiBold)
                                AdminInfoLine("Situação", readableAdminStatus(attempt.string("status")))
                                AdminInfoLine("Produto", attempt.string("product_id"))
                                AdminInfoLine("Loja", attempt.string("store"))
                                AdminInfoLine("Criada em", attempt.string("created_at").replace("T", " ").take(16))
                                if (attempt.string("expires_at").isNotBlank()) {
                                    AdminInfoLine("Expira em", attempt.string("expires_at").replace("T", " ").take(16))
                                }
                                if (attempt.string("provider_order_id").isNotBlank()) {
                                    AdminInfoLine("Pedido da loja", attempt.string("provider_order_id"))
                                }
                            }
                        }
                    }
                }
            }
            Text(
                "${visibleRows.size} registro(s) exibido(s) nesta página",
                style = MaterialTheme.typography.labelSmall,
                color = AdminMuted,
                fontWeight = FontWeight.Medium
            )
            if (visibleRows.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Nada por aqui ainda", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = AdminText)
                        Text(
                            if (searchQuery.isBlank() && statusFilter == "all") "Nenhum registro foi encontrado nesta área." else "Ajuste a busca ou os filtros para encontrar registros.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminMuted
                        )
                    }
                }
            } else {
                visibleRows.forEach { row ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            when (section) {
                                "users" -> {
                                    val currentSubscription = row["current_subscription"] as? JsonObject
                                    val isBanned = row.string("is_banned") == "true"
                                    val customerStatus = when {
                                        isBanned -> "Suspenso"
                                        currentSubscription?.string("status") == "active" -> "Assinante"
                                        else -> "Gratuito"
                                    }
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                    ) {
                                        val initials = row.string("display_name").trim().split(" ")
                                            .filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
                                        androidx.compose.foundation.layout.Box(
                                            Modifier.size(42.dp).background(AdminSoftGreen, RoundedCornerShape(50)),
                                            contentAlignment = androidx.compose.ui.Alignment.Center
                                        ) {
                                            Text(initials.ifBlank { "NC" }, color = AdminGreen, fontWeight = FontWeight.Bold)
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(row.string("display_name").ifBlank { "Usuário" },
                                                fontWeight = FontWeight.SemiBold, color = AdminText)
                                            Text(row.string("email"), color = AdminMuted,
                                                style = MaterialTheme.typography.bodySmall)
                                            Text(customerStatus, color = when (customerStatus) {
                                                "Suspenso" -> AdminRed
                                                "Assinante" -> AdminGreen
                                                else -> AdminMuted
                                            }, fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Cadastro: " + row.string("created_at").take(10),
                                            style = MaterialTheme.typography.labelSmall, color = AdminMuted)
                                        Text("Residências: " + row.string("households").ifBlank { "0" },
                                            style = MaterialTheme.typography.labelSmall, color = AdminMuted)
                                    }
                                    Text(
                                        "Último acesso: " + row.string("last_sign_in_at").ifBlank { "Ainda não registrado" }.replace("T", " ").take(16),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AdminMuted
                                    )
                                    androidx.compose.material3.OutlinedButton(
                                        onClick = { selectedUser = row },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    ) { Text("Ver perfil e ações") }
                                }
                                "finance" -> {
                                    val product = row["product"] as? JsonObject
                                    Text(product?.string("plan_code")?.let { adminPlanName(it) } ?: "Movimentação de assinatura", fontWeight = FontWeight.SemiBold)
                                    Text("Origem: " + adminDisplayValue(row.string("store")) + " • Situação: " + readableAdminStatus(row.string("status")))
                                    Text("Data: " + row.string("created_at").take(19))
                                    val catalogAmount = product?.string("amount_minor")?.toLongOrNull()
                                    Text("Valor de catálogo: " + (catalogAmount?.let { "R$ " + String.format(java.util.Locale("pt","BR"), "%.2f", it / 100.0) } ?: "Não informado"))
                                }
                                "subscriptions" -> {
                                    val product = row["product"] as? JsonObject
                                    Text(product?.string("plan_code")?.let { adminPlanName(it) } ?: "Assinatura", fontWeight = FontWeight.SemiBold)
                                    Text("Titular: " + row.string("display_name"))
                                    
                                    AdminInfoLine("Situação", readableAdminStatus(row.string("subscription_status").ifBlank { row.string("status") }))
                                    AdminInfoLine("Renovação automática", if (row.string("auto_renewing") == "true") "Ativada" else "Desativada / não informada")
                                    AdminInfoLine("Validade", row.string("expires_at").ifBlank { "Não informada" }.take(19))
                                    AdminInfoLine("Origem da assinatura", adminDisplayValue(row.string("store")))
                                }
                                "costs" -> {
                                    Text(row.string("description"), fontWeight = FontWeight.SemiBold)
                                    val cents = row.string("amount_minor").toLongOrNull() ?: 0L
                                    Text("R$ " + String.format(java.util.Locale("pt", "BR"), "%.2f", cents / 100.0))
                                    Text("Categoria: " + adminDisplayValue(row.string("category")) + " • Frequência: " + adminDisplayValue(row.string("recurrence")))
                                    Text("Data: " + row.string("effective_on") + " • Situação: " + (if (row.string("active") == "true") "Ativo" else "Inativo"))
                                    TextButton(onClick = {
                                        editingId = row.string("id")
                                        description = row.string("description")
                                        amount = String.format(java.util.Locale.US, "%.2f", cents / 100.0)
                                        category = row.string("category")
                                        recurrence = row.string("recurrence")
                                        message = "Editando custo selecionado."
                                    }) { Text("Editar") }
                                }
                                "audit" -> {
                                    Text(readableAuditAction(row.string("action")), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                                    AdminInfoLine("Área", adminDisplayValue(row.string("resource_type").ifBlank { row.string("resource").ifBlank { "Sistema" } }))
                                    if (row.string("actor_role").isNotBlank()) AdminInfoLine("Perfil", readableAdminRole(row.string("actor_role")))
                                    AdminInfoLine("Responsável", row.string("actor_email").ifBlank { "Equipe administrativa" })
                                    
                                    AdminInfoLine("Quando", row.string("created_at").replace("T", " ").take(19))
                                    
                                }
                                "access" -> {
                                    Text(row.string("email").ifBlank { "Conta administrativa" }, fontWeight = FontWeight.SemiBold)
                                    AdminInfoLine("Permissão", readableAdminRole(row.string("role")))
                                    AdminInfoLine("Acesso", if (row.string("active") == "true") "Ativo" else "Desativado")
                                    AdminInfoLine("Último acesso", row.string("last_access_at").ifBlank { "Ainda não acessou" }.take(19))
                                    if (row.string("role") != "owner") {
                                        val currentlyActive = row.string("active") == "true"
                                        TextButton(
                                            enabled = !saving,
                                            onClick = {
                                                saving = true
                                                message = null
                                                scope.launch {
                                                    try {
                                                        val response = SupabaseProvider.client.functions.invoke(
                                                            function = "nossa-casa-admin-manage",
                                                            body = buildJsonObject {
                                                                put("action", "set_admin_role")
                                                                put("email", row.string("email"))
                                                                put("role", row.string("role"))
                                                                put("active", !currentlyActive)
                                                            }
                                                        )
                                                        response.body<JsonObject>()
                                                        message = if (currentlyActive) "Acesso administrativo desativado." else "Acesso administrativo reativado."
                                                        load()
                                                    } catch (_: Throwable) {
                                                        message = "Não foi possível alterar o acesso administrativo."
                                                    } finally { saving = false }
                                                }
                                            }
                                        ) { Text(if (currentlyActive) "Desativar acesso" else "Reativar acesso") }
                                    }
                                }
                                "plans" -> {
                                    Text(adminPlanName(row.string("plan_code")), fontWeight = FontWeight.SemiBold)
                                    Text("Loja: " + adminDisplayValue(row.string("store")) + " • Tipo: " + adminDisplayValue(row.string("purchase_type")))
                                    Text("Periodicidade: " + row.string("billing_period").ifBlank { "Não informada" })
                                    Text("Cobrança recorrente: " + (if (row.string("recurring") == "true") "Sim" else "Não") + " • Situação: " + (if (row.string("active") == "true") "Ativo" else "Inativo"))
                                    Text("Vagas incluídas: " + row.string("seats_included") + " • Compras registradas: " + row.string("recorded_purchases"))
                                    val amountMinor = row.string("amount_minor").toLongOrNull()
                                    Text("Preço de catálogo: " + (amountMinor?.let { "R$ " + String.format(java.util.Locale("pt", "BR"), "%.2f", it / 100.0) } ?: "Definido na loja"))
                                }
                            }
                        }
                    }
                }
            }
            if (section == "users" || section == "subscriptions") {
                val hasMore = data?.string("has_more") == "true"
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    colors = CardDefaults.cardColors(containerColor = AdminSoftNeutral)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(enabled = currentPage > 1 && !loading, onClick = { currentPage-- }) { Text("Anterior") }
                        Text("Página $currentPage", style = MaterialTheme.typography.labelMedium, color = AdminText, fontWeight = FontWeight.SemiBold)
                        TextButton(enabled = hasMore && !loading, onClick = { currentPage++ }) { Text("Próxima") }
                    }
                }
            }
        }
        if (showPushDialog) {
            AlertDialog(
                onDismissRequest = { if (!saving) showPushDialog = false },
                title = { Text("Nova notificação") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = pushTitle,
                            onValueChange = { pushTitle = it.take(80) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Título") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = pushMessage,
                            onValueChange = { pushMessage = it.take(1000) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Mensagem") },
                            minLines = 3
                        )
                        Text("Enviar para", fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "all" to "Todos",
                                "active_subscribers" to "Assinantes",
                                "free_users" to "Gratuitos",
                                "new_users" to "Novos",
                                "inactive_users" to "Inativos",
                                "admins_only" to "Equipe"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = pushAudience == key,
                                    onClick = { pushAudience = key },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Text(
                            "Gratuitos exclui quem possui plano pago ativo ou compra vitalícia verificada. Equipe é o público seguro para testes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminMuted
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !saving && pushTitle.trim().length >= 2 && pushMessage.trim().length >= 2,
                        onClick = {
                            saving = true
                            scope.launch {
                                try {
                                    val created = SupabaseProvider.client.functions.invoke(
                                        function = "nossa-casa-admin-operations",
                                        body = buildJsonObject {
                                            put("action", "save_campaign")
                                            put("title", pushTitle.trim())
                                            put("body", pushMessage.trim())
                                            put("audience", pushAudience)
                                        }
                                    ).body<JsonObject>()
                                    val createdData = created["data"] as? JsonObject
                                    val campaign = createdData?.get("campaign") as? JsonObject
                                    val campaignId = campaign?.get("id")?.jsonPrimitive?.contentOrNull
                                        ?: error("A campanha foi criada sem identificador.")
                                    SupabaseProvider.client.functions.invoke(
                                        function = "nossa-casa-admin-operations",
                                        body = buildJsonObject {
                                            put("action", "send_campaign")
                                            put("id", campaignId)
                                        }
                                    ).body<JsonObject>()
                                    message = "Notificação colocada na fila de envio."
                                    pushTitle = ""
                                    pushMessage = ""
                                    showPushDialog = false
                                } catch (_: Throwable) {
                                    message = "Não foi possível enviar. Verifique sua permissão e tente novamente."
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    ) { Text(if (saving) "Enviando..." else "Enviar notificação") }
                },
                dismissButton = {
                    TextButton(onClick = { if (!saving) showPushDialog = false }) { Text("Cancelar") }
                }
            )
        }

        pendingUserId?.let { targetId ->
            AlertDialog(
                onDismissRequest = { if (!saving) pendingUserId = null },
                title = { Text(if (pendingUserIsBanned) "Reativar conta?" else "Suspender conta?") },
                text = {
                    Text(
                        if (pendingUserIsBanned)
                            "A conta de $pendingUserName poderá entrar novamente. A assinatura não será alterada."
                        else
                            "A conta de $pendingUserName ficará impedida de entrar por 7 dias. Isso não cancela nem altera a assinatura."
                    )
                },
                confirmButton = {
                    Button(
                        enabled = !saving,
                        onClick = {
                            saving = true
                            scope.launch {
                                try {
                                    val response = SupabaseProvider.client.functions.invoke(
                                        function = "nossa-casa-admin-manage",
                                        body = buildJsonObject {
                                            put("action", "set_user_access")
                                            put("user_id", targetId)
                                            put("active", pendingUserIsBanned)
                                        }
                                    )
                                    response.body<JsonObject>()
                                    message = if (pendingUserIsBanned) "Conta reativada." else "Conta suspensa por 7 dias."
                                    pendingUserId = null
                                    load()
                                } catch (_: Throwable) {
                                    message = "Não foi possível alterar o acesso. A conta administrativa é protegida."
                                } finally { saving = false }
                            }
                        }
                    ) { Text(if (saving) "Aguarde..." else "Confirmar") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingUserId = null }, enabled = !saving) { Text("Voltar") }
                }
            )
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun AdminInfoLine(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            label,
            modifier = Modifier.weight(0.42f),
            style = MaterialTheme.typography.bodySmall,
            color = AdminMuted
        )
        Text(
            value.ifBlank { "Não informado" },
            modifier = Modifier.weight(0.58f),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = AdminText,
            textAlign = TextAlign.End
        )
    }
}
private fun adminDateIsFuture(value: String): Boolean =
    runCatching { java.time.Instant.parse(value).isAfter(java.time.Instant.now()) }.getOrDefault(false)

private fun readableAdminStatus(value: String): String = when (value.lowercase()) {
    "active", "verified" -> "Ativo / confirmado"
    "grace_period" -> "Em período de tolerância"
    "on_hold" -> "Pagamento pendente"
    "canceled", "cancelled" -> "Cancelado"
    "expired" -> "Expirado"
    "pending" -> "Pendente"
    "approved" -> "Aprovado"
    "rejected" -> "Recusado"
    "review_required" -> "Em análise"
    "refunded" -> "Reembolsado"
    "revoked" -> "Revogado"
    else -> value.ifBlank { "Não informado" }.replace("_", " ").replaceFirstChar { it.uppercase() }
}
private fun readableAdminRole(value: String): String = when (value) {
    "owner" -> "Proprietário"
    "admin" -> "Administrador"
    "finance" -> "Financeiro"
    "support" -> "Suporte"
    "viewer" -> "Somente leitura"
    else -> value.uppercase()
}
private fun readableAuditAction(value: String): String = when (value.lowercase()) {
    "admin_access" -> "Acesso à Central Administrativa"
    "admin_role_updated" -> "Permissão administrativa alterada"
    "cost_created" -> "Novo custo cadastrado"
    "cost_updated" -> "Custo atualizado"
    "user.suspended" -> "Conta de usuário suspensa"
    "user.reactivated" -> "Conta de usuário reativada"
    "save_campaign" -> "Campanha criada ou agendada"
    "send_campaign" -> "Campanha enviada à fila"
    "cancel_campaign" -> "Campanha cancelada"
    "update_ticket" -> "Chamado atualizado"
    "reply_ticket" -> "Resposta de suporte enviada"
    "save_finance_import" -> "Relatório financeiro importado"
    "save_setting" -> "Configuração alterada"
    else -> value.ifBlank { "Atividade do sistema" }.replace("_", " ").replaceFirstChar { it.uppercase() }
}
