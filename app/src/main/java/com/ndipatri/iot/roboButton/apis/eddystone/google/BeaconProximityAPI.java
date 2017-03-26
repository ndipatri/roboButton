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

package com.ndipatri.iot.roboButton.apis.eddystone.google;

import com.jakewharton.retrofit2.adapter.rxjava2.RxJava2CallAdapterFactory;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.AttachmentInfo;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.BatchDeleteResponse;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.Beacon;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.GetForObservedRequest;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.GetForObservedResponse;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.ListNamespacesResponse;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import org.kaazing.gateway.client.impl.http.HttpRequestLoggingHandler;

import java.security.cert.CertificateException;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import io.reactivex.Observable;
import io.reactivex.schedulers.Schedulers;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Url;

public class BeaconProximityAPI {

    private static RoboLogger Log = new RoboLogger(BeaconProximityAPI.class);

    private static final String ENDPOINT = "https://proximitybeacon.googleapis.com/v1beta1/";

    // not this is the 'browser key' from the Google Dev Console, NOT
    // the 'android key'.. many bothan spies died obtaining this
    // information.
    String API_KEY = "AIzaSyBRQezTd3GBi-az6US93nE_DfQj6kUkmvc";

    private final GoogleProximityApiInterface service;

    public BeaconProximityAPI() {

        Retrofit retrofit = null;
        try {
            Retrofit.Builder builder  = new Retrofit.Builder()
                    .baseUrl(ENDPOINT)
                    .addCallAdapterFactory(RxJava2CallAdapterFactory.createWithScheduler(Schedulers.io()))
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

        service = retrofit.create(GoogleProximityApiInterface.class) ;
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

    public Observable<GetForObservedResponse> getForObserved(GetForObservedRequest getForObservedRequest) {

        // Currently, a ':' in the URL is confusing for the Retrofit library (it rejects the URL completely)
        String url = ENDPOINT + "beaconinfo:getforobserved?key=" + API_KEY;

        return service.getForObserved(url, getForObservedRequest);
    }

    public Observable<ListNamespacesResponse> listNamespaces(String googleAccountToken) {
        return service.listNamespaces("Bearer " + googleAccountToken);
    }

    public Observable<Beacon> registerBeacon(Beacon beacon, String googleAccountToken) {

        // Currently, a ':' in the URL is confusing for the Retrofit library (it rejects the URL completely)
        String url = ENDPOINT + "beacons:register";

        return service.registerBeacon(url, beacon, "Bearer " + googleAccountToken);
    }

    public Observable<Void> activateBeacon(String beaconName, String googleAccountToken) {

        // Currently, a ':' in the URL is confusing for the Retrofit library (it rejects the URL completely)
        String url = ENDPOINT + "beacons/" + beaconName + ":activate";

        return service.activateBeacon(url, "Bearer " + googleAccountToken);
    }

    public Observable<Beacon> getBeacon(String beaconName, String googleAccountToken) {
        return service.getBeacon(beaconName, "Bearer " + googleAccountToken);
    }

    public Observable<BatchDeleteResponse> batchDeleteAttachments(String beaconName, String googleAccountToken) {
        // Currently, a ':' in the URL is confusing for the Retrofit library (it rejects the URL completely)
        String url = ENDPOINT + "beacons/" + beaconName + "/attachments:batchDelete";

        return service.batchDeleteAttachments(url, "Bearer " + googleAccountToken);
    }

    public Observable<AttachmentInfo> createAttachment(AttachmentInfo attachment,
                                                       String beaconName,
                                                       String googleAccountToken) {

        return service.createAttachment(attachment, beaconName, "Bearer " + googleAccountToken);
    }

    private interface GoogleProximityApiInterface {

        @POST
        Observable<GetForObservedResponse> getForObserved(@Url String url, @Body GetForObservedRequest getForObservedRequest);

        @GET("namespaces")
        Observable<ListNamespacesResponse> listNamespaces(@Header("Authorization") String authorization);

        @POST
        Observable<Beacon> registerBeacon(@Url String url, @Body Beacon beacon, @Header("Authorization") String authorization);

        @POST
        Observable<Void> activateBeacon(@Url String url, @Header("Authorization") String authorization);

        @GET("beacons/{beaconName}")
        Observable<Beacon> getBeacon(@Path("beaconName") String beaconName, @Header("Authorization") String authorization);

        @POST
        Observable<BatchDeleteResponse> batchDeleteAttachments(@Url String url, @Header("Authorization") String authorization);

        @POST("beacons/{beaconName}/attachments")
        Observable<AttachmentInfo> createAttachment(@Body AttachmentInfo attachment,
                                              @Path("beaconName") String beaconName,
                                              @Header("Authorization") String authorization);
    }
}
