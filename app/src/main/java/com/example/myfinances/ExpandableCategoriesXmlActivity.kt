package com.example.myfinances

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

class ExpandableCategoriesXmlActivity : AppCompatActivity() {

    private lateinit var toolbar: MaterialToolbar
    private lateinit var progressBar: ProgressBar
    private lateinit var contentLayout: LinearLayout
    private lateinit var tvMonthYear: TextView
    private lateinit var tvTotalSum: TextView
    private lateinit var recyclerView: RecyclerView

    private var targetMonth: YearMonth? = null

    private var expensesRef: DatabaseReference? = null
    private var valueEventListener: ValueEventListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_expandable_categories)

        bindViews()

        toolbar.setNavigationOnClickListener { finish() }
        recyclerView.layoutManager = LinearLayoutManager(this)

        val selectedMonthStr = intent.getStringExtra("SELECTED_MONTH")
        targetMonth = selectedMonthStr?.let { YearMonth.parse(it) }

        tvMonthYear.text = formatMonthYearPl(targetMonth)

        observeExpenses()
    }

    private fun bindViews() {
        toolbar = findViewById(R.id.toolbarCategories)
        progressBar = findViewById(R.id.progressBar)
        contentLayout = findViewById(R.id.contentLayout)
        tvMonthYear = findViewById(R.id.tvMonthYear)
        tvTotalSum = findViewById(R.id.tvTotalSum)
        recyclerView = findViewById(R.id.recyclerView)
    }

    private fun observeExpenses() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            progressBar.visibility = View.GONE
            return
        }

        expensesRef = FirebaseDatabase.getInstance()
            .getReference("Users")
            .child(uid)
            .child("Expenses")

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

                val grouped = fetchedExpenses.groupBy { it.category }
                val totalSum = fetchedExpenses.sumOf { it.amount.toDouble() }
                tvTotalSum.text = String.format(Locale("pl", "PL"), "%.2f zł", totalSum)

                progressBar.visibility = View.GONE
                contentLayout.visibility = View.VISIBLE

                val currentAdapter = recyclerView.adapter as? CategoryExpandableAdapter
                if (currentAdapter == null) {
                    recyclerView.adapter = CategoryExpandableAdapter(grouped)
                } else {
                    currentAdapter.updateData(grouped)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                progressBar.visibility = View.GONE
            }
        }

        valueEventListener = listener
        expensesRef?.addValueEventListener(listener)
    }

    private fun formatMonthYearPl(month: YearMonth?): String {
        if (month == null) return "Wszystkie wydatki"
        val localePl = Locale("pl", "PL")
        val formatter = DateTimeFormatter.ofPattern("LLLL yyyy", localePl)
        return month.format(formatter).replaceFirstChar { it.uppercase(localePl) }
    }

    override fun onDestroy() {
        super.onDestroy()
        valueEventListener?.let { expensesRef?.removeEventListener(it) }
    }
}

class CategoryExpandableAdapter(groupedExpenses: Map<ExpenseCategory, List<Expense>>) :
    RecyclerView.Adapter<CategoryExpandableAdapter.ViewHolder>() {

    private data class CategoryGroup(
        val category: ExpenseCategory,
        val sortedExpenses: List<Expense>,
        val totalFormatted: String
    )

    private val categoryOrder = listOf("FOOD", "TRANSPORT", "ENTERTAINMENT", "BILLS", "CLOTHING", "HEALTH", "OTHER")
    private var categoryGroups: List<CategoryGroup> = prepareGroups(groupedExpenses)
    private val expandedCategories = mutableSetOf<ExpenseCategory>()

    private fun prepareGroups(groupedExpenses: Map<ExpenseCategory, List<Expense>>): List<CategoryGroup> {
        val sortedKeys = groupedExpenses.keys.sortedBy { category ->
            val index = categoryOrder.indexOf(category.name)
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

    fun updateData(newGroupedExpenses: Map<ExpenseCategory, List<Expense>>) {
        categoryGroups = prepareGroups(newGroupedExpenses)
        val activeCategories = categoryGroups.map { it.category }.toSet()
        expandedCategories.retainAll(activeCategories)
        notifyDataSetChanged()
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cardLayout: LinearLayout = view.findViewById(R.id.cardLayout)
        val headerLayout: RelativeLayout = view.findViewById(R.id.headerLayout)
        val iconCircleBackground: View = view.findViewById(R.id.iconCircleBackground)
        val iconIndicator: ImageView = view.findViewById(R.id.iconIndicator)
        val tvCategoryName: TextView = view.findViewById(R.id.tvCategoryName)
        val tvCategoryTotal: TextView = view.findViewById(R.id.tvCategoryTotal)
        val ivArrow: ImageView = view.findViewById(R.id.ivArrow)
        val expandableContent: LinearLayout = view.findViewById(R.id.expandableContent)

        val cardShape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 64f
        }
        val circleShape = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
        }

        init {
            cardLayout.background = cardShape
            iconCircleBackground.background = circleShape
            iconIndicator.setColorFilter(Color.WHITE)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_expandable_category, parent, false)
        return ViewHolder(view)
    }

    override fun onViewRecycled(holder: ViewHolder) {
        super.onViewRecycled(holder)
        holder.expandableContent.visibility = View.GONE
        holder.expandableContent.removeAllViews()
        holder.ivArrow.rotation = 0f
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val group = categoryGroups[position]
        val category = group.category

        val baseColor = category.color.toArgb()
        val backgroundColor = ColorUtils.setAlphaComponent(baseColor, (255 * 0.18).toInt())

        holder.tvCategoryName.text = category.displayName
        holder.tvCategoryTotal.text = group.totalFormatted

        holder.cardShape.setColor(backgroundColor)
        holder.circleShape.setColor(baseColor)
        holder.tvCategoryName.setTextColor(baseColor)
        holder.tvCategoryTotal.setTextColor(baseColor)
        holder.ivArrow.setColorFilter(baseColor)
        holder.iconIndicator.setImageResource(getIconRes(category))

        val isExpanded = expandedCategories.contains(category)
        holder.expandableContent.removeAllViews()

        if (isExpanded) {
            populateExpenses(holder.expandableContent, group.sortedExpenses, baseColor)
            holder.expandableContent.visibility = View.VISIBLE
            holder.ivArrow.rotation = 180f
        } else {
            holder.expandableContent.visibility = View.GONE
            holder.ivArrow.rotation = 0f
        }

        holder.headerLayout.setOnClickListener {
            val currentlyExpanded = expandedCategories.contains(category)

            if (!currentlyExpanded) {
                holder.expandableContent.removeAllViews()
                populateExpenses(holder.expandableContent, group.sortedExpenses, baseColor)
            }

            val parent = holder.itemView.parent as? ViewGroup
            if (parent != null) {
                val customTransition = TransitionSet().apply {
                    ordering = TransitionSet.ORDERING_TOGETHER
                    duration = 250
                    addTransition(ChangeBounds())

                    addTransition(Fade(Fade.IN).apply {
                        startDelay = 100
                        duration = 150
                        excludeTarget(holder.expandableContent, true)
                    })

                    addTransition(Fade().apply {
                        addTarget(holder.expandableContent)
                        for (i in 0 until holder.expandableContent.childCount) {
                            addTarget(holder.expandableContent.getChildAt(i))
                        }
                    })
                }
                TransitionManager.beginDelayedTransition(parent, customTransition)
            }

            if (currentlyExpanded) {
                expandedCategories.remove(category)
                holder.expandableContent.removeAllViews()
                holder.expandableContent.visibility = View.GONE
                holder.ivArrow.animate().rotation(0f).setDuration(250).start()
            } else {
                expandedCategories.add(category)
                holder.expandableContent.visibility = View.VISIBLE
                holder.ivArrow.animate().rotation(180f).setDuration(250).start()
            }
        }
    }

    private fun populateExpenses(
        container: LinearLayout,
        expenses: List<Expense>,
        baseColor: Int
    ) {
        val context = container.context
        val outValue = TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
        val rippleResId = outValue.resourceId

        for (expense in expenses) {
            val row = LinearLayout(context).apply {
                id = View.generateViewId()
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setPadding(0, 21, 0, 21)
                }
                setBackgroundResource(rippleResId)
                isClickable = true
                isFocusable = true
            }

            val leftLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val expenseDot = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(24, 24).apply {
                    setMargins(0, 0, 32, 0)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(baseColor)
                }
            }

            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            }

            val tvName = TextView(context).apply {
                text = expense.name
                setTextColor(Color.DKGRAY)
                textSize = 16f
            }

            val tvDate = TextView(context).apply {
                text = expense.date.toString()
                setTextColor(Color.GRAY)
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = 12
                }
            }

            textCol.addView(tvName)
            textCol.addView(tvDate)

            leftLayout.addView(expenseDot)
            leftLayout.addView(textCol)

            val tvAmount = TextView(context).apply {
                text = String.format("- %.2f zł", expense.amount)
                setTextColor(baseColor)
                textSize = 16f
            }

            row.addView(leftLayout)
            row.addView(tvAmount)

            row.setOnClickListener {
                val intent = Intent(context, ExpenseDetailXMLActivity::class.java).apply {
                    putExtra("EXTRA_ID", expense.id)
                }
                context.startActivity(intent)
            }

            container.addView(row)
        }
    }

    private fun getIconRes(category: ExpenseCategory): Int = when (category.name) {
        "FOOD" -> R.drawable.baseline_shopping_cart_24
        "TRANSPORT" -> R.drawable.baseline_directions_car_24
        "ENTERTAINMENT" -> R.drawable.baseline_music_note_24
        "BILLS" -> R.drawable.baseline_receipt_long_24
        "CLOTHING" -> R.drawable.baseline_checkroom_24
        "HEALTH" -> R.drawable.baseline_medical_services_24
        else -> R.drawable.baseline_format_list_bulleted_24
    }

    override fun getItemCount() = categoryGroups.size
}