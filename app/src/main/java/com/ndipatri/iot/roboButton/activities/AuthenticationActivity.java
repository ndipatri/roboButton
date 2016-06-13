package com.ndipatri.iot.roboButton.activities;


import android.accounts.AccountManager;
import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import com.google.android.gms.auth.GoogleAuthException;
import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.android.gms.auth.GooglePlayServicesAvailabilityException;
import com.google.android.gms.auth.UserRecoverableAuthException;
import com.google.android.gms.common.AccountPicker;
import com.google.android.gms.common.GooglePlayServicesUtil;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.io.IOException;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;

public class AuthenticationActivity extends Activity {

    private static RoboLogger Log = new RoboLogger(AuthenticationActivity.class);

    private static final int REQUEST_PICK_ACCOUNT = 42;
    private static final int REQUEST_ERROR_RECOVER = 43;

    private static final String SCOPE_PROXIMITY =
            "oauth2:https://www.googleapis.com/auth/userlocation.beacon.registry";

    @InjectView(R.id.chooseGoogleAccountButton)
    android.widget.Button chooseGoogleAccountButton;

    @InjectView(R.id.chooseGoogleAccountTextView)
    android.widget.Button chooseGoogleAccountTextView;

    @InjectView(R.id.indeterminateProgressBar)
    View indeterminateProgressBar;

    @Inject
    protected ProximityBeaconHelper proximityBeaconHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_authentiation);

        Views.inject(this);

        ((RBApplication) getApplicationContext()).getGraph().inject(this);

        boolean accountAlreadySelected = RBApplication.getInstance().hasGoogleAccountForOAuth();

        indeterminateProgressBar.setVisibility(accountAlreadySelected ? View.GONE : View.VISIBLE);
        chooseGoogleAccountButton.setVisibility(accountAlreadySelected ? View.VISIBLE : View.GONE);
        chooseGoogleAccountTextView.setVisibility(accountAlreadySelected ? View.VISIBLE : View.GONE);

        if (accountAlreadySelected) {
            // Just spin a progress modal until new token is retrieved with existing
            // credentials
            requestTokenInBackground();
        } else {
            // User must select an account

            chooseGoogleAccountButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pickUserAccount();
                }
            });
        }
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
                String selectedGoogleAccount = data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
                RBApplication.getInstance().setGoogleAccountForOAuth(selectedGoogleAccount);

                // With the account name acquired, go get the auth token
                GetTokenTask task = new GetTokenTask();
                task.execute();
            } else if (resultCode == RESULT_CANCELED) {
                // The account picker dialog closed without selecting an account.
                // Notify users that they must pick an account to proceed.
                Toast.makeText(this, "You have to select an account.", Toast.LENGTH_SHORT).show();
            }
        }
        // Handle the result from exceptions
        if (requestCode == REQUEST_ERROR_RECOVER && resultCode == RESULT_OK) {

            // Now the selected Google account has been authorized by user...
            requestTokenInBackground();
        }
    }

    private void requestTokenInBackground() {
        new GetTokenTask().execute(RBApplication.getInstance().getGoogleAccountForOAuth());
    }

    private class GetTokenTask extends AsyncTask<String, Void, String> {

        @Override
        protected String doInBackground(String... params) {
            String googleAccountName = params[0];
            try {
                return fetchToken(googleAccountName);
            } catch (IOException e) {
                return null;
            }
        }

        @Override
        protected void onPostExecute(String result) {
            if (result != null) {
                proximityBeaconHelper.setGoogleAccountToken(result);
                finish();
            }
        }
    }

    private String fetchToken(String email) throws IOException {
        try {
            Log.d("Retrieving Google OAuth token for Account '" + email + "'...");

            return GoogleAuthUtil.getToken(this, email, SCOPE_PROXIMITY);

            /** If we want to use private key from ServiceAccount ...
             // NJD TODO .. we can protect the private key with the password and query the user
             // for this password once.. (stored in shared prefs after)..

             HttpTransport httpTransport = com.google.api.client.extensions.android.http.AndroidHttp.newCompatibleTransport();

             PrivateKey serviceAccountPrivateKey =
             SecurityUtils.loadPrivateKeyFromKeyStore(
             SecurityUtils.getPkcs12KeyStore(),
             // NJD - we would download the below P12 private key by clicking on 'GetKey'
             // in the menu for ServiceAccount on the Credentials screen within the Google Developers Console.
             ctx.getResources().openRawResource(R.raw.proximity_experimentation_cd1fd895665b),
             "notasecret",
             "privatekey",
             "notasecret");

             // service account credential (uncomment setServiceAccountUser for domain-wide delegation)
             GoogleCredential credential = new GoogleCredential.Builder().setTransport(httpTransport)
             .setJsonFactory(JacksonFactory.getDefaultInstance())
             .setServiceAccountId("300271318624-7qhml4hrsl1j1lpjuvulnprv6gi9flpq@developer.gserviceaccount.com")
             .setServiceAccountScopes(Collections.singleton("https://www.googleapis.com/auth/userlocation.beacon.registry"))
             .setServiceAccountPrivateKey(serviceAccountPrivateKey)
             .build();

             credential.refreshToken();

             token = credential.getAccessToken();
             **/

        } catch (UserRecoverableAuthException e) {
            handleException(e);
        } catch (GoogleAuthException e) {
            Log.e("Fatal Exception", e);
        }

        return null;
    }

    public void handleException(final Exception e) {
        // Because this call comes from the AsyncTask, we must ensure that the following
        // code instead executes on the UI thread.
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (e instanceof GooglePlayServicesAvailabilityException) {
                    // The Google Play services APK is old, disabled, or not present.
                    // Show a dialog created by Google Play services that allows
                    // the user to update the APK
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
