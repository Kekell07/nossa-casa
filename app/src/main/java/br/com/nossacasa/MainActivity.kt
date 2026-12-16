package br.com.nossacasa

import android.os.Bundle
import android.content.Intent
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import io.github.jan.supabase.auth.handleDeeplinks
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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

class MainActivity : ComponentActivity() {
    private var recoveryMode by mutableStateOf(false)
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        SupabaseProvider.client.handleDeeplinks(intent, onSessionSuccess = {
            runOnUiThread {
                if (getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).getBoolean("pending_recovery", false)) recoveryMode = true
            }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        recoveryMode = intent?.data?.host == "auth-callback" && getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).getBoolean("pending_recovery", false)
        SupabaseProvider.client.handleDeeplinks(intent, onSessionSuccess = {
            runOnUiThread {
                if (getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).getBoolean("pending_recovery", false)) recoveryMode = true
            }
        })
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Forest, background = Cream, surface = Color.White)) {
                AuthGate(recoveryMode = recoveryMode, onRecoveryFinished = { recoveryMode = false }) { signOut ->
                    NossaCasaApp(onSignOut = signOut)
                }
            }
        }
    }
}

private enum class Tab(val label: String) { HOME("Início"), TASKS("Tarefas"), SHOP("Compras"), AGENDA("Agenda") }
internal data class HouseTask(val id: Int, val title: String, val done: Boolean = false)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NossaCasaApp(onSignOut: () -> Unit) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(Tab.HOME) }
    val tasks = remember {
        mutableStateListOf<HouseTask>().apply {
            addAll(loadTasks(context))
        }
    }
    val shopping = remember {
        mutableStateListOf<String>().apply {
            addAll(loadShopping(context))
        }
    }
    val events = remember {
        mutableStateListOf<String>().apply {
            addAll(loadEvents(context))
        }
    }
    LaunchedEffect(tasks.toList()) { saveTasks(context, tasks) }
    LaunchedEffect(shopping.toList()) { saveShopping(context, shopping) }
    LaunchedEffect(events.toList()) { saveEvents(context, events) }

    Scaffold(
        containerColor = Cream,
        topBar = {
            TopAppBar(
                actions = { TextButton(onClick = onSignOut) { Text("Sair") } },
                title = {
                Column {
                    Text("Nossa Casa", fontWeight = FontWeight.Bold)
                    Text("Pequenas tarefas, vida mais leve", style = MaterialTheme.typography.labelSmall)
                }
            })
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
                            }, contentDescription = item.label)
                        },
                        label = { Text(item.label) }
                    )
                }
            }
        }
    ) { padding ->
        Surface(Modifier.fillMaxSize().padding(padding), color = Cream) {
            when (tab) {
                Tab.HOME -> HomeScreen(tasks) { tab = Tab.TASKS }
                Tab.TASKS -> TasksScreen(tasks)
                Tab.SHOP -> ShoppingScreen(shopping)
                Tab.AGENDA -> AgendaScreen(events)
            }
        }
    }
}

@Composable
private fun HomeScreen(tasks: List<HouseTask>, openTasks: () -> Unit) {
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
        QuickCard("🛒 Lista de compras", "Confira o que está faltando em casa.")
        QuickCard("📅 Agenda", "Compromissos e lembretes em um só lugar.")
    }
}

@Composable
private fun QuickCard(title: String, subtitle: String) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TasksScreen(tasks: MutableList<HouseTask>) {
    var draft by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Tarefas", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Organizem a rotina, uma tarefa por vez.")
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), label = { Text("Nova tarefa") }, singleLine = true)
            Button(onClick = {
                val title = draft.trim()
                if (title.isNotEmpty()) {
                    tasks.add(HouseTask(nextTaskId(tasks), title))
                    draft = ""
                }
            }, modifier = Modifier.padding(start = 8.dp)) { Text("Adicionar") }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tasks, key = { it.id }) { task ->
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(task.done, { checked ->
                            val i = tasks.indexOfFirst { it.id == task.id }
                            if (i >= 0) tasks[i] = task.copy(done = checked)
                        })
                        Text(task.title, color = if (task.done) Color.Gray else Color.DarkGray)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShoppingScreen(items: MutableList<String>) {
    var draft by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Lista de compras", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("O que está faltando em casa?")
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), label = { Text("Adicionar item") }, singleLine = true)
            Button(onClick = {
                val value = draft.trim()
                if (value.isNotEmpty()) { items.add(value); draft = "" }
            }, modifier = Modifier.padding(start = 8.dp)) { Text("+") }
        }
        Spacer(Modifier.height(12.dp))
        items.forEachIndexed { index, value ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(
                    Modifier.fillMaxWidth().clickable { items.removeAt(index) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.ListAlt, contentDescription = null, tint = Forest)
                    Text(value, Modifier.padding(start = 12.dp))
                    Spacer(Modifier.weight(1f))
                    Text("Remover", color = Forest, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text("Toque em um item para removê-lo.", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun AgendaScreen(events: MutableList<String>) {
    var draft by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Agenda", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Registre compromissos e lembretes da casa.")
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                label = { Text("Novo compromisso") },
                singleLine = true
            )
            Button(onClick = {
                val value = draft.trim()
                if (value.isNotEmpty()) { events.add(value); draft = "" }
            }, modifier = Modifier.padding(start = 8.dp)) { Text("Adicionar") }
        }
        Spacer(Modifier.height(12.dp))
        if (events.isEmpty()) {
            Text("Nenhum compromisso cadastrado.", color = Color.Gray)
        } else {
            events.forEachIndexed { index, value ->
                Card(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Row(
                        Modifier.fillMaxWidth().clickable { events.removeAt(index) }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = Forest)
                        Text(value, Modifier.weight(1f).padding(start = 12.dp))
                        Text("Remover", color = Forest, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Text("Toque em um compromisso para removê-lo.", color = Color.Gray,
                style = MaterialTheme.typography.labelSmall)
        }
    }
}


private fun preferences(context: Context) =
    context.getSharedPreferences("nossa_casa_local", Context.MODE_PRIVATE)

private fun loadTasks(context: Context): List<HouseTask> {
    val raw = preferences(context).getString("tasks", null) ?: return listOf(
        HouseTask(1, "Organizar a cozinha"),
        HouseTask(2, "Colocar roupa para lavar"),
        HouseTask(3, "Tirar o lixo")
    )
    return try {
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                add(HouseTask(item.getInt("id"), item.getString("title"), item.optBoolean("done")))
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun saveTasks(context: Context, tasks: List<HouseTask>) {
    val array = JSONArray()
    tasks.forEach { task ->
        array.put(JSONObject().put("id", task.id).put("title", task.title).put("done", task.done))
    }
    preferences(context).edit().putString("tasks", array.toString()).apply()
}

private fun loadShopping(context: Context): List<String> {
    val raw = preferences(context).getString("shopping", null) ?: return listOf("Arroz", "Leite", "Frutas")
    return try {
        val array = JSONArray(raw)
        buildList { for (i in 0 until array.length()) add(array.getString(i)) }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun saveShopping(context: Context, items: List<String>) {
    val array = JSONArray()
    items.forEach(array::put)
    preferences(context).edit().putString("shopping", array.toString()).apply()
}

internal fun completedTaskCount(tasks: List<HouseTask>): Int = tasks.count { it.done }
internal fun nextTaskId(tasks: List<HouseTask>): Int = (tasks.maxOfOrNull { it.id } ?: 0) + 1


private fun loadEvents(context: Context): List<String> {
    val raw = preferences(context).getString("events", null) ?: return emptyList()
    return try {
        val array = JSONArray(raw)
        buildList { for (i in 0 until array.length()) add(array.getString(i)) }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun saveEvents(context: Context, events: List<String>) {
    val array = JSONArray()
    events.forEach(array::put)
    preferences(context).edit().putString("events", array.toString()).apply()
}
