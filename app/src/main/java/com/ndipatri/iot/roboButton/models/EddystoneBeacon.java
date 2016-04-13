package com.ndipatri.iot.roboButton.models;


import android.support.annotation.NonNull;

import com.google.common.base.Optional;
import com.google.common.primitives.Bytes;

import org.apache.commons.codec.DecoderException;
import org.apache.commons.codec.binary.*;

public class EddystoneBeacon implements Comparable {

    private String hardwareAddress;
    private String namespaceHex;
    private String instanceHex;
    private Short batteryVoltage = null;
    private Float temperature = null;
    private Integer rssi = 0;
    private Integer txPower = null;
    private String description;
    private Integer range;

    public EddystoneBeacon(final String hardwareAddress, final String namespaceHex, final String instanceHex) {
        this.hardwareAddress = hardwareAddress;
        this.namespaceHex = namespaceHex;
        this.instanceHex = instanceHex;
    }

    @Override
    public int compareTo(@NonNull Object another) {

        EddystoneBeacon otherBeacon = (EddystoneBeacon)another;

        if (this.rssi != null && otherBeacon.rssi != null)  {
            // The higher the RSSI, the lower in the list it should appear
            return (this.rssi > otherBeacon.rssi ? -1 : 1);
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

    public String getName() {
        if (getDescription().isPresent()) {
            return getDescription().get();
        } else {
            return "EddystoneBeacon('" + namespaceHex + ":" + instanceHex + "')";
        }
    }

    public Short getBatteryVoltage() {
        return batteryVoltage;
    }

    public void setBatteryVoltage(short batteryVoltage) {
        this.batteryVoltage = batteryVoltage;
    }

    public Float getTemperature() {
        return temperature;
    }

    public void setTemperature(float temperature) {
        this.temperature = temperature;
    }

    public Integer getRssi() {
        return rssi;
    }

    public void setRssi(int rssi) {
        this.rssi = rssi;
    }

    public Integer getTxPower() {
        return txPower;
    }

    public void setTxPower(int txPower) {
        this.txPower = txPower;
    }

    public Optional<String> getDescription() {
        return Optional.fromNullable(description);
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Optional<Integer> getRange() {
        return Optional.fromNullable(range);
    }

    public void setRange(Integer range) {
        this.range = range;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        EddystoneBeacon eddystoneBeacon = (EddystoneBeacon) o;

        return !(hardwareAddress != null ? !hardwareAddress.equals(eddystoneBeacon.hardwareAddress) : eddystoneBeacon.hardwareAddress != null);

    }

    @Override
    public int hashCode() {
        return hardwareAddress != null ? hardwareAddress.hashCode() : 0;
    }

    @Override
    public String toString() {
        return "EddystoneBeacon{" +
                "hardwareAddress='" + hardwareAddress + '\'' +
                ", namespaceHex='" + namespaceHex + '\'' +
                ", instanceHex='" + instanceHex + '\'' +
                ", batteryVoltage=" + batteryVoltage +
                ", temperature=" + temperature +
                ", rssi=" + rssi +
                ", txPower=" + txPower +
                ", description='" + description + '\'' +
                ", range ='" + range + '\'' +
                '}';
    }
}
