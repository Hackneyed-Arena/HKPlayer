package com.hackneyed.hkplayer.data

import android.content.Context
import java.security.MessageDigest

/**
 * Optional app lock: a 4-digit PIN (stored as a salted hash) plus an optional
 * biometric unlock. The lock is enforced by the UI, not by encryption, which
 * is enough to keep casual eyes out of the library.
 */
class AppLockStore(context: Context) {

    data class Config(
        val enabled: Boolean,
        val pinSet: Boolean,
        val biometric: Boolean
    )

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var enabled: Boolean = prefs.getBoolean(KEY_ENABLED, false)
    private var biometric: Boolean = prefs.getBoolean(KEY_BIOMETRIC, false)

    fun config(): Config = Config(
        enabled = enabled && hasPin(),
        pinSet = hasPin(),
        biometric = biometric && hasPin()
    )

    fun isEnabled(): Boolean = enabled && hasPin()

    fun hasPin(): Boolean = prefs.getString(KEY_PIN_HASH, null) != null

    fun enable() {
        enabled = true
        prefs.edit().putBoolean(KEY_ENABLED, true).apply()
    }

    fun disable() {
        enabled = false
        biometric = false
        prefs.edit()
            .putBoolean(KEY_ENABLED, false)
            .putBoolean(KEY_BIOMETRIC, false)
            .apply()
    }

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val saltHex = salt.joinToString("") { "%02x".format(it) }
        prefs.edit()
            .putString(KEY_SALT, saltHex)
            .putString(KEY_PIN_HASH, hash(pin, salt))
            .apply()
    }

    fun verify(pin: String): Boolean {
        val saltHex = prefs.getString(KEY_SALT, null) ?: return false
        val expected = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = saltHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return MessageDigest.isEqual(
            hash(pin, salt).toByteArray(),
            expected.toByteArray()
        )
    }

    fun clearPin() {
        enabled = false
        biometric = false
        prefs.edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_SALT)
            .putBoolean(KEY_ENABLED, false)
            .putBoolean(KEY_BIOMETRIC, false)
            .apply()
    }

    fun setBiometricEnabled(value: Boolean) {
        biometric = value
        prefs.edit().putBoolean(KEY_BIOMETRIC, value).apply()
    }

    fun isBiometricEnabled(): Boolean = biometric

    private fun hash(pin: String, salt: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(pin.toByteArray())
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val PREFS_NAME = "hk_player_lock"
        const val KEY_ENABLED = "enabled"
        const val KEY_BIOMETRIC = "biometric"
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_SALT = "pin_salt"
    }
}
