package com.ndipatri.roboButton.activities;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import com.google.common.base.Optional;
import com.ndipatri.roboButton.R;
import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.roboButton.enums.ButtonState;
import com.ndipatri.roboButton.events.BeaconFoundEvent;
import com.ndipatri.roboButton.events.BluetoothDisabledEvent;
import com.ndipatri.roboButton.events.ButtonLostEvent;
import com.ndipatri.roboButton.events.ButtonUpdatedEvent;
import com.ndipatri.roboButton.fragments.ButtonFragment;
import com.ndipatri.roboButton.models.Button;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.services.MonitoringService;
import com.ndipatri.roboButton.utils.BusProvider;
import com.squareup.otto.Subscribe;

import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;

public class MainActivity extends Activity {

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

    // eddystoneBeacon localVariables
    @Inject
    protected BluetoothProvider bluetoothProvider;

    private static final int REQUEST_ENABLE_BT = -101;

    private static final String TAG = MainActivity.class.getCanonicalName();

    // All buttons that have been rendered into fragments.
    private Set<String> buttonsWithFragments = Collections.synchronizedSet(new HashSet<String>());

    @InjectView(R.id.enableBluetoothButton)
    android.widget.Button enableBluetoothButton;

    @InjectView(R.id.nearyBeaconStatusTextView)
    TextView nearyBeaconStatusTextView;

    //endregion

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Log.d(TAG, "onCreate()");

        setContentView(R.layout.activity_main);

        Views.inject(this);

        ((RBApplication) getApplicationContext()).getGraph().inject(this);
    }

    @Override
    public void onResume() {
        super.onResume();

        registerWithOttoBus();
        promptUserForBluetoothActivationIfNecessary();
        renderAnyConnectedButtons();
        reportNearbyBeaconStatus();
    }

    protected void reportNearbyBeaconStatus() {

        StringBuilder sbuf = new StringBuilder();

        int regionCount = 0;

        for (EddystoneBeacon nearbyBeacon : beaconDao.getNearbyBeacons()) {
            if (nearbyBeacon.getDescription().isPresent()) {
                regionCount++;
                sbuf.append(nearbyBeacon.getDescription().get());
                sbuf.append(",");
            }
        }
        if (regionCount > 0) {
            // remove trailing ','
            sbuf.deleteCharAt(sbuf.length() - 1);

            nearyBeaconStatusTextView.setText(sbuf.toString() + (regionCount < 2 ? " is " : " are ") + "nearby.");
        } else {
            nearyBeaconStatusTextView.setText("");
        }
    }

    @Override
    public void onPause() {
        super.onPause();

        Log.d(TAG, "onPause()");

        bus.unregister(this);

        forgetAllArduinoButtons();
    }

    protected void renderAnyConnectedButtons() {
        List<Button> connectedButtons = buttonDao.getCommunicatingButtons();
        for (Button communicatingButton : connectedButtons) {
            Log.d(TAG, "Rendering fragment for button '" + communicatingButton + "'.");
            renderButtonFragmentIfNotAlready(communicatingButton.getId());
        }
    }

    protected void promptUserForBluetoothActivationIfNecessary() {
        if (!bluetoothProvider.isBluetoothSupported()) {
            Toast.makeText(this, "Bluetooth not supported on this device!", Toast.LENGTH_SHORT).show();
            finish();
        } else {
            if (!bluetoothProvider.isBluetoothEnabled()) {
                enableBluetoothButton.setVisibility(View.VISIBLE);
                enableBluetoothButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requestUserToEnableBluetooth();
                    }
                });
            } else {
                postBluetoothConfirmationSetup();
            }
        }
    }

    protected void registerWithOttoBus() {
        bus.register(this);
    }

    protected void requestUserToEnableBluetooth() {
        Intent enableBtIntent = new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE);
        startActivityForResult(enableBtIntent, REQUEST_ENABLE_BT);
    }

    protected void startBluetoothMonitoringService() {
        final Intent buttonDiscoveryServiceIntent = new Intent(this, MonitoringService.class);
        startService(buttonDiscoveryServiceIntent);
    }

    protected void stopBluetoothMonitoringService() {
        final Intent buttonDiscoveryServiceIntent = new Intent(this, MonitoringService.class);
        stopService(buttonDiscoveryServiceIntent);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent returnedIntent) {

        if (requestCode == REQUEST_ENABLE_BT) {
            if (resultCode == RESULT_OK) {
                postBluetoothConfirmationSetup();
            } else {
                Toast.makeText(this, "This application cannot run without Bluetooth enabled!", Toast.LENGTH_SHORT).show();
                stopBluetoothMonitoringService();
                finish();
            }
        }
    }

    protected void postBluetoothConfirmationSetup() {
        startBluetoothMonitoringService();
    }

    private String getButtonFragmentTag(String buttonId) {
        return "button_" + buttonId;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // Inflate the menu items for use in the action bar
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.menu_main_controller_activity, menu);

        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {

        MenuItem toggleAutoControlMenuItem = menu.findItem(R.id.toggle_auto_control);

        int autoControlStringResource = isAutoModeEnabled() ? R.string.disable_auto_control :
                R.string.enable_auto_control;

        toggleAutoControlMenuItem.setTitle(autoControlStringResource);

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
    public void onBeaconFoundEvent(BeaconFoundEvent beaconFoundEvent) {
        reportNearbyBeaconStatus();
    }

    @Subscribe
    public void onButtonLostEvent(ButtonLostEvent ButtonLostEvent) {
        Log.d(TAG, "onButtonLostEvent()");

        String lostButtonId = ButtonLostEvent.getButtonId();

        final ButtonFragment ButtonFragment = lookupButtonFragment(lostButtonId);
        if (ButtonFragment != null) {
            getFragmentManager().beginTransaction().remove(ButtonFragment).commitAllowingStateLoss();
            buttonsWithFragments.remove(lostButtonId);
        }

        reportNearbyBeaconStatus();
    }

    @Subscribe
    public void onArduinoButtonBluetoothDisabled(BluetoothDisabledEvent bluetoothDisabledEvent) {
        Log.d(TAG, "Bluetooth disabled!");

        promptUserForBluetoothActivationIfNecessary();
    }

    @Subscribe
    public void onButtonUpdatedEvent(ButtonUpdatedEvent buttonUpdatedEvent) {

        Optional<Button> updatedButton = buttonDao.getButton(buttonUpdatedEvent.getButtonId());
        if (updatedButton.isPresent()) {

            Log.d(TAG, "onButtonUpdatedEvent('" + updatedButton.get() + ").')");

            // After a button fragment is rendered, it will handle button state changes on its own.
            renderButtonFragmentIfNotAlready(buttonUpdatedEvent.buttonId);
        }
    }

    //endregion

    private void renderButtonFragmentIfNotAlready(final String buttonId) {
        if (!buttonsWithFragments.contains(buttonId)) {

            Optional<Button> button = buttonDao.getButton(buttonId);
            if (button.isPresent()) {

                // We don't want to render a button in a transient state...
                if (button.get().getState() == ButtonState.ON || button.get().getState() == ButtonState.OFF) {
                    buttonsWithFragments.add(buttonId);

                    final ButtonFragment newButtonFragment = ButtonFragment.newInstance(buttonId);
                    getFragmentManager().beginTransaction().add(R.id.mainViewGroup, newButtonFragment, getButtonFragmentTag(buttonId)).commitAllowingStateLoss();
                }
            }
        }
    }

    protected boolean isAutoModeEnabled() {
        return RBApplication.getInstance().getAutoModeEnabledFlag();
    }

    protected void setAutoModeEnabled(boolean enabled) {
        RBApplication.getInstance().setAutoModeEnabledFlag(enabled);
    }
}

