package com.ndipatri.iot.roboButton.models;


public class RoboButtonAttachment {

    private String description;
    private int distanceThreshold;
    private String placeId;

    public RoboButtonAttachment() {
        this.description = "a new beacon";
        this.distanceThreshold = 5;
        this.placeId = null;
    }

    public RoboButtonAttachment(String[] attachment) {
        this.description = attachment[0];
        this.distanceThreshold = Integer.parseInt(attachment[1]);
        this.placeId = attachment[2];
    }

    public RoboButtonAttachment(EddystoneBeacon eddystoneBeacon) {
        this.description = eddystoneBeacon.getDescription();
        this.distanceThreshold = eddystoneBeacon.getDistanceThreshold();
        this.placeId = eddystoneBeacon.getPlaceId();
    }

    public String[] getAttachment() {
        return new String[] {description, String.valueOf(distanceThreshold), placeId};
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public int getDistanceThreshold() {
        return distanceThreshold;
    }

    public void setDistanceThreshold(int distanceThreshold) {
        this.distanceThreshold = distanceThreshold;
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

        RoboButtonAttachment that = (RoboButtonAttachment) o;

        if (distanceThreshold != that.distanceThreshold) return false;
        if (description != null ? !description.equals(that.description) : that.description != null)
            return false;
        return placeId != null ? placeId.equals(that.placeId) : that.placeId == null;

    }

    @Override
    public int hashCode() {
        int result = description != null ? description.hashCode() : 0;
        result = 31 * result + distanceThreshold;
        result = 31 * result + (placeId != null ? placeId.hashCode() : 0);
        return result;
    }

    @Override
    public String toString() {
        return "RoboButtonAttachment{" +
                "description='" + description + '\'' +
                ", distanceThreshold=" + distanceThreshold +
                ", placeId='" + placeId + '\'' +
                '}';
    }
}
