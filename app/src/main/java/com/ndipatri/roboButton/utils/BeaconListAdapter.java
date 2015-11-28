package com.ndipatri.roboButton.utils;

import android.content.Context;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.apps.common.testing.deps.guava.base.Optional;
import com.google.android.apps.common.testing.deps.guava.collect.Lists;
import com.google.common.collect.ImmutableList;
import com.ndipatri.roboButton.R;
import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.events.BeaconFoundEvent;
import com.ndipatri.roboButton.events.BeaconLostEvent;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconProvider;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconProviderImpl;
import com.ndipatri.roboButton.providers.eddystone.google.models.Beacon;
import com.squareup.okhttp.Callback;
import com.squareup.okhttp.Request;
import com.squareup.okhttp.Response;
import com.squareup.otto.Subscribe;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import javax.inject.Inject;

/**
 * This class assumes that RegionDiscovery is already underway.
 */
public class BeaconListAdapter extends BaseAdapter {

    private static final String TAG = BeaconListAdapter.class.getCanonicalName();

    @Inject
    BusProvider busProvider;

    @Inject
    BeaconDao beaconDao;

    protected Context context;

    private ProximityBeaconProvider proximityBeaconProvider;

    private List<EddystoneBeacon> eddystoneBeaconList;
    private LayoutInflater inflater;

    public BeaconListAdapter(final Context context, String googleAccountName) {
        this.inflater = LayoutInflater.from(context);

        this.context = context;

        ((RBApplication)context.getApplicationContext()).getGraph().inject(this);

        // NJD TODO - Use DI for this
        proximityBeaconProvider = new ProximityBeaconProviderImpl(context, googleAccountName);

        updateBeaconList();
    }

    public void start() {
        busProvider.register(this);
    }

    public void stop() {
        busProvider.unregister(this);
    }

    @Subscribe
    public void onRegionFound(BeaconFoundEvent beaconFoundEvent) {
        Log.d(TAG, "onRegionFound(): " + beaconFoundEvent);
        updateBeaconList();
        notifyDataSetChanged();
    }

    @Subscribe
    public void onRegionLost(BeaconLostEvent beaconLostEvent) {
        Log.d(TAG, "onRegionLost(): " + beaconLostEvent);
        updateBeaconList();
        notifyDataSetChanged();
    }

    private void updateBeaconList() {
        eddystoneBeaconList = ImmutableList.copyOf(beaconDao.getNearbyBeacons());
    }

    @Override
    public int getCount() {
        return eddystoneBeaconList.size();
    }

    @Override
    public EddystoneBeacon getItem(int position) {
        return eddystoneBeaconList.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View view, ViewGroup parent) {
        view = inflateIfRequired(view, position, parent);
        bind(getItem(position), view);
        return view;
    }

    private void bind(final EddystoneBeacon localEddystoneBeacon, View view) {
        final ViewHolder holder = (ViewHolder) view.getTag();

        holder.nameTextView.setText(localEddystoneBeacon.getName());

        holder.macTextView.setText(localEddystoneBeacon.getHardwareAddress());
        holder.beaconIconImageView.setEnabled(true);

        final Beacon apiBeacon = new Beacon(localEddystoneBeacon);
        final Optional<JSONObject> apiBeaconJson = apiBeacon.toJson();
        if (apiBeaconJson.isPresent()) {
            holder.beaconIconImageView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    holder.beaconIconImageView.setEnabled(false);
                    proximityBeaconProvider.registerBeacon(new Callback() {
                        public void onFailure(Request request, IOException e) {
                            Toast.makeText(context, "ProximityAPI: Failed to register.", Toast.LENGTH_SHORT).show();
                            holder.beaconIconImageView.setEnabled(true);
                        }

                        @Override
                        public void onResponse(final Response response) throws IOException {
                            String body = response.body().string();
                            Log.d(TAG, "ProximityAPI: Response body (" + body + ").");
                            if (response.isSuccessful()) {
                                try {
                                    JSONObject json = new JSONObject(body);
                                    if (json.length() > 0) {
                                        // Activate, deactivate and decommission return empty responses. Register returns
                                        // a beacon object.

                                        // NJD TODO - Could proceed to update beacon or set meta data... for now do nothing.
                                        Beacon responseBeacon = new Beacon(json);
                                    }
                                } catch (JSONException e) {
                                    Toast.makeText(context, "ProximityAPI: Failed to register.", Toast.LENGTH_SHORT).show();
                                    Log.d(TAG, "Failed to render Beacon from JSON.");
                                }
                            } else {
                                Toast.makeText(context, "ProximityAPI: Unsuccessful request.", Toast.LENGTH_SHORT).show();
                            }
                            holder.beaconIconImageView.setEnabled(true);
                        }
                    }, apiBeaconJson.get());
                }
            });
        }

        if (localEddystoneBeacon.getRssi() != null) {
            holder.rssiTextView.setText("RSSI: " + localEddystoneBeacon.getRssi());
        }

        if (localEddystoneBeacon.getTxPower() != null) {
            holder.txPowerTextView.setText("TxPower: " + localEddystoneBeacon.getTxPower());
        }

        if (localEddystoneBeacon.getTemperature() != null) {
            holder.temperatureTextView.setText("Temp: " + localEddystoneBeacon.getTemperature());
        }

        if (localEddystoneBeacon.getBatteryVoltage() != null) {
            holder.voltageTextView.setText("Volts: " + localEddystoneBeacon.getBatteryVoltage());
        }

        holder.infoImageView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder.detailViewGroup.getVisibility() == View.VISIBLE) {
                    holder.detailViewGroup.setVisibility(View.GONE);
                } else {
                    holder.detailViewGroup.setVisibility(View.VISIBLE);
                }
            }
        });
    }

    private View inflateIfRequired(View view, int position, ViewGroup parent) {
        if (view == null) {
            view = inflater.inflate(R.layout.beacon_row, null);
            view.setTag(new ViewHolder(view));
        }
        return view;
    }

    static class ViewHolder {
        final TextView nameTextView;
        final TextView macTextView;
        final TextView txPowerTextView;
        final TextView temperatureTextView;
        final TextView rssiTextView;
        final TextView voltageTextView;
        final ViewGroup detailViewGroup;
        final View infoImageView;
        final View beaconIconImageView;

        ViewHolder(View view) {
            nameTextView = (TextView) view.findViewWithTag("name");
            macTextView = (TextView) view.findViewWithTag("mac");
            txPowerTextView = (TextView) view.findViewWithTag("txPower");
            temperatureTextView = (TextView) view.findViewWithTag("temperature");
            rssiTextView = (TextView) view.findViewWithTag("rssi");
            voltageTextView = (TextView) view.findViewWithTag("voltage");
            detailViewGroup = (ViewGroup) view.findViewWithTag("detailViewGroup");
            infoImageView = (View) view.findViewWithTag("infoImageView");
            beaconIconImageView = (View) view.findViewWithTag("beaconIconImageView");
        }
    }
}
