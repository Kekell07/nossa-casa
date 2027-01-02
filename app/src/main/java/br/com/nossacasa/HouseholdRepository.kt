package br.com.nossacasa

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import io.github.jan.supabase.functions.functions
import io.ktor.client.statement.bodyAsText
import org.json.JSONObject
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
    @SerialName("is_paid") val isPaid: Boolean,
    @SerialName("installment_count") val installmentCount: Int? = null,
    @SerialName("first_due_date") val firstDueDate: String? = null
)

@Serializable
internal data class FinanceInsightEntitlementDto(
    @SerialName("entitlement_code") val entitlementCode: String,
    val active: Boolean,
    @SerialName("revoked_at") val revokedAt: String? = null,
    @SerialName("ends_at") val endsAt: String? = null
)

@Serializable
internal data class ExpensePaymentDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    @SerialName("expense_id") val expenseId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("paid_at") val paidAt: String
)

@Serializable
internal data class ExpensePaymentInsertDto(
    @SerialName("household_id") val householdId: String,
    @SerialName("expense_id") val expenseId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("recorded_by") val recordedBy: String
)

@Serializable
internal data class ExpenseAllocationDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    @SerialName("expense_id") val expenseId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("allocation_note") val allocationNote: String? = null,
    @SerialName("created_by") val createdBy: String
)

@Serializable
internal data class ExpenseAllocationInsertDto(
    @SerialName("household_id") val householdId: String,
    @SerialName("expense_id") val expenseId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("allocation_note") val allocationNote: String? = null,
    @SerialName("created_by") val createdBy: String
)

@Serializable
internal data class ExpenseInsertDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("amount_minor") val amountMinor: Long,
    val category: String,
    @SerialName("created_by") val createdBy: String,
    @SerialName("installment_count") val installmentCount: Int? = null,
    @SerialName("first_due_date") val firstDueDate: String? = null
)

@Serializable
internal data class ExpenseInstallmentDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    @SerialName("expense_id") val expenseId: String,
    @SerialName("installment_number") val installmentNumber: Int,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("due_date") val dueDate: String,
    @SerialName("paid_at") val paidAt: String? = null,
    @SerialName("paid_by") val paidBy: String? = null
)

@Serializable
internal data class ExpenseInstallmentInsertDto(
    @SerialName("household_id") val householdId: String,
    @SerialName("expense_id") val expenseId: String,
    @SerialName("installment_number") val installmentNumber: Int,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("due_date") val dueDate: String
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
    @SerialName("household_id") val householdId: String,
    @SerialName("joined_at") val joinedAt: String? = null
)

@Serializable
internal data class TaskDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("is_done") val isDone: Boolean,
    @SerialName("created_by") val createdBy: String,
    @SerialName("due_date") val dueDate: String? = null,
    val priority: String = "normal",
    @SerialName("assigned_to") val assignedTo: String? = null,
    @SerialName("completed_by") val completedBy: String? = null,
    @SerialName("completed_at") val completedAt: String? = null
)

@Serializable
internal data class TaskInsertDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("created_by") val createdBy: String,
    @SerialName("due_date") val dueDate: String? = null,
    val priority: String = "normal",
    @SerialName("assigned_to") val assignedTo: String? = null
)

@Serializable
internal data class ShoppingItemDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("created_by") val createdBy: String,
    @SerialName("is_in_cart") val isInCart: Boolean = false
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
    @SerialName("event_date") val eventDate: String? = null,
    @SerialName("event_time") val eventTime: String? = null,
    val recurrence: String = "none",
    @SerialName("custom_recurrence") val customRecurrence: String? = null,
    @SerialName("is_reminder") val isReminder: Boolean = false,
    @SerialName("reminder_minutes_before") val reminderMinutesBefore: Int? = null,
    @SerialName("created_by") val createdBy: String
)

@Serializable
internal data class EventInsertDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    val title: String,
    @SerialName("event_date") val eventDate: String? = null,
    @SerialName("event_time") val eventTime: String? = null,
    val recurrence: String = "none",
    @SerialName("custom_recurrence") val customRecurrence: String? = null,
    @SerialName("is_reminder") val isReminder: Boolean = false,
    @SerialName("reminder_minutes_before") val reminderMinutesBefore: Int? = null,
    @SerialName("created_by") val createdBy: String
)

@Serializable
internal data class MemberFinanceProfileDto(
    @SerialName("household_id") val householdId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("monthly_income_minor") val monthlyIncomeMinor: Long,
    @SerialName("distributable_income_minor") val distributableIncomeMinor: Long,
    @SerialName("currency_code") val currencyCode: String = "BRL",
    @SerialName("updated_by") val updatedBy: String? = null
)

@Serializable
internal data class MemberFinanceDisplayDto(
    @SerialName("user_id") val userId: String,
    @SerialName("display_name") val displayName: String
)

@Serializable
internal data class HouseholdFinanceSettingDto(
    @SerialName("household_id") val householdId: String,
    @SerialName("division_model_key") val divisionModelKey: String,
    @SerialName("custom_rules") val customRules: kotlinx.serialization.json.JsonObject = kotlinx.serialization.json.buildJsonObject {},
    @SerialName("updated_by") val updatedBy: String
)

@Serializable
internal data class HouseholdSummaryDto(
    val id: String,
    val name: String,
    @SerialName("plan_code") val planCode: String,
    @SerialName("owner_user_id") val ownerUserId: String
)

@Serializable
internal data class HouseholdEffectivePlanDto(
    @SerialName("plan_code") val planCode: String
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
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("accepted_by") val acceptedBy: String? = null
)

@Serializable
internal data class InviteAcceptanceResultDto(val result: String)

@Serializable
internal data class InviteCodeDto(val code: String)

@Serializable
internal data class HouseholdMemberDto(
    @SerialName("user_id") val userId: String,
    val role: String,
    val status: String,
    @SerialName("display_name") val displayName: String? = null
)


@Serializable
internal data class ChatMessageDto(
    val id: String,
    @SerialName("household_id") val householdId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
    val senderName: String = "Integrante"
)

@Serializable
internal data class ChatMemberNameDto(
    @SerialName("user_id") val userId: String,
    @SerialName("display_name") val displayName: String
)

@Serializable
internal data class ProfileDisplayNameDto(
    @SerialName("user_id") val userId: String,
    @SerialName("display_name") val displayName: String
)

@Serializable
internal data class ChatMessageInsertDto(
    @SerialName("household_id") val householdId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String
)

@Serializable
internal data class HouseholdCapacityDto(
    @SerialName("plan_code") val planCode: String,
    @SerialName("base_seats") val baseSeats: Int,
    @SerialName("extra_seats") val extraSeats: Int,
    @SerialName("occupied_seats") val occupiedSeats: Int,
    @SerialName("available_seats") val availableSeats: Int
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
        val householdId = memberships.maxByOrNull { it.joinedAt.orEmpty() }?.householdId
            ?: error("Não encontramos uma residência ativa para esta conta. Confirme seu e-mail e entre novamente.")
        return householdId to userId
    }


    suspend fun loadHouseholdSummary(): HouseholdSummaryDto {
        val (householdId, _) = householdContext()
        val household = client.postgrest["households"].select {
            filter { eq("id", householdId) }
        }.decodeSingle<HouseholdSummaryDto>()
        val effectivePlan = client.postgrest.rpc("get_household_effective_plan", buildJsonObject {
            put("target_household", householdId)
        }).decodeList<HouseholdEffectivePlanDto>().firstOrNull()?.planCode
        return household.copy(planCode = effectivePlan ?: household.planCode)
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId) }
        }.decodeList<HouseholdInviteDto>().filter { it.status == "pending" || it.status == "registered" }
    }

    suspend fun loadHouseholdMembers(householdId: String): List<HouseholdMemberDto> {
        val activeMembers = client.postgrest["household_members"].select {
            filter { eq("household_id", householdId); eq("status", "active") }
        }.decodeList<HouseholdMemberDto>()
        val displayNames = client.postgrest["household_chat_profiles"].select(
            columns = io.github.jan.supabase.postgrest.query.Columns.list("user_id", "display_name")
        ).decodeList<ChatMemberNameDto>().associate { it.userId to it.displayName }
        return activeMembers.map { member ->
            member.copy(displayName = displayNames[member.userId])
        }
    }

    suspend fun removeHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("remove_household_member", buildJsonObject {
            put("target_household", householdId)
            put("target_user", userId)
        })
    }

    suspend fun blockHouseholdMember(householdId: String, userId: String) {
        client.postgrest.rpc("block_household_member", buildJsonObject {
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

    suspend fun loadMyInviteCode(): String {
        return client.postgrest.rpc("get_my_household_invite_code").decodeSingle<InviteCodeDto>().code
    }

    suspend fun joinHouseholdByInviteCode(code: String): String {
        return client.postgrest.rpc("join_household_by_invite_code", buildJsonObject {
            put("invite_code_input", code)
        }).decodeSingle<InviteAcceptanceResultDto>().result
    }

    suspend fun sendAppIntroEmail(email: String): String {
        val response = client.functions.invoke("nossa-casa-app-intro-email", body = buildJsonObject {
            put("email", email)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) error(body.ifBlank { "email_provider_not_configured" })
        return body
    }

    suspend fun sendEmailInvite(householdId: String, email: String, inviteCode: String): String {
        val response = client.functions.invoke("nossa-casa-household-invite-email", body = buildJsonObject {
            put("household_id", householdId)
            put("email", email)
            put("invite_code", inviteCode)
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

    suspend fun acceptInvite(token: String): String {
        return client.postgrest.rpc("accept_household_invite", buildJsonObject {
            put("invite_token", token)
        }).decodeSingle<InviteAcceptanceResultDto>().result
    }

    suspend fun approveHouseholdReferral(inviteId: String) {
        client.postgrest.rpc("approve_household_referral", buildJsonObject {
            put("target_invite", inviteId)
        })
    }


    suspend fun loadHouseholdCapacity(householdId: String): HouseholdCapacityDto {
        return client.postgrest.rpc("get_household_capacity", buildJsonObject {
            put("target_household", householdId)
        }).decodeList<HouseholdCapacityDto>().firstOrNull()
            ?: error("Não foi possível consultar as vagas da residência.")
    }


    suspend fun verifyGooglePlayPurchase(
        householdId: String,
        productId: String,
        purchaseToken: String
    ): String {
        val response = client.functions.invoke("nossa-casa-verify-google-play", body = buildJsonObject {
            put("household_id", householdId)
            put("product_id", productId)
            put("purchase_token", purchaseToken)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            val code = runCatching { JSONObject(body).optString("error") }.getOrDefault("")
            val message = when (code) {
                "google_play_not_configured" -> "A validação da Google Play ainda está sendo configurada."
                "google_authorization_failed", "google_purchase_lookup_failed" -> "Não foi possível confirmar a compra com a Google Play. Tente novamente."
                "purchase_pending" -> "A compra ainda está pendente na Google Play."
                "purchase_account_mismatch" -> "A compra não corresponde à conta conectada no Nossa Casa."
                "household_admin_required" -> "Somente o administrador da residência pode contratar um plano."
                "plan_already_active" -> "Este plano já está ativo."
                "plan_downgrade_not_allowed" -> "Não é possível voltar para um plano anterior nesta conta."
                "shared_plan_required" -> "A vaga adicional exige um plano Casal ou Família."
                "product_unavailable" -> "Este produto ainda não está habilitado para compra na Google Play."
                "purchase_token_already_used" -> "Esta compra já está vinculada a outra conta ou residência."
                else -> "Não foi possível validar a compra. Nenhum acesso foi liberado."
            }
            error(message)
        }
        return JSONObject(body).optString("status", "verified")
    }

    suspend fun loadChatMessages(): List<ChatMessageDto> {
        val (householdId, _) = householdContext()
        val messages = client.postgrest["household_messages"].select {
            filter { eq("household_id", householdId) }
        }.decodeList<ChatMessageDto>().sortedBy { it.createdAt }
        val names = client.postgrest["household_chat_profiles"].select()
            .decodeList<ChatMemberNameDto>()
            .associate { it.userId to it.displayName }
        return messages.map { it.copy(senderName = names[it.senderId] ?: "Integrante") }
    }

    suspend fun sendChatMessage(body: String) {
        val cleanBody = body.trim()
        require(cleanBody.isNotEmpty() && cleanBody.length <= 1000) { "A mensagem deve ter entre 1 e 1000 caracteres." }
        val (householdId, userId) = householdContext()
        client.postgrest["household_messages"].insert(
            ChatMessageInsertDto(householdId = householdId, senderId = userId, body = cleanBody)
        )
    }

    suspend fun loadMyDisplayName(): String {
        val userId = client.auth.currentUserOrNull()?.id ?: error("authentication_required")
        return client.postgrest["profiles"].select(
            columns = io.github.jan.supabase.postgrest.query.Columns.list("user_id", "display_name")
        ) {
            filter { eq("user_id", userId) }
        }.decodeList<ProfileDisplayNameDto>().firstOrNull()?.displayName.orEmpty()
    }

    suspend fun saveMyDisplayName(name: String) {
        val userId = client.auth.currentUserOrNull()?.id ?: error("authentication_required")
        val cleanName = name.trim().take(60)
        require(cleanName.isNotEmpty()) { "Informe um nome válido." }
        client.postgrest["profiles"].upsert(ProfileDisplayNameDto(userId, cleanName))
    }

    suspend fun loadMemberFinanceProfiles(): List<MemberFinanceProfileDto> {
        val (householdId, _) = householdContext()
        val saved = client.postgrest["household_member_financial_profiles"].select(
            columns = io.github.jan.supabase.postgrest.query.Columns.list(
                "household_id",
                "user_id",
                "monthly_income_minor",
                "distributable_income_minor",
                "currency_code",
                "updated_by"
            )
        ) {
            filter { eq("household_id", householdId) }
        }.decodeList<MemberFinanceProfileDto>().associateBy { it.userId }
        return loadHouseholdMembers(householdId).map { member ->
            saved[member.userId] ?: MemberFinanceProfileDto(householdId, member.userId, 0L, 0L)
        }
    }

    suspend fun loadMemberFinanceNames(): Map<String, String> {
        val (householdId, _) = householdContext()
        val members = loadHouseholdMembers(householdId)
        val names = client.postgrest["household_chat_profiles"].select()
            .decodeList<MemberFinanceDisplayDto>().associate { it.userId to it.displayName }
        return members.associate { it.userId to (names[it.userId] ?: "Morador") }
    }

    suspend fun saveMyFinanceProfile(monthlyIncomeMinor: Long, distributableIncomeMinor: Long) {
        require(monthlyIncomeMinor >= 0 && distributableIncomeMinor >= 0)
        val (householdId, userId) = householdContext()
        require(distributableIncomeMinor <= monthlyIncomeMinor) {
            "O valor disponível para a casa não pode superar a renda recebida."
        }
        client.postgrest["household_member_financial_profiles"].upsert(
            MemberFinanceProfileDto(householdId, userId, monthlyIncomeMinor, distributableIncomeMinor, updatedBy = userId)
        ) { onConflict = "household_id,user_id" }
    }

    suspend fun loadFinanceSetting(): HouseholdFinanceSettingDto? {
        val (householdId, _) = householdContext()
        return client.postgrest["household_finance_settings"].select {
            filter { eq("household_id", householdId) }
        }.decodeList<HouseholdFinanceSettingDto>().firstOrNull()
    }

    suspend fun saveFinanceModel(modelKey: String) {
        val allowed = setOf("assigned_bills", "joint_pool", "equal_split", "proportional_split", "custom_split")
        require(modelKey in allowed) { "Modelo de divisão inválido." }
        val (householdId, userId) = householdContext()
        if (modelKey != "assigned_bills") {
            val plan = loadHouseholdSummary().planCode.lowercase()
            require(plan in setOf("casal", "familia")) {
                "Este modelo está disponível nos planos Casal e Família."
            }
        }
        client.postgrest["household_finance_settings"].upsert(
            HouseholdFinanceSettingDto(householdId, modelKey, updatedBy = userId)
        ) { onConflict = "household_id" }
    }

    suspend fun loadExpenseAllocations(expenseId: String): List<ExpenseAllocationDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expense_allocations"].select {
            filter { eq("household_id", householdId); eq("expense_id", expenseId) }
        }.decodeList()
    }

    suspend fun saveExpenseAllocations(expenseId: String, amountsByUser: Map<String, Long>) {
        val (householdId, _) = householdContext()
        require(amountsByUser.values.all { it >= 0 }) { "Os valores não podem ser negativos." }
        val allocations = buildJsonArray {
            amountsByUser.forEach { (memberId, amount) ->
                add(buildJsonObject {
                    put("user_id", memberId)
                    put("amount_minor", amount)
                })
            }
        }
        client.postgrest.rpc("replace_household_expense_allocations", buildJsonObject {
            put("p_expense_id", expenseId)
            put("p_allocations", allocations)
        })
    }

    suspend fun loadExpenses(): List<ExpenseDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expenses"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addExpense(
        id: String,
        title: String,
        amountMinor: Long,
        category: String,
        installmentCount: Int? = null,
        firstDueDate: String? = null
    ): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].upsert(
            ExpenseInsertDto(id, householdId, title, amountMinor, category, userId, installmentCount, firstDueDate)
        ) {
            onConflict = "id"
            select()
        }.decodeSingle()
    }

    suspend fun loadExpenseInstallments(): List<ExpenseInstallmentDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expense_installments"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun createExpenseInstallments(
        expenseId: String,
        count: Int,
        firstDueDate: String,
        installmentAmountMinor: Long
    ) {
        require(count in 1..180) { "A quantidade deve ficar entre 1 e 180 parcelas." }
        require(installmentAmountMinor > 0L) { "O valor de cada parcela deve ser maior que zero." }
        val (householdId, _) = householdContext()
        val firstDate = java.time.LocalDate.parse(firstDueDate)
        val rows = (1..count).map { number ->
            ExpenseInstallmentInsertDto(
                householdId = householdId,
                expenseId = expenseId,
                installmentNumber = number,
                amountMinor = installmentAmountMinor,
                dueDate = firstDate.plusMonths((number - 1).toLong()).toString()
            )
        }
        client.postgrest["household_expense_installments"].insert(rows)
    }

    suspend fun setExpenseInstallmentPaid(id: String, paid: Boolean) {
        val (_, userId) = householdContext()
        val paidAt: String? = if (paid) java.time.Instant.now().toString() else null
        val paidBy: String? = if (paid) userId else null
        client.postgrest["household_expense_installments"].update({
            set("paid_at", paidAt)
            set("paid_by", paidBy)
        }) { filter { eq("id", id) } }
    }

    suspend fun hasFinanceInsights(): Boolean {
        val (householdId, _) = householdContext()
        val entitlements = client.postgrest["entitlements"].select(
            columns = io.github.jan.supabase.postgrest.query.Columns.list(
                "entitlement_code", "active", "revoked_at", "ends_at"
            )
        ) {
            filter {
                eq("household_id", householdId)
                eq("entitlement_code", "finance_insights")
                eq("active", true)
            }
        }.decodeList<FinanceInsightEntitlementDto>()
        val now = java.time.Instant.now()
        return entitlements.any { it.revokedAt.isNullOrBlank() && (it.endsAt.isNullOrBlank() || runCatching {
            java.time.Instant.parse(it.endsAt).isAfter(now)
        }.getOrDefault(false)) }
    }

    suspend fun loadExpensePayments(): List<ExpensePaymentDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_expense_payments"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun recordExpensePayment(expenseId: String, amountMinor: Long) {
        require(amountMinor > 0L) { "Informe um valor de pagamento maior que zero." }
        val (householdId, userId) = householdContext()
        client.postgrest["household_expense_payments"].insert(
            ExpensePaymentInsertDto(householdId, expenseId, userId, amountMinor, userId)
        )
    }

    suspend fun setExpensePaid(id: String, paid: Boolean) {
        client.postgrest["household_expenses"].update({
            set("is_paid", paid)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteExpense(id: String) {
        // Remove dependent records first so deletion does not leave orphaned finance data.
        client.postgrest["household_expense_installments"].delete { filter { eq("expense_id", id) } }
        client.postgrest["household_expense_allocations"].delete { filter { eq("expense_id", id) } }
        client.postgrest["household_expense_payments"].delete { filter { eq("expense_id", id) } }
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
        return client.postgrest["household_budgets"].upsert(BudgetInsertDto(id, householdId, category, monthStart, limitMinor, userId)) {
            onConflict = "id"
            select()
        }.decodeSingle()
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
        client.postgrest["household_habits"].update({
            set("title", title)
            set("frequency", frequency)
        }) { filter { eq("id", id) } }
    }

    suspend fun deleteHabit(id: String) {
        client.postgrest["household_habits"].delete { filter { eq("id", id) } }
    }

    suspend fun addHabit(id: String, title: String, frequency: String): HabitDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_habits"].upsert(HabitInsertDto(id, householdId, title, frequency, userId)) {
            onConflict = "id"
            select()
        }.decodeSingle()
    }


    suspend fun loadCompletedHabitsToday(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); eq("completed_on", today) }
        }.decodeList()
    }

    suspend fun loadHabitCompletionsLast7Days(): List<HabitCompletionDto> {
        val (householdId, _) = householdContext()
        val startDate = java.time.LocalDate.now().minusDays(6).toString()
        return client.postgrest["household_habit_completions"].select {
            filter { eq("household_id", householdId); gte("completed_on", startDate) }
        }.decodeList()
    }

    suspend fun completeHabit(habitId: String) {
        val (householdId, userId) = householdContext()
        client.postgrest["household_habit_completions"].insert(
            HabitCompletionInsertDto(householdId, habitId, userId)
        )
    }

    suspend fun undoHabitCompletion(habitId: String) {
        val (_, userId) = householdContext()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        client.postgrest["household_habit_completions"].delete {
            filter {
                eq("habit_id", habitId)
                eq("completed_on", today)
                eq("completed_by", userId)
            }
        }
    }

    suspend fun loadTasks(): List<TaskDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_tasks"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addTask(id: String, title: String, dueDate: String? = null, priority: String = "normal", assignedTo: String? = null): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].upsert(TaskInsertDto(id, householdId, title, userId, dueDate, priority, assignedTo)) {
            onConflict = "id"
            select()
        }.decodeSingle()
    }

    suspend fun updateTaskDetails(id: String, dueDate: String?, priority: String, assignedTo: String?) {
        client.postgrest["household_tasks"].update({
            set("due_date", dueDate)
            set("priority", priority)
            set("assigned_to", assignedTo)
        }) {
            filter { eq("id", id) }
        }
    }

    suspend fun setTaskDone(id: String, done: Boolean, completedBy: String? = null) {
        if (done) require(!completedBy.isNullOrBlank()) { "Selecione quem concluiu a tarefa." }
        client.postgrest["household_tasks"].update({
            set("is_done", done)
            set("completed_by", if (done) completedBy else null)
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
        return client.postgrest["shopping_items"].upsert(ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId)) {
            onConflict = "id"
            select()
        }.decodeSingle()
    }

    suspend fun setShoppingItemInCart(id: String, inCart: Boolean) {
        client.postgrest["shopping_items"].update({
            set("is_in_cart", inCart)
        }) {
            filter { eq("id", id) }
        }
    }

    suspend fun deleteShoppingItem(id: String) {
        client.postgrest["shopping_items"].delete {
            filter { eq("id", id) }
        }
    }

    suspend fun deleteAllShoppingItems() {
        val (householdId, _) = householdContext()
        client.postgrest["shopping_items"].delete {
            filter { eq("household_id", householdId) }
        }
    }

    suspend fun loadEvents(): List<HouseholdEventDto> {
        val (householdId, _) = householdContext()
        return client.postgrest["household_events"].select {
            filter { eq("household_id", householdId) }
        }.decodeList()
    }

    suspend fun addEvent(id: String, title: String, eventDate: String? = null, recurrence: String = "none", customRecurrence: String? = null, isReminder: Boolean = false, eventTime: String? = null, reminderMinutesBefore: Int? = null): HouseholdEventDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_events"].upsert(EventInsertDto(id = id, householdId = householdId, title = title, eventDate = eventDate, eventTime = eventTime, recurrence = recurrence, customRecurrence = customRecurrence, isReminder = isReminder, reminderMinutesBefore = reminderMinutesBefore, createdBy = userId)) {
            onConflict = "id"
            select()
        }.decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }

    suspend fun deleteAllEvents() {
        val (householdId, _) = householdContext()
        client.postgrest["household_events"].delete {
            filter { eq("household_id", householdId) }
        }
    }
}
