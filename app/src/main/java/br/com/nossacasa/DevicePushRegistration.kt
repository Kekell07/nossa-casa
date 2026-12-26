package br.com.nossacasa

import android.content.Context
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.currentSessionOrNull
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

internal object DevicePushRegistration {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun register(context: Context, token: String) {
        scope.launch {
            runCatching {
                val session = SupabaseProvider.client.auth.currentSessionOrNull() ?: return@runCatching
                HttpClient(Android).use { client ->
                    client.post("${BuildConfig.SUPABASE_URL}/functions/v1/nossa-casa-register-device") {
                        header("Authorization", "Bearer ${session.accessToken}")
                        header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                        contentType(ContentType.Application.Json)
                        setBody(mapOf("token" to token))
                    }
                }
            }
        }
    }
}

class CasaFirebaseMessagingService : com.google.firebase.messaging.FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        DevicePushRegistration.register(applicationContext, token)
    }

    override fun onMessageReceived(message: com.google.firebase.messaging.RemoteMessage) {
        CasaNotificationManager.initialize(applicationContext)
        CasaNotificationManager.showRemoteNotification(
            applicationContext,
            message.notification?.title ?: message.data["title"].orEmpty(),
            message.notification?.body ?: message.data["body"].orEmpty()
        )
    }
}
