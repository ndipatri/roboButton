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
import android.content.Intent;
import android.os.AsyncTask;
import android.util.Log;

import com.google.android.gms.auth.GoogleAuthException;
import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.android.gms.auth.UserRecoverableAuthException;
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
    public static final MediaType MEDIA_TYPE_JSON = MediaType.parse("application/json; charset=utf-8");
    public static final String API_KEY = "AIzaSyAvZDhzS0cI_jhCJFJk3sYpo1XvjpsezL0";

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
        new AuthTask("beaconinfo:getforobserved", POST, false, null, requestBody.toString(), callback).execute();
    }

    @Override
    public void activateBeacon(Callback callback, String beaconName, String googleAccountToken) {
        new AuthTask(beaconName + ":activate", POST, true, googleAccountToken, "", callback).execute();
    }

    @Override
    public void deactivateBeacon(Callback callback, String beaconName, String googleAccountToken) {
        new AuthTask(beaconName + ":deactivate", POST, true, googleAccountToken, "", callback).execute();
    }

    @Override
    public void decommissionBeacon(Callback callback, String beaconName, String googleAccountToken) {
        new AuthTask(beaconName + ":decommission", POST, true, googleAccountToken, "", callback).execute();
    }

    @Override
    public void getBeacon(Callback callback, String beaconName, String googleAccountToken) {
        new AuthTask(beaconName, GET, true, googleAccountToken, "", callback).execute();
    }

    @Override
    public void listBeacons(Callback callback, String query, String googleAccountToken) {
        new AuthTask("beacons" + "?q=" + query, GET, true, googleAccountToken, "", callback).execute();
    }

    @Override
    public void registerBeacon(Callback callback, JSONObject requestBody, String googleAccountToken) {
        new AuthTask("beacons:register", POST, true, googleAccountToken, requestBody.toString(), callback).execute();
    }

    @Override
    public void updateBeacon(Callback callback, String beaconName, JSONObject requestBody, String googleAccountToken) {
        new AuthTask(beaconName, PUT, true, googleAccountToken, requestBody.toString(), callback).execute();
    }

    @Override
    public void batchDeleteAttachments(Callback callback, String beaconName, String googleAccountToken) {
        new AuthTask(beaconName + "/attachments:batchDelete", POST, true, googleAccountToken, "", callback).execute();
    }

    @Override
    public void createAttachment(Callback callback, String beaconName, JSONObject requestBody, String googleAccountToken) {
        new AuthTask(beaconName + "/attachments", POST, true, googleAccountToken, requestBody.toString(), callback).execute();
    }

    @Override
    public void deleteAttachment(Callback callback, String attachmentName, String googleAccountToken) {
        new AuthTask(attachmentName, DELETE, true, googleAccountToken, "", callback).execute();
    }

    @Override
    public void listAttachments(Callback callback, String beaconName, String namespace, String type, String googleAccountToken) {
        new AuthTask(beaconName + "/attachments?namespacedType=" + namespace + "/" + type, GET, true, googleAccountToken, "", callback).execute();
    }

    @Override
    public void listDiagnostics(Callback callback, String beaconName, String googleAccountToken) {
        new AuthTask(beaconName + "/diagnostics", GET, true, googleAccountToken, "", callback).execute();
    }

    @Override
    public void listNamespaces(Callback callback, String googleAccountToken) {
        new AuthTask("namespaces", GET, true, googleAccountToken, "", callback).execute();
    }

    private class AuthTask extends AsyncTask<Void, Void, Void> {

        public static final String AUTHORIZATION = "Authorization";
        public static final String BEARER = "Bearer ";
        private final String urlPart;
        private final int method;
        private final boolean authorizationRequired;
        private final String googleAccountToken;
        private final String json;
        private final Callback callback;

        AuthTask(String urlPart, int method, boolean authorizationRequired, String googleAccountToken, String json, Callback callback) {
            this.urlPart = urlPart;
            this.method = method;
            this.authorizationRequired = authorizationRequired;
            this.googleAccountToken = googleAccountToken;
            this.json = json;
            this.callback = callback;
        }

        @Override
        protected Void doInBackground(Void... params) {

            Log.d(TAG, "doInBackground()");

            Request.Builder requestBuilder = new Request.Builder();
            if (authorizationRequired) {
                requestBuilder.header(AUTHORIZATION, BEARER + googleAccountToken).url(ENDPOINT + urlPart);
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

            Log.d(TAG, "Issuing HTTP Request('" + request.urlString() + "') with body : '" + json + "' and headers '" + request.headers() + "'.");

            httpClient.newCall(request).enqueue(new HttpCallback(callback));
            return null;
        }
    }
}
