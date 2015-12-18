package com.ndipatri.roboButton.providers.eddystone.google.models;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

public class BeaconAttachment implements Serializable {
    String name;
    Map<String, String> buttonAddressToNameMap = new HashMap();
}
