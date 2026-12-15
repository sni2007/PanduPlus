package com.panduplus.auto.license

import android.content.Context
import android.os.Build
import android.util.Patterns
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class LicenseManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("panduplus_license", Context.MODE_PRIVATE)
    private val SECRET_KEY = "KUNCIRAHSIA_PANDUPLUS_EMAIL_MODEL_2026"

    fun getDeviceType(): String {
        val brand = Build.MANUFACTURER.trim()
        val model = Build.MODEL.trim()
        return if (model.startsWith(brand, ignoreCase = true)) model else "$brand $model"
    }

    fun computeExpectedCode(email: String, deviceType: String = getDeviceType()): String {
        val cleanEmail = email.lowercase().trim()
        val cleanDevice = deviceType.lowercase().trim()
        val payload = "$cleanEmail|$cleanDevice"

        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(SECRET_KEY.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val hex = mac.doFinal(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02X".format(it) }
        return "PND-${hex.substring(0, 4)}-${hex.substring(4, 8)}"
    }

    fun activateLicense(inputEmail: String, inputCode: String): Boolean {
        val cleanEmail = inputEmail.lowercase().trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) return false

        val expected = computeExpectedCode(cleanEmail, getDeviceType())
        val isValid = inputCode.uppercase().trim() == expected
        if (isValid) {
            prefs.edit()
                .putBoolean("is_pro", true)
                .putString("registered_email", cleanEmail)
                .putString("registered_device", getDeviceType())
                .putString("code", expected)
                .apply()
        }
        return isValid
    }

    fun isPro(): Boolean = prefs.getBoolean("is_pro", false)
    fun getRegisteredEmail(): String = prefs.getString("registered_email", "") ?: ""
}
