package com.fengfeng.notebook.ui.voice

enum class ReleaseAction { SEND, CANCEL, TRANSCRIBE }

fun resolveReleaseAction(dragX: Float, threshold: Float): ReleaseAction = when {
    dragX <= -threshold -> ReleaseAction.CANCEL
    dragX >= threshold -> ReleaseAction.TRANSCRIBE
    else -> ReleaseAction.SEND
}
