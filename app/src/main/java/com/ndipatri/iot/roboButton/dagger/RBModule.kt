package com.ndipatri.iot.roboButton.dagger

import android.content.Context
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.providers.beacon.impl.BeaconDiscoveryProviderImpl
import com.ndipatri.iot.roboButton.providers.beacon.impl.BluetoothProviderImpl
import com.ndipatri.iot.roboButton.providers.beacon.impl.StubBeaconDiscoveryProviderImpl
import com.ndipatri.iot.roboButton.providers.beacon.impl.StubBluetoothProviderImpl
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BeaconDiscoveryProvider
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BluetoothProvider
import com.ndipatri.iot.roboButton.utils.ApplicationWatcher
import com.ndipatri.iot.roboButton.utils.GeoFenceScanner
import com.ndipatri.iot.roboButton.utils.MotionDetector
import com.ndipatri.iot.roboButton.utils.NotificationGenerator
import com.ndipatri.iot.roboButton.utils.apis.particle.ParticleCloudHelper
import com.ndipatri.iot.roboButton.utils.apis.particle.ParticleCloudSubscriber
import dagger.Module
import dagger.Provides
import javax.inject.Singleton

@Module
class RBModule(context: Context) {

    private var context: Context? = null

    init {
        this.context = context
    }

    @Provides
    @Singleton
    fun provideActivityWatcher(): ApplicationWatcher {
        return ApplicationWatcher()
    }

    @Provides
    @Singleton
    internal fun provideParticleCloudHelper(): ParticleCloudHelper {
        return ParticleCloudHelper(context!!)
    }

    @Provides
    @Singleton
    internal fun provideParticleCloudSubscriber(particleCloudHelper: ParticleCloudHelper): ParticleCloudSubscriber {
        return ParticleCloudSubscriber(context!!, particleCloudHelper)
    }

    @Provides
    @Singleton
    internal fun provideNotificationHelper(): NotificationGenerator {
        return NotificationGenerator(context!!)
    }

    @Provides
    @Singleton
    internal fun provideBluetoothProvider(): BluetoothProvider {
        return if (RBApplication.isNoBluetoothFlavor) {
            StubBluetoothProviderImpl()
        } else {
            BluetoothProviderImpl()
        }
    }

    @Provides
    @Singleton
    internal fun provideMotionDetector(): MotionDetector {
        return MotionDetector(context!!)
    }

    @Provides
    @Singleton
    internal fun provideGeoLocationHelper(): GeoFenceScanner {
        return GeoFenceScanner(context!!)
    }

    @Provides
    @Singleton
    internal fun provideRegionDiscoveryProvider(): BeaconDiscoveryProvider {
        return if (RBApplication.isNoBluetoothFlavor) {
            StubBeaconDiscoveryProviderImpl(context!!)
        } else {
            BeaconDiscoveryProviderImpl(context!!)
        }
    }
}
