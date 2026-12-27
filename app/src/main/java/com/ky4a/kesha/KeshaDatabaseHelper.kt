package com.ky4a.kesha

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class ProductItem(val id: Long, val name: String, val price: Double, val qty: Int)
data class CustomerItem(val id: Long, val name: String, val phone: String)
data class InvoiceSummary(val id: Long, val customerName: String, val total: Double, val createdAt: String)

class KeshaDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "kesha_pos.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE products (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                price REAL NOT NULL DEFAULT 0,
                qty INTEGER NOT NULL DEFAULT 0
            )
        """)
        db.execSQL("""
            CREATE TABLE customers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                phone TEXT DEFAULT ''
            )
        """)
        db.execSQL("""
            CREATE TABLE invoices (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                customer_name TEXT NOT NULL,
                total REAL NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL
            )
        """)
        db.execSQL("""
            CREATE TABLE invoice_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                invoice_id INTEGER NOT NULL,
                product_name TEXT NOT NULL,
                qty INTEGER NOT NULL,
                price REAL NOT NULL
            )
        """)
        db.execSQL("""
            CREATE TABLE license_state (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                install_date TEXT NOT NULL,
                expiry_date TEXT,
                device_id TEXT NOT NULL,
                signature TEXT
            )
        """)

        val sampleProducts = listOf(
            Triple("قهوة تركي 250 جم", 95.0, 20),
            Triple("شاي أسود 500 جم", 80.0, 15),
            Triple("سكر أبيض 1 كجم", 38.0, 30)
        )
        sampleProducts.forEach { (n, p, q) ->
            db.insert("products", null, ContentValues().apply {
                put("name", n); put("price", p); put("qty", q)
            })
        }
        db.insert("customers", null, ContentValues().apply {
            put("name", "عميل نقدي"); put("phone", "")
        })
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS invoice_items")
        db.execSQL("DROP TABLE IF EXISTS invoices")
        db.execSQL("DROP TABLE IF EXISTS customers")
        db.execSQL("DROP TABLE IF EXISTS products")
        db.execSQL("DROP TABLE IF EXISTS license_state")
        onCreate(db)
    }

    fun addProduct(name: String, price: Double, qty: Int): Long {
        return writableDatabase.insert("products", null, ContentValues().apply {
            put("name", name); put("price", price); put("qty", qty)
        })
    }

    fun getProducts(): List<ProductItem> {
        val list = mutableListOf<ProductItem>()
        readableDatabase.rawQuery("SELECT id, name, price, qty FROM products ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) {
                list.add(ProductItem(c.getLong(0), c.getString(1), c.getDouble(2), c.getInt(3)))
            }
        }
        return list
    }

    fun addCustomer(name: String, phone: String): Long {
        return writableDatabase.insert("customers", null, ContentValues().apply {
            put("name", name); put("phone", phone)
        })
    }

    fun getCustomers(): List<CustomerItem> {
        val list = mutableListOf<CustomerItem>()
        readableDatabase.rawQuery("SELECT id, name, phone FROM customers ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) {
                list.add(CustomerItem(c.getLong(0), c.getString(1), c.getString(2)))
            }
        }
        return list
    }

    fun createInvoice(customerName: String, items: List<Pair<ProductItem, Int>>, dateStr: String): Long {
        val db = writableDatabase
        val total = items.sumOf { (p, q) -> p.price * q }
        db.beginTransaction()
        try {
            val invId = db.insert("invoices", null, ContentValues().apply {
                put("customer_name", customerName)
                put("total", total)
                put("created_at", dateStr)
            })
            items.forEach { (prod, q) ->
                db.insert("invoice_items", null, ContentValues().apply {
                    put("invoice_id", invId)
                    put("product_name", prod.name)
                    put("qty", q)
                    put("price", prod.price)
                })
                val newQty = (prod.qty - q).coerceAtLeast(0)
                db.update("products", ContentValues().apply { put("qty", newQty) }, "id = ?", arrayOf(prod.id.toString()))
            }
            db.setTransactionSuccessful()
            return invId
        } finally {
            db.endTransaction()
        }
    }

    fun getInvoices(): List<InvoiceSummary> {
        val list = mutableListOf<InvoiceSummary>()
        readableDatabase.rawQuery("SELECT id, customer_name, total, created_at FROM invoices ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) {
                list.add(InvoiceSummary(c.getLong(0), c.getString(1), c.getDouble(2), c.getString(3)))
            }
        }
        return list
    }

    fun getCounts(): Pair<Int, Int> {
        val invCount = readableDatabase.rawQuery("SELECT COUNT(*) FROM invoices", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        val prodCount = readableDatabase.rawQuery("SELECT COUNT(*) FROM products", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        return invCount to prodCount
    }
}
