package com.ndipatri.roboButton.models;


import android.support.annotation.NonNull;

import com.google.android.apps.common.testing.deps.guava.io.BaseEncoding;
import com.google.android.apps.common.testing.deps.guava.primitives.Bytes;
import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;
import com.ndipatri.roboButton.utils.ByteUtils;

import java.math.BigInteger;

@DatabaseTable(tableName = "beacons")
public class EddystoneBeacon implements Comparable {

    public static final String HARDWARE_ADDRESS_COLUMN_NAME = "hardware_address";
    @DatabaseField(id = true, columnName = HARDWARE_ADDRESS_COLUMN_NAME)
    private String hardwareAddress;

    public static final String NAMESPACE_COLUMN_NAME = "namespace_hex";
    @DatabaseField(columnName = NAMESPACE_COLUMN_NAME)
    private String namespaceHex;

    public static final String INSTANCE_COLUMN_NAME = "instance_hex";
    @DatabaseField(columnName = INSTANCE_COLUMN_NAME)
    private String instanceHex;

    public static final String VOLTAGE_COLUMN_NAME = "voltage";
    @DatabaseField(columnName = VOLTAGE_COLUMN_NAME)
    private Short batteryVoltage = null;

    public static final String TEMP_COLUMN_NAME = "temperature";
    @DatabaseField(columnName = TEMP_COLUMN_NAME)
    private Float temperature = null;

    public static final String RSSI_COLUMN_NAME = "rssi";
    @DatabaseField(columnName = RSSI_COLUMN_NAME)
    private Integer rssi = null;

    public static final String TX_POWER_COLUMN_NAME = "tx_power";
    @DatabaseField(columnName = TX_POWER_COLUMN_NAME)
    private Integer txPower = null;

    @SuppressWarnings("unused")
    public EddystoneBeacon() {}

    public EddystoneBeacon(final String hardwareAddress, final String namespaceHex, final String instanceHex) {
        this.hardwareAddress = hardwareAddress;
        this.namespaceHex = namespaceHex;
        this.instanceHex = instanceHex;
    }

    protected String generateRegionName(final String hardwareAddress, final String namespace, final String instance) {
        return "EddystoneBeacon('" + hardwareAddress + ":" + namespace + ":" + instance + "')";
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

        byte[] namespaceBytes = ByteUtils.hexStringToByteArray(getNamespaceHex());
        byte[] instanceBytes = ByteUtils.hexStringToByteArray(getInstanceHex());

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
        return generateRegionName(hardwareAddress, namespaceHex, instanceHex);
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
                ", namespace='" + namespaceHex + '\'' +
                ", instance='" + instanceHex + '\'' +
                ", name='" + getName() + '\'' +
                ", batteryVoltage=" + batteryVoltage +
                ", temperature=" + temperature +
                ", rssi=" + rssi +
                ", txPower=" + txPower +
                '}';
    }
}
