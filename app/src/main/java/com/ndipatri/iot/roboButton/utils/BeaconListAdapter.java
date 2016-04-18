package com.ndipatri.iot.roboButton.utils;

import android.content.Context;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.google.common.collect.ImmutableList;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.squareup.otto.Subscribe;

import java.util.List;
import java.util.Set;

/**
 * This class assumes that RegionDiscovery is already underway.
 */
public class BeaconListAdapter extends BaseAdapter {

    private static RoboLogger Log = new RoboLogger(BeaconListAdapter.class);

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
    public void onBeaconFound(BeaconFoundEvent beaconFoundEvent) {
        Log.d("onRegionFound(): " + beaconFoundEvent);
        updateBeaconList();
        notifyDataSetChanged();
    }

    @Subscribe
    public void onBeaconLost(BeaconLostEvent beaconLostEvent) {
        Log.d("onRegionLost(): " + beaconLostEvent);
        updateBeaconList();
        notifyDataSetChanged();
    }

    private void updateBeaconList() {
        eddystoneBeaconList = beaconDao.getNearbyBeacons();
        Log.d("updateBeaconList(): " + eddystoneBeaconList);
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

        holder.beaconIconImageView.setEnabled(true);

        if (localEddystoneBeacon.getCurrentDistance().isPresent()) {
            holder.currentDistance.setText("distance: " + localEddystoneBeacon.getCurrentDistance().get() + "ft");
        } else {
            holder.currentDistance.setText("distance: unknown.");
        }

        if (localEddystoneBeacon.getDistanceThreshold().isPresent()) {
            holder.distanceThreshold.setText("threshold: " + localEddystoneBeacon.getDistanceThreshold().get() + "ft");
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
        final TextView distanceThreshold;
        final TextView temperatureTextView;
        final TextView currentDistance;
        final TextView voltageTextView;
        final ViewGroup detailViewGroup;
        final View infoImageView;
        final View beaconIconImageView;

        ViewHolder(View view) {
            nameTextView = (TextView) view.findViewWithTag("name");
            distanceThreshold = (TextView) view.findViewWithTag("distanceThreshold");
            temperatureTextView = (TextView) view.findViewWithTag("temperature");
            currentDistance = (TextView) view.findViewWithTag("currentDistance");
            voltageTextView = (TextView) view.findViewWithTag("voltage");
            detailViewGroup = (ViewGroup) view.findViewWithTag("detailViewGroup");
            infoImageView = (View) view.findViewWithTag("infoImageView");
            beaconIconImageView = (View) view.findViewWithTag("beaconIconImageView");
        }
    }
}
