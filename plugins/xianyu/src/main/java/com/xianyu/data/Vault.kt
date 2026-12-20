package com.xianyu.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 用 Android Keystore 里的 AES/GCM 密钥加密插件私有目录里的敏感值
 * （接入令牌、服务端模型 Key 副本）。密文格式：`base64(iv):base64(ciphertext)`。
 */
class Vault(context: Context) {
    private val appContext = context.applicationContext

    private fun prefs() = appContext.getSharedPreferences(PREF, 0)

    private fun secretKey(): SecretKey {
        val ks = java.security.KeyStore.getInstance(ANDROID_KS).apply { load(null) }
        val existing = ks.getEntry(KEY_ALIAS, null)
        if (existing is java.security.KeyStore.SecretKeyEntry) return existing.secretKey
        val generator = KeyGenerator.getInstance("AES", ANDROID_KS)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    fun save(name: String, plain: String?): Boolean {
        if (plain.isNullOrBlank()) {
            prefs().edit().remove(name).apply()
            return true
        }
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val ct = Base64.encodeToString(cipher.doFinal(plain.toByteArray(StandardCharsets.UTF_8)), Base64.NO_WRAP)
            prefs().edit().putString(name, "$iv:$ct").apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun read(name: String): String {
        return try {
            val stored = prefs().getString(name, null)
            if (stored.isNullOrEmpty() || !stored.contains(":")) return ""
            val parts = stored.split(":", limit = 2)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey(),
                GCMParameterSpec(GCM_TAG_BITS, Base64.decode(parts[0], Base64.NO_WRAP))
            )
            String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    fun clear() {
        prefs().edit().clear().apply()
    }

    companion object {
        const val ANDROID_KS = "AndroidKeyStore"
        const val KEY_ALIAS = "xianyu_plugin_vault"
        const val PREF = "xianyu_vault"
        const val GCM_TAG_BITS = 128
    }
}
