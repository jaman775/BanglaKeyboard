package com.newsflow.app.data.repository

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore

/**
 * Runs [work] for every item, starting them in order with at most one per lane.
 * An item still running after [patienceMs] hands its lane to the next one and carries on,
 * so a few slow websites cannot hold up all the others.
 * An item that only has to wait for another caller's work takes no lane ([needsLane] false).
 */
suspend fun <T, R> inLanes(items: List<T>, lanes: Semaphore, patienceMs: Long,
    needsLane: (T) -> Boolean = { true }, work: suspend (T) -> R): List<R> = coroutineScope {
    items.map { item ->
        val taken = needsLane(item)
        if (taken) lanes.acquire()
        val released = AtomicBoolean(!taken)
        fun release() { if (released.compareAndSet(false, true)) lanes.release() }
        val patience = launch { delay(patienceMs); release() }
        async(Dispatchers.IO) { work(item) }.also { job ->
            job.invokeOnCompletion { patience.cancel(); release() }
        }
    }.awaitAll()
}
