package br.com.nossacasa

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.functions.functions
import io.ktor.client.call.body
import kotlinx.serialization.Serializable

@Serializable
internal data class AdminOverview(
    val generated_at: String,
    val currency: String,
    val users: AdminUsers,
    val households: AdminHouseholds,
    val subscriptions: AdminSubscriptions,
    val transactions: AdminTransactions,
    val financials: AdminFinancials,
    val admin_role: String = "viewer"
)

@Serializable
internal data class AdminUsers(val total: Int, val new_this_month: Int)
@Serializable
internal data class AdminHouseholds(val total: Int)
@Serializable
internal data class AdminSubscriptions(
    val active: Int,
    val grace_period: Int,
    val on_hold: Int,
    val canceled: Int,
    val expired: Int
)
@Serializable
internal data class AdminTransactions(val verified: Int)
@Serializable
internal data class AdminFinancials(
    val revenue_gross_minor: Long? = null,
    val store_fees_minor: Long? = null,
    val revenue_net_minor: Long? = null,
    val note: String
)

private sealed interface AdminAccessState {
    data object Checking : AdminAccessState
    data object NotAdmin : AdminAccessState
    data class Authorized(val overview: AdminOverview) : AdminAccessState
    data class Unavailable(val message: String) : AdminAccessState
}

@Composable
internal fun AdminModeGate(
    onSignOut: () -> Unit,
    normalContent: @Composable (onReturnToAdmin: (() -> Unit)?) -> Unit
) {
    val userId = SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty()
    var refreshKey by remember(userId) { mutableIntStateOf(0) }
    var state by remember(userId) { mutableStateOf<AdminAccessState>(AdminAccessState.Checking) }
    var showNormalApp by remember(userId) { mutableStateOf(false) }

    LaunchedEffect(userId, refreshKey) {
        state = AdminAccessState.Checking
        state = try {
            val response = SupabaseProvider.client.functions.invoke("nossa-casa-admin-overview")
            AdminAccessState.Authorized(response.body<AdminOverview>())
        } catch (error: Throwable) {
            val details = error.message.orEmpty()
            if (details.contains("403") || details.contains("admin_access_required", ignoreCase = true)) {
                AdminAccessState.NotAdmin
            } else {
                AdminAccessState.Unavailable("Não foi possível validar a permissão administrativa. Verifique sua conexão e tente novamente.")
            }
        }
    }

    when (val current = state) {
        AdminAccessState.Checking -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text("Verificando permissões...")
            }
        }
        AdminAccessState.NotAdmin -> normalContent(null)
        is AdminAccessState.Authorized -> if (showNormalApp) {
            normalContent { showNormalApp = false }
        } else {
            AdminDashboardScreen(
                overview = current.overview,
                onRefresh = { refreshKey++ },
                onSignOut = onSignOut,
                onOpenApp = { showNormalApp = true }
            )
        }
        is AdminAccessState.Unavailable -> AdminUnavailableScreen(
            message = current.message,
            onRetry = { refreshKey++ },
            onSignOut = onSignOut
        )
    }
}

@Composable
private fun AdminUnavailableScreen(message: String, onRetry: () -> Unit, onSignOut: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Verificação administrativa indisponível", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.material3.Button(onClick = onRetry) { Text("Tentar novamente") }
            TextButton(onClick = onSignOut) { Text("Sair da conta") }
        }
    }
}

private data class AdminSection(val key: String, val label: String, val title: String, val description: String)
private val adminSections = listOf(
    AdminSection("overview", "Visão geral", "Visão geral", "Panorama operacional da plataforma."),
    AdminSection("users", "Usuários", "Usuários", "Contas, atividade e residências."),
    AdminSection("subscriptions", "Assinaturas", "Assinaturas", "Planos, renovações e situação informada pela loja."),
    AdminSection("finance", "Financeiro", "Financeiro completo", "Receitas, taxas, reembolsos, repasses e resultado."),
    AdminSection("plans", "Planos", "Planos e preços", "Catálogo comercial, preços e desempenho."),
    AdminSection("statistics", "Estatísticas", "Estatísticas", "Crescimento, retenção e utilização do aplicativo."),
    AdminSection("notifications", "Notificações", "Notificações", "Comunicados, públicos, agendamentos e entregas."),
    AdminSection("support", "Suporte", "Suporte", "Solicitações, prioridades e histórico de atendimento."),
    AdminSection("system", "Saúde do sistema", "Saúde do sistema", "Disponibilidade, falhas e integrações."),
    AdminSection("costs", "Custos", "Custos operacionais", "Despesas fixas, variáveis e recorrentes."),
    AdminSection("audit", "Auditoria", "Auditoria e segurança", "Acessos e alterações administrativas."),
    AdminSection("access", "Acessos", "Acessos administrativos", "Gerencie funções e permissões da equipe."),
    AdminSection("settings", "Configurações", "Configurações", "Parâmetros da plataforma e funções administrativas.")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminDashboardScreen(
    overview: AdminOverview,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
    onOpenApp: () -> Unit
) {
    var selectedSection by remember { mutableStateOf("overview") }
    val role = overview.admin_role.lowercase()
    val visibleSections = when (role) {
        "finance" -> adminSections.filter { it.key in setOf("overview", "subscriptions", "finance", "costs") }
        "support" -> adminSections.filter { it.key in setOf("overview", "users", "subscriptions", "support") }
        "viewer" -> adminSections.filter { it.key !in setOf("settings", "access") }
        else -> adminSections.filter { it.key != "access" || role == "owner" }
    }
    val section = adminSections.first { it.key == selectedSection }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Nossa Casa", fontWeight = FontWeight.Bold)
                            Text("Central administrativa • ${role.uppercase()}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = "Atualizar") }
                    TextButton(onClick = onSignOut) { Text("Sair") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(Modifier.padding(top = 12.dp, bottom = 2.dp)) {
                    Text(section.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(section.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    visibleSections.forEach { item ->
                        TextButton(onClick = { selectedSection = item.key }) {
                            Text(if (selectedSection == item.key) "● ${item.label}" else item.label)
                        }
                    }
                }
            }
            if (selectedSection == "overview") {
                item { AdminMetricGrid(overview) }
                if (overview.financials.revenue_net_minor != null) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Receita líquida conciliada", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    java.text.NumberFormat.getCurrencyInstance(java.util.Locale("pt", "BR"))
                                        .format(overview.financials.revenue_net_minor / 100.0),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                item {
                    androidx.compose.material3.Button(onClick = onOpenApp, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Home, contentDescription = null)
                        Text("  Acessar meu Nossa Casa")
                    }
                }
            } else if (selectedSection in setOf("users", "subscriptions", "finance", "costs", "audit", "access", "plans")) {
                item { AdminManagementSection(section = selectedSection) }
            } else {
                item { AdminModuleStatus(section = section, role = role) }
            }
        }
    }
}

@Composable
private fun AdminMetricGrid(overview: AdminOverview) {
    val attention = overview.subscriptions.grace_period + overview.subscriptions.on_hold
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            AdminMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.People,
                label = "Usuários",
                value = overview.users.total.toString(),
                detail = "Cadastrados",
                container = MaterialTheme.colorScheme.primaryContainer,
                accent = MaterialTheme.colorScheme.primary
            )
            AdminMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.CreditCard,
                label = "Assinaturas",
                value = overview.subscriptions.active.toString(),
                detail = "Ativas",
                container = MaterialTheme.colorScheme.secondaryContainer,
                accent = MaterialTheme.colorScheme.secondary
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            AdminMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.PersonAdd,
                label = "Novos usuários",
                value = overview.users.new_this_month.toString(),
                detail = "Neste mês",
                container = MaterialTheme.colorScheme.tertiaryContainer,
                accent = MaterialTheme.colorScheme.tertiary
            )
            AdminMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.WarningAmber,
                label = "Atenção",
                value = attention.toString(),
                detail = "Precisam de atenção",
                container = MaterialTheme.colorScheme.errorContainer,
                accent = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun AdminMetricCard(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    value: String,
    detail: String,
    container: Color,
    accent: Color
) {
    Card(
        modifier = modifier.height(148.dp),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.58f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    value,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AdminModuleStatus(section: AdminSection, role: String) {
    val ready = when (section.key) {
        "plans" -> "O catálogo de produtos já existe no banco, mas a tela de edição e a sincronização de preços da loja precisam ser conectadas."
        "statistics" -> "Os indicadores básicos estão disponíveis. Séries históricas, retenção e eventos de uso exigem coleta histórica antes de exibir gráficos confiáveis."
        "notifications" -> "O módulo precisa conectar os envios, agendamentos e recibos de entrega ao serviço de notificações já configurado."
        "support" -> "É necessário criar o fluxo de chamados, estados, prioridades e histórico para atendimento."
        "system" -> "A saúde técnica precisa receber métricas de disponibilidade e logs das integrações. Nenhum indicador será inventado."
        "settings" -> "As configurações e o gerenciamento de funções administrativas serão disponibilizados com trilha de auditoria."
        else -> "Este módulo será conectado às fontes reais de dados."
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("Módulo preparado", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(ready, style = MaterialTheme.typography.bodyMedium)
            Text("Perfil atual: ${role.uppercase()}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text("Os dados só serão exibidos quando houver fonte confiável e permissão correspondente.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AdminFinanceRow(label: String, amountMinor: Long?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            amountMinor?.let { java.text.NumberFormat.getCurrencyInstance(java.util.Locale("pt", "BR")).format(it / 100.0) } ?: "Aguardando conciliação",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}
