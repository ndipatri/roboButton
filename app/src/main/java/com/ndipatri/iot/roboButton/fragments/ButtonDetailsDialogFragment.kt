package com.ndipatri.iot.roboButton.fragments

import android.app.Activity.RESULT_OK
import android.app.AlertDialog
import android.app.Dialog
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.core.content.FileProvider
import android.view.LayoutInflater
import android.view.View
import android.widget.Switch
import android.widget.Toast
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.enums.ButtonMode
import com.ndipatri.iot.roboButton.enums.ButtonState
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.utils.RoboLogger
import com.ndipatri.iot.roboButton.utils.apis.particle.ParticleCloudHelper
import com.ndipatri.iot.roboButton.views.gone
import com.ndipatri.iot.roboButton.views.show
import io.reactivex.CompletableObserver
import io.reactivex.disposables.Disposable
import io.realm.Realm
import kotlinx.android.synthetic.main.dialog_button_details.view.*
import javax.inject.Inject

class ButtonDetailsDialogFragment : androidx.fragment.app.DialogFragment() {

    init {
        RBApplication.instance.graph.inject(this)
    }

    @Inject
    lateinit var particleCloudHelper: ParticleCloudHelper

    private var realm = Realm.getDefaultInstance()

    private lateinit var dialogView: View

    // This serves as a DTO not a DAO.. so it's detached.
    private lateinit var detachedButton: Button

    private var buttonId: String?
        get() = arguments!!.getString("buttonId")
        set(buttonId) = arguments!!.putString("buttonId", buttonId)

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {

        val builder = AlertDialog.Builder(activity)

        dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_button_details, null)

        val buttonToUpdate = Button.getButtonById(realm, buttonId!!)
        if (null == buttonToUpdate) {
            Toast.makeText(RBApplication.instance, "Button no longer exists.", Toast.LENGTH_SHORT).show()

            dismiss()

            return builder.create()
        }

        dialogView.captureOnImageButton.setOnClickListener { _ -> dispatchTakePictureIntent(REQUEST_IMAGE_CAPTURE_ON) }
        dialogView.captureOffImageButton.setOnClickListener { _ -> dispatchTakePictureIntent(REQUEST_IMAGE_CAPTURE_OFF) }
        dialogView.captureDisableImageButton.setOnClickListener { _ -> dispatchTakePictureIntent(REQUEST_IMAGE_CAPTURE_DISABLE) }
        dialogView.altRelaysSwitch.setOnClickListener { _ -> handleAltRelaySwitchClick() }
        dialogView.momentarySwitch.setOnClickListener { _ -> handleMomentarySwitchClick() }

        // We're now using this as a simple DTO.. not a DAO..
        detachedButton = realm.copyFromRealm(buttonToUpdate)

        setupViews()

        builder.setTitle(resources.getString(R.string.configure_button))
                .setView(dialogView)
                .setNeutralButton("Done") { _, _ ->

                    detachedButton.name = dialogView.nameEditText.text.toString()

                    // Give precedence to 'autoDisabled'.. if that's not selected, check for
                    // 'autoState'.. if that's not selected, then turn off auto mode altogether.
                    detachedButton.isAutoMode = dialogView.autoDisableSwitch.isChecked
                    detachedButton.switchMode =
                        if (dialogView.momentarySwitch.isChecked) {
                            if (dialogView.altRelaysSwitch.isChecked) ButtonMode.momentary_alt.name else ButtonMode.momentary.name
                        } else {
                            ButtonMode.spst.name
                        }
                    detachedButton.setEnabled(dialogView.enabledSwitch.isChecked)

                    if (dialogView.attachedSwitch.visibility == View.VISIBLE) {
                        detachedButton.associatedBeacon = null

                        if (dialogView.attachedSwitch.isChecked) {
                            EddystoneBeacon.getClosestBeacon(realm)?.apply {
                                detachedButton.associatedBeacon = realm.copyFromRealm(this)
                            }
                        }
                    }

                    particleCloudHelper.updateButton(detachedButton).subscribe(object : CompletableObserver {
                        override fun onSubscribe(d: Disposable) {

                        }

                        override fun onComplete() {

                        }

                        override fun onError(e: Throwable) {
                            Log.e("Exception while createOrUpdate Button.", e)
                            Toast.makeText(RBApplication.instance.applicationContext, "Failed to createOrUpdate Button.", Toast.LENGTH_SHORT).show()
                        }
                    })
                }

        val dialog = builder.create()

        dialog.window!!.attributes.windowAnimations = R.style.slideup_dialog_animation
        dialog.setCanceledOnTouchOutside(false)

        return dialog
    }

    private fun handleAltRelaySwitchClick() {
        dialogView.momentarySwitch.isChecked = dialogView.altRelaysSwitch.isChecked
    }

    private fun handleMomentarySwitchClick() {
        dialogView.altRelaysSwitch.isChecked = dialogView.momentarySwitch.isChecked
    }

    override fun onDestroy() {
        super.onDestroy()

        realm.close()
    }

    private fun setupViews() {

        dialogView.nameEditText.setText(detachedButton.name)

        dialogView.autoDisableSwitch.isChecked = detachedButton.isAutoMode
        dialogView.momentarySwitch.isChecked = listOf(ButtonMode.momentary.name, ButtonMode.momentary_alt.name).contains(detachedButton.switchMode)
        dialogView.altRelaysSwitch.isChecked = detachedButton.switchMode == ButtonMode.momentary_alt.name
        dialogView.enabledSwitch.isChecked = detachedButton.isEnabled

        if (null == detachedButton.associatedBeacon) {
            val closestBeacon = EddystoneBeacon.getClosestBeacon(realm!!)

            dialogView.attachedSwitch.gone()
            closestBeacon?.let {
                dialogView.attachedSwitch.show().isChecked = false
            }
        } else {
            // If the button is already attached, it doesn't matter what beacons are nearby...
            dialogView.attachedSwitch.show().isChecked = true
        }
    }

    private fun dispatchTakePictureIntent(captureRequestType: Int) {
        if (isAdded) {

            var requestButtonState = ButtonState.unknown
            when (captureRequestType) {
                REQUEST_IMAGE_CAPTURE_ON -> requestButtonState = ButtonState.on
                REQUEST_IMAGE_CAPTURE_OFF -> requestButtonState = ButtonState.off
                REQUEST_IMAGE_CAPTURE_DISABLE -> requestButtonState = ButtonState.disabled
            }

            val photoFile = detachedButton.getPhotoFile(activity!!.filesDir, requestButtonState)

            if (!photoFile.exists()) {
                photoFile.parentFile.mkdirs()
            }

            val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            val outputUri = FileProvider.getUriForFile(activity!!, RBApplication.AUTHORITY, photoFile)

            i.putExtra(MediaStore.EXTRA_OUTPUT, outputUri)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                val clip = ClipData.newUri(activity!!.contentResolver, "A photo", outputUri)

                i.clipData = clip
                i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } else {
                val resInfoList = activity!!.packageManager
                        .queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY)

                for (resolveInfo in resInfoList) {
                    val packageName = resolveInfo.activityInfo.packageName
                    activity!!.grantUriPermission(packageName, outputUri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                }
            }

            startActivityForResult(i, captureRequestType)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode == RESULT_OK && (requestCode == REQUEST_IMAGE_CAPTURE_ON ||
                requestCode == REQUEST_IMAGE_CAPTURE_OFF ||
                requestCode == REQUEST_IMAGE_CAPTURE_DISABLE)) {

            Toast.makeText(activity, "RoboButton image updated.", Toast.LENGTH_SHORT).show()

        } else {
            Toast.makeText(activity, "Failed to capture new RoboButton image.", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {

        internal const val REQUEST_IMAGE_CAPTURE_ON = 1
        internal const val REQUEST_IMAGE_CAPTURE_OFF = 2
        internal const val REQUEST_IMAGE_CAPTURE_DISABLE = 3

        private val Log = RoboLogger(ButtonDetailsDialogFragment::class.java)

        fun newInstance(passedButtonId: String): ButtonDetailsDialogFragment {

            val args = Bundle()

            return ButtonDetailsDialogFragment().apply {
                arguments = args
                buttonId = passedButtonId
            }
        }
    }
}

