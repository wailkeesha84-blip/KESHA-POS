package com.ky4a.kesha

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class ProductItem(
    val id: Long,
    val name: String,
    val barcode: String,
    val costPrice: Double,
    val price: Double,
    val qty: Int,
    val minQty: Int
)

data class CustomerItem(
    val id: Long,
    val name: String,
    val phone: String,
    val balance: Double
)

data class InvoiceSummary(
    val id: Long,
    val customerName: String,
    val subtotal: Double,
    val discount: Double,
    val total: Double,
    val paid: Double,
    val createdAt: String
)

data class InvoiceLineItem(
    val productName: String,
    val qty: Int,
    val unitPrice: Double,
    val lineTotal: Double
)

class KeshaDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "kesha_pos.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE products (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                barcode TEXT DEFAULT '',
                cost_price REAL DEFAULT 0,
                price REAL NOT NULL,
                qty INTEGER NOT NULL DEFAULT 0,
                min_qty INTEGER NOT NULL DEFAULT 3
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE customers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                phone TEXT DEFAULT '',
                balance REAL NOT NULL DEFAULT 0
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE invoices (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                customer_name TEXT NOT NULL,
                subtotal REAL NOT NULL DEFAULT 0,
                discount REAL NOT NULL DEFAULT 0,
                total REAL NOT NULL,
                paid REAL NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE invoice_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                invoice_id INTEGER NOT NULL,
                product_name TEXT NOT NULL,
                qty INTEGER NOT NULL,
                unit_price REAL NOT NULL
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE license_state (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                license_key TEXT,
                device_id TEXT,
                activated_at TEXT,
                status TEXT DEFAULT 'TRIAL'
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE products ADD COLUMN barcode TEXT DEFAULT ''")
            db.execSQL("ALTER TABLE products ADD COLUMN cost_price REAL DEFAULT 0")
            db.execSQL("ALTER TABLE products ADD COLUMN min_qty INTEGER NOT NULL DEFAULT 3")
            db.execSQL("ALTER TABLE customers ADD COLUMN balance REAL NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE invoices ADD COLUMN subtotal REAL NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE invoices ADD COLUMN discount REAL NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE invoices ADD COLUMN paid REAL NOT NULL DEFAULT 0")
            db.execSQL("UPDATE invoices SET subtotal = total, paid = total WHERE subtotal = 0")
        }
    }

    fun addProduct(name: String, barcode: String, costPrice: Double, price: Double, qty: Int, minQty: Int): Long {
        val cv = ContentValues().apply {
            put("name", name.trim())
            put("barcode", barcode.trim())
            put("cost_price", costPrice)
            put("price", price)
            put("qty", qty)
            put("min_qty", minQty)
        }
        return writableDatabase.insert("products", null, cv)
    }

    fun updateProduct(id: Long, name: String, barcode: String, costPrice: Double, price: Double, qty: Int, minQty: Int) {
        val cv = ContentValues().apply {
            put("name", name.trim())
            put("barcode", barcode.trim())
            put("cost_price", costPrice)
            put("price", price)
            put("qty", qty)
            put("min_qty", minQty)
        }
        writableDatabase.update("products", cv, "id = ?", arrayOf(id.toString()))
    }

    fun deleteProduct(id: Long) {
        writableDatabase.delete("products", "id = ?", arrayOf(id.toString()))
    }

    fun getProducts(): List<ProductItem> {
        val list = mutableListOf<ProductItem>()
        readableDatabase.rawQuery(
            "SELECT id, name, barcode, cost_price, price, qty, min_qty FROM products ORDER BY name ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ProductItem(
                        id = c.getLong(0),
                        name = c.getString(1),
                        barcode = c.getString(2) ?: "",
                        costPrice = c.getDouble(3),
                        price = c.getDouble(4),
                        qty = c.getInt(5),
                        minQty = c.getInt(6)
                    )
                )
            }
        }
        return list
    }

    fun addCustomer(name: String, phone: String): Long {
        val cv = ContentValues().apply {
            put("name", name.trim())
            put("phone", phone.trim())
            put("balance", 0.0)
        }
        return writableDatabase.insert("customers", null, cv)
    }

    fun deleteCustomer(id: Long) {
        writableDatabase.delete("customers", "id = ?", arrayOf(id.toString()))
    }

    fun getCustomers(): List<CustomerItem> {
        val list = mutableListOf<CustomerItem>()
        readableDatabase.rawQuery(
            "SELECT id, name, phone, balance FROM customers ORDER BY name ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    CustomerItem(
                        id = c.getLong(0),
                        name = c.getString(1),
                        phone = c.getString(2) ?: "",
                        balance = c.getDouble(3)
                    )
                )
            }
        }
        return list
    }

    fun createInvoice(
        customerName: String,
        items: List<Pair<ProductItem, Int>>,
        discount: Double,
        paidAmount: Double,
        dateStr: String
    ): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val subtotal = items.sumOf { it.first.price * it.second }
            val safeDiscount = discount.coerceIn(0.0, subtotal)
            val total = (subtotal - safeDiscount).coerceAtLeast(0.0)
            val safePaid = paidAmount.coerceAtLeast(0.0)
            val creditDue = (total - safePaid).coerceAtLeast(0.0)

            val invCv = ContentValues().apply {
                put("customer_name", customerName.ifBlank { "عميل نقدي" })
                put("subtotal", subtotal)
                put("discount", safeDiscount)
                put("total", total)
                put("paid", safePaid)
                put("created_at", dateStr)
            }
            val invoiceId = db.insert("invoices", null, invCv)

            for ((product, qty) in items) {
                val itemCv = ContentValues().apply {
                    put("invoice_id", invoiceId)
                    put("product_name", product.name)
                    put("qty", qty)
                    put("unit_price", product.price)
                }
                db.insert("invoice_items", null, itemCv)

                val newQty = (product.qty - qty).coerceAtLeast(0)
                db.execSQL("UPDATE products SET qty = ? WHERE id = ?", arrayOf(newQty, product.id))
            }

            if (creditDue > 0.0 && customerName.isNotBlank() && customerName != "عميل نقدي") {
                db.execSQL(
                    "UPDATE customers SET balance = balance + ? WHERE name = ?",
                    arrayOf(creditDue, customerName)
                )
            }

            db.setTransactionSuccessful()
            return invoiceId
        } finally {
            db.endTransaction()
        }
    }

    fun getInvoices(): List<InvoiceSummary> {
        val list = mutableListOf<InvoiceSummary>()
        readableDatabase.rawQuery(
            "SELECT id, customer_name, subtotal, discount, total, paid, created_at FROM invoices ORDER BY id DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    InvoiceSummary(
                        id = c.getLong(0),
                        customerName = c.getString(1),
                        subtotal = c.getDouble(2),
                        discount = c.getDouble(3),
                        total = c.getDouble(4),
                        paid = c.getDouble(5),
                        createdAt = c.getString(6)
                    )
                )
            }
        }
        return list
    }

    fun getInvoiceItems(invoiceId: Long): List<InvoiceLineItem> {
        val list = mutableListOf<InvoiceLineItem>()
        readableDatabase.rawQuery(
            "SELECT product_name, qty, unit_price FROM invoice_items WHERE invoice_id = ?",
            arrayOf(invoiceId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val qty = c.getInt(1)
                val unitPrice = c.getDouble(2)
                list.add(
                    InvoiceLineItem(
                        productName = c.getString(0),
                        qty = qty,
                        unitPrice = unitPrice,
                        lineTotal = qty * unitPrice
                    )
                )
            }
        }
        return list
    }

    fun getCounts(): Pair<Int, Int> {
        val pCount = readableDatabase.rawQuery("SELECT COUNT(*) FROM products", null).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
        val cCount = readableDatabase.rawQuery("SELECT COUNT(*) FROM customers", null).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
        return pCount to cCount
    }
}
