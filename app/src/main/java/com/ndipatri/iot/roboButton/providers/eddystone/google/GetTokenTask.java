package com.ndipatri.iot.roboButton.providers.eddystone.google;

import android.os.AsyncTask;

import com.google.android.gms.auth.GoogleAuthUtil;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

public class GetTokenTask extends AsyncTask<Void, Void, String> {

    private static RoboLogger Log = new RoboLogger(com.ndipatri.iot.roboButton.providers.eddystone.google.GetTokenTask.class);

    // NJD TODO - obviously, this is too cumbersome for an AsyncTask...
    private static final String SCOPE_PROXIMITY =
            "oauth2:https://www.googleapis.com/auth/userlocation.beacon.registry";

    private String selectedGoogleAccount;
    private GetTokenListener getTokenListener;

    private Exception ex;

    public GetTokenTask(String selectedGoogleAccount, GetTokenListener getTokenListener) {
        this.selectedGoogleAccount = selectedGoogleAccount;
        this.getTokenListener = getTokenListener;
    }

    @Override
    protected String doInBackground(Void... params) {
        try {
            Log.d("Retrieving Google OAuth token for Account '" + selectedGoogleAccount + "'...");
            return GoogleAuthUtil.getToken(RBApplication.getInstance().getApplicationContext(),
                    selectedGoogleAccount,
                    SCOPE_PROXIMITY);
        } catch (Exception ex) {
            this.ex = ex;

            return null;
        }
    }

    @Override
    protected void onPostExecute(String result) {
        if (result != null) {
            getTokenListener.onSuccess(result);
        } else {
            getTokenListener.onAuthFailure(ex);
        }
    }

    public interface GetTokenListener {
        void onAuthFailure(Exception ex);

        void onSuccess(String token);
    }
}
