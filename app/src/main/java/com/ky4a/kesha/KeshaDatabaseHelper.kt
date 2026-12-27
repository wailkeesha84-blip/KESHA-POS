package com.ky4a.kesha

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class CategoryItem(val id: Long, val name: String)
data class ProductItem(
    val id: Long, val name: String, val categoryName: String,
    val barcode: String, val costPrice: Double, val price: Double,
    val qty: Int, val minQty: Int
)
data class CustomerItem(val id: Long, val name: String, val phone: String, val balance: Double)
data class InvoiceSummary(
    val id: Long, val customerName: String, val subtotal: Double,
    val discount: Double, val total: Double, val paid: Double,
    val status: String, val createdAt: String
)
data class InvoiceLineItem(val productName: String, val qty: Int, val unitPrice: Double, val lineTotal: Double)
data class StockMovementItem(
    val id: Long, val productName: String, val movementType: String,
    val qty: Int, val note: String, val createdAt: String
)

class KeshaDatabaseHelper(context: Context) : SQLiteOpenHelper(context, "kesha_pos.db", null, 3) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE)")
        db.execSQL("CREATE TABLE products (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, category_name TEXT DEFAULT 'عام', barcode TEXT DEFAULT '', cost_price REAL DEFAULT 0, price REAL NOT NULL, qty INTEGER NOT NULL DEFAULT 0, min_qty INTEGER NOT NULL DEFAULT 3)")
        db.execSQL("CREATE TABLE customers (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, phone TEXT DEFAULT '', balance REAL NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE invoices (id INTEGER PRIMARY KEY AUTOINCREMENT, customer_name TEXT NOT NULL, subtotal REAL NOT NULL DEFAULT 0, discount REAL NOT NULL DEFAULT 0, total REAL NOT NULL, paid REAL NOT NULL DEFAULT 0, status TEXT NOT NULL DEFAULT 'ACTIVE', created_at TEXT NOT NULL)")
        db.execSQL("CREATE TABLE invoice_items (id INTEGER PRIMARY KEY AUTOINCREMENT, invoice_id INTEGER NOT NULL, product_name TEXT NOT NULL, qty INTEGER NOT NULL, unit_price REAL NOT NULL)")
        db.execSQL("CREATE TABLE stock_movements (id INTEGER PRIMARY KEY AUTOINCREMENT, product_name TEXT NOT NULL, movement_type TEXT NOT NULL, qty INTEGER NOT NULL, note TEXT DEFAULT '', created_at TEXT NOT NULL)")
        db.execSQL("INSERT OR IGNORE INTO categories(name) VALUES ('عام')")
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
        if (oldVersion < 3) {
            db.execSQL("CREATE TABLE IF NOT EXISTS categories (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE)")
            db.execSQL("ALTER TABLE products ADD COLUMN category_name TEXT DEFAULT 'عام'")
            db.execSQL("ALTER TABLE invoices ADD COLUMN status TEXT NOT NULL DEFAULT 'ACTIVE'")
            db.execSQL("CREATE TABLE IF NOT EXISTS stock_movements (id INTEGER PRIMARY KEY AUTOINCREMENT, product_name TEXT NOT NULL, movement_type TEXT NOT NULL, qty INTEGER NOT NULL, note TEXT DEFAULT '', created_at TEXT NOT NULL)")
            db.execSQL("INSERT OR IGNORE INTO categories(name) VALUES ('عام')")
        }
    }

    fun addCategory(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        writableDatabase.insertWithOnConflict("categories", null, ContentValues().apply { put("name", clean) }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun getCategories(): List<CategoryItem> = mutableListOf<CategoryItem>().apply {
        readableDatabase.rawQuery("SELECT id, name FROM categories ORDER BY name ASC", null).use { c ->
            while (c.moveToNext()) add(CategoryItem(c.getLong(0), c.getString(1)))
        }
        if (isEmpty()) add(CategoryItem(0, "عام"))
    }

    fun addProduct(name: String, categoryName: String, barcode: String, costPrice: Double, price: Double, qty: Int, minQty: Int): Long {
        val cat = categoryName.ifBlank { "عام" }; addCategory(cat)
        return writableDatabase.insert("products", null, ContentValues().apply {
            put("name", name.trim()); put("category_name", cat.trim()); put("barcode", barcode.trim())
            put("cost_price", costPrice); put("price", price); put("qty", qty); put("min_qty", minQty)
        })
    }

    fun updateProduct(id: Long, name: String, categoryName: String, barcode: String, costPrice: Double, price: Double, qty: Int, minQty: Int) {
        val cat = categoryName.ifBlank { "عام" }; addCategory(cat)
        writableDatabase.update("products", ContentValues().apply {
            put("name", name.trim()); put("category_name", cat.trim()); put("barcode", barcode.trim())
            put("cost_price", costPrice); put("price", price); put("qty", qty); put("min_qty", minQty)
        }, "id = ?", arrayOf(id.toString()))
    }

    fun deleteProduct(id: Long) { writableDatabase.delete("products", "id = ?", arrayOf(id.toString())) }

    fun getProducts(): List<ProductItem> = mutableListOf<ProductItem>().apply {
        readableDatabase.rawQuery("SELECT id, name, category_name, barcode, cost_price, price, qty, min_qty FROM products ORDER BY name ASC", null).use { c ->
            while (c.moveToNext()) add(ProductItem(c.getLong(0), c.getString(1), c.getString(2) ?: "عام", c.getString(3) ?: "", c.getDouble(4), c.getDouble(5), c.getInt(6), c.getInt(7)))
        }
    }

    fun recordStockMovement(product: ProductItem, movementType: String, qty: Int, note: String, dateStr: String) {
        if (qty <= 0) return
        val db = writableDatabase; db.beginTransaction()
        try {
            val newQty = if (movementType == "IN") product.qty + qty else (product.qty - qty).coerceAtLeast(0)
            db.execSQL("UPDATE products SET qty = ? WHERE id = ?", arrayOf(newQty, product.id))
            db.insert("stock_movements", null, ContentValues().apply {
                put("product_name", product.name); put("movement_type", movementType); put("qty", qty); put("note", note.trim()); put("created_at", dateStr)
            })
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun getStockMovements(): List<StockMovementItem> = mutableListOf<StockMovementItem>().apply {
        readableDatabase.rawQuery("SELECT id, product_name, movement_type, qty, note, created_at FROM stock_movements ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) add(StockMovementItem(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3), c.getString(4) ?: "", c.getString(5)))
        }
    }

    fun addCustomer(name: String, phone: String): Long = writableDatabase.insert("customers", null, ContentValues().apply {
        put("name", name.trim()); put("phone", phone.trim()); put("balance", 0.0)
    })

    fun deleteCustomer(id: Long) { writableDatabase.delete("customers", "id = ?", arrayOf(id.toString())) }

    fun getCustomers(): List<CustomerItem> = mutableListOf<CustomerItem>().apply {
        readableDatabase.rawQuery("SELECT id, name, phone, balance FROM customers ORDER BY name ASC", null).use { c ->
            while (c.moveToNext()) add(CustomerItem(c.getLong(0), c.getString(1), c.getString(2) ?: "", c.getDouble(3)))
        }
    }

    fun createInvoice(customerName: String, items: List<Pair<ProductItem, Int>>, discount: Double, paidAmount: Double, dateStr: String): Long {
        val db = writableDatabase; db.beginTransaction()
        try {
            val subtotal = items.sumOf { it.first.price * it.second }
            val safeDiscount = discount.coerceIn(0.0, subtotal)
            val total = (subtotal - safeDiscount).coerceAtLeast(0.0)
            val safePaid = paidAmount.coerceAtLeast(0.0)
            val creditDue = (total - safePaid).coerceAtLeast(0.0)
            val cust = customerName.ifBlank { "عميل نقدي" }
            val invoiceId = db.insert("invoices", null, ContentValues().apply {
                put("customer_name", cust); put("subtotal", subtotal); put("discount", safeDiscount)
                put("total", total); put("paid", safePaid); put("status", "ACTIVE"); put("created_at", dateStr)
            })
            for ((product, qty) in items) {
                db.insert("invoice_items", null, ContentValues().apply {
                    put("invoice_id", invoiceId); put("product_name", product.name); put("qty", qty); put("unit_price", product.price)
                })
                db.execSQL("UPDATE products SET qty = ? WHERE id = ?", arrayOf((product.qty - qty).coerceAtLeast(0), product.id))
            }
            if (creditDue > 0.0 && cust != "عميل نقدي") {
                db.execSQL("UPDATE customers SET balance = balance + ? WHERE name = ?", arrayOf(creditDue, cust))
            }
            db.setTransactionSuccessful(); return invoiceId
        } finally { db.endTransaction() }
    }

    fun returnInvoice(invoiceId: Long, dateStr: String): Boolean {
        val db = writableDatabase; db.beginTransaction()
        try {
            var customerName = ""; var total = 0.0; var paid = 0.0; var status = "ACTIVE"
            db.rawQuery("SELECT customer_name, total, paid, status FROM invoices WHERE id = ?", arrayOf(invoiceId.toString())).use { c ->
                if (!c.moveToFirst()) return false
                customerName = c.getString(0); total = c.getDouble(1); paid = c.getDouble(2); status = c.getString(3)
            }
            if (status != "ACTIVE") return false
            for (line in getInvoiceItems(invoiceId)) {
                db.execSQL("UPDATE products SET qty = qty + ? WHERE name = ?", arrayOf(line.qty, line.productName))
                db.insert("stock_movements", null, ContentValues().apply {
                    put("product_name", line.productName); put("movement_type", "RETURN"); put("qty", line.qty)
                    put("note", "مرتجع فاتورة #$invoiceId"); put("created_at", dateStr)
                })
            }
            val creditDue = (total - paid).coerceAtLeast(0.0)
            if (creditDue > 0.0 && customerName.isNotBlank() && customerName != "عميل نقدي") {
                db.execSQL("UPDATE customers SET balance = MAX(0, balance - ?) WHERE name = ?", arrayOf(creditDue, customerName))
            }
            db.execSQL("UPDATE invoices SET status = 'RETURNED' WHERE id = ?", arrayOf(invoiceId))
            db.setTransactionSuccessful(); return true
        } finally { db.endTransaction() }
    }

    fun getInvoices(): List<InvoiceSummary> = mutableListOf<InvoiceSummary>().apply {
        readableDatabase.rawQuery("SELECT id, customer_name, subtotal, discount, total, paid, status, created_at FROM invoices ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) add(InvoiceSummary(c.getLong(0), c.getString(1), c.getDouble(2), c.getDouble(3), c.getDouble(4), c.getDouble(5), c.getString(6) ?: "ACTIVE", c.getString(7)))
        }
    }

    fun getInvoiceItems(invoiceId: Long): List<InvoiceLineItem> = mutableListOf<InvoiceLineItem>().apply {
        readableDatabase.rawQuery("SELECT product_name, qty, unit_price FROM invoice_items WHERE invoice_id = ?", arrayOf(invoiceId.toString())).use { c ->
            while (c.moveToNext()) {
                val qty = c.getInt(1); val unitPrice = c.getDouble(2)
                add(InvoiceLineItem(c.getString(0), qty, unitPrice, qty * unitPrice))
            }
        }
    }

    fun getCounts(): Pair<Int, Int> {
        val inv = readableDatabase.rawQuery("SELECT COUNT(*) FROM invoices", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val prd = readableDatabase.rawQuery("SELECT COUNT(*) FROM products", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        return inv to prd
    }
}
