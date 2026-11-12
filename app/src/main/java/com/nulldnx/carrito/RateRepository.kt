package com.nulldnx.carrito

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RateInfo(
    val bcvRate: Double,
    val customRate: Double?,
    val lastUpdated: String,
    val isCustom: Boolean
) {
    val activeRate: Double
        get() = if (isCustom && (customRate ?: 0.0) > 0.0) customRate!! else bcvRate
}

class RateRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("carrito_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_BCV_RATE = "key_bcv_rate"
        private const val KEY_CUSTOM_RATE = "key_custom_rate"
        private const val KEY_TIMESTAMP = "key_timestamp"
        private const val URL_DOLARES = "https://ve.dolarapi.com/v1/dolares"
        private const val TIMEOUT_MS = 5000
    }

    fun getRateInfo(): RateInfo {
        val bcv = prefs.getFloat(KEY_BCV_RATE, 0f).toDouble()
        val custom = if (prefs.contains(KEY_CUSTOM_RATE)) {
            val v = prefs.getFloat(KEY_CUSTOM_RATE, 0f).toDouble()
            if (v > 0.0) v else null
        } else {
            null
        }
        val timestamp = prefs.getString(KEY_TIMESTAMP, "---") ?: "---"

        return RateInfo(
            bcvRate = if (bcv > 0.0) bcv else 904.45,
            customRate = custom,
            lastUpdated = timestamp,
            isCustom = custom != null
        )
    }

    fun setCustomRate(rate: Double?) {
        val editor = prefs.edit()
        if (rate != null && rate > 0.0) {
            editor.putFloat(KEY_CUSTOM_RATE, rate.toFloat())
        } else {
            editor.remove(KEY_CUSTOM_RATE)
        }
        editor.apply()
    }

    suspend fun fetchBcvRate(): Result<RateInfo> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(URL_DOLARES)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "CarritoAndroid/1.0")
            }

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext Result.failure(Exception("HTTP ${connection.responseCode}"))
            }

            val response = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
            val jsonArray = JSONArray(response)
            var bcv = 0.0

            for (i in 0 until jsonArray.length()) {
                val item = jsonArray.getJSONObject(i)
                val fuente = item.optString("fuente").lowercase(Locale.ROOT)
                if (fuente == "oficial") {
                    bcv = item.optDouble("promedio", 0.0)
                    break
                }
            }

            if (bcv <= 0.0) {
                return@withContext Result.failure(Exception("Tasa BCV no encontrada"))
            }

            val now = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.getDefault()).format(Date())

            prefs.edit()
                .putFloat(KEY_BCV_RATE, bcv.toFloat())
                .putString(KEY_TIMESTAMP, now)
                .apply()

            Result.success(getRateInfo())
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }
}
