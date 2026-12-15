package com.smmten.app

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * App preferences. Plain prefs hold UI state (theme, currency,
 * inbox). Secrets (panel session cookies, API key) go through
 * [SecureStore]: AES-256-GCM with a key that never leaves the
 * Android KeyStore. No credential is ever hardcoded or logged.
 */
object Store {
    private const val PREFS = "smmten"
    fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun get(ctx: Context, key: String, def: String = ""): String =
        prefs(ctx).getString(key, def) ?: def

    fun put(ctx: Context, key: String, value: String) =
        prefs(ctx).edit().putString(key, value).apply()

    fun getBool(ctx: Context, key: String, def: Boolean = false): Boolean =
        prefs(ctx).getBoolean(key, def)

    fun putBool(ctx: Context, key: String, value: Boolean) =
        prefs(ctx).edit().putBoolean(key, value).apply()

    fun getInt(ctx: Context, key: String, def: Int = 0): Int =
        prefs(ctx).getInt(key, def)

    fun putInt(ctx: Context, key: String, value: Int) =
        prefs(ctx).edit().putInt(key, value).apply()

    fun remove(ctx: Context, vararg keys: String) {
        val e = prefs(ctx).edit()
        keys.forEach { e.remove(it) }
        e.apply()
    }
}

object SecureStore {
    private const val PREFS = "smmten_secure"
    private const val ALIAS = "smmten_store_key"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun put(ctx: Context, name: String, value: String) {
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val iv = cipher.iv
            val ct = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val packed = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(ct, Base64.NO_WRAP)
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(name, packed).apply()
        } catch (_: Exception) {
            // KeyStore unavailable: never fall back to plaintext secrets.
        }
    }

    fun get(ctx: Context, name: String): String {
        val packed = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(name, null) ?: return ""
        return try {
            val parts = packed.split(":", limit = 2)
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    fun remove(ctx: Context, vararg names: String) {
        val e = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        names.forEach { e.remove(it) }
        e.apply()
    }
}
