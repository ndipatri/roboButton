package com.ndipatri.iot.roboButton.fragments;

import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DialogFragment;
import android.content.DialogInterface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;

public class BeaconDetailsDialogFragment extends DialogFragment {

    private static RoboLogger Log = new RoboLogger(BeaconDetailsDialogFragment.class);

    protected @InjectView(R.id.descriptionEditText)
    EditText descriptionEditText;

    protected @InjectView(R.id.sensitivitySeekbar)
    SeekBar sensitivitySeekbar;

    @Inject
    BusProvider bus;

    @Inject
    ProximityBeaconHelper proximityBeaconHelper;

    @Inject
    protected BeaconDao beaconDao;

    public static BeaconDetailsDialogFragment newInstance(String beaconHardwareAddress) {

        BeaconDetailsDialogFragment fragment = new BeaconDetailsDialogFragment();
        Bundle args = new Bundle();
        fragment.setArguments(args);

        fragment.setBeaconHardwareAddress(beaconHardwareAddress);

        return fragment;
    }

    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {

        ((RBApplication)getActivity().getApplication()).getGraph().inject(this);

        AlertDialog.Builder builder = new AlertDialog.Builder(getActivity());

        String dialogTitle = getResources().getString(R.string.configure_beacon);
        TextView titleView = new TextView(getActivity());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        titleView.setText(dialogTitle);
        titleView.setGravity(Gravity.CENTER);

        View dialogView = LayoutInflater.from(getActivity()).inflate(R.layout.dialog_beacon_details, null);

        // Use ButterKnife for view injection (http://jakewharton.github.io/butterknife/)
        Views.inject(this, dialogView);

        builder.setTitle(dialogTitle)
                //.setCustomTitle(titleView)
                .setView(dialogView)
                .setNeutralButton("Done", new DialogInterface.OnClickListener() {

                    private final EddystoneBeacon beacon = getBeacon().get();

                    @Override
                    public void onClick(DialogInterface dialog, int which) {

                        String newDescription = descriptionEditText.getText().toString();
                        if (!newDescription.isEmpty() &&
                                (beacon.getDescription() == null || !beacon.getDescription().equals(newDescription))) {

                            need to change this to 'updateBeaconInformation' and grab 'range' info from
                                    seek bar as well!!
                            updateBeaconDescription(beacon, descriptionEditText.getText().toString());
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
    public void onPause() {
        super.onPause();
        bus.unregister(this);
    }

    @Override
    public void onResume() {
        super.onResume();
        bus.register(this);

        proximityBeaconHelper.requiresProximityAPIAuthentication(getActivity());
    }

    protected Optional<EddystoneBeacon> getBeacon() {
        return beaconDao.getNearbyBeacon(getBeaconHardwareAddress());
    }

    protected void setupViews() {
        final EddystoneBeacon beacon = getBeacon().get();
        if (beacon.getDescription().isPresent()) {
            descriptionEditText.setHint(beacon.getDescription().get());
        }

        sensitivitySeekbar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {

            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {

            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {

            }
        });
    }

    private synchronized String getBeaconHardwareAddress() {
        return getArguments().getString("beaconHardwareAddress");
    }

    private synchronized void setBeaconHardwareAddress(String beaconHardwareAddress) {
        getArguments().putString("beaconHardwareAddress", beaconHardwareAddress);
    }

    private void updateBeaconDescription(final EddystoneBeacon beacon, final String description) {

        proximityBeaconHelper.updateBeaconDescription(beacon, description, new ProximityBeaconHelper.ProximityBeaconCallback<Void>() {
            @Override
            public void onFailure() {
                String msg = "Failed to name beacon.";
                Log.e(msg);
                if (isAdded()) {
                    Toast.makeText(getActivity(), msg, Toast.LENGTH_SHORT).show();
                }
                dismiss();
            }

            @Override
            public void onSuccess(Void response) {

                dismiss();
            }
        });
    }
}

