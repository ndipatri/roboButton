package com.ndipatri.iot.roboButton.fragments

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.support.design.widget.Snackbar
import android.support.v4.app.Fragment
import android.support.v7.widget.LinearLayoutManager
import android.support.v7.widget.RecyclerView
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView

import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.enums.ButtonState
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.services.SystemStateService
import com.ndipatri.iot.roboButton.utils.RoboLogger
import com.ndipatri.iot.roboButton.views.ProgressView

import java.io.File

import io.realm.Realm
import io.realm.RealmResults

class ButtonsFragment : Fragment() {

    private val realm: Realm = Realm.getDefaultInstance()

    private var buttonsAdapter: ButtonsAdapter? = null

    private var mode: MODE
        get() = MODE.valueOf(arguments.getString("mode"))
        set(mode) = arguments.putString("mode", mode.name)

    enum class MODE {
        NEARBY,
        ALL
    }

    init {
        RBApplication.getInstance().graph.inject(this)
    }

    override fun onCreateView(inflater: LayoutInflater?, container: ViewGroup?, savedInstanceState: Bundle?): View? {

        val recyclerView = inflater!!.inflate(R.layout.fragment_nearby_buttons, container, false) as RecyclerView

        val relevantButtons = if (mode == MODE.ALL)
            Button.getAllConnectedButtons(realm)
        else
            Button.getAllNearbyButtons(realm)

        val adapter = ButtonsAdapter(relevantButtons)
        recyclerView.adapter = adapter
        recyclerView.setHasFixedSize(true)
        recyclerView.layoutManager = LinearLayoutManager(activity)

        return recyclerView
    }

    override fun onDestroyView() {
        super.onDestroyView()

        if (null != buttonsAdapter) {
            buttonsAdapter!!.stop()
        }

        realm.close()
    }

    inner class ButtonsAdapter internal constructor(internal var buttons: RealmResults<Button>?) : RecyclerView.Adapter<ViewHolder>() {

        init {
            buttons.addChangeListener { element ->
                Log.d("Button list updated: " + buttons)
                notifyDataSetChanged()
            }
        }

        internal fun stop() {
            if (null != buttons) {
                buttons!!.removeAllChangeListeners()
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            return ViewHolder(LayoutInflater.from(parent.context), parent)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val button = buttons!![position]

            holder.button = button
            holder.statusImageView.setImageResource(ButtonState.valueOf(button.state).drawableResourceId)
            holder.nameTextView.text = button.name

            if (ButtonState.valueOf(button.state).uiClickable) {
                holder.progressView.visibility = View.INVISIBLE
                holder.progressView.stop()
            } else {
                holder.progressView.visibility = View.VISIBLE
                holder.progressView.start(ButtonState.valueOf(button.state))
            }

            updateButtonImage(button, holder.buttonImageView)
        }

        private fun updateButtonImage(button: Button, buttonImageView: ImageView) {
            val buttonPhotoFile = button.getPhotoFile(activity.filesDir, ButtonState.valueOf(button.state))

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

                /* Associate the Bitmap to the ImageView */
                buttonImageView.setImageBitmap(bitmap)
                buttonImageView.visibility = View.VISIBLE
            } else {
                buttonImageView.visibility = View.INVISIBLE
            }
        }

        override fun getItemCount(): Int {
            return buttons!!.size
        }
    }

    internal inner class ViewHolder(inflater: LayoutInflater, parent: ViewGroup) : RecyclerView.ViewHolder(inflater.inflate(R.layout.card_button, parent, false)) {

        var button: Button? = null
        var statusImageView: ImageView
        var nameTextView: TextView
        var progressView: ProgressView
        var buttonImageView: ImageView

        init {

            statusImageView = itemView.findViewById(R.id.statusImageView)
            nameTextView = itemView.findViewById(R.id.titleTextView)
            progressView = itemView.findViewById(R.id.progressView)
            buttonImageView = itemView.findViewById(R.id.buttonImageView)

            statusImageView.setOnClickListener { v ->
                if (ButtonState.valueOf(button!!.state).uiClickable) {
                    Snackbar.make(v, "Toggling Button ...", Snackbar.LENGTH_LONG).show()
                    val toggleIntent = Intent(SystemStateService.BUTTON_TOGGLE_INTENT_ACTION)
                    toggleIntent.putExtra(SystemStateService.BUTTON_ID, button!!.id)
                    activity.sendBroadcast(toggleIntent)
                }
            }

            val editImageButton = itemView.findViewById<View>(R.id.editImageButton)
            editImageButton.setOnClickListener { v ->
                val dialog = ButtonDetailsDialogFragment.newInstance(button!!.id)
                dialog.show(fragmentManager, "button details dialog")
            }
        }
    }

    companion object {

        private val Log = RoboLogger(ButtonsFragment::class.java)

        fun newInstance(mode: MODE): ButtonsFragment {

            val buttonsFragment = ButtonsFragment()
            val args = Bundle()
            buttonsFragment.arguments = args

            buttonsFragment.mode = mode

            return buttonsFragment
        }
    }
}
