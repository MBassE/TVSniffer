package com.example.tvsniffer.capture
import com.example.tvsniffer.data.model.SessionEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
/** In-memory mirror for UI; Room is the persistent copy. */
object CaptureStore {
    private val _running = MutableStateFlow(false); val running: StateFlow<Boolean> = _running
    private val _sessions = MutableStateFlow<List<SessionEntity>>(emptyList()); val sessions: StateFlow<List<SessionEntity>> = _sessions
    fun setRunning(v: Boolean) { _running.value = v }
    fun add(s: SessionEntity) { _sessions.value = (listOf(s) + _sessions.value).take(500) }
    fun clear() { _sessions.value = emptyList() }
}
