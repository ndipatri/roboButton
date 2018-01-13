package com.ndipatri.iot.roboButton.fragments

import android.app.AlertDialog
import android.app.Dialog
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.support.v4.app.DialogFragment
import android.support.v4.content.FileProvider
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

import com.google.common.base.Optional
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.utils.apis.particle.ParticleCloudHelper
import com.ndipatri.iot.roboButton.enums.ButtonMode
import com.ndipatri.iot.roboButton.enums.ButtonState
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.utils.RoboLogger

import java.io.File

import javax.inject.Inject

import butterknife.BindView
import butterknife.ButterKnife
import io.reactivex.CompletableObserver
import io.reactivex.disposables.Disposable
import io.realm.Realm

import android.app.Activity.RESULT_OK

class ButtonDetailsDialogFragment : DialogFragment() {

    init {
        RBApplication.getInstance().graph.inject(this)
    }

    @BindView(R.id.nameEditText)
    lateinit var nameEditText: EditText

    @BindView(R.id.momentarySwitch)
    lateinit var momentarySwitch: Switch

    @BindView(R.id.autoDisableSwitch)
    lateinit var autoDisableSwitch: Switch

    @BindView(R.id.enabledSwitch)
    lateinit var enabledSwitch: Switch

    @BindView(R.id.attachedSwitch)
    lateinit var attachedSwitch: Switch

    @BindView(R.id.captureOnImageButton)
    lateinit var captureOnImageButton: View

    @BindView(R.id.captureOffImageButton)
    lateinit var captureOffImageButton: View

    @BindView(R.id.captureDisableImageButton)
    lateinit var captureDisableImageButton: View

    @Inject
    lateinit var particleCloudHelper: ParticleCloudHelper

    private var realm = Realm.getDefaultInstance()

    // This serves as a DTO not a DAO.. so it's detached.
    private var detachedButton: Button? = null

    private var buttonId: String?
        get() = arguments.getString("buttonId")
        set(buttonId) = arguments.putString("buttonId", buttonId)

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {

        val builder = AlertDialog.Builder(activity)

        val dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_button_details, null)

        ButterKnife.bind(this, dialogView)

        val buttonToUpdate = Button.getButtonById(realm, buttonId!!)
        if (null == buttonToUpdate) {
            Toast.makeText(RBApplication.getInstance(), "Button no longer exists.", Toast.LENGTH_SHORT).show()

            dismiss()

            return builder.create()
        }

        captureOnImageButton.setOnClickListener { _ -> dispatchTakePictureIntent(REQUEST_IMAGE_CAPTURE_ON) }
        captureOffImageButton.setOnClickListener { _ -> dispatchTakePictureIntent(REQUEST_IMAGE_CAPTURE_OFF) }
        captureDisableImageButton.setOnClickListener { _ -> dispatchTakePictureIntent(REQUEST_IMAGE_CAPTURE_DISABLE) }

        // We're now using this as a simple DTO.. not a DAO..
        detachedButton = realm.copyFromRealm(buttonToUpdate)

        builder.setTitle(resources.getString(R.string.configure_button))
                .setView(dialogView)
                .setNeutralButton("Done") { dialog, which ->

                    detachedButton!!.name = nameEditText.text.toString()

                    // Give precedence to 'autoDisabled'.. if that's not selected, check for
                    // 'autoState'.. if that's not selected, then turn off auto mode altogether.
                    detachedButton!!.isAutoMode = autoDisableSwitch.isChecked
                    detachedButton!!.switchMode = if (momentarySwitch.isChecked) ButtonMode.momentary.name else ButtonMode.spst.name
                    detachedButton!!.setEnabled(enabledSwitch.isChecked)

                    if (attachedSwitch.visibility == View.VISIBLE) {
                        if (!attachedSwitch.isChecked) {
                            detachedButton!!.associatedBeacon = null
                        } else {
                            val closestBeaconOptional = EddystoneBeacon.getClosestBeacon(realm)
                            if (closestBeaconOptional.isPresent) {

                                val detachedBeacon = realm.copyFromRealm(closestBeaconOptional.get())
                                detachedButton!!.associatedBeacon = detachedBeacon
                            } else {
                                detachedButton!!.associatedBeacon = null
                            }
                        }
                    }

                    particleCloudHelper.updateButton(detachedButton!!).subscribe(object : CompletableObserver {
                        override fun onSubscribe(d: Disposable) {

                        }

                        override fun onComplete() {

                        }

                        override fun onError(e: Throwable) {
                            Log.e("Exception while createOrUpdate Button.", e)
                            Toast.makeText(RBApplication.getInstance().applicationContext, "Failed to createOrUpdate Button.", Toast.LENGTH_SHORT).show()
                        }
                    })
                }

        val dialog = builder.create()

        dialog.window!!.attributes.windowAnimations = R.style.slideup_dialog_animation
        dialog.setCanceledOnTouchOutside(false)

        setupViews()

        return dialog
    }

    override fun onDetach() {
        super.onDetach()

        realm.close()
    }

    protected fun setupViews() {

        nameEditText.setText(detachedButton!!.name)

        autoDisableSwitch.isChecked = detachedButton!!.isAutoMode
        momentarySwitch.isChecked = detachedButton!!.switchMode == ButtonMode.momentary.name
        enabledSwitch.isChecked = detachedButton!!.isEnabled

        if (null == detachedButton!!.associatedBeacon) {
            val closestBeaconOptional = EddystoneBeacon.getClosestBeacon(realm!!)

            if (!closestBeaconOptional.isPresent) {
                attachedSwitch.visibility = View.GONE
            } else {
                attachedSwitch.visibility = View.VISIBLE
                attachedSwitch.isChecked = false
            }
        } else {
            // If the button is already attached, it doesn't matter what beacons are nearby...
            attachedSwitch.visibility = View.VISIBLE
            attachedSwitch.isChecked = true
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

            val photoFile = detachedButton!!.getPhotoFile(activity.filesDir, requestButtonState)

            if (!photoFile.exists()) {
                photoFile.parentFile.mkdirs()
            }

            val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            val outputUri = FileProvider.getUriForFile(activity, RBApplication.AUTHORITY, photoFile)

            i.putExtra(MediaStore.EXTRA_OUTPUT, outputUri)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                val clip = ClipData.newUri(activity.contentResolver, "A photo", outputUri)

                i.clipData = clip
                i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } else {
                val resInfoList = activity.packageManager
                        .queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY)

                for (resolveInfo in resInfoList) {
                    val packageName = resolveInfo.activityInfo.packageName
                    activity.grantUriPermission(packageName, outputUri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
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

        fun newInstance(buttonId: String): ButtonDetailsDialogFragment {

            val fragment = ButtonDetailsDialogFragment()
            val args = Bundle()
            fragment.arguments = args

            fragment.buttonId = buttonId

            return fragment
        }
    }
}

