package com.ndipatri.iot.roboButton.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProviders
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.fragments.viewmodels.BeaconStatusFragmentViewModel
import com.ndipatri.iot.roboButton.fragments.viewmodels.GeoMapFragmentViewModel
import com.ndipatri.iot.roboButton.utils.RoboLogger
import com.ndipatri.iot.roboButton.views.hide
import com.ndipatri.iot.roboButton.views.show
import kotlinx.android.synthetic.main.fragment_beacon_status.*

class BeaconStatusFragment : Fragment() {

    lateinit var viewModel: BeaconStatusFragmentViewModel

    init {
        RBApplication.instance.graph.inject(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        LOG.d("onCreate()")

        // This manages all Activity state.. both storage of state and transitions from one state
        // to another
        viewModel = ViewModelProviders.of(this).get(BeaconStatusFragmentViewModel::class.java)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val rootView = inflater.inflate(R.layout.fragment_beacon_status, container, false)

        return rootView
    }

    override fun onResume() {
        super.onResume()

        registerForNearbyBeacons()
        updateButtonVisualState()
        registerForMotionUpdates()
    }

    private fun registerForMotionUpdates() {
        viewModel.inMotion.observe(this, Observer {
            updateButtonVisualState()
        })
    }

    private fun registerForNearbyBeacons() {
        viewModel.nearbyBeacons.observe(this, Observer {
            updateButtonVisualState()
        })
    }

    private fun updateButtonVisualState() {
        if (viewModel.nearbyBeacons.value?.isEmpty() != false) {
            displaySearchingForBeaconState()
        } else {
            displayFoundBeaconState()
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
        val closestBeacon = viewModel.nearbyBeacons.value!!.first()!!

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

        if (viewModel.motionDetector.inMotion) {
            motionTextView.hide()
        } else {
            motionTextView.show().text = getString(R.string.still)
        }

        geoLocationIndicatorImageView.visibility = if (closestBeacon.placeId == null) View.GONE else View.VISIBLE
    }

    private fun getDistanceColor(beaconDistance: Int, beaconThreshold: Int): Int {

        val ratio = beaconDistance / beaconThreshold.toFloat()
        LOG.d(String.format("ration %f", ratio))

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

        private val LOG = RoboLogger(BeaconStatusFragment::class.java)
    }
}
