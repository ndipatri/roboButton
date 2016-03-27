package com.ndipatri.iot.roboButton.activities;

import android.graphics.drawable.Drawable;
import android.test.suitebuilder.annotation.LargeTest;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.dagger.InjectableActivityInstrumentationTest;
import com.ndipatri.iot.roboButton.dagger.TestObjectGraph;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.ButtonUpdatedEvent;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.TestUtils;

import javax.inject.Inject;

import static android.support.test.espresso.Espresso.onView;
import static android.support.test.espresso.assertion.ViewAssertions.matches;
import static android.support.test.espresso.matcher.ViewMatchers.isDisplayed;
import static android.support.test.espresso.matcher.ViewMatchers.withId;
import static android.support.test.espresso.matcher.ViewMatchers.withText;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@LargeTest
public class MainActivityIntegrationTest extends InjectableActivityInstrumentationTest<MainActivity> {

    @Inject
    protected BluetoothProvider bluetoothProvider;

    @Inject protected BusProvider bus;

    @Inject protected ButtonDao buttonDao;

    public MainActivityIntegrationTest() {
        super(MainActivity.class);
    }

    @Override
    protected void setUp() throws Exception {
        super.setUp();

        ((TestObjectGraph) targetApplication.getGraph()).inject(this);

        when(bluetoothProvider.isBluetoothEnabled()).thenReturn(true);
        when(bluetoothProvider.isBluetoothSupported()).thenReturn(true);
    }

    public void testActivityTitle() {
        getActivity();

        onView(withText("RoboButton")).check(matches(isDisplayed()));
    }

    public void testButtonFound_Disconnected() throws InterruptedException {

        getActivity();

        Button mockButton = mock(Button.class);
        when(mockButton.getState()).thenReturn(ButtonState.OFF);
        when(buttonDao.getButton("aa:bb:cc:dd:ee")).thenReturn(Optional.of(mockButton));

        bus.post(new ButtonUpdatedEvent("aa:bb:cc:dd:ee"));

        // Just to make the test look pretty for demonstration purposes
        Thread.sleep(2000);

        onView(withId(R.id.buttonFragmentFrameLayout)).check(matches(isDisplayed()));

        Drawable disconnectedDrawable = getActivity().getResources().getDrawable(R.drawable.red_button);
        onView(withId(R.id.buttonImageView)).check(matches(TestUtils.isBitmapTheSame(disconnectedDrawable)));
    }
}
