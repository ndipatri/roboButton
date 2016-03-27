package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.stubs;

public class StubUtils {

    private static String[] octets = new String[] {"aa", "bb", "cc", "dd"};
    public static String getRandomMacAddress() {

        StringBuilder buttonIdBuf = new StringBuilder();

        for (int i=0; i < octets.length; i++) {
            int index = (int)(Math.random()*octets.length);

            buttonIdBuf.append(octets[index]);

            if (i < octets.length-1) {
                buttonIdBuf.append(":");
            }
        }
        return buttonIdBuf.toString();
    }
}
