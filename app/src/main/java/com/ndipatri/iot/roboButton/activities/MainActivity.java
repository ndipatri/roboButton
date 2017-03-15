package com.ndipatri.iot.roboButton.activities;

import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.support.v4.app.FragmentManager;
import android.support.v4.app.FragmentStatePagerAdapter;
import android.support.v4.view.ViewPager;
import android.view.View;
import android.widget.TextView;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.fragments.ButtonFragment;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import io.reactivex.disposables.Disposable;
import io.realm.Realm;
import io.realm.RealmResults;

public class MainActivity extends RoboBaseActivity {

    @Inject
    BeaconDao beaconDao;

    @Inject
    ButtonDao buttonDao;

    private Realm realm;

    private RealmResults<EddystoneBeacon> allBeacons;

    private RealmResults<Button> relevantButtons;

    private static RoboLogger Log = new RoboLogger(MainActivity.class);

    @InjectView(R.id.buttonViewPager)
    ViewPager buttonViewPager;

    @InjectView(R.id.scanningTextView)
    TextView scanningTextView;

    @InjectView(R.id.indeterminateProgressBar)
    View indeterminateProgressBar;

    Disposable proximalContextChangedDisposable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Log.d("onCreate()");

        setContentView(R.layout.activity_main);

        Views.inject(this);

        ((RBApplication) getApplicationContext()).getGraph().inject(this);
    }

    @Override
    public void onResume() {
        super.onResume();

        realm = Realm.getDefaultInstance();

        proximalContextChangedDisposable = registerForProximalContextChanged();
    }

    @Override
    protected void onResumeFragments() {
        super.onResumeFragments();

        allBeacons = beaconDao.getAllBeacons(realm);
        allBeacons.addChangeListener(element -> {
            Log.d("Change detected in beacons...");
            renderViews();
        });

        updateRelevantButtonsBasedOnProximityState();
        renderViews();
    }

    @Override
    public void onPause() {
        super.onPause();

        Log.d("onPause()");

        relevantButtons.removeAllChangeListeners();
        allBeacons.removeAllChangeListeners();
        realm.close();

        if (null != proximalContextChangedDisposable) {
            proximalContextChangedDisposable.dispose();
        }
    }

    protected Disposable registerForProximalContextChanged() {
        return RBApplication.getInstance().getProximalContextEnabled().asObservable().subscribe(proximalContextEnabled -> {
            Log.d("ProximalContextEnabled change detected ...");

            updateRelevantButtonsBasedOnProximityState();
            renderViews();
        });
    }

    protected void updateRelevantButtonsBasedOnProximityState() {

        if (null != relevantButtons) {
            relevantButtons.removeAllChangeListeners();
        }

        if (isProximalContextEnabled()) {
            relevantButtons = buttonDao.getAllNearbyButtons(realm);
        } else {
            // we care about all buttons
            relevantButtons = buttonDao.getAllConnectedButtons(realm);
        }
        relevantButtons.addChangeListener(element -> renderViews());

        buttonViewPager.setAdapter(new ButtonFragmentPagerAdapter(relevantButtons, getSupportFragmentManager()));
        buttonViewPager.addOnPageChangeListener(new ViewPager.OnPageChangeListener() {
            @Override
            public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {
                Log.d("onPageScrolled");
            }

            @Override
            public void onPageSelected(int position) {
                Log.d("onPageSelected");
            }

            @Override
            public void onPageScrollStateChanged(int state) {
                Log.d("onPageScrollStateChanged");
            }
        });
    }

    protected void renderViews() {

        Log.d("renderViews");

        // Collect current state...
        Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeacon(realm);
        boolean beaconNearby = closestBeaconOptional.isPresent();

        boolean onlineButtonsExist = !relevantButtons.isEmpty();

        // Upper part of screen
        if (onlineButtonsExist) {
            indeterminateProgressBar.setVisibility(View.GONE);
            scanningTextView.setVisibility(View.GONE);

            buttonViewPager.setVisibility(View.VISIBLE);
        } else {
            Log.d("No relevant buttons ...");
            buttonViewPager.setVisibility(View.GONE);

            indeterminateProgressBar.setVisibility(View.VISIBLE);
            scanningTextView.setVisibility(View.VISIBLE);

            int scanningTextResId = R.string.please_wait;
            if (isProximalContextEnabled()) {
                scanningTextResId = R.string.scanning_for_beacons;

                if (beaconNearby) {
                    scanningTextResId = R.string.scanning_for_robobuttons;
                }
            } else {
                scanningTextResId = R.string.scanning_for_robobuttons;
            }

            scanningTextView.setText(scanningTextResId);
        }
    }

    private static class ButtonFragmentPagerAdapter extends FragmentStatePagerAdapter {

        private RealmResults<Button> relevantButtons;

        public ButtonFragmentPagerAdapter(final RealmResults<Button> relevantButtons, final FragmentManager manager) {
            super(manager);

            this.relevantButtons = relevantButtons;
            relevantButtons.addChangeListener(element -> {
                notifyDataSetChanged();
            });
        }

        @Override
        public Fragment getItem(int position) {
            return ButtonFragment.newInstance(relevantButtons.get(position).getId());
        }

        @Override
        public int getCount() {
            return relevantButtons.size();
        }
    }
}

