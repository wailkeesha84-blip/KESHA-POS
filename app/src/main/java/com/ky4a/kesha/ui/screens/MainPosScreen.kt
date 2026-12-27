package com.ky4a.kesha.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ky4a.kesha.data.CartLine
import com.ky4a.kesha.data.KeshaBackupHelper
import com.ky4a.kesha.data.KeshaDatabaseHelper
import com.ky4a.kesha.data.ProductItem
import com.ky4a.kesha.license.LicenseManager
import com.ky4a.kesha.license.LicenseState

private enum class PosTab(val label: String) {
    SALES("البيع"),
    INVENTORY("المخزون"),
    CUSTOMERS("العملاء"),
    INVOICES("الفواتير"),
    SETTINGS("الإعدادات")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainPosScreen(
    dbHelper: KeshaDatabaseHelper,
    licenseState: LicenseState,
    onDataChanged: () -> Unit,
    onOpenActivation: () -> Unit
) {
    val context = LocalContext.current
    val opsAllowed = licenseState == LicenseState.ALLOWED

    var tab by remember { mutableStateOf(PosTab.SALES) }
    var settings by remember { mutableStateOf(dbHelper.getSettings()) }
    var statusMsg by remember { mutableStateOf("") }

    // Inventory state (زر حفظ علوي واحد + سعر بيع أساسي واحد)
    var editingProductId by remember { mutableLongStateOf(0L) }
    var prodName by remember { mutableStateOf("") }
    var prodDesc by remember { mutableStateOf("") }
    var prodPrice by remember { mutableStateOf("") }
    var prodQty by remember { mutableStateOf("0") }
    var newGroupName by remember { mutableStateOf("") }
    var groups by remember { mutableStateOf(dbHelper.getGroups()) }
    var selectedGroupId by remember { mutableStateOf<Long?>(null) }
    var products by remember { mutableStateOf(dbHelper.getProducts()) }

    // Sales cart state
    var cart by remember { mutableStateOf(listOf<CartLine>()) }
    var customers by remember { mutableStateOf(dbHelper.getCustomers()) }
    var selectedCustomerId by remember { mutableStateOf<Long?>(null) }
    var paidInput by remember { mutableStateOf("0") }

    // Customers state
    var custName by remember { mutableStateOf("") }
    var custPhone by remember { mutableStateOf("") }
    var custPayAmount by remember { mutableStateOf("") }
    var selectedPayCustomerId by remember { mutableStateOf<Long?>(null) }

    // Invoices state
    var invoices by remember { mutableStateOf(dbHelper.getInvoices()) }

    // Settings state
    var shopNameInput by remember { mutableStateOf(settings.shopName) }
    var currencyInput by remember { mutableStateOf(settings.currency) }

    fun refreshAll() {
        settings = dbHelper.getSettings()
        groups = dbHelper.getGroups()
        products = dbHelper.getProducts(groupId = selectedGroupId)
        customers = dbHelper.getCustomers()
        invoices = dbHelper.getInvoices()
        onDataChanged()
    }

    fun saveCurrentInventoryProduct() {
        if (!opsAllowed) {
            statusMsg = "المخزون والفواتير مقفولان؛ احفظ نسخة احتياطية أو فعّل الكود"
            return
        }
        val clean = prodName.trim()
        if (clean.isEmpty()) {
            statusMsg = "اكتب اسم الصنف أولاً"
            return
        }
        dbHelper.upsertProduct(
            ProductItem(
                productId = editingProductId,
                name = clean,
                description = prodDesc.trim(),
                price = prodPrice.toDoubleOrNull() ?: 0.0,
                quantity = prodQty.toDoubleOrNull() ?: 0.0,
                groupingId = selectedGroupId ?: 1L
            )
        )
        editingProductId = 0L
        prodName = ""
        prodDesc = ""
        prodPrice = ""
        prodQty = "0"
        statusMsg = "تم حفظ الصنف"
        refreshAll()
    }

    fun addToCart(product: ProductItem) {
        if (!opsAllowed) {
            statusMsg = "البيع مقفول حالياً؛ فعّل الكود أو احفظ نسخة احتياطية"
            return
        }
        val existing = cart.find { it.product.productId == product.productId }
        cart = if (existing == null) {
            cart + CartLine(product, 1.0)
        } else {
            cart.map {
                if (it.product.productId == product.productId) it.copy(qty = it.qty + 1.0) else it
            }
        }
    }

    fun checkout(type: String) {
        if (!opsAllowed) {
            statusMsg = "إصدار الفواتير مقفول حالياً"
            return
        }
        if (cart.isEmpty()) {
            statusMsg = "السلة فارغة"
            return
        }
        if (type == "CREDIT" && selectedCustomerId == null) {
            statusMsg = "اختر عميلاً للفاتورة الآجلة"
            return
        }
        val invNo = dbHelper.createInvoice(
            lines = cart,
            customerId = selectedCustomerId,
            invoiceType = type,
            paidAmountInput = paidInput.toDoubleOrNull() ?: 0.0
        )
        if (invNo != null) {
            cart = emptyList()
            paidInput = "0"
            statusMsg = "تم حفظ الفاتورة $invNo وخصم المخزون"
            refreshAll()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${settings.shopName} — ${tab.label}") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                actions = {
                    if (tab == PosTab.INVENTORY) {
                        TextButton(onClick = { saveCurrentInventoryProduct() }) {
                            Text("حفظ", color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                PosTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = {
                            statusMsg = ""
                            tab = item
                        },
                        label = { Text(item.label) },
                        icon = {}
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!opsAllowed) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "المخزون والفواتير مقفولان. يمكنك حفظ نسخة احتياطية أو تفعيل الكود.",
                            color = MaterialTheme.colorScheme.error
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                val file = KeshaBackupHelper.exportDatabaseToDownloads(context)
                                statusMsg = if (file != null) "تم الحفظ: ${file.name}" else "تعذر الحفظ"
                            }) { Text("حفظ نسخة DB") }
                            Button(onClick = onOpenActivation) { Text("تفعيل الكود") }
                        }
                    }
                }
            }
            if (statusMsg.isNotEmpty()) {
                Text(statusMsg, color = MaterialTheme.colorScheme.primary)
            }

            when (tab) {
                PosTab.SALES -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedGroupId == null,
                                onClick = {
                                    selectedGroupId = null
                                    products = dbHelper.getProducts()
                                },
                                label = { Text("الكل") }
                            )
                        }
                        items(groups, key = { it.groupingId }) { g ->
                            FilterChip(
                                selected = selectedGroupId == g.groupingId,
                                onClick = {
                                    selectedGroupId = g.groupingId
                                    products = dbHelper.getProducts(groupId = g.groupingId)
                                },
                                label = { Text(g.groupingName) }
                            )
                        }
                    }

                    val total = cart.sumOf { it.product.price * it.qty }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("السلة (${cart.size} صنف) — الإجمالي: $total ${settings.currency}")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(
                                        selected = selectedCustomerId == null,
                                        onClick = { selectedCustomerId = null },
                                        label = { Text("نقدي عام") }
                                    )
                                }
                                items(customers, key = { it.customerId }) { c ->
                                    FilterChip(
                                        selected = selectedCustomerId == c.customerId,
                                        onClick = { selectedCustomerId = c.customerId },
                                        label = { Text(c.name) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = paidInput,
                                onValueChange = { paidInput = it },
                                label = { Text("المدفوع (للآجل)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { checkout("CASH") }, modifier = Modifier.weight(1f)) {
                                    Text("فاتورة نقدي")
                                }
                                OutlinedButton(onClick = { checkout("CREDIT") }, modifier = Modifier.weight(1f)) {
                                    Text("فاتورة آجل")
                                }
                                TextButton(onClick = { cart = emptyList() }) {
                                    Text("مسح")
                                }
                            }
                        }
                    }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(products, key = { it.productId }) { p ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { addToCart(p) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                                        Text("متاح: ${p.quantity}")
                                    }
                                    Text("${p.price} ${settings.currency}")
                                }
                            }
                        }
                    }
                }

                PosTab.INVENTORY -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = newGroupName,
                            onValueChange = { newGroupName = it },
                            label = { Text("مجموعة جديدة") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            if (dbHelper.addGroup(newGroupName) > 0) {
                                newGroupName = ""
                                refreshAll()
                            }
                        }) { Text("إضافة") }
                    }
                    OutlinedTextField(
                        value = prodName,
                        onValueChange = { prodName = it },
                        label = { Text("اسم الصنف") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = prodDesc,
                        onValueChange = { prodDesc = it },
                        label = { Text("الوصف / الباركود") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = prodPrice,
                            onValueChange = { prodPrice = it },
                            label = { Text("سعر البيع الأساسي") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = prodQty,
                            onValueChange = { prodQty = it },
                            label = { Text("الكمية") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(products, key = { it.productId }) { p ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    editingProductId = p.productId
                                    prodName = p.name
                                    prodDesc = p.description
                                    prodPrice = p.price.toString()
                                    prodQty = p.quantity.toString()
                                }
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(p.name, style = MaterialTheme.typography.titleMedium)
                                    Text("سعر: ${p.price} ${settings.currency} | كمية: ${p.quantity}")
                                }
                            }
                        }
                    }
                }

                PosTab.CUSTOMERS -> {
                    OutlinedTextField(
                        value = custName,
                        onValueChange = { custName = it },
                        label = { Text("اسم العميل") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = custPhone,
                        onValueChange = { custPhone = it },
                        label = { Text("رقم الموبايل") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (dbHelper.addCustomer(custName, custPhone, "") > 0) {
                                custName = ""
                                custPhone = ""
                                statusMsg = "تم إضافة العميل"
                                refreshAll()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("حفظ عميل") }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = custPayAmount,
                            onValueChange = { custPayAmount = it },
                            label = { Text("مبلغ تحصيل/سداد") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            val cid = selectedPayCustomerId
                            val amt = custPayAmount.toDoubleOrNull() ?: 0.0
                            if (cid != null && dbHelper.recordCustomerPayment(cid, amt)) {
                                custPayAmount = ""
                                statusMsg = "تم تسجيل السداد"
                                refreshAll()
                            }
                        }) { Text("تحصيل") }
                    }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(customers, key = { it.customerId }) { c ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    selectedPayCustomerId = c.customerId
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(c.name, style = MaterialTheme.typography.titleMedium)
                                        Text(c.phone)
                                    }
                                    Text("متبقي: ${c.balance} ${settings.currency}")
                                }
                            }
                        }
                    }
                }

                PosTab.INVOICES -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(invoices, key = { it.invoiceNo }) { inv ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(10.dp)) {
                                    Text("${inv.invoiceNo} (${inv.type})", style = MaterialTheme.typography.titleMedium)
                                    Text("التاريخ: ${inv.date} | أصناف: ${inv.itemsCount}")
                                    Text("الإجمالي: ${inv.total} | مدفوع: ${inv.paid} | متبقي: ${inv.remaining}")
                                }
                            }
                        }
                    }
                }

                PosTab.SETTINGS -> {
                    OutlinedTextField(
                        value = shopNameInput,
                        onValueChange = { shopNameInput = it },
                        label = { Text("اسم المحل") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = currencyInput,
                        onValueChange = { currencyInput = it },
                        label = { Text("العملة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            dbHelper.updateSettings(shopNameInput, currencyInput)
                            statusMsg = "تم حفظ الإعدادات"
                            refreshAll()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("حفظ الإعدادات") }

                    OutlinedButton(
                        onClick = {
                            val file = KeshaBackupHelper.exportDatabaseToDownloads(context)
                            statusMsg = if (file != null) "تم الحفظ: ${file.name}" else "تعذر الحفظ"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("تصدير نسخة احتياطية لـ Download") }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("حالة الترخيص: ${if (opsAllowed) "مفتوح/مفعّل" else "مقفول"}")
                            Text("Device ID: ${LicenseManager.deviceId(context)}")
                            Button(onClick = onOpenActivation) { Text("إدخال كود تفعيل / إدارة الترخيص") }
                        }
                    }
                }
            }
        }
    }
}
