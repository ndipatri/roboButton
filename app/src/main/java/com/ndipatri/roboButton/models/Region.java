package com.ndipatri.roboButton.models;


/**
 * Created by ndipatri on 5/28/14.
 */
public class Region implements Comparable {

    private String namespace;
    private String instance;
    private String name;

    public Region() {}

    public Region(final String namespace, final String instance) {
        this.namespace = namespace;
        this.instance = instance;

        this.name = generateRegionName(namespace, instance);
    }

    protected String generateRegionName(final String namespace, final String instance) {
        return "Region('" + namespace + ":" + instance + "')";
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

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        Region region = (Region) o;

        if (namespace != null ? !namespace.equals(region.namespace) : region.namespace != null)
            return false;
        if (instance != null ? !instance.equals(region.instance) : region.instance != null)
            return false;
        return !(name != null ? !name.equals(region.name) : region.name != null);

    }

    @Override
    public int hashCode() {
        int result = namespace != null ? namespace.hashCode() : 0;
        result = 31 * result + (instance != null ? instance.hashCode() : 0);
        result = 31 * result + (name != null ? name.hashCode() : 0);
        return result;
    }

    @Override
    public int compareTo(Object another) {
        return 0;
    }
}
