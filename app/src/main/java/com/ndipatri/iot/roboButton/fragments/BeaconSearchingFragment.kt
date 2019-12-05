package com.ndipatri.iot.roboButton.fragments

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.realm.Realm

class BeaconSearchingFragment : Fragment() {

    private var realm: Realm = Realm.getDefaultInstance()

    private var nearbyBeacons = EddystoneBeacon.getAllBeaconsOrderedByDistance(realm)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_beacon_searching, container, false)
    }

    override fun onResume() {
        super.onResume()

        nearbyBeacons.addChangeListener { beacons ->
            if (!nearbyBeacons.isEmpty()) {
                // NJD TODO - not sure why, but the Directions don't work when using multiple
                // NavFragments, as we're doing in this project...
                LOG.d("Navigating to BeaconStatus fragment...")
                findNavController().navigate(R.id.beaconStatusDestination)
            }
        }
    }

    override fun onPause() {
        super.onPause()

        nearbyBeacons.removeAllChangeListeners()
    }

    override fun onDestroy() {
        super.onDestroy()

        realm.close()
    }

    companion object {
        private val LOG = RoboLogger(BeaconSearchingFragment::class.java)
    }
}

