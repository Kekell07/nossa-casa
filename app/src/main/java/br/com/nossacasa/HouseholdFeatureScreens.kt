package br.com.nossacasa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import io.github.jan.supabase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FinanceScreen(expenses: MutableList<ExpenseDto>, budgets: MutableList<BudgetDto>, repository: HouseholdRepository, onPurchaseInsights: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Casa") }
    var installmentPurchase by remember { mutableStateOf(false) }
    var installmentCountInput by remember { mutableStateOf("1") }
    var installmentAmountInput by remember { mutableStateOf("") }
    var firstInstallmentDueDate by remember { mutableStateOf("") }
    var dueDateCalendarOpen by remember { mutableStateOf(false) }
    val dueDatePickerState = rememberDatePickerState()
    val expenseInstallments = remember { mutableStateListOf<ExpenseInstallmentDto>() }
    var budgetCategory by remember { mutableStateOf("Casa") }
    var budgetLimit by remember { mutableStateOf("") }
    var editingBudgetId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pendingDeleteInstallmentExpense by remember { mutableStateOf<ExpenseDto?>(null) }
    var deletingInstallmentPurchase by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val total = expenses.sumOf { it.amountMinor }

    LaunchedEffect(installmentPurchase, amount, installmentCountInput) {
        if (installmentPurchase) {
            val totalMinor = amount.trim().replace(",", ".").toBigDecimalOrNull()
                ?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() }
            val count = installmentCountInput.toIntOrNull()?.takeIf { it in 1..180 }
            if (totalMinor != null && totalMinor > 0L && count != null) {
                installmentAmountInput = String.format(
                    java.util.Locale.US,
                    "%.2f",
                    (totalMinor / count) / 100.0
                )
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Finanças da casa", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Acompanhe despesas e pagamentos da residência.")

        var monthlyIncome by remember { mutableStateOf("") }
        var distributableIncome by remember { mutableStateOf("") }
        var financeProfiles by remember { mutableStateOf<List<MemberFinanceProfileDto>>(emptyList()) }
        var financeNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
        var currentFinanceUser by remember { mutableStateOf("") }
        var financeModel by remember { mutableStateOf("assigned_bills") }
        var financeLoading by remember { mutableStateOf(true) }
        var incomeDialogOpen by remember { mutableStateOf(false) }
        var reportOpen by remember { mutableStateOf(false) }
        var reportLoading by remember { mutableStateOf(false) }
        var reportTotals by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
        var reportCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
        var reportExpenseCount by remember { mutableStateOf(0) }
    var financePayments by remember { mutableStateOf<List<ExpensePaymentDto>>(emptyList()) }
    var insightsUnlocked by remember { mutableStateOf(false) }
    var paymentExpense by remember { mutableStateOf<ExpenseDto?>(null) }
    var paymentAmount by remember { mutableStateOf("") }
    var paymentBusy by remember { mutableStateOf(false) }
    var selectedYear by remember { mutableStateOf(java.time.LocalDate.now().year) }
    val unpaid = expenses.filter { it.installmentCount == null }.sumOf { expense ->
        if (expense.isPaid) 0L else (expense.amountMinor - financePayments.filter { it.expenseId == expense.id }.sumOf { it.amountMinor }).coerceAtLeast(0L)
    } + expenseInstallments.filter { it.paidAt == null }.sumOf { it.amountMinor }
        LaunchedEffect(Unit) {
            try {
                currentFinanceUser = SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty()
                financeProfiles = repository.loadMemberFinanceProfiles()
                financeNames = repository.loadMemberFinanceNames()
                val mine = financeProfiles.firstOrNull { it.userId == currentFinanceUser }
                monthlyIncome = if (mine == null || mine.monthlyIncomeMinor == 0L) "" else String.format(java.util.Locale.US, "%.2f", mine.monthlyIncomeMinor / 100.0)
                distributableIncome = if (mine == null || mine.distributableIncomeMinor == 0L) "" else String.format(java.util.Locale.US, "%.2f", mine.distributableIncomeMinor / 100.0)
                financeModel = repository.loadFinanceSetting()?.divisionModelKey ?: "assigned_bills"
                financePayments = repository.loadExpensePayments()
                expenseInstallments.clear()
                expenseInstallments.addAll(repository.loadExpenseInstallments())
                insightsUnlocked = repository.hasFinanceInsights()
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                message = "Não foi possível carregar os dados financeiros dos moradores."
            } finally { financeLoading = false }
        }
        val monthlyCents = monthlyIncome.trim().replace(",", ".").toBigDecimalOrNull()?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() } ?: 0L
        val distributableCents = distributableIncome.trim().replace(",", ".").toBigDecimalOrNull()?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() } ?: 0L
        val totalHouseholdIncome = financeProfiles.sumOf { it.monthlyIncomeMinor }
        val totalHouseholdAvailable = financeProfiles.sumOf { it.distributableIncomeMinor }
        var financeArea by remember { mutableStateOf("overview") }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            FilterChip(selected = financeArea == "overview", onClick = { financeArea = "overview" }, label = { Text("Resumo") })
            FilterChip(selected = financeArea == "organization", onClick = { financeArea = "organization" }, label = { Text("Planejamento") })
            FilterChip(selected = financeArea == "transactions", onClick = { financeArea = "transactions" }, label = { Text("Lançamentos") })
            FilterChip(selected = financeArea == "history", onClick = { financeArea = "history"; scope.launch { runCatching { financePayments = repository.loadExpensePayments(); insightsUnlocked = repository.hasFinanceInsights() } } }, label = { Text("Histórico") })
        }
        var financePlan by remember { mutableStateOf("individual") }
        var financeSection by remember { mutableStateOf("models") }
        var transactionFilter by remember { mutableStateOf("all") }
        var transactionSearch by remember { mutableStateOf("") }
        var selectedExpenseId by remember { mutableStateOf("") }
        var allocationInputs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
        var allocationAsPercent by remember { mutableStateOf(false) }
        val premiumFinance = financePlan.lowercase() in setOf("casal", "familia")
        LaunchedEffect(Unit) { runCatching { financePlan = repository.loadHouseholdSummary().planCode.lowercase() } }
        if (financeArea == "overview") {
            Text("Resumo financeiro", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Uma visão rápida do dinheiro disponível e das despesas da casa.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Disponível para a casa", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(formatMoney(totalHouseholdAvailable), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("Soma dos valores que os moradores disponibilizam.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Despesas registradas", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(formatMoney(total), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Em aberto", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(formatMoney(unpaid), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Contribuição dos moradores", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(financeProfiles.size.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (financeLoading) {
                        Text("Carregando dados dos moradores…", style = MaterialTheme.typography.bodySmall)
                    } else if (financeProfiles.isEmpty()) {
                        Text("Adicione moradores para acompanhar a disponibilidade da casa.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        financeProfiles.forEachIndexed { index, profile ->
                            val percent = if (totalHouseholdAvailable > 0L) (profile.distributableIncomeMinor * 100.0 / totalHouseholdAvailable).toInt() else 0
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(financeNames[profile.userId] ?: "Morador", fontWeight = FontWeight.SemiBold)
                                    Text("$percent% da contribuição disponível", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(formatMoney(profile.distributableIncomeMinor), fontWeight = FontWeight.SemiBold)
                            }
                            if (index < financeProfiles.lastIndex) {
                                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            }
                        }
                    }
                    Button(onClick = { financeArea = "history" }, modifier = Modifier.fillMaxWidth()) {
                        Text("Ver gráficos")
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Minha renda e contribuição", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Recebida: " + formatMoney(monthlyCents) + "  •  Disponível: " + formatMoney(distributableCents), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { incomeDialogOpen = true }) { Text("Editar") }
                }
            }
        }
        if (financeArea == "organization") {
        Text("Organização financeira", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = financeSection == "models", onClick = { financeSection = "models" }, label = { Text("Modelos") })
            FilterChip(selected = financeSection == "allocations", onClick = { financeSection = "allocations" }, label = { Text("Divisão das contas") })
            FilterChip(selected = financeSection == "budget", onClick = { financeSection = "budget" }, label = { Text("Orçamento") })
        }
        if (financeSection == "budget") {
        Text("Orçamento por categoria", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(budgetCategory, { budgetCategory = it }, Modifier.fillMaxWidth(), label = { Text("Categoria do orçamento") }, singleLine = true)
        OutlinedTextField(budgetLimit, { budgetLimit = it }, Modifier.fillMaxWidth(), label = { Text("Limite mensal (R$)") }, singleLine = true)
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
                                message = "Orçamento adicionado."
                            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Registro salvo. A atualização será concluída em segundo plano." }
                            finally { PendingSyncGuard.finish(tempId) }
                        } else {
                            if (targetId.startsWith("pending-")) {
                                PendingLocalStore.put(context, PendingLocalEntry("budget", targetId, cleanCategory, cents, cleanCategory), SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty())
                            } else {
                                repository.updateBudget(targetId, cleanCategory, cents)
                            }
                            val index = budgets.indexOfFirst { it.id == targetId }
                            if (index >= 0) budgets[index] = budgets[index].copy(category = cleanCategory, limitMinor = cents)
                            message = "Orçamento atualizado."
                        }
                        editingBudgetId = null
                        budgetCategory = "Casa"
                        budgetLimit = ""
                    } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Não foi possível atualizar. Tente novamente." }
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (editingBudgetId == null) "Adicionar orçamento" else "Salvar alterações") }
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
                        IconButton(onClick = { editingBudgetId = budget.id; budgetCategory = budget.category; budgetLimit = String.format(java.util.Locale.US, "%.2f", budget.limitMinor / 100.0) }) { Icon(Icons.Default.Edit, contentDescription = "Editar orçamento") }
                        IconButton(onClick = {
                            scope.launch {
                                try {
                                    if (budget.id.startsWith("pending-")) PendingLocalStore.remove(context, budget.id) else repository.deleteBudget(budget.id)
                                    budgets.removeAll { it.id == budget.id }
                                    if (editingBudgetId == budget.id) { editingBudgetId = null; budgetCategory = "Casa"; budgetLimit = "" }
                                    message = "Faturamento removido."
                                } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Não foi possível remover. Tente novamente." }
                            }
                        }) { Icon(Icons.Default.Delete, contentDescription = "Remover orçamento") }
                    }
                    androidx.compose.material3.LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        } else if (financeSection == "models") {
            Text("Escolha como a residência vai organizar as despesas.", style = MaterialTheme.typography.bodyMedium)
            val models = listOf(
                Triple("assigned_bills", "Contas separadas", "Gratuito: o único usuário assume 100% das contas. Casal e Família: definem quanto cada integrante paga em cada despesa."),
                Triple("joint_pool", "Caixa conjunto", "Cada integrante contribui para um caixa comum, e as despesas da casa são pagas com esse saldo."),
                Triple("equal_split", "Divisão igual", "O valor das despesas é repartido igualmente entre os integrantes."),
                Triple("proportional_split", "Divisão proporcional", "Cada integrante contribui conforme o valor que disponibiliza para a casa."),
                Triple("custom_split", "Divisão personalizada", "Os integrantes definem valores ou percentuais próprios para cada despesa.")
            )
            models.forEach { item ->
                val selected = financeModel == item.first
                val locked = item.first != "assigned_bills" && !premiumFinance
                Card(colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(item.second, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            if (selected) Text("Selecionado", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                            else if (locked) Text("Premium", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium)
                        }
                        Text(item.third, style = MaterialTheme.typography.bodySmall)
                        Button(enabled = !locked && !selected, onClick = {
                            scope.launch {
                                try {
                                    repository.saveFinanceModel(item.first)
                                    financeModel = item.first
                                    message = "Modelo " + item.second + " selecionado."
                                } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) { message = error.message ?: "Não foi possível selecionar o modelo." }
                            }
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (selected) "Modelo em uso" else if (locked) "Disponível no Casal e Família" else "Selecionar modelo")
                        }
                    }
                }
            }
            if (financeModel == "joint_pool") {
                val currentMonth = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date())
                val expensesTotal = expenses.filter { it.expenseDate.startsWith(currentMonth) }.sumOf { it.amountMinor }
                val cashBalance = totalHouseholdAvailable - expensesTotal
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Resumo do caixa conjunto", fontWeight = FontWeight.Bold)
                        Text("Total disponibilizado: " + formatMoney(totalHouseholdAvailable))
                        Text("Despesas do mês: " + formatMoney(expensesTotal))
                        Text("Saldo estimado: " + formatMoney(cashBalance), fontWeight = FontWeight.Bold)
                        financeProfiles.forEach { profile ->
                            Text((financeNames[profile.userId] ?: "Morador") + " coloca no caixa: " + formatMoney(profile.distributableIncomeMinor), style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Estimativa baseada nos valores disponíveis informados e nas despesas cadastradas. O saldo restante fica disponível para divisão entre os integrantes, conforme combinado.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (!premiumFinance) Text("O plano Gratuito continua completo para uma pessoa. Os quatro modelos adicionais são liberados ao ampliar a residência para Casal ou Família.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val splitExpensesTotal = expenses.sumOf { it.amountMinor }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("DIVISÃO DA CASA", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
                            Text(formatMoney(splitExpensesTotal), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text("Total das despesas cadastradas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        androidx.compose.material3.Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            shape = androidx.compose.foundation.shape.CircleShape,
                            modifier = Modifier.size(48.dp)
                        ) {
                            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.People, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        financeProfiles.forEach { profile ->
                            val memberName = financeNames[profile.userId] ?: "Morador"
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(memberName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1)
                                Text(formatMoney(profile.distributableIncomeMinor), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text("Disponível", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                }
            }
            Text("Toque em uma despesa para configurar ou conferir quanto cada morador contribui.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!premiumFinance && financeModel != "assigned_bills") {
                Text("A divisão compartilhada exige o plano Casal ou Família.")
            } else if (financeModel == "joint_pool") {
                Text("No Caixa conjunto, cada integrante coloca no caixa o valor que disponibilizou. As despesas são pagas pelo saldo comum.")
                financeProfiles.forEach { profile ->
                    Text((financeNames[profile.userId] ?: "Morador") + ": " + formatMoney(profile.distributableIncomeMinor))
                }
                Text("Total no caixa: " + formatMoney(totalHouseholdAvailable), fontWeight = FontWeight.Bold)
                Text("Cadastre as despesas normalmente e marque-as como pagas quando forem quitadas pelo caixa comum.")
            } else if (!premiumFinance && financeModel == "assigned_bills") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Responsabilidade individual", fontWeight = FontWeight.Bold)
                        Text("No plano Gratuito, você é a única pessoa da casa e assume 100% de cada despesa. Marque como paga ou toque novamente para desfazer.")
                    }
                }
                if (expenses.isEmpty()) {
                    Text("Nenhuma despesa cadastrada. Adicione uma em Lançamentos.")
                } else {
                    expenses.forEach { expense ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(expense.title, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        expense.category + " • " + expense.expenseDate +
                                            (expense.firstDueDate?.let { due -> " • Venc. " + runCatching { java.time.LocalDate.parse(due).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(due) } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(formatMoney(expense.amountMinor) + " • 100% sua responsabilidade", style = MaterialTheme.typography.bodyMedium)
                                }
                                TextButton(
                                    enabled = !expense.id.startsWith("pending-"),
                                    onClick = {
                                        val nextPaid = !expense.isPaid
                                        scope.launch {
                                            try {
                                                repository.setExpensePaid(expense.id, nextPaid)
                                                val index = expenses.indexOfFirst { it.id == expense.id }
                                                if (index >= 0) expenses[index] = expenses[index].copy(isPaid = nextPaid)
                                                message = if (nextPaid) "Despesa marcada como paga." else "Marcação desfeita. Despesa pendente."
                                            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                                                message = "Não foi possível atualizar o pagamento. Tente novamente."
                                            }
                                        }
                                    }
                                ) {
                                    Text(if (expense.isPaid) "✓ Pago" else "Marcar pago")
                                }
                            }
                        }
                    }
                }
            } else if (expenses.isEmpty()) {
                Text("Cadastre uma despesa primeiro para configurar a divisão.")
            } else {
                Text(
                    when (financeModel) {
                        "assigned_bills" -> "Abra uma despesa e informe quanto cada integrante pagará. A soma precisa fechar o valor total."
                        "equal_split" -> "Abra uma despesa para conferir a divisão automática em partes iguais."
                        "proportional_split" -> "Abra uma despesa para conferir a divisão calculada conforme o valor disponível de cada integrante."
                        "custom_split" -> "Abra uma despesa para definir valores ou percentuais personalizados."
                        else -> "Selecione uma despesa para ver os detalhes."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                expenses.forEach { expense ->
                    val expanded = selectedExpenseId == expense.id
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (expanded) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(expense.title, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        expense.category + " • " + expense.expenseDate +
                                            (expense.firstDueDate?.let { due -> " • Venc. " + runCatching { java.time.LocalDate.parse(due).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(due) } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(formatMoney(expense.amountMinor), fontWeight = FontWeight.Bold)
                                }
                                TextButton(onClick = {
                                    if (expanded) {
                                        selectedExpenseId = ""
                                    } else {
                                        selectedExpenseId = expense.id
                                        allocationInputs = emptyMap()
                                        scope.launch {
                                            try {
                                                val saved = repository.loadExpenseAllocations(expense.id)
                                                val savedByUser = saved.associate { it.userId to it.amountMinor }
                                                allocationInputs = financeProfiles.associate { profile ->
                                                    profile.userId to String.format(
                                                        java.util.Locale.US,
                                                        "%.2f",
                                                        (savedByUser[profile.userId] ?: 0L) / 100.0
                                                    )
                                                }
                                            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                                                message = "Não foi possível carregar a divisão desta conta."
                                            }
                                        }
                                    }
                                }) { Text(if (expanded) "Fechar" else "Configurar") }
                            }
                            if (expanded) {
                                if (financeModel == "custom_split") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(selected = !allocationAsPercent, onClick = { allocationAsPercent = false }, label = { Text("Valores em R$") })
                                        FilterChip(selected = allocationAsPercent, onClick = { allocationAsPercent = true }, label = { Text("Percentuais") })
                                    }
                                }
                                val suggestedAmounts = run {
                                    val members = financeProfiles
                                    val totalAvailable = members.sumOf { it.distributableIncomeMinor }
                                    when (financeModel) {
                                        "equal_split" -> if (members.isNotEmpty()) {
                                            val each = expense.amountMinor / members.size
                                            members.mapIndexed { index, p ->
                                                p.userId to (if (index == members.lastIndex) expense.amountMinor - each * (members.size - 1) else each)
                                            }.toMap()
                                        } else emptyMap()
                                        "proportional_split" -> if (totalAvailable > 0L) {
                                            val base = members.associate { member ->
                                                member.userId to expense.amountMinor.toBigDecimal()
                                                    .multiply(member.distributableIncomeMinor.toBigDecimal())
                                                    .divide(totalAvailable.toBigDecimal(), 0, java.math.RoundingMode.DOWN)
                                                    .toLong()
                                            }
                                            val remainder = expense.amountMinor - base.values.sum()
                                            val remainderUser = members.maxByOrNull { it.distributableIncomeMinor }?.userId
                                            base.mapValues { (memberId, amount) -> amount + if (memberId == remainderUser) remainder else 0L }
                                        } else emptyMap()
                                        else -> emptyMap()
                                    }
                                }
                                LaunchedEffect(financeProfiles, financeModel, selectedExpenseId) {
                                    if ((financeModel == "equal_split" || financeModel == "proportional_split") && suggestedAmounts.isNotEmpty()) {
                                        allocationInputs = suggestedAmounts.mapValues { String.format(java.util.Locale.US, "%.2f", it.value / 100.0) }
                                    }
                                }
                                if (financeModel == "equal_split" || financeModel == "proportional_split") {
                                    if (suggestedAmounts.isEmpty()) {
                                        Text("Informe os valores disponíveis dos moradores para calcular a divisão.")
                                    } else {
                                        financeProfiles.forEach { profile ->
                                            val amountForMember = suggestedAmounts[profile.userId] ?: 0L
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text(financeNames[profile.userId] ?: "Morador", modifier = Modifier.weight(1f))
                                                Text(formatMoney(amountForMember), fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                    Button(
                                        enabled = suggestedAmounts.isNotEmpty(),
                                        onClick = {
                                            if (suggestedAmounts.isEmpty()) message = "Cadastre o valor disponível dos moradores antes de calcular."
                                            else allocationInputs = suggestedAmounts.mapValues { String.format(java.util.Locale.US, "%.2f", it.value / 100.0) }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Atualizar cálculo") }
                                } else {
                                    financeProfiles.forEach { profile ->
                                        val memberName = financeNames[profile.userId] ?: "Morador"
                                        OutlinedTextField(
                                            value = allocationInputs[profile.userId] ?: "",
                                            onValueChange = { value -> allocationInputs = allocationInputs + (profile.userId to value) },
                                            modifier = Modifier.fillMaxWidth(),
                                            label = {
                                                Text(
                                                    if (financeModel == "custom_split" && allocationAsPercent) "$memberName (%)"
                                                    else "$memberName pagará (R$)"
                                                )
                                            },
                                            singleLine = true
                                        )
                                    }
                                }
                                val parsedInputs = allocationInputs.mapValues { (_, value) -> value.trim().replace(",", ".").toBigDecimalOrNull() }
                                val allInputsValid = parsedInputs.keys == financeProfiles.map { it.userId }.toSet() &&
                                    parsedInputs.values.all { it != null && it >= java.math.BigDecimal.ZERO }
                                val parsedAllocations = if (!allInputsValid) emptyMap() else if (allocationAsPercent && financeModel == "custom_split") {
                                    val values = parsedInputs.values.filterNotNull()
                                    val totalPercent = values.fold(java.math.BigDecimal.ZERO) { acc, value -> acc + value }
                                    if (values.size != financeProfiles.size || values.any { it < java.math.BigDecimal.ZERO } ||
                                        totalPercent.compareTo(java.math.BigDecimal("100")) != 0
                                    ) emptyMap()
                                    else {
                                        val base = financeProfiles.associate { profile ->
                                            val percent = parsedInputs[profile.userId] ?: java.math.BigDecimal.ZERO
                                            profile.userId to expense.amountMinor.toBigDecimal()
                                                .multiply(percent)
                                                .divide(java.math.BigDecimal("100"), 0, java.math.RoundingMode.DOWN)
                                                .toLong()
                                        }
                                        val remainder = expense.amountMinor - base.values.sum()
                                        val remainderUser = financeProfiles.maxByOrNull { parsedInputs[it.userId] ?: java.math.BigDecimal.ZERO }?.userId
                                        base.mapValues { (memberId, amount) -> amount + if (memberId == remainderUser) remainder else 0L }
                                    }
                                } else parsedInputs.mapValues { (_, value) ->
                                    value?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() } ?: 0L
                                }
                                val allocatedTotal = parsedAllocations.values.sum()
                                Text(
                                    if (allocationAsPercent && financeModel == "custom_split") {
                                        "Percentuais devem somar 100%. Total calculado: " + formatMoney(allocatedTotal)
                                    } else {
                                        "Total distribuído: " + formatMoney(allocatedTotal) + " de " + formatMoney(expense.amountMinor)
                                    },
                                    fontWeight = FontWeight.SemiBold
                                )
                                Button(
                                    enabled = allInputsValid && allocatedTotal == expense.amountMinor && parsedAllocations.isNotEmpty() &&
                                        (financeModel != "proportional_split" && financeModel != "equal_split" || suggestedAmounts.isNotEmpty()),
                                    onClick = {
                                        if (!allInputsValid || allocatedTotal != expense.amountMinor || parsedAllocations.isEmpty()) {
                                            message = if (allocationAsPercent && financeModel == "custom_split") {
                                                "Informe percentuais válidos que somem 100%."
                                            } else {
                                                "Preencha valores válidos para todos os integrantes e confira se a soma é igual ao valor da despesa."
                                            }
                                        } else scope.launch {
                                            try {
                                                repository.saveExpenseAllocations(expense.id, parsedAllocations)
                                                message = "Divisão da conta salva."
                                            } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) {
                                                message = error.message ?: "Não foi possível salvar a divisão."
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Salvar divisão desta conta") }
                            }
                        }
                    }
                }
            }
        }
        }
        if (financeArea == "transactions") {
        Text("Movimentações da casa", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Registre despesas e acompanhe o que já foi pago ou ainda está pendente.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Nova despesa", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Descrição") }, singleLine = true)
        OutlinedTextField(amount, { amount = it }, Modifier.fillMaxWidth(), label = { Text("Valor total (R$)") }, singleLine = true)
        OutlinedTextField(category, { category = it }, Modifier.fillMaxWidth(), label = { Text("Categoria") }, singleLine = true)
        OutlinedTextField(
            value = firstInstallmentDueDate.takeIf { it.isNotBlank() }?.let {
                runCatching { java.time.LocalDate.parse(it).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault("")
            }.orEmpty(),
            onValueChange = {},
            modifier = Modifier.fillMaxWidth(),
            readOnly = true,
            label = { Text("Data de vencimento (opcional)") },
            placeholder = { Text("Selecione se houver vencimento") },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { dueDateCalendarOpen = !dueDateCalendarOpen }) {
                        Icon(Icons.Filled.DateRange, contentDescription = "Abrir calendário")
                    }
                    if (firstInstallmentDueDate.isNotBlank()) {
                        TextButton(onClick = { firstInstallmentDueDate = "" }) { Text("Limpar") }
                    }
                }
            },
            singleLine = true
        )
        if (dueDateCalendarOpen) {
            DatePicker(
                state = dueDatePickerState,
                modifier = Modifier.fillMaxWidth(),
                title = { Text("Escolha a data de vencimento") },
                headline = { Text("Data do lançamento") },
                showModeToggle = false
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { dueDateCalendarOpen = false }) { Text("Cancelar") }
                TextButton(onClick = {
                    dueDatePickerState.selectedDateMillis?.let { millis ->
                        firstInstallmentDueDate = java.time.Instant.ofEpochMilli(millis)
                            .atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
                    }
                    dueDateCalendarOpen = false
                }) { Text("Usar data") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Checkbox(checked = installmentPurchase, onCheckedChange = { installmentPurchase = it })
            Text("Parcelado?")
        }
        if (installmentPurchase) {
            OutlinedTextField(
                value = installmentCountInput,
                onValueChange = { value -> installmentCountInput = value.filter { it.isDigit() }.take(3) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Quantidade de parcelas (1x a 180x)") },
                singleLine = true
            )
            OutlinedTextField(
                value = installmentAmountInput,
                onValueChange = { value -> installmentAmountInput = value.filter { it.isDigit() || it == ',' || it == '.' }.take(12) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Valor de cada parcela (R$)") },
                singleLine = true
            )
            val countPreview = installmentCountInput.toIntOrNull()?.takeIf { it in 1..180 }
            val totalPreview = amount.trim().replace(",", ".").toBigDecimalOrNull()?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() }
            val installmentPreview = installmentAmountInput.trim().replace(",", ".").toBigDecimalOrNull()
                ?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() }
            if (countPreview != null && totalPreview != null && totalPreview > 0L &&
                installmentPreview != null && installmentPreview > 0L
            ) {
                val installmentTotal = installmentPreview * countPreview
                val difference = installmentTotal - totalPreview
                Text(
                    "${countPreview}x de " + formatMoney(installmentPreview) +
                        " • Total parcelado: " + formatMoney(installmentTotal) +
                        " • " + when {
                            difference > 0L -> "Acréscimo: " + formatMoney(difference)
                            difference < 0L -> "Diferença: " + formatMoney(-difference) + " a menos"
                            else -> "Sem diferença"
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Button(enabled = !busy, onClick = {
            val cents = amount.trim().replace(",", ".").toBigDecimalOrNull()?.let {
                runCatching { it.movePointRight(2).longValueExact() }.getOrNull()
            }
            val count = installmentCountInput.toIntOrNull()
            val installmentCents = installmentAmountInput.trim().replace(",", ".").toBigDecimalOrNull()
                ?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() }
            val dueDateValid = runCatching { java.time.LocalDate.parse(firstInstallmentDueDate); true }.getOrDefault(false)
            if (title.isBlank() || cents == null || cents <= 0 || category.isBlank()) {
                message = "Informe descrição, valor válido e categoria."
            } else if (installmentPurchase && (
                    count == null || count !in 1..180 || !dueDateValid ||
                    installmentCents == null || installmentCents <= 0L
                )) {
                message = "Informe a quantidade, o valor de cada parcela e o vencimento."
            } else {
                busy = true
                val cleanTitle = title.trim()
                val cleanCategory = category.trim()
                val expenseDate = java.time.LocalDate.now().toString()
                if (installmentPurchase) {
                    scope.launch {
                        try {
                            val remoteId = java.util.UUID.randomUUID().toString()
                            val saved = repository.addExpense(remoteId, cleanTitle, cents, cleanCategory, count, firstInstallmentDueDate)
                            try {
                                repository.createExpenseInstallments(saved.id, count!!, firstInstallmentDueDate, installmentCents!!)
                            } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) {
                                runCatching { repository.deleteExpense(saved.id) }
                                throw error
                            }
                            expenses.add(0, saved)
                            expenseInstallments.clear()
                            expenseInstallments.addAll(repository.loadExpenseInstallments())
                            title = ""
                            amount = ""
                            installmentPurchase = false
                            installmentCountInput = "1"
                            installmentAmountInput = ""
                            firstInstallmentDueDate = ""
                            dueDateCalendarOpen = false
                            message = "Compra parcelada adicionada ao histórico."
                        } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) {
                            message = error.message ?: "Não foi possível salvar a compra parcelada. Tente novamente."
                        } finally { busy = false }
                    }
                } else {
                    val tempId = "pending-" + System.nanoTime()
                    PendingSyncGuard.tryBegin(tempId)
                    expenses.add(0, ExpenseDto(tempId, "", cleanTitle, cents, cleanCategory, expenseDate, false))
                    PendingLocalStore.put(context, PendingLocalEntry("expense", tempId, cleanTitle, cents, cleanCategory), SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty())
                    title = ""
                    amount = ""
                    firstInstallmentDueDate = ""
                    dueDateCalendarOpen = false
                    message = "Despesa salva."
                    scope.launch {
                        try {
                            val saved = repository.addExpense(
                        stablePendingRemoteId(SupabaseProvider.client.auth.currentUserOrNull()?.id.orEmpty(), tempId),
                        cleanTitle, cents, cleanCategory, firstDueDate = firstInstallmentDueDate.ifBlank { null }
                    )
                            val index = expenses.indexOfFirst { it.id == tempId }
                            if (index >= 0) expenses[index] = saved
                            PendingLocalStore.remove(context, tempId)
                            message = "Despesa salva."
                        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                            message = "Despesa salva. A atualização será concluída em segundo plano."
                        } finally { PendingSyncGuard.finish(tempId); busy = false }
                    }
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Salvando..." else "Adicionar despesa") }
            }
        }
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.primary)
        Text("Histórico", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            FilterChip(selected = transactionFilter == "all", onClick = { transactionFilter = "all" }, label = { Text("Todas") })
            FilterChip(selected = transactionFilter == "pending", onClick = { transactionFilter = "pending" }, label = { Text("Pendentes") })
            FilterChip(selected = transactionFilter == "paid", onClick = { transactionFilter = "paid" }, label = { Text("Pagas") })
            FilterChip(selected = transactionFilter == "overdue", onClick = { transactionFilter = "overdue" }, label = { Text("Atrasadas") })
            FilterChip(selected = transactionFilter == "installments", onClick = { transactionFilter = "installments" }, label = { Text("Parcelados") })
        }
        OutlinedTextField(value = transactionSearch, onValueChange = { transactionSearch = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Buscar por descrição ou categoria") }, singleLine = true)
        val todayForInstallments = java.time.LocalDate.now().toString()
        if (transactionFilter == "all" || transactionFilter == "installments") {
            Text("Compras parceladas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            expenses.filter { it.installmentCount != null }.forEach { expense ->
                val purchaseInstallments = expenseInstallments.filter { it.expenseId == expense.id }
                val paidCount = purchaseInstallments.count { it.paidAt != null }
                val totalCount = expense.installmentCount ?: purchaseInstallments.size
                val remainingAmount = purchaseInstallments.filter { it.paidAt == null }.sumOf { it.amountMinor }
                val progressPercent = if (totalCount > 0) paidCount * 100 / totalCount else 0
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(expense.title, fontWeight = FontWeight.SemiBold)
                        Text(expense.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Total: " + formatMoney(expense.amountMinor) + " • " + totalCount + "x")
                        Text("Pagas: $paidCount/$totalCount ($progressPercent%)")
                        Text("Em aberto: " + formatMoney(remainingAmount), fontWeight = FontWeight.Medium)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Progresso da compra", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$progressPercent%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            FilledTonalIconButton(
                                enabled = !busy && !deletingInstallmentPurchase,
                                onClick = { pendingDeleteInstallmentExpense = expense },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Excluir compra parcelada", modifier = Modifier.size(18.dp))
                            }
                        }
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { progressPercent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
        val installmentMode = transactionFilter == "installments" || transactionFilter == "overdue"
        val showInstallmentRows = transactionFilter in setOf("installments", "overdue", "paid", "pending")
        val visibleInstallments = expenseInstallments.filter { item ->
            val parent = expenses.firstOrNull { it.id == item.expenseId }
            val matchesSearch = transactionSearch.isBlank() ||
                parent?.title?.contains(transactionSearch, ignoreCase = true) == true ||
                parent?.category?.contains(transactionSearch, ignoreCase = true) == true
            val isOverdue = item.paidAt == null && item.dueDate < todayForInstallments
            val matchesFilter = transactionFilter == "installments" ||
                (transactionFilter == "overdue" && isOverdue) ||
                (transactionFilter == "paid" && item.paidAt != null) ||
                (transactionFilter == "pending" && item.paidAt == null && !isOverdue)
            matchesSearch && matchesFilter
        }.sortedWith(compareBy<ExpenseInstallmentDto> { it.paidAt != null }.thenBy { it.dueDate })
        if (showInstallmentRows) {
            Text("Parcelas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (visibleInstallments.isEmpty()) {
                Text(if (transactionFilter == "overdue") "Nenhuma parcela atrasada." else "Nenhuma parcela encontrada.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            visibleInstallments.forEach { item ->
                val parent = expenses.firstOrNull { it.id == item.expenseId }
                val isPaid = item.paidAt != null
                val isOverdue = !isPaid && item.dueDate < todayForInstallments
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(parent?.title ?: "Compra parcelada", fontWeight = FontWeight.SemiBold)
                            Text((parent?.category ?: "Compra") + " • Parcela " + item.installmentNumber + "/" + (parent?.installmentCount ?: "?"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Vencimento: " + item.dueDate + " • " + formatMoney(item.amountMinor), fontWeight = FontWeight.Medium)
                            Text(if (isPaid) "Paga" else if (isOverdue) "Atrasada" else "Pendente", style = MaterialTheme.typography.labelSmall, color = if (isPaid) MaterialTheme.colorScheme.primary else if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!isPaid) {
                            TextButton(enabled = !busy, onClick = {
                                scope.launch {
                                    try {
                                        repository.setExpenseInstallmentPaid(item.id, true)
                                        val index = expenseInstallments.indexOfFirst { it.id == item.id }
                                        if (index >= 0) expenseInstallments[index] = expenseInstallments[index].copy(paidAt = java.time.Instant.now().toString())
                                        message = "Parcela marcada como paga."
                                    } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Não foi possível marcar a parcela como paga." }
                                }
                            }) { Text("Marcar paga") }
                        } else {
                            Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        val visibleExpenses = expenses.filter { expense ->
            val matchesMode = !installmentMode && expense.installmentCount == null
            val isPastDue = !expense.isPaid && !expense.firstDueDate.isNullOrBlank() &&
                runCatching { java.time.LocalDate.parse(expense.firstDueDate).isBefore(java.time.LocalDate.now()) }.getOrDefault(false)
            val matchesStatus = transactionFilter == "all" ||
                (transactionFilter == "pending" && !expense.isPaid) ||
                (transactionFilter == "paid" && expense.isPaid) ||
                (transactionFilter == "overdue" && isPastDue)
            val matchesSearch = transactionSearch.isBlank() ||
                expense.title.contains(transactionSearch, ignoreCase = true) ||
                expense.category.contains(transactionSearch, ignoreCase = true)
            matchesMode && matchesStatus && matchesSearch
        }.sortedByDescending { it.expenseDate }
        if (visibleExpenses.isEmpty() && !installmentMode) Text(if (expenses.none { it.installmentCount == null }) "Nenhuma despesa registrada ainda." else "Nenhum lançamento encontrado com esses filtros.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        visibleExpenses.forEach { expense ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(expense.title, fontWeight = FontWeight.SemiBold)
                        Text(
                            expense.category + " • " + expense.expenseDate +
                                (expense.firstDueDate?.let { due -> " • Venc. " + runCatching { java.time.LocalDate.parse(due).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(due) } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(formatMoney(expense.amountMinor), fontWeight = FontWeight.Bold)
                        val registeredPayment = financePayments.filter { it.expenseId == expense.id }.sumOf { it.amountMinor }
                        if (expense.isPaid && registeredPayment == 0L) Text("Pago • registro antigo sem identificação", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val paidAmount = financePayments.filter { it.expenseId == expense.id }.sumOf { it.amountMinor }
                        if (expense.isPaid) {
                            Text("Pago", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        } else {
                            TextButton(enabled = !expense.id.startsWith("pending-"), onClick = {
                                paymentExpense = expense
                                paymentAmount = String.format(java.util.Locale.US, "%.2f", (expense.amountMinor - paidAmount).coerceAtLeast(0L) / 100.0)
                            }) { Text(if (paidAmount > 0L) "Completar" else "Registrar pagamento") }
                        }
                        if (paidAmount > 0L) Text(formatMoney(paidAmount), style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = {
                        if (expense.id.startsWith("pending-")) {
                            PendingLocalStore.remove(context, expense.id)
                            expenses.removeAll { it.id == expense.id }
                            return@IconButton
                        }
                        scope.launch {
                            try { repository.deleteExpense(expense.id); expenses.removeAll { it.id == expense.id } }
                            catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Não foi possível remover o lançamento. Tente novamente." }
                        }
                    }) { Icon(Icons.Default.Delete, contentDescription = "Excluir despesa") }
                }
            }
        }
        }
        if (financeArea == "history") {
            Text("Histórico financeiro", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Seu consumo na palma da mão. Acompanhe seus gastos de forma fácil, rápida e atualizada, economize tempo e tenha mais controle sobre sua vida financeira.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!premiumFinance && !insightsUnlocked) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Desbloqueie sua visão financeira", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Tenha gráficos por categoria, pagamentos registrados e histórico mensal e anual da sua vida financeira.", style = MaterialTheme.typography.bodySmall)
                        Text("R$ 9,90 • pagamento único", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Button(onClick = onPurchaseInsights, modifier = Modifier.fillMaxWidth()) { Text("Desbloquear histórico financeiro") }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Ano", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { selectedYear-- }) { Text("‹") }
                    Text(selectedYear.toString(), fontWeight = FontWeight.Bold)
                    TextButton(onClick = { selectedYear++ }, enabled = selectedYear < java.time.LocalDate.now().year) { Text("›") }
                }
                val yearExpenses = expenses.filter { it.expenseDate.startsWith(selectedYear.toString()) }
                val yearPayments = financePayments.filter { it.paidAt.startsWith(selectedYear.toString()) }
                val categoryTotals = yearExpenses.groupBy { it.category }.mapValues { (_, items) -> items.sumOf { it.amountMinor } }.toList().sortedByDescending { it.second }
                val memberTotals = yearPayments.groupBy { it.userId }.mapValues { (_, items) -> items.sumOf { it.amountMinor } }.toList().sortedByDescending { it.second }
                val annualExpenses = yearExpenses.sumOf { it.amountMinor }
                val annualPayments = yearPayments.sumOf { it.amountMinor }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Resumo de $selectedYear", fontWeight = FontWeight.Bold)
                        Text("Despesas registradas: " + formatMoney(annualExpenses), style = MaterialTheme.typography.titleMedium)
                        Text("Pagamentos identificados: " + formatMoney(annualPayments), style = MaterialTheme.typography.titleMedium)
                        val previousYearExpenses = expenses.filter { it.expenseDate.startsWith((selectedYear - 1).toString()) }.sumOf { it.amountMinor }
                        Text("Ano anterior: " + formatMoney(previousYearExpenses), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Comparação anual considera os lançamentos e pagamentos registrados no período.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                FinanceDonutCard("Despesas por categoria", categoryTotals)
                FinanceDonutCard("Pagamentos por morador", memberTotals.map { (userId, amount) -> (financeNames[userId] ?: "Morador") to amount })
                if (yearPayments.isEmpty()) Text("Os pagamentos por morador aparecerão conforme forem registrados nos lançamentos.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Consumo mês a mês", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                (1..12).forEach { month ->
                    val prefix = "%04d-%02d".format(selectedYear, month)
                    val monthExpenses = yearExpenses.filter { it.expenseDate.startsWith(prefix) }.sumOf { it.amountMinor }
                    val monthPayments = yearPayments.filter { it.paidAt.startsWith(prefix) }.sumOf { it.amountMinor }
                    val monthName = java.text.DateFormatSymbols(java.util.Locale("pt", "BR")).months[month - 1].replaceFirstChar { it.uppercase() }
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(monthName, fontWeight = FontWeight.SemiBold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Despesas: " + formatMoney(monthExpenses), style = MaterialTheme.typography.bodySmall)
                                Text("Pagamentos: " + formatMoney(monthPayments), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        if (paymentExpense != null) {
            val targetExpense = paymentExpense!!
            val alreadyPaid = financePayments.filter { it.expenseId == targetExpense.id }.sumOf { it.amountMinor }
            val remaining = (targetExpense.amountMinor - alreadyPaid).coerceAtLeast(0L)
            NossaCasaAlertDialog(
                onDismissRequest = { if (!paymentBusy) paymentExpense = null },
                title = { Text("Registrar pagamento") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(targetExpense.title, fontWeight = FontWeight.SemiBold)
                        Text("Falta pagar: " + formatMoney(remaining), style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(paymentAmount, { paymentAmount = it }, label = { Text("Valor pago (R$)") }, singleLine = true)
                        Text("O pagamento será atribuído à sua conta.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                confirmButton = {
                    TextButton(enabled = !paymentBusy, onClick = {
                        val cents = paymentAmount.trim().replace(",", ".").toBigDecimalOrNull()?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() }
                        if (cents == null || cents <= 0L || cents > remaining) {
                            message = "Informe um valor válido, até o saldo pendente."
                        } else scope.launch {
                            paymentBusy = true
                            try {
                                repository.recordExpensePayment(targetExpense.id, cents)
                                financePayments = repository.loadExpensePayments()
                                val nowPaid = financePayments.filter { it.expenseId == targetExpense.id }.sumOf { it.amountMinor } >= targetExpense.amountMinor
                                val index = expenses.indexOfFirst { it.id == targetExpense.id }
                                if (index >= 0) expenses[index] = expenses[index].copy(isPaid = nowPaid)
                                paymentExpense = null
                                message = "Pagamento registrado."
                            } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) { message = if (error.message.orEmpty().contains("payment_exceeds_expense_balance")) "O pagamento ultrapassa o saldo pendente. Atualize a tela e tente novamente." else error.message ?: "Não foi possível registrar o pagamento." }
                            finally { paymentBusy = false }
                        }
                    }) { Text(if (paymentBusy) "Salvando…" else "Confirmar pagamento") }
                },
                dismissButton = { TextButton(enabled = !paymentBusy, onClick = { paymentExpense = null }) { Text("Cancelar") } }
            )
        }
        if (pendingDeleteInstallmentExpense != null) {
            val target = pendingDeleteInstallmentExpense!!
            val targetRows = expenseInstallments.filter { it.expenseId == target.id }
            val paidRows = targetRows.count { it.paidAt != null }
            NossaCasaAlertDialog(
                onDismissRequest = { if (!deletingInstallmentPurchase) pendingDeleteInstallmentExpense = null },
                title = { Text("Excluir compra parcelada?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(target.title, fontWeight = FontWeight.SemiBold)
                        Text("Esta ação removerá a compra, as ${targetRows.size} parcelas e os registros de divisão e pagamento vinculados.")
                        Text("$paidRows parcela(s) já marcada(s) como paga(s) também serão removidas.", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                        Text("Essa exclusão não pode ser desfeita.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                confirmButton = {
                    TextButton(enabled = !deletingInstallmentPurchase, onClick = {
                        deletingInstallmentPurchase = true
                        scope.launch {
                            try {
                                repository.deleteExpense(target.id)
                                expenses.removeAll { it.id == target.id }
                                expenseInstallments.removeAll { it.expenseId == target.id }
                                financePayments = financePayments.filterNot { it.expenseId == target.id }
                                pendingDeleteInstallmentExpense = null
                                message = "Compra parcelada e parcelas removidas."
                            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                                message = "Não foi possível excluir a compra parcelada. Nenhum item foi removido da tela."
                            } finally { deletingInstallmentPurchase = false }
                        }
                    }) { Text(if (deletingInstallmentPurchase) "Excluindo…" else "Sim, excluir compra", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(enabled = !deletingInstallmentPurchase, onClick = { pendingDeleteInstallmentExpense = null }) { Text("Cancelar") }
                },
                icon = { Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
            )
        }
        if (incomeDialogOpen) {
            NossaCasaAlertDialog(
                onDismissRequest = { incomeDialogOpen = false },
                title = { Text("Minha renda e contribuição") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(monthlyIncome, { monthlyIncome = it }, Modifier.fillMaxWidth(), label = { Text("Renda mensal recebida (R$)") }, singleLine = true)
                        OutlinedTextField(distributableIncome, { distributableIncome = it }, Modifier.fillMaxWidth(), label = { Text("Quanto posso disponibilizar (R$)") }, singleLine = true)
                        Text("Informe o valor que sobra depois das suas despesas pessoais.", style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(enabled = !financeLoading, onClick = {
                        if (monthlyCents < 0 || distributableCents < 0 || distributableCents > monthlyCents) {
                            message = "O valor disponível deve ser igual ou menor que a renda recebida."
                        } else {
                            scope.launch {
                                financeLoading = true
                                try {
                                    repository.saveMyFinanceProfile(monthlyCents, distributableCents)
                                    financeProfiles = repository.loadMemberFinanceProfiles()
                                    financeNames = repository.loadMemberFinanceNames()
                                    incomeDialogOpen = false
                                    message = "Seus valores foram salvos."
                                } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) { message = error.message ?: "Não foi possível salvar seus valores." }
                                finally { financeLoading = false }
                            }
                        }
                    }) { Text("Salvar") }
                },
                dismissButton = { TextButton(onClick = { incomeDialogOpen = false }) { Text("Cancelar") } }
            )
        }
        if (reportOpen) {
            val reportTotal = reportTotals.values.sum()
            NossaCasaAlertDialog(
                onDismissRequest = { reportOpen = false },
                title = { Text("Relatório de colaboração") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Total distribuído: " + formatMoney(reportTotal), fontWeight = FontWeight.Bold)
                        Text("Período: mês atual • Despesas com divisão: " + reportExpenseCount)
                        if (reportTotal == 0L) Text("Ainda não há divisões salvas neste mês. Configure a divisão das contas para alimentar este relatório.", style = MaterialTheme.typography.bodySmall)
                        if (financeProfiles.isEmpty()) Text("Ainda não há moradores cadastrados.")
                        financeProfiles.forEach { profile ->
                            val contributed = reportTotals[profile.userId] ?: 0L
                            val percent = if (reportTotal > 0L) contributed.toDouble() * 100.0 / reportTotal else 0.0
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(financeNames[profile.userId] ?: "Morador", fontWeight = FontWeight.SemiBold)
                                Text("Colaboração registrada: " + formatMoney(contributed) + " (" + String.format(java.util.Locale("pt", "BR"), "%.1f", percent) + "%)")
                                if (premiumFinance) {
                                    Text("Despesas em que participou: " + (reportCounts[profile.userId] ?: 0), style = MaterialTheme.typography.bodySmall)
                                    Text("Disponibilizou para a casa: " + formatMoney(profile.distributableIncomeMinor), style = MaterialTheme.typography.bodySmall)
                                    Text("Diferença entre disponibilidade e divisão: " + formatMoney(profile.distributableIncomeMinor - contributed), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        if (premiumFinance) {
                            Text("O relatório considera somente divisões salvas por despesa. Valores disponíveis são informados pelos próprios moradores.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text("O relatório mostra apenas as colaborações registradas nas divisões das contas.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { reportOpen = false }) { Text("Fechar") } }
            )
        }
    }
}


@Composable
private fun FinanceDonutCard(title: String, values: List<Pair<String, Long>>) {
    val positive = values.filter { it.second > 0L }
    val total = positive.sumOf { it.second }
    val palette = listOf(Color(0xFF287447), Color(0xFF7A9D76), Color(0xFFC2A56C), Color(0xFF6D86A8), Color(0xFF9B789C), Color(0xFFCC8A68))
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            if (positive.isEmpty()) {
                Text("Ainda não há dados suficientes para este gráfico.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Canvas(Modifier.size(170.dp).align(Alignment.CenterHorizontally)) {
                    val stroke = 28.dp.toPx()
                    var start = -90f
                    positive.forEachIndexed { index, item ->
                        val sweep = item.second.toFloat() / total.toFloat() * 360f
                        drawArc(
                            color = palette[index % palette.size],
                            startAngle = start,
                            sweepAngle = sweep,
                            useCenter = false,
                            style = Stroke(width = stroke)
                        )
                        start += sweep
                    }
                }
                positive.forEachIndexed { index, item ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.Canvas(Modifier.size(10.dp)) {
                            drawCircle(palette[index % palette.size])
                        }
                        Text(item.first, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
                        Text(formatMoney(item.second), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text("  " + String.format(java.util.Locale("pt", "BR"), "%.1f%%", item.second.toDouble() * 100.0 / total), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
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
    var weekCompletions by remember { mutableStateOf<List<HabitCompletionDto>>(emptyList()) }
    var clearAllHabitsStep by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { try { weekCompletions = repository.loadHabitCompletionsLast7Days() } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { weekCompletions = emptyList() } }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Rotina salva. A atualização será concluída em segundo plano." }
                            finally { PendingSyncGuard.finish(tempId) }
                        }
                        editingHabitId = null
                        title = ""
                        frequency = "daily"
                    } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Não foi possível salvar a rotina. Tente novamente." }
                    finally { busy = false }
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (editingHabitId == null) "Criar rotina" else "Salvar alterações") }
        if (editingHabitId != null) TextButton(onClick = { editingHabitId = null; title = ""; frequency = "daily" }) { Text("Cancelar edição") }
        if (message != null) Text(message!!, color = MaterialTheme.colorScheme.primary)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("ÚLTIMOS 7 DIAS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("${weekCompletions.size} conclusões registradas", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("Histórico real dos hábitos compartilhados da casa.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                val days = (6 downTo 0).map { java.time.LocalDate.now().minusDays(it.toLong()) }
                days.forEach { day ->
                    val count = weekCompletions.count { it.completedOn == day.toString() }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(day.format(java.time.format.DateTimeFormatter.ofPattern("EEE dd", java.util.Locale("pt", "BR"))), Modifier.width(66.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        androidx.compose.foundation.layout.Box(Modifier.weight(1f).height(8.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))) {
                            if (count > 0) androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth((count.toFloat() / habits.size.coerceAtLeast(1)).coerceIn(0f, 1f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(8.dp)))
                        }
                        Text(count.toString(), Modifier.width(24.dp).padding(start = 6.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Hábitos ativos", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (habits.isNotEmpty()) {
                FilledTonalIconButton(
                    enabled = !busy,
                    onClick = { clearAllHabitsStep = 1 },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Apagar toda a lista de rotinas")
                }
            }
        }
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
                            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { message = "Não foi possível remover a rotina. Tente novamente." }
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
                                    weekCompletions = repository.loadHabitCompletionsLast7Days()
                                    message = if (habit.id in completedToday) "Outra pessoa já concluiu este hábito hoje." else "Conclusão desfeita."
                                } else {
                                    repository.completeHabit(habit.id)
                                    completedToday.add(habit.id)
                                    weekCompletions = repository.loadHabitCompletionsLast7Days()
                                    message = "Hábito concluído hoje."
                                }
                            } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) {
                                message = if (error.message?.contains("duplicate", true) == true) "Este hábito já foi marcado hoje." else "Não foi possível atualizar. Tente novamente."
                            } finally { busy = false }
                        }
                    }) { Text(if (habit.id in completedToday) "Feito" else "Concluir") }
                }
            }
        }
    }
    if (clearAllHabitsStep == 1) NossaCasaAlertDialog(
        onDismissRequest = { clearAllHabitsStep = 0 },
        title = { Text("Apagar todas as rotinas?") },
        text = { Text("Todas as rotinas desta residência serão removidas.") },
        confirmButton = { TextButton(onClick = { clearAllHabitsStep = 2 }) { Text("Continuar") } },
        dismissButton = { TextButton(onClick = { clearAllHabitsStep = 0 }) { Text("Cancelar") } },
        icon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) }
    )
    if (clearAllHabitsStep == 2) NossaCasaAlertDialog(
        onDismissRequest = { clearAllHabitsStep = 0 },
        title = { Text("Confirmação final") },
        text = { Text("Tem certeza? Esta ação não poderá ser desfeita.") },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                clearAllHabitsStep = 0
                busy = true
                scope.launch {
                    try {
                        habits.toList().forEach { habit ->
                            if (habit.id.startsWith("pending-")) PendingLocalStore.remove(context, habit.id)
                            else repository.deleteHabit(habit.id)
                        }
                        habits.clear()
                        completedToday.clear()
                        weekCompletions = emptyList()
                        editingHabitId = null
                        title = ""
                        frequency = "daily"
                        message = "Lista de rotinas apagada."
                    } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) {
                        message = "Não foi possível apagar todas as rotinas. Tente novamente."
                    } finally { busy = false }
                }
            }) { Text("Sim, apagar tudo", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { clearAllHabitsStep = 0 }) { Text("Cancelar") } },
        icon = { Icon(Icons.Default.WarningAmber, null, tint = MaterialTheme.colorScheme.error) }
    )
}
