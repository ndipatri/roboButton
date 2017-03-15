package com.ndipatri.iot.roboButton.fragments;

import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.utils.StillnessDetector;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import io.reactivex.disposables.Disposable;
import io.realm.Realm;
import io.realm.RealmResults;

public class BeaconStatusFragment extends Fragment {

    private static RoboLogger Log = new RoboLogger(BeaconStatusFragment.class);

    @Inject
    BeaconDao beaconDao;

    private RealmResults<EddystoneBeacon> nearbyBeacons;

    private Realm realm;

    @InjectView(R.id.nearbyBeaconDescriptionTextView)
    TextView nearbyBeaconDescriptionTextView;

    @InjectView(R.id.nearbyBeaconTemperatureTextView)
    TextView nearbyBeaconTemperatureTextView;

    @InjectView(R.id.nearbyBeaconDistanceTextView)
    TextView nearbyBeaconDistanceTextView;

    @InjectView(R.id.nearbyBeaconThresholdTextView)
    TextView nearbyBeaconThresholdTextView;

    @InjectView(R.id.nearbyBeaconUserStatusTextView)
    TextView nearbyBeaconUserStatusTextView;

    @Inject
    StillnessDetector stillnessDetector;

    Disposable proximalContextChangedDisposable;
    Disposable stillnessDisposable;

    public BeaconStatusFragment() {
        RBApplication.getInstance().getGraph().inject(this);
    }


    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View rootView = inflater.inflate(R.layout.fragment_beacon_status, container, false);

        Views.inject(this, rootView);

        return rootView;
    }

    @Override
    public void onResume() {
        super.onResume();

        realm = Realm.getDefaultInstance();
        nearbyBeacons = beaconDao.getAllBeaconsOrderedByDistance(realm);
        nearbyBeacons.addChangeListener(element -> {
            updateButtonVisualState();
        });

        proximalContextChangedDisposable = registerForProximalContextChanged();
        stillnessDisposable = registerForStillnessDetection();

        updateButtonVisualState();
    }

    @Override
    public void onPause() {
        super.onPause();

        if (null != nearbyBeacons) {
            nearbyBeacons.removeAllChangeListeners();
        }

        if (null != proximalContextChangedDisposable) {
            proximalContextChangedDisposable.dispose();
        }

        if (null != stillnessDisposable) {
            stillnessDisposable.dispose();
        }

        realm.close();
    }

    protected Disposable registerForProximalContextChanged() {
        return RBApplication.getInstance().getProximalContextEnabled().asObservable().subscribe(proximalContextEnabled -> {
            Log.d("ProximalContextEnabled change detected ...");

            updateButtonVisualState();
        });
    }

    private Disposable registerForStillnessDetection() {
        return stillnessDetector.getInMotionEvents().subscribe(
                inMotion -> {
                    Log.d("inMotion Changed! (" + inMotion + ")");
                    updateButtonVisualState();
                },

                throwable -> {});
    }

    private void updateButtonVisualState() {

        // Lower part of screen
        if (!nearbyBeacons.isEmpty()) {

            final EddystoneBeacon closestBeacon = nearbyBeacons.get(0);

            nearbyBeaconDescriptionTextView.setText(closestBeacon.getDescription());
            nearbyBeaconDescriptionTextView.setVisibility(View.VISIBLE);
            nearbyBeaconDescriptionTextView.setCompoundDrawablesWithIntrinsicBounds(R.drawable.beacon, 0, 0, 0);
            nearbyBeaconDescriptionTextView.setOnClickListener(v -> {
                BeaconDetailsDialogFragment dialog = BeaconDetailsDialogFragment.newInstance(closestBeacon.getHardwareAddress());
                dialog.show(getActivity().getSupportFragmentManager().beginTransaction(), "beacon details dialog");
            });
            nearbyBeaconDescriptionTextView.setAlpha(isProximalContextEnabled() ? 1 : .5f);

            if (closestBeacon.getTemperatureInFahrenheit().isPresent()) {
                nearbyBeaconTemperatureTextView.setText(Integer.toString(closestBeacon.getTemperatureInFahrenheit().get()) + "°");
                nearbyBeaconTemperatureTextView.setVisibility(View.VISIBLE);
            } else {
                nearbyBeaconTemperatureTextView.setVisibility(View.INVISIBLE);
            }
            nearbyBeaconTemperatureTextView.setAlpha(isProximalContextEnabled() ? 1 : .5f);

            int beaconDistance = closestBeacon.getCurrentDistance();
            int beaconThreshold = closestBeacon.getDistanceThreshold();

            nearbyBeaconDistanceTextView.setVisibility(View.VISIBLE);
            nearbyBeaconDistanceTextView.setText(Integer.toString(beaconDistance));
            nearbyBeaconDistanceTextView.setTextColor(getDistanceColor(beaconDistance, beaconThreshold));
            nearbyBeaconDistanceTextView.setAlpha(isProximalContextEnabled() ? 1 : .5f);

            nearbyBeaconThresholdTextView.setVisibility(View.VISIBLE);
            nearbyBeaconThresholdTextView.setText("(" + beaconThreshold + ")");
            nearbyBeaconThresholdTextView.setAlpha(isProximalContextEnabled() ? 1 : .5f);

            nearbyBeaconUserStatusTextView.setAlpha(isProximalContextEnabled() ? 1 : .5f);
        } else {
            hideStatusViews();
        }

        if (stillnessDetector.inMotion()) {
            nearbyBeaconUserStatusTextView.setVisibility(View.INVISIBLE);
        } else {
            nearbyBeaconUserStatusTextView.setVisibility(View.VISIBLE);
            nearbyBeaconUserStatusTextView.setText(getString(R.string.still));
        }
    }

    protected void hideStatusViews() {
        nearbyBeaconDescriptionTextView.setVisibility(View.INVISIBLE);
        nearbyBeaconTemperatureTextView.setVisibility(View.INVISIBLE);
        nearbyBeaconDistanceTextView.setVisibility(View.INVISIBLE);
        nearbyBeaconThresholdTextView.setVisibility(View.INVISIBLE);
        nearbyBeaconUserStatusTextView.setVisibility(View.INVISIBLE);
    }


    private int getDistanceColor(int beaconDistance, int beaconThreshold) {

        float ratio = beaconDistance / (float) beaconThreshold;
        Log.d(String.format("ration %f", ratio));

        int distanceColor = getActivity().getColor(R.color.green);
        if (ratio > .40) {
            distanceColor = getActivity().getColor(R.color.yellow);
        }
        if (ratio > .65) {
            distanceColor = getActivity().getColor(R.color.red);
        }

        return distanceColor;
    }

    private boolean isProximalContextEnabled() {
        return RBApplication.getInstance().isProximalContextEnabled();
    }
}
