package com.ndipatri.iot.roboButton.activities

import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.widget.Toast
import com.cantrowitz.rxbroadcast.RxBroadcast
import com.ndipatri.iot.googleproximity.activities.RequirementsActivity
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.services.SystemStateService
import com.ndipatri.iot.roboButton.utils.apis.particle.ParticleCloudHelper
import io.reactivex.disposables.Disposable

open class RoboBaseActivity : RequirementsActivity() {

    private var userRequestTimeoutDisposable: Disposable? = null

    init {
        RBApplication.instance.graph.inject(this)
    }

    protected val isAutoModeEnabled: Boolean
        get() = RBApplication.instance.isAutoModeEnabled

    override fun onPause() {
        super.onPause()

        userRequestTimeoutDisposable?.dispose()
    }

    override fun shouldCheckBluetoothPermissions(): Boolean {
        return !RBApplication.isNoBluetoothFlavor
    }

    private fun registerForUserRequestTimeoutBroadcast(): Disposable {
        val filter = IntentFilter()
        filter.addAction(ParticleCloudHelper.USER_REQUEST_TIMEOUT)

        return RxBroadcast.fromLocalBroadcast(this, filter).subscribe { intent -> Toast.makeText(this@RoboBaseActivity, "Request Failed.  Try again.", Toast.LENGTH_SHORT).show() }
    }

    override fun failedToFulfillRequirements() {
        super.failedToFulfillRequirements()

        stopService(Intent(this, SystemStateService::class.java))
    }

    override fun successfullyFulfilledRequirements() {
        super.successfullyFulfilledRequirements()

        userRequestTimeoutDisposable = registerForUserRequestTimeoutBroadcast()

        // The idea here is we start our service in the foreground but we'll eventually
        // stop if we're found not to be in a geoFence...

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(Intent(this, SystemStateService::class.java))
        } else {
            // The understanding is that this service will soon promote itself to foreground
            startService(Intent(this, SystemStateService::class.java))
        }
    }
}
