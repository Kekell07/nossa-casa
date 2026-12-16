package br.com.nossacasa

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class HouseholdMembershipDto(
    @SerialName("household_id") val householdId: String
)

@Serializable
internal data class TaskDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("is_done") val isDone: Boolean,
    @SerialName("created_by") val createdBy: String
)

@Serializable
internal data class TaskInsertDto(
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("created_by") val createdBy: String
)

@Serializable
internal data class ShoppingItemDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("created_by") val createdBy: String
)

@Serializable
internal data class ShoppingInsertDto(
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("created_by") val createdBy: String
)

@Serializable
internal data class HouseholdEventDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("event_at") val eventAt: String? = null,
    @SerialName("created_by") val createdBy: String
)

@Serializable
internal data class EventInsertDto(
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("created_by") val createdBy: String
)

internal class HouseholdRepository {
    private val client get() = SupabaseProvider.client

    private suspend fun householdContext(): Pair<String, String> {
        val userId = client.auth.currentUserOrNull()?.id
            ?: error("Sua sessão expirou. Entre novamente.")
        var memberships = client.postgrest["household_members"].select {
            filter {
                eq("user_id", userId)
                eq("status", "active")
            }
        }.decodeList<HouseholdMembershipDto>()

        if (memberships.isEmpty()) {
            client.postgrest.rpc("ensure_personal_household")
            memberships = client.postgrest["household_members"].select {
                filter {
                    eq("user_id", userId)
                    eq("status", "active")
                }
            }.decodeList<HouseholdMembershipDto>()
        }
        val householdId = memberships.firstOrNull()?.householdId
            ?: error("Não encontramos uma residência ativa para esta conta. Confirme seu e-mail e entre novamente.")
        return householdId to userId
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(householdId = householdId, title = title, createdBy = userId)
        ).decodeSingle()
    }

    suspend fun setTaskDone(id: String, done: Boolean) {
        client.postgrest["household_tasks"].update({
            set("is_done", done)
        }) {
            filter { eq("id", id) }
        }
    }

    suspend fun deleteTask(id: String) {
        client.postgrest["household_tasks"].delete {
            filter { eq("id", id) }
        }
    }

    suspend fun loadShopping(): List<ShoppingItemDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["shopping_items"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addShoppingItem(title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(householdId = householdId, title = title, createdBy = userId)
        ).decodeSingle()
    }

    suspend fun deleteShoppingItem(id: String) {
        client.postgrest["shopping_items"].delete {
            filter { eq("id", id) }
        }
    }

    suspend fun loadEvents(): List<HouseholdEventDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_events"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addEvent(title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(householdId = householdId, title = title, createdBy = userId)
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
