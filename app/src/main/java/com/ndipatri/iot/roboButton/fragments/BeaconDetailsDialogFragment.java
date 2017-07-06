package com.ndipatri.iot.roboButton.fragments;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.support.v4.app.DialogFragment;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.android.annotations.Nullable;
import com.google.android.gms.common.GooglePlayServicesNotAvailableException;
import com.google.android.gms.common.GooglePlayServicesRepairableException;
import com.google.android.gms.common.api.GoogleApiClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.places.Place;
import com.google.android.gms.location.places.Places;
import com.google.android.gms.location.places.ui.PlacePicker;
import com.google.common.base.Optional;
import com.google.common.base.Strings;
import com.ndipatri.iot.googleproximity.container.GoogleProximity;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.DisplayUtils;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.util.Objects;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import io.reactivex.CompletableObserver;
import io.reactivex.disposables.Disposable;
import io.realm.Realm;

import static android.app.Activity.RESULT_OK;

public class BeaconDetailsDialogFragment extends DialogFragment {

    private static final int PLACE_PICKER_REQUEST = 1;

    private static RoboLogger LOG = new RoboLogger(BeaconDetailsDialogFragment.class);

    protected
    @InjectView(R.id.descriptionEditText)
    EditText descriptionEditText;

    protected
    @InjectView(R.id.sensitivitySeekbar)
    SeekBar sensitivitySeekbar;

    protected
    @InjectView(R.id.rangeTextView)
    TextView rangeTextView;

    protected
    @InjectView(R.id.placeTextView)
    TextView placeTextView;

    protected
    @InjectView(R.id.capturePlaceButton)
    Button capturePlaceButton;

    @Inject
    BeaconDao beaconDao;

    private Realm realm;

    private GoogleApiClient googleApiClient;

    // This serves as a DTO not a DAO.. so it's detached.
    protected EddystoneBeacon detachedBeacon;

    protected String updatedPlaceId;
    protected String updatedPlaceName;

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
                        !detachedBeacon.getDistanceThreshold().equals(updatedDistanceThreshold) ||
                        !Objects.equals(updatedPlaceId, detachedBeacon.getPlaceId())) {

                        detachedBeacon.setDescription(updatedDescription);
                        detachedBeacon.setDistanceThreshold(updatedDistanceThreshold);
                        detachedBeacon.setPlaceId(updatedPlaceId);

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

        GoogleProximity.getInstance().redirectToAuthenticationActivityIfNecessary(getActivity());

        realm = Realm.getDefaultInstance();

        // for Place lookup
        connectGoogleClient(context);
    }

    @Override
    public void onDetach() {
        super.onDetach();

        realm.close();
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == PLACE_PICKER_REQUEST) {
            if (resultCode == RESULT_OK) {
                Place place = PlacePicker.getPlace(data, getActivity());

                updatedPlaceId = place.getId();
                updatedPlaceName = place.getName().toString();

                placeTextView.setVisibility(View.VISIBLE);
                placeTextView.setText(updatedPlaceName);
            }
        }
    }

    private void setupViews() {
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

        if (Strings.isNullOrEmpty(detachedBeacon.getPlaceId())) {
            placeTextView.setVisibility(View.GONE);
        } else {
            updatePlaceName(detachedBeacon.getPlaceId());
        }

        capturePlaceButton.setOnClickListener(v -> {
            PlacePicker.IntentBuilder builder = new PlacePicker.IntentBuilder();

            try {
                startActivityForResult(builder.build(getActivity()), PLACE_PICKER_REQUEST);
            } catch (GooglePlayServicesRepairableException e) {
                // This fragment redirects if GP hasn't been setup yet...
                LOG.e("GooglePlayService errors ignored.", e);
            } catch (GooglePlayServicesNotAvailableException e) {
                // This fragment redirects if GP hasn't been setup yet...
                LOG.e("GooglePlayService errors ignored.", e);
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

        GoogleProximity.getInstance().updateBeacon(updatedBeacon.getAdvertiseId(),
                                                   updatedBeacon.getDescription(),
                                                   updatedBeacon.getDistanceThreshold(),
                                                   updatedBeacon.getPlaceId())
                .subscribe(new CompletableObserver() {
            @Override
            public void onSubscribe(Disposable updateDisposable) {}

            @Override
            public void onComplete() {
                dismiss();
            }

            @Override
            public void onError(Throwable e) {
                LOG.e("Exception while updating Beacon.", e);

                GoogleProximity.getInstance().redirectToAuthenticationActivityIfNecessary(getActivity());

                String msg = "Failed to createOrUpdate beacon.";
                LOG.e(msg);
                if (isAdded()) {
                    Toast.makeText(getActivity(), msg, Toast.LENGTH_SHORT).show();
                }
                dismiss();
            }
        });
    }

    private void connectGoogleClient(Context context) {

            LOG.d("Starting Google API client...");
            googleApiClient = new GoogleApiClient.Builder(context)
                    .addConnectionCallbacks(new GoogleApiClient.ConnectionCallbacks() {
                        @Override
                        public void onConnected(@Nullable Bundle bundle) {
                            LOG.d("GoogleClient connection successful.");

                            if (null != detachedBeacon.getPlaceId()) {
                                updatePlaceName(detachedBeacon.getPlaceId());
                            }
                        }

                        @Override
                        public void onConnectionSuspended(int i) {
                            // The connection to Google Play services was lost for some reason. We call connect() to
                            // attempt to re-establish the connection.
                            LOG.d("GoogleClient connection suspended");
                            googleApiClient.connect();
                        }
                    })
                    .addOnConnectionFailedListener(connectionResult -> LOG.d("GoogleClient connection failed: ConnectionResult.getErrorCode() = " + connectionResult.getErrorCode()))
                    .addApi(LocationServices.API)
                    .addApi(Places.GEO_DATA_API)
                    .addApi(Places.PLACE_DETECTION_API)
                    .build();
            googleApiClient.connect();
    }

    private void updatePlaceName(String placeId) {

        LOG.d("Retrieving Place for id '" + placeId + ".");

        if (isAdded()) {

            Places.GeoDataApi.getPlaceById(googleApiClient, new String[]{placeId}).setResultCallback(places -> {

                Place beaconPlace = places.get(0);

                // free up memory

                placeTextView.setVisibility(View.VISIBLE);
                placeTextView.setText(beaconPlace.getName());

                updatedPlaceId = placeId;
                updatedPlaceName = beaconPlace.getName().toString();

                places.release();
            });
        }
    }
}

