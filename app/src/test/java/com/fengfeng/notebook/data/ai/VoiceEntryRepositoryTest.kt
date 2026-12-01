package com.fengfeng.notebook.data.ai

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceEntryRepositoryTest {

    private val ledger = ParsedEntry.Ledger("支出", "餐饮", 10.0, 0L)
    private val exercise = ParsedEntry.Exercise("跑步", 30, 0L)

    @Test
    fun resolverDistinguishesSingleAndMulti() {
        assertEquals(VoicePlan.Single(ledger), VoicePlanResolver.resolve(listOf(ledger)))
        assertTrue(VoicePlanResolver.resolve(listOf(ledger, exercise)) is VoicePlan.Multi)
    }

    @Test
    fun saveContinuesAfterOneFailureAndReportsLocally() = runBlocking {
        val reporter = FakeReporter()
        val repository = VoiceEntryRepository(
            writer = { entry ->
                if (entry is ParsedEntry.Exercise) Result.failure(IllegalStateException("写入失败"))
                else Result.success(Unit)
            },
            reporter = reporter,
        )

        val summary = repository.save(listOf(ledger, exercise))

        assertEquals(1, summary.saved)
        assertEquals(1, summary.failed)
        assertEquals(1, reporter.messages.size)
        assertFalse(reporter.forwardToFeishu)
    }

    private class FakeReporter : AiFailureReporter {
        override val forwardToFeishu: Boolean = false
        val messages = mutableListOf<String>()

        override suspend fun report(title: String, message: String) {
            messages += message
        }
    }
}
