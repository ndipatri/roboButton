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

package com.ndipatri.iot.roboButton.providers.eddystone.google;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.providers.eddystone.google.models.AttachmentInfo;
import com.ndipatri.iot.roboButton.providers.eddystone.google.models.BatchDeleteResponse;
import com.ndipatri.iot.roboButton.providers.eddystone.google.models.Beacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.models.GetForObservedRequest;
import com.ndipatri.iot.roboButton.providers.eddystone.google.models.GetForObservedResponse;
import com.ndipatri.iot.roboButton.providers.eddystone.google.models.ListNamespacesResponse;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.security.cert.CertificateException;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import okhttp3.OkHttpClient;
import retrofit2.Call;
import retrofit2.GsonConverterFactory;
import retrofit2.Retrofit;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Url;

public class ProximityBeaconProvider {

    private static RoboLogger Log = new RoboLogger(ProximityBeaconProvider.class);

    private static final String ENDPOINT = "https://proximitybeacon.googleapis.com/v1beta1/";

    // not this is the 'browser key' from the Google Dev Console, NOT
    // the 'android key'.. many bothan spies died obtaining this
    // information.
    String API_KEY = "AIzaSyBRQezTd3GBi-az6US93nE_DfQj6kUkmvc";

    private final GoogleProximityApiService service;

    public ProximityBeaconProvider() {

        Retrofit retrofit = null;
        try {
            Retrofit.Builder builder  = new Retrofit.Builder()
                    .baseUrl(ENDPOINT)
                    .addConverterFactory(GsonConverterFactory.create());

            if (RBApplication.isFlavorTypeWithSSLProxy()) {
                builder.client(getTrustAllSSLConnectionsClient());
            } else {
                builder.client(new OkHttpClient());
            }

            retrofit = builder.build();
        } catch (Exception e) {
            Log.e("Exception while constructing Retrofit.", e);
        }

        service = retrofit.create(GoogleProximityApiService.class) ;
    }

    protected OkHttpClient getTrustAllSSLConnectionsClient() throws Exception {

        final SSLContext sslContext = SSLContext.getInstance("SSL");
        sslContext.init(null, getTrustAllCertsTrustManager(), new java.security.SecureRandom());

        // Create an ssl socket factory with our all-trusting manager
        final SSLSocketFactory sslSocketFactory = sslContext.getSocketFactory();

        OkHttpClient.Builder authClientBuilder = new OkHttpClient.Builder();
        authClientBuilder.sslSocketFactory(sslSocketFactory);

        return authClientBuilder.build();
    }

    // Create a trust manager that does not validate certificate chains
    protected static TrustManager[] getTrustAllCertsTrustManager() {
        return new TrustManager[]{
                new X509TrustManager() {
                    @Override
                    public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType) throws CertificateException {
                        // this must never throw the CertificateException
                    }

                    @Override
                    public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType) throws CertificateException {
                        // this must never throw the CertificateException
                    }

                    @Override
                    public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                        return new java.security.cert.X509Certificate[]{};
                    }
                }
        };
    }

    public void getForObserved(retrofit2.Callback<GetForObservedResponse> callback, GetForObservedRequest getForObservedRequest) {

        // Currently, a ':' in the URL is confusing for the Retrofit library (it rejects the URL completely)
        String url = ENDPOINT + "beaconinfo:getforobserved?key=" + API_KEY;
        Call<GetForObservedResponse> call = service.getForObserved(url, getForObservedRequest);
        call.enqueue(callback);
    }

    public void listNamespaces(retrofit2.Callback<ListNamespacesResponse> callback, String googleAccountToken) {
        Call<ListNamespacesResponse> call = service.listNamespaces("Bearer " + googleAccountToken);
        call.enqueue(callback);
    }

    public void registerBeacon(retrofit2.Callback<Beacon> callback, Beacon beacon, String googleAccountToken) {

        // Currently, a ':' in the URL is confusing for the Retrofit library (it rejects the URL completely)
        String url = ENDPOINT + "beacons:register";
        Call<Beacon> call = service.registerBeacon(url, beacon, "Bearer " + googleAccountToken);
        call.enqueue(callback);
    }

    public void activateBeacon(retrofit2.Callback<Void> callback, String beaconName, String googleAccountToken) {

        // Currently, a ':' in the URL is confusing for the Retrofit library (it rejects the URL completely)
        String url = ENDPOINT + "beacons/" + beaconName + ":activate";

        Call<Void> call = service.activateBeacon(url, "Bearer " + googleAccountToken);
        call.enqueue(callback);
    }

    public void getBeacon(retrofit2.Callback<Beacon> callback, String beaconName, String googleAccountToken) {
        Call<Beacon> call = service.getBeacon(beaconName, "Bearer " + googleAccountToken);
        call.enqueue(callback);
    }

    public void batchDeleteAttachments(retrofit2.Callback<BatchDeleteResponse> callback, String beaconName, String googleAccountToken) {
        // Currently, a ':' in the URL is confusing for the Retrofit library (it rejects the URL completely)
        String url = ENDPOINT + "beacons/" + beaconName + "/attachments:batchDelete";
        Call<BatchDeleteResponse> call = service.batchDeleteAttachments(url, "Bearer " + googleAccountToken);
        call.enqueue(callback);
    }

    public void createAttachment(retrofit2.Callback<AttachmentInfo> callback,
                                 AttachmentInfo attachment,
                                 String beaconName,
                                 String googleAccountToken) {

        Call<AttachmentInfo> call = service.createAttachment(attachment, beaconName, "Bearer " + googleAccountToken);
        call.enqueue(callback);
    }

    private interface GoogleProximityApiService {

        @POST
        Call<GetForObservedResponse> getForObserved(@Url String url, @Body GetForObservedRequest getForObservedRequest);

        @GET("namespaces")
        Call<ListNamespacesResponse> listNamespaces(@Header("Authorization") String authorization);

        @POST
        Call<Beacon> registerBeacon(@Url String url, @Body Beacon beacon, @Header("Authorization") String authorization);

        @POST
        Call<Void> activateBeacon(@Url String url, @Header("Authorization") String authorization);

        @GET("beacons/{beaconName}")
        Call<Beacon> getBeacon(@Path("beaconName") String beaconName, @Header("Authorization") String authorization);

        @POST
        Call<BatchDeleteResponse> batchDeleteAttachments(@Url String url, @Header("Authorization") String authorization);

        @POST("beacons/{beaconName}/attachments")
        Call<AttachmentInfo> createAttachment(@Body AttachmentInfo attachment,
                                              @Path("beaconName") String beaconName,
                                              @Header("Authorization") String authorization);
    }
}
