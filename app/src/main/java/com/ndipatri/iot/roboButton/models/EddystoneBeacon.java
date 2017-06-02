package com.ndipatri.iot.roboButton.models;


import android.content.Context;

import com.google.common.base.Optional;
import com.google.common.primitives.Bytes;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import org.apache.commons.codec.DecoderException;
import org.apache.commons.codec.binary.Hex;

import io.realm.RealmObject;
import io.realm.annotations.PrimaryKey;

public class EddystoneBeacon extends RealmObject {

    private static RoboLogger Log = new RoboLogger(EddystoneBeacon.class);

    public static final int BEACON_MAX_RANGE_DEFAULT = 5;

    @PrimaryKey
    private String hardwareAddress;

    private String namespaceHex;
    private String instanceHex;
    private Short batteryVoltage = null;
    private Integer temperature = null;
    private Integer currentDistance = null;
    private boolean inRange = false;
    private String placeId;

    // indicates that the 'inRange' values has been updated.  Meant as a flag
    // for processes watching for this state change.
    private boolean rangeStateChanged = false;

    private String description;
    private Integer distanceThreshold = BEACON_MAX_RANGE_DEFAULT;

    public EddystoneBeacon() {}

    public EddystoneBeacon(final String hardwareAddress,
                           final String namespaceHex,
                           final String instanceHex,
                           final Context context) {
        this.hardwareAddress = hardwareAddress;
        this.namespaceHex = namespaceHex;
        this.instanceHex = instanceHex;
        this.description = context.getString(R.string.a_new_beacon);
    }

    public byte[] getAdvertiseId() {

        byte[] namespaceBytes = new byte[0];
        try {
            namespaceBytes = Hex.decodeHex(getNamespaceHex().toCharArray());
        } catch (DecoderException e) {
            e.printStackTrace();
        }
        byte[] instanceBytes = new byte[0];
        try {
            instanceBytes = Hex.decodeHex(getInstanceHex().toCharArray());
        } catch (DecoderException e) {
            e.printStackTrace();
        }

        return Bytes.concat(namespaceBytes, instanceBytes);
    }

    public String getHardwareAddress() {
        return hardwareAddress;
    }

    public String getNamespaceHex() {
        return namespaceHex;
    }

    public void setNamespaceHex(String namespaceHex) {
        this.namespaceHex = namespaceHex;
    }

    public String getInstanceHex() {
        return instanceHex;
    }

    public void setInstanceHex(String instanceHex) {
        this.instanceHex = instanceHex;
    }

    public Optional<Short> getBatteryVoltage() {
        return Optional.fromNullable(batteryVoltage);
    }

    public void setBatteryVoltage(short batteryVoltage) {
        this.batteryVoltage = batteryVoltage;
    }

    public Optional<Integer> getTemperatureInFahrenheit() {
        return Optional.fromNullable(temperature);
    }

    public void setTemperature(int temperature) {
        this.temperature = temperature;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getDistanceThreshold() {
        return distanceThreshold;
    }

    public void setDistanceThreshold(Integer distanceThreshold) {
        this.distanceThreshold = distanceThreshold;
    }

    public Integer getCurrentDistance() {
        return currentDistance;
    }

    public void setCurrentDistance(Integer currentDistance) {
        this.currentDistance = currentDistance;

        int distanceThreshold = getDistanceThreshold();

        boolean oldInRange = this.inRange;
        this.inRange = currentDistance <= distanceThreshold;
        this.rangeStateChanged = oldInRange != this.inRange;

        if (this.rangeStateChanged) {
            Log.d("rangeStateChanged for Beacon (" + this + ").");
        }
    }

    public boolean isInRange() {
        return this.inRange;
    }

    public boolean isRangeStateChanged() {
        return rangeStateChanged;
    }

    public void setRangeStateChanged(boolean rangeStateChanged) {
        this.rangeStateChanged = rangeStateChanged;
    }

    public String getPlaceId() {
        return placeId;
    }

    public void setPlaceId(String placeId) {
        this.placeId = placeId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        EddystoneBeacon that = (EddystoneBeacon) o;

        return hardwareAddress.equals(that.hardwareAddress);
    }

    @Override
    public int hashCode() {
        return hardwareAddress.hashCode();
    }

    @Override
    public String toString() {
        return "EddystoneBeacon{" +
                "hardwareAddress='" + hardwareAddress + '\'' +
                ", namespaceHex='" + namespaceHex + '\'' +
                ", instanceHex='" + instanceHex + '\'' +
                ", batteryVoltage=" + batteryVoltage +
                ", temperature=" + temperature +
                ", description='" + description + '\'' +
                ", currentDistance=" + currentDistance +
                ", inRange=" + inRange +
                ", placeId=" + placeId +
                ", distanceThreshold ='" + distanceThreshold + '\'' +
                '}';
    }
}
