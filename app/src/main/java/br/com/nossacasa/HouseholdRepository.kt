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
    @SerialName("is_paid") val isPaid: Boolean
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
    @SerialName("household_id") val householdId: String,
    @SerialName("joined_at") val joinedAt: String? = null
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
    val status: String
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
internal data class PixPaymentDto(
    @SerialName("payment_attempt_id") val paymentAttemptId: String,
    @SerialName("order_id") val orderId: String,
    @SerialName("charge_id") val chargeId: String? = null,
    @SerialName("pix_copy_paste") val pixCopyPaste: String,
    @SerialName("qr_code_png_base64") val qrCodePngBase64: String? = null,
    @SerialName("expires_at") val expiresAt: String,
    val status: String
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
        return client.postgrest["households"].select {
            filter { eq("id", householdId) }
        }.decodeSingle()
    }

    suspend fun loadHouseholdInvites(householdId: String): List<HouseholdInviteDto> {
        return client.postgrest["household_invites"].select {
            filter { eq("household_id", householdId) }
        }.decodeList<HouseholdInviteDto>().filter { it.status == "pending" || it.status == "registered" }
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

    suspend fun createPixPayment(
        householdId: String,
        productId: String,
        customerName: String,
        document: String,
        idempotencyKey: String
    ): PixPaymentDto {
        val response = client.functions.invoke("nossa-casa-create-pix", body = buildJsonObject {
            put("household_id", householdId)
            put("product_id", productId)
            put("customer_name", customerName.trim())
            put("document", document.filter { it.isDigit() })
            put("idempotency_key", idempotencyKey)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            val code = runCatching { JSONObject(body).optString("error") }.getOrDefault("")
            val message = when (code) {
                "valid_checkout_data", "invalid_checkout_data" -> "Confira o nome completo e o CPF/CNPJ."
                "household_admin_required" -> "Somente o administrador da residência pode fazer esta compra."
                "plan_already_active" -> "Este plano já está ativo."
                "plan_change_not_available" -> "Não é possível fazer essa alteração de plano."
                "shared_plan_required" -> "A vaga adicional exige um plano Casal ou Família."
                "provider_not_configured" -> "O pagamento ainda não está configurado no servidor."
                "payment_processing" -> "Já existe uma solicitação de pagamento em processamento."
                "pagbank_order_failed" -> "O PagBank não conseguiu gerar o Pix. Tente novamente."
                else -> "Não foi possível gerar o Pix. Tente novamente."
            }
            error(message)
        }
        val json = JSONObject(body)
        return PixPaymentDto(
            paymentAttemptId = json.getString("payment_attempt_id"),
            orderId = json.getString("order_id"),
            chargeId = json.optString("charge_id").takeIf { it.isNotBlank() && it != "null" },
            pixCopyPaste = json.getString("pix_copy_paste"),
            qrCodePngBase64 = json.optString("qr_code_png_base64").takeIf { it.isNotBlank() && it != "null" },
            expiresAt = json.getString("expires_at"),
            status = json.optString("status", "WAITING")
        )
    }

    suspend fun checkPixPayment(paymentAttemptId: String): String {
        val response = client.functions.invoke("nossa-casa-pix-status", body = buildJsonObject {
            put("payment_attempt_id", paymentAttemptId)
        })
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) error("Não foi possível consultar o pagamento agora.")
        return JSONObject(body).optString("status", "pending")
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
        val saved = client.postgrest["household_member_financial_profiles"].select {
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

    suspend fun addExpense(id: String, title: String, amountMinor: Long, category: String): ExpenseDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_expenses"].upsert(ExpenseInsertDto(id, householdId, title, amountMinor, category, userId)) {
            onConflict = "id"
            select()
        }.decodeSingle()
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

    suspend fun addTask(id: String, title: String): TaskDto {
        val (householdId, userId) = householdContext()
        return client.postgrest["household_tasks"].upsert(TaskInsertDto(id = id, householdId = householdId, title = title, createdBy = userId)) {
            onConflict = "id"
            select()
        }.decodeSingle()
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
        return client.postgrest["shopping_items"].upsert(ShoppingInsertDto(id = id, householdId = householdId, title = title, createdBy = userId)) {
            onConflict = "id"
            select()
        }.decodeSingle()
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
        return client.postgrest["household_events"].upsert(EventInsertDto(id = id, householdId = householdId, title = title, createdBy = userId)) {
            onConflict = "id"
            select()
        }.decodeSingle()
    }

    suspend fun deleteEvent(id: String) {
        client.postgrest["household_events"].delete {
            filter { eq("id", id) }
        }
    }
}
