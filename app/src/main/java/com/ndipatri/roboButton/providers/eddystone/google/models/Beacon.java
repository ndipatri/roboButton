package com.ndipatri.roboButton.providers.eddystone.google.models;

import com.google.android.apps.common.testing.deps.guava.io.BaseEncoding;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.utils.ByteUtils;

public class Beacon {

    // These constants are in the Proximity Service Status enum:
    public static final String STATUS_NOT_FOUND = "NOT_FOUND";
    public static final String STATUS_UNREGISTERED = "UNREGISTERED";
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_DECOMMISSIONED = "DECOMMISSIONED";
    public static final String STATUS_INACTIVE = "INACTIVE";

    public AdvertisedId advertisedId;

    public String status;
    public String placeId;

    public int rssi;

    public Beacon(EddystoneBeacon eddystoneBeacon) {
        this("EDDYSTONE", eddystoneBeacon.getAdvertiseId(), Beacon.STATUS_ACTIVE, eddystoneBeacon.getRssi());
    }

    public Beacon(String type, byte[] rawId, String status, int rssi) {

        this.advertisedId = new AdvertisedId(type, rawId);
        this.status = status;
        this.placeId = null;
        this.rssi = rssi;
    }

    /**
     * The beaconName is formatted as "beacons/%d!%s" where %d is an integer representing the
     * beacon ID type. For Eddystone this is 3. The %s is the base16 (hex) ASCII for the ID bytes.
     */
    public String getBeaconName() {

        byte[] rawId = BaseEncoding.base64().decode(advertisedId.id);
        String hexEncodedId = ByteUtils.convertBytesToHex(rawId);

        return String.format("beacons/3!%s", hexEncodedId);
    }

}
