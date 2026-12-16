package com.panduplus.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

private val Context.licenseStore by preferencesDataStore(name = "panduplus_license")

enum class UserTier {
    FREE,
    PRO
}

data class LicenseInfo(
    val email: String = "",
    val licenseKey: String = "",
    val tier: UserTier = UserTier.FREE
)

class LicenseManager(private val context: Context) {

    companion object {
        private const val SECRET_SALT = "PANDUPLUS_RAHSIA_2026_JANGAN_DEDAH"

        fun computeKey(email: String, tier: UserTier): String {
            val cleanEmail = email.trim().lowercase(Locale.US)
            val tierPrefix = tier.name
            val payload = "$cleanEmail:$tierPrefix".toByteArray(Charsets.UTF_8)

            val mac = Mac.getInstance("HmacSHA256")
            val secretKey = SecretKeySpec(SECRET_SALT.toByteArray(Charsets.UTF_8), "HmacSHA256")
            mac.init(secretKey)
            val hashBytes = mac.doFinal(payload)

            val hex = hashBytes.joinToString("") { "%02X".format(it) }
            val code = hex.substring(0, 12)
            return "$tierPrefix-${code.substring(0, 4)}-${code.substring(4, 8)}-${code.substring(8, 12)}"
        }

        fun verifyTier(email: String, inputKey: String): UserTier? {
            val cleanEmail = email.trim().lowercase(Locale.US)
            val normalizedKey = inputKey.trim().uppercase(Locale.US)
            if (cleanEmail.isEmpty()) return null
            if (normalizedKey.isEmpty()) return UserTier.FREE

            val expectedPro = computeKey(cleanEmail, UserTier.PRO)
            if (normalizedKey == expectedPro) return UserTier.PRO

            val expectedFree = computeKey(cleanEmail, UserTier.FREE)
            if (normalizedKey == expectedFree) return UserTier.FREE

            return null
        }
    }

    private val emailKey = stringPreferencesKey("user_email")
    private val keyString = stringPreferencesKey("user_license_key")

    val licenseFlow: Flow<LicenseInfo> = context.licenseStore.data.map { prefs ->
        val savedEmail = prefs[emailKey] ?: ""
        val savedKey = prefs[keyString] ?: ""
        val detectedTier = if (savedEmail.isNotBlank() && savedKey.isNotBlank()) {
            verifyTier(savedEmail, savedKey) ?: UserTier.FREE
        } else {
            UserTier.FREE
        }
        LicenseInfo(email = savedEmail, licenseKey = savedKey, tier = detectedTier)
    }

    suspend fun activateLicense(email: String, key: String): UserTier? {
        val verified = verifyTier(email, key) ?: return null
        context.licenseStore.edit { prefs ->
            prefs[emailKey] = email.trim().lowercase(Locale.US)
            prefs[keyString] = key.trim().uppercase(Locale.US)
        }
        return verified
    }

    suspend fun resetToFree() {
        context.licenseStore.edit { it.clear() }
    }
}
