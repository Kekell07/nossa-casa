package br.com.nossacasa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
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
    val financials: AdminFinancials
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
    normalContent: @Composable () -> Unit
) {
    val userId = SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty()
    var refreshKey by remember(userId) { mutableIntStateOf(0) }
    var state by remember(userId) { mutableStateOf<AdminAccessState>(AdminAccessState.Checking) }
    var showNormalApp by remember(userId) { mutableStateOf(false) }

    LaunchedEffect(userId, refreshKey) {
        state = AdminAccessState.Checking
        if (userId.isBlank()) {
            state = AdminAccessState.NotAdmin
            return@LaunchedEffect
        }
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
        AdminAccessState.Checking -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text("Verificando permissões...")
            }
        }
        AdminAccessState.NotAdmin -> normalContent()
        is AdminAccessState.Authorized -> if (showNormalApp) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { showNormalApp = false }) {
                        Icon(Icons.Default.Shield, contentDescription = null)
                        Text(" Voltar à Central")
                    }
                }
                normalContent()
            }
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
    androidx.compose.foundation.layout.Box(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Verificação administrativa indisponível", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.material3.Button(onClick = onRetry) { Text("Tentar novamente") }
            TextButton(onClick = onSignOut) { Text("Sair da conta") }
        }
    }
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
    val metrics = listOf(
        "Usuários" to overview.users.total,
        "Novos no mês" to overview.users.new_this_month,
        "Residências" to overview.households.total,
        "Assinaturas ativas" to overview.subscriptions.active,
        "Em carência" to overview.subscriptions.grace_period,
        "Em espera" to overview.subscriptions.on_hold,
        "Canceladas" to overview.subscriptions.canceled,
        "Expiradas" to overview.subscriptions.expired
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Nossa Casa", fontWeight = FontWeight.Bold)
                            Text("Central administrativa", style = MaterialTheme.typography.labelSmall)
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
                Column(modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) {
                    Text("Visão geral", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("Indicadores operacionais do produto", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "overview" to "Visão geral",
                        "users" to "Usuários",
                        "subscriptions" to "Assinaturas",
                        "finance" to "Financeiro",
                        "costs" to "Custos",
                        "audit" to "Auditoria"
                    ).forEach { (key, label) ->
                        TextButton(onClick = { selectedSection = key }) {
                            Text(if (selectedSection == key) "• $label" else label)
                        }
                    }
                }
            }
            if (selectedSection == "overview") {
            items(metrics.chunked(2)) { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { (label, value) ->
                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(15.dp)) {
                                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(7.dp))
                                Text(value.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            item {
                androidx.compose.material3.Button(
                    onClick = onOpenApp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Home, contentDescription = null)
                    Text("  Acessar meu Nossa Casa")
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Resumo financeiro", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        AdminFinanceRow("Faturamento bruto", overview.financials.revenue_gross_minor)
                        AdminFinanceRow("Comissões da loja", overview.financials.store_fees_minor)
                        AdminFinanceRow("Receita após comissão", overview.financials.revenue_net_minor)
                        Text(
                            overview.financials.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("Planos comerciais", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        AdminPlanRow("Plano Casal", "R$ 12,90 / mês")
                        AdminPlanRow("Plano Família", "R$ 19,90 / mês")
                    }
                }
            }
            } else {
                item { AdminManagementSection(section = selectedSection) }
            }
        }
    }
}

@Composable
private fun AdminFinanceRow(label: String, amountMinor: Long?) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            amountMinor?.let { java.text.NumberFormat.getCurrencyInstance(java.util.Locale("pt", "BR")).format(it / 100.0) }
                ?: "Aguardando conciliação",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun AdminPlanRow(name: String, price: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(name, style = MaterialTheme.typography.bodyMedium)
        Text(price, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
