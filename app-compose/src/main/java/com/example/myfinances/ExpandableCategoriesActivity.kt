package com.example.myfinances

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfinances.ui.theme.MyFinancesTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

class ExpandableCategoriesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val selectedMonthStr = intent.getStringExtra("SELECTED_MONTH")

        setContent {
            MyFinancesTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.White
                ) {
                    ExpandableCategoriesScreen(
                        selectedMonthStr = selectedMonthStr,
                        onBackClick = { finish() }
                    )
                }
            }
        }
    }
}

private data class CategoryGroup(
    val category: ExpenseCategory,
    val sortedExpenses: List<Expense>,
    val totalFormatted: String
)

private fun prepareCategoryGroups(groupedExpenses: Map<ExpenseCategory, List<Expense>>): List<CategoryGroup> {
    val order = listOf("FOOD", "TRANSPORT", "ENTERTAINMENT", "BILLS", "CLOTHING", "HEALTH", "OTHER")
    val sortedKeys = groupedExpenses.keys.sortedBy { category ->
        val index = order.indexOf(category.name)
        if (index == -1) Int.MAX_VALUE else index
    }

    return sortedKeys.map { category ->
        val sortedExpenses = groupedExpenses[category]
            ?.sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.id })
            ?: emptyList()
        val total = sortedExpenses.sumOf { it.amount.toDouble() }.toFloat()

        CategoryGroup(
            category = category,
            sortedExpenses = sortedExpenses,
            totalFormatted = String.format("%.2f zł", total)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpandableCategoriesScreen(
    selectedMonthStr: String?,
    onBackClick: () -> Unit
) {
    var categoryGroups by remember { mutableStateOf<List<CategoryGroup>>(emptyList()) }
    var totalSum by remember { mutableStateOf(0.0) }
    var isLoading by remember { mutableStateOf(true) }
    var expandedCategoryNames by rememberSaveable { mutableStateOf(emptyList<String>()) }

    val targetMonth = remember(selectedMonthStr) {
        selectedMonthStr?.let { YearMonth.parse(it) }
    }

    val monthYearLabel = remember(targetMonth) {
        if (targetMonth == null) {
            "Wszystkie wydatki"
        } else {
            val localePl = Locale("pl", "PL")
            val formatter = DateTimeFormatter.ofPattern("LLLL yyyy", localePl)
            targetMonth.format(formatter).replaceFirstChar { it.uppercase(localePl) }
        }
    }

    DisposableEffect(Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            isLoading = false
            return@DisposableEffect onDispose {}
        }

        val databaseRef = FirebaseDatabase.getInstance().getReference("Users").child(uid).child("Expenses")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val fetchedExpenses = mutableListOf<Expense>()
                for (child in snapshot.children) {
                    val id = child.key ?: ""
                    val name = child.child("name").getValue(String::class.java) ?: ""
                    val amount = child.child("amount").getValue(Double::class.java)?.toFloat() ?: 0f
                    val dateStr = child.child("date").getValue(String::class.java) ?: LocalDate.now().toString()
                    val catStr = child.child("category").getValue(String::class.java) ?: ExpenseCategory.OTHER.name

                    val category = try {
                        ExpenseCategory.valueOf(catStr)
                    } catch (_: IllegalArgumentException) {
                        ExpenseCategory.OTHER
                    }

                    val expenseDate = LocalDate.parse(dateStr)
                    if (targetMonth == null || YearMonth.from(expenseDate) == targetMonth) {
                        fetchedExpenses.add(Expense(id, name, amount, expenseDate, category))
                    }
                }

                totalSum = fetchedExpenses.sumOf { it.amount.toDouble() }
                categoryGroups = prepareCategoryGroups(fetchedExpenses.groupBy { it.category })
                isLoading = false
            }

            override fun onCancelled(error: DatabaseError) {
                isLoading = false
            }
        }
        databaseRef.addValueEventListener(listener)
        onDispose { databaseRef.removeEventListener(listener) }
    }

    Scaffold(
        containerColor = Color.White,
        topBar = {
            TopAppBar(
                expandedHeight = 52.dp,
                title = { Text(text = "Wydatki w kategoriach") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Wstecz"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White,
                    titleContentColor = Color.Black,
                    navigationIconContentColor = Color.Black
                )
            )
        }
    ) { innerPadding ->
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color(0xFF74C69D))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp)
                ) {
                    Text(
                        text = monthYearLabel,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Gray
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = String.format(Locale("pl", "PL"), "%.2f zł", totalSum),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = categoryGroups,
                        key = { group -> group.category.name }
                    ) { group ->
                        val isExpanded = expandedCategoryNames.contains(group.category.name)

                        ExpandableCategoryCard(
                            category = group.category,
                            expenses = group.sortedExpenses,
                            totalFormatted = group.totalFormatted,
                            isExpanded = isExpanded,
                            onExpandChange = { expanded ->
                                expandedCategoryNames = if (expanded) {
                                    expandedCategoryNames + group.category.name
                                } else {
                                    expandedCategoryNames - group.category.name
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExpandableCategoryCard(
    category: ExpenseCategory,
    expenses: List<Expense>,
    totalFormatted: String,
    isExpanded: Boolean,
    onExpandChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }

    val baseColor = Color(category.color.toArgb())
    val backgroundColor = baseColor.copy(alpha = 0.18f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(backgroundColor)
            .animateContentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = interactionSource,
                    indication = null
                ) {
                    onExpandChange(!isExpanded)
                }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val categoryIcon = when (category.name) {
                    "FOOD" -> Icons.Default.ShoppingCart
                    "TRANSPORT" -> Icons.Default.DirectionsCar
                    "ENTERTAINMENT" -> Icons.Default.MusicNote
                    "CLOTHING" -> Icons.Default.Checkroom
                    "HEALTH" -> Icons.Default.MedicalServices
                    "BILLS" -> Icons.Default.ReceiptLong
                    else -> Icons.Default.List
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(baseColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon,
                        contentDescription = category.displayName,
                        modifier = Modifier.size(24.dp),
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = category.displayName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = baseColor
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = totalFormatted,
                    fontWeight = FontWeight.Bold,
                    color = baseColor
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = "Rozwiń/Zwiń",
                    tint = baseColor
                )
            }
        }

        if (isExpanded) {

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                expenses.forEach { expense ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val intent = Intent(context, ExpenseDetailActivity::class.java).apply {
                                    putExtra("EXTRA_ID", expense.id)
                                }
                                context.startActivity(intent)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(baseColor)
                            )
                            Spacer(modifier = Modifier.width(12.dp))

                            Column {
                                Text(
                                    text = expense.name,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = expense.date.toString(),
                                    color = Color.Gray,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Text(
                            text = String.format("- %.2f zł", expense.amount),
                            color = baseColor,
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }
    }
}