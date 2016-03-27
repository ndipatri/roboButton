package com.ndipatri.iot.roboButton.events;

import com.ndipatri.iot.roboButton.models.EddystoneBeacon;

/**
 * Created by ndipatri on 1/1/14.
 */
public class BeaconLostEvent {

    public EddystoneBeacon eddystoneBeacon;

    public BeaconLostEvent(final EddystoneBeacon eddystoneBeacon) {
        this.eddystoneBeacon = eddystoneBeacon;
    }

    public EddystoneBeacon getEddystoneBeacon() {
        return eddystoneBeacon;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        BeaconLostEvent that = (BeaconLostEvent) o;

        if (eddystoneBeacon != null ? !eddystoneBeacon.equals(that.eddystoneBeacon) : that.eddystoneBeacon != null) return false;

        return true;
    }

    @Override
    public int hashCode() {
        return eddystoneBeacon != null ? eddystoneBeacon.hashCode() : 0;
    }
}
