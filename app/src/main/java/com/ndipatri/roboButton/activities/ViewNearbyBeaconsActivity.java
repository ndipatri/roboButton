package com.ndipatri.roboButton.activities;

import android.app.ActionBar;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ListView;

import com.google.android.gms.common.AccountPicker;
import com.ndipatri.roboButton.R;
import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.fragments.BeaconDetailsDialogFragment;
import com.ndipatri.roboButton.fragments.ButtonDetailsDialogFragment;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconProvider;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconProviderImpl;
import com.ndipatri.roboButton.utils.BeaconListAdapter;

import javax.inject.Inject;

/**
 * Displays list of found beacons sorted by RSSI.
 * Starts new activity with selected beacon if activity was provided.
 */
public class ViewNearbyBeaconsActivity extends Activity {

    @Inject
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

                BeaconDetailsDialogFragment dialog = BeaconDetailsDialogFragment.newInstance(beacon.getHardwareAddress());
                dialog.show(getFragmentManager().beginTransaction(), "beacon details dialog");
            }
        };
    }

    // NJD TODO
    private void pickUserAccount() {
        String[] accountTypes = new String[]{"com.google"};
        Intent intent = AccountPicker.newChooseAccountIntent(
                null, null, accountTypes, false, null, null, null, null);
        startActivityForResult(intent, ProximityBeaconProviderImpl.REQUEST_CODE_PICK_ACCOUNT);
    }
}
