package com.ndipatri.iot.roboButton

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.preference.PreferenceManager
import androidx.slice.SliceManager
import com.f2prateek.rx.preferences2.Preference
import com.f2prateek.rx.preferences2.RxSharedPreferences
import com.google.firebase.FirebaseApp
import com.ndipatri.iot.googleproximity.GoogleProximity
import com.ndipatri.iot.roboButton.dagger.ObjectGraph
import com.ndipatri.iot.roboButton.slices.RoboSliceProvider
import com.ndipatri.iot.roboButton.utils.ApplicationWatcher
import io.realm.Realm
import io.realm.RealmConfiguration

class RBApplication : Application() {

    init {
        instance = this
    }

    var graph: ObjectGraph = ObjectGraph.Initializer.init(this)

    private lateinit var sharedPreferences: RxSharedPreferences

    val isInBackground = false
    // NJD TODO
    /**
    val isInBackground: Boolean
        get() = graph.getApplicationWatcher().isBackgrounded
    **/

    var isAutoModeEnabled: Boolean
        get() = autoModeEnabled.get()!!
        set(value) {
            autoModeEnabled.set(value)
        }

    val autoModeEnabled: Preference<Boolean>
        get() = sharedPreferences.getBoolean("AUTO_MODE_ENABLED_FLAG", resources.getBoolean(R.bool.auto_mode_enabled_default))

    val isScreenOn: Boolean
        get() {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH && powerManager.isInteractive || Build.VERSION.SDK_INT < Build.VERSION_CODES.KITKAT_WATCH && powerManager.isScreenOn
        }

    override fun onCreate() {
        super.onCreate()

        sharedPreferences = RxSharedPreferences.create(PreferenceManager.getDefaultSharedPreferences(this))

        Realm.init(this)
        Realm.setDefaultConfiguration(realmConfiguration)

        GoogleProximity.initialize(this, isFlavorTypeWithSSLProxy)

        FirebaseApp.initializeApp(this);

        val manager = SliceManager.getInstance(this)
        manager.grantSlicePermission("com.google.android.googlequicksearchbox", RoboSliceProvider.ALL_BUTTONS_URI)
        manager.grantSlicePermission("com.google.android.gms", RoboSliceProvider.ALL_BUTTONS_URI)
    }

    companion object {

        lateinit var instance: RBApplication
            private set

        val isFlavorTypeWithSSLProxy by lazy {
            BuildConfig.FLAVOR.contains("WithSSLProxy")
        }

        val isNoBluetoothFlavor: Boolean by lazy {
            BuildConfig.FLAVOR == "stubbedBluetooth"
        }

        const val AUTHORITY = BuildConfig.APPLICATION_ID + ".provider"

        val realmConfiguration by lazy {
            RealmConfiguration.Builder()
                .deleteRealmIfMigrationNeeded()
                .compactOnLaunch()
                .build()
        }
    }
}
