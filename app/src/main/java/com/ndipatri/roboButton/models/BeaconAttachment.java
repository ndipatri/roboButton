package com.ndipatri.roboButton.models;

import org.apache.commons.io.output.ByteArrayOutputStream;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.HashMap;
import java.util.Map;

// NDJ TODO - Need to set limits on text size and number of buttons to keep within 1000byte payload limit
public class BeaconAttachment {

    private String beaconDescription;
    private Map<String, String> buttonDescriptionMap = new HashMap<>();

    public String getBeaconDescription() {
        return beaconDescription;
    }

    public void setBeaconDescription(String beaconDescription) {
        this.beaconDescription = beaconDescription;
    }

    public Map<String, String> getButtonDescriptionMap() {
        return buttonDescriptionMap;
    }

    public void setButtonDescriptionMap(Map<String, String> buttonDescriptionMap) {
        this.buttonDescriptionMap = buttonDescriptionMap;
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
}
