package com.nulldnx.carrito

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.nulldnx.carrito.databinding.ItemCartBinding
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

class CartAdapter(
    private var items: List<CartItem>,
    private var rate: Double,
    private val onToggleCart: (CartItem) -> Unit,
    private val onEditItem: (CartItem) -> Unit,
    private val onQuantityChange: (CartItem, Int) -> Unit,
    private val onDeleteItem: (CartItem) -> Unit
) : RecyclerView.Adapter<CartAdapter.ViewHolder>() {

    private val df = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))

    inner class ViewHolder(val binding: ItemCartBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemCartBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val b = holder.binding

        b.tvItemName.text = item.name
        b.tvQuantity.text = item.quantity.toString()

        val totalUsd = item.getTotalUsd(rate)
        val totalVes = item.getTotalVes(rate)

        if (item.isInCart) {
            b.btnToggleCart.text = "✓"
            b.tvItemPrice.text = String.format(Locale.US, "$ %s (%s Bs.)", df.format(totalUsd), df.format(totalVes))
        } else {
            b.btnToggleCart.text = "○"
            if (totalUsd > 0.0 || totalVes > 0.0) {
                b.tvItemPrice.text = String.format(Locale.US, "Est. $ %s (%s Bs.)", df.format(totalUsd), df.format(totalVes))
            } else {
                b.tvItemPrice.text = "Pendiente (Toca para agregar precio)"
            }
        }

        b.btnToggleCart.setOnClickListener { onToggleCart(item) }
        b.containerInfo.setOnClickListener { onEditItem(item) }

        b.btnMinus.setOnClickListener {
            if (item.quantity > 1) {
                onQuantityChange(item, item.quantity - 1)
            }
        }

        b.btnPlus.setOnClickListener {
            onQuantityChange(item, item.quantity + 1)
        }

        b.btnDelete.setOnClickListener { onDeleteItem(item) }
    }

    override fun getItemCount(): Int = items.size

    fun updateData(newItems: List<CartItem>, newRate: Double) {
        this.items = newItems
        this.rate = newRate
        notifyDataSetChanged()
    }
}
