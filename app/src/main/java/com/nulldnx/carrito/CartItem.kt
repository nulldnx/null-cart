package com.nulldnx.carrito

data class CartItem(
    val id: Long = 0,
    val name: String,
    val quantity: Int = 1,
    val unitPriceUsd: Double = 0.0,
    val unitPriceVes: Double = 0.0,
    val isInCart: Boolean = false,
    val inputCurrency: String = "USD" // "USD" or "VES"
) {
    fun getTotalUsd(rate: Double): Double {
        return if (unitPriceUsd > 0.0) {
            unitPriceUsd * quantity
        } else if (unitPriceVes > 0.0 && rate > 0.0) {
            (unitPriceVes / rate) * quantity
        } else {
            0.0
        }
    }

    fun getTotalVes(rate: Double): Double {
        return if (unitPriceVes > 0.0) {
            unitPriceVes * quantity
        } else if (unitPriceUsd > 0.0 && rate > 0.0) {
            (unitPriceUsd * rate) * quantity
        } else {
            0.0
        }
    }
}
