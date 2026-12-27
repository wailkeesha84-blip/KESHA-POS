package com.ky4a.kesha

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainPosScreen(db: KeshaDatabaseHelper, license: LicenseManager) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("البيع", "المخزون", "العملاء", "الفواتير", "الإعدادات")

    var products by remember { mutableStateOf(db.getProducts()) }
    var customers by remember { mutableStateOf(db.getCustomers()) }
    var invoices by remember { mutableStateOf(db.getInvoices()) }
    var status by remember { mutableStateOf(license.checkStatus()) }

    val cart = remember { mutableStateMapOf<Long, Int>() }
    var selectedCustomer by remember { mutableStateOf(customers.firstOrNull()?.name ?: "عميل نقدي") }
    var feedback by remember { mutableStateOf("") }

    fun refreshAll() {
        products = db.getProducts()
        customers = db.getCustomers()
        invoices = db.getInvoices()
        status = license.checkStatus()
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("KESHA POS") })
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, title ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i; feedback = "" },
                        icon = {},
                        label = { Text(title) }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (feedback.isNotBlank()) {
                Text(feedback, color = MaterialTheme.colorScheme.primary)
            }

            when (tab) {
                0 -> {
                    Text("العميل: $selectedCustomer", style = MaterialTheme.typography.titleMedium)
                    val total = products.sumOf { p -> (cart[p.id] ?: 0) * p.price }
                    Text("إجمالي السلة: ${"%.2f".format(total)} ج.م", style = MaterialTheme.typography.titleLarge)

                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(products, key = { it.id }) { p ->
                            val q = cart[p.id] ?: 0
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                                        Text("السعر: ${p.price} | المتاح: ${p.qty}")
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(onClick = { if (q > 0) cart[p.id] = q - 1 }) { Text("-") }
                                        Text("$q", modifier = Modifier.padding(top = 10.dp))
                                        Button(onClick = { if (q < p.qty) cart[p.id] = q + 1 }) { Text("+") }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val itemsToSave = products.mapNotNull { p ->
                                val q = cart[p.id] ?: 0
                                if (q > 0) p to q else null
                            }
                            if (itemsToSave.isEmpty()) {
                                feedback = "اختر أصنافاً أولاً"
                            } else {
                                val id = db.createInvoice(selectedCustomer, itemsToSave, LocalDate.now().toString())
                                cart.clear()
                                refreshAll()
                                feedback = "تم حفظ الفاتورة رقم #$id"
                            }
                        }
                    ) { Text("إتمام وحفظ الفاتورة") }
                }

                1 -> {
                    var name by remember { mutableStateOf("") }
                    var price by remember { mutableStateOf("") }
                    var qty by remember { mutableStateOf("") }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الصنف") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("السعر") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = qty, onValueChange = { qty = it }, label = { Text("الكمية") }, modifier = Modifier.weight(1f))
                    }
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val p = price.toDoubleOrNull() ?: 0.0
                            val q = qty.toIntOrNull() ?: 0
                            if (name.isNotBlank()) {
                                db.addProduct(name.trim(), p, q)
                                name = ""; price = ""; qty = ""
                                refreshAll()
                                feedback = "تمت إضافة الصنف"
                            }
                        }
                    ) { Text("إضافة للمخزون") }

                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(products, key = { it.id }) { p ->
                            ListItem(headlineContent = { Text(p.name) }, supportingContent = { Text("السعر: ${p.price} | الكمية: ${p.qty}") })
                        }
                    }
                }

                2 -> {
                    var name by remember { mutableStateOf("") }
                    var phone by remember { mutableStateOf("") }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم العميل") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("رقم الهاتف") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (name.isNotBlank()) {
                                db.addCustomer(name.trim(), phone.trim())
                                selectedCustomer = name.trim()
                                name = ""; phone = ""
                                refreshAll()
                                feedback = "تمت إضافة العميل"
                            }
                        }
                    ) { Text("حفظ العميل") }

                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(customers, key = { it.id }) { c ->
                            ListItem(headlineContent = { Text(c.name) }, supportingContent = { Text(c.phone) })
                        }
                    }
                }

                3 -> {
                    Text("إجمالي الفواتير: ${invoices.size}", style = MaterialTheme.typography.titleMedium)
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(invoices, key = { it.id }) { inv ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("فاتورة #${inv.id} - ${inv.customerName}", style = MaterialTheme.typography.titleMedium)
                                    Text("الإجمالي: ${"%.2f".format(inv.total)} | التاريخ: ${inv.createdAt}")
                                }
                            }
                        }
                    }
                }

                4 -> {
                    var expiryInput by remember { mutableStateOf(LicenseConfig.LIFETIME_DATE) }
                    var codeInput by remember { mutableStateOf("") }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Device ID: ${status.deviceId}")
                            Text("الحالة: ${status.message}")
                            Text("قفل الترخيص (ENFORCE_LICENSE): ${LicenseConfig.ENFORCE_LICENSE}")
                            Text("الفواتير: ${status.invoiceCount} | الأصناف: ${status.productCount}")
                        }
                    }
                    OutlinedTextField(value = expiryInput, onValueChange = { expiryInput = it }, label = { Text("تاريخ الانتهاء (مثال 9999-12-31)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = codeInput, onValueChange = { codeInput = it }, label = { Text("كود التفعيل") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val ok = license.activate(expiryInput, codeInput)
                            refreshAll()
                            feedback = if (ok) "تم تفعيل الترخيص بنجاح" else "كود التفعيل غير مطابق للجهاز"
                        }
                    ) { Text("تفعيل الترخيص") }
                }
            }
        }
    }
}
