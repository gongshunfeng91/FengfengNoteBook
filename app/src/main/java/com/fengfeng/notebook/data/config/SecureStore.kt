package com.fengfeng.notebook.data.config

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 敏感值本地加密存储（app_secret / 手机号）。
 *
 * 用 AndroidKeyStore 里的 AES-256 密钥做 GCM 加解密：
 *  - 密钥由系统 TEE/StrongBox 保护，无法导出
 *  - 密文形如 `base64(nonce || ciphertext || tag)`
 *
 * 刻意不用 AndroidX Security（EncryptedSharedPreferences）——该库已停止维护。
 */
class SecureStore(context: Context) {

    private val alias = "fengfengnote_master_key"

    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun getOrCreateKey(): SecretKey {
        (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    /** 明文 → 密文。空串原样返回，避免无意义加密。 */
    fun encrypt(plain: String?): String {
        if (plain.isNullOrEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val blob = cipher.iv + sealed
            Base64.encodeToString(blob, Base64.NO_WRAP)
        } catch (e: Exception) {
            // 加密失败不能把明文落盘，返回空让上层感知
            ""
        }
    }

    /** 密文 → 明文。解不开时返回空串（例如换机、恢复备份后密钥丢失）。 */
    fun decrypt(encrypted: String?): String {
        if (encrypted.isNullOrEmpty()) return ""
        return try {
            val blob = Base64.decode(encrypted, Base64.NO_WRAP)
            if (blob.size <= NONCE_LEN) return ""
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(128, blob.copyOfRange(0, NONCE_LEN)),
            )
            String(cipher.doFinal(blob.copyOfRange(NONCE_LEN, blob.size)), Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val NONCE_LEN = 12
    }
}
