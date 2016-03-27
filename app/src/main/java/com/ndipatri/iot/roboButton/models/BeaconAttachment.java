package com.ndipatri.iot.roboButton.models;

import org.apache.commons.io.output.ByteArrayOutputStream;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

// NDJ TODO - Need to set limits on text size and number of buttons to keep within 1000byte payload limit

/**
 * This contains data that will be associated with this Beacon in the Google Cloud.
 */
public class BeaconAttachment implements Serializable {

    // This indicates teh 'version' of this class.
    private static final long serialVersionUID = 1L;

    private String beaconDescription;
    private Map<String, String> buttonDescriptionMap = new HashMap<>();

    public String getBeaconDescription() {
        return beaconDescription;
    }

    public void setBeaconDescription(String beaconDescription) {
        this.beaconDescription = beaconDescription;
    }

    public String getButtonDescription(final String macAddress) {
        return buttonDescriptionMap.get(macAddress)    ;
    }

    public void setButtonDescription(final String macAddress, final String buttonDescription) {
        buttonDescriptionMap.put(macAddress, buttonDescription);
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
                ", buttonDescriptionMap=" + buttonDescriptionMap +
                '}';
    }
}
