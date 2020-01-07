package com.ndipatri.iot.roboButton.fragments.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.enums.MODE
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.utils.MotionDetector
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.reactivex.disposables.Disposable
import io.realm.Realm
import io.realm.RealmResults
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import javax.inject.Inject

class BeaconStatusFragmentViewModel(var context: Application) : AndroidViewModel(context) {

    var nearbyBeacons = MutableLiveData<List<EddystoneBeacon>>()

    var inMotion = MutableLiveData<Boolean>()

    @Inject
    lateinit var motionDetector: MotionDetector

    private val realm: Realm = Realm.getDefaultInstance()

    private var nearbyRealmBeacons: RealmResults<EddystoneBeacon>

    init {
        LOG.d("Creating BeaconStatusFragmentViewModel.")

        RBApplication.instance.graph.inject(this)

        nearbyRealmBeacons = EddystoneBeacon.getAllBeaconsOrderedByDistance(realm)

        nearbyBeacons.postValue(realm.copyFromRealm(nearbyRealmBeacons))

        // Proxy listener so our views do not have to know anything about our persistence layer,
        // Realm
        nearbyRealmBeacons.addChangeListener { buttons ->
            LOG.d("NearbyBeacons list updated: $buttons")

            nearbyBeacons.postValue(realm.copyFromRealm(nearbyRealmBeacons))
        }

        registerForMotionDetection()
    }

    override fun onCleared() {
        super.onCleared()

        LOG.d("onCleared()")

        realm.close()
    }

    private fun registerForMotionDetection() {

        viewModelScope.launch {
            try {
                motionDetector.inMotionEvents.collect { _inMotion ->
                    LOG.d("inMotion Changed! ($_inMotion)")
                    inMotion.value = _inMotion
                }
            } catch (th: Throwable) {
                LOG.e("Exception while observing motion detection.", th)
            }
        }
    }

    companion object {
        private val LOG = RoboLogger(BeaconStatusFragmentViewModel::class.java)
    }
}