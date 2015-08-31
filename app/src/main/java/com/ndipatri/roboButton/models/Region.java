package com.ndipatri.roboButton.models;


import com.google.android.apps.common.testing.deps.guava.base.Optional;

/**
 * Created by ndipatri on 5/28/14.
 */
public class Region implements Comparable {

    private String hardwareAddress;
    private String namespace;
    private String instance;
    private String name;
    private short batteryVoltage;
    private Optional<Float> temperature;
    private Optional<Integer> rssi;
    private Optional<Integer> txPower;

    public Region() {
    }

    public Region(final String hardwareAddress, final String namespace, final String instance) {
        this.hardwareAddress = hardwareAddress;
        this.namespace = namespace;
        this.instance = instance;

        this.name = generateRegionName(hardwareAddress, namespace, instance);
    }

    protected String generateRegionName(final String hardwareAddress, final String namespace, final String instance) {
        return "Region('" + hardwareAddress + ":" + namespace + ":" + instance + "')";
    }


    @Override
    public int compareTo(Object another) {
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

    public short getBatteryVoltage() {
        return batteryVoltage;
    }

    public void setBatteryVoltage(short batteryVoltage) {
        this.batteryVoltage = batteryVoltage;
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

        Region region = (Region) o;

        if (hardwareAddress != null ? !hardwareAddress.equals(region.hardwareAddress) : region.hardwareAddress != null)
            return false;
        if (namespace != null ? !namespace.equals(region.namespace) : region.namespace != null)
            return false;
        return !(instance != null ? !instance.equals(region.instance) : region.instance != null);

    }

    @Override
    public int hashCode() {
        int result = hardwareAddress != null ? hardwareAddress.hashCode() : 0;
        result = 31 * result + (namespace != null ? namespace.hashCode() : 0);
        result = 31 * result + (instance != null ? instance.hashCode() : 0);
        return result;
    }

    @Override
    public String toString() {
        return "Region{" +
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
