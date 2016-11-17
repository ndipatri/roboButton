package com.ndipatri.iot.roboButton.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.events.ButtonLostEvent;
import com.ndipatri.iot.roboButton.events.ButtonUpdatedEvent;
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
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;

public class MainActivity extends RoboBaseActivity {

    /**
     * This class is driven by incoming events on the Otto bus as follows:
     * <p>
     * 1. ButtonUpdateDate - We check to see if we've already rendered a ButtonFragment, if not, we do so.  All subsequent
     * button state changes are handled by the fragment itself.
     * 2. ButtonLostEvent - This indicates that the button has been lost and so its associated fragment should be destroyed.
     * 3. BluetoothDisabledEvent - The Bluetooth interface on the device is disabled and so we will direct the user to the
     * BT settings screen to re-enable.
     * <p>
     * This class observes the Otto channel  'ButtonUpdatedEvent' renders new ButtonButton fragments as new buttons are discovered (see @
     **/

    @Inject
    ButtonDao buttonDao;

    @Inject
    BeaconDao beaconDao;

    @Inject
    BusProvider bus;

    @Inject
    StillnessDetector stillnessDetector;

    @Inject
    ParticleCloudHelper particleCloudHelper;

    @Inject
    protected BeaconDiscoveryProvider beaconDiscoveryProvider;

    // eddystoneBeacon localVariables

    private static RoboLogger Log = new RoboLogger(MainActivity.class);

    // All buttons that have been rendered into fragments.
    private Set<String> buttonsWithFragments = Collections.synchronizedSet(new HashSet<String>());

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

        renderViews();
    }

    protected void renderViews() {

        // Collect current state...
        Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
        boolean isBeaconNearby = closestBeaconOptional.isPresent();

        boolean userInMotion = stillnessDetector.inMotion();

        boolean isProximalContextEnabled = RBApplication.getInstance().getProximalContextEnabled();

        Collection<Button> relevantButtons = null;
        if (!isProximalContextEnabled) {
            relevantButtons = buttonDao.getAllConnectedButtons();
        } else
        if (isBeaconNearby) {
            relevantButtons = buttonDao.getAllConnectedButtonsForBeacon(closestBeaconOptional.get());
        }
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

                if (isBeaconNearby) {
                    scanningTextResId = R.string.scanning_for_robobuttons;
                }
            } else {
                scanningTextResId = R.string.scanning_for_robobuttons;
            }

            scanningTextView.setText(scanningTextResId);
        }

        // Lower part of screen
        if (isProximalContextEnabled) {
            if (isBeaconNearby) {
                final EddystoneBeacon closestBeacon = closestBeaconOptional.get();

                nearbyBeaconDescriptionTextView.setText(closestBeacon.getDescription());
                nearbyBeaconDescriptionTextView.setVisibility(View.VISIBLE);
                nearbyBeaconDescriptionTextView.setCompoundDrawablesWithIntrinsicBounds(R.drawable.beacon, 0, 0, 0);
                nearbyBeaconDescriptionTextView.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        BeaconDetailsDialogFragment dialog = BeaconDetailsDialogFragment.newInstance(closestBeacon.getHardwareAddress());
                        dialog.show(getFragmentManager().beginTransaction(), "beacon details dialog");
                    }
                });

                if (closestBeacon.getTemperatureInFahrenheit().isPresent()) {
                    nearbyBeaconTemperatureTextView.setText(Float.toString(closestBeacon.getTemperatureInFahrenheit().get()) + "°");
                    nearbyBeaconTemperatureTextView.setVisibility(View.VISIBLE);
                } else {
                    nearbyBeaconTemperatureTextView.setVisibility(View.INVISIBLE);
                }

                int beaconDistance = closestBeacon.getCurrentDistance();
                int beaconThreshold = closestBeacon.getDistanceThreshold();

                nearbyBeaconDistanceTextView.setVisibility(View.VISIBLE);
                nearbyBeaconDistanceTextView.setText(Integer.toString(beaconDistance));
                nearbyBeaconDistanceTextView.setTextColor(getDistanceColor(beaconDistance, beaconThreshold));

                nearbyBeaconThresholdTextView.setVisibility(View.VISIBLE);
                nearbyBeaconThresholdTextView.setText("(" + beaconThreshold + ")");

                if (userInMotion) {
                    nearbyBeaconUserStatusTextView.setVisibility(View.INVISIBLE);
                } else {
                    nearbyBeaconUserStatusTextView.setVisibility(View.VISIBLE);
                    nearbyBeaconUserStatusTextView.setText(getString(R.string.still));
                }
            } else {
                hideStatusViews();
            }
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

    @Override
    public void onPause() {
        super.onPause();

        Log.d("onPause()");

        bus.unregister(this);
        forgetAllArduinoButtons();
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

                viewNearbyBeacons();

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
                dialog.show(getFragmentManager().beginTransaction(), "stillness tuning dialog");

                return true;

            default:
                return super.onOptionsItemSelected(item);
        }
    }

    // eddystoneBeacon OTTO Subscriptions

    private ButtonFragment lookupButtonFragment(String buttonId) {
        return (ButtonFragment) getFragmentManager().findFragmentByTag(getButtonFragmentTag(buttonId));
    }

    private void forgetAllArduinoButtons() {
        Iterator<String> fragIter = buttonsWithFragments.iterator();
        while (fragIter.hasNext()) {
            String buttonId = fragIter.next();

            ButtonFragment ButtonFragment = lookupButtonFragment(buttonId);
            if (ButtonFragment != null) {
                getFragmentManager().beginTransaction().remove(ButtonFragment).commitAllowingStateLoss();
                fragIter.remove();
            }
        }
    }

    private void viewNearbyBeacons() {
        startActivity(new Intent(this, ViewNearbyBeaconsActivity.class));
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
    public void onButtonLostEvent(ButtonLostEvent ButtonLostEvent) {
        Log.d("onButtonLostEvent()");

        String lostButtonId = ButtonLostEvent.getButtonId();

        final ButtonFragment ButtonFragment = lookupButtonFragment(lostButtonId);
        if (ButtonFragment != null) {
            getFragmentManager().beginTransaction().remove(ButtonFragment).commitAllowingStateLoss();
            buttonsWithFragments.remove(lostButtonId);
        }

        renderViews();
    }

    @Subscribe
    public void onButtonUpdatedEvent(ButtonUpdatedEvent buttonUpdatedEvent) {
        Log.d("onButtonUpdateEvent()");

        renderViews();
    }

    //endregion

    private void renderButtonFragmentIfNotAlready(final Collection<Button> connectedButtons) {

        for (Button connectedButton : connectedButtons) {

            String buttonId = connectedButton.getId();

            if (!buttonsWithFragments.contains(buttonId)) {
                Log.d("Rendering fragment for button '" + connectedButton + "'.");

                Optional<Button> button = buttonDao.getButton(buttonId);
                if (button.isPresent()) {
                    // We don't want to animate a button in a transient state...
                    String buttonState = button.get().getState();
                    if (buttonState.equals(ButtonState.on.name()) ||
                        buttonState.equals(ButtonState.off.name()) ||
                        buttonState.equals(ButtonState.disabled.name())) {

                        buttonsWithFragments.add(buttonId);

                        final ButtonFragment newButtonFragment = ButtonFragment.newInstance(buttonId);
                        getFragmentManager().beginTransaction().add(R.id.mainViewGroup, newButtonFragment, getButtonFragmentTag(buttonId)).commitAllowingStateLoss();
                    }
                }
            }
        }
    }

    protected boolean isAutoModeEnabled() {
        return RBApplication.getInstance().getAutoModeEnabled();
    }

    protected boolean isProximalContextEnabled() {
        return RBApplication.getInstance().getProximalContextEnabled();
    }

    protected void setAutoModeEnabled(boolean enabled) {
        RBApplication.getInstance().setAutoModeEnabled(enabled);
    }

    protected void setProximalContextEnabled(boolean enabled) {
        RBApplication.getInstance().setProximalContextEnabled(enabled);
    }
}

