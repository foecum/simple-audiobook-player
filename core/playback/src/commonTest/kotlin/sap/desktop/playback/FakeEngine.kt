package sap.desktop.playback

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/** Records what the player asks of the engine and lets tests send events back. */
class FakeEngine : AudioEngine {
    private val flow =
        MutableSharedFlow<EngineEvent>(
            extraBufferCapacity = 64,
            onBufferOverflow = BufferOverflow.SUSPEND,
        )
    override val events: Flow<EngineEvent> = flow

    val calls = mutableListOf<String>()
    val volumes = mutableListOf<Int>()
    val rates = mutableListOf<Float>()
    var lastId = 0L
        private set

    override fun start(
        path: String,
        startMs: Long,
    ): Long {
        calls += "start $path @$startMs"
        return ++lastId
    }

    override fun resume() {
        calls += "resume"
    }

    override fun pause() {
        calls += "pause"
    }

    override fun seekTo(timeMs: Long) {
        calls += "seek $timeMs"
    }

    override fun setRate(rate: Float) {
        rates += rate
    }

    override fun setVolume(percent: Int) {
        volumes += percent
    }

    override fun stop() {
        calls += "stop"
    }

    override fun close() {
        calls += "close"
    }

    fun time(
        ms: Long,
        id: Long = lastId,
    ) = check(flow.tryEmit(EngineEvent.TimeChanged(id, ms)))

    fun ended(id: Long = lastId) = check(flow.tryEmit(EngineEvent.Ended(id)))

    fun failed(
        message: String,
        id: Long = lastId,
    ) = check(flow.tryEmit(EngineEvent.Failed(id, message)))
}
