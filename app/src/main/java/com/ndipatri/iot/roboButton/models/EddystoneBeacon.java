package com.ndipatri.iot.roboButton.models;


import android.content.Context;
import android.support.annotation.NonNull;

import com.google.common.base.Optional;
import com.google.common.primitives.Bytes;
import com.ndipatri.iot.roboButton.R;

import org.apache.commons.codec.DecoderException;
import org.apache.commons.codec.binary.*;

public class EddystoneBeacon implements Comparable {

    public static final int DEFAULT_DISTANCE_THRESHOLD = 20;
    public static final int OUT_OF_RANGE = -999;

    private String hardwareAddress;
    private String namespaceHex;
    private String instanceHex;
    private Optional<Short> batteryVoltage = Optional.absent();
    private Optional<Float> temperature = Optional.absent();
    private Integer currentDistance = null;
    private String description;
    private Integer distanceThreshold = DEFAULT_DISTANCE_THRESHOLD;

    public EddystoneBeacon(EddystoneBeacon beacon) {
        this.hardwareAddress = beacon.hardwareAddress;
        this.namespaceHex = beacon.namespaceHex;
        this.instanceHex = beacon.instanceHex;
        this.description = beacon.description;
        this.currentDistance = beacon.currentDistance;
    }

    public EddystoneBeacon(final String hardwareAddress,
                           final String namespaceHex,
                           final String instanceHex,
                           final Context context) {
        this.hardwareAddress = hardwareAddress;
        this.namespaceHex = namespaceHex;
        this.instanceHex = instanceHex;
        this.description = context.getString(R.string.a_new_beacon);
    }

    @Override
    public int compareTo(@NonNull Object that) {

        final int CLOSER = -1;
        final int EQUAL = 0;
        final int FARTHER = 1;

        // We don't compare the same beacon
        if (this.equals(that)) return EQUAL;

        EddystoneBeacon thatBeacon = (EddystoneBeacon)that;

        if (this.currentDistance != null && thatBeacon.currentDistance != null)  {
            // The higher the currentDistance, the higher in the list it should appear
            return (this.currentDistance < thatBeacon.currentDistance ? CLOSER : FARTHER);
        }

        return 0;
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

    public String getInstanceHex() {
        return instanceHex;
    }

    public Optional<Short> getBatteryVoltage() {
        return batteryVoltage;
    }

    public void setBatteryVoltage(short batteryVoltage) {
        this.batteryVoltage = Optional.of(batteryVoltage);
    }

    public Optional<Integer> getTemperatureInFahrenheit() {
        if (temperature.isPresent()) {
            return Optional.of(Math.round(temperature.get() * 1.8f + 32));
        } else {
            return Optional.absent();
        }
    }

    public void setTemperature(float temperature) {
        this.temperature = Optional.of(temperature);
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
    }

    public boolean isInRange() {
        return getCurrentDistance() != OUT_OF_RANGE;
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
                ", distanceThreshold ='" + distanceThreshold + '\'' +
                '}';
    }
}
