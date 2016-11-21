package com.ndipatri.iot.roboButton.activities;


import android.accounts.AccountManager;
import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import com.google.android.gms.auth.GooglePlayServicesAvailabilityException;
import com.google.android.gms.auth.UserRecoverableAuthException;
import com.google.android.gms.common.AccountPicker;
import com.google.android.gms.common.GooglePlayServicesUtil;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.eddystone.google.GetTokenTask;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import butterknife.InjectView;
import butterknife.Views;

public class AuthenticationActivity extends Activity {

    private static RoboLogger Log = new RoboLogger(AuthenticationActivity.class);

    private static final int REQUEST_PICK_ACCOUNT = 42;
    private static final int REQUEST_ERROR_RECOVER = 43;

    @InjectView(R.id.chooseGoogleAccountButton)
    android.widget.Button chooseGoogleAccountButton;

    private String selectedGoogleAccount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_authentiation);

        Views.inject(this);

        ((RBApplication) getApplicationContext()).getGraph().inject(this);

        chooseGoogleAccountButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickUserAccount();
            }
        });
    }

    private void pickUserAccount() {
        String[] accountTypes = new String[]{"com.google"};
        Intent intent = AccountPicker.newChooseAccountIntent(null, null,
                accountTypes, true, null, null, null, null);
        startActivityForResult(intent, REQUEST_PICK_ACCOUNT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_PICK_ACCOUNT) {
            // Receiving a result from the AccountPicker
            if (resultCode == RESULT_OK) {
                selectedGoogleAccount = data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);

                // With the account name acquired, go get the auth token
                getFirstTokenForAccount();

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
            getFirstTokenForAccount();
        }
    }

    protected void getFirstTokenForAccount() {
        GetTokenTask task = new GetTokenTask(selectedGoogleAccount, new GetTokenTask.GetTokenListener() {
            @Override
            public void onAuthFailure(Exception ex) {
                if (ex instanceof UserRecoverableAuthException) {
                    promptUserToResolveException(ex);
                } else {
                    Log.e("Fatal Exception", ex);
                }
            }

            @Override
            public void onSuccess(String token) {
                // We only do this once we've successfully retrieved an oauth token for this
                // account
                // We don't actually use the token now, we just want to 'prime' the
                // GoogleAuthUtil so it can produce future tokens with very little
                // likelihood of user interaction.
                RBApplication.getInstance().setGoogleAccountForOAuth(selectedGoogleAccount);
                finish();
            }
        });
        task.execute();
    }

    public void promptUserToResolveException(final Exception e) {
        // Because this call comes from the AsyncTask, we must ensure that the following
        // code instead executes on the UI thread.
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (e instanceof GooglePlayServicesAvailabilityException) {
                    // The Google Play services APK is old, disabled, or not present.
                    // Show a dialog created by Google Play services that allows
                    // the user to createOrUpdate the APK
                    int statusCode = ((GooglePlayServicesAvailabilityException) e)
                            .getConnectionStatusCode();
                    Dialog dialog = GooglePlayServicesUtil.getErrorDialog(statusCode,
                            AuthenticationActivity.this,
                            REQUEST_ERROR_RECOVER);
                    dialog.show();
                } else if (e instanceof UserRecoverableAuthException) {
                    // Unable to authenticate, such as when the user has not yet granted
                    // the app access to the account, but the user can fix this.
                    // Forward the user to an activity in Google Play services.
                    Intent intent = ((UserRecoverableAuthException) e).getIntent();
                    startActivityForResult(intent,
                            REQUEST_ERROR_RECOVER);
                }
            }
        });
    }
}
