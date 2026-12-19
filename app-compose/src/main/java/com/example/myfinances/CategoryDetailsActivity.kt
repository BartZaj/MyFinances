package com.example.myfinances

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfinances.ui.theme.MyFinancesTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class CategoryDetailsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val categoryName = intent.getStringExtra("CATEGORY_NAME") ?: run {
            finish()
            return
        }

        setContent {
            MyFinancesTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.White
                ) {
                    CategoryDetailsScreen(categoryName, onBackClick = { finish() })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDetailsScreen(categoryName: String, onBackClick: () -> Unit = {}) {
    val category = remember(categoryName) {
        try {
            ExpenseCategory.valueOf(categoryName)
        } catch (_: IllegalArgumentException) {
            ExpenseCategory.OTHER
        }
    }
    val plLocale = remember { Locale("pl", "PL") }
    var expensesList by remember { mutableStateOf<List<Expense>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedExpenseId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(categoryName) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            isLoading = false
            return@DisposableEffect onDispose {}
        }

        val databaseRef =
            FirebaseDatabase.getInstance().getReference("Users").child(uid).child("Expenses")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val currentMonth = LocalDate.now().monthValue
                val currentYear = LocalDate.now().year

                val fetchedExpenses = mutableListOf<Expense>()
                for (child in snapshot.children) {
                    val catStr = child.child("category").getValue(String::class.java) ?: ""

                    if (catStr == categoryName) {
                        val id = child.key ?: ""
                        val name = child.child("name").getValue(String::class.java) ?: ""
                        val amount =
                            child.child("amount").getValue(Double::class.java)?.toFloat() ?: 0f
                        val dateStr =
                            child.child("date").getValue(String::class.java) ?: LocalDate.now()
                                .toString()

                        val date = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: continue

                        // FILTROWANIE: Bierzemy pod uwagę tylko wydatki z bieżącego miesiąca i roku
                        if (date.monthValue == currentMonth && date.year == currentYear) {
                            fetchedExpenses.add(
                                Expense(
                                    id,
                                    name,
                                    amount,
                                    date,
                                    category
                                )
                            )
                        }
                    }
                }

                val sorted = fetchedExpenses.sortedByDescending { it.amount }
                expensesList = sorted
                if (selectedExpenseId != null && sorted.none { it.id == selectedExpenseId }) {
                    selectedExpenseId = null
                }
                isLoading = false
            }

            override fun onCancelled(error: DatabaseError) {
                isLoading = false
            }
        }
        databaseRef.addValueEventListener(listener)
        onDispose { databaseRef.removeEventListener(listener) }
    }

    // Dynamiczne generowanie kolorów (przelicza się ponownie tylko gdy zmieni się expensesList)
    val dynamicColors = remember(expensesList) {
        expensesList.indices.map { index ->
            // Używamy Złotego Kąta, nasycenia 0.7 i jasności 0.9 dla ładnych kolorów
            val hue = (index * 137.508f) % 360f
            Color.hsv(hue = hue, saturation = 0.7f, value = 0.9f)
        }
    }

    // Zaokrąglone procenty na wykres (liczone raz przy zmianie listy)
    val chartPercentages = remember(expensesList) {
        calculatePercentages(expensesList.map { it.amount })
    }

    Scaffold(
        containerColor = Color.White,
        topBar = {
            TopAppBar(
                expandedHeight = 52.dp,
                title = { Text(text = "Analiza kategorii") },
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
            // Obliczamy sumę wcześniej, bo wyświetlamy ją na samej górze
            val totalSumDouble = remember(expensesList) { expensesList.sumOf { it.amount.toDouble() } }
            val totalSum = totalSumDouble.toFloat()
            val listState = rememberLazyListState()
            val coroutineScope = rememberCoroutineScope()
            val selectedIndex = selectedExpenseId?.let { id ->
                expensesList.indexOfFirst { it.id == id }.takeIf { it >= 0 }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
            ) {

                // 1. NAGŁÓWEK: Kategoria i suma w jednej linii
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = "Kategoria:",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Gray
                        )
                        Row(
                            modifier = Modifier.padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = category.displayName,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = categoryDetailIcon(category),
                                contentDescription = category.displayName,
                                tint = category.color,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Suma wydatków:",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Gray
                        )
                        Text(
                            text = String.format(plLocale, "%.2f zł", totalSumDouble),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                // 2. WYKRES (odpowiednik pieChartContainer) - centrujemy go horyzontalnie
                val density = LocalDensity.current
                val strokeWidthPx = with(density) { 48.dp.toPx() }
                val textSizePx = with(density) { 14.sp.toPx() }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 32.dp)
                        .size(250.dp)
                ) {
                    var rotationAngle by remember { mutableFloatStateOf(0f) }
                    val currentExpenses by rememberUpdatedState(expensesList)
                    val currentTotalSum by rememberUpdatedState(totalSum)
                    val currentRotation by rememberUpdatedState(rotationAngle)
                    val currentOnSliceTap by rememberUpdatedState<(String, Int) -> Unit> { id, index ->
                        if (selectedExpenseId == id) {
                            selectedExpenseId = null
                        } else {
                            selectedExpenseId = id
                            coroutineScope.launch { listState.animateScrollToItem(index) }
                        }
                    }

                    val textPaint = remember(textSizePx) {
                        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.WHITE
                            textSize = textSizePx
                            textAlign = android.graphics.Paint.Align.CENTER
                            isFakeBoldText = true
                        }
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(strokeWidthPx) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val startPos = down.position
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    var lastAngle = Math.toDegrees(
                                        atan2((startPos.y - cy).toDouble(), (startPos.x - cx).toDouble())
                                    ).toFloat()
                                    var isDragging = false

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            if (!isDragging && currentTotalSum > 0f && currentExpenses.isNotEmpty()) {
                                                val dx = change.position.x - cx
                                                val dy = change.position.y - cy
                                                val dist = hypot(dx, dy)
                                                val outerRadius = min(size.width, size.height) / 2f
                                                if (dist in (outerRadius - strokeWidthPx)..outerRadius) {
                                                    val touchAngle = Math.toDegrees(
                                                        atan2(dy.toDouble(), dx.toDouble())
                                                    ).toFloat()
                                                    var rel = (touchAngle - (-90f + currentRotation)) % 360f
                                                    if (rel < 0f) rel += 360f
                                                    var accum = 0f
                                                    for (i in currentExpenses.indices) {
                                                        val sweep = (currentExpenses[i].amount / currentTotalSum) * 360f
                                                        if (i == currentExpenses.lastIndex || rel < accum + sweep) {
                                                            currentOnSliceTap(currentExpenses[i].id, i)
                                                            break
                                                        }
                                                        accum += sweep
                                                    }
                                                }
                                            }
                                            break
                                        }
                                        if (!isDragging && hypot(change.position.x - startPos.x, change.position.y - startPos.y) > viewConfiguration.touchSlop) {
                                            isDragging = true
                                        }
                                        if (isDragging) {
                                            val currentAngle = Math.toDegrees(
                                                atan2((change.position.y - cy).toDouble(), (change.position.x - cx).toDouble())
                                            ).toFloat()
                                            var delta = currentAngle - lastAngle
                                            if (delta > 180f) delta -= 360f
                                            if (delta < -180f) delta += 360f
                                            rotationAngle += delta
                                            lastAngle = currentAngle
                                            change.consume()
                                        }
                                    }
                                }
                            }
                    ) {
                        var startAngle = -90f + rotationAngle

                        val padding = strokeWidthPx / 2f
                        val arcSize = Size(size.width - strokeWidthPx, size.height - strokeWidthPx)
                        val radius = (size.width - strokeWidthPx) / 2f

                        if (expensesList.isEmpty() || totalSum <= 0f) {
                            drawArc(
                                color = Color(0xFFEAEAEA),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Butt),
                                size = arcSize,
                                topLeft = Offset(padding, padding)
                            )
                        }

                        expensesList.forEachIndexed { index, expense ->
                            val sweepAngle =
                                if (totalSum > 0) (expense.amount / totalSum) * 360f else 0f
                            val isDimmed = selectedIndex != null && selectedIndex != index

                            drawArc(
                                color = if (isDimmed) dynamicColors[index].copy(alpha = 0.35f) else dynamicColors[index],
                                startAngle = startAngle,
                                sweepAngle = sweepAngle,
                                useCenter = false,
                                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Butt),
                                size = arcSize,
                                topLeft = Offset(padding, padding)
                            )

                            val percentage = chartPercentages[index]

                            if (percentage > 4) {
                                val middleAngle =
                                    Math.toRadians((startAngle + sweepAngle / 2).toDouble())
                                val cx = size.width / 2f
                                val cy = size.height / 2f

                                val textX = cx + radius * cos(middleAngle).toFloat()
                                val textY =
                                    cy + radius * sin(middleAngle).toFloat() - (textPaint.descent() + textPaint.ascent()) / 2

                                textPaint.alpha = if (isDimmed) 120 else 255
                                drawContext.canvas.nativeCanvas.drawText(
                                    "$percentage%",
                                    textX,
                                    textY,
                                    textPaint
                                )
                            }

                            startAngle += sweepAngle
                        }
                        textPaint.alpha = 255
                    }

                    // Ikona kategorii w środku wykresu
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(category.color),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = categoryDetailIcon(category),
                            contentDescription = category.displayName,
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                } // Koniec Box z wykresem

                // 3. LISTA (odpowiednik ScrollView -> legendContainer)
                val context = LocalContext.current
                val cardShape = RoundedCornerShape(24.dp)

                if (expensesList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Brak wydatków w tej kategorii w tym miesiącu.",
                            color = Color.Gray,
                            fontSize = 15.sp
                        )
                    }
                } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(
                        items = expensesList.withIndex().toList(),
                        key = { (_, expense) -> expense.id }
                    ) { (index, expense) ->
                        val exactPercentage =
                            if (totalSumDouble > 0.0) (expense.amount.toDouble() / totalSumDouble) * 100.0 else 0.0
                        val itemColor = dynamicColors[index]
                        val isSelected = selectedExpenseId == expense.id

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(itemColor.copy(alpha = 0.18f))
                                .then(if (isSelected) Modifier.border(2.dp, itemColor, cardShape) else Modifier)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    val intent = Intent(context, ExpenseDetailActivity::class.java).apply {
                                        putExtra("EXTRA_ID", expense.id)
                                    }
                                    context.startActivity(intent)
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .background(itemColor, CircleShape)
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(
                                    text = expense.name,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1F1F1F),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = String.format(plLocale, "- %.2f zł", expense.amount),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = itemColor
                                )
                                Text(
                                    text = String.format(plLocale, "%.1f%%", exactPercentage),
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

private fun categoryDetailIcon(category: ExpenseCategory): ImageVector =
    when (category.name) {
        "FOOD" -> Icons.Default.ShoppingCart
        "TRANSPORT" -> Icons.Default.DirectionsCar
        "ENTERTAINMENT" -> Icons.Default.MusicNote
        "BILLS" -> Icons.Default.ReceiptLong
        "CLOTHING" -> Icons.Default.Checkroom
        "HEALTH" -> Icons.Default.MedicalServices
        else -> Icons.Default.List
    }

private fun calculatePercentages(amounts: List<Float>): List<Int> {
    if (amounts.isEmpty()) return emptyList()
    val total = amounts.sumOf { it.toDouble() }
    if (total <= 0.0) return List(amounts.size) { 0 }

    return amounts.map { kotlin.math.round((it.toDouble() / total) * 100.0).toInt() }
}