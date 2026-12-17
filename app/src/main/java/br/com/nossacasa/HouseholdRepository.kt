package br.com.nossacasa

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.put
import io.github.jan.supabase.functions.functions
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


@Serializable
internal data class ExpenseDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("amount_minor") val amountMinor: Long,
    val category: String,
    @SerialName("expense_date") val expenseDate: String,
    @SerialName("is_paid") val isPaid: Boolean
)

@Serializable
internal data class ExpenseInsertDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("amount_minor") val amountMinor: Long,
    val category: String,
    @SerialName("created_by") val createdBy: String
)


@Serializable
internal data class BudgetDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val category: String,
    @SerialName("month_start") val monthStart: String,
    @SerialName("limit_minor") val limitMinor: Long
)

@Serializable
internal data class BudgetInsertDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val category: String,
    @SerialName("month_start") val monthStart: String,
    @SerialName("limit_minor") val limitMinor: Long,
    @SerialName("created_by") val createdBy: String
)

@Serializable
internal data class HabitDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    val frequency: String,
    val active: Boolean
)


@Serializable
internal data class HabitCompletionDto(
    val id: String,
    @SerialName("habit_id") val habitId: String,
    @SerialName("completed_on") val completedOn: String
)

@Serializable
internal data class HabitInsertDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    val frequency: String,
    @SerialName("created_by") val createdBy: String
)

@Serializable
internal data class HabitCompletionInsertDto(
    @SerialName("household_id") val householdId: String,
    @SerialName("habit_id") val habitId: String,
    @SerialName("completed_by") val completedBy: String
)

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
    val id: String,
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
    val id: String,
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
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("created_by") val createdBy: String
)

@Serializable
internal data class HouseholdSummaryDto(
    val id: String,
    val name: String,
    @SerialName("plan_code") val planCode: String,
    @SerialName("owner_user_id") val ownerUserId: String
)

@Serializable
internal data class HouseholdInviteCreatedDto(
    @SerialName("invite_id") val inviteId: String,
    @SerialName("invite_token") val inviteToken: String,
    @SerialName("expires_at") val expiresAt: String
)

@Serializable
internal data class HouseholdInviteDto(
    val id: String,
    @SerialName("invite_type") val inviteType: String,
    @SerialName("invited_email") val invitedEmail: String? = null,
    val status: String,
    @SerialName("expires_at") val expiresAt: String
)

@Serializable
internal data class HouseholdMemberDto(
    @SerialName("user_id") val userId: String,
    val role: String,
    val status: String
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


    suspend fun loadHouseholdSummary(): HouseholdSummaryDto {
        val (householdId, _) = householdContext()
        return client.postgrest["households"].select {
            filter { eq("id", householdId) }
        }.decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto(id, householdId, title, amountMinor, category, userId))) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId))) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            buildJsonArray { add(Json.encodeToJsonElement(HabitInsertDto.serializer(), HabitInsertDto(id, householdId, title, frequency, userId))) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            buildJsonArray { add(Json.encodeToJsonElement(TaskInsertDto.serializer(), TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId))) }, upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            buildJsonArray { add(Json.encodeToJsonElement(ShoppingInsertDto.serializer(), ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId))) }, upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            buildJsonArray { add(Json.encodeToJsonElement(EventInsertDto.serializer(), EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId))) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(HabitInsertDto.serializer(), HabitInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(TaskInsertDto.serializer(), TaskInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(HabitInsertDto.serializer(), HabitInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ShoppingInsertDto.serializer(), ShoppingInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(HabitInsertDto.serializer(), HabitInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(TaskInsertDto.serializer(), TaskInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(HabitInsertDto.serializer(), HabitInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(EventInsertDto.serializer(), EventInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(HabitInsertDto.serializer(), HabitInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(TaskInsertDto.serializer(), TaskInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(HabitInsertDto.serializer(), HabitInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ShoppingInsertDto.serializer(), ShoppingInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(HabitInsertDto.serializer(), HabitInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(TaskInsertDto.serializer(), TaskInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(HabitInsertDto.serializer(), HabitInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(BudgetInsertDto.serializer(), BudgetInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
            buildJsonArray { add(Json.encodeToJsonElement(ExpenseInsertDto.serializer(), ExpenseInsertDto)) }, upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId); eq("status", "pending") }
        }.decodeList()
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        return client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList()
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun createLinkInvite(householdId: String): HouseholdInviteCreatedDto {
        val result = client.postgrest.rpc("create_household_invite", buildJsonObject {
            put("target_household", householdId)
            put("invite_kind", "link")
        }).decodeList<HouseholdInviteCreatedDto>()
        return result.firstOrNull() ?: error("Não foi possível criar o convite.")
    }

    suspend fun sendEmailInvite(householdId: String, email: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error(body.ifBlank { "Não foi possível enviar o convite. Verifique o e-mail e tente novamente." })
        }
        return body
    }

    suspend fun revokeInvite(inviteId: String) {
        client.postgrest.rpc("revoke_household_invite", buildJsonObject {
            put("invite_id", inviteId)
        })
    }

    suspend fun acceptInvite(token: String) {
        client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].insert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest["household_expenses"].delete { filter { eq("id", id) } }
    }


    suspend fun loadBudgets(): List<BudgetDto> {
        val (householdId, _) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].select {
            filter { eq("household_id", householdId); eq("month_start", monthStart) }
        }.decodeList()
    }

    suspend fun addBudget(id: String, category: String, limitMinor: Long): BudgetDto {
        val (householdId, userId) = householdContext()
        val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_budgets"].insert(
            BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun updateBudget(id: String, category: String, limitMinor: Long) {
        client.postgrest["household_budgets"].update({
            set("category", category)
            set("limit_minor", limitMinor)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteBudget(id: String) {
        client.postgrest["household_budgets"].delete { filter { eq("id", id) } }
    }

    suspend fun loadHabits(): List<HabitDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_habits"].select {
            filter { eq("household_id", householdId); eq("active", true) }
        }.decodeList()
    }

    suspend fun updateHabit(id: String, title: String, frequency: String) {
        client.postgrest["household_habits"].update({ set("title", title); set("frequency", frequency) }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].insert(
            HabitInsertDto(id, householdId, title, frequency, userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].insert(
            TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addShoppingItem(id: String, title: String): ShoppingItemDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["shopping_items"].insert(
            ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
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

    suspend fun addEvent(id: String, title: String): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].insert(
            EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId), upsert = true, onConflict = "id"
        ).decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
