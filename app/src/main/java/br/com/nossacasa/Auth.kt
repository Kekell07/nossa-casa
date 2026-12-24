package br.com.nossacasa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.biometric.BiometricManager
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.status.SessionStatus
import androidx.compose.runtime.collectAsState
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.functions.Functions

private const val AUTH_REDIRECT = "nossacasa://auth-callback"

internal object SupabaseProvider {
    val client = createSupabaseClient(
        supabaseUrl = BuildConfig.SUPABASE_URL,
        supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    ) {
        install(Postgrest)
        install(Functions)
        install(Auth) {
            scheme = "nossacasa"
            host = "auth-callback"
            flowType = FlowType.PKCE
        }
    }

    fun isConfigured(): Boolean =
        BuildConfig.SUPABASE_URL.startsWith("https://") &&
            BuildConfig.SUPABASE_PUBLISHABLE_KEY.startsWith("sb_publishable_")
}

@Composable
internal fun AuthGate(
    recoveryMode: Boolean,
    onRecoveryFinished: () -> Unit,
    sessionRefreshKey: Int = 0,
    content: @Composable (onSignOut: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val sessionStatus by SupabaseProvider.client.auth.sessionStatus.collectAsState(
        initial = SessionStatus.Initializing
    )
    val signedIn = sessionStatus is SessionStatus.Authenticated
    var recovering by remember(recoveryMode) { mutableStateOf(recoveryMode) }

    LaunchedEffect(sessionStatus, recoveryMode) {
        if (sessionStatus is SessionStatus.Authenticated && !recoveryMode) {
            val prefs = context.getSharedPreferences("nossa_casa_auth", android.content.Context.MODE_PRIVATE)
            val keepSignedIn = prefs.getBoolean("keep_signed_in", true)
            val justAuthenticated = prefs.getBoolean("recent_password_auth", false)
            if (!keepSignedIn && !justAuthenticated) {
                SupabaseProvider.client.auth.signOut()
            }
        }
    }

    when {
        !SupabaseProvider.isConfigured() -> ConfigurationRequiredScreen()
        sessionStatus is SessionStatus.Initializing || sessionStatus is SessionStatus.RefreshFailure -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) { CircularProgressIndicator(); Text("Restaurando seu acesso...") }
        }
        recovering && signedIn -> PasswordUpdateScreen(
            onCompleted = {
                recovering = false
                onRecoveryFinished()
            }
        )
        signedIn -> content { scope.launch { SupabaseProvider.client.auth.signOut() } }
        else -> AuthScreen(onAuthenticated = {})
    }
}

private enum class AuthMode { SIGN_IN, SIGN_UP, RESET }

@Composable
private fun BrandMark() {
    Image(
        painter = painterResource(R.drawable.ic_nossa_casa),
        contentDescription = "Nossa Casa",
        modifier = Modifier.size(88.dp)
    )
}

@Composable
private fun ConfigurationRequiredScreen() {
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BrandMark()
        Text("Nossa Casa", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text("A configuração segura do servidor ainda não foi concluída. O aplicativo não tentará entrar em modo de demonstração nem armazenar contas localmente.")
    }
}

@Composable
private fun AuthScreen(onAuthenticated: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var mode by remember { mutableStateOf(AuthMode.SIGN_IN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmationVisible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var resetCooldownSeconds by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(resetCooldownSeconds) {
        if (resetCooldownSeconds > 0) {
            kotlinx.coroutines.delay(1_000)
            resetCooldownSeconds -= 1
        }
    }
    val biometricAvailable = BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
    // Preserve the device preference when the user temporarily chooses password fallback.
    var enableBiometric by remember {
        mutableStateOf(
            context.getSharedPreferences("nossa_casa_auth", android.content.Context.MODE_PRIVATE)
                .getBoolean("biometric_enabled", false)
        )
    }
    var keepSignedIn by remember {
        mutableStateOf(
            context.getSharedPreferences("nossa_casa_auth", android.content.Context.MODE_PRIVATE)
                .getBoolean("keep_signed_in", true)
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp)
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(28.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BrandMark()
                Text("Nossa Casa", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("Sua casa, organizada em conjunto.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    when (mode) {
                    AuthMode.SIGN_IN -> "Entre para acessar sua casa."
                    AuthMode.SIGN_UP -> "Crie sua conta. Vamos enviar um e-mail de confirmação."
                    AuthMode.RESET -> "Informe seu e-mail para receber o link de recuperação. O serviço de e-mail atual permite até 2 e-mails de autenticação por hora no projeto, somando cadastro e recuperação. Se o limite for atingido, será necessário aguardar até 1 hora."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            OutlinedTextField(
                value = email,
                onValueChange = { email = it.trim(); message = null },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    cursorColor = MaterialTheme.colorScheme.primary
                ),
                label = { Text("E-mail") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
            )
            if (mode != AuthMode.RESET) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    cursorColor = MaterialTheme.colorScheme.primary
                ),
                    label = { Text("Senha") },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { IconButton(onClick = { passwordVisible = !passwordVisible }) { Icon(imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (passwordVisible) "Ocultar senha" else "Mostrar senha", tint = MaterialTheme.colorScheme.onSurfaceVariant) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                if (mode == AuthMode.SIGN_UP) {
                    OutlinedTextField(
                        value = confirmation,
                        onValueChange = { confirmation = it },
                        modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    cursorColor = MaterialTheme.colorScheme.primary
                ),
                        label = { Text("Confirme a senha") },
                        singleLine = true,
                        visualTransformation = if (confirmationVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = { IconButton(onClick = { confirmationVisible = !confirmationVisible }) { Icon(imageVector = if (confirmationVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (confirmationVisible) "Ocultar confirmação" else "Mostrar confirmação", tint = MaterialTheme.colorScheme.onSurfaceVariant) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    if (password.isNotEmpty()) {
                        val hasUpper = password.any { it.isUpperCase() }
                        val hasLower = password.any { it.isLowerCase() }
                        val hasNumber = password.any { it.isDigit() }
                        val hasSpecial = password.any { !it.isLetterOrDigit() }
                        Text("Dica de segurança: use pelo menos 8 caracteres, com maiúsculas, minúsculas, números e símbolos.")
                        Text(
                            "Força da senha: " + listOf(hasUpper, hasLower, hasNumber, hasSpecial).count { it } + "/4 requisitos adicionais",
                            color = if (hasUpper && hasLower && hasNumber && hasSpecial && password.length >= 8) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (confirmation.isNotEmpty()) {
                            Text(
                                if (password == confirmation) "As senhas coincidem." else "As senhas ainda não coincidem.",
                                color = if (password == confirmation) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
            if (mode == AuthMode.SIGN_IN) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = keepSignedIn, onCheckedChange = { keepSignedIn = it })
                    Text("Manter-me conectado neste aparelho", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (mode == AuthMode.SIGN_IN && biometricAvailable) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = enableBiometric, onCheckedChange = { enableBiometric = it })
                    Text("Desbloquear com biometria neste aparelho", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (message != null) {
                Text(
                    message!!,
                    color = if (
                        message!!.contains("incorret", true) ||
                        message!!.contains("não foi", true) ||
                        message!!.contains("sem conexão", true)
                    ) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(
                onClick = {
                    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() ||
                        (mode != AuthMode.RESET && password.length < 8) ||
                        (mode == AuthMode.SIGN_UP && password != confirmation)
                    ) {
                        message = when {
                            !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() -> "Informe um endereço de e-mail válido."
                            mode == AuthMode.SIGN_UP && password != confirmation -> "As senhas precisam ser iguais."
                            else -> "A senha precisa ter pelo menos 8 caracteres."
                        }
                        return@Button
                    }
                    busy = true
                    message = null
                    scope.launch {
                        try {
                            when (mode) {
                                AuthMode.SIGN_IN -> {
                                    SupabaseProvider.client.auth.signInWith(Email) {
                                        this.email = email
                                        this.password = password
                                    }
                                    context.getSharedPreferences("nossa_casa_auth", android.content.Context.MODE_PRIVATE)
                                        .edit().putBoolean("biometric_enabled", enableBiometric)
                                        .putBoolean("keep_signed_in", keepSignedIn)
                                        .putBoolean("recent_password_auth", true).apply()
                                    onAuthenticated()
                                }
                                AuthMode.SIGN_UP -> {
                                    SupabaseProvider.client.auth.signUpWith(Email, redirectUrl = AUTH_REDIRECT) {
                                        this.email = email
                                        this.password = password
                                    }
                                    message = "Cadastro iniciado. Confirme seu e-mail antes de entrar."
                                    mode = AuthMode.SIGN_IN
                                    password = ""
                                    confirmation = ""
                                }
                                AuthMode.RESET -> {
                                    SupabaseProvider.client.auth.resetPasswordForEmail(
                                        email = email,
                                        redirectUrl = AUTH_REDIRECT
                                    )
                                    context.getSharedPreferences("nossa_casa_auth", android.content.Context.MODE_PRIVATE)
                                        .edit().putBoolean("pending_recovery", true).apply()
                                    message = "Se a conta existir, enviaremos um link de recuperação para seu e-mail."
                                    resetCooldownSeconds = 60
                                }
                            }
                        } catch (error: Throwable) {
                            val detail = error.message.orEmpty().lowercase()
                            message = when {
                                detail.contains("rate limit") || detail.contains("too many requests") || detail.contains("email rate limit") -> {
                                    if (mode == AuthMode.RESET) {
                                        resetCooldownSeconds = 3600
                                        "Limite atingido: o serviço permite até 2 e-mails de autenticação por hora no projeto, somando cadastro e recuperação. Aguarde o contador terminar antes de tentar novamente."
                                    } else {
                                        "Limite de envios atingido. O serviço permite até 2 e-mails de autenticação por hora no projeto, somando cadastro e recuperação."
                                    }
                                }
                                detail.contains("invalid_credentials") || detail.contains("invalid login credentials") ->
                                    "E-mail ou senha incorretos. Confira os dados ou toque em \"Esqueci minha senha\"."
                                detail.contains("email not confirmed") ->
                                    "Confirme seu e-mail pelo link enviado antes de entrar."
                                detail.contains("network") || detail.contains("timeout") || detail.contains("connection") ->
                                    "Sem conexão com o servidor. Verifique sua internet e tente novamente."
                                else -> "Não foi possível entrar agora. Tente novamente em instantes."
                            }
                        } finally {
                            busy = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                enabled = !busy && (mode != AuthMode.RESET || resetCooldownSeconds == 0)
            ) {
                if (busy) CircularProgressIndicator()
                else if (mode == AuthMode.RESET && resetCooldownSeconds > 0) {
                    Text("Aguarde %02d:%02d".format(resetCooldownSeconds / 60, resetCooldownSeconds % 60))
                } else Text(
                    when (mode) {
                        AuthMode.SIGN_IN -> "Entrar"
                        AuthMode.SIGN_UP -> "Criar conta"
                        AuthMode.RESET -> "Enviar recuperação"
                    }
                )
            }
            if (mode == AuthMode.RESET && resetCooldownSeconds > 0) {
                Text(
                    "Você poderá solicitar outro e-mail em %02d:%02d.".format(resetCooldownSeconds / 60, resetCooldownSeconds % 60),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            when (mode) {
                AuthMode.SIGN_IN -> {
                    TextButton(onClick = { mode = AuthMode.RESET; message = null }) {
                        Text("Esqueci minha senha")
                    }
                    TextButton(onClick = { mode = AuthMode.SIGN_UP; message = null }) {
                        Text("Criar uma conta")
                    }
                }
                AuthMode.SIGN_UP, AuthMode.RESET -> {
                    TextButton(onClick = { mode = AuthMode.SIGN_IN; message = null }) {
                        Text("Voltar para entrar")
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordUpdateScreen(onCompleted: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmationVisible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BrandMark()
            Text("Criar nova senha", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    cursorColor = MaterialTheme.colorScheme.primary
                ),
                label = { Text("Nova senha") },
                singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { IconButton(onClick = { passwordVisible = !passwordVisible }) { Icon(imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (passwordVisible) "Ocultar senha" else "Mostrar senha", tint = MaterialTheme.colorScheme.onSurfaceVariant) } }
            )
            OutlinedTextField(
                value = confirmation,
                onValueChange = { confirmation = it },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    cursorColor = MaterialTheme.colorScheme.primary
                ),
                label = { Text("Repita a nova senha") },
                singleLine = true,
                visualTransformation = if (confirmationVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { IconButton(onClick = { confirmationVisible = !confirmationVisible }) { Icon(imageVector = if (confirmationVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (confirmationVisible) "Ocultar confirmação" else "Mostrar confirmação", tint = MaterialTheme.colorScheme.onSurfaceVariant) } }
            )
            if (message != null) Text(message!!, color = MaterialTheme.colorScheme.error)
            Button(
                onClick = {
                    if (password.length < 8 || password != confirmation) {
                        message = "As senhas precisam ser iguais e ter pelo menos 8 caracteres."
                        return@Button
                    }
                    busy = true
                    scope.launch {
                        try {
                            SupabaseProvider.client.auth.updateUser { this.password = password }
                            SupabaseProvider.client.auth.signOut()
                            context.getSharedPreferences("nossa_casa_auth", android.content.Context.MODE_PRIVATE)
                                .edit().remove("pending_recovery").apply()
                            onCompleted()
                        } catch (error: Throwable) {
                            message = error.message?.take(180) ?: "Não foi possível atualizar a senha."
                        } finally {
                            busy = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                enabled = !busy
            ) {
                if (busy) CircularProgressIndicator() else Text("Salvar nova senha")
            }
        }
    }
}
