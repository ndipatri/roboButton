package com.ndipatri.iot.roboButton.providers.eddystone.google.models;

import java.util.List;

public class GetForObservedRequest {

    public List<Observation> observations;
    public List<String> namespacedTypes;

    public static class Observation {

        public Observation(AdvertisedId advertisedId)  {
            this.advertisedId = advertisedId;
        }

        public AdvertisedId advertisedId;
    }

}
