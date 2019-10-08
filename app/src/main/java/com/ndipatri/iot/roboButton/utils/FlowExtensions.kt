package com.ndipatri.iot.roboButton.utils

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collect

/**
 * Props to Mathew Inger for help on on this.
 */
@ExperimentalCoroutinesApi
fun <T> Flow<T>.segment(size: Int): Flow<List<T>> = callbackFlow {
    var list = mutableListOf<T>()
    collect { value ->
        list.add(value)
        if (list.size == size) {
            offer(list)
            list = mutableListOf()
        }
    }
    if (list.isNotEmpty()) {
        offer(list)
    }
}

/**
 * Emits List<T> every so often.
 *
 * List isn't emitted until it has reached defined size.  If
 * 'interval' is greater than 'size', only the trailing 'size' collected events will be included
 * in returned List.
 *
 * @param size The size of the emitted List<T>
 * @param interval Number of events from source Flow collected before a List is emitted.
 */
@ExperimentalCoroutinesApi
fun <T> Flow<T>.segment(size: Int, interval: Int): Flow<List<T>> = callbackFlow {
    var list = mutableListOf<T>()
    var countSinceLastEmission = 0
    collect { value ->
        countSinceLastEmission++
        list.add(value)
        if (list.size == size && countSinceLastEmission == interval) {
            countSinceLastEmission  = 0
            offer(list.subList())
            list = mutableListOf()
        }
    }
    if (list.isNotEmpty()) {
        offer(list)
    }
}