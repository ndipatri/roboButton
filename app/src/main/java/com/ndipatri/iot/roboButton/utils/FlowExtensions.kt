package com.ndipatri.iot.roboButton.utils

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.count

// Props to Mathew Inger for help on on this.

/**
 * Emits List<T> every so often.
 *
 * @param count The number of samples collected before this Flow emits
 *              a list.
 */

@ExperimentalCoroutinesApi
fun <T> Flow<T>.slidingWindowWithNoMemory(count: Int): Flow<List<T>> =
        slidingWindowWithMemory(count, count)

/**
 * Emits List<T> every so often.
 *
 * @param count The size of the emitted List<T>
 * @param skip Number of events from source Flow collected before a List is emitted.
 */
@ExperimentalCoroutinesApi
fun <T> Flow<T>.slidingWindowWithMemory(count: Int, skip: Int): Flow<List<T>> = callbackFlow {
    var list = mutableListOf<T>()
    var skipCount = 0
    collect { value ->
        list.add(value)

        if (list.size == count) {
            offer(ArrayList(list))

        } else if (list.size > count) {
            // constrain list to constant size
            list.removeAt(0)

            skipCount++

            if (skipCount >= skip) {
                skipCount = 0
                offer(ArrayList(list))
            }
        }
    }

    //cleanup..above collect {} will exit when flow is done
    if (list.isNotEmpty()) {

        // clear out unused memory
        for (i in 1..skip-skipCount) {
            list.removeAt(0)
        }
        offer(list)
    }
}
