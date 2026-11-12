package com.nulldnx.carrito

import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.nulldnx.carrito.databinding.ActivityMainBinding
import com.nulldnx.carrito.databinding.DialogAddItemBinding
import com.nulldnx.carrito.databinding.DialogEditRateBinding
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var dbHelper: CartDbHelper
    private lateinit var rateRepository: RateRepository
    private lateinit var prefs: SharedPreferences

    private lateinit var adapter: CartAdapter
    private var allItems = mutableListOf<CartItem>()

    private var currentRateInfo = RateInfo(904.45, null, "---", false)
    private var isPendingTabSelected = true
    private var currentSearchQuery = ""

    private var isUpdatingBudget = false
    private var budgetUsd: Double = 0.0

    private var isCasheaExpanded = false
    private var casheaPercent = 40
    private var isUpdatingCasheaPercent = false

    private val df = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
    private val dfInput = DecimalFormat("0.##", DecimalFormatSymbols(Locale.US)).apply {
        isGroupingUsed = false
    }

    companion object {
        private const val PREFS_NAME = "carrito_prefs"
        private const val KEY_THEME = "pref_theme"
        private const val KEY_BUDGET_USD = "pref_budget_usd"
        private const val KEY_CASHEA_PERCENT = "pref_cashea_percent"
        private const val KEY_CASHEA_EXPANDED = "pref_cashea_expanded"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        applySavedTheme()

        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = CartDbHelper(this)
        rateRepository = RateRepository(this)

        budgetUsd = prefs.getFloat(KEY_BUDGET_USD, 0f).toDouble()
        casheaPercent = prefs.getInt(KEY_CASHEA_PERCENT, 40)
        isCasheaExpanded = prefs.getBoolean(KEY_CASHEA_EXPANDED, false)

        setupUI()
        setupListeners()
        loadData()
    }

    private fun applySavedTheme() {
        val themePref = prefs.getString(KEY_THEME, "system")
        when (themePref) {
            "dark" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            "light" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            else -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        }
    }

    private fun isCurrentlyDarkMode(): Boolean {
        val mode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mode == Configuration.UI_MODE_NIGHT_YES
    }

    private fun toggleTheme() {
        val isDark = isCurrentlyDarkMode()
        val newTheme = if (isDark) "light" else "dark"
        prefs.edit().putString(KEY_THEME, newTheme).apply()
        AppCompatDelegate.setDefaultNightMode(
            if (isDark) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
        )
    }

    private fun setupUI() {
        binding.btnThemeToggle.text = if (isCurrentlyDarkMode()) {
            getString(R.string.theme_light_action)
        } else {
            getString(R.string.theme_dark_action)
        }

        binding.btnCasheaToggle.text = getString(R.string.label_cashea_title)
        binding.layoutCashea.visibility = if (isCasheaExpanded) View.VISIBLE else View.GONE
        isUpdatingCasheaPercent = true
        binding.etCasheaPercent.setText(casheaPercent.toString())
        isUpdatingCasheaPercent = false
        highlightMatchingCasheaChip()

        binding.rvItems.layoutManager = object : LinearLayoutManager(this) {
            override fun canScrollVertically(): Boolean = false
        }
        binding.rvItems.isNestedScrollingEnabled = false
        adapter = CartAdapter(
            items = emptyList(),
            rate = currentRateInfo.activeRate,
            onToggleCart = { item -> handleToggleCart(item) },
            onEditItem = { item -> showAddOrEditDialog(item) },
            onQuantityChange = { item, newQty ->
                val updated = item.copy(quantity = newQty)
                dbHelper.updateItem(updated)
                loadData()
            },
            onDeleteItem = { item ->
                dbHelper.deleteItem(item.id)
                loadData()
            }
        )
        binding.rvItems.adapter = adapter
    }

    private fun setupListeners() {
        binding.btnThemeToggle.setOnClickListener { toggleTheme() }

        binding.btnRatePill.setOnClickListener { showEditRateDialog() }

        binding.btnRefreshRate.setOnClickListener { fetchRateFromNetwork() }

        // Tabs
        binding.tabPending.setOnClickListener {
            if (!isPendingTabSelected) {
                isPendingTabSelected = true
                updateTabVisuals()
                refreshList()
            }
        }

        binding.tabInCart.setOnClickListener {
            if (isPendingTabSelected) {
                isPendingTabSelected = false
                updateTabVisuals()
                refreshList()
            }
        }

        binding.btnAddProduct.setOnClickListener {
            showAddOrEditDialog(null)
        }

        // Search & Filter Listener
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                currentSearchQuery = s?.toString()?.trim() ?: ""
                binding.btnClearSearch.visibility = if (currentSearchQuery.isNotEmpty()) View.VISIBLE else View.GONE
                refreshList()
            }
        })

        binding.btnClearSearch.setOnClickListener {
            binding.etSearch.setText("")
            currentSearchQuery = ""
            binding.btnClearSearch.visibility = View.GONE
            refreshList()
        }

        // Budget Text Watchers
        binding.etBudgetUsd.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isUpdatingBudget) return
                val input = s?.toString()?.trim() ?: ""
                val usdVal = input.toDoubleOrNull() ?: 0.0
                budgetUsd = usdVal
                prefs.edit().putFloat(KEY_BUDGET_USD, budgetUsd.toFloat()).apply()

                isUpdatingBudget = true
                if (budgetUsd > 0.0 && currentRateInfo.activeRate > 0.0) {
                    val vesVal = budgetUsd * currentRateInfo.activeRate
                    binding.etBudgetVes.setText(dfInput.format(vesVal))
                } else {
                    binding.etBudgetVes.setText("")
                }
                isUpdatingBudget = false

                updateFinancialSummary()
            }
        })

        binding.etBudgetVes.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isUpdatingBudget) return
                val input = s?.toString()?.trim() ?: ""
                val vesVal = input.toDoubleOrNull() ?: 0.0

                isUpdatingBudget = true
                if (vesVal > 0.0 && currentRateInfo.activeRate > 0.0) {
                    budgetUsd = vesVal / currentRateInfo.activeRate
                    binding.etBudgetUsd.setText(dfInput.format(budgetUsd))
                } else {
                    budgetUsd = 0.0
                    binding.etBudgetUsd.setText("")
                }
                prefs.edit().putFloat(KEY_BUDGET_USD, budgetUsd.toFloat()).apply()
                isUpdatingBudget = false

                updateFinancialSummary()
            }
        })

        // Cashea Toggle
        binding.btnCasheaToggle.setOnClickListener {
            isCasheaExpanded = !isCasheaExpanded
            prefs.edit().putBoolean(KEY_CASHEA_EXPANDED, isCasheaExpanded).apply()
            binding.layoutCashea.visibility = if (isCasheaExpanded) View.VISIBLE else View.GONE
            updateFinancialSummary()
        }

        binding.btnLevel1.setOnClickListener { selectCasheaPercent(60) }
        binding.btnLevel2.setOnClickListener { selectCasheaPercent(50) }
        binding.btnLevel3.setOnClickListener { selectCasheaPercent(40) }
        binding.btnLevel4.setOnClickListener { selectCasheaPercent(40) }
        binding.btnLevel5.setOnClickListener { selectCasheaPercent(40) }
        binding.btnLevel6.setOnClickListener { selectCasheaPercent(40) }

        binding.etCasheaPercent.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isUpdatingCasheaPercent) return
                val input = s?.toString()?.trim() ?: ""
                val p = input.toIntOrNull() ?: 40
                casheaPercent = p.coerceIn(0, 100)
                prefs.edit().putInt(KEY_CASHEA_PERCENT, casheaPercent).apply()
                highlightMatchingCasheaChip()
                updateFinancialSummary()
            }
        })

        // Clear actions
        binding.btnClearCart.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Vaciar Carrito")
                .setMessage("¿Deseas devolver todos los productos al estado de pendientes?")
                .setPositiveButton("Sí, vaciar") { _, _ ->
                    dbHelper.clearCartOnly()
                    loadData()
                    Toast.makeText(this, "Carrito vaciado", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }

        binding.btnClearAll.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Borrar Todo")
                .setMessage("¿Deseas eliminar definitivamente todos los productos de la lista?")
                .setPositiveButton("Eliminar Todo") { _, _ ->
                    dbHelper.clearAll()
                    loadData()
                    Toast.makeText(this, "Lista eliminada", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }

    private fun selectCasheaPercent(percent: Int) {
        casheaPercent = percent
        prefs.edit().putInt(KEY_CASHEA_PERCENT, casheaPercent).apply()
        isUpdatingCasheaPercent = true
        binding.etCasheaPercent.setText(casheaPercent.toString())
        isUpdatingCasheaPercent = false
        highlightMatchingCasheaChip()
        updateFinancialSummary()
    }

    private fun highlightMatchingCasheaChip() {
        val selectedBg = ContextCompat.getDrawable(this, R.drawable.bg_chip_selected)
        val unselectedBg = ContextCompat.getDrawable(this, R.drawable.bg_chip)
        val selectedText = getColorFromAttr(R.attr.appBackgroundColor)
        val unselectedText = getColorFromAttr(R.attr.appTextPrimaryColor)

        fun updateBtn(btn: android.widget.TextView, p: Int) {
            val isSelected = casheaPercent == p
            btn.background = if (isSelected) selectedBg else unselectedBg
            btn.setTextColor(if (isSelected) selectedText else unselectedText)
        }

        updateBtn(binding.btnLevel1, 60)
        updateBtn(binding.btnLevel2, 50)
        updateBtn(binding.btnLevel3, 40)
        updateBtn(binding.btnLevel4, 40)
        updateBtn(binding.btnLevel5, 40)
        updateBtn(binding.btnLevel6, 40)
    }

    private fun loadData() {
        currentRateInfo = rateRepository.getRateInfo()
        updateRateDisplay()

        allItems.clear()
        allItems.addAll(dbHelper.getAllItems())

        if (budgetUsd > 0.0 && binding.etBudgetUsd.text.isNullOrEmpty()) {
            isUpdatingBudget = true
            binding.etBudgetUsd.setText(dfInput.format(budgetUsd))
            binding.etBudgetVes.setText(dfInput.format(budgetUsd * currentRateInfo.activeRate))
            isUpdatingBudget = false
        }

        updateTabVisuals()
        refreshList()
        updateFinancialSummary()
    }

    private fun fetchRateFromNetwork() {
        binding.btnRatePill.text = "Cargando..."
        lifecycleScope.launch {
            val result = rateRepository.fetchBcvRate()
            result.onSuccess { info ->
                currentRateInfo = info
                updateRateDisplay()
                loadData()
                Toast.makeText(this@MainActivity, "Tasa BCV actualizada", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                updateRateDisplay()
                Toast.makeText(this@MainActivity, "No se pudo actualizar: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateRateDisplay() {
        val rate = currentRateInfo.activeRate
        if (currentRateInfo.isCustom) {
            binding.btnRatePill.text = String.format(Locale.US, "Manual: %.2f Bs.", rate)
            binding.btnRatePill.setTextColor(getColorFromAttr(R.attr.appDangerColor))
        } else {
            binding.btnRatePill.text = String.format(Locale.US, "BCV: %.2f Bs.", rate)
            binding.btnRatePill.setTextColor(getColorFromAttr(R.attr.appTextPrimaryColor))
        }
    }

    private fun updateTabVisuals() {
        val pendingCount = allItems.count { !it.isInCart }
        val inCartCount = allItems.count { it.isInCart }

        binding.tabPending.text = "Pendientes ($pendingCount)"
        binding.tabInCart.text = "En Carrito ($inCartCount)"

        val selectedBg = ContextCompat.getDrawable(this, R.drawable.bg_chip_selected)
        val unselectedBg = ContextCompat.getDrawable(this, R.drawable.bg_chip)
        val selectedText = getColorFromAttr(R.attr.appBackgroundColor)
        val unselectedText = getColorFromAttr(R.attr.appTextPrimaryColor)

        if (isPendingTabSelected) {
            binding.tabPending.background = selectedBg
            binding.tabPending.setTextColor(selectedText)
            binding.tabInCart.background = unselectedBg
            binding.tabInCart.setTextColor(unselectedText)
        } else {
            binding.tabPending.background = unselectedBg
            binding.tabPending.setTextColor(unselectedText)
            binding.tabInCart.background = selectedBg
            binding.tabInCart.setTextColor(selectedText)
        }
    }

    private fun refreshList() {
        val rate = currentRateInfo.activeRate
        val baseFiltered = allItems.filter { it.isInCart == !isPendingTabSelected }
        val filtered = if (currentSearchQuery.isEmpty()) {
            baseFiltered
        } else {
            baseFiltered.filter { item ->
                FuzzySearch.matches(item.name, currentSearchQuery)
            }
        }
        adapter.updateData(filtered, rate)

        if (filtered.isEmpty()) {
            binding.tvEmptyState.visibility = View.VISIBLE
            binding.tvEmptyState.text = if (currentSearchQuery.isNotEmpty()) {
                "No se encontraron productos que coincidan con \"$currentSearchQuery\"."
            } else if (isPendingTabSelected) {
                "No hay productos pendientes.\nToca '+ Agregar Producto'."
            } else {
                "El carrito está vacío.\nVe a 'Pendientes' y marca lo que vayas agarrando."
            }
        } else {
            binding.tvEmptyState.visibility = View.GONE
        }
    }

    private fun updateFinancialSummary() {
        val rate = currentRateInfo.activeRate
        val inCartItems = allItems.filter { it.isInCart }

        var totalUsd = 0.0
        var totalVes = 0.0

        for (item in inCartItems) {
            totalUsd += item.getTotalUsd(rate)
            totalVes += item.getTotalVes(rate)
        }

        binding.tvTotalUsd.text = String.format(Locale.US, "$ %s", df.format(totalUsd))
        binding.tvTotalVes.text = String.format(Locale.US, "%s Bs.", df.format(totalVes))

        // Balance calculation
        if (budgetUsd > 0.0) {
            val availableUsd = budgetUsd - totalUsd
            val availableVes = availableUsd * rate

            if (availableUsd >= 0.0) {
                binding.tvBalance.text = String.format(
                    Locale.US,
                    "Disponible: $ %s (%s Bs.)",
                    df.format(availableUsd),
                    df.format(availableVes)
                )
                binding.tvBalance.setTextColor(getColorFromAttr(R.attr.appTextPrimaryColor))
                binding.cardSummary.background = ContextCompat.getDrawable(this, R.drawable.bg_card)
            } else {
                val exceededUsd = abs(availableUsd)
                val exceededVes = abs(availableVes)
                binding.tvBalance.text = String.format(
                    Locale.US,
                    "⚠️ Excedido por: $ %s (%s Bs.)",
                    df.format(exceededUsd),
                    df.format(exceededVes)
                )
                binding.tvBalance.setTextColor(getColorFromAttr(R.attr.appDangerColor))
                binding.cardSummary.background = ContextCompat.getDrawable(this, R.drawable.bg_danger_card)
            }
        } else {
            binding.tvBalance.text = "Sin límite de presupuesto fijado"
            binding.tvBalance.setTextColor(getColorFromAttr(R.attr.appTextSecondaryColor))
            binding.cardSummary.background = ContextCompat.getDrawable(this, R.drawable.bg_card)
        }

        // Cashea breakdown
        if (totalUsd > 0.0) {
            val initialUsd = totalUsd * (casheaPercent / 100.0)
            val initialVes = initialUsd * rate

            val remainingUsd = totalUsd - initialUsd
            val quotaUsd = remainingUsd / 3.0
            val quotaVes = quotaUsd * rate

            binding.tvCasheaInitial.text = String.format(
                Locale.US,
                "Inicial hoy (%d%%): $ %s (%s Bs.)",
                casheaPercent,
                df.format(initialUsd),
                df.format(initialVes)
            )
            binding.tvCasheaInstallments.text = String.format(
                Locale.US,
                "3 cuotas c/14d de: $ %s (%s Bs.)",
                df.format(quotaUsd),
                df.format(quotaVes)
            )
        } else {
            binding.tvCasheaInitial.text = "Inicial hoy ($casheaPercent%): $ 0.00 (0.00 Bs.)"
            binding.tvCasheaInstallments.text = "3 cuotas c/14d de: $ 0.00 (0.00 Bs.)"
        }
    }

    private fun handleToggleCart(item: CartItem) {
        if (!item.isInCart) {
            // Moving into cart
            if (item.unitPriceUsd <= 0.0 && item.unitPriceVes <= 0.0) {
                // Needs a price: open dialog
                showAddOrEditDialog(item)
            } else {
                val updated = item.copy(isInCart = true)
                dbHelper.updateItem(updated)
                binding.root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                loadData()
            }
        } else {
            // Moving back to pending
            val updated = item.copy(isInCart = false)
            dbHelper.updateItem(updated)
            loadData()
        }
    }

    private fun showAddOrEditDialog(itemToEdit: CartItem?) {
        val dialogBinding = DialogAddItemBinding.inflate(layoutInflater)
        val dialog = Dialog(this)
        dialog.setContentView(dialogBinding.root)
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.90).toInt(),
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        )

        var selectedCurrency = itemToEdit?.inputCurrency ?: "USD"
        var currentQty = itemToEdit?.quantity ?: 1

        dialogBinding.tvDialogTitle.text = if (itemToEdit == null) {
            getString(R.string.dialog_add_title)
        } else {
            getString(R.string.dialog_edit_title)
        }

        if (itemToEdit != null) {
            dialogBinding.etName.setText(itemToEdit.name)
            dialogBinding.tvDialogQty.text = currentQty.toString()
            dialogBinding.cbInCart.isChecked = itemToEdit.isInCart

            val currentPrice = if (selectedCurrency == "USD") itemToEdit.unitPriceUsd else itemToEdit.unitPriceVes
            if (currentPrice > 0.0) {
                dialogBinding.etPrice.setText(dfInput.format(currentPrice))
            }
        } else {
            dialogBinding.cbInCart.isChecked = !isPendingTabSelected
        }

        fun updateCurrencyUI() {
            val selectedBg = ContextCompat.getDrawable(this, R.drawable.bg_chip_selected)
            val unselectedBg = ContextCompat.getDrawable(this, R.drawable.bg_chip)
            val selectedText = getColorFromAttr(R.attr.appBackgroundColor)
            val unselectedText = getColorFromAttr(R.attr.appTextPrimaryColor)

            if (selectedCurrency == "USD") {
                dialogBinding.btnCurrencyUsd.background = selectedBg
                dialogBinding.btnCurrencyUsd.setTextColor(selectedText)
                dialogBinding.btnCurrencyVes.background = unselectedBg
                dialogBinding.btnCurrencyVes.setTextColor(unselectedText)
                dialogBinding.tvPriceLabel.text = "Precio unitario en USD ($):"
            } else {
                dialogBinding.btnCurrencyUsd.background = unselectedBg
                dialogBinding.btnCurrencyUsd.setTextColor(unselectedText)
                dialogBinding.btnCurrencyVes.background = selectedBg
                dialogBinding.btnCurrencyVes.setTextColor(selectedText)
                dialogBinding.tvPriceLabel.text = "Precio unitario en VES (Bs.):"
            }
        }

        updateCurrencyUI()

        dialogBinding.btnCurrencyUsd.setOnClickListener {
            selectedCurrency = "USD"
            updateCurrencyUI()
        }

        dialogBinding.btnCurrencyVes.setOnClickListener {
            selectedCurrency = "VES"
            updateCurrencyUI()
        }

        dialogBinding.btnDialogMinus.setOnClickListener {
            if (currentQty > 1) {
                currentQty--
                dialogBinding.tvDialogQty.text = currentQty.toString()
            }
        }

        dialogBinding.btnDialogPlus.setOnClickListener {
            currentQty++
            dialogBinding.tvDialogQty.text = currentQty.toString()
        }

        dialogBinding.btnDialogCancel.setOnClickListener { dialog.dismiss() }

        dialogBinding.btnDialogSave.setOnClickListener {
            val name = dialogBinding.etName.text.toString().trim()
            if (name.isEmpty()) {
                Toast.makeText(this, "Escribe el nombre del producto", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val priceInput = dialogBinding.etPrice.text.toString().toDoubleOrNull() ?: 0.0
            val inCart = dialogBinding.cbInCart.isChecked

            var priceUsd = 0.0
            var priceVes = 0.0

            if (selectedCurrency == "USD") {
                priceUsd = priceInput
            } else {
                priceVes = priceInput
            }

            if (itemToEdit == null) {
                val newItem = CartItem(
                    name = name,
                    quantity = currentQty,
                    unitPriceUsd = priceUsd,
                    unitPriceVes = priceVes,
                    isInCart = inCart,
                    inputCurrency = selectedCurrency
                )
                dbHelper.insertItem(newItem)
            } else {
                val updatedItem = itemToEdit.copy(
                    name = name,
                    quantity = currentQty,
                    unitPriceUsd = priceUsd,
                    unitPriceVes = priceVes,
                    isInCart = inCart,
                    inputCurrency = selectedCurrency
                )
                dbHelper.updateItem(updatedItem)
            }

            dialog.dismiss()
            loadData()
        }

        dialog.show()
    }

    private fun showEditRateDialog() {
        val dialogBinding = DialogEditRateBinding.inflate(layoutInflater)
        val dialog = Dialog(this)
        dialog.setContentView(dialogBinding.root)
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.90).toInt(),
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        )

        dialogBinding.tvCurrentBcv.text = String.format(
            Locale.US,
            "Tasa oficial BCV: %.2f Bs. (%s)",
            currentRateInfo.bcvRate,
            currentRateInfo.lastUpdated
        )

        if (currentRateInfo.customRate != null) {
            dialogBinding.etCustomRate.setText(dfInput.format(currentRateInfo.customRate!!))
        }

        dialogBinding.btnResetBcv.setOnClickListener {
            rateRepository.setCustomRate(null)
            dialog.dismiss()
            loadData()
            Toast.makeText(this, "Restablecido a Tasa BCV", Toast.LENGTH_SHORT).show()
        }

        dialogBinding.btnApplyRate.setOnClickListener {
            val custom = dialogBinding.etCustomRate.text.toString().toDoubleOrNull()
            if (custom != null && custom > 0.0) {
                rateRepository.setCustomRate(custom)
                dialog.dismiss()
                loadData()
                Toast.makeText(this, "Tasa manual aplicada", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Ingresa una tasa válida", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    private fun getColorFromAttr(attrResId: Int): Int {
        val typedValue = android.util.TypedValue()
        theme.resolveAttribute(attrResId, typedValue, true)
        return typedValue.data
    }
}
