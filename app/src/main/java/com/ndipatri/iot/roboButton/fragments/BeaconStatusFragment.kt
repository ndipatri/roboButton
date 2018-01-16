package com.ndipatri.iot.roboButton.fragments

import android.os.Bundle
import android.support.v4.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import butterknife.BindView
import butterknife.ButterKnife
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.utils.MotionDetector
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.reactivex.disposables.Disposable
import io.realm.Realm
import javax.inject.Inject

class BeaconStatusFragment : Fragment() {

    private var realm: Realm = Realm.getDefaultInstance()

    private var nearbyBeacons = EddystoneBeacon.getAllBeaconsOrderedByDistance(realm)

    @BindView(R.id.descriptionTextView)
    lateinit var descriptionTextView: TextView

    @BindView(R.id.temperatureTextView)
    lateinit var temperatureTextView: TextView

    @BindView(R.id.distanceTextView)
    lateinit var distanceTextView: TextView

    @BindView(R.id.thresholdTextView)
    lateinit var thresholdTextView: TextView

    @BindView(R.id.motionTextView)
    lateinit var motionTextView: TextView

    @BindView(R.id.geoLocationIndicatorImageView)
    lateinit var geoLocationIndicatorImageView: ImageView

    @Inject
    lateinit var motionDetector: MotionDetector

    private var motionDisposable: Disposable? = null

    init {
        RBApplication.instance.graph.inject(this)
    }

    override fun onCreateView(inflater: LayoutInflater?, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val rootView = inflater!!.inflate(R.layout.fragment_beacon_status, container, false)

        ButterKnife.bind(this, rootView)

        motionDisposable = registerForMotionDetection()

        return rootView
    }

    override fun onResume() {
        super.onResume()

        nearbyBeacons.addChangeListener { _ -> updateButtonVisualState() }

        updateButtonVisualState()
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

    private fun registerForMotionDetection(): Disposable {
        return motionDetector!!.inMotionEvents.subscribe(
                { inMotion ->
                    Log.d("inMotion Changed! ($inMotion)")
                    updateButtonVisualState()
                }

        ) { throwable -> Log.e("Exception while observing motion detection.", throwable) }
    }

    private fun updateButtonVisualState() {

        if (!nearbyBeacons.isEmpty()) {

            val closestBeacon = nearbyBeacons[0]

            descriptionTextView.text = closestBeacon.description
            descriptionTextView.visibility = View.VISIBLE
            descriptionTextView.setOnClickListener {
                val dialog = BeaconDetailsDialogFragment.newInstance(closestBeacon.hardwareAddress)
                dialog.show(activity.supportFragmentManager.beginTransaction(), "beacon details dialog")
            }
            descriptionTextView.alpha = 1f

            if (null != closestBeacon.temperatureInFahrenheit) {
                temperatureTextView.text = Integer.toString(closestBeacon.temperatureInFahrenheit!!) + "°"
                temperatureTextView.visibility = View.VISIBLE
            } else {
                temperatureTextView.visibility = View.INVISIBLE
            }
            temperatureTextView.alpha = 1f

            val beaconDistance = closestBeacon.currentDistance
            val beaconThreshold = closestBeacon.distanceThreshold

            distanceTextView.visibility = View.VISIBLE
            distanceTextView.text = Integer.toString(beaconDistance)
            distanceTextView.setTextColor(getDistanceColor(beaconDistance, beaconThreshold))
            distanceTextView.alpha = 1f

            thresholdTextView.visibility = View.VISIBLE
            thresholdTextView.text = "($beaconThreshold)"
            thresholdTextView.alpha = 1f

            motionTextView.alpha = 1f

            if (motionDetector.inMotion) {
                motionTextView.visibility = View.INVISIBLE
            } else {
                motionTextView.visibility = View.VISIBLE
                motionTextView.text = getString(R.string.still)
            }

            geoLocationIndicatorImageView!!.visibility = if (closestBeacon.placeId == null) View.GONE else View.VISIBLE
        }
    }

    private fun getDistanceColor(beaconDistance: Int, beaconThreshold: Int): Int {

        val ratio = beaconDistance / beaconThreshold.toFloat()
        Log.d(String.format("ration %f", ratio))

        var distanceColor = activity.getColor(R.color.green)
        if (ratio > .40) {
            distanceColor = activity.getColor(R.color.yellow)
        }
        if (ratio > .65) {
            distanceColor = activity.getColor(R.color.red)
        }

        return distanceColor
    }

    companion object {

        private val Log = RoboLogger(BeaconStatusFragment::class.java)
    }
}
