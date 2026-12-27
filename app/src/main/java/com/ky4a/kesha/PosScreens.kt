package com.ky4a.kesha

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)

@Composable
fun PosSaleTab(
    products: List<ProductItem>,
    customers: List<CustomerItem>,
    cart: Map<Long, Int>,
    onCartChange: (Long, Int) -> Unit,
    onCheckout: (customerName: String, discount: Double, paid: Double) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedCustomer by remember { mutableStateOf("عميل نقدي") }
    var discountText by remember { mutableStateOf("0") }
    var paidText by remember { mutableStateOf("") }

    val filtered = remember(products, search) {
        if (search.isBlank()) products
        else products.filter {
            it.name.contains(search, true) || it.barcode.contains(search, true)
        }
    }

    val cartLines = remember(products, cart) {
        products.mapNotNull { p -> cart[p.id]?.takeIf { it > 0 }?.let { q -> p to q } }
    }
    val subtotal = cartLines.sumOf { it.first.price * it.second }
    val discount = discountText.toDoubleOrNull()?.coerceIn(0.0, subtotal) ?: 0.0
    val total = (subtotal - discount).coerceAtLeast(0.0)
    val paid = paidText.toDoubleOrNull() ?: total
    val remaining = (total - paid).coerceAtLeast(0.0)

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("بحث بالاسم أو الباركود") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("العميل:", fontWeight = FontWeight.Bold)
            val names = listOf("عميل نقدي") + customers.map { it.name }
            var expanded by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { expanded = true }) { Text(selectedCustomer) }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    names.forEach { name ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = { selectedCustomer = name; expanded = false }
                        )
                    }
                }
            }
        }

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filtered, key = { it.id }) { p ->
                val q = cart[p.id] ?: 0
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.Bold)
                            Text("سعر: ${fmt(p.price)} | متاح: ${p.qty}" + if (p.barcode.isNotBlank()) " | ${p.barcode}" else "")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Button(onClick = { if (q > 0) onCartChange(p.id, q - 1) }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("-") }
                            Text(q.toString(), Modifier.padding(horizontal = 4.dp))
                            Button(onClick = { if (q < p.qty) onCartChange(p.id, q + 1) }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+") }
                        }
                    }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("الإجمالي الفرعي: ${fmt(subtotal)} | الصافي: ${fmt(total)} | آجل: ${fmt(remaining)}", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = discountText,
                        onValueChange = { discountText = it },
                        label = { Text("خصم") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { paidText = it },
                        label = { Text("المدفوع (افتراضي الكل)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Button(
                    onClick = {
                        onCheckout(selectedCustomer, discount, paid)
                        discountText = "0"
                        paidText = ""
                    },
                    enabled = cartLines.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("إتمام الفاتورة (${cartLines.sumOf { it.second }} صنف)")
                }
            }
        }
    }
}

@Composable
fun PosProductsTab(
    products: List<ProductItem>,
    onAddClick: () -> Unit,
    onEditClick: (ProductItem) -> Unit,
    onDeleteClick: (ProductItem) -> Unit
) {
    val lowStock = products.count { it.qty <= it.minQty }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("الأصناف (${products.size}) — نواقص: $lowStock", fontWeight = FontWeight.Bold)
            Button(onClick = onAddClick) { Text("+ صنف") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(products, key = { it.id }) { p ->
                val isLow = p.qty <= p.minQty
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name + if (isLow) " [نواقص]" else "", fontWeight = FontWeight.Bold)
                            Text("تكلفة: ${fmt(p.costPrice)} | بيع: ${fmt(p.price)} | رصيد: ${p.qty} (حد: ${p.minQty})")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { onEditClick(p) }) { Text("تعديل") }
                            TextButton(onClick = { onDeleteClick(p) }) { Text("حذف") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PosCustomersTab(
    customers: List<CustomerItem>,
    onAddClick: () -> Unit,
    onDeleteClick: (CustomerItem) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("العملاء (${customers.size})", fontWeight = FontWeight.Bold)
            Button(onClick = onAddClick) { Text("+ عميل") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(customers, key = { it.id }) { c ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(c.name, fontWeight = FontWeight.Bold)
                            Text("هاتف: ${c.phone.ifBlank { "-" }} | رصيد آجل: ${fmt(c.balance)}")
                        }
                        TextButton(onClick = { onDeleteClick(c) }) { Text("حذف") }
                    }
                }
            }
        }
    }
}

@Composable
fun PosInvoicesTab(
    invoices: List<InvoiceSummary>,
    onSelectInvoice: (InvoiceSummary) -> Unit
) {
    val salesSum = invoices.sumOf { it.total }
    val paidSum = invoices.sumOf { it.paid }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Text(
                "عدد الفواتير: ${invoices.size} | إجمالي المبيعات: ${fmt(salesSum)} | المحصل: ${fmt(paidSum)}",
                Modifier.padding(10.dp),
                fontWeight = FontWeight.Bold
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(invoices, key = { it.id }) { inv ->
                Card(Modifier.fillMaxWidth().clickable { onSelectInvoice(inv) }) {
                    Column(Modifier.padding(10.dp)) {
                        Text("فاتورة #${inv.id} — ${inv.customerName}", fontWeight = FontWeight.Bold)
                        Text("الصافي: ${fmt(inv.total)} | المدفوع: ${fmt(inv.paid)} | ${inv.createdAt}")
                    }
                }
            }
        }
    }
}

@Composable
fun PosSettingsTab(
    license: LicenseManager,
    backupMessage: String,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    var status by remember { mutableStateOf(license.checkStatus()) }
    var expiryInput by remember { mutableStateOf(LicenseConfig.LIFETIME_DATE) }
    var codeInput by remember { mutableStateOf("") }
    var licenseMsg by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("الترخيص الأوفلاين", fontWeight = FontWeight.Bold)
                Text("الحالة: ${status.message}")
                Text("معرف الجهاز: ${status.deviceId}")
                Text("المتبقي: ${status.daysRemaining} يوم | فواتير: ${status.invoiceCount} | أصناف: ${status.productCount}")

                OutlinedTextField(
                    value = expiryInput,
                    onValueChange = { expiryInput = it },
                    label = { Text("تاريخ الانتهاء (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    label = { Text("كود التفعيل") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val ok = license.activate(expiryInput, codeInput)
                        status = license.checkStatus()
                        licenseMsg = if (ok) "تم تفعيل الترخيص بنجاح" else "كود التفعيل غير صحيح"
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("تفعيل الترخيص") }
                if (licenseMsg.isNotBlank()) Text(licenseMsg)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("النسخ الاحتياطي المحلي (JSON)", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onExportBackup, modifier = Modifier.weight(1f)) { Text("تصدير نسخة") }
                    OutlinedButton(onClick = onImportBackup, modifier = Modifier.weight(1f)) { Text("استيراد نسخة") }
                }
                if (backupMessage.isNotBlank()) Text(backupMessage)
            }
        }
    }
}
