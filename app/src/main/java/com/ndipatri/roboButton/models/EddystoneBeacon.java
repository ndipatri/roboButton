package com.ndipatri.roboButton.models;


import com.google.android.apps.common.testing.deps.guava.base.Optional;

/**
 * Created by ndipatri on 5/28/14.
 */
public class EddystoneBeacon implements Comparable {

    private String hardwareAddress;
    private String namespace;
    private String instance;
    private String name;
    private Optional<Short> batteryVoltage = Optional.absent();
    private Optional<Float> temperature = Optional.absent();
    private Optional<Integer> rssi = Optional.absent();
    private Optional<Integer> txPower = Optional.absent();

    public EddystoneBeacon() {}

    public EddystoneBeacon(final String hardwareAddress, final String namespace, final String instance) {
        this.hardwareAddress = hardwareAddress;
        this.namespace = namespace;
        this.instance = instance;

        this.name = generateRegionName(hardwareAddress, namespace, instance);
    }

    protected String generateRegionName(final String hardwareAddress, final String namespace, final String instance) {
        return "EddystoneBeacon('" + hardwareAddress + ":" + namespace + ":" + instance + "')";
    }

    @Override
    public int compareTo(Object another) {

        EddystoneBeacon otherBeacon = (EddystoneBeacon)another;

        if (this.rssi.isPresent() && otherBeacon.rssi.isPresent())  {
            // The higher the RSSI, the lower in the list it should appear
            return (this.rssi.get() > otherBeacon.rssi.get() ? -1 : 1);
        }

        return 0;
    }

    public String getHardwareAddress() {
        return hardwareAddress;
    }

    public void setHardwareAddress(String hardwareAddress) {
        this.hardwareAddress = hardwareAddress;
    }

    public String getNamespace() {
        return namespace;
    }

    public void setNamespace(String namespace) {
        this.namespace = namespace;
    }

    public String getInstance() {
        return instance;
    }

    public void setInstance(String instance) {
        this.instance = instance;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Optional<Short> getBatteryVoltage() {
        return batteryVoltage;
    }

    public void setBatteryVoltage(short batteryVoltage) {
        this.batteryVoltage = Optional.of(batteryVoltage);
    }

    public Optional<Float> getTemperature() {
        return temperature;
    }

    public void setTemperature(float temperature) {
        this.temperature = Optional.of(temperature);
    }

    public Optional<Integer> getRssi() {
        return rssi;
    }

    public void setRssi(int rssi) {
        this.rssi = Optional.of(rssi);
    }

    public Optional<Integer> getTxPower() {
        return txPower;
    }

    public void setTxPower(int txPower) {
        this.txPower = Optional.of(txPower);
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
                ", namespace='" + namespace + '\'' +
                ", instance='" + instance + '\'' +
                ", name='" + name + '\'' +
                ", batteryVoltage=" + batteryVoltage +
                ", temperature=" + temperature +
                ", rssi=" + rssi +
                ", txPower=" + txPower +
                '}';
    }
}
