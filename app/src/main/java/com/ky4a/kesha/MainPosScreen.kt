package com.ky4a.kesha

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PosTab(val label: String) {
    SALE("البيع"),
    PRODUCTS("الأصناف"),
    CUSTOMERS("العملاء"),
    INVOICES("الفواتير"),
    SETTINGS("الترخيص")
}

@Composable
fun MainPosScreen(db: KeshaDatabaseHelper, license: LicenseManager) {
    val context = LocalContext.current
    var currentTab by remember { mutableStateOf(PosTab.SALE) }
    var products by remember { mutableStateOf(db.getProducts()) }
    var customers by remember { mutableStateOf(db.getCustomers()) }
    var invoices by remember { mutableStateOf(db.getInvoices()) }
    val cart = remember { mutableStateMapOf<Long, Int>() }

    var message by remember { mutableStateOf("") }
    var backupMessage by remember { mutableStateOf("") }
    var showAddProduct by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductItem?>(null) }
    var showAddCustomer by remember { mutableStateOf(false) }
    var selectedInvoice by remember { mutableStateOf<InvoiceSummary?>(null) }

    fun reloadAll() {
        products = db.getProducts()
        customers = db.getCustomers()
        invoices = db.getInvoices()
    }

    val backupFile = remember { File(context.getExternalFilesDir(null) ?: context.filesDir, "kesha_backup.json") }

    Scaffold(
        bottomBar = {
            NavigationBar {
                PosTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        label = { Text(tab.label) },
                        icon = {}
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (message.isNotBlank()) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(message, Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
            Box(Modifier.weight(1f)) {
                when (currentTab) {
                    PosTab.SALE -> PosSaleTab(
                        products = products,
                        customers = customers,
                        cart = cart,
                        onCartChange = { id, q -> if (q <= 0) cart.remove(id) else cart[id] = q },
                        onCheckout = { cust, disc, paid ->
                            val lines = products.mapNotNull { p -> cart[p.id]?.takeIf { it > 0 }?.let { p to it } }
                            if (lines.isNotEmpty()) {
                                val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
                                val invId = db.createInvoice(cust, lines, disc, paid, now)
                                cart.clear()
                                reloadAll()
                                message = "تم حفظ الفاتورة #$invId"
                            }
                        }
                    )

                    PosTab.PRODUCTS -> PosProductsTab(
                        products = products,
                        onAddClick = { editingProduct = null; showAddProduct = true },
                        onEditClick = { editingProduct = it; showAddProduct = true },
                        onDeleteClick = { db.deleteProduct(it.id); reloadAll(); message = "تم حذف الصنف" }
                    )

                    PosTab.CUSTOMERS -> PosCustomersTab(
                        customers = customers,
                        onAddClick = { showAddCustomer = true },
                        onDeleteClick = { db.deleteCustomer(it.id); reloadAll(); message = "تم حذف العميل" }
                    )

                    PosTab.INVOICES -> PosInvoicesTab(
                        invoices = invoices,
                        onSelectInvoice = { selectedInvoice = it }
                    )

                    PosTab.SETTINGS -> PosSettingsTab(
                        license = license,
                        backupMessage = backupMessage,
                        onExportBackup = {
                            try {
                                val root = JSONObject()
                                val pArr = JSONArray()
                                db.getProducts().forEach { p ->
                                    pArr.put(JSONObject().apply {
                                        put("name", p.name); put("barcode", p.barcode)
                                        put("cost", p.costPrice); put("price", p.price)
                                        put("qty", p.qty); put("minQty", p.minQty)
                                    })
                                }
                                val cArr = JSONArray()
                                db.getCustomers().forEach { c ->
                                    cArr.put(JSONObject().apply {
                                        put("name", c.name); put("phone", c.phone)
                                    })
                                }
                                root.put("products", pArr)
                                root.put("customers", cArr)
                                backupFile.writeText(root.toString(2))
                                backupMessage = "تم التصدير إلى: ${backupFile.absolutePath}"
                            } catch (e: Exception) {
                                backupMessage = "فشل التصدير: ${e.message}"
                            }
                        },
                        onImportBackup = {
                            try {
                                if (!backupFile.exists()) {
                                    backupMessage = "لا يوجد ملف نسخة احتياطية"
                                    return@PosSettingsTab
                                }
                                val root = JSONObject(backupFile.readText())
                                val pArr = root.optJSONArray("products") ?: JSONArray()
                                for (i in 0 until pArr.length()) {
                                    val o = pArr.getJSONObject(i)
                                    db.addProduct(
                                        o.optString("name"), o.optString("barcode"),
                                        o.optDouble("cost", 0.0), o.optDouble("price", 0.0),
                                        o.optInt("qty", 0), o.optInt("minQty", 3)
                                    )
                                }
                                val cArr = root.optJSONArray("customers") ?: JSONArray()
                                for (i in 0 until cArr.length()) {
                                    val o = cArr.getJSONObject(i)
                                    db.addCustomer(o.optString("name"), o.optString("phone"))
                                }
                                reloadAll()
                                backupMessage = "تم استيراد النسخة الاحتياطية بنجاح"
                            } catch (e: Exception) {
                                backupMessage = "فشل الاستيراد: ${e.message}"
                            }
                        }
                    )
                }
            }
        }
    }

    if (showAddProduct) {
        ProductDialog(
            initial = editingProduct,
            onDismiss = { showAddProduct = false },
            onSave = { name, barcode, cost, price, qty, minQty ->
                val cur = editingProduct
                if (cur == null) db.addProduct(name, barcode, cost, price, qty, minQty)
                else db.updateProduct(cur.id, name, barcode, cost, price, qty, minQty)
                reloadAll()
                showAddProduct = false
                message = "تم حفظ الصنف"
            }
        )
    }

    if (showAddCustomer) {
        CustomerDialog(
            onDismiss = { showAddCustomer = false },
            onSave = { name, phone ->
                db.addCustomer(name, phone)
                reloadAll()
                showAddCustomer = false
                message = "تم إضافة العميل"
            }
        )
    }

    selectedInvoice?.let { inv ->
        val items = remember(inv.id) { db.getInvoiceItems(inv.id) }
        AlertDialog(
            onDismissRequest = { selectedInvoice = null },
            confirmButton = { TextButton(onClick = { selectedInvoice = null }) { Text("إغلاق") } },
            title = { Text("تفاصيل فاتورة #${inv.id}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("العميل: ${inv.customerName}")
                    Text("التاريخ: ${inv.createdAt}")
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    items.forEach { line ->
                        Text("${line.productName} × ${line.qty} = ${String.format(Locale.US, "%.2f", line.lineTotal)}")
                    }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text("الخصم: ${String.format(Locale.US, "%.2f", inv.discount)}")
                    Text("الصافي: ${String.format(Locale.US, "%.2f", inv.total)}")
                    Text("المدفوع: ${String.format(Locale.US, "%.2f", inv.paid)}")
                }
            }
        )
    }
}

@Composable
private fun ProductDialog(
    initial: ProductItem?,
    onDismiss: () -> Unit,
    onSave: (String, String, Double, Double, Int, Int) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var barcode by remember { mutableStateOf(initial?.barcode ?: "") }
    var cost by remember { mutableStateOf((initial?.costPrice ?: 0.0).toString()) }
    var price by remember { mutableStateOf((initial?.price ?: 0.0).toString()) }
    var qty by remember { mutableStateOf((initial?.qty ?: 0).toString()) }
    var minQty by remember { mutableStateOf((initial?.minQty ?: 3).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        name, barcode,
                        cost.toDoubleOrNull() ?: 0.0,
                        price.toDoubleOrNull() ?: 0.0,
                        qty.toIntOrNull() ?: 0,
                        minQty.toIntOrNull() ?: 3
                    )
                }
            ) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
        title = { Text(if (initial == null) "إضافة صنف" else "تعديل صنف") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("اسم الصنف") }, singleLine = true)
                OutlinedTextField(barcode, { barcode = it }, label = { Text("الباركود") }, singleLine = true)
                OutlinedTextField(cost, { cost = it }, label = { Text("سعر التكلفة") }, singleLine = true)
                OutlinedTextField(price, { price = it }, label = { Text("سعر البيع") }, singleLine = true)
                OutlinedTextField(qty, { qty = it }, label = { Text("الكمية") }, singleLine = true)
                OutlinedTextField(minQty, { minQty = it }, label = { Text("حد التنبيه") }, singleLine = true)
            }
        }
    )
}

@Composable
private fun CustomerDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = { onSave(name, phone) }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
        title = { Text("إضافة عميل") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("اسم العميل") }, singleLine = true)
                OutlinedTextField(phone, { phone = it }, label = { Text("رقم الهاتف") }, singleLine = true)
            }
        }
    )
}
