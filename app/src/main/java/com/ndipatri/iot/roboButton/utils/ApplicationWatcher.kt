package com.ndipatri.iot.roboButton.utils

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.OnLifecycleEvent
import androidx.lifecycle.ProcessLifecycleOwner
import io.reactivex.subjects.PublishSubject

class ApplicationWatcher {

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : LifecycleObserver {
            @OnLifecycleEvent(Lifecycle.Event.ON_STOP)
            fun onBackground() {
                LOG.d("App is backgrounded!")

                currentState = APP_STATE.BACKGROUND
                appStateChange.onNext(currentState)
            }

            @OnLifecycleEvent(Lifecycle.Event.ON_START)
            fun onForeground() {
                LOG.d("App is foregrounded!")

                currentState = APP_STATE.FOREGROUND
                appStateChange.onNext(currentState)
            }
        })
    }

    val appStateChange = PublishSubject.create<APP_STATE>()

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

