package com.ndipatri.iot.googleproximity.models;


import com.google.common.primitives.Bytes;

import org.apache.commons.codec.DecoderException;
import org.apache.commons.codec.binary.Hex;

public class EddystoneBeacon {

    public static final int BEACON_MAX_RANGE_DEFAULT = 5;
    public static final String BEACON_NAME_DEFAULT = "a new beacon";

    private String hardwareAddress;
    private String namespaceHex;
    private String instanceHex;
    private Short batteryVoltage = null;
    private Integer temperature = null;
    private Integer currentDistance = null;
    private boolean inRange = false;
    private String placeId;
    private String description;
    private Integer distanceThreshold = BEACON_MAX_RANGE_DEFAULT;

    public String getHardwareAddress() {
        return hardwareAddress;
    }

    public void setHardwareAddress(String hardwareAddress) {
        this.hardwareAddress = hardwareAddress;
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

    public Short getBatteryVoltage() {
        return batteryVoltage;
    }

    public void setBatteryVoltage(Short batteryVoltage) {
        this.batteryVoltage = batteryVoltage;
    }

    public Integer getTemperature() {
        return temperature;
    }

    public void setTemperature(Integer temperature) {
        this.temperature = temperature;
    }

    public Integer getCurrentDistance() {
        return currentDistance;
    }

    public void setCurrentDistance(Integer currentDistance) {
        this.currentDistance = currentDistance;
    }

    public boolean isInRange() {
        return inRange;
    }

    public void setInRange(boolean inRange) {
        this.inRange = inRange;
    }

    public String getPlaceId() {
        return placeId;
    }

    public void setPlaceId(String placeId) {
        this.placeId = placeId;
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
