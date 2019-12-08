package com.ndipatri.iot.roboButton.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.services.SystemStateService
import com.ndipatri.iot.roboButton.utils.MotionDetector
import com.ndipatri.iot.roboButton.utils.RoboLogger
import com.ndipatri.iot.roboButton.views.hide
import com.ndipatri.iot.roboButton.views.show
import io.reactivex.disposables.Disposable
import io.realm.Realm
import io.realm.RealmResults
import kotlinx.android.synthetic.main.fragment_beacon_status.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import javax.inject.Inject

class BeaconStatusFragment : Fragment() {

    private var realm: Realm = Realm.getDefaultInstance()

    // This is a 'live' Realm object.  As such, it should not be modified
    // only observed.
    private lateinit var nearbyBeacons: RealmResults<EddystoneBeacon>

    @Inject
    lateinit var motionDetector: MotionDetector

    private var motionDisposable: Disposable? = null

    init {
        RBApplication.instance.graph.inject(this)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val rootView = inflater.inflate(R.layout.fragment_beacon_status, container, false)

        return rootView
    }

    override fun onResume() {
        super.onResume()

        //motionDisposable = registerForMotionDetection()

        registerForNearbyBeacons()
        updateButtonVisualState()
    }

    private fun registerForNearbyBeacons() {
        nearbyBeacons = EddystoneBeacon.getAllBeaconsOrderedByDistance(realm).apply {
            addChangeListener { _ ->
                updateButtonVisualState()
            }
        }
    }

    override fun onPause() {
        super.onPause()

        nearbyBeacons.removeAllChangeListeners()
        motionDisposable?.dispose()
    }

    override fun onDestroy() {
        super.onDestroy()

        realm.close()
    }

    private fun registerForMotionDetection() {

        /**
         * NJD TODO - after we move over to ViewModel...
        serviceScope.launch {

            try {
                motionDetector.inMotionEvents.collect { inMotion ->
                    Log.d("inMotion Changed! ($inMotion)")
                    updateButtonVisualState()
                }
            } catch (th: Throwable) {
                Log.e("Exception while observing motion detection.", th)
            }
        }
        **/
    }

    private fun updateButtonVisualState() {

        if (isAdded) {
            if (nearbyBeacons.isEmpty()) {
                displaySearchingForBeaconState()
            } else {
                displayFoundBeaconState()
            }
        }
    }

    private fun displaySearchingForBeaconState() {
        descriptionTextView.text = getString(R.string.searching_for_nearby_beacons)

        temperatureTextView.hide()
        distanceTextView.hide()
        thresholdTextView.hide()
        motionTextView.hide()
        geoLocationIndicatorImageView.visibility = View.GONE
    }

    private fun displayFoundBeaconState() {
        val closestBeacon = nearbyBeacons.first()!!

        descriptionTextView.text = closestBeacon.description
        descriptionTextView.show().setOnClickListener {
            val dialog = BeaconDetailsDialogFragment.newInstance(closestBeacon.hardwareAddress)
            dialog.show(activity?.supportFragmentManager!!.beginTransaction(), "beacon details dialog")
        }
        descriptionTextView.alpha = 1f

        if (null != closestBeacon.temperatureInFahrenheit) {
            temperatureTextView.show().text = Integer.toString(closestBeacon.temperatureInFahrenheit!!) + "°"
        } else {
            temperatureTextView.hide()
        }
        temperatureTextView.alpha = 1f

        val beaconDistance = closestBeacon.currentDistance
        val beaconThreshold = closestBeacon.distanceThreshold

        distanceTextView.show().text = Integer.toString(beaconDistance)
        distanceTextView.setTextColor(getDistanceColor(beaconDistance, beaconThreshold))
        distanceTextView.alpha = 1f

        thresholdTextView.show().text = "($beaconThreshold)"
        thresholdTextView.alpha = 1f

        motionTextView.alpha = 1f

        if (motionDetector.inMotion) {
            motionTextView.hide()
        } else {
            motionTextView.show().text = getString(R.string.still)
        }

        geoLocationIndicatorImageView.visibility = if (closestBeacon.placeId == null) View.GONE else View.VISIBLE
    }

    private fun getDistanceColor(beaconDistance: Int, beaconThreshold: Int): Int {

        val ratio = beaconDistance / beaconThreshold.toFloat()
        Log.d(String.format("ration %f", ratio))

        var distanceColor = activity!!.getColor(R.color.green)
        if (ratio > .40) {
            distanceColor = activity!!.getColor(R.color.yellow)
        }
        if (ratio > .65) {
            distanceColor = activity!!.getColor(R.color.red)
        }

        return distanceColor
    }

    companion object {

        private val Log = RoboLogger(BeaconStatusFragment::class.java)
    }
}
