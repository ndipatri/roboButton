package com.ndipatri.iot.roboButton.models;

import org.apache.commons.io.output.ByteArrayOutputStream;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.Set;
import java.util.TreeSet;

// NDJ TODO - Need to set limits on text size and number of buttons to keep within 1000byte payload limit

/**
 * This contains data that will be associated with this Beacon in the Google Cloud.
 */
public class BeaconAttachment implements Serializable {

    // This indicates the 'version' of this class.
    private static final long serialVersionUID = 9L;

    private int beaconRange;
    private String beaconDescription;
    private String placeId;

    public int getBeaconRange() {
        return beaconRange;
    }

    public void setBeaconRange(int beaconRange) {
        this.beaconRange = beaconRange;
    }

    public String getBeaconDescription() {
        return beaconDescription;
    }

    public void setBeaconDescription(String beaconDescription) {
        this.beaconDescription = beaconDescription;
    }

    public String getPlaceId() {
        return placeId;
    }

    public void setPlaceId(String placeId) {
        this.placeId = placeId;
    }

    public byte[] convertToBytes() throws IOException {
            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ObjectOutputStream objectOut = new ObjectOutputStream(byteArrayOutputStream);
            objectOut.writeObject(this);

            return byteArrayOutputStream.toByteArray();
    }

    public static BeaconAttachment renderFromBytes(final byte[] serializedAttachmentBytes) throws IOException, ClassNotFoundException {
        ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(serializedAttachmentBytes);
        ObjectInputStream objectIn = new ObjectInputStream(byteArrayInputStream);

        return (BeaconAttachment) objectIn.readObject();
    }

    @Override
    public String toString() {
        return "BeaconAttachment{" +
                "beaconDescription='" + beaconDescription + '\'' +
                ", beaconRange =" + beaconRange +
                ", placeId =" + placeId +
                '}';
    }
}
