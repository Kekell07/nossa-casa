package br.com.nossacasa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import io.github.jan.supabase.auth.auth

@Composable
internal fun FinanceScreen(expenses: MutableList<ExpenseDto>, budgets: MutableList<BudgetDto>, repository: HouseholdRepository) {
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Casa") }
    var budgetCategory by remember { mutableStateOf("Casa") }
    var budgetLimit by remember { mutableStateOf("") }
    var editingBudgetId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val total = expenses.sumOf { it.amountMinor }
    val unpaid = expenses.filterNot { it.isPaid }.sumOf { it.amountMinor }

    Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Finanças da casa", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Acompanhe despesas e pagamentos da residência.")

        var monthlyIncome by remember { mutableStateOf("") }
        var distributableIncome by remember { mutableStateOf("") }
        var financeProfiles by remember { mutableStateOf<List<MemberFinanceProfileDto>>(emptyList()) }
        var financeNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
        var currentFinanceUser by remember { mutableStateOf("") }
        var financeModel by remember { mutableStateOf("assigned_bills") }
        var financeLoading by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            try {
                currentFinanceUser = SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty()
                financeProfiles = repository.loadMemberFinanceProfiles()
                financeNames = repository.loadMemberFinanceNames()
                val mine = financeProfiles.firstOrNull { it.userId == currentFinanceUser }
                monthlyIncome = if (mine == null || mine.monthlyIncomeMinor == 0L) "" else String.format(java.util.Locale.US, "%.2f", mine.monthlyIncomeMinor / 100.0)
                distributableIncome = if (mine == null || mine.distributableIncomeMinor == 0L) "" else String.format(java.util.Locale.US, "%.2f", mine.distributableIncomeMinor / 100.0)
                financeModel = repository.loadFinanceSetting()?.divisionModelKey ?: "assigned_bills"
            } catch (_: Throwable) {
                message = "Não foi possível carregar os dados financeiros dos moradores."
            } finally { financeLoading = false }
        }
        val monthlyCents = monthlyIncome.trim().replace(",", ".").toBigDecimalOrNull()?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() } ?: 0L
        val distributableCents = distributableIncome.trim().replace(",", ".").toBigDecimalOrNull()?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() } ?: 0L
        val totalHouseholdIncome = financeProfiles.sumOf { it.monthlyIncomeMinor }
        val totalHouseholdAvailable = financeProfiles.sumOf { it.distributableIncomeMinor }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Renda e contribuição dos moradores", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Informe quanto você recebe e quanto realmente pode destinar à casa depois de pagar suas contas pessoais.")
                OutlinedTextField(monthlyIncome, { monthlyIncome = it }, Modifier.fillMaxWidth(), label = { Text("Minha renda mensal recebida (R$)") }, singleLine = true)
                OutlinedTextField(distributableIncome, { distributableIncome = it }, Modifier.fillMaxWidth(), label = { Text("Quanto posso disponibilizar para a casa (R$)") }, singleLine = true)
                Text("Exemplo: recebe R$ 3.500, paga R$ 1.500 em contas pessoais e disponibiliza R$ 2.000.", style = MaterialTheme.typography.bodySmall)
                Button(enabled = !financeLoading, onClick = {
                    if (monthlyCents < 0 || distributableCents < 0 || distributableCents > monthlyCents) {
                        message = "O valor disponível deve ser igual ou menor que a renda recebida."
                    } else {
                        scope.launch {
                            try {
                                repository.saveMyFinanceProfile(monthlyCents, distributableCents)
                                financeProfiles = repository.loadMemberFinanceProfiles()
                                financeNames = repository.loadMemberFinanceNames()
                                message = "Seus valores foram salvos."
                            } catch (error: Throwable) { message = error.message ?: "Não foi possível salvar seus valores." }
                        }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Salvar meus valores") }
                Text("Renda recebida da residência: " + formatMoney(totalHouseholdIncome), fontWeight = FontWeight.SemiBold)
                Text("Disponível para as despesas da casa: " + formatMoney(totalHouseholdAvailable), fontWeight = FontWeight.Bold)
                if (financeProfiles.isNotEmpty()) {
                    Text("Por morador", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    financeProfiles.forEach { profile ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(financeNames[profile.userId] ?: "Morador", fontWeight = FontWeight.SemiBold)
                            Text("Recebe: " + formatMoney(profile.monthlyIncomeMinor) + " • Disponibiliza: " + formatMoney(profile.distributableIncomeMinor), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        Text("Modelo de divisão", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Cada pessoa assume contas específicas", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("Modelo gratuito • Individual", color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("Cada morador fica responsável pelas despesas que foram combinadas para ele.", color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(if (financeModel == "assigned_bills") "Modelo atualmente selecionado" else "Modelo gratuito disponível", color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelMedium)
                Button(enabled = financeModel != "assigned_bills", onClick = {
                    scope.launch {
                        try { repository.saveFinanceModel("assigned_bills"); financeModel = "assigned_bills"; message = "Modelo gratuito selecionado." }
                        catch (error: Throwable) { message = error.message ?: "Não foi possível alterar o modelo." }
                    }
                }) { Text("Usar este modelo") }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Modelos de divisão Casal e Família", fontWeight = FontWeight.Bold)
                Text("Os planos compartilhados liberam os cinco modelos. Os quatro modelos adicionais e seus cards dependem da recuperação dos nomes e regras originais já definidos, para não apresentar opções incorretas.")
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Total registrado", color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(formatMoney(total), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Em aberto: " + formatMoney(unpaid), color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Text("Faturamento líquido", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(budgetCategory, { budgetCategory = it }, Modifier.fillMaxWidth(), label = { Text("Nome do faturamento") }, singleLine = true)
        OutlinedTextField(budgetLimit, { budgetLimit = it }, Modifier.fillMaxWidth(), label = { Text("Valor mensal (R$)") }, singleLine = true)
        Button(onClick = {
            val cents = budgetLimit.trim().replace(",", ".").toBigDecimalOrNull()?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() }
            if (budgetCategory.isBlank() || cents == null || cents <= 0) message = "Informe nome e valor válido."
            else {
                val cleanCategory = budgetCategory.trim()
                val targetId = editingBudgetId
                scope.launch {
                    try {
                        if (targetId == null) {
                            val tempId = "pending-" + System.nanoTime()
                            PendingSyncGuard.tryBegin(tempId)
                            val monthStart = java.text.SimpleDateFormat("yyyy-MM-01", java.util.Locale.US).format(java.util.Date())
                            budgets.add(0, BudgetDto(tempId, "", cleanCategory, monthStart, cents))
                            PendingLocalStore.put(context, PendingLocalEntry("budget", tempId, cleanCategory, cents, cleanCategory), SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty())
                            try {
                                val saved = repository.addBudget(stablePendingRemoteId(SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty(), tempId), cleanCategory, cents)
                                val index = budgets.indexOfFirst { it.id == tempId }
                                if (index >= 0) budgets[index] = saved
                                PendingLocalStore.remove(context, tempId)
                                message = "Faturamento adicionado."
                            } catch (_: Throwable) { message = "Registro salvo. A atualização será concluída em segundo plano." }
                            finally { PendingSyncGuard.finish(tempId) }
                        } else {
                            if (targetId.startsWith("pending-")) {
                                PendingLocalStore.put(context, PendingLocalEntry("budget", targetId, cleanCategory, cents, cleanCategory), SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty())
                            } else {
                                repository.updateBudget(targetId, cleanCategory, cents)
                            }
                            val index = budgets.indexOfFirst { it.id == targetId }
                            if (index >= 0) budgets[index] = budgets[index].copy(category = cleanCategory, limitMinor = cents)
                            message = "Faturamento atualizado."
                        }
                        editingBudgetId = null
                        budgetCategory = "Casa"
                        budgetLimit = ""
                    } catch (_: Throwable) { message = "Não foi possível atualizar. Tente novamente." }
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (editingBudgetId == null) "Adicionar faturamento" else "Salvar alterações") }
        if (editingBudgetId != null) TextButton(onClick = { editingBudgetId = null; budgetCategory = "Casa"; budgetLimit = "" }) { Text("Cancelar edição") }
        val monthPrefix = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date())
        if (budgets.isEmpty()) Text("Nenhum faturamento cadastrado. Adicione o primeiro acima.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        budgets.forEach { budget ->
            val spent = expenses.filter { it.expenseDate.startsWith(monthPrefix) && it.category.equals(budget.category, ignoreCase = true) }.sumOf { it.amountMinor }
            val fraction = (spent.toFloat() / budget.limitMinor.toFloat()).coerceIn(0f, 1f)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(budget.category, fontWeight = FontWeight.SemiBold)
                            Text(formatMoney(spent) + " de " + formatMoney(budget.limitMinor), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { editingBudgetId = budget.id; budgetCategory = budget.category; budgetLimit = String.format(java.util.Locale.US, "%.2f", budget.limitMinor / 100.0) }) { Icon(Icons.Default.Edit, contentDescription = "Editar faturamento") }
                        IconButton(onClick = {
                            scope.launch {
                                try {
                                    if (budget.id.startsWith("pending-")) PendingLocalStore.remove(context, budget.id) else repository.deleteBudget(budget.id)
                                    budgets.removeAll { it.id == budget.id }
                                    if (editingBudgetId == budget.id) { editingBudgetId = null; budgetCategory = "Casa"; budgetLimit = "" }
                                    message = "Faturamento removido."
                                } catch (_: Throwable) { message = "Não foi possível remover. Tente novamente." }
                            }
                        }) { Icon(Icons.Default.Delete, contentDescription = "Remover faturamento") }
                    }
                    androidx.compose.material3.LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        Text("Adicionar despesa", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Descrição") }, singleLine = true)
        OutlinedTextField(amount, { amount = it }, Modifier.fillMaxWidth(), label = { Text("Valor (R$)") }, singleLine = true)
        OutlinedTextField(category, { category = it }, Modifier.fillMaxWidth(), label = { Text("Categoria") }, singleLine = true)
        Button(enabled = !busy, onClick = {
            val cents = amount.trim().replace(",", ".").toBigDecimalOrNull()?.let {
                runCatching { it.movePointRight(2).longValueExact() }.getOrNull()
            }
            if (title.isBlank() || cents == null || cents <= 0 || category.isBlank()) {
                message = "Informe descrição, valor válido e categoria."
            } else {
                busy = true
                val tempId = "pending-" + System.nanoTime()
                PendingSyncGuard.tryBegin(tempId)
                val cleanTitle = title.trim()
                val cleanCategory = category.trim()
                val expenseDate = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                expenses.add(0, ExpenseDto(tempId, "", cleanTitle, cents, cleanCategory, expenseDate, false))
                PendingLocalStore.put(context, PendingLocalEntry("expense", tempId, cleanTitle, cents, cleanCategory), SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty())
                title = ""
                amount = ""
                message = "Despesa salva."
                scope.launch {
                    try {
                        val saved = repository.addExpense(stablePendingRemoteId(SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty(), tempId), cleanTitle, cents, cleanCategory)
                        val index = expenses.indexOfFirst { it.id == tempId }
                        if (index >= 0) expenses[index] = saved
                        PendingLocalStore.remove(context, tempId)
                        message = "Despesa salva."
                    } catch (_: Throwable) {
                        message = "Despesa salva. A atualização será concluída em segundo plano."
                    } finally { PendingSyncGuard.finish(tempId); busy = false }
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Salvando..." else "Adicionar despesa") }
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.primary)
        Text("Lançamentos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (expenses.isEmpty()) Text("Nenhuma despesa registrada.")
        expenses.forEach { expense ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(expense.title, fontWeight = FontWeight.SemiBold)
                        Text(expense.category + " • " + expense.expenseDate, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatMoney(expense.amountMinor), fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Checkbox(checked = expense.isPaid, onCheckedChange = { checked ->
                            scope.launch {
                                try {
                                    repository.setExpensePaid(expense.id, checked)
                                    val index = expenses.indexOfFirst { it.id == expense.id }
                                    if (index >= 0) expenses[index] = expense.copy(isPaid = checked)
                                } catch (_: Throwable) { message = "Não foi possível atualizar o lançamento. Tente novamente." }
                            }
                        })
                        Text(if (expense.isPaid) "Pago" else "Pendente", style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = {
                        if (expense.id.startsWith("pending-")) {
                            PendingLocalStore.remove(context, expense.id)
                            expenses.removeAll { it.id == expense.id }
                            return@IconButton
                        }
                        scope.launch {
                            try { repository.deleteExpense(expense.id); expenses.removeAll { it.id == expense.id } }
                            catch (_: Throwable) { message = "Não foi possível remover o lançamento. Tente novamente." }
                        }
                    }) { Icon(Icons.Default.Delete, contentDescription = "Excluir despesa") }
                }
            }
        }
    }
}

private fun formatMoney(amountMinor: Long): String =
    java.text.NumberFormat.getCurrencyInstance(java.util.Locale("pt", "BR")).format(amountMinor / 100.0)

@Composable
internal fun HabitsScreen(habits: MutableList<HabitDto>, completedToday: MutableList<String>, repository: HouseholdRepository) {
    var title by remember { mutableStateOf("") }
    var frequency by remember { mutableStateOf("daily") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var editingHabitId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Rotina da casa", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Criem hábitos simples e acompanhem a consistência.")
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Novo hábito") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("daily" to "Diário", "weekly" to "Semanal", "monthly" to "Mensal").forEach { option ->
                FilterChip(selected = frequency == option.first, onClick = { frequency = option.first }, label = { Text(option.second) })
            }
        }
        Button(enabled = !busy, onClick = {
            if (title.isBlank()) { message = "Digite o nome do hábito." }
            else {
                busy = true
                val cleanTitle = title.trim()
                val targetId = editingHabitId
                scope.launch {
                    try {
                        if (targetId != null) {
                            if (targetId.startsWith("pending-")) {
                                PendingLocalStore.put(context, PendingLocalEntry("habit", targetId, cleanTitle, frequency = frequency), SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty())
                            } else repository.updateHabit(targetId, cleanTitle, frequency)
                            val index = habits.indexOfFirst { it.id == targetId }
                            if (index >= 0) habits[index] = habits[index].copy(title = cleanTitle, frequency = frequency)
                            message = "Rotina atualizada."
                        } else {
                            val tempId = "pending-" + System.nanoTime()
                            PendingSyncGuard.tryBegin(tempId)
                            habits.add(0, HabitDto(tempId, "", cleanTitle, frequency, true))
                            PendingLocalStore.put(context, PendingLocalEntry("habit", tempId, cleanTitle, frequency = frequency), SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty())
                            try {
                                val saved = repository.addHabit(stablePendingRemoteId(SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty(), tempId), cleanTitle, frequency)
                                val index = habits.indexOfFirst { it.id == tempId }
                                if (index >= 0) habits[index] = saved
                                PendingLocalStore.remove(context, tempId)
                                message = "Rotina salva."
                            } catch (_: Throwable) { message = "Rotina salva. A atualização será concluída em segundo plano." }
                            finally { PendingSyncGuard.finish(tempId) }
                        }
                        editingHabitId = null
                        title = ""
                        frequency = "daily"
                    } catch (_: Throwable) { message = "Não foi possível salvar a rotina. Tente novamente." }
                    finally { busy = false }
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (editingHabitId == null) "Criar rotina" else "Salvar alterações") }
        if (editingHabitId != null) TextButton(onClick = { editingHabitId = null; title = ""; frequency = "daily" }) { Text("Cancelar edição") }
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.primary)
        Text("Hábitos ativos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (habits.isEmpty()) Text("Nenhum hábito cadastrado.")
        habits.forEach { habit ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(habit.title, fontWeight = FontWeight.SemiBold)
                        Text(when (habit.frequency) { "weekly" -> "Semanal"; "monthly" -> "Mensal"; else -> "Diário" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { editingHabitId = habit.id; title = habit.title; frequency = habit.frequency }) { Icon(Icons.Default.Edit, contentDescription = "Editar rotina") }
                    IconButton(onClick = {
                        scope.launch {
                            try {
                                if (habit.id.startsWith("pending-")) PendingLocalStore.remove(context, habit.id) else repository.deleteHabit(habit.id)
                                habits.removeAll { it.id == habit.id }
                                completedToday.removeAll { it == habit.id }
                                if (editingHabitId == habit.id) { editingHabitId = null; title = ""; frequency = "daily" }
                                message = "Rotina removida."
                            } catch (_: Throwable) { message = "Não foi possível remover a rotina. Tente novamente." }
                        }
                    }) { Icon(Icons.Default.Delete, contentDescription = "Excluir rotina") }
                    Button(enabled = !busy && !habit.id.startsWith("pending-"), onClick = {
                        scope.launch {
                            busy = true
                            try {
                                if (habit.id in completedToday) {
                                    repository.undoHabitCompletion(habit.id)
                                    val refreshed = repository.loadCompletedHabitsToday()
                                    completedToday.clear()
                                    completedToday.addAll(refreshed.map { it.habitId }.distinct())
                                    message = if (habit.id in completedToday) "Outra pessoa já concluiu este hábito hoje." else "Conclusão desfeita."
                                } else {
                                    repository.completeHabit(habit.id)
                                    completedToday.add(habit.id)
                                    message = "Hábito concluído hoje."
                                }
                            } catch (error: Throwable) {
                                message = if (error.message?.contains("duplicate", true) == true) "Este hábito já foi marcado hoje." else "Não foi possível atualizar. Tente novamente."
                            } finally { busy = false }
                        }
                    }) { Text(if (habit.id in completedToday) "Feito" else "Concluir") }
                }
            }
        }
    }
}
