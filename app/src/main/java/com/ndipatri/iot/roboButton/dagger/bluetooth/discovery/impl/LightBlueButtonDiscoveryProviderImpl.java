package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl;

import android.content.Context;
import android.os.Handler;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.bluetooth.communication.impl.LightBlueButtonCommunicatorImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.ButtonDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.punchthrough.bean.sdk.Bean;
import com.punchthrough.bean.sdk.BeanDiscoveryListener;
import com.punchthrough.bean.sdk.BeanManager;

public class LightBlueButtonDiscoveryProviderImpl extends ButtonDiscoveryProvider {

    private static RoboLogger Log = new RoboLogger(LightBlueButtonDiscoveryProviderImpl.class);

    String discoverableButtonPatternString;

    ButtonDao buttonDao;

    public LightBlueButtonDiscoveryProviderImpl(Context context, ButtonDao buttondao) {
        super(context);

        this.buttonDao = buttondao;

        RBApplication.getInstance().getGraph().inject(this);

        discoverableButtonPatternString = context.getString(R.string.button_discovery_pattern);
    }

    public synchronized void _startButtonDiscovery() {

        Log.d("Beginning LightBlue Button Discovery Process...");

        // This will discover for 30 seconds and then call 'onDiscoveryComplete()'
        getBeanManager().startDiscovery(new BeanDiscoveryListener() {
            @Override
            public void onBeanDiscovered(Bean discoveredBean, int receivedRSSI) {
                Log.d("onButtonDiscovered():");
                Optional<Button> persistedButtonOptional = buttonDao.getButton(discoveredBean.getDevice().getAddress());
                if (persistedButtonOptional.isPresent()) {

                    Button persistedButton = persistedButtonOptional.get();

                    if (!ButtonState.OFFLINE.equals(persistedButton.getState())) {
                        Log.d("Already communicating (or try to, anyway) with this button '" + persistedButton + "'");
                        return;
                    }
                }

                new LightBlueButtonCommunicatorImpl(context, discoveredBean);
            }

            @Override
            public void onDiscoveryComplete() {
                Log.d("onButtonDiscoveryComplete():");

                stopButtonDiscovery();

                boolean isProximalContextEnabled = RBApplication.getInstance().getProximalContextEnabled();
                if (!isProximalContextEnabled) {
                    new Handler().postDelayed(new Runnable() {
                        @Override
                        public void run() {

                            // If beacon scanning isn't being done, we should restart button
                            // scanning after a small rest...

                            startButtonDiscovery();
                        }
                    }, 5000);
                }
            }
        });
    }

    @Override
    public synchronized void _stopButtonDiscovery() {
        Log.d("Stopping Button Discovery...");

        getBeanManager().cancelDiscovery();
    }

    protected BeanManager getBeanManager() {
        return BeanManager.getInstance();
    }
}
