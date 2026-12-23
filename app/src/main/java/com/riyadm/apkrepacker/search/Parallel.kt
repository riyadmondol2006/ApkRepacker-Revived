package com.riyadm.apkrepacker.search

import com.riyadm.apkrepacker.utils.WorkerThreads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

/**
 * Runs [action] for every item on up to [WorkerThreads.count] background threads. A free thread
 * takes the next item, so a huge file doesn't hold up the others, and items are started in order.
 * Cancellation is checked between items; [action] can check more often with [ensureActive]. The
 * first exception stops the rest and is thrown.
 */
internal suspend fun <T> List<T>.forEachParallel(action: CoroutineScope.(index: Int, item: T) -> Unit) = coroutineScope {
    val next = AtomicInteger()
    repeat(minOf(WorkerThreads.count(), size)) {
        launch(Dispatchers.IO) {
            while (true) {
                ensureActive()
                val index = next.getAndIncrement()
                if (index >= size) break
                action(index, get(index))
            }
        }
    }
}
