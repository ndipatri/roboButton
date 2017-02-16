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
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.eddystone.google.BeaconProximityHelper;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.DisplayUtils;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import io.reactivex.CompletableObserver;
import io.reactivex.disposables.Disposable;

public class BeaconDetailsDialogFragment extends DialogFragment {

    private static RoboLogger Log = new RoboLogger(BeaconDetailsDialogFragment.class);

    protected
    @InjectView(R.id.descriptionEditText)
    EditText descriptionEditText;

    protected
    @InjectView(R.id.sensitivitySeekbar)
    SeekBar sensitivitySeekbar;

    protected
    @InjectView(R.id.rangeTextView)
    TextView rangeTextView;

    @Inject
    BusProvider bus;

    @Inject
    BeaconProximityHelper beaconProximityHelper;

    @Inject
    protected BeaconDao beaconDao;

    protected EddystoneBeacon beacon;

    protected Disposable updateDisposable = null;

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
                .setNeutralButton("Done", (dialog, which) -> {

                    EddystoneBeacon updatedBeacon = new EddystoneBeacon(beacon);
                    updatedBeacon.setDescription(descriptionEditText.getText().toString());
                    updatedBeacon.setDistanceThreshold(Integer.parseInt(rangeTextView.getText().toString()));

                    if (!beacon.getDescription().equals(updatedBeacon.getDescription()) ||
                        !beacon.getDistanceThreshold().equals(updatedBeacon.getDistanceThreshold())) {

                        updateBeacon(updatedBeacon);
                    }
                });

        Dialog dialog = builder.create();

        dialog.getWindow().getAttributes().windowAnimations = R.style.slideup_dialog_animation;
        dialog.setCanceledOnTouchOutside(false);

        setupViews();

        return dialog;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        if (null != updateDisposable) {
            updateDisposable.dispose();
        }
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
    public void onAttach(Context context) {
        super.onAttach(context);

        beaconProximityHelper.redirectToAuthenticationActivityIfNecessary(context);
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

        descriptionEditText.setText(beacon.getDescription());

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

    private void updateBeacon(final EddystoneBeacon updatedBeacon) {

        beaconProximityHelper.updateBeacon(updatedBeacon).subscribe(new CompletableObserver() {
            @Override
            public void onSubscribe(Disposable updateDisposable) {
                BeaconDetailsDialogFragment.this.updateDisposable = updateDisposable;
            }

            @Override
            public void onComplete() {
                dismiss();
            }

            @Override
            public void onError(Throwable e) {
                // NJD TODO - need to detect auth exception...
                //beaconProximityHelper.redirectToAuthenticationActivityIfNecessary(getActivity());

                String msg = "Failed to createOrUpdate beacon.";
                Log.e(msg);
                if (isAdded()) {
                    Toast.makeText(getActivity(), msg, Toast.LENGTH_SHORT).show();
                }
                dismiss();
            }
        });
    }
}

