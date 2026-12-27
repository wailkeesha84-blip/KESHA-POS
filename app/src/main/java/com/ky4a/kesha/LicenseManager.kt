package com.ky4a.kesha

import android.content.Context
import android.provider.Settings

data class LicenseStatus(
    val deviceId: String,
    val isAllowed: Boolean,
    val isActivated: Boolean,
    val expiryDate: String?,
    val daysRemaining: Long,
    val invoiceCount: Int,
    val productCount: Int,
    val message: String
)

class LicenseManager(
    private val context: Context,
    private val db: KeshaDatabaseHelper
) {
    fun getDeviceId(): String {
        return Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?.uppercase()
            ?: "OPEN-DEVICE"
    }

    fun checkStatus(): LicenseStatus {
        val (invCount, prodCount) = db.getCounts()
        return LicenseStatus(
            deviceId = getDeviceId(),
            isAllowed = true,
            isActivated = true,
            expiryDate = null,
            daysRemaining = 0,
            invoiceCount = invCount,
            productCount = prodCount,
            message = "نسخة مفتوحة (بدون قيود أو أكواد)"
        )
    }
}
