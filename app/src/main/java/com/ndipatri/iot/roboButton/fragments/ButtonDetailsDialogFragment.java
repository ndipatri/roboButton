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
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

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

    // This is our local 'copy' of our button.  This will not change until either
    // this fragment is re-created or the user clicks 'Done'.
    protected Button buttonToUpdate;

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

        Optional<Button> buttonOptional = buttonDao.getButton(getButtonId());
        if (buttonOptional.isPresent()) {
            this.buttonToUpdate = buttonOptional.get();
        } else {
            Toast.makeText(RBApplication.getInstance(), "Button no longer exists.", Toast.LENGTH_SHORT).show();
            dismiss();

            return null;
        }

        builder.setTitle(dialogTitle)
                .setView(dialogView)
                .setNeutralButton("Done", (dialog, which) -> {

                    Button updatedButton = new Button(buttonToUpdate);

                    updatedButton.setName(nameEditText.getText().toString());
                    updatedButton.setAutoModeEnabled(autoModeSwitch.isChecked());
                    updatedButton.enableButton(enabledSwitch.isChecked());

                    if (attachedSwitch.getVisibility() == View.VISIBLE) {
                        if (!attachedSwitch.isChecked()) {
                            updatedButton.setAssociatedBeaconId(null);
                        } else {
                            final Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
                            if (closestBeaconOptional.isPresent()) {
                                Beacon beacon = new Beacon(closestBeaconOptional.get());
                                updatedButton.setAssociatedBeaconId(beacon.getBeaconName());
                            }
                        }
                    }

                    particleCloudHelper.updateButton(buttonToUpdate, updatedButton).subscribe(
                            aVoid -> {},
                            throwable -> {
                                Toast.makeText(RBApplication.getInstance().getApplicationContext(), "Failed to update Button.", Toast.LENGTH_SHORT).show();
                            }
                    );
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

    protected void setupViews() {

        nameEditText.setText(buttonToUpdate.getName());

        autoModeSwitch.setChecked(buttonToUpdate.isAutoModeEnabled());
        enabledSwitch.setChecked(buttonToUpdate.isEnabled());

        if (null == buttonToUpdate.getAssociatedBeaconId()) {
            final Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();

            if (!closestBeaconOptional.isPresent()) {
                attachedSwitch.setVisibility(View.GONE);
            } else {
                attachedSwitch.setVisibility(View.VISIBLE);
                attachedSwitch.setChecked(false);
            }
        } else {
            // If the button is already attached, it doesn't matter what beacons are nearby...
            attachedSwitch.setVisibility(View.VISIBLE);
            attachedSwitch.setChecked(true);
        }
    }

    private synchronized String getButtonId() {
        return getArguments().getString("buttonId");
    }

    private synchronized void setButtonId(String buttonId) {
        getArguments().putString("buttonId", buttonId);
    }

    /**
    @Subscribe
    public void onButtonUpdateEvent(ButtonUpdatedEvent buttonUpdatedEvent) {
        setupViews();
    }

    @Subscribe
    public void onBeaconFoundEvent(BeaconFoundEvent beaconFoundEvent) {
        setupViews();
    }
    **/
}

