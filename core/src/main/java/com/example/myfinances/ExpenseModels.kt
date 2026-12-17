package com.example.myfinances

import androidx.annotation.ColorInt
import java.time.LocalDate

// 1. Zbiór dostępnych kategorii
enum class ExpenseCategory(val displayName: String, @ColorInt val colorArgb: Int) {
    FOOD("Jedzenie", 0xFF4CAF50.toInt()),
    TRANSPORT("Transport", 0xFF2196F3.toInt()),
    ENTERTAINMENT("Rozrywka", 0xFFFF9800.toInt()),
    BILLS("Rachunki", 0xFFF44336.toInt()),
    CLOTHING("Odzież", 0xFF9C27B0.toInt()), // <--- NOWA KATEGORIA (Fioletowy)
    HEALTH("Zdrowie", 0xFF00A6A6.toInt()),  // <--- NOWA KATEGORIA (Morski/Teal)
    OTHER("Inne", 0xFF9E9E9E.toInt())
}

// 2. Model pojedynczego wydatku
// Zaktualizuj swoją klasę Expense:
data class Expense(
    val id: String,
    val name: String,
    val amount: Float,
    val date: LocalDate,
    val category: ExpenseCategory
)

val mockExpenses = listOf(
    Expense("", "Biedronka - zakupy", 150.5f, LocalDate.now(), ExpenseCategory.FOOD),
    Expense("", "Paliwo Orlen", 200.0f, LocalDate.now().minusDays(1), ExpenseCategory.TRANSPORT),
    Expense("", "Kino", 45.0f, LocalDate.now().minusDays(2), ExpenseCategory.ENTERTAINMENT),
    Expense("", "Abonament Spotify", 20.0f, LocalDate.now().minusDays(3), ExpenseCategory.OTHER)
)