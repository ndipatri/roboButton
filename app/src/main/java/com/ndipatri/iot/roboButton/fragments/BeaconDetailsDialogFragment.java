package com.ndipatri.iot.roboButton.fragments;

import android.app.Activity;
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
import com.ndipatri.iot.roboButton.models.BeaconAttachment;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.DisplayUtils;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import rx.functions.Action1;

public class BeaconDetailsDialogFragment extends DialogFragment {

    private static RoboLogger Log = new RoboLogger(BeaconDetailsDialogFragment.class);

    protected @InjectView(R.id.descriptionEditText)
    EditText descriptionEditText;

    protected @InjectView(R.id.sensitivitySeekbar)
    SeekBar sensitivitySeekbar;

    protected @InjectView(R.id.rangeTextView)
    TextView rangeTextView;

    @Inject
    BusProvider bus;

    @Inject
    ProximityBeaconHelper proximityBeaconHelper;

    @Inject
    protected BeaconDao beaconDao;

    protected EddystoneBeacon beacon;

    public static BeaconDetailsDialogFragment newInstance(String beaconHardwareAddress) {

        BeaconDetailsDialogFragment fragment = new BeaconDetailsDialogFragment();
        Bundle args = new Bundle();
        fragment.setArguments(args);

        fragment.setBeaconHardwareAddress(beaconHardwareAddress);

        return fragment;
    }

    public BeaconDetailsDialogFragment() {
        RBApplication.getInstance().getGraph().inject(this);
    }

    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {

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

                    @Override
                    public void onClick(DialogInterface dialog, int which) {

                        String newDescription = descriptionEditText.getText().toString();
                        if (!newDescription.isEmpty() &&
                            (beacon.getDescription() == null || !beacon.getDescription().equals(newDescription))) {

                            updateBeaconDescription(beacon, descriptionEditText.getText().toString());
                        }

                        String newRange = rangeTextView.getText().toString();
                        if (!newRange.isEmpty() &&
                                (beacon.getDistanceThreshold() == null || !beacon.getDistanceThreshold().equals(newRange))) {

                            updateBeaconRange(beacon, Integer.parseInt(rangeTextView.getText().toString()));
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
    }

    @Override
    public void onAttach(Activity activity) {
        super.onAttach(activity);

        proximityBeaconHelper.redirectToAuthenticationActivityIfNecessary(activity);
    }

    protected Optional<EddystoneBeacon> getBeacon() {
        return beaconDao.getBeacon(getBeaconHardwareAddress());
    }

    protected void setupViews() {
        final Optional<EddystoneBeacon> beaconOptional = getBeacon();

        if (!beaconOptional.isPresent()) {
            Toast.makeText(getActivity(), "Beacon is no longer nearby.", Toast.LENGTH_SHORT).show();
            dismiss();
        }

        beacon = beaconOptional.get();

        descriptionEditText.setHint(beacon.getDescription());

        rangeTextView.setText(Integer.toString(beacon.getDistanceThreshold()));
        rangeTextView.setTextSize(DisplayUtils.getPixels(TypedValue.COMPLEX_UNIT_SP, 8));

        sensitivitySeekbar.setProgress(beacon.getDistanceThreshold());
        sensitivitySeekbar.setMax(100); // a range value between 0 and 100
        sensitivitySeekbar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {

            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                rangeTextView.setText(Integer.toString(progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                rangeTextView.setTextSize(DisplayUtils.getPixels(TypedValue.COMPLEX_UNIT_SP, 20));
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                rangeTextView.setTextSize(DisplayUtils.getPixels(TypedValue.COMPLEX_UNIT_SP, 8));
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

        proximityBeaconHelper.updateBeaconDescription(beacon, description)
                .subscribe(
                        new Action1<BeaconAttachment>() {
                            @Override
                            public void call(BeaconAttachment beaconAttachment) {
                                dismiss();
                            }
                        }, new Action1<Throwable>() {
                            @Override
                            public void call(Throwable throwable) {

                                // NJD TODO - need to detect auth exception...
                                //proximityBeaconHelper.redirectToAuthenticationActivityIfNecessary(getActivity());

                                String msg = "Failed to update beacon description.";
                                Log.e(msg);
                                if (isAdded()) {
                                    Toast.makeText(getActivity(), msg, Toast.LENGTH_SHORT).show();
                                }
                                dismiss();
                            }
                        });
    }

    private void updateBeaconRange(final EddystoneBeacon beacon, final int range) {

        proximityBeaconHelper.updateBeaconRange(beacon, range)
                .subscribe(
                        new Action1<BeaconAttachment>() {
                            @Override
                            public void call(BeaconAttachment beaconAttachment) {

                            }
                        }, new Action1<Throwable>() {
                            @Override
                            public void call(Throwable throwable) {

                                // NJD TODO - need to detect auth exception...
                                //proximityBeaconHelper.redirectToAuthenticationActivityIfNecessary(getActivity());

                                String msg = "Failed to update beacon range.";
                                Log.e(msg);
                                if (isAdded()) {
                                    Toast.makeText(getActivity(), msg, Toast.LENGTH_SHORT).show();
                                }
                                dismiss();
                            }
                        });
    }
}

