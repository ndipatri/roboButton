package com.ndipatri.iot.roboButton.activities

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.AdapterView
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.fragments.BeaconDetailsDialogFragment
import com.ndipatri.iot.roboButton.utils.BeaconListAdapter
import kotlinx.android.synthetic.main.activity_view_nearby_beacons.*

/**
 * Displays list of found beacons sorted by RSSI.
 * Starts new activity with selected beacon if activity was provided.
 */
class ViewNearbyBeaconsActivity : RoboBaseActivity() {

    private var beaconListAdapter = BeaconListAdapter(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_view_nearby_beacons)

        actionBar?.setDisplayHomeAsUpEnabled(true)

        // Configure device list.
        deviceList.adapter = beaconListAdapter
        deviceList.onItemClickListener = AdapterView.OnItemClickListener { _, _, position, _ ->
            val beacon = beaconListAdapter.getItem(position)

            val dialog = BeaconDetailsDialogFragment.newInstance(beacon.hardwareAddress)
            dialog.show(supportFragmentManager, "beacon details dialog")
        }

    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.scan_menu, menu)
        val refreshItem = menu.findItem(R.id.refresh)
        refreshItem.setActionView(R.layout.actionbar_indeterminate_progress)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onResume() {
        super.onResume()

        beaconListAdapter.start()
    }

    override fun onPause() {
        super.onPause()

        beaconListAdapter.stop()
    }
}
