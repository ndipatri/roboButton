package com.ndipatri.iot.roboButton.events;

import com.ndipatri.iot.roboButton.models.EddystoneBeacon;

public class BeaconFoundEvent {

    public EddystoneBeacon eddystoneBeacon;

    public BeaconFoundEvent(final EddystoneBeacon eddystoneBeacon) {
        this.eddystoneBeacon = eddystoneBeacon;
    }

    public EddystoneBeacon getEddystoneBeacon() {
        return eddystoneBeacon;
    }

    // The particular associated device for this BeaconFoundEvent isn't important for
    // identity or comparison
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        BeaconFoundEvent that = (BeaconFoundEvent) o;

        if (eddystoneBeacon != null ? !eddystoneBeacon.equals(that.eddystoneBeacon) : that.eddystoneBeacon != null) return false;

        return true;
    }

    @Override
    public int hashCode() {
        return eddystoneBeacon != null ? eddystoneBeacon.hashCode() : 0;
    }
}
