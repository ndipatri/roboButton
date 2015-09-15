package com.ndipatri.roboButton.utils;

import android.content.Context;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.ndipatri.roboButton.R;
import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.events.BeaconFoundEvent;
import com.ndipatri.roboButton.events.BeaconLostEvent;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconProvider;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconProviderImpl;
import com.squareup.otto.Subscribe;

import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import rx.subscriptions.CompositeSubscription;

/**
 * This class assumes that RegionDiscovery is already underway.
 */
public class BeaconListAdapter extends BaseAdapter {

    private static final String TAG = BeaconListAdapter.class.getCanonicalName();

    @Inject
    BusProvider busProvider;

    @Inject
    BeaconDao beaconDao;

    private CompositeSubscription subscriptions = new CompositeSubscription();
    private ProximityBeaconProvider proximityBeaconProvider;

    private List<EddystoneBeacon> eddystoneBeaconList = new ArrayList<>();
    private LayoutInflater inflater;

    public BeaconListAdapter(final Context context, String googleAccountName) {
        this.inflater = LayoutInflater.from(context);

        ((RBApplication)context.getApplicationContext()).getGraph().inject(this);

        proximityBeaconProvider = new ProximityBeaconProviderImpl(context, googleAccountName);

        updateBeaconList();
    }

    public void start() {
        subscriptions = RxUtils.getNewCompositeSubIfUnsubscribed(subscriptions);
        busProvider.register(this);
    }

    public void stop() {
        RxUtils.unsubscribeIfNotNull(subscriptions);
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
        eddystoneBeaconList = beaconDao.getBeacons();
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

        holder.beaconIconImageView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TODO - Regiser Beacon using proximityBeaconProvider.. will need
                        process OkHttp response.
            }
        });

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
