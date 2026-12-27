package com.ky4a.kesha.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class KeshaDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE sys_setting_mst (
                settingid INTEGER PRIMARY KEY AUTOINCREMENT,
                slang TEXT, scur TEXT, scurpart TEXT, shopname TEXT,
                opt1 TEXT, opt2 TEXT, opt3 TEXT, opt4 TEXT, opt5 TEXT,
                syspassword TEXT, value1 TEXT, value2 TEXT, value3 TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE tbl_grouping_cod (
                grouping_id INTEGER PRIMARY KEY AUTOINCREMENT,
                grouping_name TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE tbl_products_trn (
                products_id INTEGER PRIMARY KEY AUTOINCREMENT,
                product_name TEXT NOT NULL,
                product_desc TEXT,
                product_price REAL NOT NULL DEFAULT 0,
                product_quantity REAL NOT NULL DEFAULT 0,
                grouping_id INTEGER,
                product_images TEXT,
                status INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE tbl_customers_mst (
                customerid INTEGER PRIMARY KEY AUTOINCREMENT,
                customername TEXT NOT NULL,
                customeraddress TEXT,
                customermobile TEXT,
                notes TEXT,
                customerstatus INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE tbl_customers_debit_mst (
                debitid INTEGER PRIMARY KEY AUTOINCREMENT,
                customerid INTEGER NOT NULL,
                invoice_no TEXT NOT NULL,
                invoice_amount REAL NOT NULL DEFAULT 0,
                credit_amount REAL NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE tbl_customers_credit_mst (
                creditid INTEGER PRIMARY KEY AUTOINCREMENT,
                debitid INTEGER,
                customerid INTEGER NOT NULL,
                invoice_no TEXT,
                credit_amount REAL NOT NULL DEFAULT 0,
                credit_date TEXT,
                credit_time TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE tbl_invoice_mst (
                invoice_seq INTEGER PRIMARY KEY AUTOINCREMENT,
                invoice_no TEXT NOT NULL,
                customerid INTEGER,
                products_id INTEGER NOT NULL,
                product_price REAL NOT NULL DEFAULT 0,
                product_quantity REAL NOT NULL DEFAULT 0,
                invoice_date TEXT,
                invoice_time TEXT,
                invoice_type TEXT,
                paid_amount REAL NOT NULL DEFAULT 0,
                remaining_amount REAL NOT NULL DEFAULT 0,
                invoice_status TEXT
            )
            """.trimIndent()
        )

        db.insert("tbl_grouping_cod", null, ContentValues().apply { put("grouping_name", "عام") })
        db.insert("sys_setting_mst", null, ContentValues().apply {
            put("slang", "ar")
            put("scur", "ج.م")
            put("scurpart", "قرش")
            put("shopname", "KESHA POS")
            put("syspassword", "")
        })
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun getSettings(): ShopSettings {
        readableDatabase.rawQuery(
            "SELECT shopname, scur FROM sys_setting_mst ORDER BY settingid ASC LIMIT 1",
            null
        ).use { c ->
            if (c.moveToFirst()) {
                return ShopSettings(
                    shopName = c.getString(0) ?: "KESHA POS",
                    currency = c.getString(1) ?: "ج.م"
                )
            }
        }
        return ShopSettings()
    }

    fun updateSettings(shopName: String, currency: String) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("shopname", shopName.trim().ifEmpty { "KESHA POS" })
            put("scur", currency.trim().ifEmpty { "ج.م" })
        }
        val updated = db.update("sys_setting_mst", values, "settingid = (SELECT MIN(settingid) FROM sys_setting_mst)", null)
        if (updated == 0) db.insert("sys_setting_mst", null, values)
    }

    fun getGroups(): List<ProductGroup> {
        val out = mutableListOf<ProductGroup>()
        readableDatabase.rawQuery(
            "SELECT grouping_id, grouping_name FROM tbl_grouping_cod ORDER BY grouping_id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(ProductGroup(c.getLong(0), c.getString(1) ?: ""))
            }
        }
        return out
    }

    fun addGroup(name: String): Long {
        val clean = name.trim()
        if (clean.isEmpty()) return -1L
        return writableDatabase.insert("tbl_grouping_cod", null, ContentValues().apply {
            put("grouping_name", clean)
        })
    }

    fun getProducts(query: String = "", groupId: Long? = null): List<ProductItem> {
        val out = mutableListOf<ProductItem>()
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (query.isNotBlank()) {
            where.add("(product_name LIKE ? OR product_desc LIKE ?)")
            args.add("%${query.trim()}%")
            args.add("%${query.trim()}%")
        }
        if (groupId != null) {
            where.add("grouping_id = ?")
            args.add(groupId.toString())
        }
        val sql = buildString {
            append("SELECT products_id, product_name, product_desc, product_price, product_quantity, grouping_id, product_images, status FROM tbl_products_trn")
            if (where.isNotEmpty()) append(" WHERE ").append(where.joinToString(" AND "))
            append(" ORDER BY product_name ASC")
        }
        readableDatabase.rawQuery(sql, if (args.isEmpty()) null else args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                out.add(
                    ProductItem(
                        productId = c.getLong(0),
                        name = c.getString(1) ?: "",
                        description = c.getString(2) ?: "",
                        price = c.getDouble(3),
                        quantity = c.getDouble(4),
                        groupingId = if (c.isNull(5)) null else c.getLong(5),
                        imagePath = c.getString(6) ?: "",
                        status = c.getInt(7)
                    )
                )
            }
        }
        return out
    }

    fun upsertProduct(item: ProductItem): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("product_name", item.name.trim())
            put("product_desc", item.description.trim())
            put("product_price", item.price)
            put("product_quantity", item.quantity)
            put("grouping_id", item.groupingId ?: 1L)
            put("product_images", item.imagePath)
            put("status", item.status)
        }
        return if (item.productId == 0L) {
            db.insert("tbl_products_trn", null, values)
        } else {
            db.update("tbl_products_trn", values, "products_id = ?", arrayOf(item.productId.toString()))
            item.productId
        }
    }

    fun getCustomers(): List<CustomerItem> {
        val out = mutableListOf<CustomerItem>()
        readableDatabase.rawQuery(
            """
            SELECT c.customerid, c.customername, c.customermobile, c.customeraddress,
                   IFNULL((SELECT SUM(invoice_amount - credit_amount) FROM tbl_customers_debit_mst d WHERE d.customerid = c.customerid), 0)
            FROM tbl_customers_mst c
            ORDER BY c.customername ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    CustomerItem(
                        customerId = c.getLong(0),
                        name = c.getString(1) ?: "",
                        phone = c.getString(2) ?: "",
                        address = c.getString(3) ?: "",
                        balance = c.getDouble(4)
                    )
                )
            }
        }
        return out
    }

    fun addCustomer(name: String, phone: String, address: String): Long {
        val clean = name.trim()
        if (clean.isEmpty()) return -1L
        return writableDatabase.insert("tbl_customers_mst", null, ContentValues().apply {
            put("customername", clean)
            put("customermobile", phone.trim())
            put("customeraddress", address.trim())
            put("customerstatus", 1)
        })
    }

    fun recordCustomerPayment(customerId: Long, amount: Double): Boolean {
        if (amount <= 0.0) return false
        val db = writableDatabase
        db.beginTransaction()
        return try {
            val nowDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val nowTime = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            val invNo = "PAY-${System.currentTimeMillis()}"

            db.insert("tbl_customers_credit_mst", null, ContentValues().apply {
                put("customerid", customerId)
                put("invoice_no", invNo)
                put("credit_amount", amount)
                put("credit_date", nowDate)
                put("credit_time", nowTime)
            })

            var leftToApply = amount
            db.rawQuery(
                "SELECT debitid, invoice_amount, credit_amount FROM tbl_customers_debit_mst WHERE customerid = ? AND (invoice_amount - credit_amount) > 0 ORDER BY debitid ASC",
                arrayOf(customerId.toString())
            ).use { c ->
                while (c.moveToNext() && leftToApply > 0.0) {
                    val debitId = c.getLong(0)
                    val invAmt = c.getDouble(1)
                    val credAmt = c.getDouble(2)
                    val due = invAmt - credAmt
                    val apply = minOf(due, leftToApply)
                    db.update(
                        "tbl_customers_debit_mst",
                        ContentValues().apply { put("credit_amount", credAmt + apply) },
                        "debitid = ?",
                        arrayOf(debitId.toString())
                    )
                    leftToApply -= apply
                }
            }
            db.setTransactionSuccessful()
            true
        } finally {
            db.endTransaction()
        }
    }

    fun createInvoice(
        lines: List<CartLine>,
        customerId: Long?,
        invoiceType: String, // "CASH" or "CREDIT"
        paidAmountInput: Double
    ): String? {
        if (lines.isEmpty()) return null
        val db = writableDatabase
        val invNo = "INV-${System.currentTimeMillis()}"
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val total = lines.sumOf { it.product.price * it.qty }
        val paid = if (invoiceType == "CASH") total else paidAmountInput.coerceIn(0.0, total)
        val remaining = (total - paid).coerceAtLeast(0.0)

        db.beginTransaction()
        return try {
            for (line in lines) {
                db.insert("tbl_invoice_mst", null, ContentValues().apply {
                    put("invoice_no", invNo)
                    put("customerid", customerId)
                    put("products_id", line.product.productId)
                    put("product_price", line.product.price)
                    put("product_quantity", line.qty)
                    put("invoice_date", dateStr)
                    put("invoice_time", timeStr)
                    put("invoice_type", invoiceType)
                    put("paid_amount", paid)
                    put("remaining_amount", remaining)
                    put("invoice_status", "COMPLETED")
                })
                db.execSQL(
                    "UPDATE tbl_products_trn SET product_quantity = product_quantity - ? WHERE products_id = ?",
                    arrayOf(line.qty, line.product.productId)
                )
            }
            if (customerId != null && remaining > 0.0) {
                db.insert("tbl_customers_debit_mst", null, ContentValues().apply {
                    put("customerid", customerId)
                    put("invoice_no", invNo)
                    put("invoice_amount", total)
                    put("credit_amount", paid)
                })
            }
            db.setTransactionSuccessful()
            invNo
        } finally {
            db.endTransaction()
        }
    }

    fun getInvoices(): List<InvoiceSummary> {
        val out = mutableListOf<InvoiceSummary>()
        readableDatabase.rawQuery(
            """
            SELECT invoice_no,
                   MIN(invoice_date),
                   MIN(invoice_type),
                   SUM(product_price * product_quantity),
                   MIN(paid_amount),
                   MIN(remaining_amount),
                   COUNT(*)
            FROM tbl_invoice_mst
            GROUP BY invoice_no
            ORDER BY MAX(invoice_seq) DESC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    InvoiceSummary(
                        invoiceNo = c.getString(0) ?: "",
                        date = c.getString(1) ?: "",
                        type = c.getString(2) ?: "CASH",
                        total = c.getDouble(3),
                        paid = c.getDouble(4),
                        remaining = c.getDouble(5),
                        itemsCount = c.getInt(6)
                    )
                )
            }
        }
        return out
    }

    fun getProductCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM tbl_products_trn", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun getInvoiceCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(DISTINCT invoice_no) FROM tbl_invoice_mst", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    companion object {
        const val DB_NAME = "kesha_pos.db"
        const val DB_VERSION = 1
    }
}
