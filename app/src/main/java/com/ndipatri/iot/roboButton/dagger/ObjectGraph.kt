package com.ndipatri.iot.roboButton.dagger

import android.content.Context
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.activities.MainActivity
import com.ndipatri.iot.roboButton.activities.RoboBaseActivity
import com.ndipatri.iot.roboButton.activities.ViewNearbyBeaconsActivity
import com.ndipatri.iot.roboButton.fragments.*
import com.ndipatri.iot.roboButton.fragments.viewmodels.*
import com.ndipatri.iot.roboButton.providers.beacon.impl.BeaconDiscoveryProviderImpl
import com.ndipatri.iot.roboButton.providers.beacon.impl.BluetoothProviderImpl
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BeaconDiscoveryProvider
import com.ndipatri.iot.roboButton.services.SystemStateService
import com.ndipatri.iot.roboButton.utils.ApplicationWatcher
import com.ndipatri.iot.roboButton.utils.NotificationGenerator
import dagger.Component
import javax.inject.Singleton

@Singleton
@Component(modules = arrayOf(RBModule::class))
interface ObjectGraph {

    fun inject(thingy: BeaconDiscoveryProviderImpl)

    fun inject(thingy: RBApplication)

    fun inject(thingy: ButtonsFragment)
    fun inject(thingy: BeaconStatusFragment)
    fun inject(thingy: GeoMapFragment)

    fun inject(thingy: ButtonDetailsDialogFragment)
    fun inject(thingy: BeaconDetailsDialogFragment)
    fun inject(thingy: ViewNearbyBeaconsActivity)
    fun inject(thingy: RoboBaseActivity)

    fun inject(thingy: SystemStateService)

    fun inject(thingy: MainActivity)

    fun inject(thingy: BluetoothProviderImpl)

    fun inject(thingy: BeaconDiscoveryProvider)

    fun inject(thingy: NotificationGenerator)

    fun inject(thingy: BeaconStatusFragmentViewModel)

    fun inject(thingy: BeaconDetailsDialogFragmentViewModel)

    fun inject(thingy: ButtonDetailsDialogFragmentViewModel)

    fun inject(thingy: ButtonsFragmentViewModel)

    fun inject(thingy: GeoMapFragmentViewModel)

    fun getApplicationWatcher(): ApplicationWatcher

    object Initializer {
        fun init(context: Context): ObjectGraph {
            return DaggerObjectGraph.builder().rBModule(RBModule(context)).build()
        }
    }
}
