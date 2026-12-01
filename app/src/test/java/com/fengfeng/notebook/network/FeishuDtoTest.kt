package com.fengfeng.notebook.network

import com.fengfeng.notebook.network.dto.RecordBatchDeleteData
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class FeishuDtoTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun batchDeleteResponseParsesRecordObjects() {
        // 飞书真实返回：records 是对象数组，不是字符串数组
        val raw = """{"records":[{"deleted":true,"record_id":"reczz28gDQKNYsHF"}]}"""
        val data = json.decodeFromString<RecordBatchDeleteData>(raw)
        assertEquals(1, data.records.size)
        assertEquals("reczz28gDQKNYsHF", data.records.single().recordId)
    }

    @Test
    fun batchDeleteResponseToleratesMissingFields() {
        val data = json.decodeFromString<RecordBatchDeleteData>("""{"records":[{}]}""")
        assertEquals("", data.records.single().recordId)
    }
}
