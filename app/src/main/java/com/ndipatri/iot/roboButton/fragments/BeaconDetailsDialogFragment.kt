package com.ndipatri.iot.roboButton.fragments

import android.app.Activity.RESULT_OK
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.ViewModelProviders
import com.google.android.gms.common.GooglePlayServicesNotAvailableException
import com.google.android.gms.common.GooglePlayServicesRepairableException
import com.google.android.gms.common.api.GoogleApiClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.places.ui.PlacePicker
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.PlacesClient
import com.ndipatri.iot.googleproximity.GoogleProximity
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.models.RoboBeaconAttachment
import com.ndipatri.iot.roboButton.utils.DisplayUtils
import com.ndipatri.iot.roboButton.utils.RoboLogger
import com.ndipatri.iot.roboButton.views.gone
import com.ndipatri.iot.roboButton.views.show
import io.reactivex.CompletableObserver
import io.reactivex.disposables.Disposable
import io.realm.Realm
import kotlinx.android.synthetic.main.dialog_beacon_details.view.*
import java.util.*

class BeaconDetailsDialogFragment : androidx.fragment.app.DialogFragment() {

    // This serves as a DTO not a DAO.. so it's detached.
    private lateinit var detachedBeacon: EddystoneBeacon

    private var placesClient: PlacesClient? = null

    private var realm = Realm.getDefaultInstance()

    private lateinit var dialogView: View

    lateinit var viewModel: FragmentViewModel

    private var updatedPlaceId: String? = null
    private var updatedPlaceName: String? = null

    private var beaconHardwareAddress: String?
        @Synchronized get() = arguments!!.getString("beaconHardwareAddress")
        @Synchronized set(beaconHardwareAddress) = arguments!!.putString("beaconHardwareAddress", beaconHardwareAddress)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // This manages all Activity state.. both storage of state and transitions from one state
        // to another
        viewModel = ViewModelProviders.of(this).get(FragmentViewModel::class.java)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {

        val builder = AlertDialog.Builder(activity)

        val dialogTitle = resources.getString(R.string.configure_beacon)
        val titleView = TextView(activity)
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        titleView.text = dialogTitle
        titleView.gravity = Gravity.CENTER

        dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_beacon_details, null)

        val beaconToUpdate = EddystoneBeacon.getBeaconById(Realm.getDefaultInstance(), beaconHardwareAddress!!)
        if (null == beaconToUpdate) {
            Toast.makeText(activity, "Beacon is no longer nearby.", Toast.LENGTH_SHORT).show()

            dismiss()

            return builder.create()
        }

        // We're now using this as a simple DTO.. not a DAO..
        detachedBeacon = realm.copyFromRealm(beaconToUpdate)

        setupViews()

        builder.setTitle(dialogTitle)
                //.setCustomTitle(titleView)
                .setView(dialogView)
                .setNeutralButton("Done") { dialog, which ->

                    val updatedDescription = dialogView.descriptionEditText.text.toString()
                    val updatedDistanceThreshold = Integer.parseInt(dialogView.rangeTextView.text.toString())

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

        return dialog
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)

        GoogleProximity.instance?.redirectToAuthenticationActivityIfNecessary(activity as Context)

        // for Place lookup
        initGeoAPIs(context)
    }

    override fun onDestroy() {
        super.onDestroy()

        realm.close()
    }

    private fun setupViews() {
        dialogView.descriptionEditText.setText(detachedBeacon.description)

        dialogView.rangeTextView.text = String.format("%d", detachedBeacon.distanceThreshold)
        dialogView.rangeTextView.textSize = DisplayUtils.getPixels(TypedValue.COMPLEX_UNIT_SP, 8f).toFloat()

        dialogView.sensitivitySeekbar.progress = detachedBeacon.distanceThreshold
        dialogView.sensitivitySeekbar.max = EddystoneBeacon.BEACON_MAX_RANGE_DEFAULT // a range value between 0 and 5
        dialogView.sensitivitySeekbar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {

            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                dialogView.rangeTextView.text = String.format("%d", progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
                dialogView.rangeTextView.textSize = DisplayUtils.getPixels(TypedValue.COMPLEX_UNIT_SP, 20f).toFloat()
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                dialogView.rangeTextView.textSize = DisplayUtils.getPixels(TypedValue.COMPLEX_UNIT_SP, 8f).toFloat()
            }
        })

        if (detachedBeacon.placeId.isNullOrEmpty()) {
            dialogView.placeTextView.gone()
        } else {
            updatePlaceName(detachedBeacon.placeId!!)
        }

        dialogView.capturePlaceButton.setOnClickListener {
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

                dialogView.placeTextView.show().text = updatedPlaceName
            }
        }
    }

    private fun updateBeacon(updatedBeacon: EddystoneBeacon) {

        val updatedAttachment = RoboBeaconAttachment(updatedBeacon)

        GoogleProximity.instance!!
                .updateBeacon(updatedBeacon.advertiseId, updatedAttachment.attachment)
                .subscribe(object : CompletableObserver {
                    override fun onSubscribe(updateDisposable: Disposable) {}

                    override fun onComplete() {
                        dismiss()
                    }

                    override fun onError(e: Throwable) {
                        LOG.e("Exception while updating Beacon.", e)

                        activity?.also {
                            GoogleProximity.instance!!
                                    .redirectToAuthenticationActivityIfNecessary (it as Context)
                        }

                        val msg = "Failed to createOrUpdate beacon."
                        LOG.e(msg)
                        if (isAdded) {
                            Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                        }
                        dismiss()
                    }
                })
    }

    private fun initGeoAPIs(context: Context) {

        // Initialize Places.
        Places.initialize(context, context.getString(R.string.api_key_google))

        // Create a new Places client instance.
        placesClient = Places.createClient(context)
    }

    private fun updatePlaceName(placeId: String) {

        LOG.d("Retrieving Place for id '$placeId.")

        placesClient?.apply {

            if (isAdded) {

                var placeFields = listOf(Place.Field.ID, Place.Field.NAME)
                var request = FetchPlaceRequest.builder(placeId, placeFields).build()

                fetchPlace(request)
                        .addOnSuccessListener { result ->
                            val beaconPlace = result.place

                            // free up memory

                            dialogView.placeTextView.show().text = beaconPlace.name

                            updatedPlaceId = placeId
                            updatedPlaceName = beaconPlace.name.toString()
                        }

                        .addOnFailureListener { exception ->
                            LOG.e("Exception Retrieving Place for id '$placeId.", exception)
                        }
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

