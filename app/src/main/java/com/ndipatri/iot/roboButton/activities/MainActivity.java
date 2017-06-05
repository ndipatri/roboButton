package com.ndipatri.iot.roboButton.activities;

import android.content.Intent;
import android.os.Bundle;
import android.support.design.widget.NavigationView;
import android.support.design.widget.TabLayout;
import android.support.v4.app.Fragment;
import android.support.v4.app.FragmentManager;
import android.support.v4.app.FragmentStatePagerAdapter;
import android.support.v4.app.FragmentTransaction;
import android.support.v4.view.ViewPager;
import android.support.v4.widget.DrawerLayout;
import android.support.v7.widget.Toolbar;
import android.view.Menu;
import android.view.MenuItem;

import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.fragments.BeaconDetailsDialogFragment;
import com.ndipatri.iot.roboButton.fragments.BeaconStatusFragment;
import com.ndipatri.iot.roboButton.fragments.ButtonsFragment;
import com.ndipatri.iot.roboButton.fragments.GeoMapFragment;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import io.realm.Realm;
import io.realm.RealmResults;

public class MainActivity extends RoboBaseActivity {

    private static RoboLogger Log = new RoboLogger(MainActivity.class);

    @Inject
    BeaconDao beaconDao;

    @InjectView(R.id.buttonViewPager)
    ViewPager buttonViewPager;

    int currentSelectedPage = 0;

    @InjectView(R.id.tabs)
    TabLayout tabs;

    private DrawerLayout mDrawerLayout;

    private Realm realm;
    private RealmResults<EddystoneBeacon> nearbyBeacons;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Log.d("onCreate()");

        setContentView(R.layout.activity_main);

        Views.inject(this);

        ((RBApplication) getApplicationContext()).getGraph().inject(this);

        setupToolbar();

        mDrawerLayout = (DrawerLayout) findViewById(R.id.drawer);

        tabs.setupWithViewPager(buttonViewPager);

        NavigationView navigationView = (NavigationView) findViewById(R.id.nav_view);
        // Set behavior of Navigation drawer
        navigationView.setNavigationItemSelectedListener(
                selectedMenuItem -> {
                    // Set item in checked state
                    selectedMenuItem.setChecked(true);

                    // TODO: handle navigation

                    // Closing drawer on item click
                    mDrawerLayout.closeDrawers();
                    return true;
                });
    }

    protected void setupToolbar() {
        Toolbar myToolbar = (Toolbar) findViewById(R.id.toolbar);
        setSupportActionBar(myToolbar);
    }

    @Override
    protected void finishUserPermissionCheck() {
        super.finishUserPermissionCheck();

        realm = Realm.getDefaultInstance();
        nearbyBeacons = beaconDao.getNearbyBeacons(realm);

        nearbyBeacons.addChangeListener(element -> {
            Log.d("Nearby beacons updated ...");
            updateFragmentVisibility();
        });

        renderViews();
    }

    @Override
    public void onPause() {
        super.onPause();

        Log.d("onPause()");

        if (null != nearbyBeacons) {
            nearbyBeacons.removeAllChangeListeners();
        }
        if (null != realm) {
            realm.close();
        }
    }

    protected void renderViews() {

        buttonViewPager.setAdapter(new ButtonsFragmentPagerAdapter(getSupportFragmentManager()));
        buttonViewPager.addOnPageChangeListener(new ViewPager.OnPageChangeListener() {
            @Override
            public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {}

            @Override
            public void onPageSelected(int position) {
                Log.d("onPageSelected ('" + position + ")'");

                MainActivity.this.currentSelectedPage = position;
                updateFragmentVisibility();
            }

            @Override
            public void onPageScrollStateChanged(int state) {
                Log.d("onPageScrollStateChanged");
            }
        });

        updateFragmentVisibility();
    }

    private void updateFragmentVisibility() {

        switch (currentSelectedPage) {

            case 0:  // 'Nearby Buttons
                if (nearbyBeacons.isEmpty()) {
                    showGeoMapFragment();
                    hideBeaconStatusFragment();
                } else {
                    hideGeoMapFragment();
                    showBeaconStatusFragment();
                }
                break;
            case 1:  // 'All Buttons
                hideGeoMapFragment();
                hideBeaconStatusFragment();
                break;
        }

        if ((currentSelectedPage == 1) || nearbyBeacons.isEmpty()) {
            hideBeaconStatusFragment();
        } else {
            hideGeoMapFragment();
            showBeaconStatusFragment();
        }
    }

    protected void hideGeoMapFragment() {
        Fragment fragment = getSupportFragmentManager().findFragmentByTag("geoMapFragment");
        if (null != fragment) {
            Log.d("Removing GeoMapFragment ...");
            getSupportFragmentManager().beginTransaction()
                    .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
                    .remove(fragment)
                    .commitNow();
        }
    }

    protected void showGeoMapFragment() {
        Fragment fragment = getSupportFragmentManager().findFragmentByTag("geoMapFragment");
        if (null == fragment) {
            Log.d("Showing GeoMapFragment ...");
            getSupportFragmentManager().beginTransaction()
                    .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
                    .add(R.id.geoMapFrameLayout, new GeoMapFragment(), "geoMapFragment")
                    .commitNow();
        }
    }

    protected void hideBeaconStatusFragment() {
        Fragment fragment = getSupportFragmentManager().findFragmentByTag("beaconStatusFragment");
        if (null != fragment) {
            Log.d("Removing BeaconStatusFragment ...");
            getSupportFragmentManager().beginTransaction()
                    .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
                    .remove(fragment)
                    .commitNow();
        }
    }

    protected void showBeaconStatusFragment() {
        Fragment fragment = getSupportFragmentManager().findFragmentByTag("beaconStatusFragment");
        if (null == fragment) {
            Log.d("Showing BeaconStatusFragment ...");
            getSupportFragmentManager().beginTransaction()
                    .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
                    .add(R.id.beaconStatusFrameLayout, new BeaconStatusFragment(), "beaconStatusFragment")
                    .commitNow();
        }
    }

    private static class ButtonsFragmentPagerAdapter extends FragmentStatePagerAdapter {

        private Fragment[] fragments = new Fragment[] {
                ButtonsFragment.newInstance(ButtonsFragment.MODE.NEARBY),
                ButtonsFragment.newInstance(ButtonsFragment.MODE.ALL)
        };

        private String[] titles = new String[] {"Nearby Buttons", "All Buttons"};

        public ButtonsFragmentPagerAdapter(final FragmentManager manager) {
            super(manager);
        }

        @Override
        public Fragment getItem(int position) {
            return fragments[position];
        }

        @Override
        public int getCount() {
            return fragments.length;
        }

        @Override
        public CharSequence getPageTitle(int position) {
            return titles[position];
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // Inflate the menu; this adds items to the action bar if it is present.
        getMenuInflater().inflate(R.menu.menu_main_activity, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {

        MenuItem toggleAutoControlMenuItem = menu.findItem(R.id.toggle_auto_control);
        int autoControlStringResource = isAutoModeEnabled() ? R.string.disable_auto_control : R.string.enable_auto_control;
        toggleAutoControlMenuItem.setTitle(autoControlStringResource);

        MenuItem toggleProximalContextMenuItem = menu.findItem(R.id.toggle_proximal_context);
        int proximalContexStringResource = isProximalContextEnabled() ? R.string.disable_proximal_context : R.string.enable_proximal_context;
        toggleProximalContextMenuItem.setTitle(proximalContexStringResource);

        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        // Handle action bar item clicks here. The action bar will
        // automatically handle clicks on the Home/Up button, so long
        // as you specify a parent activity in AndroidManifest.xml.
        switch (item.getItemId()) {
            case R.id.view_nearby_beacons:

                startActivity(new Intent(this, ViewNearbyBeaconsActivity.class));

                return true;

            case R.id.toggle_auto_control:

                RBApplication.getInstance().setAutoModeEnabled(!isAutoModeEnabled());

                return true;

            case R.id.toggle_proximal_context:

                RBApplication.getInstance().setProximalContextEnabled(!isProximalContextEnabled());

                return true;

            default:
                return super.onOptionsItemSelected(item);
        }

        //mDrawerLayout.openDrawer(GravityCompat.START);
    }
}

