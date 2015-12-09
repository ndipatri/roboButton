package com.ndipatri.roboButton.fragments;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DialogFragment;
import android.content.DialogInterface;
import android.os.Bundle;
import android.support.annotation.Nullable;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.google.common.base.Optional;
import com.ndipatri.roboButton.R;
import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.events.BeaconFoundEvent;
import com.ndipatri.roboButton.models.Button;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.roboButton.utils.BusProvider;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;

public class BeaconDetailsDialogFragment extends DialogFragment {

    private static final String TAG = BeaconDetailsDialogFragment.class.getCanonicalName();

    // ButterKnife Injected Views
    protected @InjectView(R.id.descriptionEditText) EditText descriptionEditText;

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
                                ( beacon.getDescription() == null || !beacon.getDescription().equals(newDescription))) {

                            final String description = descriptionEditText.getText().toString();
                            proximityBeaconHelper.updateBeaconDescription(beacon, description, new ProximityBeaconHelper.ProximityBeaconCallback<String>() {
                                @Override
                                public void onFailure() {
                                    String msg = "Failed to name beacon.";
                                    Log.e(TAG, msg);
                                    if (isAdded()) {
                                        Toast.makeText(getActivity(), msg, Toast.LENGTH_SHORT).show();
                                    }
                                    dismiss();
                                }

                                @Override
                                public void onSuccess(@Nullable String responseValue) {

                                    // We're going to make the assumption that since we got a
                                    // success back, we do NOT need to retrieve this data from
                                    // the very same Proximity API.. We'll assume the data exists.
                                    beacon.setDescription(description);
                                    beaconDao.update(beacon);

                                    bus.post(new BeaconFoundEvent(beacon));

                                    dismiss();
                                }
                            });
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

    protected Optional<EddystoneBeacon> getBeacon() {
        return beaconDao.getNearbyBeacon(getBeaconHardwareAddress());
    }

    protected void setupViews() {
        final EddystoneBeacon beacon = getBeacon().get();
        if (beacon.getDescription().isPresent()) {
            descriptionEditText.setHint(beacon.getDescription().get());
        }
    }

    private synchronized String getBeaconHardwareAddress() {
        return getArguments().getString("beaconHardwareAddress");
    }

    private synchronized void setBeaconHardwareAddress(String beaconHardwareAddress) {
        getArguments().putString("beaconHardwareAddress", beaconHardwareAddress);
    }

    @Override
    public void onAttach(Activity activity) {
        super.onAttach(activity);
    }
}

