package br.com.nossacasa

import android.os.Bundle
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.widget.Toast
import androidx.biometric.BiometricManager
import android.content.Intent
import io.github.jan.supabase.auth.handleDeeplinks
import android.content.Context
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

private val Forest = Color(0xFF286653)
private val Cream = Color(0xFFF7F7F2)

class MainActivity : FragmentActivity() {
    private var biometricUnlocked by mutableStateOf(false)
    private var recoveryMode by mutableStateOf(false)
    private var authRefreshKey by mutableStateOf(0)
    override fun onStop() {
        super.onStop()
        if (getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).getBoolean("biometric_enabled", false)) {
            biometricUnlocked = false
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        SupabaseProvider.client.handleDeeplinks(intent, onSessionSuccess = {
            runOnUiThread {
                authRefreshKey++
                if (getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).getBoolean("pending_recovery", false)) recoveryMode = true
            }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = android.graphics.Color.WHITE
        window.navigationBarColor = android.graphics.Color.WHITE
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = true
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightNavigationBars = true
        getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).edit().remove("recent_password_auth").apply()
        recoveryMode = intent?.data?.host == "auth-callback" && getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).getBoolean("pending_recovery", false)
        SupabaseProvider.client.handleDeeplinks(intent, onSessionSuccess = {
            runOnUiThread {
                if (getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).getBoolean("pending_recovery", false)) recoveryMode = true
            }
        })
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Forest, background = Cream, surface = Color.White)) {
                AuthGate(recoveryMode = recoveryMode, onRecoveryFinished = { recoveryMode = false }, sessionRefreshKey = authRefreshKey) { signOut ->
                    val prefs = getSharedPreferences("nossa_casa_auth", MODE_PRIVATE)
                    val biometricEnabled = prefs.getBoolean("biometric_enabled", false)
                    val recentPasswordAuth = prefs.getBoolean("recent_password_auth", false)
                    if (biometricEnabled && !biometricUnlocked && !recentPasswordAuth) {
                        BiometricLockScreen(
                            onUnlocked = { biometricUnlocked = true },
                            onUsePassword = {
                                prefs.edit().remove("biometric_enabled").apply()
                                biometricUnlocked = false
                                signOut()
                            }
                        )
                    } else {
                        biometricUnlocked = true
                        if (recentPasswordAuth) prefs.edit().remove("recent_password_auth").apply()
                        NossaCasaApp(
                            biometricEnabled = biometricEnabled,
                            onEnableBiometric = {
                                val available = BiometricManager.from(this@MainActivity)
                                    .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
                                if (available) {
                                    prefs.edit().putBoolean("biometric_enabled", true).apply()
                                    biometricUnlocked = true
                                    Toast.makeText(this@MainActivity, "Biometria ativada neste aparelho.", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(this@MainActivity, "Cadastre uma digital ou biometria nas configurações do aparelho primeiro.", Toast.LENGTH_LONG).show()
                                }
                            },
                            onDisableBiometric = {
                                prefs.edit().putBoolean("biometric_enabled", false).apply()
                                biometricUnlocked = true
                                Toast.makeText(this@MainActivity, "Biometria desativada neste aparelho.", Toast.LENGTH_SHORT).show()
                            },
                            onSignOut = {
                                biometricUnlocked = false
                                signOut()
                            }
                        )
                    }
                }
            }
        }
    }
}

private enum class Tab(val label: String) { HOME("Início"), TASKS("Tarefas"), SHOP("Compras"), AGENDA("Agenda"), FINANCE("Finanças"), HABITS("Rotina") }
internal data class HouseTask(val id: Int, val title: String, val done: Boolean = false, val remoteId: String? = null)
internal data class CloudEntry(val id: String, val title: String)

internal fun completedTaskCount(tasks: List<HouseTask>): Int = tasks.count { it.done }
internal fun nextTaskId(tasks: List<HouseTask>): Int = (tasks.maxOfOrNull { it.id } ?: 0) + 1

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NossaCasaApp(biometricEnabled: Boolean, onEnableBiometric: () -> Unit, onDisableBiometric: () -> Unit, onSignOut: () -> Unit) {
    var tab by remember { mutableStateOf(Tab.HOME) }
    val repository = remember { HouseholdRepository() }
    val tasks = remember { mutableStateListOf<HouseTask>() }
    val shopping = remember { mutableStateListOf<CloudEntry>() }
    val events = remember { mutableStateListOf<CloudEntry>() }
    val expenses = remember { mutableStateListOf<ExpenseDto>() }
    val budgets = remember { mutableStateListOf<BudgetDto>() }
    val habits = remember { mutableStateListOf<HabitDto>() }
    val completedHabits = remember { mutableStateListOf<String>() }
    var loading by remember { mutableStateOf(true) }
    var syncError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            val remoteTasks = repository.loadTasks()
            val remoteShopping = repository.loadShopping()
            val remoteEvents = repository.loadEvents()
            val remoteExpenses = repository.loadExpenses()
            val remoteBudgets = repository.loadBudgets()
            val remoteHabits = repository.loadHabits()
            val remoteCompletedHabits = repository.loadCompletedHabitsToday()
            tasks.clear()
            remoteTasks.forEachIndexed { index, item ->
                tasks.add(HouseTask(index + 1, item.title, item.isDone, item.id))
            }
            shopping.clear()
            remoteShopping.forEach { shopping.add(CloudEntry(it.id, it.title)) }
            events.clear()
            remoteEvents.forEach { events.add(CloudEntry(it.id, it.title)) }
            expenses.clear()
            expenses.addAll(remoteExpenses)
            budgets.clear()
            budgets.addAll(remoteBudgets)
            habits.clear()
            habits.addAll(remoteHabits)
            completedHabits.clear()
            completedHabits.addAll(remoteCompletedHabits.map { it.habitId })
        } catch (error: Throwable) {
            syncError = error.message?.take(180) ?: "Não foi possível sincronizar os dados."
        } finally {
            loading = false
        }
    }

    // Keep the shared household view fresh while the app is open.
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            try {
                val remoteTasks = repository.loadTasks()
                val remoteShopping = repository.loadShopping()
                val remoteEvents = repository.loadEvents()
                val remoteExpenses = repository.loadExpenses()
                val remoteBudgets = repository.loadBudgets()
                val remoteHabits = repository.loadHabits()
                val remoteCompletedHabits = repository.loadCompletedHabitsToday()
                tasks.clear()
                remoteTasks.forEachIndexed { index, item ->
                    tasks.add(HouseTask(index + 1, item.title, item.isDone, item.id))
                }
                shopping.clear()
                remoteShopping.forEach { shopping.add(CloudEntry(it.id, it.title)) }
                events.clear()
                remoteEvents.forEach { events.add(CloudEntry(it.id, it.title)) }
                expenses.clear()
                expenses.addAll(remoteExpenses)
                budgets.clear()
                budgets.addAll(remoteBudgets)
                habits.clear()
                habits.addAll(remoteHabits)
                completedHabits.clear()
                completedHabits.addAll(remoteCompletedHabits.map { it.habitId })
                syncError = null
            } catch (error: Throwable) {
                syncError = error.message?.take(180) ?: "A sincronização está temporariamente indisponível."
            }
        }
    }

    Scaffold(
        containerColor = Cream,
        topBar = {
            TopAppBar(
                actions = {
                    TextButton(onClick = if (biometricEnabled) onDisableBiometric else onEnableBiometric) {
                        Text(if (biometricEnabled) "Desativar biometria" else "Ativar biometria")
                    }
                    TextButton(onClick = onSignOut) { Text("Sair") }
                },
                title = {
                    Column {
                        Text("Nossa Casa", fontWeight = FontWeight.Bold)
                        Text("Pequenas tarefas, vida mais leve", style = MaterialTheme.typography.labelSmall)
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = {
                            Icon(when (item) {
                                Tab.HOME -> Icons.Default.Home
                                Tab.TASKS -> Icons.Default.CheckCircle
                                Tab.SHOP -> Icons.Default.ShoppingCart
                                Tab.AGENDA -> Icons.Default.CalendarMonth
                                Tab.FINANCE -> Icons.Default.AccountBalanceWallet
                                Tab.HABITS -> Icons.Default.Repeat
                            }, contentDescription = item.label)
                        },
                        label = { Text(item.label) }
                    )
                }
            }
        }
    ) { padding ->
        Surface(Modifier.fillMaxSize().padding(padding), color = Cream) {
            Column {
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (syncError != null) {
                    Text(
                        "Falha na sincronização: $syncError",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
                when (tab) {
                    Tab.HOME -> HomeScreen(tasks, { tab = Tab.TASKS }, { tab = Tab.SHOP }, { tab = Tab.AGENDA })
                    Tab.TASKS -> TasksScreen(tasks, repository)
                    Tab.SHOP -> ShoppingScreen(shopping, repository)
                    Tab.AGENDA -> AgendaScreen(events, repository)
                    Tab.FINANCE -> FinanceScreen(expenses, budgets, repository)
                    Tab.HABITS -> HabitsScreen(habits, completedHabits, repository)
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(tasks: List<HouseTask>, openTasks: () -> Unit, openShopping: () -> Unit, openAgenda: () -> Unit) {
    val done = completedTaskCount(tasks)
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Bom ter você em casa! 👋", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Veja o que está acontecendo por aqui.")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Forest)
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tarefas da casa", color = Color.White)
                Text("$done de ${tasks.size} concluídas", color = Color.White,
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Cada pequena ação ajuda a casa a funcionar melhor.", color = Color.White)
                Button(onClick = openTasks) { Text("Ver tarefas") }
            }
        }
        Text("Acesso rápido", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        QuickCard("🛒 Lista de compras", "Confira o que está faltando em casa.", openShopping)
        QuickCard("📅 Agenda", "Compromissos e lembretes em um só lugar.", openAgenda)
    }
}

@Composable
private fun QuickCard(title: String, subtitle: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TasksScreen(tasks: MutableList<HouseTask>, repository: HouseholdRepository) {
    var draft by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Tarefas", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Organizem a rotina, uma tarefa por vez.")
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), label = { Text("Nova tarefa") }, singleLine = true)
            Button(enabled = !busy, onClick = {
                val title = draft.trim()
                if (title.isNotEmpty()) {
                    busy = true
                    val tempId = "pending-" + System.nanoTime()
                    val pending = HouseTask(nextTaskId(tasks), title, false, tempId)
                    tasks.add(0, pending)
                    draft = ""
                    message = null
                    scope.launch {
                        try {
                            val saved = repository.addTask(title)
                            val index = tasks.indexOfFirst { it.remoteId == tempId }
                            if (index >= 0) tasks[index] = HouseTask(pending.id, saved.title, saved.isDone, saved.id)
                        } catch (error: Throwable) {
                            tasks.removeAll { it.remoteId == tempId }
                            message = "Não foi possível salvar. Verifique sua conexão e tente novamente."
                        } finally { busy = false }
                    }
                }
            }, modifier = Modifier.padding(start = 8.dp)) { Text("Adicionar") }
        }
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tasks, key = { it.remoteId ?: it.id.toString() }) { task ->
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(task.done, { checked ->
                            val remoteId = task.remoteId ?: return@Checkbox
                            scope.launch {
                                try {
                                    repository.setTaskDone(remoteId, checked)
                                    val i = tasks.indexOfFirst { it.remoteId == remoteId }
                                    if (i >= 0) tasks[i] = task.copy(done = checked)
                                    message = null
                                } catch (error: Throwable) {
                                    message = error.message?.take(140) ?: "Não foi possível atualizar."
                                }
                            }
                        })
                        Text(task.title, Modifier.weight(1f), color = if (task.done) Color.Gray else Color.DarkGray)
                        IconButton(onClick = {
                            val remoteId = task.remoteId ?: return@IconButton
                            scope.launch {
                                try {
                                    repository.deleteTask(remoteId)
                                    tasks.removeAll { it.remoteId == remoteId }
                                } catch (error: Throwable) {
                                    message = error.message?.take(140) ?: "Não foi possível remover."
                                }
                            }
                        }) { Icon(Icons.Default.Delete, contentDescription = "Excluir tarefa", tint = Forest) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShoppingScreen(items: MutableList<CloudEntry>, repository: HouseholdRepository) {
    var draft by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())) {
        Text("Lista de compras", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("O que está faltando em casa?")
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), label = { Text("Adicionar item") }, singleLine = true)
            Button(enabled = !busy && draft.isNotBlank(), onClick = {
                val value = draft.trim()
                if (value.isNotEmpty() && !busy) {
                    busy = true
                    val tempId = "pending-" + System.nanoTime()
                    items.add(0, CloudEntry(tempId, value))
                    draft = ""
                    message = "Adicionado à tela. Sincronizando..."
                    scope.launch {
                        try {
                            val saved = repository.addShoppingItem(value)
                            val index = items.indexOfFirst { it.id == tempId }
                            if (index >= 0) items[index] = CloudEntry(saved.id, saved.title)
                            message = "Item salvo."
                        } catch (error: Throwable) {
                            items.removeAll { it.id == tempId }
                            message = "Não foi possível sincronizar. Verifique a conexão e tente novamente."
                        } finally { busy = false }
                    }
                }
            }, modifier = Modifier.padding(start = 8.dp)) { Text(if (busy) "…" else "+") }
        }
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        items.forEach { item ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ListAlt, contentDescription = null, tint = Forest)
                    Text(item.title, Modifier.weight(1f).padding(start = 12.dp))
                    IconButton(onClick = {
                        scope.launch {
                            try {
                                repository.deleteShoppingItem(item.id)
                                items.removeAll { it.id == item.id }
                            } catch (error: Throwable) {
                                message = error.message?.take(140) ?: "Não foi possível remover."
                            }
                        }
                    }) { Icon(Icons.Default.Delete, contentDescription = "Remover item", tint = Forest) }
                }
            }
        }
    }
}

@Composable
private fun AgendaScreen(events: MutableList<CloudEntry>, repository: HouseholdRepository) {
    var draft by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())) {
        Text("Agenda", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Registre compromissos e lembretes da casa.")
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), label = { Text("Novo compromisso") }, singleLine = true)
            Button(enabled = !busy && draft.isNotBlank(), onClick = {
                val value = draft.trim()
                if (value.isNotEmpty() && !busy) {
                    busy = true
                    val tempId = "pending-" + System.nanoTime()
                    events.add(0, CloudEntry(tempId, value))
                    draft = ""
                    message = "Adicionado à tela. Sincronizando..."
                    scope.launch {
                        try {
                            val saved = repository.addEvent(value)
                            val index = events.indexOfFirst { it.id == tempId }
                            if (index >= 0) events[index] = CloudEntry(saved.id, saved.title)
                            message = "Compromisso salvo."
                        } catch (error: Throwable) {
                            events.removeAll { it.id == tempId }
                            message = "Não foi possível sincronizar. Verifique a conexão e tente novamente."
                        } finally { busy = false }
                    }
                }
            }, modifier = Modifier.padding(start = 8.dp)) { Text(if (busy) "Adicionando…" else "Adicionar") }
        }
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        if (events.isEmpty()) {
            Text("Nenhum compromisso cadastrado.", color = Color.Gray)
        } else {
            events.forEach { event ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = Forest)
                        Text(event.title, Modifier.weight(1f).padding(start = 12.dp))
                        IconButton(onClick = {
                            scope.launch {
                                try {
                                    repository.deleteEvent(event.id)
                                    events.removeAll { it.id == event.id }
                                } catch (error: Throwable) {
                                    message = error.message?.take(140) ?: "Não foi possível remover."
                                }
                            }
                        }) { Icon(Icons.Default.Delete, contentDescription = "Remover compromisso", tint = Forest) }
                    }
                }
            }
        }
    }
}

