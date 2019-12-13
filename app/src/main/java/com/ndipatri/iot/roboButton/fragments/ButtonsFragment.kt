package com.ndipatri.iot.roboButton.fragments

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProviders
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
import kotlinx.android.synthetic.main.card_button.view.*
import java.lang.IllegalArgumentException

class ButtonsFragment : Fragment() {

    private lateinit var buttonsAdapter: ButtonsAdapter

    lateinit var viewModel: ButtonsFragmentViewModel

    init {
        RBApplication.instance.graph.inject(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // This manages all Activity state.. both storage of state and transitions from one state
        // to another
        viewModel = ViewModelProviders.of(this).get(ButtonsFragmentViewModel::class.java)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {

        Log.d("onCreateView()")

        val recyclerView = inflater!!.inflate(R.layout.fragment_buttons, container, false) as RecyclerView

        val safeArgs: ButtonsFragmentArgs by navArgs()
        viewModel.initialize(safeArgs.mode)

        buttonsAdapter = ButtonsAdapter()
        recyclerView.adapter = buttonsAdapter
        recyclerView.setHasFixedSize(true)
        recyclerView.layoutManager = LinearLayoutManager(activity)

        return recyclerView
    }

    override fun onResume() {
        super.onResume()

        viewModel.relevantButtons.value?.takeIf { it.isEmpty() }.let {
            navigateToGeoMap()
        }

        registerForRelevantButtons()
    }

    private fun registerForRelevantButtons() {
        viewModel.relevantButtons.observe(this, Observer {relevantButtons ->
            Log.d("Button list updated: $relevantButtons")

            if (viewModel.mode == MODE.NEARBY && relevantButtons.isEmpty()) {
                navigateToGeoMap()
            } else {
                buttonsAdapter.notifyDataSetChanged()
            }
        })
    }

    internal inner class ButtonsAdapter : RecyclerView.Adapter<ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            return ViewHolder(LayoutInflater.from(parent.context), parent)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {

            val button = viewModel.relevantButtons.value!![position]

            holder.button = button
            holder.statusImageView.setImageResource(ButtonState.valueOf(button.state).drawableResourceId)
            holder.nameTextView.text = button.name

            if (ButtonState.valueOf(button.state).uiClickable) {
                holder.progressView.hide().stop()
            } else {
                holder.progressView.show().start(ButtonState.valueOf(button.state))
            }

            viewModel.renderButtonBitmap(button,
                                         holder.buttonImageView.width,
                                         holder.buttonImageView.height).let { bitmap ->
                if (bitmap != null) {
                    holder.buttonImageView.show().setImageBitmap(bitmap)
                } else {
                    holder.buttonImageView.hide()
                }
            }
        }

        override fun getItemCount(): Int {
            return viewModel.relevantButtons.value?. size ?: 0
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
