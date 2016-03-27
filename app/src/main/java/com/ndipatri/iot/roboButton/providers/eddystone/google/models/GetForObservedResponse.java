package com.ndipatri.iot.roboButton.providers.eddystone.google.models;

import java.util.List;

public class GetForObservedResponse {

    public List<BeaconInfo> beacons;

    public static class BeaconInfo {
        public List<AttachmentInfo> attachments;
    }
}
