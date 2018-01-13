package com.ndipatri.iot.roboButton.activities;

import android.app.ActionBar;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ListView;

import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.fragments.BeaconDetailsDialogFragment;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.BeaconListAdapter;

import javax.inject.Inject;

/**
 * Displays list of found beacons sorted by RSSI.
 * Starts new activity with selected beacon if activity was provided.
 */
public class ViewNearbyBeaconsActivity extends RoboBaseActivity {

    protected BeaconListAdapter beaconListAdapter;

    public ViewNearbyBeaconsActivity() {
        RBApplication.getInstance().getGraph().inject(this);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_view_nearby_beacons);

        ActionBar actionBar = getActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        beaconListAdapter = new BeaconListAdapter(this);
        beaconListAdapter.start();

        // Configure device list.
        ListView list = (ListView) findViewById(R.id.device_list);
        list.setAdapter(beaconListAdapter);
        list.setOnItemClickListener(createOnItemClickListener());
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.scan_menu, menu);
        MenuItem refreshItem = menu.findItem(R.id.refresh);
        refreshItem.setActionView(R.layout.actionbar_indeterminate_progress);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onResume() {
        super.onResume();

        beaconListAdapter.start();
    }

    @Override
    protected void onPause() {
        super.onPause();

        beaconListAdapter.stop();
    }

    private AdapterView.OnItemClickListener createOnItemClickListener() {
        return new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {

                EddystoneBeacon beacon = beaconListAdapter.getItem(position);

                BeaconDetailsDialogFragment dialog = BeaconDetailsDialogFragment.Companion.newInstance(beacon.getHardwareAddress());
                dialog.show(getSupportFragmentManager().beginTransaction(), "beacon details dialog");
            }
        };
    }
}
