package com.fengfeng.notebook.ui.voice

import androidx.lifecycle.ViewModel
import com.fengfeng.notebook.data.ai.VoiceDraft
import com.fengfeng.notebook.data.ai.VoiceDraftDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class VoiceDraftViewModel @Inject constructor(
    private val dispatcher: VoiceDraftDispatcher,
) : ViewModel() {
    val draft: StateFlow<VoiceDraft?> = dispatcher.draft

    fun consume() = dispatcher.consume()
}
