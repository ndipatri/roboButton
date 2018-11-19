package com.ndipatri.iot.roboButton.activities

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentStatePagerAdapter
import androidx.viewpager.widget.ViewPager
import android.view.Menu
import android.view.MenuItem
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.fragments.BeaconStatusFragment
import com.ndipatri.iot.roboButton.fragments.ButtonsFragment
import com.ndipatri.iot.roboButton.fragments.GeoMapFragment
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.realm.Realm
import io.realm.RealmResults
import kotlinx.android.synthetic.main.activity_main.*

class MainActivity : RoboBaseActivity() {

    internal var currentSelectedPage = 0

    private var realm = Realm.getDefaultInstance()

    // These are live results that will dynamically change
    // based on proximity
    private lateinit var nearbyBeacons: RealmResults<EddystoneBeacon>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Log.d("onCreate()")

        setContentView(R.layout.activity_main)

        setupToolbar()

        tabLayout.setupWithViewPager(buttonViewPager)

        // Set behavior of Navigation drawer
        navigationView.setNavigationItemSelectedListener { selectedMenuItem ->
            // Set item in checked state
            selectedMenuItem.isChecked = true

            // TODO: handle navigation

            // Closing drawer on item click
            drawerLayout.closeDrawers()
            true
        }

        nearbyBeacons = EddystoneBeacon.getNearbyBeacons(realm)
    }

    private fun setupToolbar() {
        setSupportActionBar(toolbar)
    }

    override fun successfullyFulfilledRequirements() {
        super.successfullyFulfilledRequirements()

        nearbyBeacons.addChangeListener { _ ->
            Log.d("Nearby beacons updated ...")

            updateFragmentVisibility()
        }

        renderViews()
    }

    public override fun onPause() {
        super.onPause()

        Log.d("onPause()")

        nearbyBeacons.removeAllChangeListeners()
    }

    override fun onDestroy() {
        super.onDestroy()

        realm.close()
    }

    private fun renderViews() {

        buttonViewPager.adapter = ButtonsFragmentPagerAdapter(supportFragmentManager)
        buttonViewPager.addOnPageChangeListener(object : androidx.viewpager.widget.ViewPager.OnPageChangeListener {
            override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {}

            override fun onPageSelected(position: Int) {
                Log.d("onPageSelected ('$position)'")

                this@MainActivity.currentSelectedPage = position
                updateFragmentVisibility()
            }

            override fun onPageScrollStateChanged(state: Int) {
                Log.d("onPageScrollStateChanged")
            }
        })

        updateFragmentVisibility()
    }

    private fun updateFragmentVisibility() {

        when (currentSelectedPage) {

            // Nearby Buttons
            0 -> {
                showBeaconStatusFragment(nearbyBeacons.isNotEmpty())
                showGeoMapFragment(nearbyBeacons.isEmpty())
            }

            // All Buttons - no fragments are shown
            1 -> {
                showBeaconStatusFragment(false)
                showGeoMapFragment(false)
            }
        }
    }

    private fun showGeoMapFragment(visible: Boolean) {
        Log.d((if (visible) "Showing" else "Removing") + " GeoMapFragment ...")

        val fragment = supportFragmentManager.findFragmentByTag("geoMapFragment")
        supportFragmentManager
            .beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
            .apply {
                if (visible) {
                    add(com.ndipatri.iot.roboButton.R.id.geoMapFrameLayout,
                        GeoMapFragment(),
                        "geoMapFragment")
                } else {
                    takeIf { fragment != null }?.remove(fragment)
                }
            }
            .commitNow()
    }

    private fun showBeaconStatusFragment(visible: Boolean) {
        Log.d((if (visible) "Showing" else "Removing") + " BeaconStatusFragment ...")

        val fragment = supportFragmentManager.findFragmentByTag("beaconStatusFragment")

        supportFragmentManager
            .beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
            .apply {
                if (visible) {
                    add(com.ndipatri.iot.roboButton.R.id.beaconStatusFrameLayout,
                        BeaconStatusFragment(),
                        "beaconStatusFragment")
                } else {
                    takeIf { fragment != null }?.remove(fragment)
                }
            }
            .commitNow()
    }

    private class ButtonsFragmentPagerAdapter(manager: androidx.fragment.app.FragmentManager) : androidx.fragment.app.FragmentStatePagerAdapter(manager) {

        private val fragments = arrayOf<androidx.fragment.app.Fragment>(ButtonsFragment.newInstance(ButtonsFragment.MODE.NEARBY), ButtonsFragment.newInstance(ButtonsFragment.MODE.ALL))

        private val titles = arrayOf("Nearby Buttons", "All Buttons")

        override fun getItem(position: Int): androidx.fragment.app.Fragment {
            return fragments[position]
        }

        override fun getCount(): Int {
            return fragments.size
        }

        override fun getPageTitle(position: Int): CharSequence {
            return titles[position]
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        // Inflate the menu; this adds items to the action bar if it is present.
        menuInflater.inflate(R.menu.menu_main_activity, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {

        val toggleAutoControlMenuItem = menu.findItem(R.id.toggle_auto_control)
        val autoControlStringResource = if (isAutoModeEnabled) R.string.disable_auto_control else R.string.enable_auto_control
        toggleAutoControlMenuItem.setTitle(autoControlStringResource)

        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        // Handle action bar item clicks here. The action bar will
        // automatically handle clicks on the Home/Up button, so long
        // as you specify a parent activity in AndroidManifest.xml.
        when (item.itemId) {
            R.id.view_nearby_beacons -> {

                startActivity(Intent(this, ViewNearbyBeaconsActivity::class.java))

                return true
            }

            R.id.toggle_auto_control -> {

                RBApplication.instance.isAutoModeEnabled = !isAutoModeEnabled

                return true
            }

            else -> return super.onOptionsItemSelected(item)
        }
    }

    companion object {
        private val Log = RoboLogger(MainActivity::class.java)
    }
}

