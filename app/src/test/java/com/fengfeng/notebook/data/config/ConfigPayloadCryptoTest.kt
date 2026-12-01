package com.fengfeng.notebook.data.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 配置串解析的端到端校验：下面这串是用 `tools/gen_config.py` 真实生成的，
 * 两边算法（HKDF 参数、AAD、前缀、Base64 变体）只要有一处不一致就会失败。
 */
class ConfigPayloadCryptoTest {

    private val token =
        "FFNB:ypad50fgVlLK7j7oDnXLWBTLo3lQJGelQQXLLw3Uwar7ZAQAmL5boEhrJULONG_mTcBtZw8UI67ZiDgrLGegYgAeQSv-PL" +
            "TVC1E8GNn3DeM4IA2l1GhROza5b0jkFrP-evA2WnfWO8YRRCf4wSMtl2mxY3r1Z4OuiH7ynY__TTnU_0pFFcC-XosmgQ9r0u0" +
            "2QsOtoOIYGY90W-99qMCfS_Vh8ZBKZMQgotM_jSS2WQavIVC7dPxjl3t9R2eJmnbFK8Sp-d_Xq48xLnYDyibpdpJAsSKWeBCYs" +
            "2Vj5N45BYoWa2QLr9N9A4TVfAGfbx_ttOxWnrMONfMz8jOLHiTx8heGJ36aIHsNHLDcqioqUZGga5SIylfoRdFkAHNz_VG-2sI" +
            "2FEB8-BuLvQ7HafVRh0YE88cLU_D6j5zeaR7QNgVLpL91bkgH46fv-jI2244SKEYpDd0RpOgdr_0jtVulWieWoyiBI_Xy1UPiD" +
            "ysnIFwvePPlH75Oy63IPrXXnHRYZTzgptnvsZAbLjIsTp734iQNsYD0h2vjIT22Y7uhx6rqRGIYh5WJx9BxtEgBRJ1RGPfcPYB" +
            "Yh8KjnVLIr0bmt2oLtVJF9Vg2jfIahJv6xMQ"

    @Test
    fun `解出的字段与生成时一致`() {
        val parsed = ConfigPayloadCrypto.decrypt(token)
        assertNotNull("配置串应能解密", parsed)
        requireNotNull(parsed)

        assertEquals("3", parsed["v"])
        assertEquals("cli_test000000000", parsed["app_id"])
        assertEquals("secret_test_value", parsed["app_secret"])
        assertEquals("TestAppToken00000001", parsed["app_token"])
        assertEquals("tblTestLedger0001", parsed["ledger_table_id"])
        assertEquals("tblTestFish000001", parsed["fish_table_id"])
        assertEquals("tblTestFishSpec01", parsed["fish_species_table_id"])
        assertEquals("应包含 8 张表的 table_id", 8, parsed.keys.count { it.endsWith("_table_id") })
    }

    @Test
    fun `被改动过的配置串解析失败`() {
        assertNull(ConfigPayloadCrypto.decrypt(token.dropLast(6) + "AAAAAA"))
    }

    @Test
    fun `前缀不对直接返回 null`() {
        assertNull(ConfigPayloadCrypto.decrypt("RCF2:abcdefghijklmnop"))
        assertNull(ConfigPayloadCrypto.decrypt(""))
        assertNull(ConfigPayloadCrypto.decrypt("FFNB:"))
    }
}
