package com.example.book.ui.admin

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.book.R
import com.example.book.data.AdminSalesReport
import com.example.book.data.AdminSalesReportBuilder
import com.example.book.data.BookAppRepository
import com.example.book.data.SalesGrouping
import com.example.book.data.SalesReportTarget
import com.example.book.data.local.SalesReportEntity
import com.example.book.databinding.ActivityAdminSalesStatisticsBinding
import com.example.book.ui.auth.LoginActivity
import com.example.book.ui.base.BaseActivity
import com.example.book.util.CartNotificationHelper
import com.example.book.util.SessionManager
import com.google.android.material.card.MaterialCardView
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

class AdminSalesStatisticsActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityAdminSalesStatisticsBinding
    private var grouping = SalesGrouping.BOOK
    private var targets: List<SalesReportTarget> = emptyList()
    private var selectedTarget: SalesReportTarget? = null
    private var currentReport: AdminSalesReport? = null
    private var startDate = 0L
    private var endDate = endOfDay(System.currentTimeMillis())
    private var savedReportIds = emptySet<String>()
    private var pendingPdfReport: AdminSalesReport? = null

    private val pdfCreator = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val report = pendingPdfReport
        pendingPdfReport = null
        if (uri != null && report != null) savePdf(uri, report)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sessionManager = SessionManager(this)
        if (!sessionManager.isLoggedIn() || !sessionManager.isAdminSession()) {
            startActivity(Intent(this, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            })
            finish()
            return
        }

        binding = ActivityAdminSalesStatisticsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbarSalesStatistics, bottomView = binding.salesStatisticsScroll)
        binding.toolbarSalesStatistics.setNavigationOnClickListener { finish() }
        binding.toggleSalesGrouping.check(R.id.btn_sales_group_book)
        binding.btnSalesStartDate.setOnClickListener { showDatePicker(isStartDate = true) }
        binding.btnSalesEndDate.setOnClickListener { showDatePicker(isStartDate = false) }
        binding.btnGenerateSalesReport.setOnClickListener { generateReport() }
        binding.btnSaveSalesReport.setOnClickListener { saveCurrentReport() }
        binding.btnDownloadSalesPdf.setOnClickListener { choosePdfLocation(currentReport) }
        binding.btnToggleSalesHistory.setOnClickListener { toggleHistory() }
        binding.toggleSalesGrouping.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                grouping = if (checkedId == R.id.btn_sales_group_category) {
                    SalesGrouping.CATEGORY
                } else {
                    SalesGrouping.BOOK
                }
                renderGroupingSelection()
                loadTargets()
            }
        }
        binding.actvSalesTarget.setOnItemClickListener { _, _, position, _ ->
            selectedTarget = targets.getOrNull(position)
            binding.tilSalesTarget.error = null
            binding.btnGenerateSalesReport.isEnabled = selectedTarget != null
            clearReport()
        }
        renderDateButtons()
        renderGroupingSelection()
        loadTargets()
        observeHistory()
    }

    private fun renderGroupingSelection() {
        val bookSelected = grouping == SalesGrouping.BOOK
        binding.btnSalesGroupBook.backgroundTintList =
            android.content.res.ColorStateList.valueOf(getColor(if (bookSelected) R.color.colorPrimary else R.color.colorSurface))
        binding.btnSalesGroupBook.setTextColor(getColor(if (bookSelected) R.color.colorWhite else R.color.colorPrimary))
        binding.btnSalesGroupCategory.backgroundTintList =
            android.content.res.ColorStateList.valueOf(getColor(if (bookSelected) R.color.colorSurface else R.color.colorPrimary))
        binding.btnSalesGroupCategory.setTextColor(getColor(if (bookSelected) R.color.colorPrimary else R.color.colorWhite))
    }

    private fun loadTargets() {
        selectedTarget = null
        targets = emptyList()
        binding.actvSalesTarget.setText("", false)
        binding.btnGenerateSalesReport.isEnabled = false
        clearReport()
        val requestedGrouping = grouping
        lifecycleScope.launch {
            val choices = try {
                withContext(Dispatchers.IO) {
                    BookAppRepository.getAdminSalesReportTargets(this@AdminSalesStatisticsActivity, requestedGrouping)
                }
            } catch (error: Exception) {
                Snackbar.make(
                    binding.root,
                    error.localizedMessage ?: getString(R.string.admin_action_failed),
                    Snackbar.LENGTH_LONG
                ).show()
                return@launch
            }
            if (grouping != requestedGrouping || isFinishing) return@launch
            targets = choices
            binding.actvSalesTarget.setAdapter(
                ArrayAdapter(
                    this@AdminSalesStatisticsActivity,
                    android.R.layout.simple_dropdown_item_1line,
                    choices.map { targetDisplayName(it.label, requestedGrouping) }
                )
            )
        }
    }

    private fun targetDisplayName(
        label: String,
        targetGrouping: SalesGrouping = grouping
    ): String {
        if (targetGrouping != SalesGrouping.CATEGORY) return label
        val categoryString = when (label.lowercase()) {
            "fiction" -> R.string.cat_fiction
            "science" -> R.string.cat_science
            "history" -> R.string.cat_history
            "art" -> R.string.cat_art
            "kids" -> R.string.cat_kids
            "romance" -> R.string.cat_romance
            "tech", "technology" -> R.string.cat_tech
            "uncategorized" -> R.string.admin_uncategorized
            else -> null
        }
        return categoryString?.let(::getString) ?: label
    }

    private fun showDatePicker(isStartDate: Boolean) {
        val current = when {
            isStartDate && startDate > 0L -> Calendar.getInstance().apply { timeInMillis = startDate }
            !isStartDate -> Calendar.getInstance().apply { timeInMillis = endDate }
            else -> Calendar.getInstance()
        }
        DatePickerDialog(
            this,
            { _, year, month, day ->
                val selected = Calendar.getInstance().apply {
                    set(year, month, day, if (isStartDate) 0 else 23, if (isStartDate) 0 else 59, if (isStartDate) 0 else 59)
                    set(Calendar.MILLISECOND, if (isStartDate) 0 else 999)
                }.timeInMillis
                if (isStartDate) startDate = selected else endDate = selected
                renderDateButtons()
                clearReport()
            },
            current.get(Calendar.YEAR),
            current.get(Calendar.MONTH),
            current.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun renderDateButtons() {
        val fromText = if (startDate == 0L) {
            getString(R.string.admin_sales_all_time)
        } else {
            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(startDate))
        }
        val toText = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(endDate))
        binding.btnSalesStartDate.text = getString(R.string.admin_sales_from, fromText)
        binding.btnSalesEndDate.text = getString(R.string.admin_sales_to, toText)
    }

    private fun generateReport() {
        val target = selectedTarget
        if (target == null) {
            binding.tilSalesTarget.error = getString(R.string.admin_sales_select_target)
            return
        }
        if (startDate > endDate) {
            Snackbar.make(binding.root, R.string.admin_sales_invalid_dates, Snackbar.LENGTH_LONG).show()
            return
        }
        val reportGrouping = grouping
        val reportStartDate = startDate
        val reportEndDate = endDate
        binding.btnGenerateSalesReport.isEnabled = false
        lifecycleScope.launch {
            try {
                val report = withContext(Dispatchers.IO) {
                    BookAppRepository.createAdminSalesReport(
                        context = this@AdminSalesStatisticsActivity,
                        grouping = reportGrouping,
                        target = target,
                        startDate = reportStartDate,
                        endDate = reportEndDate
                    )
                }
                renderReport(report)
            } catch (error: Exception) {
                Snackbar.make(
                    binding.root,
                    error.localizedMessage ?: getString(R.string.admin_action_failed),
                    Snackbar.LENGTH_LONG
                ).show()
            } finally {
                binding.btnGenerateSalesReport.isEnabled = selectedTarget != null
            }
        }
    }

    private fun renderReport(report: AdminSalesReport) {
        currentReport = report
        binding.cardSalesReport.visibility = View.VISIBLE
        binding.tvSalesReportTarget.text = getString(
            R.string.admin_sales_pdf_group,
            getString(if (report.grouping == SalesGrouping.BOOK) R.string.admin_sales_book else R.string.admin_sales_category),
            targetDisplayName(report.targetLabel, report.grouping)
        )
        binding.tvSalesReportDates.text = getString(
            R.string.admin_sales_pdf_period,
            dateRangeStartLabel(report.startDate),
            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(report.endDate))
        )
        binding.tvSalesReportTotal.text = getString(
            R.string.admin_sales_total,
            CartNotificationHelper.formatTnd(report.totalSales)
        )
        binding.tvSalesReportUnits.text = getString(R.string.admin_sales_units, report.totalUnits)
        binding.tvSalesReportOrders.text = getString(R.string.admin_sales_orders, report.orderCount)
        binding.btnSaveSalesReport.isEnabled = report.id !in savedReportIds
        binding.llSalesReportRows.removeAllViews()
        report.rows.forEach { row ->
            val label = if (row.key == AdminSalesReportBuilder.LEGACY_KEY) {
                getString(R.string.admin_sales_legacy_label)
            } else {
                targetDisplayName(row.label, report.grouping)
            }
            addReportRow(
                label = label,
                quantity = row.quantity,
                orderCount = row.orderCount,
                sales = row.sales,
                isLegacy = row.key == AdminSalesReportBuilder.LEGACY_KEY
            )
        }
        if (report.totalSales == 0.0 && report.rows.none { it.key == AdminSalesReportBuilder.LEGACY_KEY && it.sales > 0.0 }) {
            val empty = TextView(this).apply {
                text = getString(R.string.admin_sales_no_results)
                setTextColor(getColor(R.color.colorTextSecondary))
                setPadding(dp(8), dp(12), dp(8), dp(12))
            }
            binding.llSalesReportRows.addView(empty)
        }
    }

    private fun addReportRow(
        label: String,
        quantity: Int,
        orderCount: Int,
        sales: Double,
        isLegacy: Boolean
    ) {
        val row = MaterialCardView(this).apply {
            radius = dp(10).toFloat()
            cardElevation = 0f
            strokeWidth = dp(1)
            strokeColor = getColor(R.color.colorCardBorder)
            setCardBackgroundColor(getColor(R.color.colorSurface))
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
        val text = TextView(this).apply {
            this.text = if (isLegacy) {
                getString(
                    R.string.admin_sales_legacy_row_format,
                    label,
                    orderCount,
                    CartNotificationHelper.formatTnd(sales)
                )
            } else {
                getString(
                    R.string.admin_sales_row_format,
                    label,
                    quantity,
                    orderCount,
                    CartNotificationHelper.formatTnd(sales)
                )
            }
            setTextColor(getColor(R.color.colorTextPrimary))
            textSize = 13f
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        row.addView(text)
        binding.llSalesReportRows.addView(row)
    }

    private fun saveCurrentReport() {
        val report = currentReport ?: return
        binding.btnSaveSalesReport.isEnabled = false
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    BookAppRepository.saveAdminSalesReport(this@AdminSalesStatisticsActivity, report)
                }
                savedReportIds += report.id
                binding.btnSaveSalesReport.isEnabled = false
                Snackbar.make(binding.root, R.string.admin_sales_saved, Snackbar.LENGTH_SHORT).show()
            } catch (error: Exception) {
                binding.btnSaveSalesReport.isEnabled = true
                Snackbar.make(
                    binding.root,
                    error.localizedMessage ?: getString(R.string.admin_action_failed),
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun observeHistory() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                BookAppRepository.observeAdminSalesReportHistory(this@AdminSalesStatisticsActivity)
                    .collect(::renderHistory)
            }
        }
    }

    private fun renderHistory(history: List<SalesReportEntity>) {
        savedReportIds = history.map { it.id }.toSet()
        currentReport?.let { binding.btnSaveSalesReport.isEnabled = it.id !in savedReportIds }
        binding.llSalesHistory.removeAllViews()
        if (history.isEmpty()) {
            val empty = TextView(this).apply {
                text = getString(R.string.admin_sales_empty_history)
                setTextColor(getColor(R.color.colorTextSecondary))
                setPadding(dp(4), dp(10), dp(4), dp(10))
            }
            binding.llSalesHistory.addView(empty)
            return
        }
        history.forEach { item ->
            val card = MaterialCardView(this).apply {
                radius = dp(12).toFloat()
                cardElevation = dp(1).toFloat()
                strokeWidth = dp(1)
                strokeColor = getColor(R.color.colorCardBorder)
                setCardBackgroundColor(getColor(R.color.colorSurface))
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
                setOnClickListener { openHistoryReport(item.id) }
            }
            val content = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(8))
            }
            val groupLabel = getString(
                if (item.grouping == SalesGrouping.BOOK.key) R.string.admin_sales_book else R.string.admin_sales_category
            )
            val dateRange = "${dateRangeStartLabel(item.startDate)} – ${
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.endDate))
            }"
            val historyText = TextView(this).apply {
                text = getString(
                    R.string.admin_sales_history_item,
                    groupLabel,
                    targetDisplayName(item.targetLabel, SalesGrouping.fromKey(item.grouping)),
                    dateRange,
                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.createdAt)),
                    CartNotificationHelper.formatTnd(item.totalSales),
                    item.totalUnits,
                    item.orderCount
                )
                setTextColor(getColor(R.color.colorTextPrimary))
                textSize = 13f
            }
            content.addView(historyText)
            val actionRow = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.END
            }
            val openButton = com.google.android.material.button.MaterialButton(this).apply {
                text = getString(R.string.admin_sales_view_report)
                setOnClickListener { openHistoryReport(item.id) }
            }
            val pdfButton = com.google.android.material.button.MaterialButton(this).apply {
                text = getString(R.string.admin_sales_download_pdf)
                setOnClickListener {
                    lifecycleScope.launch {
                        val report = withContext(Dispatchers.IO) {
                            BookAppRepository.getAdminSalesReport(this@AdminSalesStatisticsActivity, item.id)
                        }
                        if (report == null) {
                            Snackbar.make(binding.root, R.string.admin_action_failed, Snackbar.LENGTH_LONG).show()
                        } else {
                            choosePdfLocation(report)
                        }
                    }
                }
            }
            actionRow.addView(openButton)
            actionRow.addView(pdfButton)
            content.addView(actionRow)
            card.addView(content)
            binding.llSalesHistory.addView(card)
        }
    }

    private fun openHistoryReport(reportId: String) {
        lifecycleScope.launch {
            val report = withContext(Dispatchers.IO) {
                BookAppRepository.getAdminSalesReport(this@AdminSalesStatisticsActivity, reportId)
            }
            if (report != null) {
                renderReport(report)
                binding.cardSalesReport.requestFocus()
            } else {
                Snackbar.make(binding.root, R.string.admin_action_failed, Snackbar.LENGTH_LONG).show()
            }
        }
    }

    private fun toggleHistory() {
        val isShowing = binding.llSalesHistory.visibility == View.VISIBLE
        binding.llSalesHistory.visibility = if (isShowing) View.GONE else View.VISIBLE
        binding.btnToggleSalesHistory.setText(
            if (isShowing) R.string.admin_sales_show_history else R.string.admin_sales_hide_history
        )
    }

    private fun clearReport() {
        currentReport = null
        binding.cardSalesReport.visibility = View.GONE
    }

    private fun choosePdfLocation(report: AdminSalesReport?) {
        if (report == null) return
        pendingPdfReport = report
        pdfCreator.launch(getString(R.string.admin_sales_pdf_filename))
    }

    private fun savePdf(uri: Uri, report: AdminSalesReport) {
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val output = contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Could not open the selected document.")
                    output.use { stream ->
                        val document = createPdfDocument(report)
                        try {
                            document.writeTo(stream)
                        } finally {
                            document.close()
                        }
                    }
                }
                Snackbar.make(binding.root, R.string.admin_sales_pdf_saved, Snackbar.LENGTH_SHORT).show()
            } catch (error: Exception) {
                Snackbar.make(
                    binding.root,
                    error.localizedMessage ?: getString(R.string.admin_sales_pdf_failed),
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun createPdfDocument(report: AdminSalesReport): PdfDocument {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 42f
        val paint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(26, 29, 41)
            textSize = 11f
        }
        var pageNumber = 0
        var page: PdfDocument.Page? = null
        var canvas: android.graphics.Canvas? = null
        var y = 0f

        fun startPage() {
            pageNumber++
            page = document.startPage(
                PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            )
            canvas = page!!.canvas
            y = margin
            if (pageNumber == 1) {
                paint.textSize = 19f
                paint.isFakeBoldText = true
                canvas!!.drawText(getString(R.string.admin_sales_pdf_title), margin, y, paint)
                y += 28f
                paint.textSize = 12f
                canvas!!.drawText(
                    getString(
                        R.string.admin_sales_pdf_group,
                        getString(if (report.grouping == SalesGrouping.BOOK) R.string.admin_sales_book else R.string.admin_sales_category),
                        targetDisplayName(report.targetLabel, report.grouping)
                    ),
                    margin,
                    y,
                    paint
                )
                y += 20f
                canvas!!.drawText(
                    getString(
                        R.string.admin_sales_pdf_period,
                        dateRangeStartLabel(report.startDate),
                        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(report.endDate))
                    ),
                    margin,
                    y,
                    paint
                )
                y += 28f
                canvas!!.drawText(
                    getString(R.string.admin_sales_pdf_total, CartNotificationHelper.formatTnd(report.totalSales)),
                    margin,
                    y,
                    paint
                )
                y += 18f
                canvas!!.drawText(getString(R.string.admin_sales_pdf_units, report.totalUnits), margin, y, paint)
                y += 18f
                canvas!!.drawText(getString(R.string.admin_sales_pdf_orders, report.orderCount), margin, y, paint)
                y += 18f
                paint.textSize = 9f
                canvas!!.drawText(
                    android.text.TextUtils.ellipsize(
                        getString(R.string.admin_sales_pdf_scope_note),
                        paint,
                        pageWidth - margin * 2,
                        android.text.TextUtils.TruncateAt.END
                    ).toString(),
                    margin,
                    y,
                    paint
                )
                paint.textSize = 12f
                y += 24f
                paint.isFakeBoldText = true
                canvas!!.drawText(getString(R.string.admin_sales_details), margin, y, paint)
                paint.isFakeBoldText = false
                y += 20f
            }
        }

        startPage()
        report.rows.forEach { row ->
            if (y > pageHeight - margin) {
                document.finishPage(page!!)
                startPage()
            }
            val label = if (row.key == AdminSalesReportBuilder.LEGACY_KEY) {
                getString(R.string.admin_sales_legacy_label)
            } else {
                targetDisplayName(row.label, report.grouping)
            }
            val rowText = if (row.key == AdminSalesReportBuilder.LEGACY_KEY) {
                getString(
                    R.string.admin_sales_legacy_row_format,
                    label,
                    row.orderCount,
                    CartNotificationHelper.formatTnd(row.sales)
                )
            } else {
                getString(
                    R.string.admin_sales_pdf_row,
                    label,
                    row.quantity,
                    row.orderCount,
                    CartNotificationHelper.formatTnd(row.sales)
                )
            }
            val clippedRow = android.text.TextUtils.ellipsize(
                rowText,
                paint,
                pageWidth - margin * 2,
                android.text.TextUtils.TruncateAt.END
            ).toString()
            canvas!!.drawText(clippedRow, margin, y, paint)
            y += 22f
        }
        document.finishPage(page!!)
        return document
    }

    private fun dateRangeStartLabel(value: Long): String =
        if (value == 0L) getString(R.string.admin_sales_all_time)
        else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(value))

    private fun endOfDay(time: Long): Long =
        Calendar.getInstance().apply {
            timeInMillis = time
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

}
