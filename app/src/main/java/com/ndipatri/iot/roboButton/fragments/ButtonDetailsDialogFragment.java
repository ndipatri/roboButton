package com.ndipatri.iot.roboButton.fragments;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.support.v4.app.DialogFragment;
import android.support.v4.content.FileProvider;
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
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonMode;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.io.File;
import java.io.IOException;
import java.util.List;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import io.reactivex.CompletableObserver;
import io.reactivex.disposables.Disposable;
import io.realm.Realm;

import static android.app.Activity.RESULT_OK;

public class ButtonDetailsDialogFragment extends DialogFragment {

    static final int REQUEST_IMAGE_CAPTURE_ON  = 1;
    static final int REQUEST_IMAGE_CAPTURE_OFF = 2;
    static final int REQUEST_IMAGE_CAPTURE_DISABLE = 3;

    private static RoboLogger Log = new RoboLogger(ButtonDetailsDialogFragment.class);

    // ButterKnife Injected Views
    protected
    @InjectView(R.id.nameEditText)
    EditText nameEditText;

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

    protected
    @InjectView(R.id.captureOnImageButton)
    View captureOnImageButton;

    protected
    @InjectView(R.id.captureOffImageButton)
    View captureOffImageButton;

    protected
    @InjectView(R.id.captureDisableImageButton)
    View captureDisableImageButton;

    @Inject
    protected BeaconDao beaconDao;

    @Inject
    protected ButtonDao buttonDao;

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

        final Button buttonToUpdate = buttonDao.getButtonById(realm, getButtonId());
        if (null == buttonToUpdate) {
            Toast.makeText(RBApplication.getInstance(), "Button no longer exists.", Toast.LENGTH_SHORT).show();
            dismiss();

            return null;
        }

        captureOnImageButton.setOnClickListener(v -> dispatchTakePictureIntent(REQUEST_IMAGE_CAPTURE_ON));
        captureOffImageButton.setOnClickListener(v -> dispatchTakePictureIntent(REQUEST_IMAGE_CAPTURE_OFF));
        captureDisableImageButton.setOnClickListener(v -> dispatchTakePictureIntent(REQUEST_IMAGE_CAPTURE_DISABLE));

        // We're now using this as a simple DTO.. not a DAO..
        detachedButton = realm.copyFromRealm(buttonToUpdate);

        builder.setTitle(dialogTitle)
                .setView(dialogView)
                .setNeutralButton("Done", (dialog, which) -> {

                    detachedButton.setName(nameEditText.getText().toString());

                    // Give precedence to 'autoDisabled'.. if that's not selected, check for
                    // 'autoState'.. if that's not selected, then turn off auto mode altogether.
                    detachedButton.setAutoMode(autoDisableSwitch.isChecked());
                    detachedButton.setSwitchMode(momentarySwitch.isChecked() ? ButtonMode.momentary.name() : ButtonMode.spst.name());
                    detachedButton.setEnabled(enabledSwitch.isChecked());

                    if (attachedSwitch.getVisibility() == View.VISIBLE) {
                        if (!attachedSwitch.isChecked()) {
                            detachedButton.setAssociatedBeacon(null);
                        } else {
                            final Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeacon(realm);
                            if (closestBeaconOptional.isPresent()) {

                                EddystoneBeacon detachedBeacon = realm.copyFromRealm(closestBeaconOptional.get());
                                detachedButton.setAssociatedBeacon(detachedBeacon);
                            } else {
                                detachedButton.setAssociatedBeacon(null);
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
                            Log.e("Exception while createOrUpdate Button.", e);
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
    }

    @Override
    public void onDetach() {
        super.onDetach();

        realm.close();
    }

    protected void setupViews() {

        nameEditText.setText(detachedButton.getName());

        autoDisableSwitch.setChecked(detachedButton.isAutoMode());
        momentarySwitch.setChecked(detachedButton.getSwitchMode().equals(ButtonMode.momentary.name()));
        enabledSwitch.setChecked(detachedButton.isEnabled());

        if (null == detachedButton.getAssociatedBeacon()) {
            final Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeacon(realm);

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

    private void dispatchTakePictureIntent(int captureRequestType) {
        if (isAdded()) {

            ButtonState requestButtonState = ButtonState.unknown;
            switch (captureRequestType) {
                case REQUEST_IMAGE_CAPTURE_ON:
                    requestButtonState = ButtonState.on;
                    break;
                case REQUEST_IMAGE_CAPTURE_OFF:
                    requestButtonState = ButtonState.off;
                    break;
                case REQUEST_IMAGE_CAPTURE_DISABLE:
                    requestButtonState = ButtonState.disabled;
                    break;
            }

            File photoFile = detachedButton.getPhotoFile(getActivity().getFilesDir(), requestButtonState);

            if (!photoFile.exists()) {
                photoFile.getParentFile().mkdirs();
            }

            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            Uri outputUri = FileProvider.getUriForFile(getActivity(), RBApplication.AUTHORITY, photoFile);

            i.putExtra(MediaStore.EXTRA_OUTPUT, outputUri);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                ClipData clip =
                        ClipData.newUri(getActivity().getContentResolver(), "A photo", outputUri);

                i.setClipData(clip);
                i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } else {
                List<ResolveInfo> resInfoList =
                        getActivity().getPackageManager()
                                .queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY);

                for (ResolveInfo resolveInfo : resInfoList) {
                    String packageName = resolveInfo.activityInfo.packageName;
                    getActivity().grantUriPermission(packageName, outputUri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                }
            }

            startActivityForResult(i, captureRequestType);
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (resultCode == RESULT_OK &&
                (requestCode == REQUEST_IMAGE_CAPTURE_ON ||
                 requestCode == REQUEST_IMAGE_CAPTURE_OFF ||
                 requestCode == REQUEST_IMAGE_CAPTURE_DISABLE)) {

            Toast.makeText(getActivity(), "RoboButton image updated.", Toast.LENGTH_SHORT).show();

        } else {
            Toast.makeText(getActivity(), "Failed to capture new RoboButton image.", Toast.LENGTH_SHORT).show();
        }
    }
}

