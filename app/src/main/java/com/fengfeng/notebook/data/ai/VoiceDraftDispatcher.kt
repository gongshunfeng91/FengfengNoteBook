package com.fengfeng.notebook.data.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceDraftDispatcher @Inject constructor() {
    private val _draft = MutableStateFlow<VoiceDraft?>(null)
    val draft: StateFlow<VoiceDraft?> = _draft.asStateFlow()

    fun emit(value: VoiceDraft) {
        _draft.value = value
    }

    fun consume() {
        _draft.value = null
    }
}
