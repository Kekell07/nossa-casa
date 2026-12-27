package br.com.nossacasa

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
internal data class UserNotificationPreferencesDto(
    @SerialName("user_id") val userId: String,
    val tasks: Boolean = true,
    val finance: Boolean = true,
    val agenda: Boolean = true,
    val messages: Boolean = true,
    val shopping: Boolean = true,
    val habits: Boolean = true,
    val household: Boolean = true,
    @SerialName("updated_at") val updatedAt: String? = null
)

internal class NotificationRepository {
    private val client get() = SupabaseProvider.client

    suspend fun loadPreferences(): UserNotificationPreferencesDto {
        val userId = client.auth.currentUserOrNull()?.id
            ?: error("Sua sessão expirou. Entre novamente.")
        val existing = client.postgrest["user_notification_preferences"].select {
            filter { eq("user_id", userId) }
        }.decodeList<UserNotificationPreferencesDto>().firstOrNull()
        return existing ?: UserNotificationPreferencesDto(userId = userId)
    }

    suspend fun savePreferences(preferences: UserNotificationPreferencesDto): UserNotificationPreferencesDto {
        val userId = client.auth.currentUserOrNull()?.id
            ?: error("Sua sessão expirou. Entre novamente.")
        require(preferences.userId == userId) { "Preferências de outra conta não podem ser alteradas." }
        return client.postgrest["user_notification_preferences"].upsert(buildJsonObject {
            put("user_id", preferences.userId)
            put("tasks", preferences.tasks)
            put("finance", preferences.finance)
            put("agenda", preferences.agenda)
            put("messages", preferences.messages)
            put("shopping", preferences.shopping)
            put("habits", preferences.habits)
            put("household", preferences.household)
            put("updated_at", java.time.Instant.now().toString())
        }) {
            onConflict = "user_id"
            select()
        }.decodeSingle()
    }

    suspend fun registerDeviceToken(token: String) {
        require(token.length in 40..4096) { "Token de dispositivo inválido." }
        val response = client.functions.invoke("nossa-casa-register-device", body = buildJsonObject {
            put("token", token)
            put("action", "register")
        })
        if (response.status.value !in 200..299) {
            error("Não foi possível registrar este aparelho para receber notificações.")
        }
    }
}
