package com.ndipatri.iot.roboButton.activities;

import android.content.Intent;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.events.ButtonFoundEvent;
import com.ndipatri.iot.roboButton.events.ButtonLostEvent;
import com.ndipatri.iot.roboButton.events.ProximalContextModeChange;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
import com.ndipatri.iot.roboButton.fragments.BeaconDetailsDialogFragment;
import com.ndipatri.iot.roboButton.fragments.ButtonFragment;
import com.ndipatri.iot.roboButton.fragments.StillnessTuningDialogFragment;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.utils.StillnessDetector;
import com.squareup.otto.Subscribe;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import io.realm.Realm;

public class MainActivity extends RoboBaseActivity {

    @Inject
    BeaconDao beaconDao;

    @Inject
    BusProvider bus;

    @Inject
    StillnessDetector stillnessDetector;

    private Realm realm;

    private static RoboLogger Log = new RoboLogger(MainActivity.class);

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

    @InjectView(R.id.nearbyButtonScrollView)
    View nearbyButtonScrollView;

    @InjectView(R.id.scanningTextView)
    TextView scanningTextView;

    @InjectView(R.id.indeterminateProgressBar)
    View indeterminateProgressBar;

    //endregion

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Log.d("onCreate()");

        setContentView(R.layout.activity_main);

        Views.inject(this);

        ((RBApplication) getApplicationContext()).getGraph().inject(this);
    }

    @Override
    public void onResume() {
        super.onResume();

        bus.register(this);

        realm = Realm.getDefaultInstance();
        realm.addChangeListener(element -> renderViews());

        renderViews();
    }

    @Override
    public void onPause() {
        super.onPause();

        Log.d("onPause()");

        realm.close();
        bus.unregister(this);
        forgetAllArduinoButtons();
    }

    protected void renderViews() {

        Log.d("renderViews");

        // Collect current state...
        Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeacon();
        boolean beaconNearby = closestBeaconOptional.isPresent();

        boolean userInMotion = stillnessDetector.inMotion();

        boolean isProximalContextEnabled = RBApplication.getInstance().isProximalContextEnabled();

        Collection<Button> relevantButtons = Button.getAllRelevantButtons(realm, beaconDao);

        boolean onlineButtonsExist = null != relevantButtons && !relevantButtons.isEmpty();

        // Upper part of screen
        if (onlineButtonsExist) {
            indeterminateProgressBar.setVisibility(View.GONE);
            scanningTextView.setVisibility(View.GONE);

            nearbyButtonScrollView.setVisibility(View.VISIBLE);

            renderButtonFragmentIfNotAlready(relevantButtons);
        } else {
            Log.d("No relevant buttons ...");
            nearbyButtonScrollView.setVisibility(View.GONE);

            indeterminateProgressBar.setVisibility(View.VISIBLE);
            scanningTextView.setVisibility(View.VISIBLE);

            int scanningTextResId = R.string.please_wait;
            if (isProximalContextEnabled) {
                scanningTextResId = R.string.scanning_for_beacons;

                if (beaconNearby) {
                    scanningTextResId = R.string.scanning_for_robobuttons;
                }
            } else {
                scanningTextResId = R.string.scanning_for_robobuttons;
            }

            scanningTextView.setText(scanningTextResId);
        }

        // Lower part of screen
        if (beaconNearby) {

            final EddystoneBeacon closestBeacon = closestBeaconOptional.get();

            nearbyBeaconDescriptionTextView.setText(closestBeacon.getDescription());
            nearbyBeaconDescriptionTextView.setVisibility(View.VISIBLE);
            nearbyBeaconDescriptionTextView.setCompoundDrawablesWithIntrinsicBounds(R.drawable.beacon, 0, 0, 0);
            nearbyBeaconDescriptionTextView.setOnClickListener(v -> {
                BeaconDetailsDialogFragment dialog = BeaconDetailsDialogFragment.newInstance(closestBeacon.getHardwareAddress());
                dialog.show(getSupportFragmentManager().beginTransaction(), "beacon details dialog");
            });
            nearbyBeaconDescriptionTextView.setAlpha(isProximalContextEnabled ? 1 : .5f);

            if (closestBeacon.getTemperatureInFahrenheit().isPresent()) {
                nearbyBeaconTemperatureTextView.setText(Float.toString(closestBeacon.getTemperatureInFahrenheit().get()) + "°");
                nearbyBeaconTemperatureTextView.setVisibility(View.VISIBLE);
            } else {
                nearbyBeaconTemperatureTextView.setVisibility(View.INVISIBLE);
            }
            nearbyBeaconTemperatureTextView.setAlpha(isProximalContextEnabled ? 1 : .5f);

            int beaconDistance = closestBeacon.getCurrentDistance();
            int beaconThreshold = closestBeacon.getDistanceThreshold();

            nearbyBeaconDistanceTextView.setVisibility(View.VISIBLE);
            nearbyBeaconDistanceTextView.setText(Integer.toString(beaconDistance));
            nearbyBeaconDistanceTextView.setTextColor(getDistanceColor(beaconDistance, beaconThreshold));
            nearbyBeaconDistanceTextView.setAlpha(isProximalContextEnabled ? 1 : .5f);

            nearbyBeaconThresholdTextView.setVisibility(View.VISIBLE);
            nearbyBeaconThresholdTextView.setText("(" + beaconThreshold + ")");
            nearbyBeaconThresholdTextView.setAlpha(isProximalContextEnabled ? 1 : .5f);

            if (userInMotion) {
                nearbyBeaconUserStatusTextView.setVisibility(View.INVISIBLE);
            } else {
                nearbyBeaconUserStatusTextView.setVisibility(View.VISIBLE);
                nearbyBeaconUserStatusTextView.setText(getString(R.string.still));
            }
            nearbyBeaconUserStatusTextView.setAlpha(isProximalContextEnabled ? 1 : .5f);
        } else {
            hideStatusViews();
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

        int distanceColor = getColor(R.color.green);
        if (ratio > .40) {
            distanceColor = getColor(R.color.yellow);
        }
        if (ratio > .65) {
            distanceColor = getColor(R.color.red);
        }

        return distanceColor;
    }

    private String getButtonFragmentTag(String buttonId) {
        return "button_" + buttonId;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // Inflate the menu items for use in the action bar
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.menu_main_activity, menu);

        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {

        MenuItem toggleAutoControlMenuItem = menu.findItem(R.id.toggle_auto_control);
        int autoControlStringResource = isAutoModeEnabled() ? R.string.disable_auto_control : R.string.enable_auto_control;
        toggleAutoControlMenuItem.setTitle(autoControlStringResource);

        MenuItem toggleProximalContextMenuItem = menu.findItem(R.id.toggle_proximal_context);
        int proximalContexStringResource = isProximalContextEnabled() ? R.string.disable_proximal_context : R.string.enable_proximal_context;
        toggleProximalContextMenuItem.setTitle(proximalContexStringResource);

        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        // Handle presses on the action bar items
        switch (item.getItemId()) {
            case R.id.view_nearby_beacons:

                startActivity(new Intent(this, ViewNearbyBeaconsActivity.class));

                return true;

            case R.id.toggle_auto_control:

                setAutoModeEnabled(!isAutoModeEnabled());

                return true;

            case R.id.toggle_proximal_context:

                setProximalContextEnabled(!isProximalContextEnabled());
                renderViews();

                return true;

            case R.id.stillness_tuning:

                StillnessTuningDialogFragment dialog = new StillnessTuningDialogFragment();
                dialog.show(getSupportFragmentManager().beginTransaction(), "stillness tuning dialog");

                return true;

            default:
                return super.onOptionsItemSelected(item);
        }
    }

    @Subscribe
    public void onProximalContextModeChange(ProximalContextModeChange proximalContextModeChange) {
        renderViews();
    }

    @Subscribe
    public void onBeaconFoundEvent(BeaconFoundEvent beaconFoundEvent) {
        renderViews();
    }

    @Subscribe
    public void onBeaconLost(BeaconLostEvent beaconLostEvent) {
        renderViews();
    }

    @Subscribe
    public void onUserActivityEvent(UserActivityEvent userActivityEvent) {
        renderViews();
    }

    @Subscribe
    public void onButtonLostEvent(ButtonLostEvent ButtonLostEvent) { renderViews(); }

    @Subscribe
    public void onButtonFoundEvent(ButtonFoundEvent ButtonFoundEvent) { renderViews(); }

    private Set<ButtonFragment> getButtonFragments() {
        Set<ButtonFragment> buttonFragments = new HashSet<>();

        List<Fragment> allFragments = getSupportFragmentManager().getFragments();
        if (null != allFragments) {
            for (Fragment fragment : allFragments) {
                if (fragment instanceof ButtonFragment) {
                    buttonFragments.add((ButtonFragment) fragment);
                }
            }
        }

        return buttonFragments;
    }

    private void forgetAllArduinoButtons() {
        for (ButtonFragment buttonFragment : getButtonFragments()) {
            getSupportFragmentManager().beginTransaction().remove(buttonFragment).commitAllowingStateLoss();
        }
    }

    private void renderButtonFragmentIfNotAlready(final Collection<Button> connectedButtons) {

        Set<ButtonFragment> removedButtons = getButtonFragments();

        for (Button connectedButton : connectedButtons) {

            String buttonId = connectedButton.getId();
            ButtonFragment existingButtonFragment = (ButtonFragment) getSupportFragmentManager().findFragmentByTag(getButtonFragmentTag(buttonId));
            if (null == existingButtonFragment) {

                Log.d("Rendering fragment for button '" + connectedButton + "'.");

                // We don't want to animate a button in a transient state...
                String buttonState = connectedButton.getState();
                if (buttonState.equals(ButtonState.on.name()) ||
                        buttonState.equals(ButtonState.off.name()) ||
                        buttonState.equals(ButtonState.disabled.name())) {

                    final ButtonFragment newButtonFragment = ButtonFragment.newInstance(buttonId);
                    getSupportFragmentManager().beginTransaction().add(R.id.mainViewGroup, newButtonFragment, getButtonFragmentTag(buttonId)).commitAllowingStateLoss();
                }
            } else {
                removedButtons.remove(existingButtonFragment);
            }
        }

        for (ButtonFragment removedButton : removedButtons) {
            getSupportFragmentManager().beginTransaction().remove(removedButton).commitAllowingStateLoss();
        }
    }

    protected boolean isAutoModeEnabled() {
        return RBApplication.getInstance().getAutoModeEnabled();
    }

    protected boolean isProximalContextEnabled() {
        return RBApplication.getInstance().isProximalContextEnabled();
    }

    protected void setAutoModeEnabled(boolean enabled) {
        RBApplication.getInstance().setAutoModeEnabled(enabled);
    }

    protected void setProximalContextEnabled(boolean enabled) {
        RBApplication.getInstance().setProximalContextEnabled(enabled);
    }
}

