package com.ndipatri.iot.roboButton.fragments

import android.app.Activity.RESULT_OK
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.support.v4.app.DialogFragment
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.*
import butterknife.BindView
import butterknife.ButterKnife
import com.google.android.gms.common.GooglePlayServicesNotAvailableException
import com.google.android.gms.common.GooglePlayServicesRepairableException
import com.google.android.gms.common.api.GoogleApiClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.places.Places
import com.google.android.gms.location.places.ui.PlacePicker
import com.ndipatri.iot.googleproximity.GoogleProximity
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.models.RoboButtonAttachment
import com.ndipatri.iot.roboButton.utils.DisplayUtils
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.reactivex.CompletableObserver
import io.reactivex.disposables.Disposable
import io.realm.Realm

class BeaconDetailsDialogFragment : DialogFragment() {

    @BindView(R.id.descriptionEditText)
    lateinit var descriptionEditText: EditText

    @BindView(R.id.sensitivitySeekbar)
    lateinit var sensitivitySeekbar: SeekBar

    @BindView(R.id.rangeTextView)
    lateinit var rangeTextView: TextView

    @BindView(R.id.placeTextView)
    lateinit var placeTextView: TextView

    @BindView(R.id.capturePlaceButton)
    lateinit var capturePlaceButton: Button


    // This serves as a DTO not a DAO.. so it's detached.
    private lateinit var detachedBeacon: EddystoneBeacon

    private var realm = Realm.getDefaultInstance()

    // There is an asynchronous process to retrieving this
    private var googleApiClient: GoogleApiClient? = null


    private var updatedPlaceId: String? = null
    private var updatedPlaceName: String? = null

    private var beaconHardwareAddress: String
        @Synchronized get() = arguments.getString("beaconHardwareAddress")
        @Synchronized set(beaconHardwareAddress) = arguments.putString("beaconHardwareAddress", beaconHardwareAddress)

    init {
        RBApplication.getInstance().graph.inject(this)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {

        val builder = AlertDialog.Builder(activity)

        val dialogTitle = resources.getString(R.string.configure_beacon)
        val titleView = TextView(activity)
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        titleView.text = dialogTitle
        titleView.gravity = Gravity.CENTER

        val dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_beacon_details, null)

        ButterKnife.bind(this, dialogView)

        val beaconToUpdate = EddystoneBeacon.getBeaconById(Realm.getDefaultInstance(), beaconHardwareAddress)
        if (null == beaconToUpdate) {
            Toast.makeText(activity, "Beacon is no longer nearby.", Toast.LENGTH_SHORT).show()

            dismiss()

            return builder.create()
        }

        // We're now using this as a simple DTO.. not a DAO..
        detachedBeacon = realm.copyFromRealm(beaconToUpdate)

        builder.setTitle(dialogTitle)
                //.setCustomTitle(titleView)
                .setView(dialogView)
                .setNeutralButton("Done") { dialog, which ->

                    val updatedDescription = descriptionEditText.text.toString()
                    val updatedDistanceThreshold = Integer.parseInt(rangeTextView.text.toString())

                    if (detachedBeacon.description != updatedDescription ||
                        detachedBeacon.distanceThreshold != updatedDistanceThreshold ||
                        updatedPlaceId != detachedBeacon.placeId) {

                        detachedBeacon.description = updatedDescription
                        detachedBeacon.distanceThreshold = updatedDistanceThreshold
                        detachedBeacon.placeId = updatedPlaceId

                        updateBeacon(detachedBeacon)
                    }
                }

        val dialog = builder.create()

        dialog.window!!.attributes.windowAnimations = R.style.slideup_dialog_animation
        dialog.setCanceledOnTouchOutside(false)

        setupViews()

        return dialog
    }

    override fun onAttach(context: Context?) {
        super.onAttach(context)

        GoogleProximity.getInstance().redirectToAuthenticationActivityIfNecessary(activity)

        // for Place lookup
        connectGoogleClient(context)
    }

    override fun onDetach() {
        super.onDetach()

        realm.close()
    }

    private fun setupViews() {
        descriptionEditText.setText(detachedBeacon.description)

        rangeTextView.text = String.format("%d", detachedBeacon.distanceThreshold)
        rangeTextView.textSize = DisplayUtils.getPixels(TypedValue.COMPLEX_UNIT_SP, 8f).toFloat()

        sensitivitySeekbar.progress = detachedBeacon.distanceThreshold
        sensitivitySeekbar.max = EddystoneBeacon.BEACON_MAX_RANGE_DEFAULT // a range value between 0 and 5
        sensitivitySeekbar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {

            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                rangeTextView.text = String.format("%d", progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
                rangeTextView.textSize = DisplayUtils.getPixels(TypedValue.COMPLEX_UNIT_SP, 20f).toFloat()
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                rangeTextView.textSize = DisplayUtils.getPixels(TypedValue.COMPLEX_UNIT_SP, 8f).toFloat()
            }
        })

        if (detachedBeacon.placeId.isNullOrEmpty()) {
            placeTextView.visibility = View.GONE
        } else {
            updatePlaceName(detachedBeacon.placeId!!)
        }

        capturePlaceButton.setOnClickListener {
            val builder = PlacePicker.IntentBuilder()

            try {
                startActivityForResult(builder.build(activity), PLACE_PICKER_REQUEST)
            } catch (e: GooglePlayServicesRepairableException) {
                // This fragment redirects if GP hasn't been setup yet...
                LOG.e("GooglePlayService errors ignored.", e)
            } catch (e: GooglePlayServicesNotAvailableException) {
                // This fragment redirects if GP hasn't been setup yet...
                LOG.e("GooglePlayService errors ignored.", e)
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == PLACE_PICKER_REQUEST) {
            if (resultCode == RESULT_OK) {
                val place = PlacePicker.getPlace(data!!, activity)

                updatedPlaceId = place.id
                updatedPlaceName = place.name.toString()

                placeTextView.visibility = View.VISIBLE
                placeTextView.text = updatedPlaceName
            }
        }
    }

    private fun updateBeacon(updatedBeacon: EddystoneBeacon) {

        val updatedAttachment = RoboButtonAttachment(updatedBeacon)

        GoogleProximity.getInstance()
                .updateBeacon(updatedBeacon.advertiseId,
                        updatedAttachment.attachment)
                .subscribe(object : CompletableObserver {
                    override fun onSubscribe(updateDisposable: Disposable) {}

                    override fun onComplete() {
                        dismiss()
                    }

                    override fun onError(e: Throwable) {
                        LOG.e("Exception while updating Beacon.", e)

                        GoogleProximity.getInstance().redirectToAuthenticationActivityIfNecessary(activity)

                        val msg = "Failed to createOrUpdate beacon."
                        LOG.e(msg)
                        if (isAdded) {
                            Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                        }
                        dismiss()
                    }
                })
    }

    private fun connectGoogleClient(context: Context?) {

        LOG.d("Starting Google API client...")
        googleApiClient = GoogleApiClient.Builder(context!!)
                .addConnectionCallbacks(object : GoogleApiClient.ConnectionCallbacks {
                    override fun onConnected(bundle: Bundle?) {
                        LOG.d("GoogleClient connection successful.")

                        detachedBeacon.placeId?.let {
                            updatePlaceName(it)
                        }
                    }

                    override fun onConnectionSuspended(i: Int) {
                        // The connection to Google Play services was lost for some reason. We call connect() to
                        // attempt to re-establish the connection.
                        LOG.d("GoogleClient connection suspended")
                        googleApiClient!!.connect()
                    }
                })
                .addOnConnectionFailedListener { connectionResult -> LOG.d("GoogleClient connection failed: ConnectionResult.getErrorCode() = " + connectionResult.errorCode) }
                .addApi(LocationServices.API)
                .addApi(Places.GEO_DATA_API)
                .addApi(Places.PLACE_DETECTION_API)
                .build()
        googleApiClient!!.connect()
    }

    private fun updatePlaceName(placeId: String) {

        LOG.d("Retrieving Place for id '$placeId.")

        if (isAdded) {

            Places.GeoDataApi.getPlaceById(googleApiClient, placeId).setResultCallback { places ->

                val beaconPlace = places.get(0)

                // free up memory

                placeTextView.visibility = View.VISIBLE
                placeTextView.text = beaconPlace.name

                updatedPlaceId = placeId
                updatedPlaceName = beaconPlace.name.toString()

                places.release()
            }
        }
    }

    companion object {

        private val PLACE_PICKER_REQUEST = 1

        private val LOG = RoboLogger(BeaconDetailsDialogFragment::class.java)

        fun newInstance(beaconHardwareAddress: String): BeaconDetailsDialogFragment {

            val fragment = BeaconDetailsDialogFragment()
            val args = Bundle()
            fragment.arguments = args

            fragment.beaconHardwareAddress = beaconHardwareAddress

            return fragment
        }
    }
}

