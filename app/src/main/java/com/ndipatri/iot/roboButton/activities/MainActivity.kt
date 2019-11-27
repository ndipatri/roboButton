package com.ndipatri.iot.roboButton.activities

import android.content.res.Resources
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.navigation.findNavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.onNavDestinationSelected
import androidx.navigation.ui.setupActionBarWithNavController
import androidx.navigation.ui.setupWithNavController
import com.google.android.material.navigation.NavigationView
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.realm.Realm
import io.realm.RealmResults
import kotlinx.android.synthetic.main.activity_main.*

class MainActivity : RoboBaseActivity() {

    private var realm = Realm.getDefaultInstance()

    // These are live results that will dynamically change
    // based on proximity
    private lateinit var nearbyBeacons: RealmResults<EddystoneBeacon>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Log.d("onCreate()")

        nearbyBeacons = EddystoneBeacon.getNearbyBeacons(realm)
    }

    override fun onPause() {
        super.onPause()

        Log.d("onPause()")

        nearbyBeacons.removeAllChangeListeners()
    }

    override fun onDestroy() {
        super.onDestroy()

        realm.close()
    }

    override fun successfullyFulfilledRequirements() {
        super.successfullyFulfilledRequirements()

        nearbyBeacons.addChangeListener { _ ->
            Log.d("Nearby beacons updated ...")

            //updateFragmentVisibility()
        }

        // The NavFragment that is instantiated within the layout will try
        // to instantiate all fragments, one of which (GeoFragment) requires
        // certain runtime permissions.. so we can't inflate until we
        // acquire those premissions...
        setContentView(R.layout.activity_main)
        setupNavigation()
    }

    private fun setupNavigation() {
        // The toolbar is placed at the top of the layout
        // and contains AppBar functionality and Settings
        // menu.
        setSupportActionBar(toolbar)

        var navController = (navHostFragment as NavHostFragment).navController

        // We provide the list of 'root' destinations so
        // the AppBar can show either the 'up' arrow or
        // the hamburger menu which slides out the drawNavView
        setupActionBarWithNavController(
                navController,
                AppBarConfiguration(setOf(R.id.geoMapDestination), drawerLayout))

        // This wires up the drawNavView to overall Navigation
        drawerNavView.setupWithNavController(navController)

        navController.addOnDestinationChangedListener { _, destination, _ ->
            val dest: String = try {
                resources.getResourceName(destination.id)
            } catch (e: Resources.NotFoundException) {
                Integer.toString(destination.id)
            }

            Toast.makeText(this@MainActivity, "Navigated to $dest",
                    Toast.LENGTH_SHORT).show()
            android.util.Log.d("NavigationActivity", "Navigated to $dest")
        }
    }

    // Handle when the 'up' button is pressed.
    override fun onSupportNavigateUp(): Boolean {
        return findNavController(R.id.navHostFragment).navigateUp()
    }


    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return item.onNavDestinationSelected((navHostFragment as NavHostFragment).navController)
    }



























//    private fun renderViews() {
//
//        buttonViewPager.adapter = ButtonsFragmentPagerAdapter(supportFragmentManager)
//        buttonViewPager.addOnPageChangeListener(object : ViewPager.OnPageChangeListener {
//            override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {}
//
//            override fun onPageSelected(position: Int) {
//                Log.d("onPageSelected ('$position)'")
//
//                this@MainActivity2.currentSelectedPage = position
//                updateFragmentVisibility()
//            }
//
//            override fun onPageScrollStateChanged(state: Int) {
//                Log.d("onPageScrollStateChanged")
//            }
//        })
//
//        updateFragmentVisibility()
//    }
//
//    private fun updateFragmentVisibility() {
//
//        when (currentSelectedPage) {
//
//            // Nearby Buttons
//            0 -> {
//                showBeaconStatusFragment(nearbyBeacons.isNotEmpty())
//                showGeoMapFragment(nearbyBeacons.isEmpty())
//            }
//
//            // All Buttons - no fragments are shown
//            1 -> {
//                showBeaconStatusFragment(false)
//                showGeoMapFragment(false)
//            }
//        }
//    }
//
//    private fun showGeoMapFragment(visible: Boolean) {
//        Log.d((if (visible) "Showing" else "Removing") + " GeoMapFragment ...")
//
//        val fragment = supportFragmentManager.findFragmentByTag("geoMapFragment")
//        supportFragmentManager
//            .beginTransaction()
//            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
//            .apply {
//                if (visible) {
//                    add(com.ndipatri.iot.roboButton.R.id.geoMapFrameLayout,
//                        GeoMapFragment(),
//                        "geoMapFragment")
//                } else {
//                    takeIf { fragment != null }?.remove(fragment!!)
//                }
//            }
//            .commitNow()
//    }
//
//    private fun showBeaconStatusFragment(visible: Boolean) {
//        Log.d((if (visible) "Showing" else "Removing") + " BeaconStatusFragment ...")
//
//        val fragment = supportFragmentManager.findFragmentByTag("beaconStatusFragment")
//
//        supportFragmentManager
//            .beginTransaction()
//            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
//            .apply {
//                if (visible) {
//                    add(com.ndipatri.iot.roboButton.R.id.beaconStatusFrameLayout,
//                        BeaconStatusFragment(),
//                        "beaconStatusFragment")
//                } else {
//                    takeIf { fragment != null }?.remove(fragment!!)
//                }
//            }
//            .commitNow()
//    }
//
//    private class ButtonsFragmentPagerAdapter(manager: FragmentManager) : FragmentStatePagerAdapter(manager) {
//
//        private val fragments = arrayOf<Fragment>(ButtonsFragment.newInstance(ButtonsFragment.MODE.NEARBY), ButtonsFragment.newInstance(ButtonsFragment.MODE.ALL))
//
//        private val titles = arrayOf("Nearby Buttons", "All Buttons")
//
//        override fun getItem(position: Int): Fragment {
//            return fragments[position]
//        }
//
//        override fun getCount(): Int {
//            return fragments.size
//        }
//
//        override fun getPageTitle(position: Int): CharSequence {
//            return titles[position]
//        }
//    }
//
//    override fun onCreateOptionsMenu(menu: Menu): Boolean {
//        // Inflate the menu; this adds items to the action bar if it is present.
//        menuInflater.inflate(R.menu.menu_main_activity, menu)
//        return true
//    }
//
//    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
//
//        val toggleAutoControlMenuItem = menu.findItem(R.id.toggle_auto_control)
//        val autoControlStringResource = if (isAutoModeEnabled) R.string.disable_auto_control else R.string.enable_auto_control
//        toggleAutoControlMenuItem.setTitle(autoControlStringResource)
//
//        return true
//    }
//
//    override fun onOptionsItemSelected(item: MenuItem): Boolean {
//        // Handle action bar item clicks here. The action bar will
//        // automatically handle clicks on the Home/Up button, so long
//        // as you specify a parent activity in AndroidManifest.xml.
//        when (item.itemId) {
//            R.id.view_nearby_beacons -> {
//
//                startActivity(Intent(this, ViewNearbyBeaconsActivity::class.java))
//
//                return true
//            }
//
//            R.id.toggle_auto_control -> {
//
//                RBApplication.instance.isAutoModeEnabled = !isAutoModeEnabled
//
//                return true
//            }
//
//            else -> return super.onOptionsItemSelected(item)
//        }
//    }

    companion object {
        private val Log = RoboLogger(MainActivity::class.java)
    }
}

