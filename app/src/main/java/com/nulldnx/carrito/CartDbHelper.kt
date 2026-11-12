package com.nulldnx.carrito

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class CartDbHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "carrito.db"
        private const val DATABASE_VERSION = 1

        const val TABLE_ITEMS = "cart_items"
        const val COL_ID = "id"
        const val COL_NAME = "name"
        const val COL_QUANTITY = "quantity"
        const val COL_PRICE_USD = "price_usd"
        const val COL_PRICE_VES = "price_ves"
        const val COL_IS_IN_CART = "is_in_cart"
        const val COL_INPUT_CURRENCY = "input_currency"
    }

    override fun onCreate(db: SQLiteDatabase) {
        val createQuery = """
            CREATE TABLE $TABLE_ITEMS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_NAME TEXT NOT NULL,
                $COL_QUANTITY INTEGER NOT NULL DEFAULT 1,
                $COL_PRICE_USD REAL NOT NULL DEFAULT 0.0,
                $COL_PRICE_VES REAL NOT NULL DEFAULT 0.0,
                $COL_IS_IN_CART INTEGER NOT NULL DEFAULT 0,
                $COL_INPUT_CURRENCY TEXT NOT NULL DEFAULT 'USD'
            )
        """.trimIndent()
        db.execSQL(createQuery)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_ITEMS")
        onCreate(db)
    }

    fun getAllItems(): List<CartItem> {
        val list = mutableListOf<CartItem>()
        val db = readableDatabase
        val cursor = db.query(TABLE_ITEMS, null, null, null, null, null, "$COL_ID ASC")
        cursor.use {
            if (it.moveToFirst()) {
                do {
                    val id = it.getLong(it.getColumnIndexOrThrow(COL_ID))
                    val name = it.getString(it.getColumnIndexOrThrow(COL_NAME))
                    val qty = it.getInt(it.getColumnIndexOrThrow(COL_QUANTITY))
                    val priceUsd = it.getDouble(it.getColumnIndexOrThrow(COL_PRICE_USD))
                    val priceVes = it.getDouble(it.getColumnIndexOrThrow(COL_PRICE_VES))
                    val inCart = it.getInt(it.getColumnIndexOrThrow(COL_IS_IN_CART)) == 1
                    val curr = it.getString(it.getColumnIndexOrThrow(COL_INPUT_CURRENCY))

                    list.add(CartItem(id, name, qty, priceUsd, priceVes, inCart, curr))
                } while (it.moveToNext())
            }
        }
        return list
    }

    fun insertItem(item: CartItem): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_NAME, item.name)
            put(COL_QUANTITY, item.quantity)
            put(COL_PRICE_USD, item.unitPriceUsd)
            put(COL_PRICE_VES, item.unitPriceVes)
            put(COL_IS_IN_CART, if (item.isInCart) 1 else 0)
            put(COL_INPUT_CURRENCY, item.inputCurrency)
        }
        return db.insert(TABLE_ITEMS, null, values)
    }

    fun updateItem(item: CartItem): Int {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_NAME, item.name)
            put(COL_QUANTITY, item.quantity)
            put(COL_PRICE_USD, item.unitPriceUsd)
            put(COL_PRICE_VES, item.unitPriceVes)
            put(COL_IS_IN_CART, if (item.isInCart) 1 else 0)
            put(COL_INPUT_CURRENCY, item.inputCurrency)
        }
        return db.update(TABLE_ITEMS, values, "$COL_ID = ?", arrayOf(item.id.toString()))
    }

    fun deleteItem(id: Long): Int {
        val db = writableDatabase
        return db.delete(TABLE_ITEMS, "$COL_ID = ?", arrayOf(id.toString()))
    }

    fun clearCartOnly() {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_IS_IN_CART, 0)
        }
        db.update(TABLE_ITEMS, values, null, null)
    }

    fun clearAll() {
        val db = writableDatabase
        db.delete(TABLE_ITEMS, null, null)
    }
}
