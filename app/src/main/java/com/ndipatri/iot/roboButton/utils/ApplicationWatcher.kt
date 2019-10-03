package com.ndipatri.iot.roboButton.utils

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.OnLifecycleEvent
import androidx.lifecycle.ProcessLifecycleOwner
import io.reactivex.subjects.PublishSubject
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.channels.BroadcastChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class ApplicationWatcher {

    private val appLifecycleChannel = BroadcastChannel<APP_STATE>(1)

    init {
        LOG.d("Initializing ApplicationWatcher")

        ProcessLifecycleOwner.get().lifecycle.addObserver(object : LifecycleObserver {
            @OnLifecycleEvent(Lifecycle.Event.ON_STOP)
            fun onBackground() {
                LOG.d("App is backgrounded!")

                updateCurrentStateAndEmitEvent(APP_STATE.BACKGROUND)
            }

            @OnLifecycleEvent(Lifecycle.Event.ON_START)
            fun onForeground() {
                LOG.d("App is foregrounded!")

                updateCurrentStateAndEmitEvent(APP_STATE.FOREGROUND)
            }

            fun updateCurrentStateAndEmitEvent(_currentState: APP_STATE) {
                // the containing class, GeoFenceScanner is alive for the entire lifetime of this
                // Android application
                currentState = _currentState
                GlobalScope.launch {
                    appLifecycleChannel.send(currentState)
                }
            }
        })
    }

    // only emit if change from previous value
    val appStateChange: Flow<APP_STATE>
        get() = appLifecycleChannel.asFlow().distinctUntilChanged()

    private var currentState = APP_STATE.BACKGROUND

    val isBackgrounded: Boolean
        get() = currentState == APP_STATE.BACKGROUND

    enum class APP_STATE {
        BACKGROUND,
        FOREGROUND
    }

    companion object {
        private val LOG = RoboLogger(ApplicationWatcher::class.java)
    }
}

