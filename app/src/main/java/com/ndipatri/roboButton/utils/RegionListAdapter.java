package com.ndipatri.roboButton.utils;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.ndipatri.roboButton.R;
import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.events.RegionFoundEvent;
import com.ndipatri.roboButton.events.RegionLostEvent;
import com.ndipatri.roboButton.events.RegionTelemetryEvent;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.squareup.otto.Subscribe;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import javax.inject.Inject;

/**
 * This class assumes that RegionDiscovery is already underway.
 */
public class RegionListAdapter extends BaseAdapter {

    private static final String TAG = RegionListAdapter.class.getCanonicalName();

    @Inject
    BusProvider busProvider;

    private Set<EddystoneBeacon> eddystoneBeaconSet = new TreeSet<>();

    private List<EddystoneBeacon> eddystoneBeaconList = new ArrayList<>();
    private LayoutInflater inflater;
    private Context context;

    public RegionListAdapter(Context context) {
        this.context = context;
        this.inflater = LayoutInflater.from(context);

        ((RBApplication)context.getApplicationContext()).getGraph().inject(this);
    }

    public void start() {
        busProvider.register(this);
    }

    public void stop() {
        busProvider.unregister(this);
    }

    @Subscribe
    public void onRegionFound(RegionFoundEvent regionFoundEvent) {
        addRegion(regionFoundEvent.eddystoneBeacon, false);
    }

    @Subscribe
    public void onRegionTelemetryEvent(RegionTelemetryEvent regionTelemetryEvent) {
        addRegion(regionTelemetryEvent.eddystoneBeacon, true);
    }

    public void addRegion(EddystoneBeacon foundEddystoneBeacon, boolean overwrite) {
        if (overwrite || !eddystoneBeaconSet.contains(foundEddystoneBeacon)) {
            eddystoneBeaconSet.remove(foundEddystoneBeacon);
            eddystoneBeaconSet.add(foundEddystoneBeacon);
        }

        eddystoneBeaconList.clear();
        eddystoneBeaconList.addAll(eddystoneBeaconSet);

        notifyDataSetChanged();
    }

    @Subscribe
    public void onRegionLost(RegionLostEvent regionLostEvent) {
        removeRegion(regionLostEvent.eddystoneBeacon);
    }

    public void removeRegion(EddystoneBeacon lostEddystoneBeacon) {
        eddystoneBeaconSet.remove(lostEddystoneBeacon);

        eddystoneBeaconList.clear();
        eddystoneBeaconList.addAll(eddystoneBeaconSet);

        notifyDataSetChanged();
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

    private void bind(EddystoneBeacon localEddystoneBeacon, View view) {
        final ViewHolder holder = (ViewHolder) view.getTag();

        holder.nameTextView.setText(localEddystoneBeacon.getName());

        holder.macTextView.setText(localEddystoneBeacon.getHardwareAddress());

        if (localEddystoneBeacon.getRssi().isPresent()) {
            holder.rssiTextView.setText("RSSI: " + localEddystoneBeacon.getRssi().get());
        }

        if (localEddystoneBeacon.getTxPower().isPresent()) {
            holder.txPowerTextView.setText("TxPower: " + localEddystoneBeacon.getTxPower().get());
        }

        if (localEddystoneBeacon.getTemperature().isPresent()) {
            holder.temperatureTextView.setText("Temp: " + localEddystoneBeacon.getTemperature().get());
        }

        if (localEddystoneBeacon.getBatteryVoltage().isPresent()) {
            holder.voltageTextView.setText("Volts: " + localEddystoneBeacon.getBatteryVoltage().get());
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

        ViewHolder(View view) {
            nameTextView = (TextView) view.findViewWithTag("name");
            macTextView = (TextView) view.findViewWithTag("mac");
            txPowerTextView = (TextView) view.findViewWithTag("txPower");
            temperatureTextView = (TextView) view.findViewWithTag("temperature");
            rssiTextView = (TextView) view.findViewWithTag("rssi");
            voltageTextView = (TextView) view.findViewWithTag("voltage");
            detailViewGroup = (ViewGroup) view.findViewWithTag("detailViewGroup");
            infoImageView = (View) view.findViewWithTag("infoImageView");
        }
    }
}
