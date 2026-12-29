package br.com.nossacasa

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material.icons.filled.Menu
import kotlinx.coroutines.launch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal val AdminBg = Color(0xFFF5F7F4)
internal val AdminGreen = Color(0xFF246B38)
internal val AdminText = Color(0xFF162A1D)
internal val AdminMuted = Color(0xFF5C6E62)
internal val AdminSoftGreen = Color(0xFFDCECE0)
internal val AdminSoftNeutral = Color(0xFFE5EAE4)
internal val AdminSoftCream = Color(0xFFF2ECE1)
internal val AdminSoftRed = Color(0xFFF7DFDF)
internal val AdminRed = Color(0xFFB93838)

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

    LaunchedEffect(userId) {
        if (userId.isNotBlank()) {
            runCatching {
                SupabaseProvider.client.functions.invoke(
                    function = "nossa-casa-track-event",
                    body = buildJsonObject { put("event_name", "app_open") }
                )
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
    AdminSection("overview", "Resumo", "Visão geral", "O essencial para entender como está o Nossa Casa."),
    AdminSection("users", "Clientes", "Clientes", "Consulte contas, residências e situação de cada cliente."),
    AdminSection("subscriptions", "Assinaturas", "Assinaturas", "Veja planos contratados, pagamentos e renovações."),
    AdminSection("finance", "Financeiro", "Financeiro", "Acompanhe entradas, taxas, reembolsos e resultado."),
    AdminSection("plans", "Planos e preços", "Planos e preços", "Consulte o catálogo comercial e os preços cadastrados."),
    AdminSection("statistics", "Desempenho", "Desempenho", "Acompanhe crescimento e utilização do aplicativo."),
    AdminSection("notifications", "Comunicados", "Comunicação com clientes", "Envie avisos e acompanhe o resultado dos envios."),
    AdminSection("support", "Atendimento", "Atendimento", "Organize dúvidas, reclamações e solicitações."),
    AdminSection("system", "Alertas", "Alertas do sistema", "Veja falhas e situações técnicas que exigem atenção."),
    AdminSection("costs", "Despesas", "Despesas", "Registre e acompanhe os custos da operação."),
    AdminSection("audit", "Histórico", "Histórico e segurança", "Consulte ações administrativas e alterações importantes."),
    AdminSection("access", "Equipe", "Equipe e permissões", "Controle quem pode acessar cada área."),
    AdminSection("settings", "Ajustes", "Configurações", "Ajustes gerais da operação.")
)

private data class AdminArea(val key: String, val label: String, val sections: List<String>)
private val adminAreas = listOf(
    AdminArea("home", "Painel", listOf("overview")),
    AdminArea("users", "Usuários", listOf("users")),
    AdminArea("subscriptions", "Assinaturas", listOf("subscriptions", "plans")),
    AdminArea("statistics", "Estatísticas", listOf("statistics")),
    AdminArea("notifications", "Notificações", listOf("notifications")),
    AdminArea("finance", "Financeiro", listOf("finance")),
    AdminArea("costs", "Custos", listOf("costs")),
    AdminArea("reports", "Relatórios", listOf("finance")),
    AdminArea("support", "Suporte", listOf("support")),
    AdminArea("system", "Saúde do sistema", listOf("system")),
    AdminArea("permissions", "Permissões e auditoria", listOf("access", "audit")),
    AdminArea("settings", "Configurações", listOf("settings"))
)


private fun adminRoleName(role: String): String = when (role.lowercase()) {
    "owner" -> "Administrador principal"
    "admin" -> "Administrador"
    "finance" -> "Financeiro"
    "support" -> "Atendimento"
    else -> "Consulta"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminDashboardScreen(
    overview: AdminOverview,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
    onOpenApp: () -> Unit
) {
    var selectedSection by remember { mutableStateOf("overview") }
    var selectedArea by remember { mutableStateOf("home") }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    val role = overview.admin_role.lowercase()
    val visibleSections = when (role) {
        "finance" -> adminSections.filter { it.key in setOf("overview", "subscriptions", "finance", "costs") }
        "support" -> adminSections.filter { it.key in setOf("overview", "users", "subscriptions", "support") }
        "viewer" -> adminSections.filter { it.key !in setOf("settings", "access") }
        else -> adminSections.filter { it.key != "access" || role == "owner" }
    }
    val visibleAreas = adminAreas.mapNotNull { area ->
        val available = area.sections.filter { key -> visibleSections.any { it.key == key } }
        if (available.isEmpty()) null else area.copy(sections = available)
    }
    val area = visibleAreas.firstOrNull { it.key == selectedArea } ?: visibleAreas.first()
    val areaSections = area.sections.mapNotNull { key -> visibleSections.firstOrNull { it.key == key } }
    val safeSelectedSection = areaSections.firstOrNull { it.key == selectedSection } ?: areaSections.first()
    val section = safeSelectedSection

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = AdminBg,
                drawerContentColor = AdminText
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Nossa Casa", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = AdminText)
                    Text("CENTRAL ADMINISTRATIVA • ${adminRoleName(role).uppercase()}", style = MaterialTheme.typography.labelSmall, color = AdminMuted)
                }
                androidx.compose.foundation.lazy.LazyColumn {
                    items(visibleAreas) { item ->
                        NavigationDrawerItem(
                            label = { Text(item.label, fontWeight = if (item.key == area.key) FontWeight.SemiBold else FontWeight.Normal) },
                            selected = item.key == area.key,
                            onClick = {
                                selectedArea = item.key
                                selectedSection = item.sections.first()
                                drawerScope.launch { drawerState.close() }
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                            colors = androidx.compose.material3.NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = AdminSoftGreen,
                                selectedTextColor = AdminGreen,
                                unselectedTextColor = AdminText
                            )
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { drawerScope.launch { drawerState.close() }; onSignOut() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Sair da conta", color = AdminRed)
                }
            }
        }
    ) {
    Scaffold(
        containerColor = AdminBg,
        topBar = {
            TopAppBar(
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = AdminBg, titleContentColor = AdminText),
                navigationIcon = {
                    IconButton(onClick = { drawerScope.launch { drawerState.open() } }) {
                        Icon(Icons.Default.Menu, contentDescription = "Abrir menu", tint = AdminGreen)
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Nossa Casa", fontWeight = FontWeight.Bold)
                            Text("Central administrativa • ${adminRoleName(role)}", style = MaterialTheme.typography.labelSmall)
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
            modifier = Modifier.fillMaxSize().background(AdminBg).padding(padding).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                if (selectedSection == "overview") {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 10.dp)
                            .background(AdminGreen, RoundedCornerShape(26.dp)).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(13.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("NOSSA CASA  /  GESTÃO", style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.76f), fontWeight = FontWeight.Bold)
                                Text("Visão geral", style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold, color = Color.White)
                            }
                            Box(Modifier.size(44.dp).background(Color.White.copy(alpha = 0.14f), CircleShape),
                                contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Shield, contentDescription = null,
                                    tint = Color.White, modifier = Modifier.size(23.dp))
                            }
                        }
                        Text("Acompanhe a operação, identifique pendências e acesse as áreas principais.",
                            style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Box(Modifier.size(7.dp).background(Color(0xFFB8E3C0), CircleShape))
                                Text("Sessão autorizada", style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.94f))
                            }
                            Text(adminRoleName(role), style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.94f))
                        }
                    }
                } else {
                    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(if (selectedArea == "reports") "Relatórios e exportações" else section.title,
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = AdminText)
                        Text(if (selectedArea == "reports")
                            "Consulte os resultados e exporte informações disponíveis."
                            else section.description,
                            style = MaterialTheme.typography.bodyMedium, color = AdminMuted)
                    }
                }
            }
            if (selectedSection == "overview") {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Acessos rápidos", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, color = AdminText)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            listOf(
                                Triple("users", "Usuários", "Base de clientes"),
                                Triple("subscriptions", "Assinaturas", "Planos e status"),
                                Triple("finance", "Financeiro", "Receitas e taxas")
                            ).filter { entry -> visibleSections.any { it.key == entry.first } }.forEach { entry ->
                                Card(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(17.dp),
                                    border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    onClick = {
                                        val targetArea = visibleAreas.firstOrNull { entry.first in it.sections }
                                        if (targetArea != null) {
                                            selectedArea = targetArea.key
                                            selectedSection = entry.first
                                        }
                                    }
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(11.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(entry.second, style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold, color = AdminGreen)
                                        Text(entry.third, style = MaterialTheme.typography.labelSmall,
                                            color = AdminMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    Text("NAVEGAÇÃO", style = MaterialTheme.typography.labelSmall, color = AdminMuted,
                        fontWeight = FontWeight.Bold)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        visibleAreas.forEach { item ->
                            val selected = item.key == area.key
                            androidx.compose.material3.FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedArea = item.key
                                    selectedSection = item.sections.first()
                                },
                                label = { Text(item.label) }
                            )
                        }
                    }
                }
            }
            if (areaSections.size > 1) {
                item {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        areaSections.forEach { item ->
                            TextButton(onClick = { selectedSection = item.key }) {
                                Text(if (section.key == item.key) "• ${item.label}" else item.label)
                            }
                        }
                    }
                }
            }
            if (selectedSection == "overview") {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("Indicadores principais", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, color = AdminText)
                        TextButton(onClick = onRefresh) { Text("Atualizar") }
                    }
                    AdminMetricGrid(overview)
                }
                item {
                    AdminSubscriptionDistribution(overview)
                }
                item {
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Evolução mensal", style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold, color = AdminText)
                                Text("Novos cadastros, cancelamentos e receita ao longo do tempo.",
                                    style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                            }
                            Box(Modifier.fillMaxWidth().height(112.dp)
                                .background(AdminBg, RoundedCornerShape(16.dp)).padding(14.dp),
                                contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = AdminMuted)
                                    Text("Histórico mensal não conectado", style = MaterialTheme.typography.labelLarge,
                                        color = AdminText, fontWeight = FontWeight.SemiBold)
                                    Text("O painel exibirá o gráfico quando houver dados históricos disponíveis.",
                                        style = MaterialTheme.typography.bodySmall, color = AdminMuted,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                }
                            }
                        }
                    }
                }
                item {
                    val attention = overview.subscriptions.grace_period + overview.subscriptions.on_hold
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        colors = CardDefaults.cardColors(containerColor = if (attention > 0) AdminSoftCream else Color.White)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null,
                                    tint = if (attention > 0) Color(0xFF9C6B20) else AdminMuted)
                                Text("Atenção necessária", style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold, color = AdminText)
                            }
                            Text("$attention assinatura(s) em situação de atenção",
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = AdminText)
                            Text("Em período de carência: ${overview.subscriptions.grace_period}  •  Em espera: ${overview.subscriptions.on_hold}",
                                style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                        }
                    }
                }
                item {
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Resumo da operação", style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold, color = AdminText)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Transações verificadas", color = AdminMuted)
                                Text(overview.transactions.verified.toString(), fontWeight = FontWeight.SemiBold, color = AdminText)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Residências cadastradas", color = AdminMuted)
                                Text(overview.households.total.toString(), fontWeight = FontWeight.SemiBold, color = AdminText)
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(AdminSoftNeutral))
                            Text("Os indicadores são apresentados conforme os dados disponíveis na conta.",
                                style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                        }
                    }
                }
                if (overview.financials.revenue_net_minor != null) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            colors = CardDefaults.cardColors(containerColor = AdminSoftGreen)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("RECEITA LÍQUIDA CONCILIADA", style = MaterialTheme.typography.labelSmall,
                                    color = AdminMuted, fontWeight = FontWeight.Bold)
                                Text(java.text.NumberFormat.getCurrencyInstance(java.util.Locale("pt", "BR"))
                                    .format(overview.financials.revenue_net_minor / 100.0),
                                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = AdminText)
                                Text("Valor informado pela fonte financeira disponível.",
                                    style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                            }
                        }
                    }
                }
                item {
                    androidx.compose.material3.Button(onClick = onOpenApp, modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)) {
                        Icon(Icons.Default.Home, contentDescription = null)
                        Text("  Abrir aplicativo Nossa Casa")
                    }
                }
            } else if (selectedSection in setOf("users", "subscriptions", "costs", "audit", "access", "plans")) {
                item { AdminManagementSection(section = selectedSection, role = role) }
            } else {
                item { AdminAdvancedSection(section = selectedSection, role = role) }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
    }
}

@Composable
private fun AdminSubscriptionDistribution(overview: AdminOverview) {
    val statuses = listOf(
        Triple("Ativas", overview.subscriptions.active, AdminGreen),
        Triple("Em carência", overview.subscriptions.grace_period, Color(0xFF9C7A3C)),
        Triple("Em espera", overview.subscriptions.on_hold, Color(0xFFB66A35)),
        Triple("Canceladas", overview.subscriptions.canceled, AdminRed),
        Triple("Expiradas", overview.subscriptions.expired, AdminMuted)
    )
    val total = statuses.sumOf { it.second }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Distribuição das assinaturas", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, color = AdminText)
                    Text("Situação atual da base", style = MaterialTheme.typography.bodySmall, color = AdminMuted)
                }
                Text(total.toString(), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = AdminGreen)
            }
            if (total == 0) {
                Text("Ainda não há assinaturas registradas para exibir a distribuição.",
                    style = MaterialTheme.typography.bodyMedium, color = AdminMuted)
            } else {
                statuses.forEach { (label, count, accent) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = AdminText)
                            Text(count.toString(), style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold, color = AdminText)
                        }
                        LinearProgressIndicator(
                            progress = count.toFloat() / total.toFloat(),
                            modifier = Modifier.fillMaxWidth().height(7.dp),
                            color = accent,
                            trackColor = AdminSoftNeutral
                        )
                    }
                }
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
                container = AdminSoftGreen,
                accent = AdminGreen
            )
            AdminMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.CreditCard,
                label = "Assinaturas",
                value = overview.subscriptions.active.toString(),
                detail = "Ativas",
                container = AdminSoftNeutral,
                accent = Color(0xFF4A5D50)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            AdminMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.PersonAdd,
                label = "Novos usuários",
                value = overview.users.new_this_month.toString(),
                detail = "Neste mês",
                container = AdminSoftCream,
                accent = Color(0xFF9C7A3C)
            )
            AdminMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.WarningAmber,
                label = "Atenção",
                value = attention.toString(),
                detail = "Precisam de atenção",
                container = AdminSoftRed,
                accent = AdminRed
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
        border = BorderStroke(1.dp, Color(0xFFDCE2D8)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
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
                    color = AdminText
                )
                Text(
                    detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = AdminMuted
                )
            }
        }
    }
}

@Composable
private fun AdminModuleStatus(section: AdminSection, role: String) {
    val ready = when (section.key) {
        "plans" -> "Consulte os produtos cadastrados, identifique quais estão ativos e confira periodicidade, tipo de compra e preço definido na loja. A edição sincronizada com a Google Play ainda precisa ser concluída."
        "statistics" -> "Acompanhe crescimento, uso e retenção somente quando houver histórico suficiente: usuários ativos por dia e mês, novos cadastros, retorno e cancelamentos."
        "notifications" -> "A área deve permitir criar comunicados, escolher o público, programar o envio e acompanhar entregas. O envio e os comprovantes ainda precisam ser conectados."
        "support" -> "A central deve organizar solicitações por status, prioridade e responsável, com histórico por usuário. O fluxo de chamados ainda precisa ser implementado."
        "system" -> "Aqui ficarão somente alertas que exigem atenção: falhas de login, sincronização, notificações, banco de dados e versões com erros. As métricas reais ainda precisam ser conectadas."
        "settings" -> "Reúna parâmetros gerais, integrações, limites e opções de manutenção. Alterações importantes devem ficar registradas."
        else -> "Este módulo será conectado às fontes reais de dados. Nenhum número será inventado."
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("Sobre esta área", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(ready, style = MaterialTheme.typography.bodyMedium)
            Text("Perfil de acesso: ${adminRoleName(role)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text("Os indicadores serão exibidos quando a fonte de dados estiver disponível. Nenhum número fictício será apresentado.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
