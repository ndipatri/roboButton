// Copyright 2015 Google Inc. All rights reserved.
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//    http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.ndipatri.roboButton.providers.eddystone.google;

import android.content.Context;
import android.os.AsyncTask;
import android.util.Log;

import com.google.api.client.googleapis.auth.oauth2.GoogleCredential;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.json.jackson2.JacksonFactory;
import com.google.api.client.util.SecurityUtils;
import com.ndipatri.roboButton.R;
import com.squareup.okhttp.Callback;
import com.squareup.okhttp.MediaType;
import com.squareup.okhttp.OkHttpClient;
import com.squareup.okhttp.Request;
import com.squareup.okhttp.RequestBody;

import org.json.JSONObject;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.util.Collections;

/**
 * This is a thread-safe class meant to be used for all Google Proximity API operations.  A single
 * OkHttpClient will be shared (and benefit from response caching connection re-use, etc.)
 */
public class ProximityBeaconProviderImpl implements ProximityBeaconProvider {
    private static final String TAG = ProximityBeaconProviderImpl.class.getSimpleName();
    private static final String ENDPOINT = "https://proximitybeacon.googleapis.com/v1beta1/";
    private static final String SCOPE = "https://www.googleapis.com/auth/userlocation.beacon.registry";
    public static final MediaType MEDIA_TYPE_JSON = MediaType.parse("application/json; charset=utf-8");
    public static final String API_KEY="AIzaSyBB6lWhl4vwjogA-9aXHZR0Zrg8kBvfFDo";

    public static final int REQUEST_CODE_PICK_ACCOUNT = 1000;
    public static final int REQUEST_CODE_ENABLE_BLE = 1001;
    public static final int REQUEST_CODE_RECOVER_FROM_PLAY_SERVICES_ERROR = 1002;
    public static final int REQUEST_CODE_PLACE_PICKER = 1003;

    private static final int GET = 0;
    private static final int PUT = 1;
    private static final int POST = 2;
    private static final int DELETE = 3;

    private final Context ctx;
    private final OkHttpClient httpClient;

    public ProximityBeaconProviderImpl(Context ctx) {
        this.ctx = ctx;
        this.httpClient = new OkHttpClient();
    }

    @Override
    public void getForObserved(Callback callback, JSONObject requestBody) {
        // The authorization step here isn't strictly necessary. The API key is enough.
        new AuthTask("beaconinfo:getforobserved", POST, false, requestBody.toString(), callback).execute();
    }

    @Override
    public void activateBeacon(Callback callback, String beaconName) {
        new AuthTask(beaconName + ":activate", POST, true, "", callback).execute();
    }

    @Override
    public void deactivateBeacon(Callback callback, String beaconName) {
        new AuthTask(beaconName + ":deactivate", POST, true, "", callback).execute();
    }

    @Override
    public void decommissionBeacon(Callback callback, String beaconName) {
        new AuthTask(beaconName + ":decommission", POST, true, "", callback).execute();
    }

    @Override
    public void getBeacon(Callback callback, String beaconName) {
        new AuthTask(beaconName, GET, true, "", callback).execute();
    }

    @Override
    public void listBeacons(Callback callback, String query) {
        new AuthTask("beacons" + "?q=" + query, GET, true, "", callback).execute();
    }

    @Override
    public void registerBeacon(Callback callback, JSONObject requestBody) {
        new AuthTask("beacons:register", POST, true, requestBody.toString(), callback).execute();
    }

    @Override
    public void updateBeacon(Callback callback, String beaconName, JSONObject requestBody) {
        new AuthTask(beaconName, PUT, true, requestBody.toString(), callback).execute();
    }

    @Override
    public void batchDeleteAttachments(Callback callback, String beaconName) {
        new AuthTask(beaconName + "/attachments:batchDelete", POST, true, "", callback).execute();
    }

    @Override
    public void createAttachment(Callback callback, String beaconName, JSONObject requestBody) {
        new AuthTask(beaconName + "/attachments", POST, true, requestBody.toString(), callback).execute();
    }

    @Override
    public void deleteAttachment(Callback callback, String attachmentName) {
        new AuthTask(attachmentName, DELETE, true, "", callback).execute();
    }

    @Override
    public void listAttachments(Callback callback, String beaconName) {
        new AuthTask(beaconName + "/attachments?namespacedType=*/*", GET, true, "", callback).execute();
    }

    @Override
    public void listDiagnostics(Callback callback, String beaconName) {
        new AuthTask(beaconName + "/diagnostics", GET, true, "", callback).execute();
    }

    @Override
    public void listNamespaces(Callback callback) {
        new AuthTask("namespaces", GET, true, "", callback).execute();
    }

    private class AuthTask extends AsyncTask<Void, Void, Void> {

        public static final String AUTHORIZATION = "Authorization";
        public static final String BEARER = "Bearer ";
        private final String urlPart;
        private final int method;
        private final boolean authorizationRequired;
        private final String json;
        private final Callback callback;

        //AuthTask(String urlPart, boolean authorizationRequired, Callback callback) {
        //  this(urlPart, GET, authorizationRequired,  "", callback);
        //}

        AuthTask(String urlPart, int method, boolean authorizationRequired, String json, Callback callback) {
            this.urlPart = urlPart;
            this.method = method;
            this.authorizationRequired = authorizationRequired;
            this.json = json;
            this.callback = callback;
        }

        @Override
        protected Void doInBackground(Void... params) {
            try {

                Log.d(TAG, "doInBackground()");

                HttpTransport httpTransport =  com.google.api.client.extensions.android.http.AndroidHttp.newCompatibleTransport();

                Request.Builder requestBuilder = new Request.Builder();
                if (authorizationRequired) {

                    // NJD TODO .. we can protect the private key with the password and query the user
                    // for this password once.. (stored in shared prefs after)..
                    PrivateKey serviceAccountPrivateKey =
                            SecurityUtils.loadPrivateKeyFromKeyStore(
                                    SecurityUtils.getPkcs12KeyStore(),
                                    ctx.getResources().openRawResource(R.raw.proximity_experimentation_cd1fd895665b),
                                    "notasecret",
                                    "privatekey",
                                    "notasecret");

                    // service account credential (uncomment setServiceAccountUser for domain-wide delegation)
                    GoogleCredential credential = new GoogleCredential.Builder().setTransport(httpTransport)
                            .setJsonFactory(JacksonFactory.getDefaultInstance())
                            .setServiceAccountId("300271318624-7qhml4hrsl1j1lpjuvulnprv6gi9flpq@developer.gserviceaccount.com")
                            .setServiceAccountScopes(Collections.singleton(SCOPE))
                    .setServiceAccountPrivateKey(serviceAccountPrivateKey)
                            .build();

                    credential.refreshToken();
                    String token = credential.getAccessToken();

                    requestBuilder.header(AUTHORIZATION, BEARER + token).url(ENDPOINT + urlPart);

                } else {

                    StringBuilder urlPartBuilder = new StringBuilder(urlPart).append("?key=").append(API_KEY);

                    requestBuilder.url(ENDPOINT + urlPartBuilder.toString());
                }

                switch (method) {
                    case PUT:
                        requestBuilder.put(RequestBody.create(MEDIA_TYPE_JSON, json));
                        break;
                    case POST:
                        requestBuilder.post(RequestBody.create(MEDIA_TYPE_JSON, json));
                        break;
                    case DELETE:
                        requestBuilder.delete(RequestBody.create(MEDIA_TYPE_JSON, json));
                        break;
                    default:
                        break;
                }
                Request request = requestBuilder.build();

                Log.d(TAG, "Issuing HTTP Request('" + request.urlString() + "') with body : '" + json + "'");

                httpClient.newCall(request).enqueue(new HttpCallback(callback));
            } catch (GeneralSecurityException e) {
                // GooglePlayServices.apk is either old, disabled, or not present
                // so we need to show the user some UI in the activity to recover.
                Log.e(TAG, "GeneralSecurityException", e);
            } catch (IOException e) {
                // The fetchToken() method handles Google-specific exceptions,
                // so this indicates something went wrong at a higher level.
                // TIP: Check for network connectivity before starting the AsyncTask.
                Log.e(TAG, "IOException", e);
            }
            return null;
        }
    }
}
