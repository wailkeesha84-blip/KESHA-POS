package com.ky4a.kesha

import android.content.Context
import android.provider.Settings
import java.time.LocalDate
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object LicenseConfig {
    const val ENFORCE_LICENSE = false
    const val TRIAL_DAYS = 60
    const val LIFETIME_DATE = "9999-12-31"
    private const val HMAC_SECRET = "KESHA_POS_OFFLINE_SECRET_V1"
}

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

class LicenseManager(private val context: Context, private val db: KeshaDatabaseHelper) {
    private val prefs = context.getSharedPreferences("kesha_license_prefs", Context.MODE_PRIVATE)

    fun getDeviceId(): String {
        val raw = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "UNKNOWN_DEVICE"
        return hmacSha256(raw.uppercase()).take(12).uppercase()
    }

    fun generateActivationCode(expiryDate: String): String {
        val payload = "${getDeviceId()}|$expiryDate"
        return hmacSha256(payload).take(16).uppercase()
    }

    fun activate(expiryDate: String, code: String): Boolean {
        val expected = generateActivationCode(expiryDate.trim())
        if (code.trim().equals(expected, ignoreCase = true)) {
            prefs.edit()
                .putString("expiry_date", expiryDate.trim())
                .putString("activation_code", code.trim().uppercase())
                .apply()
            return true
        }
        return false
    }

    fun checkStatus(): LicenseStatus {
        val deviceId = getDeviceId()
        val today = LocalDate.now()
        val installStr = prefs.getString("install_date", null) ?: today.toString().also {
            prefs.edit().putString("install_date", it).apply()
        }
        val installDate = LocalDate.parse(installStr)
        val expiryStr = prefs.getString("expiry_date", null)
        val savedCode = prefs.getString("activation_code", null)
        val (invCount, prodCount) = db.getCounts()

        if (expiryStr != null && savedCode != null && savedCode.equals(generateActivationCode(expiryStr), true)) {
            val expDate = LocalDate.parse(expiryStr)
            val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, expDate)
            val valid = !today.isAfter(expDate)
            return LicenseStatus(
                deviceId = deviceId,
                isAllowed = valid || !LicenseConfig.ENFORCE_LICENSE,
                isActivated = valid,
                expiryDate = expiryStr,
                daysRemaining = daysLeft.coerceAtLeast(0),
                invoiceCount = invCount,
                productCount = prodCount,
                message = if (expiryStr == LicenseConfig.LIFETIME_DATE) "مفعل مدى الحياة" else if (valid) "مفعل حتى $expiryStr" else "انتهى الترخيص ($expiryStr)"
            )
        }

        val trialEnd = installDate.plusDays(LicenseConfig.TRIAL_DAYS.toLong())
        val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, trialEnd)
        val trialValid = !today.isAfter(trialEnd)
        return LicenseStatus(
            deviceId = deviceId,
            isAllowed = trialValid || !LicenseConfig.ENFORCE_LICENSE,
            isActivated = false,
            expiryDate = trialEnd.toString(),
            daysRemaining = daysLeft.coerceAtLeast(0),
            invoiceCount = invCount,
            productCount = prodCount,
            message = if (trialValid) "تجربة مجانية (${daysLeft.coerceAtLeast(0)} يوم متبقي)" else "انتهت فترة التجربة"
        )
    }

    private fun hmacSha256(data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(LicenseConfig.HMAC_SECRET.toByteArray(), "HmacSHA256"))
        return mac.doFinal(data.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
