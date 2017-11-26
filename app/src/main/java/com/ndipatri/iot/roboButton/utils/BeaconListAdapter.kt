package com.ndipatri.iot.roboButton.utils

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import io.realm.Realm
import io.realm.RealmResults

class BeaconListAdapter(val context: Context): BaseAdapter() {

    private val inflater: LayoutInflater =  LayoutInflater.from(context)
    private var realm: Realm = Realm.getDefaultInstance()
    private var eddystoneBeaconList: RealmResults<EddystoneBeacon> = EddystoneBeacon.Companion.getAllBeaconsOrderedByDistance(realm)

    fun start() {
        eddystoneBeaconList = EddystoneBeacon.Companion.getAllBeaconsOrderedByDistance(realm)
        eddystoneBeaconList.addChangeListener { _ -> notifyDataSetChanged() }
    }

    fun stop() {
        realm.close()
    }

    override fun getCount(): Int {
        return eddystoneBeaconList.size
    }

    override fun getItem(position: Int): EddystoneBeacon {
        return eddystoneBeaconList.get(position)
    }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        var inflatedView = inflateIfRequired(convertView, position, parent)
        bind(getItem(position) as EddystoneBeacon, inflatedView)

        return inflatedView
    }

    override fun getItemId(position: Int): Long {
        return position.toLong()
    }

    private fun bind(localEddystoneBeacon: EddystoneBeacon, view: View) {
        val holder = view.tag as ViewHolder

        holder.nameTextView.text = localEddystoneBeacon.description

        holder.beaconIconImageView.isEnabled = true

        if (localEddystoneBeacon.inRange) {
            holder.currentDistance.text = "distance: " + localEddystoneBeacon.currentDistance + "ft"
        } else {
            holder.currentDistance.text = "distance: unknown."
        }

        holder.distanceThreshold.text = "threshold: " + localEddystoneBeacon.distanceThreshold + "ft"

        if (localEddystoneBeacon.temperatureInFahrenheit != null) {
            holder.temperatureTextView.text = "Temp: " + localEddystoneBeacon.temperatureInFahrenheit!!
        }

        if (localEddystoneBeacon.batteryVoltage != null) {
            holder.voltageTextView.text = "Volts: " + localEddystoneBeacon.batteryVoltage!!
        }

        holder.infoImageView.setOnClickListener {
            if (holder.detailViewGroup.visibility == View.VISIBLE) {
                holder.detailViewGroup.visibility = View.GONE
            } else {
                holder.detailViewGroup.visibility = View.VISIBLE
            }
        }
    }

    private fun inflateIfRequired(view: View?, position: Int, parent: ViewGroup?): View {

        var inflatedView = view
        if (null == inflatedView) {
            inflatedView = inflater.inflate(R.layout.beacon_row, null) as View
            inflatedView!!.setTag(ViewHolder(inflatedView))
        }

        return inflatedView
    }

    class ViewHolder(val view: View) {
        val nameTextView: TextView = view.findViewWithTag("name")
        val distanceThreshold: TextView = view.findViewWithTag("distanceThreshold")
        val temperatureTextView: TextView = view.findViewWithTag("temperature")
        val currentDistance: TextView = view.findViewWithTag("currentDistance")
        val voltageTextView: TextView = view.findViewWithTag("voltage")
        val detailViewGroup: ViewGroup = view.findViewWithTag("detailViewGroup")
        val infoImageView: View = view.findViewWithTag("infoImageView")
        val beaconIconImageView: View = view.findViewWithTag("beaconIconImageView")
    }
}