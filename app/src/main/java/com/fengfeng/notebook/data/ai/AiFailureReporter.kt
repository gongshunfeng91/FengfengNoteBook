package com.fengfeng.notebook.data.ai

import com.fengfeng.notebook.notification.NotificationService
import javax.inject.Inject

interface AiFailureReporter {
    val forwardToFeishu: Boolean get() = false
    suspend fun report(title: String, message: String)
}

class AppAiFailureReporter @Inject constructor(
    private val notifications: NotificationService,
) : AiFailureReporter {
    override val forwardToFeishu: Boolean = false

    override suspend fun report(title: String, message: String) {
        notifications.record(title, message, isError = true, forward = false)
    }
}
