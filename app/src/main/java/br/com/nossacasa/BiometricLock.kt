package br.com.nossacasa

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

@Composable
internal fun BiometricLockScreen(
    onUnlocked: () -> Unit,
    onContinueWithoutBiometric: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as FragmentActivity
    val unlockedCallback = rememberUpdatedState(onUnlocked)
    val prompt = remember(activity) {
        BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    unlockedCallback.value()
                }
            }
        )
    }
    val promptInfo = remember {
        BiometricPrompt.PromptInfo.Builder()
            .setTitle("Desbloquear Nossa Casa")
            .setSubtitle("Confirme sua identidade para acessar sua residência")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .setNegativeButtonText("Cancelar")
            .build()
    }

    LaunchedEffect(prompt) {
        prompt.authenticate(promptInfo)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Nossa Casa", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        Text("Seu acesso está salvo. Use a biometria para continuar.")
        Spacer(Modifier.height(20.dp))
        Button(onClick = { prompt.authenticate(promptInfo) }) {
            Text("Tentar novamente")
        }
        TextButton(onClick = onContinueWithoutBiometric) {
            Text("Continuar sem biometria")
        }
    }
}
