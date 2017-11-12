package com.ndipatri.iot.roboButton.utils

import android.app.Activity
import android.app.Application
import android.os.Bundle

import io.reactivex.subjects.PublishSubject

class ApplicationWatcher(application: Application) : Application.ActivityLifecycleCallbacks {

    init {
        application.registerActivityLifecycleCallbacks(this)
    }

    private var activitiesStarted = 0
    private var activitiesStopped = 0

    val appStateChange = PublishSubject.create<APP_STATE>()

    enum class APP_STATE {
        BACKGROUND,
        FOREGROUND
    }

    override fun onActivityStarted(activity: Activity) {
        activitiesStarted++
        LOG.d("App is foregrounded!")

        appStateChange.onNext(APP_STATE.FOREGROUND)
    }

    override fun onActivityStopped(activity: Activity) {
        activitiesStopped++

        if (!activity.isChangingConfigurations && isBackgrounded()) {
            activitiesStopped = 0
            activitiesStarted = 0

            LOG.d("App is backgrounded!")

            appStateChange.onNext(APP_STATE.BACKGROUND)
        }
    }

    fun isBackgrounded() : Boolean {
        return activitiesStarted == activitiesStopped
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}

    companion object {
        private val LOG = RoboLogger(ApplicationWatcher::class.java)
    }
}

