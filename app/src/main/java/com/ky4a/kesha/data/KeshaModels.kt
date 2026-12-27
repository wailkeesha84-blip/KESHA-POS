package com.ky4a.kesha.data

data class ProductGroup(
    val groupingId: Long = 0,
    val groupingName: String
)

data class ProductItem(
    val productId: Long = 0,
    val name: String,
    val description: String = "",
    val price: Double,
    val quantity: Double = 0.0,
    val groupingId: Long? = 1L,
    val imagePath: String = "",
    val status: Int = 1
)

data class CustomerItem(
    val customerId: Long = 0,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val balance: Double = 0.0
)

data class CartLine(
    val product: ProductItem,
    val qty: Double
)

data class InvoiceSummary(
    val invoiceNo: String,
    val date: String,
    val type: String,
    val total: Double,
    val paid: Double,
    val remaining: Double,
    val itemsCount: Int
)

data class ShopSettings(
    val shopName: String = "KESHA POS",
    val currency: String = "ج.م"
)
