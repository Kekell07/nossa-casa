package br.com.nossacasa

import android.os.Bundle
import android.Manifest
import android.os.Build
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.widget.Toast
import androidx.biometric.BiometricManager
import android.content.Intent
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import android.content.Context
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase

internal object CasaPalette {
    val Rose = Color(0xFF9B6878)
    val Nude = Color(0xFFFFF4F0)
    val Coral = Color(0xFFE9A5A8)
    val Peach = Color(0xFFF6D9C9)
    val Lavender = Color(0xFFDDD5EC)
    val Sage = Color(0xFFDCE9DD)
    val Plum = Color(0xFF49313E)
    val Muted = Color(0xFF806C76)
    val Blue = Color(0xFF557A96)
    val BlueLight = Color(0xFFDCEAF4)
    val BluePale = Color(0xFFF0F6FA)
    val BlueDark = Color(0xFF243B50)
    val Neutral = Color(0xFF77736E)
    val NeutralBg = Color(0xFFF4F2EE)
    val NeutralSurface = Color(0xFFFBFAF7)
    val NeutralVariant = Color(0xFFE7E3DC)
    val NeutralDark = Color(0xFF35332F)
}


@Composable
internal fun NossaCasaAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(28.dp),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    iconContentColor: Color = MaterialTheme.colorScheme.secondary,
    titleContentColor: Color = MaterialTheme.colorScheme.onSurface,
    textContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    tonalElevation: androidx.compose.ui.unit.Dp = 6.dp,
    properties: androidx.compose.ui.window.DialogProperties = androidx.compose.ui.window.DialogProperties()
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = shape,
        containerColor = containerColor,
        iconContentColor = iconContentColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        tonalElevation = tonalElevation,
        properties = properties
    )
}

class MainActivity : FragmentActivity() {
    private var biometricUnlocked by mutableStateOf(false)
    private var recoveryMode by mutableStateOf(false)
    private var authRefreshKey by mutableStateOf(0)
    private var pendingInviteToken by mutableStateOf<String?>(null)
    override fun onStop() {
        super.onStop()
        if (getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).getBoolean("biometric_enabled", false)) {
            biometricUnlocked = false
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingInviteToken = intent.data?.getQueryParameter("token") ?: intent.data?.getQueryParameter("invite_token")
        SupabaseProvider.client.handleDeeplinks(intent, onSessionSuccess = {
            runOnUiThread {
                authRefreshKey++
                if (getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).getBoolean("pending_recovery", false)) recoveryMode = true
            }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PushNotifications.createChannel(this)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = android.graphics.Color.WHITE
        window.navigationBarColor = android.graphics.Color.WHITE
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = true
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightNavigationBars = true
        getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).edit().remove("recent_password_auth").apply()
        recoveryMode = intent?.data?.host == "auth-callback" && getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).getBoolean("pending_recovery", false)
        pendingInviteToken = intent?.data?.getQueryParameter("token") ?: intent?.data?.getQueryParameter("invite_token")
        SupabaseProvider.client.handleDeeplinks(intent, onSessionSuccess = {
            runOnUiThread {
                if (getSharedPreferences("nossa_casa_auth", MODE_PRIVATE).getBoolean("pending_recovery", false)) recoveryMode = true
            }
        })
        setContent {
            val prefs = getSharedPreferences("nossa_casa_auth", MODE_PRIVATE)
            var themeMode by remember { mutableStateOf(prefs.getString("theme_mode", "light") ?: "light") }
            var paletteMode by remember { mutableStateOf(prefs.getString("palette_mode", "neutro") ?: "neutro") }
            val darkTheme = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            val appColors = when (paletteMode) {
                "masculino" -> if (darkTheme) darkColorScheme(
                    primary = Color(0xFF9CC7E8), onPrimary = Color(0xFF172D40),
                    primaryContainer = Color(0xFF304B60), onPrimaryContainer = Color(0xFFEAF3FA),
                    secondary = Color(0xFFB8D5EB), onSecondary = Color(0xFF172D40),
                    secondaryContainer = Color(0xFF2B4558), onSecondaryContainer = Color(0xFFD9EAF5),
                    tertiary = Color(0xFF7FAACB), onTertiary = Color(0xFF172D40),
                    tertiaryContainer = Color(0xFF263F52), onTertiaryContainer = Color(0xFFD5E6F2),
                    background = Color(0xFF172633), surface = Color(0xFF213747),
                    surfaceVariant = Color(0xFF304B60), onSurface = Color(0xFFEAF3FA),
                    onSurfaceVariant = Color(0xFFC2D5E4), onBackground = Color(0xFFEAF3FA),
                    outline = Color(0xFF6D8DA5)
                ) else lightColorScheme(
                    primary = CasaPalette.Blue, onPrimary = Color.White,
                    primaryContainer = Color(0xFFDCEAF4), onPrimaryContainer = Color(0xFF243746),
                    secondary = Color(0xFF6F9FCA), onSecondary = Color(0xFF172D40),
                    secondaryContainer = Color(0xFFE6F0F7), onSecondaryContainer = Color(0xFF243746),
                    tertiary = Color(0xFF8EB5D2), onTertiary = Color(0xFF243746),
                    tertiaryContainer = Color(0xFFEAF3F9), onTertiaryContainer = Color(0xFF243746),
                    background = CasaPalette.BluePale, surface = Color(0xFFFAFCFE),
                    surfaceVariant = CasaPalette.BlueLight, onSurface = Color(0xFF243746),
                    onSurfaceVariant = Color(0xFF587184), onBackground = Color(0xFF243746),
                    outline = Color(0xFFB8CDDC)
                )
                "neutro" -> if (darkTheme) darkColorScheme(
                    primary = Color(0xFF75BD8B), onPrimary = Color(0xFF102417),
                    primaryContainer = Color(0xFF294632), onPrimaryContainer = Color(0xFFC8EBD0),
                    secondary = Color(0xFFA1AFA1), onSecondary = Color(0xFF151C17),
                    secondaryContainer = Color(0xFF2B3A2E), onSecondaryContainer = Color(0xFFDCEBDD),
                    tertiary = Color(0xFFC2A56C), onTertiary = Color(0xFF251F13),
                    tertiaryContainer = Color(0xFF443A27), onTertiaryContainer = Color(0xFFE9D9B8),
                    background = Color(0xFF151C17), surface = Color(0xFF202A22),
                    surfaceVariant = Color(0xFF273229), onSurface = Color(0xFFEDF2E9),
                    onSurfaceVariant = Color(0xFFA1AFA1), onBackground = Color(0xFFEDF2E9),
                    outline = Color(0xFF344238)
                ) else lightColorScheme(
                    primary = Color(0xFF287447), onPrimary = Color.White,
                    primaryContainer = Color(0xFFDCEBDC), onPrimaryContainer = Color(0xFF245C39),
                    secondary = Color(0xFF7A9D76), onSecondary = Color(0xFF142319),
                    secondaryContainer = Color(0xFFE5ECDF), onSecondaryContainer = Color(0xFF294333),
                    tertiary = Color(0xFFC2A56C), onTertiary = Color(0xFF332817),
                    tertiaryContainer = Color(0xFFF1E9D8), onTertiaryContainer = Color(0xFF4A3A20),
                    background = Color(0xFFF7F8F3), surface = Color(0xFFFFFEFA),
                    surfaceVariant = Color(0xFFEEF2E9), onSurface = Color(0xFF202820),
                    onSurfaceVariant = Color(0xFF667267), onBackground = Color(0xFF202820),
                    outline = Color(0xFFDCE3D7)
                )
                else -> if (darkTheme) darkColorScheme(
                    primary = Color(0xFFF0C3CE), onPrimary = Color(0xFF49313E),
                    primaryContainer = Color(0xFF49313E), onPrimaryContainer = Color(0xFFFFF3F5),
                    secondary = Color(0xFFF2C7B7), onSecondary = Color(0xFF49313E),
                    secondaryContainer = Color(0xFF533B45), onSecondaryContainer = Color(0xFFF9E4E7),
                    tertiary = Color(0xFFD8C8EB), onTertiary = Color(0xFF30262A),
                    tertiaryContainer = Color(0xFF493E50), onTertiaryContainer = Color(0xFFF1E8F8),
                    background = Color(0xFF241B22), surface = Color(0xFF33252F),
                    surfaceVariant = Color(0xFF49313E), onSurface = Color(0xFFFFF3F5),
                    onSurfaceVariant = Color(0xFFE4CBD4), onBackground = Color(0xFFF5EDF0),
                    outline = Color(0xFFAC8997)
                ) else lightColorScheme(
                    primary = CasaPalette.Rose, onPrimary = Color.White,
                    primaryContainer = Color(0xFFF8E2E0), onPrimaryContainer = Color(0xFF49313E),
                    secondary = Color(0xFFE09A9F), onSecondary = Color(0xFF49313E),
                    secondaryContainer = CasaPalette.Peach, onSecondaryContainer = Color(0xFF49313E),
                    tertiary = Color(0xFFB78A78), onTertiary = Color(0xFF30262A),
                    tertiaryContainer = CasaPalette.Lavender, onTertiaryContainer = Color(0xFF49313E),
                    background = CasaPalette.Nude, surface = Color(0xFFFFFBF9),
                    surfaceVariant = Color(0xFFF8E2E0), onSurface = Color(0xFF49313E),
                    onSurfaceVariant = Color(0xFF806C76), onBackground = Color(0xFF30262A),
                    outline = Color(0xFFE7C9CD)
                )
            }
            SideEffect {
                val barColor = appColors.background
                val systemBarColor = android.graphics.Color.rgb((barColor.red * 255).toInt(), (barColor.green * 255).toInt(), (barColor.blue * 255).toInt())
                window.statusBarColor = systemBarColor
                window.navigationBarColor = systemBarColor
                WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = !darkTheme
                WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightNavigationBars = !darkTheme
            }
            MaterialTheme(colorScheme = appColors) {
                AuthGate(recoveryMode = recoveryMode, onRecoveryFinished = { recoveryMode = false }, sessionRefreshKey = authRefreshKey) { signOut ->
                    val prefs = getSharedPreferences("nossa_casa_auth", MODE_PRIVATE)
                    val biometricEnabled = prefs.getBoolean("biometric_enabled", false)
                    val recentPasswordAuth = prefs.getBoolean("recent_password_auth", false)
                    if (biometricEnabled && !biometricUnlocked && !recentPasswordAuth) {
                        BiometricLockScreen(
                            onUnlocked = { biometricUnlocked = true },
                            onContinueWithoutBiometric = {
                                // Biometric unlock is optional. Keep the authenticated Supabase
                                // session intact and let the user continue without disabling it.
                                prefs.edit().putBoolean("biometric_enabled", false).apply()
                                biometricUnlocked = true
                            }
                        )
                    } else {
                        biometricUnlocked = true
                        if (recentPasswordAuth) prefs.edit().remove("recent_password_auth").apply()
                        AdminModeGate(onSignOut = { biometricUnlocked = false; signOut() }) { onReturnToAdmin ->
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
                            },
                            pendingInviteToken = pendingInviteToken,
                            onInviteAccepted = { pendingInviteToken = null },
                            themeMode = themeMode,
                            onThemeChange = { selected ->
                                themeMode = selected
                                prefs.edit().putString("theme_mode", selected).apply()
                            },
                            paletteMode = paletteMode,
                            onPaletteChange = { selected ->
                                paletteMode = selected
                                prefs.edit().putString("palette_mode", selected).apply()
                            },
                            onReturnToAdmin = onReturnToAdmin
                        )
                        }
                    }
                }
            }
        }
    }
}

private enum class Tab(val label: String) { HOME("Início"), TASKS("Tarefas"), SHOP("Compras"), AGENDA("Agenda"), FINANCE("Finanças"), HABITS("Rotina"), CHAT("Chat"), USER("Usuário"), SETTINGS("Config.") }
internal data class HouseTask(val id: Int, val title: String, val done: Boolean = false, val remoteId: String? = null, val dueDate: String? = null, val priority: String = "normal", val assignedTo: String? = null, val completedBy: String? = null, val completedAt: String? = null)
internal data class CloudEntry(val id: String, val title: String, val isInCart: Boolean = false, val eventDate: String? = null, val eventTime: String? = null, val recurrence: String = "none", val customRecurrence: String? = null, val isReminder: Boolean = false, val reminderMinutesBefore: Int? = null)

internal fun stablePendingRemoteId(ownerId: String, localId: String): String =
    java.util.UUID.nameUUIDFromBytes((ownerId + ":" + localId).toByteArray(Charsets.UTF_8)).toString()

internal object PendingSyncGuard {
    private val inFlight = mutableSetOf<String>()
    @Synchronized fun tryBegin(id: String): Boolean {
        if (id in inFlight) return false
        inFlight.add(id)
        return true
    }
    @Synchronized fun finish(id: String) { inFlight.remove(id) }
    @Synchronized fun isInFlight(id: String): Boolean = id in inFlight
}

private suspend fun syncPendingEntries(
    context: Context,
    ownerId: String,
    repository: HouseholdRepository,
    tasks: MutableList<HouseTask>,
    shopping: MutableList<CloudEntry>,
    events: MutableList<CloudEntry>,
    expenses: MutableList<ExpenseDto>,
    habits: MutableList<HabitDto>,
    budgets: MutableList<BudgetDto>
) {
    PendingLocalStore.all(context, ownerId).forEach { pending ->
        if (!PendingSyncGuard.tryBegin(pending.id)) return@forEach
        try {
            when (pending.type) {
                "task" -> {
                    val saved = repository.addTask(stablePendingRemoteId(ownerId, pending.id), pending.title, pending.dueDate, pending.priority, pending.assignedTo)
                    val index = tasks.indexOfFirst { it.remoteId == pending.id }
                    if (index >= 0) tasks[index] = HouseTask(tasks[index].id, saved.title, saved.isDone, saved.id, saved.dueDate, saved.priority, saved.assignedTo, saved.completedBy, saved.completedAt)
                }
                "shopping" -> {
                    val saved = repository.addShoppingItem(stablePendingRemoteId(ownerId, pending.id), pending.title)
                    val index = shopping.indexOfFirst { it.id == pending.id }
                    if (index >= 0) {
                        val inCart = shopping[index].isInCart
                        shopping[index] = CloudEntry(saved.id, saved.title, inCart)
                        if (inCart) repository.setShoppingItemInCart(saved.id, true)
                    }
                }
                "event" -> {
                    val saved = repository.addEvent(stablePendingRemoteId(ownerId, pending.id), pending.title, pending.eventDate, pending.recurrence, pending.customRecurrence, pending.isReminder, pending.eventTime, pending.reminderMinutesBefore)
                    val index = events.indexOfFirst { it.id == pending.id }
                    if (index >= 0) events[index] = CloudEntry(saved.id, saved.title, eventDate = saved.eventDate, eventTime = saved.eventTime, recurrence = saved.recurrence, customRecurrence = saved.customRecurrence, isReminder = saved.isReminder, reminderMinutesBefore = saved.reminderMinutesBefore)
                    AgendaReminderNotifications.cancel(context, pending.id)
                    if (saved.isReminder && saved.eventDate != null && saved.eventTime != null && saved.reminderMinutesBefore != null) AgendaReminderNotifications.schedule(context, saved.id, saved.title, saved.eventDate, saved.eventTime, saved.recurrence, saved.reminderMinutesBefore, saved.customRecurrence)
                }
                "expense" -> {
                    val saved = repository.addExpense(stablePendingRemoteId(ownerId, pending.id), pending.title, pending.amountMinor, pending.category)
                    val index = expenses.indexOfFirst { it.id == pending.id }
                    if (index >= 0) expenses[index] = saved
                }
                "habit" -> {
                    val saved = repository.addHabit(stablePendingRemoteId(ownerId, pending.id), pending.title, pending.frequency)
                    val index = habits.indexOfFirst { it.id == pending.id }
                    if (index >= 0) habits[index] = saved
                }
                "budget" -> {
                    val saved = repository.addBudget(stablePendingRemoteId(ownerId, pending.id), pending.category, pending.amountMinor)
                    val index = budgets.indexOfFirst { it.id == pending.id }
                    if (index >= 0) budgets[index] = saved
                }
            }
            PendingLocalStore.remove(context, pending.id)
        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
            // Keep the durable local entry for the next synchronization attempt.
        } finally {
            PendingSyncGuard.finish(pending.id)
        }
    }
}

internal fun completedTaskCount(tasks: List<HouseTask>): Int = tasks.count { it.done }
internal fun nextTaskId(tasks: List<HouseTask>): Int = (tasks.maxOfOrNull { it.id } ?: 0) + 1

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NossaCasaApp(biometricEnabled: Boolean, onEnableBiometric: () -> Unit, onDisableBiometric: () -> Unit, onSignOut: () -> Unit, pendingInviteToken: String?, onInviteAccepted: () -> Unit, themeMode: String, onThemeChange: (String) -> Unit, paletteMode: String, onPaletteChange: (String) -> Unit, onReturnToAdmin: (() -> Unit)? = null) {
    var tab by remember { mutableStateOf(Tab.HOME) }
    var accountPurchaseTarget by remember { mutableStateOf<String?>(null) }
    val tabHistory = remember { mutableStateListOf<Tab>() }
    var lastNavigationAt by remember { mutableStateOf(0L) }

    // Ignore navigation bursts. Rapidly switching destinations can repeatedly
    // create and dispose complex screens while their asynchronous work is active.
    fun canNavigate(): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastNavigationAt < 350L) return false
        lastNavigationAt = now
        return true
    }

    fun navigateTo(destination: Tab) {
        if (destination != tab && canNavigate()) {
            if (tabHistory.lastOrNull() != tab) {
                if (tabHistory.size >= 20) tabHistory.removeAt(0)
                tabHistory.add(tab)
            }
            tab = destination
        }
    }

    BackHandler(enabled = tab != Tab.HOME || tabHistory.isNotEmpty()) {
        if (canNavigate()) {
            if (tabHistory.isNotEmpty()) tab = tabHistory.removeAt(tabHistory.lastIndex)
            else tab = Tab.HOME
        }
    }
    var biometricUiEnabled by remember { mutableStateOf(biometricEnabled) }
    val context = LocalContext.current
    val pendingOwnerId = SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty()
    val notificationScope = rememberCoroutineScope()
    val notificationRepository = remember { NotificationRepository() }
    LaunchedEffect(pendingOwnerId) {
        if (pendingOwnerId.isNotBlank() && PushNotifications.hasPermission(context)) {
            PushNotifications.syncToken(context, notificationRepository)
        }
    }
    val firstLaunchPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            notificationScope.launch { PushNotifications.syncToken(context, notificationRepository) }
        }
    }
    LaunchedEffect(pendingOwnerId) {
        if (pendingOwnerId.isNotBlank() && Build.VERSION.SDK_INT >= 33) {
            val pushPrefs = context.getSharedPreferences("nossa_casa_push", Context.MODE_PRIVATE)
            if (!pushPrefs.getBoolean("first_permission_prompted", false)) {
                pushPrefs.edit().putBoolean("first_permission_prompted", true).apply()
                firstLaunchPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    val shortcutPrefs = remember { context.getSharedPreferences("nossa_casa_ui", Context.MODE_PRIVATE) }
    var shortcuts by remember { mutableStateOf(shortcutPrefs.getStringSet("shortcuts", setOf("tasks", "shopping", "agenda"))?.toSet() ?: setOf("tasks", "shopping", "agenda")) }
    val repository = remember { HouseholdRepository() }
    // Serialize refreshes that replace the shared household state lists.
    val householdSyncMutex = remember { Mutex() }
    val tasks = remember { mutableStateListOf<HouseTask>() }
    val shopping = remember { mutableStateListOf<CloudEntry>() }
    val events = remember { mutableStateListOf<CloudEntry>() }
    val expenses = remember { mutableStateListOf<ExpenseDto>() }
    val budgets = remember { mutableStateListOf<BudgetDto>() }
    val habits = remember { mutableStateListOf<HabitDto>() }
    val completedHabits = remember { mutableStateListOf<String>() }
    var loading by remember { mutableStateOf(true) }
    var syncError by remember { mutableStateOf<String?>(null) }
    val homePrefs = remember { context.getSharedPreferences("nossa_casa_names", Context.MODE_PRIVATE) }
    var homeDisplayName by remember { mutableStateOf(homePrefs.getString("name_$pendingOwnerId", "") ?: "") }
    var profileNameLoaded by remember(pendingOwnerId) { mutableStateOf(false) }
    var householdPlan by remember { mutableStateOf("individual") }
    var unreadMessageCount by remember { mutableStateOf(0) }

    LaunchedEffect(pendingOwnerId, tab) {
        if (pendingOwnerId.isBlank() || tab == Tab.CHAT) return@LaunchedEffect
        while (true) {
            try {
                unreadMessageCount = ChatReadState.unreadCount(
                    context,
                    pendingOwnerId,
                    repository.loadChatMessages()
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                // Preserve the last known badge count during temporary network failures.
            }
            delay(5_000)
        }
    }

    LaunchedEffect(pendingOwnerId, pendingInviteToken) {
        homeDisplayName = homePrefs.getString("name_$pendingOwnerId", "") ?: ""
        if (pendingInviteToken.isNullOrBlank()) {
            runCatching { householdPlan = repository.loadHouseholdSummary().planCode }
            val remoteName = runCatching { repository.loadMyDisplayName() }.getOrNull()
            if (!remoteName.isNullOrBlank()) {
                homeDisplayName = remoteName
                homePrefs.edit().putString("name_$pendingOwnerId", remoteName).apply()
            }
            profileNameLoaded = true
        }
    }
    LaunchedEffect(pendingOwnerId, homeDisplayName, profileNameLoaded) {
        if (!profileNameLoaded || homeDisplayName.isBlank()) return@LaunchedEffect
        delay(800)
        runCatching { repository.saveMyDisplayName(homeDisplayName) }
    }

    LaunchedEffect(pendingInviteToken) {
        val token = pendingInviteToken
        if (!token.isNullOrBlank()) {
            try {
                val acceptance = repository.acceptInvite(token)
                val notice = if (acceptance == "joined") "Convite aceito. Você já faz parte da residência!" else "Cadastro confirmado! Sua indicação foi registrada. Você poderá entrar na residência quando houver uma vaga no plano."
                Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
                onInviteAccepted()
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                Toast.makeText(context, "Não foi possível aceitar o convite. Verifique se ele ainda está válido e pertence a este e-mail.", Toast.LENGTH_LONG).show()
                onInviteAccepted()
            }
        }
    }

    LaunchedEffect(pendingInviteToken) {
        if (!pendingInviteToken.isNullOrBlank()) return@LaunchedEffect
        PendingLocalStore.all(context, pendingOwnerId).forEach { pending ->
            when (pending.type) {
                "task" -> if (tasks.none { it.remoteId == pending.id }) tasks.add(0, HouseTask(nextTaskId(tasks), pending.title, false, pending.id, pending.dueDate, pending.priority, pending.assignedTo))
                "shopping" -> if (shopping.none { it.id == pending.id }) shopping.add(0, CloudEntry(pending.id, pending.title))
                "event" -> if (events.none { it.id == pending.id }) events.add(0, CloudEntry(pending.id, pending.title, eventDate = pending.eventDate, eventTime = pending.eventTime, recurrence = pending.recurrence, customRecurrence = pending.customRecurrence, isReminder = pending.isReminder, reminderMinutesBefore = pending.reminderMinutesBefore))
                "expense" -> if (expenses.none { it.id == pending.id }) expenses.add(0, ExpenseDto(pending.id, "", pending.title, pending.amountMinor, pending.category, java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()), false))
                "habit" -> if (habits.none { it.id == pending.id }) habits.add(0, HabitDto(pending.id, "", pending.title, pending.frequency, true))
                "budget" -> if (budgets.none { it.id == pending.id }) budgets.add(0, BudgetDto(pending.id, "", pending.category, java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date()), pending.amountMinor))
                "expense" -> if (expenses.none { it.id == pending.id }) expenses.add(0, ExpenseDto(pending.id, "", pending.title, pending.amountMinor, pending.category, java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()), false))
                "habit" -> if (habits.none { it.id == pending.id }) habits.add(0, HabitDto(pending.id, "", pending.title, pending.frequency, true))
                "budget" -> if (budgets.none { it.id == pending.id }) budgets.add(0, BudgetDto(pending.id, "", pending.category, java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date()), pending.amountMinor))
            }
        }
        try {
            householdSyncMutex.withLock {
            val remoteTasks = repository.loadTasks()
            val remoteShopping = repository.loadShopping()
            val remoteEvents = repository.loadEvents()
            val remoteExpenses = repository.loadExpenses()
            val remoteBudgets = repository.loadBudgets()
            val remoteHabits = repository.loadHabits()
            val remoteCompletedHabits = repository.loadCompletedHabitsToday()
            tasks.clear()
            remoteTasks.forEachIndexed { index, item ->
                tasks.add(HouseTask(index + 1, item.title, item.isDone, item.id, item.dueDate, item.priority, item.assignedTo, item.completedBy, item.completedAt))
            }
            shopping.clear()
            remoteShopping.forEach { shopping.add(CloudEntry(it.id, it.title, it.isInCart)) }
            events.clear()
            remoteEvents.forEach { event ->
                events.add(CloudEntry(event.id, event.title, eventDate = event.eventDate, eventTime = event.eventTime, recurrence = event.recurrence, customRecurrence = event.customRecurrence, isReminder = event.isReminder, reminderMinutesBefore = event.reminderMinutesBefore))
                if (event.isReminder && event.eventDate != null && event.eventTime != null && event.reminderMinutesBefore != null) AgendaReminderNotifications.schedule(context, event.id, event.title, event.eventDate, event.eventTime, event.recurrence, event.reminderMinutesBefore, event.customRecurrence)
            }
            expenses.clear()
            expenses.addAll(remoteExpenses)
            budgets.clear()
            budgets.addAll(remoteBudgets)
            habits.clear()
            habits.addAll(remoteHabits)
            completedHabits.clear()
            completedHabits.addAll(remoteCompletedHabits.map { it.habitId })
            PendingLocalStore.all(context, pendingOwnerId).forEach { pending ->
                when (pending.type) {
                    "task" -> if (tasks.none { it.remoteId == pending.id }) tasks.add(0, HouseTask(nextTaskId(tasks), pending.title, false, pending.id, pending.dueDate, pending.priority, pending.assignedTo))
                    "shopping" -> if (shopping.none { it.id == pending.id }) shopping.add(0, CloudEntry(pending.id, pending.title))
                    "event" -> if (events.none { it.id == pending.id }) events.add(0, CloudEntry(pending.id, pending.title, eventDate = pending.eventDate, eventTime = pending.eventTime, recurrence = pending.recurrence, customRecurrence = pending.customRecurrence, isReminder = pending.isReminder, reminderMinutesBefore = pending.reminderMinutesBefore))
                    "expense" -> if (expenses.none { it.id == pending.id }) expenses.add(0, ExpenseDto(pending.id, "", pending.title, pending.amountMinor, pending.category, java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()), false))
                    "habit" -> if (habits.none { it.id == pending.id }) habits.add(0, HabitDto(pending.id, "", pending.title, pending.frequency, true))
                    "budget" -> if (budgets.none { it.id == pending.id }) budgets.add(0, BudgetDto(pending.id, "", pending.category, java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date()), pending.amountMinor))
                }
            }
            syncPendingEntries(context, pendingOwnerId, repository, tasks, shopping, events, expenses, habits, budgets)
            }
        } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) {
            syncError = "Não foi possível sincronizar os dados agora. Tente novamente em instantes."
        } finally {
            loading = false
        }
    }

    // Keep the shared household view fresh while the app is open.
    LaunchedEffect(pendingInviteToken) {
        if (!pendingInviteToken.isNullOrBlank()) return@LaunchedEffect
        while (true) {
            delay(30_000)
            try {
                householdSyncMutex.withLock {
                val remoteTasks = repository.loadTasks()
                val remoteShopping = repository.loadShopping()
                val remoteEvents = repository.loadEvents()
                val remoteExpenses = repository.loadExpenses()
                val remoteBudgets = repository.loadBudgets()
                val remoteHabits = repository.loadHabits()
                val remoteCompletedHabits = repository.loadCompletedHabitsToday()
                tasks.clear()
                remoteTasks.forEachIndexed { index, item ->
                    tasks.add(HouseTask(index + 1, item.title, item.isDone, item.id, item.dueDate, item.priority, item.assignedTo, item.completedBy, item.completedAt))
                }
                shopping.clear()
                remoteShopping.forEach { shopping.add(CloudEntry(it.id, it.title, it.isInCart)) }
                events.clear()
                remoteEvents.forEach { event ->
                    events.add(CloudEntry(event.id, event.title, eventDate = event.eventDate, eventTime = event.eventTime, recurrence = event.recurrence, customRecurrence = event.customRecurrence, isReminder = event.isReminder, reminderMinutesBefore = event.reminderMinutesBefore))
                    if (event.isReminder && event.eventDate != null && event.eventTime != null && event.reminderMinutesBefore != null) AgendaReminderNotifications.schedule(context, event.id, event.title, event.eventDate, event.eventTime, event.recurrence, event.reminderMinutesBefore, event.customRecurrence)
                }
                expenses.clear()
                expenses.addAll(remoteExpenses)
                budgets.clear()
                budgets.addAll(remoteBudgets)
                habits.clear()
                habits.addAll(remoteHabits)
                completedHabits.clear()
                completedHabits.addAll(remoteCompletedHabits.map { it.habitId })
                PendingLocalStore.all(context, pendingOwnerId).forEach { pending ->
                    when (pending.type) {
                        "task" -> if (tasks.none { it.remoteId == pending.id }) tasks.add(0, HouseTask(nextTaskId(tasks), pending.title, false, pending.id, pending.dueDate, pending.priority, pending.assignedTo))
                        "shopping" -> if (shopping.none { it.id == pending.id }) shopping.add(0, CloudEntry(pending.id, pending.title))
                        "event" -> if (events.none { it.id == pending.id }) events.add(0, CloudEntry(pending.id, pending.title, eventDate = pending.eventDate, eventTime = pending.eventTime, recurrence = pending.recurrence, customRecurrence = pending.customRecurrence, isReminder = pending.isReminder, reminderMinutesBefore = pending.reminderMinutesBefore))
                        "expense" -> if (expenses.none { it.id == pending.id }) expenses.add(0, ExpenseDto(pending.id, "", pending.title, pending.amountMinor, pending.category, java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()), false))
                        "habit" -> if (habits.none { it.id == pending.id }) habits.add(0, HabitDto(pending.id, "", pending.title, pending.frequency, true))
                        "budget" -> if (budgets.none { it.id == pending.id }) budgets.add(0, BudgetDto(pending.id, "", pending.category, java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date()), pending.amountMinor))
                    }
                }
                syncPendingEntries(context, pendingOwnerId, repository, tasks, shopping, events, expenses, habits, budgets)
                }
                syncError = null
            } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) {
                syncError = "A sincronização está temporariamente indisponível."
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (tab == Tab.SETTINGS || tab == Tab.USER || tab == Tab.CHAT) IconButton(onClick = { navigateTo(Tab.HOME) }) { Icon(Icons.Default.ArrowBack, contentDescription = "Voltar") }
                },
                actions = {
                    if (tab != Tab.SETTINGS && tab != Tab.USER && tab != Tab.CHAT) {
                        IconButton(onClick = { navigateTo(Tab.USER) }) { Icon(Icons.Default.Person, contentDescription = "Usuário") }
                        IconButton(onClick = { navigateTo(Tab.CHAT) }) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.ChatBubbleOutline, contentDescription = "Conversa da casa")
                                if (unreadMessageCount > 0) {
                                    Surface(
                                        modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp),
                                        shape = CircleShape,
                                        color = Color(0xFFD32F2F),
                                        contentColor = Color.White
                                    ) {
                                        Text(
                                            if (unreadMessageCount > 99) "99+" else unreadMessageCount.toString(),
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(onClick = { navigateTo(Tab.SETTINGS) }) { Icon(Icons.Default.Settings, contentDescription = "Configurações") }
                    } else if (tab == Tab.CHAT) {
                        IconButton(onClick = { navigateTo(Tab.USER) }) { Icon(Icons.Default.Person, contentDescription = "Usuário") }
                        IconButton(onClick = { navigateTo(Tab.SETTINGS) }) { Icon(Icons.Default.Settings, contentDescription = "Configurações") }
                    }
                },
                title = {
                    if (tab == Tab.SETTINGS) Text("Configurações", fontWeight = FontWeight.Bold)
                    else if (tab == Tab.USER) Text("Usuário", fontWeight = FontWeight.Bold)
                    else if (tab == Tab.CHAT) Text("Conversa da casa", fontWeight = FontWeight.Bold)
                    else Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), modifier = Modifier.size(34.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Home, contentDescription = "Nossa Casa", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp)) }
                        }
                        Spacer(Modifier.width(9.dp))
                        Column {
                            Text("Nossa Casa", fontWeight = FontWeight.Bold)
                            Text("Pequenas tarefas, vida mais leve", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (tab != Tab.SETTINGS && tab != Tab.USER && tab != Tab.CHAT) NavigationBar {
                Tab.entries.filter { it != Tab.SETTINGS && it != Tab.USER && it != Tab.CHAT }.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { navigateTo(item) },
                        icon = {
                            Icon(when (item) {
                                Tab.HOME -> Icons.Default.Home
                                Tab.TASKS -> Icons.Default.CheckCircle
                                Tab.SHOP -> Icons.Default.ShoppingCart
                                Tab.AGENDA -> Icons.Default.CalendarMonth
                                Tab.FINANCE -> Icons.Default.AccountBalanceWallet
                                Tab.HABITS -> Icons.Default.Repeat
                                Tab.CHAT -> Icons.Default.ChatBubbleOutline
                                Tab.USER -> Icons.Default.Person
                                Tab.SETTINGS -> Icons.Default.Settings
                            }, contentDescription = item.label)
                        },
                        label = { Text(item.label) }
                    )
                }
            }
        }
    ) { padding ->
        Surface(Modifier.fillMaxSize().padding(padding), color = MaterialTheme.colorScheme.background) {
            Column {
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                when (tab) {
                    Tab.HOME -> HomeScreen(tasks, shortcuts, homeDisplayName, { navigateTo(Tab.TASKS) }, { navigateTo(Tab.SHOP) }, { navigateTo(Tab.AGENDA) })
                    Tab.TASKS -> TasksScreen(tasks, repository)
                    Tab.SHOP -> ShoppingScreen(shopping, repository)
                    Tab.AGENDA -> AgendaScreen(events, repository)
                    Tab.FINANCE -> FinanceScreen(expenses, budgets, repository) { accountPurchaseTarget = "Histórico financeiro"; navigateTo(Tab.USER) }
                    Tab.HABITS -> HabitsScreen(habits, completedHabits, repository)
                    Tab.CHAT -> ChatScreen(repository) { unreadMessageCount = it }
                    Tab.SETTINGS -> SettingsScreen(themeMode, onThemeChange, paletteMode, onPaletteChange, biometricUiEnabled, { enabled -> biometricUiEnabled = enabled; if (enabled) onEnableBiometric() else onDisableBiometric() }, shortcuts, { key, checked -> shortcuts = if (checked) shortcuts + key else shortcuts - key; shortcutPrefs.edit().putStringSet("shortcuts", shortcuts).apply() }, homeDisplayName, if (householdPlan == "individual") "Como você quer ser chamado?" else "Como a família deseja ser chamada?", { value -> homeDisplayName = value; homePrefs.edit().putString("name_$pendingOwnerId", value).apply() }, onSignOut)
                    Tab.USER -> UserScreen(repository, onSignOut, accountPurchaseTarget, onReturnToAdmin) { accountPurchaseTarget = null }
                }
            }
        }
    }
}

@Composable
private fun UserScreen(repository: HouseholdRepository, onSignOut: () -> Unit, initialPurchaseTarget: String?, onReturnToAdmin: (() -> Unit)?, onPurchaseTargetConsumed: () -> Unit) {
    val context = LocalContext.current
    val currentUserId = SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty()
    val notificationRepository = remember { NotificationRepository() }
    LaunchedEffect(currentUserId) {
        if (currentUserId.isNotBlank()) PushNotifications.syncToken(context, notificationRepository)
    }
    val currentEmail = SupabaseProvider.client.auth.currentUserOrNull()?.email.orEmpty()
    val scope = rememberCoroutineScope()
    var household by remember { mutableStateOf<HouseholdSummaryDto?>(null) }
    val invites = remember { mutableStateListOf<HouseholdInviteDto>() }
    val members = remember { mutableStateListOf<HouseholdMemberDto>() }
    var pendingMemberAction by remember { mutableStateOf<Pair<HouseholdMemberDto, Boolean>?>(null) }
    var memberActionBusy by remember { mutableStateOf(false) }
    var emailDraft by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf<String?>(null) }
    var joinCodeDraft by remember { mutableStateOf("") }
    var joinCodeMessage by remember { mutableStateOf<String?>(null) }
    var inviteDialogStep by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var showSeatPurchaseDialog by remember { mutableStateOf(false) }
    var purchaseTarget by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(initialPurchaseTarget) {
        if (!initialPurchaseTarget.isNullOrBlank()) {
            purchaseTarget = initialPurchaseTarget
            onPurchaseTargetConsumed()
        }
    }
    var paymentBusy by remember { mutableStateOf(false) }
    var paymentError by remember { mutableStateOf<String?>(null) }
    val playProductDetails = remember { mutableStateMapOf<String, ProductDetails>() }
    val processingPurchaseTokens = remember { mutableSetOf<String>() }
    var billingReady by remember { mutableStateOf(false) }
    val storeCatalogRepository = remember { StoreCatalogRepository() }
    var activeStoreProductIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(household?.id) {
        activeStoreProductIds = if (household != null) {
            runCatching { storeCatalogRepository.loadActiveGooglePlayProductIds() }.getOrDefault(emptySet())
        } else emptySet()
    }

    fun processGooglePlayPurchase(purchase: Purchase) {
        if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
            paymentBusy = false
            paymentError = "A compra ainda está pendente na Google Play. O acesso será liberado após a confirmação."
            return
        }
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return
        val productId = purchase.products.firstOrNull() ?: return
        if (productId !in GooglePlayBillingManager.SUPPORTED_PRODUCT_IDS) return
        if (!processingPurchaseTokens.add(purchase.purchaseToken)) return
        val householdId = household?.id
        if (householdId.isNullOrBlank()) {
            processingPurchaseTokens.remove(purchase.purchaseToken)
            paymentBusy = false
            paymentError = "Não foi possível identificar a residência desta compra."
            return
        }
        paymentBusy = true
        scope.launch {
            try {
                val verification = repository.verifyGooglePlayPurchase(
                    householdId = householdId,
                    productId = productId,
                    purchaseToken = purchase.purchaseToken
                )
                household = repository.loadHouseholdSummary()
                members.clear()
                members.addAll(repository.loadHouseholdMembers(household!!.id))
                invites.clear()
                invites.addAll(repository.loadHouseholdInvites(household!!.id))
                paymentError = null
                message = if (productId == "nossa_casa_finance_insights") {
                    "Histórico financeiro liberado!"
                } else if (verification == "verified_acknowledgement_pending") {
                    "Compra validada e acesso liberado. A Google Play ainda está finalizando a confirmação."
                } else {
                    "Compra confirmada! Seu plano foi atualizado."
                }
                purchaseTarget = null
            } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) {
                paymentError = error.message ?: "Não foi possível validar a compra. Tente novamente."
            } finally {
                paymentBusy = false
                processingPurchaseTokens.remove(purchase.purchaseToken)
            }
        }
    }

    val billingManager = remember(context) {
        GooglePlayBillingManager(
            context = context,
            onProductsLoaded = { result, details ->
                billingReady = result.responseCode == BillingClient.BillingResponseCode.OK
                playProductDetails.clear()
                details.forEach { playProductDetails[it.productId] = it }
                if (!billingReady) {
                    paymentError = "Não foi possível conectar à Google Play. Verifique sua conexão e tente novamente."
                }
            },
            onRestoredPurchases = { result, purchases ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    purchases.forEach(::processGooglePlayPurchase)
                }
            },
            onPurchaseEvents = { result, purchases ->
                when (result.responseCode) {
                    BillingClient.BillingResponseCode.OK -> purchases.orEmpty().forEach(::processGooglePlayPurchase)
                    BillingClient.BillingResponseCode.USER_CANCELED -> {
                        paymentBusy = false
                        paymentError = null
                    }
                    BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                        paymentBusy = false
                        paymentError = "Esta compra já existe. Atualizando os acessos da conta."
                    }
                    else -> {
                        paymentBusy = false
                        paymentError = "A Google Play não concluiu a compra. Tente novamente."
                    }
                }
            },
            onDisconnected = { billingReady = false }
        )
    }

    DisposableEffect(billingManager, household?.id) {
        if (household != null) billingManager.connect()
        onDispose { billingManager.close() }
    }
    val isAdmin = household?.ownerUserId == currentUserId

    LaunchedEffect(Unit) {
        try {
            val summary = repository.loadHouseholdSummary()
            household = summary
            invites.clear()
            invites.addAll(repository.loadHouseholdInvites(summary.id))
            members.clear()
            members.addAll(repository.loadHouseholdMembers(summary.id))
            inviteCode = repository.loadMyInviteCode()
        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
            message = "Não foi possível carregar os dados da conta."
        } finally { loading = false }
    }

    pendingMemberAction?.let { action ->
        val member = action.first
        val shouldBlock = action.second
        val memberName = member.displayName?.takeIf { it.isNotBlank() } ?: "Integrante"
        NossaCasaAlertDialog(
            onDismissRequest = { if (!memberActionBusy) pendingMemberAction = null },
            title = { Text(if (shouldBlock) "Bloquear integrante?" else "Excluir integrante?") },
            text = {
                Text(
                    if (shouldBlock) {
                        "$memberName será removido e bloqueado. Para voltar à residência, precisará receber um novo convite por e-mail enviado pelo administrador."
                    } else {
                        "$memberName será removido da residência, mas poderá entrar novamente usando o código de convite. Será necessário compartilhar o código novamente."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !memberActionBusy,
                    onClick = {
                        memberActionBusy = true
                        scope.launch {
                            try {
                                if (shouldBlock) repository.blockHouseholdMember(household!!.id, member.userId)
                                else repository.removeHouseholdMember(household!!.id, member.userId)
                                members.removeAll { it.userId == member.userId }
                                message = if (shouldBlock) "Integrante bloqueado e removido." else "Integrante removido. Ele poderá retornar pelo código de convite."
                            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                                message = if (shouldBlock) "Não foi possível bloquear este integrante." else "Não foi possível excluir este integrante."
                            } finally {
                                memberActionBusy = false
                                pendingMemberAction = null
                            }
                        }
                    }
                ) { Text(if (memberActionBusy) "Aguarde…" else if (shouldBlock) "Bloquear" else "Excluir") }
            },
            dismissButton = {
                TextButton(enabled = !memberActionBusy, onClick = { pendingMemberAction = null }) { Text("Cancelar") }
            }
        )
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Minha conta", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Conta conectada", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(currentEmail.ifBlank { "E-mail não disponível" }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Meu código de convite", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Compartilhe este código para que alguém solicite entrada na sua residência.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(inviteCode ?: "Gerando código…", modifier = Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    IconButton(enabled = !inviteCode.isNullOrBlank(), onClick = {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Código Nossa Casa", inviteCode))
                        message = "Código copiado."
                    }) { Icon(Icons.Default.ContentCopy, contentDescription = "Copiar código") }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Entrar em uma família", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = joinCodeDraft, onValueChange = { joinCodeDraft = it.uppercase().take(5); joinCodeMessage = null }, label = { Text("Código de 5 caracteres") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (joinCodeMessage != null) {
                    Text(joinCodeMessage!!, color = if (joinCodeMessage!!.contains("entrou") || joinCodeMessage!!.contains("Solicitação registrada")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(enabled = !busy && joinCodeDraft.length == 5, onClick = {
                    busy = true
                    joinCodeMessage = null
                    scope.launch {
                        try {
                            val result = repository.joinHouseholdByInviteCode(joinCodeDraft)
                            joinCodeMessage = if (result == "joined") "Você entrou na residência!" else "Solicitação registrada. O responsável poderá adicionar você quando houver vaga."
                            joinCodeDraft = ""
                            val refreshed = repository.loadHouseholdSummary()
                            household = refreshed
                            members.clear(); members.addAll(repository.loadHouseholdMembers(refreshed.id))
                        } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) {
                            joinCodeMessage = when {
                                error.message?.contains("member_blocked_requires_owner_email_invite", true) == true -> "Sua entrada foi bloqueada. Peça ao responsável que envie um novo convite por e-mail."
                                error.message?.contains("invite_code_not_found", true) == true -> "Código não encontrado. Confira os cinco caracteres."
                                else -> "Não foi possível usar este código. Verifique e tente novamente."
                            }
                        } finally { busy = false }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Verificando…" else "Usar código") }
            }
        }
        if (loading) {
            CircularProgressIndicator()
        } else if (household != null) {
            Text("Planos e assinatura", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Residência: " + household!!.name, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Escolha o nível de organização que acompanha o tamanho da sua casa.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            val currentPlanCode = household!!.planCode.lowercase()
            val planOptions = listOf(
                listOf("individual", "Individual", "Grátis", "—", "1 pessoa", "Tarefas, compras, agenda, hábitos e finanças para uso individual."),
                listOf("casal", "Casal", "R$ 12,90", "R$ 129,00", "Até 2 pessoas", "Organização compartilhada, divisão de contas, tarefas, compras, agenda e rotina."),
                listOf("familia", "Família", "R$ 19,90", "R$ 199,00", "Até 4 pessoas", "Tudo do Casal, com espaço para a família organizar a casa em conjunto.")
            )
            planOptions.forEach { plan ->
                val code = plan[0]
                val title = plan[1]
                val monthlyPrice = plan[2]
                val annualPrice = plan[3]
                val capacity = plan[4]
                val benefits = plan[5]
                val current = currentPlanCode == code
                val storeProductId = when (code) { "casal" -> "nossacasa_casal"; "familia" -> "nossacasa_familia"; else -> "" }
                val monthlyCatalogId = when (code) { "casal" -> "nc_casal_monthly"; "familia" -> "nc_familia_monthly"; else -> "" }
                val annualCatalogId = when (code) { "casal" -> "nc_casal_yearly"; "familia" -> "nc_familia_yearly"; else -> "" }
                val storeDetails = playProductDetails[storeProductId]
                val monthlyAvailable = code != "individual" && monthlyCatalogId in activeStoreProductIds && storeDetails?.subscriptionOfferDetails.orEmpty().any { it.basePlanId == "mensal" }
                val annualAvailable = code != "individual" && annualCatalogId in activeStoreProductIds && storeDetails?.subscriptionOfferDetails.orEmpty().any { it.basePlanId == "anual" }
                Card(colors = CardDefaults.cardColors(containerColor = if (current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), border = androidx.compose.foundation.BorderStroke(if (current) 1.5.dp else 1.dp, if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(capacity, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (current) Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(50)) { Text("PLANO ATUAL", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold) }
                        }
                        if (code == "individual") {
                            Text(monthlyPrice, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text("Sem cobrança e sem prazo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) { Text("MENSAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold); Text(monthlyPrice + "/mês", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) { Text("ANUAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold); Text(annualPrice + "/ano", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary); Text("12 meses pelo preço de 10", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                            Text(if (code == "casal") "Economize R$ 25,80 no plano anual." else "Economize R$ 39,80 no plano anual.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold)
                        }
                        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(benefits, style = MaterialTheme.typography.bodyMedium)
                        if (code == "individual") { Text(if (current) "Você está usando o plano gratuito." else "Plano gratuito disponível para uma pessoa.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        else {
                            val canStartPurchase = isAdmin && currentPlanCode == "individual"
                            Button(enabled = canStartPurchase && monthlyAvailable, onClick = { purchaseTarget = title + " mensal" }, modifier = Modifier.fillMaxWidth()) { Text(if (current) "Plano atual" else if (monthlyAvailable) "Assinar mensal" else "Mensal • aguardando Google Play") }
                            OutlinedButton(enabled = canStartPurchase && annualAvailable, onClick = { purchaseTarget = title + " anual" }, modifier = Modifier.fillMaxWidth()) { Text(if (annualAvailable) "Assinar anual" else "Anual • aguardando Google Play") }
                            if (!isAdmin) Text("Somente o administrador pode contratar ou alterar o plano.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else if (currentPlanCode != "individual" && !current) Text("A troca de plano ficará disponível quando a contratação pela Google Play estiver configurada.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else if (!monthlyAvailable || !annualAvailable) Text("Os valores e benefícios já estão preparados. A contratação será liberada depois que os produtos forem cadastrados e publicados na Google Play.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (currentPlanCode != "individual") {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("Integrante adicional", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("R$ 5,90 por mês para cada vaga extra.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text("Cada assinatura adicional libera mais uma vaga enquanto estiver ativa. Também ficará disponível após a configuração da Google Play.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(enabled = isAdmin && "nc_extra_member_monthly" in activeStoreProductIds && playProductDetails["nossacasa_integrante_adicional"]?.subscriptionOfferDetails.orEmpty().any { it.basePlanId == "mensal" }, onClick = { purchaseTarget = "Integrante adicional" }, modifier = Modifier.fillMaxWidth()) { Text("Adicionar integrante") }
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Integrantes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(if (isAdmin) "Como administrador, você pode convidar e remover integrantes." else "Somente o administrador pode gerenciar convites.")
                    Text("Pessoas na residência", fontWeight = FontWeight.SemiBold)
                    members.forEach { member ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (member.userId == currentUserId) "Você" else member.displayName?.takeIf { it.isNotBlank() } ?: "Nome não informado",
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (member.role == "admin") "Administrador" else "Integrante",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isAdmin && member.userId != currentUserId && member.role != "admin") {
                                Column(horizontalAlignment = Alignment.End) {
                                    TextButton(enabled = !memberActionBusy, onClick = { pendingMemberAction = member to false }) { Text("Excluir") }
                                    TextButton(enabled = !memberActionBusy, onClick = { pendingMemberAction = member to true }) { Text("Bloquear") }
                                }
                            }
                        }
                    }
                    if (isAdmin) {
                        if (household!!.planCode == "individual") Text("Convide pessoas para conhecer o Nossa Casa. No plano gratuito, elas poderão criar conta e usar o aplicativo, mas só entrarão nesta residência quando houver uma vaga disponível em um plano compartilhado.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(
                            value = emailDraft,
                            onValueChange = { emailDraft = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("E-mail do convidado") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Email)
                        )
                        Button(
                            enabled = !busy && android.util.Patterns.EMAIL_ADDRESS.matcher(emailDraft.trim()).matches(),
                            onClick = { inviteDialogStep = 1 },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Convidar por e-mail") }
                        OutlinedButton(
                            enabled = !busy,
                            onClick = {
                                busy = true
                                scope.launch {
                                    try {
                                        val capacity = repository.loadHouseholdCapacity(household!!.id)
                                        if (capacity.availableSeats <= 0) { showSeatPurchaseDialog = true; return@launch }
                                        val invite = repository.createLinkInvite(household!!.id)
                                        val shareText = "Você foi convidado para conhecer o Nossa Casa! Baixe o aplicativo e use este código de indicação: ${invite.inviteToken}\nOu abra: nossacasa://invite?token=${invite.inviteToken}\nA entrada na residência depende de vaga disponível no plano."
                                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(android.content.Intent.createChooser(send, "Compartilhar convite"))
                                        message = "Link de convite criado. Ele expira em 7 dias."
                                        invites.clear()
                                        invites.addAll(repository.loadHouseholdInvites(household!!.id))
                                    } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) {
                                        message = inviteFailureMessage(error, household?.planCode ?: "individual")
                                    } finally { busy = false }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Criar link de convite") }
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text("Traga mais gente para o Nossa Casa", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                if (household!!.planCode == "individual") {
                                    Text("Conheça os planos Casal e Família para compartilhar a organização da casa e liberar vagas para novos integrantes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Button(onClick = { purchaseTarget = "Casal mensal" }, modifier = Modifier.fillMaxWidth()) { Text("Ver planos e valores") }
                                } else {
                                    Text("Sua residência já tem um plano compartilhado. Para ampliar o limite, adicione mais um integrante por R$ 5,90/mês.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Button(onClick = { purchaseTarget = "Integrante adicional" }, modifier = Modifier.fillMaxWidth()) { Text("Adquirir +1 Acesso") }
                                }
                            }
                        }
                        if (invites.isNotEmpty()) {
                            Text("Convites e indicações", fontWeight = FontWeight.SemiBold)
                            invites.forEach { invite ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(invite.invitedEmail ?: if (invite.status == "registered") "Indicação registrada • usuário ${invite.acceptedBy?.take(8) ?: "confirmado"}" else "Link compartilhável")
                                        Text(if (invite.status == "registered") "Aguardando vaga no plano" else "Expira: " + invite.expiresAt.take(10), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (invite.status == "registered" && isAdmin) {
                                            TextButton(onClick = {
                                                scope.launch {
                                                    try {
                                                        repository.approveHouseholdReferral(invite.id)
                                                        members.clear(); members.addAll(repository.loadHouseholdMembers(household!!.id))
                                                        invites.clear(); invites.addAll(repository.loadHouseholdInvites(household!!.id))
                                                        message = "Indicação aprovada. Integrante adicionado à residência."
                                                    } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Ainda não há vaga disponível neste plano." }
                                                }
                                            }) { Text("Adicionar à família") }
                                        }
                                    }
                                    if (invite.status == "pending") TextButton(onClick = {
                                        scope.launch {
                                            try {
                                                repository.revokeInvite(invite.id)
                                                invites.removeAll { it.id == invite.id }
                                                message = "Convite cancelado."
                                            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Não foi possível cancelar o convite." }
                                        }
                                    }) { Text("Cancelar") }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (inviteDialogStep == 1) {
            NossaCasaAlertDialog(
                onDismissRequest = { if (!busy) inviteDialogStep = 0 },
                title = { Text("Essa pessoa terá acesso à sua família?") },
                text = { Text("Escolha se o e-mail será apenas um convite para conhecer o aplicativo ou se dará acesso à sua residência.") },
                confirmButton = { TextButton(enabled = !busy, onClick = {
                    inviteDialogStep = 0
                    busy = true
                    scope.launch {
                        try {
                            repository.sendAppIntroEmail(emailDraft.trim())
                            emailDraft = ""
                            message = "Pronto, seu convite foi enviado!"
                            delay(5000)
                            if (message == "Pronto, seu convite foi enviado!") message = null
                        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                            message = "Não foi possível enviar o convite de apresentação. O serviço de e-mail precisa estar configurado."
                        } finally { busy = false }
                    }
                }) { Text("Não") } },
                dismissButton = { TextButton(enabled = !busy, onClick = { inviteDialogStep = 2 }) { Text("Sim") } }
            )
        }
        if (inviteDialogStep == 2) {
            NossaCasaAlertDialog(
                onDismissRequest = { if (!busy) inviteDialogStep = 1 },
                title = { Text("Tem certeza?") },
                text = { Text("Este convite permitirá que a pessoa solicite entrada na sua família usando o código de convite.") },
                confirmButton = { TextButton(enabled = !busy, onClick = {
                    inviteDialogStep = 0
                    busy = true
                    scope.launch {
                        try {
                            val capacity = repository.loadHouseholdCapacity(household!!.id)
                            if (capacity.availableSeats <= 0) { showSeatPurchaseDialog = true; return@launch }
                            repository.sendEmailInvite(household!!.id, emailDraft.trim(), inviteCode.orEmpty())
                            emailDraft = ""
                            invites.clear()
                            invites.addAll(repository.loadHouseholdInvites(household!!.id))
                            message = "Pronto, seu convite foi enviado!"
                            delay(5000)
                            if (message == "Pronto, seu convite foi enviado!") message = null
                        } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) {
                            message = inviteFailureMessage(error, household?.planCode ?: "individual")
                        } finally { busy = false }
                    }
                }) { Text("Sim") } },
                dismissButton = { TextButton(enabled = !busy, onClick = { inviteDialogStep = 1 }) { Text("Não") } }
            )
        }
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        if (showSeatPurchaseDialog) {
            NossaCasaAlertDialog(
                onDismissRequest = { showSeatPurchaseDialog = false },
                title = { Text("Limite de integrantes atingido") },
                text = {
                    if (household?.planCode == "individual") {
                        Text("O plano Gratuito é individual. Para compartilhar a residência, escolha o plano Casal ou Família.")
                    } else {
                        Text("Todas as vagas do plano ${household?.planCode ?: ""} estão ocupadas. Para convidar mais uma pessoa, adicione 1 integrante por R$ 5,90/mês.")
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showSeatPurchaseDialog = false
                        purchaseTarget = if (household?.planCode == "individual") "Casal mensal" else "Integrante adicional"
                    }) { Text(if (household?.planCode == "individual") "Ver planos" else "Continuar para compra") }
                },
                dismissButton = { TextButton(onClick = { showSeatPurchaseDialog = false }) { Text("Agora não") } }
            )
        }
        if (purchaseTarget != null) {
            val target = purchaseTarget!!
            val productId = when (target) {
                "Casal mensal", "Casal anual" -> "nossacasa_casal"
                "Família mensal", "Família anual" -> "nossacasa_familia"
                "Integrante adicional" -> "nossacasa_integrante_adicional"
                else -> "nossa_casa_finance_insights"
            }
            val basePlanId = when (target) {
                "Casal mensal", "Família mensal", "Integrante adicional" -> "mensal"
                "Casal anual", "Família anual" -> "anual"
                else -> null
            }
            val internalProductId = when (target) {
                "Casal mensal" -> "nc_casal_monthly"
                "Casal anual" -> "nc_casal_yearly"
                "Família mensal" -> "nc_familia_monthly"
                "Família anual" -> "nc_familia_yearly"
                "Integrante adicional" -> "nc_extra_member_monthly"
                else -> "nossa_casa_finance_insights"
            }
            val productActive = internalProductId in activeStoreProductIds
            val productDetails = playProductDetails[productId]
            val subscriptionOffer = if (basePlanId != null) {
                productDetails?.subscriptionOfferDetails?.firstOrNull { it.basePlanId == basePlanId && it.offerId == null }
                    ?: productDetails?.subscriptionOfferDetails?.firstOrNull { it.basePlanId == basePlanId }
            } else null
            val fallbackPrice = when (target) {
                "Casal mensal" -> "R$ 12,90/mês"
                "Casal anual" -> "R$ 129,00/ano"
                "Família mensal" -> "R$ 19,90/mês"
                "Família anual" -> "R$ 199,00/ano"
                "Integrante adicional" -> "R$ 5,90/mês"
                else -> "R$ 9,90"
            }
            val storePrice = if (basePlanId != null) {
                subscriptionOffer?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice ?: fallbackPrice
            } else {
                productDetails?.oneTimePurchaseOfferDetailsList?.firstOrNull()?.formattedPrice ?: fallbackPrice
            }
            val billingDescription = when (basePlanId) {
                "mensal" -> "Cobrança recorrente mensal pela Google Play. A renovação e o cancelamento são gerenciados pela loja."
                "anual" -> "Cobrança recorrente anual pela Google Play. O plano dá acesso por 12 meses pelo preço de 10 mensalidades."
                else -> "Compra única pela Google Play, sem renovação automática."
            }
            NossaCasaAlertDialog(
                onDismissRequest = { if (!paymentBusy) purchaseTarget = null },
                shape = RoundedCornerShape(28.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (basePlanId == null) "Compra pela Google Play" else "Assinatura pela Google Play")
                        Text("$target • $storePrice", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                },
                text = {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(target, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(storePrice, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text(billingDescription, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(
                            "O acesso só será liberado depois que o servidor confirmar a compra diretamente com a Google Play.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!isAdmin) {
                            Text("Somente o administrador da residência pode contratar ou alterar o plano.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        } else if (!billingReady) {
                            Text("Conectando à Google Play…", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        } else if (!productActive) {
                            Text("Este produto ainda não foi habilitado no catálogo do servidor. Nenhuma cobrança será iniciada.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        } else if (productDetails == null) {
                            Text("Este produto ainda não está disponível na Google Play. A configuração do produto e do plano básico precisa ser concluída na Play Console.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        } else if (basePlanId != null && subscriptionOffer == null) {
                            Text("O plano mensal/anual ainda não foi publicado ou não está disponível para esta conta na Google Play.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        if (paymentError != null) Text(paymentError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !paymentBusy && isAdmin && billingReady && productActive && productDetails != null &&
                            (basePlanId == null || subscriptionOffer != null),
                        onClick = {
                            val activity = context.findActivity()
                            val userId = SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty()
                            if (activity == null || userId.isBlank()) {
                                paymentError = "Não foi possível identificar a conta conectada neste aparelho."
                                return@Button
                            }
                            paymentBusy = true
                            paymentError = null
                            val accountId = obfuscatedPlayAccountId(userId)
                            val result = if (basePlanId != null) {
                                billingManager.launchSubscriptionPurchase(
                                    activity = activity,
                                    productDetails = productDetails!!,
                                    basePlanId = basePlanId,
                                    obfuscatedAccountId = accountId
                                )
                            } else {
                                billingManager.launchPurchase(
                                    activity = activity,
                                    productDetails = productDetails!!,
                                    obfuscatedAccountId = accountId
                                )
                            }
                            if (result == null) {
                                paymentBusy = false
                                paymentError = "A oferta selecionada não está disponível na Google Play."
                            } else if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                                paymentBusy = false
                                if (result.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
                                    billingManager.refreshOwnedPurchases()
                                } else {
                                    paymentError = "A Google Play não conseguiu iniciar a compra. Tente novamente."
                                }
                            }
                        }
                    ) {
                        Text(if (paymentBusy) "Processando…" else if (basePlanId == null) "Continuar com Google Play" else "Assinar com Google Play")
                    }
                },
                dismissButton = {
                    TextButton(enabled = !paymentBusy, onClick = { purchaseTarget = null }) { Text("Agora não") }
                }
            )
        }
        if (onReturnToAdmin != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Central administrativa", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        Text("Acesse novamente o painel de gerenciamento.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                    Button(
                        onClick = onReturnToAdmin,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary)
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Voltar")
                    }
                }
            }
        }
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Logout, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Sair da conta")
        }
    }
}

@Composable
private fun SettingsScreen(
    themeMode: String,
    onThemeChange: (String) -> Unit,
    paletteMode: String,
    onPaletteChange: (String) -> Unit,
    biometricEnabled: Boolean,
    onBiometricChange: (Boolean) -> Unit,
    shortcuts: Set<String>,
    onShortcutChange: (String, Boolean) -> Unit,
    displayName: String,
    displayNameLabel: String,
    onDisplayNameChange: (String) -> Unit,
    onSignOut: () -> Unit
 ) {
    val context = LocalContext.current
    val notificationRepository = remember { NotificationRepository() }
    val notificationScope = rememberCoroutineScope()
    var notificationPreferences by remember { mutableStateOf<UserNotificationPreferencesDto?>(null) }
    var notificationSaving by remember { mutableStateOf(false) }
    var notificationMessage by remember { mutableStateOf<String?>(null) }
    var shortcutsExpanded by remember { mutableStateOf(false) }
    var notificationsExpanded by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            notificationScope.launch {
                val registered = PushNotifications.syncToken(context, notificationRepository)
                notificationMessage = if (registered) "Permissão concedida e aparelho registrado." else "Permissão concedida. Não foi possível registrar o aparelho para push."
            }
        } else {
            notificationMessage = "A permissão de notificações foi recusada no Android."
        }
    }

    LaunchedEffect(Unit) {
        try {
            notificationPreferences = notificationRepository.loadPreferences()
        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
            notificationMessage = "Não foi possível carregar suas preferências de notificações."
        }
    }

    fun updateNotificationPreference(key: String, enabled: Boolean) {
        val current = notificationPreferences ?: return
        val updated = when (key) {
            "tasks" -> current.copy(tasks = enabled)
            "finance" -> current.copy(finance = enabled)
            "agenda" -> current.copy(agenda = enabled)
            "messages" -> current.copy(messages = enabled)
            "shopping" -> current.copy(shopping = enabled)
            "habits" -> current.copy(habits = enabled)
            "household" -> current.copy(household = enabled)
            else -> current
        }
        notificationPreferences = updated
        notificationSaving = true
        notificationScope.launch {
            try {
                notificationPreferences = notificationRepository.savePreferences(updated)
                notificationMessage = "Preferências atualizadas."
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                notificationPreferences = current
                notificationMessage = "Não foi possível salvar as preferências. Tente novamente."
            } finally {
                notificationSaving = false
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Personalize sua experiência", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Nome de boas-vindas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Esse nome aparecerá na mensagem da página inicial.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = displayName, onValueChange = onDisplayNameChange, modifier = Modifier.fillMaxWidth(), label = { Text(displayNameLabel) }, singleLine = true)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Alterar tema", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Escolha a identidade visual do seu aplicativo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                listOf("feminino" to "Rosa", "neutro" to "Padrão", "masculino" to "Azul").forEach { (value, label) ->
                    Row(Modifier.fillMaxWidth().clickable { onPaletteChange(value) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = paletteMode == value, onClick = { onPaletteChange(value) })
                        Text(label, modifier = Modifier.weight(1f), fontWeight = if (paletteMode == value) FontWeight.SemiBold else FontWeight.Normal)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            val swatches = when (value) {
                                "masculino" -> listOf(Color(0xFF557A96), Color(0xFF6F9FCA), Color(0xFFDCEAF4))
                                "neutro" -> listOf(Color(0xFF287447), Color(0xFF7A9D76), Color(0xFFDCEBDC))
                                else -> listOf(Color(0xFF9B6878), Color(0xFFE9A5A8), Color(0xFFDDD5EC))
                            }
                            swatches.forEach { swatch -> Surface(color = swatch, shape = RoundedCornerShape(50), modifier = Modifier.size(17.dp)) {} }
                        }
                    }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Modo de exibição", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Defina se o aplicativo usa cores claras ou escuras.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf("light" to "Claro", "system" to "Automático", "dark" to "Escuro").forEach { (value, label) ->
                    Row(Modifier.fillMaxWidth().clickable { onThemeChange(value) }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = themeMode == value, onClick = { onThemeChange(value) })
                        Text(label)
                    }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Segurança", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Proteja o acesso neste aparelho.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Desbloqueio por biometria", Modifier.weight(1f))
                    Switch(checked = biometricEnabled, onCheckedChange = onBiometricChange)
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().clickable { shortcutsExpanded = !shortcutsExpanded }.padding(horizontal = 18.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Acessos rápidos", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Icon(if (shortcutsExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = if (shortcutsExpanded) "Recolher" else "Expandir")
                }
                if (shortcutsExpanded) {
                    Spacer(Modifier.height(8.dp))
                    listOf("tasks" to "Tarefas", "shopping" to "Compras", "agenda" to "Agenda").forEach { (key, label) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f))
                            Checkbox(checked = key in shortcuts, onCheckedChange = { onShortcutChange(key, it) })
                        }
                    }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().clickable { notificationsExpanded = !notificationsExpanded }.padding(horizontal = 18.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Notificações", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Icon(if (notificationsExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = if (notificationsExpanded) "Recolher" else "Expandir")
                }
                if (notificationsExpanded) {
                    Spacer(Modifier.height(8.dp))
                    if (notificationPreferences == null) CircularProgressIndicator()
                    else listOf(
                        "messages" to ("Chat" to notificationPreferences!!.messages),
                        "tasks" to ("Tarefas" to notificationPreferences!!.tasks),
                        "finance" to ("Finanças" to notificationPreferences!!.finance),
                        "agenda" to ("Agenda" to notificationPreferences!!.agenda),
                        "shopping" to ("Compras" to notificationPreferences!!.shopping),
                        "habits" to ("Hábitos" to notificationPreferences!!.habits),
                        "household" to ("Atividades domésticas" to notificationPreferences!!.household)
                    ).forEach { (key, item) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.first, Modifier.weight(1f))
                            Switch(checked = item.second, enabled = !notificationSaving, onCheckedChange = { enabled -> updateNotificationPreference(key, enabled) })
                        }
                    }
                    if (notificationSaving) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (!PushNotifications.isConfigured(context)) {
                        Text("O Firebase ainda não está conectado ao APK. Falta adicionar o arquivo google-services.json do aplicativo Android.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    } else {
                        Button(enabled = PushNotifications.hasPermission(context), onClick = {
                            notificationScope.launch {
                                val registered = PushNotifications.syncToken(context, notificationRepository)
                                notificationMessage = if (registered) "Este aparelho está registrado para receber notificações." else "Não foi possível registrar este aparelho. Verifique sua conexão e a sessão."
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(if (PushNotifications.hasPermission(context)) "Registrar este aparelho" else "Permissão de notificações necessária") }
                        if (!PushNotifications.hasPermission(context)) {
                            OutlinedButton(onClick = {
                                if (Build.VERSION.SDK_INT >= 33) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else notificationScope.launch {
                                    val registered = PushNotifications.syncToken(context, notificationRepository)
                                    notificationMessage = if (registered) "Notificações ativadas neste aparelho." else "Não foi possível registrar este aparelho."
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Permitir notificações") }
                        }
                    }
                    if (notificationMessage != null) Text(notificationMessage!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        SupportCenterCard()
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Conta", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text("Encerre sua sessão neste aparelho.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onSignOut) { Icon(Icons.Default.Logout, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Sair da conta") }
            }
        }
    }
}

@Composable
private fun HomeScreen(tasks: List<HouseTask>, shortcuts: Set<String>, displayName: String, openTasks: () -> Unit, openShopping: () -> Unit, openAgenda: () -> Unit) {
    val done = completedTaskCount(tasks)
    val progress = if (tasks.isEmpty()) 0f else done.toFloat() / tasks.size.toFloat()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("SEU CANTINHO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(if (displayName.isBlank()) "Bom ter você em casa!" else "Bom ter você em casa, " + displayName.trim(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Text("Vamos deixar tudo em ordem?", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.Home, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(42.dp))
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("CUIDADO COM A CASA", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    Text("Um passo de cada vez ✨", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    Text("$done de ${tasks.size} tarefas concluídas", color = MaterialTheme.colorScheme.onSurface)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurface, trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                    Text("Cada pequena ação faz diferença.", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = openTasks, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)) {
                        Text("Ver tarefas")
                    }
                }
                Icon(Icons.Default.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(48.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            HomeSummaryCard("Tarefas", tasks.size.toString(), "na sua lista", Icons.Default.CheckCircle, MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f))
            HomeSummaryCard("Concluídas", done.toString(), "bom trabalho!", Icons.Default.AutoAwesome, MaterialTheme.colorScheme.tertiaryContainer, Modifier.weight(1f))
        }
        Text("Seu dia, do seu jeito", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Acesso rápido para cuidar de tudo sem complicação.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        if ("tasks" in shortcuts) QuickCard("Tarefas", "Organize pequenas atividades da casa.", "✓", MaterialTheme.colorScheme.secondaryContainer, openTasks)
        if ("shopping" in shortcuts) QuickCard("Lista de compras", "Anote o que está faltando.", "🛒", MaterialTheme.colorScheme.surfaceVariant, openShopping)
        if ("agenda" in shortcuts) QuickCard("Agenda", "Compromissos e lembretes em um só lugar.", "📅", MaterialTheme.colorScheme.tertiaryContainer, openAgenda)
        if (shortcuts.isEmpty()) Text("Adicione atalhos em Configurações.")
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), shape = RoundedCornerShape(22.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Um lar, muitas histórias", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    Text("Organizar juntos deixa a rotina mais leve.", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun HomeSummaryCard(title: String, value: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = color)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun QuickCard(title: String, subtitle: String, emoji: String, color: Color, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = color)
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TasksScreen(tasks: MutableList<HouseTask>, repository: HouseholdRepository) {
    var draft by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState()
    var priority by remember { mutableStateOf("normal") }
    var assignedTo by remember { mutableStateOf<String?>(null) }
    var assigneeMenu by remember { mutableStateOf(false) }
    var memberNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("all") }
    var balanceDialogOpen by remember { mutableStateOf(false) }
    var balancePeriod by remember { mutableStateOf("week") }
    var clearAllTasksStep by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val today = java.time.LocalDate.now().toString()
    LaunchedEffect(Unit) { try { memberNames = repository.loadMemberFinanceNames() } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { memberNames = emptyMap() } }
    val openTasks = tasks.filter { !it.done }
    val overdue = openTasks.filter { !it.dueDate.isNullOrBlank() && it.dueDate < today }
    val dueToday = openTasks.filter { it.dueDate == today }
    val upcoming = openTasks.filter { !it.dueDate.isNullOrBlank() && it.dueDate > today }
    val noDate = openTasks.filter { it.dueDate.isNullOrBlank() }
    val completed = tasks.filter { it.done }
    val visible = when (filter) { "open" -> openTasks; "done" -> completed; "overdue" -> overdue; else -> tasks }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Tarefas", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Tudo em ordem, sem deixar nada escapar.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("${openTasks.size} tarefas em aberto", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("${overdue.size} atrasadas  •  ${dueToday.size} para hoje  •  ${completed.size} concluídas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Card(Modifier.fillMaxWidth().clickable { balanceDialogOpen = true }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Equilíbrio das tarefas", fontWeight = FontWeight.SemiBold)
                    Text("Veja como as tarefas concluídas estão distribuídas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = "Ver balanceamento", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (balanceDialogOpen) TaskBalanceDialog(completed, memberNames, balancePeriod, { balancePeriod = it }, { balanceDialogOpen = false })
        OutlinedTextField(draft, { draft = it }, Modifier.fillMaxWidth(), label = { Text("O que precisa ser feito?") }, singleLine = true)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = dueDate,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(8)
                    dueDate = when {
                        digits.length <= 2 -> digits
                        digits.length <= 4 -> digits.substring(0, 2) + "/" + digits.substring(2)
                        else -> digits.substring(0, 2) + "/" + digits.substring(2, 4) + "/" + digits.substring(4)
                    }
                },
                modifier = Modifier.weight(1f),
                label = { Text("Prazo (DD/MM/AAAA)") },
                placeholder = { Text("DD/MM/AAAA") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = {
                        val parsed = try {
                            java.time.LocalDate.parse(dueDate, java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu"))
                        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { java.time.LocalDate.now() }
                        datePickerState.selectedDateMillis = parsed.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                        showDatePicker = true
                    }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = "Abrir calendário")
                    }
                }
            )
        }
        if (showDatePicker) {
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            dueDate = java.time.Instant.ofEpochMilli(millis)
                                .atZone(java.time.ZoneOffset.UTC).toLocalDate()
                                .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu"))
                        }
                        showDatePicker = false
                    }) { Text("Confirmar") }
                },
                dismissButton = {
                    TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") }
                }
            ) {
                DatePicker(state = datePickerState, showModeToggle = true)
            }
        }
        Text("Prioridade", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("low" to "Baixa", "normal" to "Normal", "high" to "Alta").forEach { (value, label) ->
                FilterChip(selected = priority == value, onClick = { priority = value }, label = { Text(label) })
            }
        }
        Box {
            OutlinedButton(onClick = { assigneeMenu = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Responsável: " + (assignedTo?.let { memberNames[it] } ?: "Ninguém definido"))
            }
            DropdownMenu(expanded = assigneeMenu, onDismissRequest = { assigneeMenu = false }) {
                DropdownMenuItem(text = { Text("Ninguém definido") }, onClick = { assignedTo = null; assigneeMenu = false })
                memberNames.forEach { (id, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { assignedTo = id; assigneeMenu = false }) }
            }
        }
        Button(enabled = !busy && draft.isNotBlank(), onClick = {
            val title = draft.trim()
            val cleanDate = dueDate.trim().takeIf { it.isNotBlank() }?.let {
                try {
                    java.time.LocalDate.parse(it, java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu")).toString()
                } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { null }
            }
            if (dueDate.isNotBlank() && cleanDate == null) {
                message = "Confira o prazo. Use uma data válida no formato DD/MM/AAAA."
                return@Button
            }
            busy = true
            val tempId = "pending-" + System.nanoTime()
            PendingSyncGuard.tryBegin(tempId)
            val pending = HouseTask(nextTaskId(tasks), title, false, tempId, cleanDate, priority, assignedTo)
            tasks.add(0, pending)
            PendingLocalStore.put(context, PendingLocalEntry("task", tempId, title, dueDate = cleanDate, priority = priority, assignedTo = assignedTo), SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty())
            draft = ""; dueDate = ""; priority = "normal"; assignedTo = null; message = null
            scope.launch {
                try {
                    val saved = repository.addTask(stablePendingRemoteId(SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty(), tempId), title, cleanDate, pending.priority, pending.assignedTo)
                    val index = tasks.indexOfFirst { it.remoteId == tempId }
                    if (index >= 0) tasks[index] = pending.copy(remoteId = saved.id, title = saved.title, done = saved.isDone, dueDate = saved.dueDate, priority = saved.priority, assignedTo = saved.assignedTo)
                    PendingLocalStore.remove(context, tempId)
                } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Tarefa guardada neste aparelho. Os detalhes extras serão sincronizados quando houver conexão." }
                finally { PendingSyncGuard.finish(tempId); busy = false }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Salvando…" else "Adicionar tarefa") }
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Lista de tarefas", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (tasks.isNotEmpty()) {
                FilledTonalIconButton(
                    enabled = !busy,
                    onClick = { clearAllTasksStep = 1 },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Apagar toda a lista de tarefas")
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("all" to "Todas", "open" to "Abertas", "overdue" to "Atrasadas", "done" to "Concluídas").forEach { (value, label) ->
                FilterChip(selected = filter == value, onClick = { filter = value }, label = { Text(label) })
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (filter == "all") {
                TaskSectionHeader("Atrasadas", overdue.size)
                overdue.forEach { task -> TaskRow(task, memberNames, repository, tasks, scope) { message = it } }
                TaskSectionHeader("Para hoje", dueToday.size)
                dueToday.forEach { task -> TaskRow(task, memberNames, repository, tasks, scope) { message = it } }
                TaskSectionHeader("Próximas", upcoming.size)
                upcoming.forEach { task -> TaskRow(task, memberNames, repository, tasks, scope) { message = it } }
                TaskSectionHeader("Sem prazo", noDate.size)
                noDate.forEach { task -> TaskRow(task, memberNames, repository, tasks, scope) { message = it } }
                TaskSectionHeader("Concluídas", completed.size)
                completed.forEach { task -> TaskRow(task, memberNames, repository, tasks, scope) { message = it } }
            } else {
                visible.forEach { task -> TaskRow(task, memberNames, repository, tasks, scope) { message = it } }
                if (visible.isEmpty()) Text("Nada por aqui.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            }
        }
    }
    if (clearAllTasksStep == 1) NossaCasaAlertDialog(
        onDismissRequest = { clearAllTasksStep = 0 },
        title = { Text("Apagar todas as tarefas?") },
        text = { Text("Todas as tarefas desta residência, incluindo as concluídas, serão removidas.") },
        confirmButton = { TextButton(onClick = { clearAllTasksStep = 2 }) { Text("Continuar") } },
        dismissButton = { TextButton(onClick = { clearAllTasksStep = 0 }) { Text("Cancelar") } },
        icon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) }
    )
    if (clearAllTasksStep == 2) NossaCasaAlertDialog(
        onDismissRequest = { clearAllTasksStep = 0 },
        title = { Text("Confirmação final") },
        text = { Text("Tem certeza? Esta ação não poderá ser desfeita.") },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                clearAllTasksStep = 0
                busy = true
                scope.launch {
                    try {
                        tasks.toList().forEach { task ->
                            val id = task.remoteId
                            if (id.isNullOrBlank() || id.startsWith("pending-")) {
                                if (!id.isNullOrBlank()) PendingLocalStore.remove(context, id)
                            } else repository.deleteTask(id)
                        }
                        tasks.clear()
                        message = "Lista de tarefas apagada."
                    } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                        message = "Não foi possível apagar todas as tarefas. Tente novamente."
                    } finally { busy = false }
                }
            }) { Text("Sim, apagar tudo", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { clearAllTasksStep = 0 }) { Text("Cancelar") } },
        icon = { Icon(Icons.Default.WarningAmber, null, tint = MaterialTheme.colorScheme.error) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskBalanceDialog(
    completedTasks: List<HouseTask>,
    memberNames: Map<String, String>,
    period: String,
    onPeriodChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val today = java.time.LocalDate.now()
    val start = if (period == "week") today.minusDays(6) else today.withDayOfMonth(1)
    val recorded = completedTasks.filter { task ->
        val date = task.completedAt?.let { runCatching { java.time.Instant.parse(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }.getOrNull() }
        task.completedBy != null && date != null && !date.isBefore(start) && !date.isAfter(today)
    }
    val counts = recorded.groupingBy { it.completedBy!! }.eachCount().toList().sortedByDescending { it.second }
    val total = recorded.size
    val legacyCount = completedTasks.count { it.completedBy == null }
    NossaCasaAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Equilíbrio das tarefas") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Compare quantas tarefas cada pessoa realmente concluiu.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = period == "week", onClick = { onPeriodChange("week") }, label = { Text("7 dias") })
                    FilterChip(selected = period == "month", onClick = { onPeriodChange("month") }, label = { Text("Mês atual") })
                }
                Text("${total} tarefas com conclusão registrada", fontWeight = FontWeight.SemiBold)
                if (counts.isEmpty()) {
                    Text("Ainda não há conclusões registradas neste período.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    counts.forEach { (userId, count) ->
                        val ratio = if (total > 0) count.toFloat() / total.toFloat() else 0f
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(memberNames[userId] ?: "Integrante", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                Text("${count} (${(ratio * 100).toInt()}%)", style = MaterialTheme.typography.bodySmall)
                            }
                            LinearProgressIndicator(progress = ratio, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                if (legacyCount > 0) {
                    Divider()
                    Text("${legacyCount} tarefas antigas sem identificação de quem concluiu. Elas não entram na comparação.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } }
    )
}

@Composable
private fun TaskSectionHeader(title: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(count.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun TaskRow(task: HouseTask, memberNames: Map<String, String>, repository: HouseholdRepository, tasks: MutableList<HouseTask>, scope: kotlinx.coroutines.CoroutineScope, onMessage: (String) -> Unit) {
    var completionDialogOpen by remember(task.remoteId) { mutableStateOf(false) }
    var selectedCompleterId by remember(task.remoteId) { mutableStateOf<String?>(null) }
    var completionBusy by remember(task.remoteId) { mutableStateOf(false) }

    if (completionDialogOpen) {
        NossaCasaAlertDialog(
            onDismissRequest = { if (!completionBusy) completionDialogOpen = false },
            title = { Text("Quem finalizou esta tarefa?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Selecione obrigatoriamente o morador que realizou a tarefa.")
                    if (memberNames.isEmpty()) {
                        Text("Não foi possível carregar os moradores. Feche e tente novamente.")
                    } else {
                        memberNames.entries.sortedBy { it.value.lowercase() }.forEach { (memberId, name) ->
                            Row(
                                Modifier.fillMaxWidth().clickable { selectedCompleterId = memberId }.padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedCompleterId == memberId,
                                    onClick = { selectedCompleterId = memberId }
                                )
                                Text(name, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = selectedCompleterId != null && !completionBusy,
                    onClick = {
                        val id = task.remoteId ?: return@TextButton
                        val completerId = selectedCompleterId ?: return@TextButton
                        completionBusy = true
                        scope.launch {
                            try {
                                repository.setTaskDone(id, true, completerId)
                                val index = tasks.indexOfFirst { it.remoteId == id }
                                if (index >= 0) {
                                    tasks[index] = tasks[index].copy(
                                        done = true,
                                        completedBy = completerId,
                                        completedAt = java.time.Instant.now().toString()
                                    )
                                }
                                completionDialogOpen = false
                            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                                onMessage("Não foi possível concluir a tarefa. Confira sua conexão e tente novamente.")
                            } finally {
                                completionBusy = false
                            }
                        }
                    }
                ) { Text(if (completionBusy) "Salvando…" else "Confirmar conclusão") }
            },
            dismissButton = {
                TextButton(enabled = !completionBusy, onClick = { completionDialogOpen = false }) { Text("Cancelar") }
            }
        )
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(task.done, { checked ->
                val id = task.remoteId ?: return@Checkbox
                if (checked) {
                    selectedCompleterId = null
                    completionDialogOpen = true
                } else {
                    scope.launch {
                        try {
                            repository.setTaskDone(id, false)
                            val index = tasks.indexOfFirst { it.remoteId == id }
                            if (index >= 0) tasks[index] = tasks[index].copy(done = false, completedBy = null, completedAt = null)
                        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { onMessage("Não foi possível atualizar a tarefa.") }
                    }
                }
            })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(task.title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                val details = buildList {
                    task.dueDate?.let { add("Prazo: " + it) }
                    add("Prioridade: " + when (task.priority) { "high" -> "Alta"; "low" -> "Baixa"; else -> "Normal" })
                    task.assignedTo?.let { add("Responsável: " + (memberNames[it] ?: "Integrante")) }
                    if (task.done) add("Concluída por: " + (task.completedBy?.let { memberNames[it] ?: "Integrante" } ?: "Sem registro"))
                }
                Text(details.joinToString("  •  "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = {
                val id = task.remoteId ?: return@IconButton
                scope.launch {
                    try { repository.deleteTask(id); tasks.removeAll { it.remoteId == id } }
                    catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { onMessage("Não foi possível remover a tarefa.") }
                }
            }) { Icon(Icons.Default.Delete, contentDescription = "Excluir tarefa", tint = MaterialTheme.colorScheme.primary) }
        }
    }
}

@Composable
private fun ShoppingScreen(items: MutableList<CloudEntry>, repository: HouseholdRepository) {
    var draft by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var showingCart by remember { mutableStateOf(false) }
    var clearAllDialogStep by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val cartItems = items.filter { it.isInCart }
    val visibleItems = if (showingCart) cartItems else items.filterNot { it.isInCart }
    LaunchedEffect(cartItems.isEmpty()) { if (cartItems.isEmpty()) showingCart = false }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Compras", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Sua lista da casa, simples de acompanhar.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), shape = RoundedCornerShape(22.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (showingCart) "NO CARRINHO" else "LISTA DE COMPRAS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(if (showingCart) "${cartItems.size} itens separados" else "${items.count { !it.isInCart }} itens pendentes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(if (showingCart) "Tudo que já foi encontrado." else "Marque os itens conforme coloca no carrinho.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
                Icon(Icons.Default.ShoppingCart, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(selected = !showingCart, onClick = { showingCart = false }, label = { Text("Lista (${items.count { !it.isInCart }})") })
            FilterChip(selected = showingCart, onClick = { showingCart = true }, enabled = cartItems.isNotEmpty(), label = { Text("Carrinho (${cartItems.size})") })
            if (items.isNotEmpty()) {
                Spacer(Modifier.weight(1f))
                FilledTonalIconButton(
                    enabled = !busy,
                    onClick = { clearAllDialogStep = 1 },
                    modifier = Modifier.size(42.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Apagar toda a lista")
                }
            }
        }
        if (!showingCart) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), label = { Text("Adicionar item") }, singleLine = true)
                Button(enabled = !busy && draft.isNotBlank(), onClick = {
                    val value = draft.trim()
                    if (value.isNotEmpty() && !busy) {
                        busy = true
                        val tempId = "pending-" + System.nanoTime()
                        PendingSyncGuard.tryBegin(tempId)
                        items.add(0, CloudEntry(tempId, value))
                        PendingLocalStore.put(context, PendingLocalEntry("shopping", tempId, value), SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty())
                        draft = ""
                        scope.launch {
                            try {
                                val saved = repository.addShoppingItem(stablePendingRemoteId(SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty(), tempId), value)
                                val index = items.indexOfFirst { it.id == tempId }
                                if (index >= 0) items[index] = CloudEntry(saved.id, saved.title, saved.isInCart)
                                PendingLocalStore.remove(context, tempId)
                                message = "Item salvo."
                            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Item salvo. A sincronização será concluída quando houver conexão." }
                            finally { PendingSyncGuard.finish(tempId); busy = false }
                        }
                    }
                }, modifier = Modifier.padding(start = 8.dp)) { Text(if (busy) "…" else "+") }
            }
        } else Text("Marque novamente um item para devolvê-lo à lista.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (message != null) Text(message!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        if (visibleItems.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(18.dp)) {
                Text(if (showingCart) "Seu carrinho está vazio." else "Sua lista está vazia. Adicione o primeiro item.", modifier = Modifier.fillMaxWidth().padding(18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visibleItems, key = { it.id }) { item ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (item.isInCart) Icons.Default.ShoppingCart else Icons.Default.ListAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(item.title, Modifier.weight(1f).padding(start = 12.dp), textDecoration = if (item.isInCart) androidx.compose.ui.text.style.TextDecoration.LineThrough else androidx.compose.ui.text.style.TextDecoration.None, color = if (item.isInCart) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            if (item.isInCart) {
                                IconButton(enabled = !busy, onClick = {
                                    val index = items.indexOfFirst { it.id == item.id }
                                    if (index >= 0) items[index] = items[index].copy(isInCart = false)
                                    if (item.id.startsWith("pending-")) return@IconButton
                                    scope.launch {
                                        try {
                                            repository.setShoppingItemInCart(item.id, false)
                                            message = "Item devolvido à lista."
                                        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                                            val rollback = items.indexOfFirst { it.id == item.id }
                                            if (rollback >= 0) items[rollback] = items[rollback].copy(isInCart = true)
                                            message = "Não foi possível devolver o item à lista."
                                        }
                                    }
                                }) {
                                    Icon(Icons.Default.Undo, contentDescription = "Devolver à lista", tint = MaterialTheme.colorScheme.primary)
                                }
                            } else {
                                Checkbox(checked = false, enabled = !busy, onCheckedChange = { checked ->
                                    val index = items.indexOfFirst { it.id == item.id }
                                    if (index >= 0) items[index] = items[index].copy(isInCart = checked)
                                    if (item.id.startsWith("pending-")) return@Checkbox
                                    scope.launch {
                                        try {
                                            repository.setShoppingItemInCart(item.id, checked)
                                            message = "Item movido para o carrinho."
                                        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                                            val rollback = items.indexOfFirst { it.id == item.id }
                                            if (rollback >= 0) items[rollback] = items[rollback].copy(isInCart = !checked)
                                            message = "Não foi possível atualizar o carrinho."
                                        }
                                    }
                                })
                            }
                            IconButton(onClick = {
                                if (item.id.startsWith("pending-")) { PendingLocalStore.remove(context, item.id); items.removeAll { it.id == item.id }; return@IconButton }
                                scope.launch {
                                    try { repository.deleteShoppingItem(item.id); items.removeAll { it.id == item.id } }
                                    catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Não foi possível remover o item." }
                                }
                            }) { Icon(Icons.Default.Delete, contentDescription = "Remover item", tint = MaterialTheme.colorScheme.primary) }
                        }
                    }
                }
            }
        }
    }
    if (clearAllDialogStep == 1) {
        NossaCasaAlertDialog(
            onDismissRequest = { clearAllDialogStep = 0 },
            title = { Text("Apagar todos os itens?") },
            text = { Text("Isso removerá todos os itens da lista de compras e do carrinho desta residência.") },
            confirmButton = { TextButton(onClick = { clearAllDialogStep = 2 }) { Text("Continuar") } },
            dismissButton = { TextButton(onClick = { clearAllDialogStep = 0 }) { Text("Cancelar") } }
        )
    }
    if (clearAllDialogStep == 2) {
        NossaCasaAlertDialog(
            onDismissRequest = { clearAllDialogStep = 0 },
            title = { Text("Confirmação final") },
            text = { Text("Tem certeza? Todos os itens serão apagados definitivamente para os integrantes da casa.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    clearAllDialogStep = 0
                    busy = true
                    scope.launch {
                        try {
                            repository.deleteAllShoppingItems()
                            items.filter { it.id.startsWith("pending-") }.forEach { PendingLocalStore.remove(context, it.id) }
                            items.clear()
                            message = "Todos os itens foram apagados."
                        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                            message = "Não foi possível apagar todos os itens. Tente novamente."
                        } finally { busy = false }
                    }
                }) { Text("Sim, apagar tudo", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { clearAllDialogStep = 0 }) { Text("Cancelar") } }
        )
    }
    if (cartItems.isNotEmpty()) {
        FloatingActionButton(
            onClick = { showingCart = !showingCart },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.ShoppingCart, contentDescription = null)
                Text(cartItems.size.toString(), fontWeight = FontWeight.Bold)
            }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgendaScreen(events: MutableList<CloudEntry>, repository: HouseholdRepository) {
    var draft by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var selectedTime by remember { mutableStateOf("09:00") }
    var showCalendar by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var reminderMinutes by remember { mutableIntStateOf(60) }
    var pendingReminderOffset by remember { mutableStateOf<Int?>(null) }
    var recurrence by remember { mutableStateOf("none") }
    var customRecurrence by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("Todos") }
    var recurrenceExpanded by remember { mutableStateOf(false) }
    var showWeeklyDaysDialog by remember { mutableStateOf(false) }
    var selectedWeekdays by remember { mutableStateOf(setOf(java.time.LocalDate.parse(selectedDate).dayOfWeek.value)) }
    var busy by remember { mutableStateOf(false) }
    var clearAllStep by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val today = java.time.LocalDate.now()
    val formatter = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")
    val labels = mapOf("none" to "Não se repete", "weekly" to "Escolher dias")
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = runCatching { java.time.LocalDate.parse(selectedDate).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull())
    val timePickerState = rememberTimePickerState(initialHour = 9, initialMinute = 0, is24Hour = true)

    fun nextDate(event: CloudEntry): java.time.LocalDate? {
        var date = runCatching { java.time.LocalDate.parse(event.eventDate) }.getOrNull() ?: return null
        if (event.recurrence == "weekly") {
            val days = event.customRecurrence?.removePrefix("days:")?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet().orEmpty()
            if (days.isNotEmpty()) {
                if (date < today) date = today
                while (date.dayOfWeek.value !in days) date = date.plusDays(1)
                return date
            }
        }
        if (date >= today) return date
        return when (event.recurrence) {
            "daily" -> today
            "weekly" -> { while (date < today) date = date.plusWeeks(1); date }
            "monthly" -> { while (date < today) date = date.plusMonths(1); date }
            else -> date
        }
    }

    fun saveEvent(reminderOffset: Int?) {
        val value = draft.trim()
        if (value.isEmpty() || busy) return
        busy = true
        showReminderDialog = false
        val tempId = "pending-" + System.nanoTime()
        val custom = when (recurrence) { "custom" -> customRecurrence; "weekly" -> "days:" + selectedWeekdays.sorted().joinToString(","); else -> null }
        val withReminder = reminderOffset != null
        PendingSyncGuard.tryBegin(tempId)
        events.add(0, CloudEntry(tempId, value, eventDate = selectedDate, eventTime = selectedTime, recurrence = recurrence, customRecurrence = custom, isReminder = withReminder, reminderMinutesBefore = reminderOffset))
        PendingLocalStore.put(context, PendingLocalEntry("event", tempId, value, eventDate = selectedDate, recurrence = recurrence, customRecurrence = custom, isReminder = withReminder, eventTime = selectedTime, reminderMinutesBefore = reminderOffset), SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty())
        if (withReminder && reminderOffset != null) AgendaReminderNotifications.schedule(context, tempId, value, selectedDate, selectedTime, recurrence, reminderOffset, custom)
        draft = ""
        message = "Salvando compromisso…"
        scope.launch {
            try {
                val saved = repository.addEvent(
                    stablePendingRemoteId(SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty(), tempId),
                    value,
                    selectedDate,
                    recurrence,
                    custom,
                    withReminder,
                    selectedTime,
                    reminderOffset
                )
                val index = events.indexOfFirst { it.id == tempId }
                if (index >= 0) events[index] = CloudEntry(saved.id, saved.title, eventDate = saved.eventDate, eventTime = saved.eventTime, recurrence = saved.recurrence, customRecurrence = saved.customRecurrence, isReminder = saved.isReminder, reminderMinutesBefore = saved.reminderMinutesBefore)
                AgendaReminderNotifications.cancel(context, tempId)
                if (saved.isReminder && saved.eventDate != null && saved.eventTime != null && saved.reminderMinutesBefore != null) {
                    AgendaReminderNotifications.schedule(context, saved.id, saved.title, saved.eventDate, saved.eventTime, saved.recurrence, saved.reminderMinutesBefore, saved.customRecurrence)
                }
                PendingLocalStore.remove(context, tempId)
                message = if (withReminder) "Compromisso agendado com lembrete." else "Compromisso agendado sem lembrete."
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                message = "Salvo no aparelho. A sincronização será concluída quando houver conexão."
            } finally {
                PendingSyncGuard.finish(tempId)
                busy = false
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val requestedOffset = pendingReminderOffset
        pendingReminderOffset = null
        if (granted && requestedOffset != null) saveEvent(requestedOffset)
        else if (!granted) message = "Permita notificações nas configurações do Android ou escolha agendar sem lembrete."
    }

    fun confirmReminderScheduling() {
        if (Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            pendingReminderOffset = reminderMinutes
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            saveEvent(reminderMinutes)
        }
    }

    val visible = events.filter { event ->
        val original = runCatching { java.time.LocalDate.parse(event.eventDate) }.getOrNull()
        val next = nextDate(event)
        when (selectedFilter) {
            "Hoje" -> next == today
            "Próximos" -> (next != null && next.isAfter(today) && event.recurrence != "none") || (original != null && original.isAfter(today) && event.recurrence == "none")
            "Perdidos" -> original != null && original.isBefore(today) && event.recurrence == "none"
            "Recorrentes" -> event.recurrence != "none"
            else -> true
        }
    }.sortedWith(compareBy<CloudEntry> { nextDate(it)?.toString() ?: it.eventDate ?: "9999-12-31" }.thenBy { it.eventTime ?: "23:59" })

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text("Agenda", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Seus compromissos, no seu horário.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Novo compromisso", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Título do compromisso") },
                    placeholder = { Text("Ex.: Consulta, reunião, aniversário") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { showCalendar = true }, modifier = Modifier.weight(1.15f), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(runCatching { java.time.LocalDate.parse(selectedDate).format(formatter) }.getOrDefault(selectedDate))
                    }
                    OutlinedButton(onClick = { showTimePicker = true }, modifier = Modifier.weight(0.85f), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Default.Schedule, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(selectedTime)
                    }
                }
                Box(Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { recurrenceExpanded = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                            Text("Repetição", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                if (recurrence == "weekly" && selectedWeekdays.isNotEmpty()) "Semanal • " + selectedWeekdays.sorted().joinToString(", ") { listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")[it - 1] } else labels[recurrence] ?: "Escolher recorrência",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(expanded = recurrenceExpanded, onDismissRequest = { recurrenceExpanded = false }) {
                        labels.forEach { (key, label) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                recurrence = key
                                recurrenceExpanded = false
                                if (key == "weekly") showWeeklyDaysDialog = true
                                else {
                                    selectedWeekdays = emptySet()
                                    customRecurrence = ""
                                }
                            })
                        }
                    }
                }
                if (recurrence == "custom") {
                    OutlinedTextField(
                        value = customRecurrence,
                        onValueChange = { customRecurrence = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Descreva a repetição") },
                        placeholder = { Text("Ex.: a cada 15 dias") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp)
                    )
                }
                Button(
                    enabled = !busy && draft.isNotBlank() && (recurrence != "custom" || customRecurrence.isNotBlank()),
                    onClick = { showReminderDialog = true },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.EventAvailable, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (busy) "Salvando…" else "Agendar compromisso")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Compromissos", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (events.isNotEmpty()) TextButton(enabled = !busy, onClick = { clearAllStep = 1 }) {
                Icon(Icons.Default.Delete, null)
                Text("Apagar todos")
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("Todos", "Hoje", "Próximos", "Perdidos", "Recorrentes").forEach { label ->
                FilterChip(selected = selectedFilter == label, onClick = { selectedFilter = label }, label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall) })
            }
        }
        if (message != null) Text(message!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (visible.isEmpty()) {
            Text(if (events.isEmpty()) "Nenhum compromisso cadastrado." else "Nenhum item nesta categoria.", Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visible.forEach { event ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(42.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(if (event.isReminder) Icons.Default.NotificationsActive else Icons.Default.Event, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(event.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                val displayDate = if (event.recurrence != "none") nextDate(event) else runCatching { java.time.LocalDate.parse(event.eventDate) }.getOrNull()
                                val dateText = displayDate?.format(formatter) ?: "Sem data"
                                val repeatText = when {
                                    event.recurrence == "custom" -> event.customRecurrence ?: "Personalizada"
                                    event.recurrence == "weekly" && event.customRecurrence?.startsWith("days:") == true -> "Semanal • " + event.customRecurrence.removePrefix("days:").split(",").mapNotNull { it.toIntOrNull() }.sorted().joinToString(", ") { listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom").getOrNull(it - 1) ?: "" }
                                    else -> labels[event.recurrence] ?: "Não se repete"
                                }
                                val timeText = runCatching { java.time.LocalTime.parse(event.eventTime).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) }.getOrDefault(event.eventTime ?: "Sem horário")
                                Text("$dateText • $timeText", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    repeatText + if (event.isReminder) " • Lembrete ${event.reminderMinutesBefore?.let { when (it) { 0 -> "no horário"; 15 -> "15 min antes"; 30 -> "30 min antes"; 60 -> "1 h antes"; 120 -> "2 h antes"; 1440 -> "1 dia antes"; else -> "$it min antes" } } ?: ""}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    try {
                                        if (!event.id.startsWith("pending-")) repository.deleteEvent(event.id)
                                        AgendaReminderNotifications.cancel(context, event.id)
                                        PendingLocalStore.remove(context, event.id)
                                        events.removeAll { it.id == event.id }
                                    } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Não foi possível remover este compromisso." }
                                }
                            }) { Icon(Icons.Default.Delete, "Remover", tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }

    if (showWeeklyDaysDialog) {
        val weekDays = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")
        NossaCasaAlertDialog(
            onDismissRequest = { showWeeklyDaysDialog = false },
            icon = { Icon(Icons.Default.Repeat, null) },
            title = { Text("Repetir em quais dias?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Selecione um ou mais dias para repetir este compromisso toda semana.")
                    weekDays.chunked(4).forEach { dayRow ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            dayRow.forEach { label ->
                                val day = weekDays.indexOf(label) + 1
                                val selected = day in selectedWeekdays
                                Surface(
                                    modifier = Modifier.weight(1f).clickable {
                                        selectedWeekdays = if (selected) selectedWeekdays - day else selectedWeekdays + day
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Checkbox(
                                            checked = selected,
                                            onCheckedChange = { checked ->
                                                selectedWeekdays = if (checked) selectedWeekdays + day else selectedWeekdays - day
                                            },
                                            modifier = Modifier.size(34.dp)
                                        )
                                        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            repeat(4 - dayRow.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (selectedWeekdays.isEmpty()) Text("Selecione pelo menos um dia.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = { Button(onClick = { showWeeklyDaysDialog = false }, enabled = selectedWeekdays.isNotEmpty(), shape = RoundedCornerShape(14.dp)) { Text("Confirmar dias") } },
            dismissButton = { TextButton(onClick = { showWeeklyDaysDialog = false; recurrence = "none" }) { Text("Cancelar") } }
        )
    }
    if (showCalendar) {
        DatePickerDialog(
            onDismissRequest = { showCalendar = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { selectedDate = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString() }
                    showCalendar = false
                }) { Text("Confirmar") }
            },
            dismissButton = { TextButton(onClick = { showCalendar = false }) { Text("Cancelar") } },
            shape = RoundedCornerShape(28.dp)
        ) { DatePicker(state = pickerState, showModeToggle = false) }
    }

    if (showTimePicker) {
        NossaCasaAlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Horário do compromisso") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(onClick = {
                    selectedTime = "%02d:%02d".format(timePickerState.hour, timePickerState.minute)
                    showTimePicker = false
                }) { Text("Confirmar") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancelar") } },
            icon = { Icon(Icons.Default.Schedule, null) }
        )
    }

    if (showReminderDialog) {
        NossaCasaAlertDialog(
            onDismissRequest = { showReminderDialog = false },
            icon = { Icon(Icons.Default.NotificationsActive, null) },
            title = { Text("Deseja receber um lembrete?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("O compromisso será agendado de qualquer forma. Se quiser, escolha quando o Nossa Casa deve avisar.")
                    Text("Avisar:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    listOf(0 to "No horário", 15 to "15 minutos antes", 30 to "30 minutos antes", 60 to "1 hora antes", 120 to "2 horas antes", 1440 to "1 dia antes").forEach { (minutes, label) ->
                        FilterChip(
                            selected = reminderMinutes == minutes,
                            onClick = { reminderMinutes = minutes },
                            label = { Text(label) }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { confirmReminderScheduling() }, shape = RoundedCornerShape(14.dp)) { Text("Agendar com lembrete") }
            },
            dismissButton = {
                TextButton(onClick = { saveEvent(null) }) { Text("Agendar sem lembrete") }
            },
            iconContentColor = MaterialTheme.colorScheme.primary
        )
    }

    if (clearAllStep == 1) NossaCasaAlertDialog(
        onDismissRequest = { clearAllStep = 0 },
        title = { Text("Apagar todos os compromissos?") },
        text = { Text("Todos os compromissos e lembretes desta residência serão removidos.") },
        confirmButton = { TextButton(onClick = { clearAllStep = 2 }) { Text("Continuar") } },
        dismissButton = { TextButton(onClick = { clearAllStep = 0 }) { Text("Cancelar") } },
        icon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) }
    )
    if (clearAllStep == 2) NossaCasaAlertDialog(
        onDismissRequest = { clearAllStep = 0 },
        title = { Text("Confirmação final") },
        text = { Text("Tem certeza? Esta ação não poderá ser desfeita.") },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                clearAllStep = 0
                busy = true
                scope.launch {
                    try {
                        repository.deleteAllEvents()
                        events.forEach { AgendaReminderNotifications.cancel(context, it.id) }
                        events.filter { it.id.startsWith("pending-") }.forEach { PendingLocalStore.remove(context, it.id) }
                        events.clear()
                        message = "Agenda limpa."
                    } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Não foi possível apagar todos os itens." }
                    finally { busy = false }
                }
            }) { Text("Sim, apagar tudo", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { clearAllStep = 0 }) { Text("Cancelar") } },
        icon = { Icon(Icons.Default.WarningAmber, null, tint = MaterialTheme.colorScheme.error) }
    )
}

private fun inviteFailureMessage(error: Throwable, planCode: String): String {
    val detail = error.message.orEmpty().lowercase()
    val planLimit = when (planCode) { "casal" -> "2 pessoas"; "familia" -> "4 pessoas"; else -> "1 pessoa" }
    return when {
        "household_capacity_reached" in detail || "capacity" in detail ->
            if (planCode == "individual") "O plano Gratuito permite 1 pessoa. Escolha Casal ou Família para compartilhar a residência."
            else "Todas as vagas do plano (" + planLimit + ") estão ocupadas. Para adicionar outra pessoa, assine +1 integrante por R$ 5,90/mês."
        "admin_required" in detail || "not allowed" in detail ->
            "Somente o administrador da residência pode enviar convites."
        "pending_invite_exists" in detail ->
            "Já existe um convite pendente para esse e-mail. Cancele o anterior ou aguarde a pessoa aceitar."
        "valid_email_required" in detail ->
            "Confira o endereço de e-mail e tente novamente."
        "email_delivery_failed" in detail || "smtp" in detail || "email" in detail ->
            "Não foi possível entregar o e-mail. O serviço de envio precisa ser configurado ou verificado."
        "confirmed_email_required" in detail ->
            "Confirme seu e-mail antes de aceitar o convite."
        else -> "Não foi possível concluir o convite. Confira o plano e tente novamente."
    }
}
