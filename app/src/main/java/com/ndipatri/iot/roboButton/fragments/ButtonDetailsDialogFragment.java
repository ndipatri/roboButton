package com.ndipatri.iot.roboButton.fragments;

import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DialogFragment;
import android.content.Context;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.eddystone.google.BeaconProximityHelper;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.Beacon;
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.ButtonEnabledStateRequest;
import com.ndipatri.iot.roboButton.events.ButtonUpdatedEvent;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.squareup.otto.Subscribe;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;

public class ButtonDetailsDialogFragment extends DialogFragment {

    private static RoboLogger Log = new RoboLogger(ButtonDetailsDialogFragment.class);

    // ButterKnife Injected Views
    protected
    @InjectView(R.id.nameEditText)
    EditText nameEditText;
    protected
    @InjectView(R.id.autoModeSwitch)
    Switch autoModeSwitch;
    protected
    @InjectView(R.id.enabledSwitch)
    Switch enabledSwitch;
    protected
    @InjectView(R.id.attachedSwitch)
    Switch attachedSwitch;

    @Inject
    BusProvider bus;

    @Inject
    protected BeaconDao beaconDao;

    @Inject
    protected ButtonDao buttonDao;

    @Inject
    protected ParticleCloudHelper particleCloudHelper;

    @Inject
    protected BeaconProximityHelper beaconProximityHelper;

    public static ButtonDetailsDialogFragment newInstance(String buttonId) {

        ButtonDetailsDialogFragment fragment = new ButtonDetailsDialogFragment();
        Bundle args = new Bundle();
        fragment.setArguments(args);

        fragment.setButtonId(buttonId);

        return fragment;
    }

    public ButtonDetailsDialogFragment() {
        RBApplication.getInstance().getGraph().inject(this);
    }

    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {

        AlertDialog.Builder builder = new AlertDialog.Builder(getActivity());

        String dialogTitle = getResources().getString(R.string.configure_button);
        TextView titleView = new TextView(getActivity());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        titleView.setText(dialogTitle);
        titleView.setGravity(Gravity.CENTER);

        View dialogView = LayoutInflater.from(getActivity()).inflate(R.layout.dialog_button_details, null);

        // Use ButterKnife for view injection (http://jakewharton.github.io/butterknife/)
        Views.inject(this, dialogView);

        builder.setTitle(dialogTitle)
                .setView(dialogView)
                .setNeutralButton("Done", (dialog, which) -> {

                    if (getButton().isPresent()) {
                        final Button button = getButton().get();

                        Button updatedButton = new Button(button);
                        updatedButton.setName(nameEditText.getText().toString());

                        if (!updatedButton.getName().equals(button.getName())) {
                            particleCloudHelper.updateButton(button, updatedButton).subscribe(
                                    aVoid -> {
                                        Toast.makeText(RBApplication.getInstance(), "Updated button name.", Toast.LENGTH_SHORT).show();
                                    },
                                    throwable -> {
                                        Toast.makeText(RBApplication.getInstance(), "Failed to update button name.", Toast.LENGTH_SHORT).show();
                                    }
                            );
                        }
                    }
                });

        Dialog dialog = builder.create();

        dialog.getWindow().getAttributes().windowAnimations = R.style.slideup_dialog_animation;
        dialog.setCanceledOnTouchOutside(false);

        setupViews();

        return dialog;
    }

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);

        bus.register(this);
        beaconProximityHelper.redirectToAuthenticationActivityIfNecessary(context);
    }

    @Override
    public void onDetach() {
        super.onDetach();

        bus.unregister(this);
    }

    protected Optional<Button> getButton() {
        return buttonDao.getButton(getButtonId());
    }

    protected void setupViews() {

        final Button existingButton = getButton().get();

        nameEditText.setText(existingButton.getName());

        autoModeSwitch.setChecked(existingButton.isAutoModeEnabled());
        autoModeSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {

            Optional<Button> buttonOptional = getButton();
            if (buttonOptional.isPresent()) {
                Button updatedButton = buttonOptional.get();
                updatedButton.setAutoModeEnabled(autoModeSwitch.isEnabled());

                particleCloudHelper.updateButton(existingButton, updatedButton).subscribe(
                        aVoid -> {
                            Toast.makeText(getActivity(), "Set AutoMode to '" + autoModeSwitch.isEnabled() + "'.", Toast.LENGTH_SHORT).show();
                        },
                        throwable -> {
                            Toast.makeText(getActivity(), "Failed to update autoMode.", Toast.LENGTH_SHORT).show();
                        }
                );
            }
        });

        enabledSwitch.setChecked(existingButton.isEnabled());
        enabledSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            Log.d("Enabled switch has been changed (" + isChecked + ").");
            if (getButton().get().isEnabled() != isChecked) {
                bus.post(new ButtonEnabledStateRequest(getButtonId(), enabledSwitch.isChecked()));
            }
        });

        Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
        if (!closestBeaconOptional.isPresent()) {
            attachedSwitch.setVisibility(View.GONE);
            attachedSwitch.setOnCheckedChangeListener(null);
        } else {
            attachedSwitch.setVisibility(View.VISIBLE);

            attachedSwitch.setChecked(existingButton.getAssociatedBeaconId() != null);
            attachedSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
                Log.d("Attach switch has been changed (" + isChecked + ").");

                if (getButton().isPresent()) {
                    final Button button = getButton().get();

                    Button updatedButton = new Button(button);

                    if (!attachedSwitch.isEnabled()) {
                        updatedButton.setAssociatedBeaconId(null);
                    } else {
                        final Optional<EddystoneBeacon> closestBeacon = beaconDao.getClosestBeaconWithinItsOwnThreshold();
                        if (closestBeacon.isPresent()) {
                            Beacon beacon = new Beacon(closestBeaconOptional.get());
                            updatedButton.setAssociatedBeaconId(beacon.getBeaconName());
                        }
                    }

                    particleCloudHelper.updateButton(button, updatedButton).subscribe(
                            aVoid -> {
                                Toast.makeText(getActivity(), "Associated button with nearby beacon.", Toast.LENGTH_SHORT).show();
                            },
                            throwable -> {
                                Toast.makeText(getActivity(), "Failed to associated button with nearby beacon.", Toast.LENGTH_SHORT).show();
                            }
                    );
                }
            });
        }
    }

    private synchronized String getButtonId() {
        return getArguments().getString("buttonId");
    }

    private synchronized void setButtonId(String buttonId) {
        getArguments().putString("buttonId", buttonId);
    }

    @Subscribe
    public void onButtonUpdateEvent(ButtonUpdatedEvent buttonUpdatedEvent) {
        setupViews();
    }

    @Subscribe
    public void onBeaconFoundEvent(BeaconFoundEvent beaconFoundEvent) {
        setupViews();
    }
}

