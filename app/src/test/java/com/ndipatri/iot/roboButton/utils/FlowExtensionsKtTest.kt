package com.ndipatri.iot.roboButton.utils

import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runBlockingTest
import org.junit.Assert.assertEquals
import org.junit.Test

class FlowExtensionsKtTest {

    @Test
    fun `sliding window of size 2 with a memory of 1`() {
        runBlocking {

            val flow = flowOf(1, 2, 3, 4, 5, 6, 7)
            var flow2 = flow.slidingWindowWithMemory(2, 1)

            var testIndex = 0

            flow2.collect {
                when (++testIndex) {
                    1 -> assertEquals(listOf(1,2), it)
                    2 -> assertEquals(listOf(2,3), it)
                    3 -> assertEquals(listOf(3,4), it)
                    4 -> assertEquals(listOf(4,5), it)
                    5 -> assertEquals(listOf(5,6), it)
                }

            }
        }
    }

    @Test
    fun `sliding window of size 2 with no memory`() {
        runBlocking {

            val flow = flowOf(1, 2, 3, 4, 5, 6, 7)
            var flow2 = flow.slidingWindowWithNoMemory(2)

            var testIndex = 0

            flow2.collect {
                when (++testIndex) {
                    1 -> assertEquals(listOf(1,2), it)
                    2 -> assertEquals(listOf(3,4), it)
                    3 -> assertEquals(listOf(5,6), it)
                    4 -> assertEquals(listOf(7), it)
                }
            }
        }
    }
}