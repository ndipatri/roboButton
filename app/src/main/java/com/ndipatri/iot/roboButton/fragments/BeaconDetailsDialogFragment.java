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
import com.ndipatri.iot.roboButton.utils.DisplayUtils;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import io.reactivex.CompletableObserver;
import io.reactivex.disposables.Disposable;
import io.realm.Realm;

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
    BeaconProximityHelper beaconProximityHelper;

    @Inject
    BeaconDao beaconDao;

    private Realm realm;

    // This serves as a DTO not a DAO.. so it's detached.
    protected EddystoneBeacon detachedBeacon;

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

        Optional<EddystoneBeacon> beaconToUpdateOptional = beaconDao.getBeaconById(Realm.getDefaultInstance(), getBeaconHardwareAddress());
        if (!beaconToUpdateOptional.isPresent()) {
            Toast.makeText(getActivity(), "Beacon is no longer nearby.", Toast.LENGTH_SHORT).show();
            dismiss();

            return null;
        }

        // We're now using this as a simple DTO.. not a DAO..
        detachedBeacon = realm.copyFromRealm(beaconToUpdateOptional.get());

        builder.setTitle(dialogTitle)
                //.setCustomTitle(titleView)
                .setView(dialogView)
                .setNeutralButton("Done", (dialog, which) -> {

                    String updatedDescription = descriptionEditText.getText().toString();
                    int updatedDistanceThreshold = Integer.parseInt(rangeTextView.getText().toString());

                    if (!detachedBeacon.getDescription().equals(updatedDescription) ||
                        !detachedBeacon.getDistanceThreshold().equals(updatedDistanceThreshold)) {

                        detachedBeacon.setDescription(updatedDescription);
                        detachedBeacon.setDistanceThreshold(updatedDistanceThreshold);

                        updateBeacon(detachedBeacon);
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

        beaconProximityHelper.redirectToAuthenticationActivityIfNecessary(context);

        realm = Realm.getDefaultInstance();
    }

    @Override
    public void onDetach() {
        super.onDetach();

        realm.close();
    }

    protected void setupViews() {
        descriptionEditText.setText(detachedBeacon.getDescription());

        rangeTextView.setText(Integer.toString(detachedBeacon.getDistanceThreshold()));
        rangeTextView.setTextSize(DisplayUtils.getPixels(TypedValue.COMPLEX_UNIT_SP, 8));

        sensitivitySeekbar.setProgress(detachedBeacon.getDistanceThreshold());
        sensitivitySeekbar.setMax(EddystoneBeacon.BEACON_MAX_RANGE_DEFAULT); // a range value between 0 and 5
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
            public void onSubscribe(Disposable updateDisposable) {}

            @Override
            public void onComplete() {
                dismiss();
            }

            @Override
            public void onError(Throwable e) {
                Log.e("Exception while updating Beacon.", e);

                beaconProximityHelper.redirectToAuthenticationActivityIfNecessary(getActivity());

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

