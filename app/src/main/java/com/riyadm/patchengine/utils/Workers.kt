package com.riyadm.patchengine.utils

import com.riyadm.apkrepacker.utils.WorkerThreads
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicReferenceArray
import kotlin.concurrent.thread

/**
 * [work] for every item on [WorkerThreads.count] threads (storage latency is what a patch waits
 * for), with the results in the order of the items. Returns only when every thread is done, even
 * when the caller is interrupted: nothing may still write into the project afterwards. The first
 * failure of [work] stops the rest and is thrown here.
 */
internal fun <T, R> List<T>.mapOnWorkers(work: (T) -> R): List<R> {
    val threads = minOf(WorkerThreads.count(), size)
    if (threads <= 1) return map(work)

    val results = AtomicReferenceArray<R>(size)
    val next = AtomicInteger()
    val failure = AtomicReference<Throwable?>()
    val workers = ArrayList<Thread>(threads)
    try {
        repeat(threads) { number ->
            workers += thread(name = "patch-worker-$number") {
                try {
                    while (failure.get() == null) {
                        val index = next.getAndIncrement()
                        if (index >= size) break
                        results.set(index, work(this[index]))
                    }
                } catch (t: Throwable) {
                    failure.compareAndSet(null, t)
                }
            }
        }
    } catch (e: OutOfMemoryError) {
        // No memory for another thread: the ones that started do all the work.
        if (workers.isEmpty()) throw e
    }
    workers.forEach { it.joinFully() }
    failure.get()?.let { throw it }
    return List(size) { results.get(it) }
}

/** Waits for the thread's end and keeps an interruption for later. */
private fun Thread.joinFully() {
    var interrupted = false
    while (true) {
        try {
            join()
            break
        } catch (_: InterruptedException) {
            interrupted = true
        }
    }
    if (interrupted) Thread.currentThread().interrupt()
}
