package com.ndipatri.roboButton.fragments;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DialogFragment;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.provider.MediaStore;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.google.common.base.Optional;
import com.ndipatri.roboButton.R;
import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.roboButton.events.ButtonUpdatedEvent;
import com.ndipatri.roboButton.models.Button;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.roboButton.utils.BusProvider;

import java.util.Set;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;

public class ButtonDetailsDialogFragment extends DialogFragment {

    private static final String TAG = ButtonDetailsDialogFragment.class.getCanonicalName();

    // ButterKnife Injected Views
    protected @InjectView(R.id.nameEditText)
    EditText nameEditText;

    protected @InjectView(R.id.autoModeSwitch)
    Switch autoModeSwitch;

    protected @InjectView(R.id.buttonBackgroundImageView)
    ImageView buttonBackgroundImageView;

    protected @InjectView(R.id.buttonImageView)
    ImageView buttonImageView;

    @Inject
    BusProvider bus;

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

                        Set<EddystoneBeacon> nearbyBeacons = beaconDao.getNearbyBeacons();

                        if (null == button.getName() || !button.getName().equals(newButtonDescription)) {
                            if (!nearbyBeacons.isEmpty()) {
                                // NJD TODO - For now, choose first.. should sort beacons based on RSSI??
                                final EddystoneBeacon beacon = (EddystoneBeacon) nearbyBeacons.toArray()[0];

                                updateButtonDescription(button, newButtonDescription, beacon);
                            }
                        }
                    }

                    private void updateButtonDescription(final Button button, final String newButtonDescription, EddystoneBeacon beacon) {
                        proximityBeaconHelper.updateButtonDescription(beacon, newButtonDescription, button.getId(), new ProximityBeaconHelper.ProximityBeaconCallback<Void>() {
                            @Override
                            public void onFailure() {
                                Log.d(TAG, "No attachment available for nearby beacon.");
                                if (isAdded()) {
                                    nameEditText.setHint(R.string.enter_button_name);
                                    Toast.makeText(getActivity(), "Failed to save Button name.", Toast.LENGTH_SHORT).show();
                                }
                            }

                            @Override
                            public void onSuccess(Void responseValue) {
                                Log.d(TAG, "BeaconAttachment updated with Button description!");
                                if (isAdded()) {
                                    Toast.makeText(getActivity(), "Button name has been saved to the cloud.", Toast.LENGTH_SHORT).show();
                                }

                                // We update this now and save new value to our persistence layer.  Presumably, this persistence
                                // layer will be loaded with this cloud data upon initial button discovery elsewhere.
                                button.setName(newButtonDescription);
                                buttonDao.createOrUpdateButton(button);
                                postButtonUpdatedEvent(getButtonId());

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

    protected Optional<Button> getButton() {
        return buttonDao.getButton(getButtonId());
    }

    protected void setupViews() {

        final Button existingButton = getButton().get();

        String existingName = existingButton.getName();

        nameEditText.setHint(existingName.equals("") ? "Button Name" : existingName);

        buttonImageView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                dispatchTakePictureIntent();

                return true;
            }
        });

        autoModeSwitch.setChecked(existingButton.isAutoModeEnabled());
        autoModeSwitch.setChecked(existingButton.isAutoModeEnabled());
        autoModeSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                Button button = getButton().get();
                button.setAutoModeEnabled(autoModeSwitch.isChecked());
                buttonDao.createOrUpdateButton(button);
            }
        });
    }

    protected void postButtonUpdatedEvent(final String buttonId) {
        new Handler(RBApplication.getInstance().getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                bus.post(new ButtonUpdatedEvent(buttonId));
            }
        });
    }

    static final int REQUEST_IMAGE_CAPTURE = 1;

    private void dispatchTakePictureIntent() {
        if (isAdded()) {
            Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            if (takePictureIntent.resolveActivity(getActivity().getPackageManager()) != null) {
                startActivityForResult(takePictureIntent, REQUEST_IMAGE_CAPTURE);
            }
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_IMAGE_CAPTURE && resultCode == Activity.RESULT_OK) {
            Bundle extras = data.getExtras();
            Bitmap imageBitmap = (Bitmap) extras.get("data");
            buttonBackgroundImageView.setImageBitmap(imageBitmap);
        }
    }

    private synchronized String getButtonId() {
        return getArguments().getString("buttonId");
    }

    private synchronized void setButtonId(String buttonId) {
        getArguments().putString("buttonId", buttonId);
    }

    public Switch getAutoModeSwitch() {
        return autoModeSwitch;
    }
}

