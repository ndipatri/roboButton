package com.ndipatri.iot.roboButton.fragments;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.support.v4.app.DialogFragment;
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
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.Beacon;
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.enums.AutoMode;
import com.ndipatri.iot.roboButton.enums.ButtonMode;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import io.reactivex.CompletableObserver;
import io.reactivex.disposables.Disposable;
import io.realm.Realm;

public class ButtonDetailsDialogFragment extends DialogFragment {

    private static RoboLogger Log = new RoboLogger(ButtonDetailsDialogFragment.class);

    // ButterKnife Injected Views
    protected
    @InjectView(R.id.nameEditText)
    EditText nameEditText;
    protected
    @InjectView(R.id.autoButtonSwitch)
    Switch autoButtonSwitch;
    protected
    @InjectView(R.id.momentarySwitch)
    Switch momentarySwitch;
    protected
    @InjectView(R.id.autoDisableSwitch)
    Switch autoDisableSwitch;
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
    protected ParticleCloudHelper particleCloudHelper;

    private Realm realm;

    // This serves as a DTO not a DAO.. so it's detached.
    private Button detachedButton;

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

        final Button buttonToUpdate = realm.where(Button.class).equalTo("id", getButtonId()).findFirst();
        if (null == buttonToUpdate) {
            Toast.makeText(RBApplication.getInstance(), "Button no longer exists.", Toast.LENGTH_SHORT).show();
            dismiss();

            return null;
        }

        // We're now using this as a simple DTO.. not a DAO..
        detachedButton = realm.copyFromRealm(buttonToUpdate);

        builder.setTitle(dialogTitle)
                .setView(dialogView)
                .setNeutralButton("Done", (dialog, which) -> {

                    detachedButton.setName(nameEditText.getText().toString());

                    // Give precedence to 'autoDisabled'.. if that's not selected, check for
                    // 'autoState'.. if that's not selected, then turn off auto mode altogether.
                    detachedButton.setAutoMode(autoDisableSwitch.isChecked() ? AutoMode.disabled.name() : autoButtonSwitch.isChecked() ? AutoMode.state.name() : AutoMode.none.name());
                    detachedButton.setSwitchMode(momentarySwitch.isChecked() ? ButtonMode.momentary.name() : ButtonMode.spst.name());
                    detachedButton.setEnabled(enabledSwitch.isChecked());

                    if (attachedSwitch.getVisibility() == View.VISIBLE) {
                        if (!attachedSwitch.isChecked()) {
                            detachedButton.setAssociatedBeaconId(null);
                        } else {
                            final Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeacon();
                            if (closestBeaconOptional.isPresent()) {
                                Beacon beacon = new Beacon(closestBeaconOptional.get());
                                detachedButton.setAssociatedBeaconId(beacon.getBeaconName());
                            }
                        }
                    }

                    particleCloudHelper.updateButton(detachedButton).subscribe(new CompletableObserver() {
                        @Override
                        public void onSubscribe(Disposable d) {

                        }

                        @Override
                        public void onComplete() {

                        }

                        @Override
                        public void onError(Throwable e) {
                            Toast.makeText(RBApplication.getInstance().getApplicationContext(), "Failed to createOrUpdate Button.", Toast.LENGTH_SHORT).show();
                        }
                    });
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

        realm = Realm.getDefaultInstance();
        bus.register(this);
    }

    @Override
    public void onDetach() {
        super.onDetach();

        realm.close();
        bus.unregister(this);
    }

    protected void setupViews() {

        nameEditText.setText(detachedButton.getName());

        autoDisableSwitch.setChecked(detachedButton.getAutoMode().equals(AutoMode.disabled.name()));
        autoDisableSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            // these are mutually exclusive options.
            if (isChecked && autoButtonSwitch.isChecked()) {
                autoButtonSwitch.setChecked(false);
            }
        });

        autoButtonSwitch.setChecked(detachedButton.getAutoMode().equals(AutoMode.state.name()));
        autoButtonSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            // these are mutually exclusive options.
            if (isChecked && autoDisableSwitch.isChecked()) {
                autoDisableSwitch.setChecked(false);
            }
        });

        momentarySwitch.setChecked(detachedButton.getSwitchMode().equals(ButtonMode.momentary.name()));
        enabledSwitch.setChecked(detachedButton.isEnabled());

        if (null == detachedButton.getAssociatedBeaconId()) {
            final Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeacon();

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
}

