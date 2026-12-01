package com.fengfeng.notebook.ui.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceGestureTest {

    @Test
    fun resolveReleaseActionUsesDragThreshold() {
        assertEquals(ReleaseAction.CANCEL, resolveReleaseAction(-120f, 80f))
        assertEquals(ReleaseAction.TRANSCRIBE, resolveReleaseAction(120f, 80f))
        assertEquals(ReleaseAction.SEND, resolveReleaseAction(10f, 80f))
    }
}
