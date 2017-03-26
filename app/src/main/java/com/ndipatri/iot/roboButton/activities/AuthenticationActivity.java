package com.ndipatri.iot.roboButton.activities;

import android.accounts.AccountManager;
import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.support.v7.app.AppCompatActivity;
import android.widget.Toast;

import com.google.android.gms.auth.GooglePlayServicesAvailabilityException;
import com.google.android.gms.auth.UserRecoverableAuthException;
import com.google.android.gms.common.AccountPicker;
import com.google.android.gms.common.GooglePlayServicesUtil;
import com.google.android.gms.common.SignInButton;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.eddystone.google.BeaconProximityHelper;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import io.reactivex.Observer;
import io.reactivex.disposables.Disposable;

public class AuthenticationActivity extends AppCompatActivity {

    private static RoboLogger Log = new RoboLogger(AuthenticationActivity.class);

    private static final int REQUEST_PICK_ACCOUNT = 42;
    private static final int REQUEST_ERROR_RECOVER = 43;

    @InjectView(R.id.chooseGoogleAccountButton)
    SignInButton chooseGoogleAccountButton;

    @Inject
    BeaconProximityHelper beaconProximityHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_authentiation);

        Views.inject(this);

        ((RBApplication) getApplicationContext()).getGraph().inject(this);

        chooseGoogleAccountButton.setOnClickListener(v -> pickUserAccount());
    }

    private void pickUserAccount() {
        String[] accountTypes = new String[]{"com.google"};
        Intent intent = AccountPicker.newChooseAccountIntent(null, null, accountTypes, true, null, null, null, null);
        startActivityForResult(intent, REQUEST_PICK_ACCOUNT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent intent) {
        super.onActivityResult(requestCode, resultCode, intent);

        if (requestCode == REQUEST_PICK_ACCOUNT) {
            // Receiving a result from the AccountPicker
            if (resultCode == RESULT_OK) {

                // With the account name acquired, go get the auth token
                getFirstTokenForAccount(intent.getStringExtra(AccountManager.KEY_ACCOUNT_NAME));

            } else if (resultCode == RESULT_CANCELED) {
                // The account picker dialog closed without selecting an account.
                // Notify users that they must pick an account to proceed.
                // and let them try again...
                Toast.makeText(this, "You have to select an account.", Toast.LENGTH_SHORT).show();
            }
        }

        // Handle the result from exceptions.. the google account has been selected and
        // user has authorized account
        if (requestCode == REQUEST_ERROR_RECOVER && resultCode == RESULT_OK) {
            Log.d("All permissions have been granted with this application for selected Google account.");

            // Preemptively get a token so we have it when it's needed
            getFirstTokenForAccount(intent.getStringExtra("selectedGoogleAccount"));
        }
    }

    protected void getFirstTokenForAccount(final String selectedGoogleAccount) {
        beaconProximityHelper.getOAuthToken(selectedGoogleAccount).subscribe(new Observer<String>() {
            @Override
            public void onSubscribe(Disposable d) {}

            @Override
            public void onNext(String s) {
                // We only do this once we've successfully retrieved an oauth token for this
                // account
                //
                // We don't actually use the token now, we just want to 'prime' the
                // GoogleAuthUtil so it can produce future tokens with very little
                // likelihood of user interaction.
                Log.e("OAuth token successfully retrieved.");
                RBApplication.getInstance().setGoogleAccountForOAuth(selectedGoogleAccount);

                finish();
            }

            @Override
            public void onError(Throwable e) {
                if (e instanceof UserRecoverableAuthException) {
                    promptUserToResolveException((Exception) e, selectedGoogleAccount);
                } else {
                    Log.e("Fatal Exception", e);
                }
            }

            @Override
            public void onComplete() {

            }
        });
    }

    public void promptUserToResolveException(final Exception exception, final String selectedGoogleAccount) {
        if (exception instanceof GooglePlayServicesAvailabilityException) {
            // The Google Play services APK is old, disabled, or not present.
            // Show a dialog created by Google Play services that allows
            // the user to createOrUpdate the APK
            int statusCode = ((GooglePlayServicesAvailabilityException) exception).getConnectionStatusCode();

            Dialog dialog = GooglePlayServicesUtil.getErrorDialog(statusCode,
                    AuthenticationActivity.this,
                    REQUEST_ERROR_RECOVER);
            dialog.show();
        } else if (exception instanceof UserRecoverableAuthException) {
            // Unable to authenticate, such as when the user has not yet granted
            // the app access to the account, but the user can fix this.
            // Forward the user to an activity in Google Play services.
            Intent intent = ((UserRecoverableAuthException) exception).getIntent();
            intent.putExtra("selectedGoogleAccount", selectedGoogleAccount);
            startActivityForResult(intent, REQUEST_ERROR_RECOVER);
        }
    }
}
