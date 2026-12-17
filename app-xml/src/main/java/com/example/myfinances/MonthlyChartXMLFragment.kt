package com.example.myfinances

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

class MonthlyChartFragment : Fragment() {

    private lateinit var chartView: MonthsChartView
    private lateinit var tvToggleBar: TextView
    private lateinit var tvToggleLine: TextView
    private lateinit var tvTotalAmount: TextView
    private lateinit var tvAverageAmount: TextView
    private var isBarChart = true
    private var firstDrawTrace: ScreenTrace.Handle? = null
    private var visibleTrace: ScreenTrace.Handle? = null

    private val plLocale = Locale.forLanguageTag("pl-PL")

    private val dataListener: (List<Expense>) -> Unit = { expenses ->
        processExpensesForChart(expenses)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        firstDrawTrace = ScreenTrace.beginFirstDraw("MonthlyChart")
        val view = inflater.inflate(R.layout.fragment_monthly_chart, container, false)

        chartView = view.findViewById(R.id.chartView)
        tvToggleBar = view.findViewById(R.id.tvToggleBar)
        tvToggleLine = view.findViewById(R.id.tvToggleLine)
        tvTotalAmount = view.findViewById(R.id.tvTotalAmount)
        tvAverageAmount = view.findViewById(R.id.tvAverageAmount)

        setupToggle()

        (activity as? MainXmlActivity)?.addDataListener(dataListener)

        chartView.setOnMonthClickListener { selectedMonth ->
            val intent = Intent(requireContext(), ExpandableCategoriesXmlActivity::class.java).apply {
                putExtra("SELECTED_MONTH", selectedMonth.toString())
            }
            startActivity(intent)
        }

        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        visibleTrace = ScreenTrace.beginVisible("MonthlyChart")
        firstDrawTrace?.let { ScreenTrace.endOnFirstFrameCommit(view, it) }
    }

    private fun setupToggle() {
        tvToggleBar.setOnClickListener {
            if (!isBarChart) {
                isBarChart = true
                tvToggleBar.setBackgroundResource(R.drawable.toggle_selected)
                tvToggleBar.setTextColor(Color.WHITE)
                tvToggleLine.setBackgroundColor(Color.TRANSPARENT)
                tvToggleLine.setTextColor(Color.parseColor("#555555"))
                chartView.setChartType(true)
            }
        }

        tvToggleLine.setOnClickListener {
            if (isBarChart) {
                isBarChart = false
                tvToggleLine.setBackgroundResource(R.drawable.toggle_selected)
                tvToggleLine.setTextColor(Color.WHITE)
                tvToggleBar.setBackgroundColor(Color.TRANSPARENT)
                tvToggleBar.setTextColor(Color.parseColor("#555555"))
                chartView.setChartType(false)
            }
        }
    }

    private fun processExpensesForChart(expensesList: List<Expense>) {
        val currentMonth = YearMonth.now()
        val last6Months = (5 downTo 0).map { currentMonth.minusMonths(it.toLong()) }
        val formatter = DateTimeFormatter.ofPattern("MM/yy")

        val chartData = last6Months.map { month ->
            val total = expensesList.filter { YearMonth.from(it.date) == month }
                .sumOf { it.amount.toDouble() }.toFloat()
            Pair(month.format(formatter), total)
        }

        val totalSum = chartData.sumOf { it.second.toDouble() }
        val averageSum = if (chartData.isNotEmpty()) totalSum / chartData.size else 0.0

        tvTotalAmount.text = String.format(plLocale, "%.2f zł", totalSum)
        tvAverageAmount.text = String.format(plLocale, "%.2f zł", averageSum)

        val rawMonths = last6Months.toList()
        chartView.setData(chartData, rawMonths)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        firstDrawTrace?.end()
        firstDrawTrace = null
        visibleTrace?.end()
        visibleTrace = null
        (activity as? MainXmlActivity)?.removeDataListener(dataListener)
    }
}