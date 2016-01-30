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

import com.ndipatri.roboButton.providers.eddystone.google.models.AttachmentInfo;
import com.ndipatri.roboButton.providers.eddystone.google.models.BatchDeleteResponse;
import com.ndipatri.roboButton.providers.eddystone.google.models.Beacon;
import com.ndipatri.roboButton.providers.eddystone.google.models.GetForObservedRequest;
import com.ndipatri.roboButton.providers.eddystone.google.models.GetForObservedResponse;
import com.ndipatri.roboButton.providers.eddystone.google.models.ListNamespacesResponse;

public interface ProximityBeaconProvider {
    void getForObserved(retrofit2.Callback<GetForObservedResponse> callback, GetForObservedRequest getForObservedRequest);

    void listNamespaces(retrofit2.Callback<ListNamespacesResponse> callback, String googleAccountToken);

    void registerBeacon(retrofit2.Callback<Beacon> callback, Beacon beacon, String googleAccountToken);

    void activateBeacon(retrofit2.Callback<Void> callback, String beaconName, String googleAccountToken);

    void getBeacon(retrofit2.Callback<Beacon> callback, String beaconName, String googleAccountToken);

    void batchDeleteAttachments(retrofit2.Callback<BatchDeleteResponse> callback, String beaconName, String googleAccountToken);

    void createAttachment(retrofit2.Callback<AttachmentInfo> callback, AttachmentInfo attachment, String beaconName, String googleAccountToken);
}


