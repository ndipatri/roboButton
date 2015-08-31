package com.ndipatri.roboButton.utils;

import android.content.Context;
import android.os.RemoteException;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.google.android.apps.common.testing.deps.guava.eventbus.Subscribe;
import com.ndipatri.roboButton.R;
import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.RegionDiscoveryProvider;
import com.ndipatri.roboButton.events.RegionFoundEvent;
import com.ndipatri.roboButton.events.RegionLostEvent;
import com.ndipatri.roboButton.models.Region;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import javax.inject.Inject;

public class RegionListAdapter extends BaseAdapter {

    private static final String TAG = RegionListAdapter.class.getCanonicalName();

    @Inject
    RegionDiscoveryProvider regionDiscoveryProvider;

    @Inject
    BusProvider busProvider;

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
        regionDiscoveryProvider.startRegionDiscovery(false);
    }

    public void stop() {
        try {
            regionDiscoveryProvider.stopRegionDiscovery();
        } catch (RemoteException e) {
            Log.e(TAG, "Exception while stopping RegionDiscovery.", e);
        }

        busProvider.unregister(this);
    }

    @Subscribe
    public void onRegionFound(RegionFoundEvent regionFoundEvent) {
        addRegion(regionFoundEvent.region);
    }

    public void addRegion(Region foundRegion) {
        regionList.add(foundRegion);

        notifyDataSetChanged();
    }

    @Subscribe
    public void onRegionLost(RegionLostEvent regionLostEvent) {
        removeRegion(regionLostEvent.region);
    }

    public void removeRegion(Region lostRegion) {
        regionList.remove(lostRegion);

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

        /**
         *
         *  NJD - When region contains more details, put it here.
         *
        holder.macTextView.setText(String.format("MAC: %s (%.2fm)", beacon.getMacAddress(), Utils.computeAccuracy(beacon)));
        holder.majorTextView.setText("Major: " + beacon.getMajor());
        holder.minorTextView.setText("Minor: " + beacon.getMinor());
        holder.measuredPowerTextView.setText("MPower: " + beacon.getMeasuredPower());
        holder.rssiTextView.setText("RSSI: " + beacon.getRssi());
         **/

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
        final TextView majorTextView;
        final TextView minorTextView;
        final TextView measuredPowerTextView;
        final TextView rssiTextView;
        final ViewGroup detailViewGroup;
        final View infoImageView;

        ViewHolder(View view) {
            nameTextView = (TextView) view.findViewWithTag("name");
            macTextView = (TextView) view.findViewWithTag("mac");
            majorTextView = (TextView) view.findViewWithTag("major");
            minorTextView = (TextView) view.findViewWithTag("minor");
            measuredPowerTextView = (TextView) view.findViewWithTag("mpower");
            rssiTextView = (TextView) view.findViewWithTag("rssi");
            detailViewGroup = (ViewGroup) view.findViewWithTag("detailViewGroup");
            infoImageView = (View) view.findViewWithTag("infoImageView");
        }
    }
}
