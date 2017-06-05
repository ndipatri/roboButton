package com.ndipatri.iot.roboButton.fragments;

import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.utils.MotionDetector;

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

    @InjectView(R.id.descriptionTextView)
    TextView descriptionTextView;

    @InjectView(R.id.temperatureTextView)
    TextView temperatureTextView;

    @InjectView(R.id.distanceTextView)
    TextView distanceTextView;

    @InjectView(R.id.thresholdTextView)
    TextView thresholdTextView;

    @InjectView(R.id.motionTextView)
    TextView motionTextView;

    @InjectView(R.id.geoLocationIndicatorImageView)
    ImageView geoLocationIndicatorImageView;

    @Inject
    MotionDetector motionDetector;

    Disposable proximalContextChangedDisposable;
    Disposable motionDisposable;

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
        motionDisposable = registerForMotionDetection();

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

        if (null != motionDisposable) {
            motionDisposable.dispose();
        }

        realm.close();
    }

    protected Disposable registerForProximalContextChanged() {
        return RBApplication.getInstance().getProximalContextEnabled().asObservable().subscribe(proximalContextEnabled -> {
            Log.d("ProximalContextEnabled change detected ...");

            updateButtonVisualState();
        });
    }

    private Disposable registerForMotionDetection() {
        return motionDetector.getInMotionEvents().subscribe(
                inMotion -> {
                    Log.d("inMotion Changed! (" + inMotion + ")");
                    updateButtonVisualState();
                },

                throwable -> {
                    Log.e("Exception while observing motion detection.", throwable);
                });
    }

    private void updateButtonVisualState() {

        if (!nearbyBeacons.isEmpty()) {

            final EddystoneBeacon closestBeacon = nearbyBeacons.get(0);

            descriptionTextView.setText(closestBeacon.getDescription());
            descriptionTextView.setVisibility(View.VISIBLE);
            descriptionTextView.setOnClickListener(v -> {
                BeaconDetailsDialogFragment dialog = BeaconDetailsDialogFragment.newInstance(closestBeacon.getHardwareAddress());
                dialog.show(getActivity().getSupportFragmentManager().beginTransaction(), "beacon details dialog");
            });
            descriptionTextView.setAlpha(isProximalContextEnabled() ? 1 : .5f);

            if (closestBeacon.getTemperatureInFahrenheit().isPresent()) {
                temperatureTextView.setText(Integer.toString(closestBeacon.getTemperatureInFahrenheit().get()) + "°");
                temperatureTextView.setVisibility(View.VISIBLE);
            } else {
                temperatureTextView.setVisibility(View.INVISIBLE);
            }
            temperatureTextView.setAlpha(isProximalContextEnabled() ? 1 : .5f);

            int beaconDistance = closestBeacon.getCurrentDistance();
            int beaconThreshold = closestBeacon.getDistanceThreshold();

            distanceTextView.setVisibility(View.VISIBLE);
            distanceTextView.setText(Integer.toString(beaconDistance));
            distanceTextView.setTextColor(getDistanceColor(beaconDistance, beaconThreshold));
            distanceTextView.setAlpha(isProximalContextEnabled() ? 1 : .5f);

            thresholdTextView.setVisibility(View.VISIBLE);
            thresholdTextView.setText("(" + beaconThreshold + ")");
            thresholdTextView.setAlpha(isProximalContextEnabled() ? 1 : .5f);

            motionTextView.setAlpha(isProximalContextEnabled() ? 1 : .5f);

            if (motionDetector.inMotion()) {
                motionTextView.setVisibility(View.INVISIBLE);
            } else {
                motionTextView.setVisibility(View.VISIBLE);
                motionTextView.setText(getString(R.string.still));
            }

            geoLocationIndicatorImageView.setVisibility(closestBeacon.getPlaceId() == null ? View.GONE : View.VISIBLE);
        }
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
