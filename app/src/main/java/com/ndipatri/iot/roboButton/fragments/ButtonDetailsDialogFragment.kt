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
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProviders
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.enums.ButtonState
import com.ndipatri.iot.roboButton.fragments.viewmodels.ButtonDetailsDialogFragmentViewModel
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.utils.RoboLogger
import com.ndipatri.iot.roboButton.views.gone
import com.ndipatri.iot.roboButton.views.show
import kotlinx.android.synthetic.main.dialog_button_details.view.*

class ButtonDetailsDialogFragment : androidx.fragment.app.DialogFragment() {

    lateinit var viewModel: ButtonDetailsDialogFragmentViewModel

    private lateinit var dialogView: ViewGroup

    private var buttonId: String
        get() = arguments!!.getString("buttonId")?:"unknown"
        set(buttonId) = arguments!!.putString("buttonId", buttonId)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // A factory is necessary as we are passing a value during construction of ViewModel
        val factory = ButtonDetailsDialogFragmentViewModel
                .ButtonDetailsDialogFragmentViewModelFactory(RBApplication.instance, buttonId)

        // This manages all Fragment state.. both storage of state and transitions from one state
        // to another
        viewModel = ViewModelProviders.of(this, factory).get(ButtonDetailsDialogFragmentViewModel::class.java)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {

        val builder = AlertDialog.Builder(activity)

        dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_button_details, null) as ViewGroup

        if (null == viewModel.detachedButton) {
            Toast.makeText(RBApplication.instance, "Button no longer exists.", Toast.LENGTH_SHORT).show()

            dismiss()

            return builder.create()
        }

        dialogView.captureOnImageButton.setOnClickListener { _ -> dispatchTakePictureIntent(REQUEST_IMAGE_CAPTURE_ON) }
        dialogView.captureOffImageButton.setOnClickListener { _ -> dispatchTakePictureIntent(REQUEST_IMAGE_CAPTURE_OFF) }
        dialogView.captureDisableImageButton.setOnClickListener { _ -> dispatchTakePictureIntent(REQUEST_IMAGE_CAPTURE_DISABLE) }

        setupViews()

        builder.setTitle(resources.getString(R.string.configure_button))
                .setView(dialogView as View)
                .setNeutralButton("Done") { _, _ ->

                    viewModel.detachedButton!!.name = dialogView.nameEditText.text.toString()

                    // Give precedence to 'autoDisabled'.. if that's not selected, check for
                    // 'autoState'.. if that's not selected, then turn off auto mode altogether.
                    viewModel.detachedButton!!.isAutoMode = dialogView.autoDisableSwitch.isChecked
                    viewModel.detachedButton!!.setEnabled(dialogView.enabledSwitch.isChecked)

                    if (dialogView.attachedSwitch.visibility == View.VISIBLE) {
                        viewModel.detachedButton!!.associatedBeacon = null

                        if (dialogView.attachedSwitch.isChecked) {
                            viewModel.associateButtonWithClosestBeacon()
                        }
                    }

                    viewModel.updateButton(viewModel.detachedButton!!,
                            {
                                Log.d("Button updated.")
                            },

                            {
                                Log.e("Exception while createOrUpdate Button.", it)
                                Toast.makeText(RBApplication.instance.applicationContext, "Failed to createOrUpdate Button.", Toast.LENGTH_SHORT).show()
                            }
                    )
                }

        val dialog = builder.create()

        dialog.window!!.attributes.windowAnimations = R.style.slideup_dialog_animation
        dialog.setCanceledOnTouchOutside(false)

        return dialog
    }

    private fun setupViews() {

        dialogView.nameEditText.setText(viewModel.detachedButton!!.name)

        dialogView.autoDisableSwitch.isChecked = viewModel.detachedButton!!.isAutoMode
        dialogView.enabledSwitch.isChecked = viewModel.detachedButton!!.isEnabled

        if (null == viewModel.detachedButton!!.associatedBeacon) {
            dialogView.attachedSwitch.gone()
            if (viewModel.isBeaconNearby()) {
                dialogView.attachedSwitch.show().isChecked = false
            }
        } else {
            // If the button is already attached, it doesn't matter what beacons are nearby...
            dialogView.attachedSwitch.show().isChecked = true
        }

        addConfigViews()
    }

    private fun addConfigViews() {

        viewModel.detachedButton?.apply {
            config.forEach {

                // NJD TODO need ot use DataBinding!

                LayoutInflater.from(activity).inflate(R.layout.config_row, null).apply {
                    findViewById<TextView>(R.id.name).text = it.name
                    findViewById<TextView>(R.id.value).text = it.value

                    dialogView.addView(this)
                }
            }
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

            val photoFile = viewModel.detachedButton!!.getPhotoFile(activity!!.filesDir, requestButtonState)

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

