package com.ndipatri.roboButton.activities;

import android.app.ActionBar;
import android.app.Activity;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ListView;

import com.ndipatri.roboButton.R;
import com.ndipatri.roboButton.utils.BeaconListAdapter;

/**
 * Displays list of found beacons sorted by RSSI.
 * Starts new activity with selected beacon if activity was provided.
 */
public class ViewNearbyBeaconsActivity extends Activity {

    private BeaconListAdapter beaconListAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_view_nearby_beacons);

        ActionBar actionBar = getActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        // Configure device list.
        beaconListAdapter = new BeaconListAdapter(this, "ndipatri@gmail.com");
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
                // NJD TODO - Need to add ability to 'un pair' a beacon from here

            }
        };
    }
}
