package com.fengfeng.notebook.data.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.ByteArrayOutputStream
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 配置串解密，与 `tools/gen_config.py` 的加密逻辑一一对应。
 *
 * 格式：`FFNB:` + base64url(nonce 12 字节 + AES-GCM 密文与 tag)
 * 密钥派生：HKDF-SHA256(ikm = CONFIG_SALT, salt = "fengfeng-notebook-config",
 *          info = "aes-256-gcm-key", len = 32)，AAD = "FFNB"
 *
 * 注意：这属于「混淆」而非强加密——同一份密钥在脚本与 APK 里都有，
 * 反编译能拿到。它的目的是避免配置明文出现在聊天记录/截图里。
 * `gen_config.py` 里的这两个派生参数一旦改动，这里必须同步改。
 */
object ConfigPayloadCrypto {

    private const val PREFIX = "FFNB:"

    /** 与 gen_config.py 的 CONFIG_SALT 完全一致 */
    private const val CONFIG_SALT = "842bb59dcdfd84fa3c36682dd23b989d695e6056392913178dc2d19e3c28ad13"

    /** 与 gen_config.py 的 HKDF_HASH_SALT / HKDF_INFO 一致 */
    private const val HKDF_SALT = "fengfeng-notebook-config"
    private const val HKDF_INFO = "aes-256-gcm-key"
    private const val AAD = "FFNB"

    private const val KEY_BYTES = 32
    private const val GCM_TAG_BITS = 128

    private val json = Json { ignoreUnknownKeys = true }

    /** 看起来像配置串就返回 true（用于按钮可用状态） */
    fun looksLikePayload(text: String): Boolean =
        text.trim().startsWith(PREFIX) && text.trim().length > PREFIX.length + 16

    /**
     * 解析配置串。
     * @return 键值对（`v` / `app_id` / `app_secret` / `app_token` / 8 个 `*_table_id`）；
     *         格式不对、被改动或密钥不匹配都返回 null
     */
    fun decrypt(text: String): Map<String, String>? {
        val raw = text.trim()
        if (!looksLikePayload(raw)) return null

        return runCatching {
            val body = raw.removePrefix(PREFIX)
            val padded = body + "=".repeat((4 - body.length % 4) % 4)
            val blob = Base64.getUrlDecoder().decode(padded)

            // nonce(12) + ciphertext + tag(16)
            require(blob.size > 12 + 16) { "内容长度异常" }

            val nonce = blob.copyOfRange(0, 12)
            val sealed = blob.copyOfRange(12, blob.size)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(deriveKey(), "AES"),
                GCMParameterSpec(GCM_TAG_BITS, nonce),
            )
            cipher.updateAAD(AAD.toByteArray(Charsets.UTF_8))

            val plain = cipher.doFinal(sealed).toString(Charsets.UTF_8)
            val root = json.parseToJsonElement(plain).jsonObject

            root.mapNotNull { (key, value) ->
                val text = (value as? JsonPrimitive)?.content ?: return@mapNotNull null
                key to text
            }.toMap()
        }.getOrNull()
    }

    // ─────────── HKDF-SHA256 ───────────

    private fun deriveKey(): ByteArray {
        val ikm = CONFIG_SALT.toByteArray(Charsets.UTF_8)
        val salt = HKDF_SALT.toByteArray(Charsets.UTF_8)
        val info = HKDF_INFO.toByteArray(Charsets.UTF_8)

        // extract：PRK = HMAC(salt, ikm)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)

        // expand
        val out = ByteArrayOutputStream()
        var block = ByteArray(0)
        var counter = 1
        while (out.size() < KEY_BYTES) {
            val expand = Mac.getInstance("HmacSHA256")
            expand.init(SecretKeySpec(prk, "HmacSHA256"))
            expand.update(block)
            expand.update(info)
            expand.update(counter.toByte())
            block = expand.doFinal()
            out.write(block)
            counter++
        }
        return out.toByteArray().copyOf(KEY_BYTES)
    }

    /** 供调试：把解析结果拼成一行可读文本 */
    fun describe(payload: Map<String, String>): String = buildString {
        append("v=").append(payload["v"] ?: "?")
        append("，应用 ").append(payload["app_id"]?.take(12) ?: "?")
        append("…，表 ID ").append(
            payload.keys.count { it.endsWith("_table_id") }
        ).append(" 个")
    }

}
