package com.ndipatri.iot.roboButton.fragments;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DialogFragment;
import android.content.DialogInterface;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.gms.auth.GoogleAuthException;
import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.util.Set;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;

public class ButtonDetailsDialogFragment extends DialogFragment {

    private static RoboLogger Log = new RoboLogger(ButtonDetailsDialogFragment.class);

    // ButterKnife Injected Views
    protected @InjectView(R.id.nameEditText) EditText nameEditText;
    protected @InjectView(R.id.autoModeSwitch) Switch autoModeSwitch;

    @Inject
    protected ButtonDao buttonDao;

    @Inject
    protected BeaconDao beaconDao;

    @Inject
    protected ProximityBeaconHelper proximityBeaconHelper;

    public static ButtonDetailsDialogFragment newInstance(String buttonId) {

        ButtonDetailsDialogFragment fragment = new ButtonDetailsDialogFragment();
        Bundle args = new Bundle();
        fragment.setArguments(args);

        fragment.setButtonId(buttonId);

        return fragment;
    }

    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {

        ((RBApplication)getActivity().getApplication()).getGraph().inject(this);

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
                //.setCustomTitle(titleView)
                .setView(dialogView)
                .setNeutralButton("Done", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {

                        final Button button = getButton().get();
                        final String newButtonDescription = nameEditText.getText().toString();

                        Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();

                        if (closestBeaconOptional.isPresent() &&
                            (null == button.getName() || !button.getName().equals(newButtonDescription))) {
                                updateButtonDescription(button, newButtonDescription, closestBeaconOptional.get());
                        }
                    }

                    private void updateButtonDescription(final Button button, final String newButtonDescription, EddystoneBeacon beacon) {
                        proximityBeaconHelper.updateButtonDescription(beacon, newButtonDescription, button, new ProximityBeaconHelper.ProximityBeaconCallback<Void>() {
                            @Override
                            public void onFailure(Throwable t) {
                                Log.d("No attachment available for nearby beacon.");
                                if (isAdded()) {
                                    nameEditText.setHint(R.string.enter_button_name);
                                    Toast.makeText(getActivity(), "Failed to save Button name.", Toast.LENGTH_SHORT).show();

                                    if (t instanceof GoogleAuthException) {
                                        proximityBeaconHelper.requiresProximityAPIAuthentication(getActivity());
                                    }
                                }
                            }

                            @Override
                            public void onSuccess(Void responseValue) {
                                Log.d("BeaconAttachment updated with Button description!");
                                if (isAdded()) {
                                    Toast.makeText(getActivity(), "Button name has been saved to the cloud.", Toast.LENGTH_SHORT).show();
                                }

                                dismiss();
                            }
                        });
                    }
                });

        Dialog dialog = builder.create();

        dialog.getWindow().getAttributes().windowAnimations = R.style.slideup_dialog_animation;
        dialog.setCanceledOnTouchOutside(false);

        setupViews();

        return dialog;
    }

    @Override
    public void onResume() {
        super.onResume();

        proximityBeaconHelper.requiresProximityAPIAuthentication(getActivity());
    }

    protected Optional<Button> getButton() {
        return buttonDao.getButton(getButtonId());
    }

    protected void setupViews() {

        final Button existingButton = getButton().get();

        nameEditText.setText(existingButton.getName());

        autoModeSwitch.setChecked(existingButton.isAutoModeEnabled());
        autoModeSwitch.setChecked(existingButton.isAutoModeEnabled());
        autoModeSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                buttonDao.setButtonAutoMode(getButtonId(), autoModeSwitch.isChecked());
            }
        });
    }

    private synchronized String getButtonId() {
        return getArguments().getString("buttonId");
    }

    private synchronized void setButtonId(String buttonId) {
        getArguments().putString("buttonId", buttonId);
    }

    @Override
    public void onAttach(Activity activity) {
        super.onAttach(activity);
    }

    public Switch getAutoModeSwitch() {
        return autoModeSwitch;
    }
}

