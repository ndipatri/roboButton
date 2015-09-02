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
import com.ndipatri.roboButton.models.Region;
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

    private Set<Region> regionSet = new TreeSet<>();

    private List<Region> regionList = new ArrayList<>();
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
        addRegion(regionFoundEvent.region, false);
    }

    @Subscribe
    public void onRegionTelemetryEvent(RegionTelemetryEvent regionTelemetryEvent) {
        addRegion(regionTelemetryEvent.region, true);
    }

    public void addRegion(Region foundRegion, boolean overwrite) {
        if (overwrite || !regionSet.contains(foundRegion)) {
            regionSet.remove(foundRegion);
            regionSet.add(foundRegion);
        }

        regionList.clear();
        regionList.addAll(regionSet);

        notifyDataSetChanged();
    }

    @Subscribe
    public void onRegionLost(RegionLostEvent regionLostEvent) {
        removeRegion(regionLostEvent.region);
    }

    public void removeRegion(Region lostRegion) {
        regionSet.remove(lostRegion);

        regionList.clear();
        regionList.addAll(regionSet);

        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return regionList.size();
    }

    @Override
    public Region getItem(int position) {
        return regionList.get(position);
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

    private void bind(Region localRegion, View view) {
        final ViewHolder holder = (ViewHolder) view.getTag();

        holder.nameTextView.setText(localRegion.getName());

        holder.macTextView.setText(localRegion.getHardwareAddress());

        if (localRegion.getRssi().isPresent()) {
            holder.rssiTextView.setText("RSSI: " + localRegion.getRssi().get());
        }

        if (localRegion.getTxPower().isPresent()) {
            holder.txPowerTextView.setText("TxPower: " + localRegion.getTxPower().get());
        }

        if (localRegion.getTemperature().isPresent()) {
            holder.temperatureTextView.setText("Temp: " + localRegion.getTemperature().get());
        }

        if (localRegion.getBatteryVoltage().isPresent()) {
            holder.voltageTextView.setText("Volts: " + localRegion.getBatteryVoltage().get());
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
