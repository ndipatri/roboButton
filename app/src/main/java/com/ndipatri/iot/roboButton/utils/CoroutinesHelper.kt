package com.ndipatri.iot.roboButton.utils

import kotlinx.coroutines.channels.ConflatedBroadcastChannel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Props to Mathew Inger for help on on this.

class SharedResultSuspendFunction<T>(val block: suspend () -> T) {
    val checkMutex = Mutex(false)
    val execMutex = Mutex(false)

    lateinit var channel: ConflatedBroadcastChannel<T>

    suspend fun execute(): T {
        val shouldExecute = checkMutex.withLock {
            if (!execMutex.isLocked) {
                execMutex.lock()
                channel = ConflatedBroadcastChannel()
                true
            } else {
                false
            }
        }
        if (shouldExecute) {
            try {
                channel.offer(block())
            } catch (t: Throwable) {
                channel.close(t)
            } finally {
                execMutex.unlock()
            }
        }
        return channel.openSubscription().receive()
    }
}