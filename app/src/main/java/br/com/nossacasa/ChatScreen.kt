package br.com.nossacasa

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal object ChatReadState {
    private const val PREFS_NAME = "nossa_casa_chat_read"

    fun unreadCount(context: android.content.Context, userId: String, messages: List<ChatMessageDto>): Int {
        if (userId.isBlank()) return 0
        val lastReadAt = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .getString("last_read_$userId", null)
        return messages.count { message ->
            message.senderId != userId && (lastReadAt == null || message.createdAt > lastReadAt)
        }
    }

    fun markRead(context: android.content.Context, userId: String, messages: List<ChatMessageDto>) {
        if (userId.isBlank()) return
        val latestIncoming = messages.asSequence()
            .filter { it.senderId != userId }
            .maxByOrNull { it.createdAt }
            ?.createdAt ?: return
        val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        val previous = prefs.getString("last_read_$userId", null)
        if (previous == null || latestIncoming > previous) {
            prefs.edit().putString("last_read_$userId", latestIncoming).apply()
        }
    }
}


@Composable
internal fun ChatScreen(repository: HouseholdRepository, onUnreadCountChanged: (Int) -> Unit) {
    val context = LocalContext.current
    val currentUserId = SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty()
    val messages = remember { mutableStateListOf<ChatMessageDto>() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var sendError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            try {
                val latest = repository.loadChatMessages()
                if (latest != messages.toList()) {
                    messages.clear()
                    messages.addAll(latest)
                }
                ChatReadState.markRead(context, currentUserId, latest)
                onUnreadCountChanged(0)
                loadError = null
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                loadError = "Não foi possível carregar as mensagens agora."
            }
            delay(4_000)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Conversa da casa", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Mensagens visíveis apenas para integrantes desta residência.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (loadError != null) {
            Text(loadError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                "As mensagens são apagadas automaticamente após 48 horas.",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (messages.isEmpty() && loadError == null) {
            Surface(
                Modifier.fillMaxWidth().weight(1f),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(18.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(24.dp)) {
                    Text("Ainda não há mensagens. Envie a primeira conversa da casa. 🏠", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                    val mine = message.senderId == currentUserId
                    val showSender = index == 0 || messages[index - 1].senderId != message.senderId
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(
                                topStart = 16.dp, topEnd = 16.dp,
                                bottomStart = if (mine) 16.dp else 4.dp,
                                bottomEnd = if (mine) 4.dp else 16.dp
                            ),
                            modifier = Modifier.widthIn(max = 300.dp)
                        ) {
                            Column(Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                                if (showSender) Text(if (mine) "Você" else message.senderName, style = MaterialTheme.typography.labelSmall, color = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                                Text(message.body, color = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                                Text(message.createdAt.replace("T", " ").take(16), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            listOf("😀", "❤️", "👍", "😂", "🙏").forEach { emoji ->
                TextButton(onClick = { if (draft.length < 990) draft += emoji }) { Text(emoji) }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(1000); sendError = null },
                modifier = Modifier.weight(1f),
                label = { Text("Escreva uma mensagem") },
                maxLines = 4
            )
            Button(
                enabled = !sending && draft.isNotBlank(),
                onClick = {
                    val body = draft.trim()
                    if (body.isNotEmpty()) {
                        sending = true
                        scope.launch {
                            try {
                                repository.sendChatMessage(body)
                                draft = ""
                                sendError = null
                                val latest = repository.loadChatMessages()
                                messages.clear()
                                messages.addAll(latest)
                                ChatReadState.markRead(context, currentUserId, latest)
                                onUnreadCountChanged(0)
                            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                                sendError = "Não foi possível enviar. Tente novamente."
                            } finally {
                                sending = false
                            }
                        }
                    }
                },
                modifier = Modifier.height(56.dp)
            ) { Text(if (sending) "…" else "Enviar") }
        }
        if (sendError != null) Text(sendError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}
