package com.ndipatri.roboButton.utils;

import android.content.Context;
import android.support.annotation.Nullable;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;
import android.widget.Toast;

import com.google.common.collect.ImmutableList;
import com.ndipatri.roboButton.R;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.events.BeaconFoundEvent;
import com.ndipatri.roboButton.events.BeaconLostEvent;
import com.ndipatri.roboButton.fragments.ButtonDetailsDialogFragment;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.squareup.otto.Subscribe;

import java.util.List;

/**
 * This class assumes that RegionDiscovery is already underway.
 */
public class BeaconListAdapter extends BaseAdapter {

    private static final String TAG = BeaconListAdapter.class.getCanonicalName();

    protected final Context context;
    protected final BusProvider busProvider;
    protected final BeaconDao beaconDao;

    private List<EddystoneBeacon> eddystoneBeaconList;
    private LayoutInflater inflater;

    public BeaconListAdapter(final Context context,
                             final BusProvider busProvider,
                             final BeaconDao beaconDao) {

        this.context = context;
        this.busProvider = busProvider;
        this.beaconDao = beaconDao;

        this.inflater = LayoutInflater.from(context);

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
