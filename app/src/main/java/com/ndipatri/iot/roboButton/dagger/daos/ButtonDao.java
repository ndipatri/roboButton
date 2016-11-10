package com.ndipatri.iot.roboButton.dagger.daos;

import android.app.VoiceInteractor;
import android.graphics.Path;

import com.google.common.base.Optional;
import com.google.common.base.Predicate;
import com.google.common.collect.Collections2;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.Beacon;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Local cache of data retrieved via network calls..
 */
public class ButtonDao {

    private static RoboLogger Log = new RoboLogger(ButtonDao.class);

    private Map<String, Button> allKnownButtons = new HashMap<>();

    public void replaceButtons(final List<Button> foundButtons) {

        Map<String, Button> newMap = new HashMap<>();

        for (Button foundButton : foundButtons) {
            Log.d(String.format("Adding button %s.", foundButton.getId()));
            newMap.put(foundButton.getId(), foundButton);
        }

        allKnownButtons = ImmutableMap.copyOf(newMap);
    }

    public void replaceButton(final Button updatedButton) {

        Log.d(String.format("Updating button %s.", updatedButton.getId()));

        Map<String, Button> newMap = new HashMap<>(allKnownButtons);

        if (newMap.containsKey(updatedButton.getId())) {
            newMap.put(updatedButton.getId(), updatedButton);
        }

        allKnownButtons = ImmutableMap.copyOf(newMap);
    }

    public Optional<Button> getButton(String buttonId) {

        Button existingButton = allKnownButtons.get(buttonId);

        if (null == existingButton) {
            return Optional.absent();
        }

        return Optional.of(new Button(allKnownButtons.get(buttonId)));
    }

    public ImmutableList<Button> getAllConnectedButtons() {
        return getAllConnectedButtonsForBeacon(null);
    }

    /**
     * @param nearyBeacon If null, all connected buttons are returned.
     */
    private final Predicate<Button> CONNECTED_BUTTON_PREDICATE = button -> button.getState() != ButtonState.offline;
    public ImmutableList<Button> getAllConnectedButtonsForBeacon(EddystoneBeacon nearbyBeacon) {

        Collection<Button> connectedButtons = Collections2.filter(allKnownButtons.values(), CONNECTED_BUTTON_PREDICATE);

        Beacon apiBeacon = null;
        if (null != nearbyBeacon) {
            apiBeacon = new Beacon(nearbyBeacon);
        }

        ImmutableList.Builder<Button> builder = ImmutableList.builder();
        for (Button button : connectedButtons) {

            String associatedBeaconId = button.getAssociatedBeaconId();

            if (null == apiBeacon || (null != associatedBeaconId && associatedBeaconId.equals(apiBeacon.getBeaconName()))) {
                Button buttonCopy = new Button(button);
                builder.add(buttonCopy);
            }
        }

        return builder.build();
    }
}
