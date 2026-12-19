package com.example.myfinances

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import com.google.android.material.appbar.MaterialToolbar
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import java.time.LocalDate
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.min

class CategoryDetailsXmlActivity : AppCompatActivity() {

    private lateinit var progressBar: ProgressBar
    private lateinit var contentLayout: LinearLayout
    private lateinit var tvCategoryTitle: TextView
    private lateinit var tvTotalSum: TextView
    private lateinit var pieChartContainer: LinearLayout
    private lateinit var legendScrollView: ScrollView
    private lateinit var legendContainer: LinearLayout
    private lateinit var tvEmptyExpenses: TextView

    private val plLocale = Locale("pl", "PL")
    private val legendRows = mutableListOf<View>()
    private var selectedIndex: Int? = null
    private var selectedExpenseId: String? = null
    private var currentRotationAngle: Float = 0f
    private var currentPieChartView: PieChartView? = null
    private var expensesRef: DatabaseReference? = null
    private var valueEventListener: ValueEventListener? = null
    private var currentCategory: ExpenseCategory = ExpenseCategory.OTHER

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_category_details_xml)

        progressBar = findViewById(R.id.progressBarDetails)
        contentLayout = findViewById(R.id.contentLayoutDetails)
        tvCategoryTitle = findViewById(R.id.tvCategoryTitle)
        tvTotalSum = findViewById(R.id.tvTotalSum)
        pieChartContainer = findViewById(R.id.pieChartContainer)
        legendScrollView = findViewById(R.id.legendScrollView)
        legendContainer = findViewById(R.id.legendContainer)
        tvEmptyExpenses = findViewById(R.id.tvEmptyExpenses)

        findViewById<MaterialToolbar>(R.id.toolbarCategoryDetails).setNavigationOnClickListener { finish() }

        val categoryName = intent.getStringExtra("CATEGORY_NAME") ?: run {
            finish()
            return
        }
        val category = try {
            ExpenseCategory.valueOf(categoryName)
        } catch (_: IllegalArgumentException) {
            ExpenseCategory.OTHER
        }
        currentCategory = category

        val iconRes = categoryIconRes(category)
        tvCategoryTitle.text = category.displayName
        findViewById<ImageView>(R.id.ivCategoryHeaderIcon).apply {
            setImageResource(iconRes)
            imageTintList = ColorStateList.valueOf(category.colorArgb)
        }
        findViewById<ImageView>(R.id.ivChartCenterIcon).setImageResource(iconRes)
        (findViewById<FrameLayout>(R.id.flChartCenterIcon).background.mutate() as? GradientDrawable)
            ?.setColor(category.colorArgb)

        loadCategoryData(categoryName)
    }

    override fun onDestroy() {
        super.onDestroy()
        valueEventListener?.let { expensesRef?.removeEventListener(it) }
    }

    private fun loadCategoryData(categoryName: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            displayData(emptyList())
            return
        }
        val databaseRef = FirebaseDatabase.getInstance().getReference("Users").child(uid).child("Expenses")
        expensesRef = databaseRef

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
                        val amount = child.child("amount").getValue(Double::class.java)?.toFloat() ?: 0f
                        val dateStr = child.child("date").getValue(String::class.java) ?: LocalDate.now().toString()

                        val date = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: continue

                        if (date.monthValue == currentMonth && date.year == currentYear) {
                            fetchedExpenses.add(Expense(id, name, amount, date, currentCategory))
                        }
                    }
                }

                fetchedExpenses.sortByDescending { it.amount }
                displayData(fetchedExpenses)
            }

            override fun onCancelled(error: DatabaseError) {
                progressBar.visibility = View.GONE
            }
        }
        valueEventListener = listener
        databaseRef.addValueEventListener(listener)
    }

    // Funkcja generująca nieskończoną ilość unikalnych kolorów
    private fun generateColor(index: Int): Int {
        // Użycie Złotego Kąta (137.5 stopni) gwarantuje, że każdy kolejny kolor
        // jest przesunięty na kole barw w sposób minimalizujący nakładanie się.
        val hue = (index * 137.508f) % 360f
        // Nasycenie (0.7) i Jasność (0.9) - dają ładne, żywe, "pastelowe" odcienie
        return Color.HSVToColor(floatArrayOf(hue, 0.7f, 0.9f))
    }

    private fun calculatePercentages(amounts: List<Float>): List<Int> {
        if (amounts.isEmpty()) return emptyList()
        val total = amounts.sumOf { it.toDouble() }
        if (total <= 0.0) return List(amounts.size) { 0 }

        return amounts.map { kotlin.math.round((it.toDouble() / total) * 100.0).toInt() }
    }

    private fun displayData(expenses: List<Expense>) {
        progressBar.visibility = View.GONE
        contentLayout.visibility = View.VISIBLE
        currentRotationAngle = currentPieChartView?.rotationAngle ?: currentRotationAngle
        legendContainer.removeAllViews()
        legendRows.clear()
        pieChartContainer.removeAllViews()
        selectedIndex = selectedExpenseId?.let { id ->
            expenses.indexOfFirst { it.id == id }.takeIf { it >= 0 }
        }
        if (selectedIndex == null) selectedExpenseId = null

        val totalSumDouble = expenses.sumOf { it.amount.toDouble() }
        tvTotalSum.text = String.format(plLocale, "%.2f zł", totalSumDouble)

        val amounts = expenses.map { it.amount }
        val chartPercentages = calculatePercentages(amounts)
        val dynamicallyGeneratedColors = expenses.indices.map { generateColor(it) }

        val pieChartView = PieChartView(this, amounts, chartPercentages, dynamicallyGeneratedColors)
        pieChartView.rotationAngle = currentRotationAngle
        pieChartView.setSelectedIndex(selectedIndex)
        currentPieChartView = pieChartView
        pieChartView.setOnSliceClickListener { index ->
            val oldIndex = selectedIndex
            selectedIndex = if (oldIndex == index) null else index
            selectedExpenseId = selectedIndex?.let { expenses[it].id }
            pieChartView.setSelectedIndex(selectedIndex)
            oldIndex?.let { updateCardStyle(it, dynamicallyGeneratedColors[it], false) }
            selectedIndex?.let {
                updateCardStyle(it, dynamicallyGeneratedColors[it], true)
                legendScrollView.post { legendScrollView.smoothScrollTo(0, legendRows[it].top) }
            }
        }

        val sizePx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            250f,
            resources.displayMetrics
        ).toInt()

        pieChartContainer.addView(pieChartView, LinearLayout.LayoutParams(sizePx, sizePx))

        if (expenses.isEmpty()) {
            legendScrollView.visibility = View.GONE
            tvEmptyExpenses.visibility = View.VISIBLE
            return
        }
        legendScrollView.visibility = View.VISIBLE
        tvEmptyExpenses.visibility = View.GONE

        expenses.forEachIndexed { index, expense ->
            val exactPercentage =
                if (totalSumDouble > 0.0) (expense.amount.toDouble() / totalSumDouble) * 100.0 else 0.0
            val color = dynamicallyGeneratedColors[index]
            addLegendItem(expense, exactPercentage, color)
        }
        selectedIndex?.let { updateCardStyle(it, dynamicallyGeneratedColors[it], true) }
    }

    private fun dpToPx(dp: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics).toInt()

    private fun updateCardStyle(index: Int, color: Int, isSelected: Boolean) {
        val bg = legendRows.getOrNull(index)?.background?.mutate() as? GradientDrawable ?: return
        bg.setColor(ColorUtils.setAlphaComponent(color, if (isSelected) 82 else 46))
        bg.setStroke(if (isSelected) dpToPx(2f) else 0, color)
    }

    private fun addLegendItem(expense: Expense, exactPercentage: Double, color: Int) {
        val pad = dpToPx(16f)
        val marginV = dpToPx(6f)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, marginV, 0, marginV)
            }
            setPadding(pad, pad, pad, pad)
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_expense_item)
            (background.mutate() as? GradientDrawable)?.setColor(ColorUtils.setAlphaComponent(color, 46))

            setOnClickListener {
                val intent = Intent(this@CategoryDetailsXmlActivity, ExpenseDetailXMLActivity::class.java).apply {
                    putExtra("EXTRA_ID", expense.id)
                }
                startActivity(intent)
            }
        }

        val dotSize = dpToPx(20f)
        val colorIndicator = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply { marginEnd = dpToPx(16f) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
            }
        }

        val tvName = TextView(this).apply {
            text = expense.name
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1F1F1F"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpToPx(12f)
            }
        }

        val rightCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }

        val tvAmount = TextView(this).apply {
            text = String.format(plLocale, "- %.2f zł", expense.amount)
            setTextColor(color)
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
        }

        val tvPercentage = TextView(this).apply {
            text = String.format(plLocale, "%.1f%%", exactPercentage)
            setTextColor(Color.GRAY)
            textSize = 12f
        }

        rightCol.addView(tvAmount)
        rightCol.addView(tvPercentage)

        row.addView(colorIndicator)
        row.addView(tvName)
        row.addView(rightCol)

        legendRows.add(row)
        legendContainer.addView(row)
    }
}

class PieChartView(context: Context, private val data: List<Float>, private val percentages: List<Int>, private val colors: List<Int>) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 48f, resources.displayMetrics)
        strokeCap = Paint.Cap.BUTT
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, resources.displayMetrics)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val rectF = RectF()
    var rotationAngle = 0f
    private var lastTouchAngle = 0f
    private var downX = 0f
    private var downY = 0f
    private var isDragging = false
    private var selectedIndex: Int? = null
    private var onSliceClickListener: ((Int) -> Unit)? = null

    fun setSelectedIndex(index: Int?) {
        selectedIndex = index
        invalidate()
    }

    fun setOnSliceClickListener(listener: (Int) -> Unit) {
        onSliceClickListener = listener
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val padding = paint.strokeWidth / 2f
        rectF.set(padding, padding, width - padding, height - padding)

        val total = data.sum()
        if (data.isEmpty() || total <= 0f) {
            paint.color = Color.parseColor("#EAEAEA")
            canvas.drawArc(rectF, 0f, 360f, false, paint)
            return
        }

        var currentAngle = -90f + rotationAngle

        val cx = width / 2f
        val cy = height / 2f
        val radius = (width - paint.strokeWidth) / 2f

        data.forEachIndexed { index, value ->
            val sweepAngle = if (total > 0) (value / total) * 360f else 0f
            val isDimmed = selectedIndex != null && selectedIndex != index
            paint.color = if (isDimmed) ColorUtils.setAlphaComponent(colors[index], 89) else colors[index]
            canvas.drawArc(rectF, currentAngle, sweepAngle, false, paint)

            val percentage = percentages[index]

            if (percentage > 4) {
                val middleAngle = Math.toRadians((currentAngle + sweepAngle / 2).toDouble())
                val textX = cx + radius * kotlin.math.cos(middleAngle).toFloat()
                val textY = cy + radius * kotlin.math.sin(middleAngle).toFloat() - (textPaint.descent() + textPaint.ascent()) / 2

                textPaint.alpha = if (isDimmed) 120 else 255
                canvas.drawText("$percentage%", textX, textY, textPaint)
            }

            currentAngle += sweepAngle
        }
        textPaint.alpha = 255
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val cx = width / 2f
        val cy = height / 2f

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastTouchAngle = getAngle(event.x, event.y, cx, cy)
                isDragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isDragging && hypot(event.x - downX, event.y - downY) > touchSlop) {
                    isDragging = true
                }
                if (isDragging) {
                    val currentTouchAngle = getAngle(event.x, event.y, cx, cy)
                    var deltaAngle = currentTouchAngle - lastTouchAngle
                    if (deltaAngle > 180f) deltaAngle -= 360f
                    if (deltaAngle < -180f) deltaAngle += 360f
                    rotationAngle += deltaAngle
                    lastTouchAngle = currentTouchAngle
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val total = data.sum()
                if (!isDragging && data.isNotEmpty() && total > 0f) {
                    val dist = hypot(event.x - cx, event.y - cy)
                    val outerRadius = min(width, height) / 2f
                    if (dist in (outerRadius - paint.strokeWidth)..outerRadius) {
                        var rel = (getAngle(event.x, event.y, cx, cy) - (-90f + rotationAngle)) % 360f
                        if (rel < 0f) rel += 360f
                        var accum = 0f
                        for (i in data.indices) {
                            val sweep = (data[i] / total) * 360f
                            if (i == data.lastIndex || rel < accum + sweep) {
                                onSliceClickListener?.invoke(i)
                                break
                            }
                            accum += sweep
                        }
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun getAngle(x: Float, y: Float, cx: Float, cy: Float): Float {
        val angle = Math.toDegrees(kotlin.math.atan2((y - cy).toDouble(), (x - cx).toDouble())).toFloat()
        return if (angle < 0) angle + 360f else angle
    }
}