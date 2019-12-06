package com.ndipatri.iot.roboButton.fragments

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.navigation.findNavController
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.enums.ButtonState
import com.ndipatri.iot.roboButton.enums.MODE
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.services.AppIndexingUpdateService
import com.ndipatri.iot.roboButton.services.SystemStateService
import com.ndipatri.iot.roboButton.utils.RoboLogger
import com.ndipatri.iot.roboButton.views.ProgressView
import com.ndipatri.iot.roboButton.views.hide
import com.ndipatri.iot.roboButton.views.show
import io.realm.Realm
import io.realm.RealmResults
import kotlinx.android.synthetic.main.card_button.view.*
import java.lang.IllegalArgumentException

class ButtonsFragment : Fragment() {

    private val realm: Realm = Realm.getDefaultInstance()

    private lateinit var relevantButtons: RealmResults<Button>

    private lateinit var buttonsAdapter: ButtonsAdapter

    private lateinit var mode: MODE

    init {
        RBApplication.instance.graph.inject(this)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {

        Log.d("onCreateView()")

        val recyclerView = inflater!!.inflate(R.layout.fragment_buttons, container, false) as RecyclerView

        val safeArgs: ButtonsFragmentArgs by navArgs()
        mode = safeArgs.mode

        relevantButtons =
                if (mode == MODE.ALL)
                    Button.getAllConnectedButtons(realm)
                else
                    Button.getAllNearbyButtons(realm)

        buttonsAdapter = ButtonsAdapter(relevantButtons!!)
        recyclerView.adapter = buttonsAdapter
        recyclerView.setHasFixedSize(true)
        recyclerView.layoutManager = LinearLayoutManager(activity)

        return recyclerView
    }

    override fun onResume() {
        super.onResume()

        if (relevantButtons.isEmpty()) {
            navigateToGeoMap()
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        buttonsAdapter.stop()

        realm.close()
    }

    internal inner class ButtonsAdapter(private var buttons: RealmResults<Button>) : RecyclerView.Adapter<ViewHolder>() {

        init {
            buttons.addChangeListener { buttons ->
                Log.d("Button list updated: $buttons")

                if (mode == MODE.NEARBY && buttons.isEmpty()) {
                    navigateToGeoMap()
                } else {
                    notifyDataSetChanged()
                }
            }
        }

        internal fun stop() = buttons.removeAllChangeListeners()

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            return ViewHolder(LayoutInflater.from(parent.context), parent)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {

            val button = buttons[position]!!

            holder.button = button
            holder.statusImageView.setImageResource(ButtonState.valueOf(button.state).drawableResourceId)
            holder.nameTextView.text = button.name

            if (ButtonState.valueOf(button.state).uiClickable) {
                holder.progressView.hide().stop()
            } else {
                holder.progressView.show().start(ButtonState.valueOf(button.state))
            }

            updateButtonImage(button, holder.buttonImageView)
        }

        private fun updateButtonImage(button: Button, buttonImageView: ImageView) {
            val buttonPhotoFile = button.getPhotoFile(activity!!.filesDir, ButtonState.valueOf(button.state))

            if (buttonPhotoFile.exists()) {

                /* Get the size of the ImageView */
                val targetW = buttonImageView.width
                val targetH = buttonImageView.height

                /* Get the size of the image */
                val bmOptions = BitmapFactory.Options()
                bmOptions.inJustDecodeBounds = true
                BitmapFactory.decodeFile(buttonPhotoFile.absolutePath, bmOptions)
                val photoW = bmOptions.outWidth
                val photoH = bmOptions.outHeight

                /* Figure out which way needs to be reduced less */
                var scaleFactor = 1
                if (targetW > 0 || targetH > 0) {
                    scaleFactor = Math.min(photoW / targetW, photoH / targetH)
                }

                /* Set bitmap options to scale the image decode target */
                bmOptions.inJustDecodeBounds = false
                bmOptions.inSampleSize = scaleFactor

                /* Decode the JPEG file into a Bitmap */
                val bitmap = BitmapFactory.decodeFile(buttonPhotoFile.absolutePath, bmOptions)

                buttonImageView.show().setImageBitmap(bitmap)
            } else {
                buttonImageView.hide()
            }
        }

        override fun getItemCount(): Int {
            return buttons.size
        }
    }

    private fun navigateToGeoMap() {
        if (isAdded) {
            try {
                findNavController().navigate(R.id.geoMapAction)
            } catch (e: IllegalArgumentException) {
                Log.e("Double tap detected.", e)
            }
        }
    }

    internal inner class ViewHolder(inflater: LayoutInflater, parent: ViewGroup) : RecyclerView.ViewHolder(inflater.inflate(R.layout.card_button, parent, false)) {

        // we'll assume that this button is defined before any of these view
        // elements could be used.
        lateinit var button: Button

        val statusImageView: ImageView = itemView.statusImageView
        val nameTextView: TextView = itemView.titleTextView
        val buttonImageView: ImageView = itemView.buttonImageView

        // NJD TODO - for some reason, kotlin extensions can't dereference this one ..
        // maybe because it's a custom view?
        val progressView: ProgressView = itemView.findViewById(R.id.progressView)

        init {
            statusImageView.setOnClickListener { v ->
                if (ButtonState.valueOf(button.state).uiClickable) {
                    Snackbar.make(v, "Toggling Button ...", Snackbar.LENGTH_LONG).show()
                    val toggleIntent = Intent(SystemStateService.BUTTON_TOGGLE_INTENT_ACTION)
                    toggleIntent.putExtra(SystemStateService.BUTTON_ID, button.id)
                    activity!!.sendBroadcast(toggleIntent)

                    // NJD TODO - just a hack to allow for immediate indexing of app..
                    AppIndexingUpdateService.enqueueWork(activity!!)
                }
            }

            val editImageButton = itemView.findViewById<View>(R.id.editImageButton)
            editImageButton.setOnClickListener { v ->
                val dialog = ButtonDetailsDialogFragment.newInstance(button.id)
                dialog.show(fragmentManager!!, "button details dialog")
            }
        }
    }

    companion object {
        private val Log = RoboLogger(ButtonsFragment::class.java)
    }
}
