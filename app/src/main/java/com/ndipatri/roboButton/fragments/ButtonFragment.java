package com.ndipatri.roboButton.fragments;

import android.app.Fragment;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import butterknife.Views;

import com.google.common.base.Optional;
import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.R;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.roboButton.enums.ButtonState;
import com.ndipatri.roboButton.events.ButtonStateChangeRequest;
import com.ndipatri.roboButton.events.ButtonUpdatedEvent;
import com.ndipatri.roboButton.models.BeaconAttachment;
import com.ndipatri.roboButton.models.Button;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.roboButton.utils.BusProvider;
import com.ndipatri.roboButton.views.ProgressView;
import com.squareup.otto.Subscribe;

import java.util.Set;

import javax.inject.Inject;

import butterknife.InjectView;

/**
 * It is assumed that this Fragment is created with the 'buttonId' of a button that is currently
 * communicating with our application.
 *
 * This fragment maintains a visual representation of the current state of the associated button.
 *
 * By tapping on the button, you request to toggle the current state of the device.  While this
 * request is pending, the button will be shown 'yellow'.  The 'ON' state is green; the 'OFF' state
 * is red.  A request is executed by emitting a 'ButtonStateChangeRequest event on the Otto bus.
 *
 * Long-pressing on the button launches the ButtonDetailsDialogFragment.
 *
 * In addition to responding to user input, this fragment also listens for incoming 'ButtonStateChange'
 * events over the Otto bus.
 *
 * The current button state is maintained by the ButtonDao; this fragment is stateless.
 *
 * This fragment does not have to worry about button communication fails.  When the real button is no longer
 * communicating with this application, this fragment will be destroyed automatically.
 */
public class ButtonFragment extends Fragment {

    private static final String TAG = ButtonFragment.class.getCanonicalName();

    @Inject
    BusProvider bus;

    @Inject
    ButtonDao buttonDao;

    @Inject
    BeaconDao beaconDao;

    @Inject
    ProximityBeaconHelper proximityBeaconHelper;

    // ButterKnife Injected Views
    protected @InjectView(R.id.buttonImageView) ImageView imageView;
    protected @InjectView(R.id.progressView) ProgressView progressView;
    protected @InjectView(R.id.buttonLabelTextView) TextView buttonLabelTextView;

    public ButtonFragment() {
        RBApplication.getInstance().getGraph().inject(this);
    }

    public static ButtonFragment newInstance(String buttonId) {

        ButtonFragment buttonFragment = new ButtonFragment();
        Bundle args = new Bundle();
        buttonFragment.setArguments(args);

        buttonFragment.setButtonId(buttonId);

        return buttonFragment;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View rootView = inflater.inflate(R.layout.fragment_button, container, false);

        // Use ButterKnife for view injection (http://jakewharton.github.io/butterknife/)
        Views.inject(this, rootView);

        rootView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Optional<Button> button = getButton();
                if (button.isPresent()) {
                    ButtonState buttonState = button.get().getState();
                    if (buttonState.enabled) {
                        Log.d(TAG, "Button Pressed!");
                        toggleButtonState();
                    }
                }
            }
        });

        rootView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {

                ButtonDetailsDialogFragment dialog = ButtonDetailsDialogFragment.newInstance(getButtonId());
                dialog.show(getFragmentManager().beginTransaction(), "button details dialog");

                return false;
            }
        });

        return rootView;
    }

    // This sets a pending local state then requests a remote state change...
    public void toggleButtonState() {

        // We immediately change local state to pending...
        Optional<Button> button = getButton();
        if (button.isPresent()) {
            ButtonState currentButtonState = button.get().getState();
            ButtonState proposedButtonState;
            if (currentButtonState.value) {
                proposedButtonState = ButtonState.OFF_PENDING;
            } else {
                proposedButtonState = ButtonState.ON_PENDING;
            }

            updateButtonState(proposedButtonState);
            bus.post(new ButtonStateChangeRequest(getButtonId(), proposedButtonState));
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        bus.register(this);

        updateButtonState();
    }

    @Override
    public void onPause() {
        super.onPause();

        bus.unregister(this);
    }

    private Optional<Button> getButton() {
        return buttonDao.getButton(getButtonId());
    }

    private String getButtonId() {
        return getArguments().getString("buttonId");
    }

    private void setButtonId(String buttonId) {
        getArguments().putString("buttonId", buttonId);
    }

    private void updateButtonState() {
        Optional<Button> button = getButton();

        // If communications is just starting with the button, it might not be created yet and
        // we're just waiting
        if (button.isPresent()) {
            updateButtonState(button.get().getState());
        }
    }

    /**
     * Use this when we want to force a local button state representation regardless reality
     */
    private void updateButtonState(final ButtonState buttonState) {
        Optional<Button> button = getButton();
        if (button.isPresent()) {
            updateButtonLabel();
            imageView.setImageResource(buttonState.drawableResourceId);
            progressView.render(buttonState);
        }
    }

    @Subscribe
    public void onButtonUpdatedEvent(final ButtonUpdatedEvent event) {
        if (event.getButtonId().equals(getButtonId())) {
            updateButtonState();
        }
    }

    private void updateButtonLabel() {
        Set<EddystoneBeacon> nearbyBeacons = beaconDao.getNearbyBeacons();
        // NJD TODO - For now, choose first.. should sort beacons based on RSSI??
        if (!nearbyBeacons.isEmpty()) {
            proximityBeaconHelper.retrieveBeaconAttachment((EddystoneBeacon) nearbyBeacons.toArray()[0], new ProximityBeaconHelper.ProximityBeaconCallback<Optional<BeaconAttachment>>() {
                @Override
                public void onFailure() {
                    Log.d(TAG, "No description available for nearby beacon.");
                    buttonLabelTextView.setText("");
                }

                @Override
                public void onSuccess(Optional<BeaconAttachment> beaconAttachment) {

                    if (beaconAttachment.isPresent()) {
                        Log.d(TAG, "BeaconAttachment exists for nearby beacon!");

                        String buttonDescription = beaconAttachment.get().getButtonDescription(getButton().get().getId());
                        buttonLabelTextView.setText(buttonDescription);
                    } else {
                        Log.d(TAG, "BeaconAttachment does not exist for nearby beacon!");
                    }
                }
            });
        }

    }
}
