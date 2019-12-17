package com.ndipatri.iot.roboButton.activities

import androidx.navigation.findNavController
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.navigateUp
import androidx.navigation.ui.setupActionBarWithNavController
import androidx.navigation.ui.setupWithNavController
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.fragments.ButtonsFragment
import com.ndipatri.iot.roboButton.utils.RoboLogger
import kotlinx.android.synthetic.main.activity_main.*

class MainActivity : RoboBaseActivity() {

    private lateinit var appBarConfiguration: AppBarConfiguration

    override fun successfullyFulfilledRequirements() {
        super.successfullyFulfilledRequirements()

        // The NavFragment that is instantiated within the layout will try
        // to instantiate all fragments, one of which (GeoFragment) requires
        // certain runtime permissions.. so we can't inflate until we
        // acquire those premissions...

        // we ony want to do this on first permission check ...
        drawerLayout ?: setContentView(R.layout.activity_main)

        setupNavigation()
    }

    override fun onResume() {
        super.onResume()

        LOG.d("onResume()")
    }

    override fun onPause() {
        super.onPause()

        LOG.d("onPause()")
    }

    private fun setupNavigation() {
        // The toolbar is placed at the top of the layout
        // and contains AppBar functionality and Settings
        // menu.
        setSupportActionBar(toolbar)

        appBarConfiguration = AppBarConfiguration(setOf(R.id.nearbyButtonsDestination, R.id.geoMapDestination), drawerLayout)

        // We provide the list of 'root' destinations so
        // the AppBar can show either the 'up' arrow or
        // the hamburger menu which slides out the drawNavView
        setupActionBarWithNavController(
                findNavController(R.id.mainNavHostFragment),
                appBarConfiguration)

        // This wires up the drawNavView to overall Navigation
        drawerNavView.setupWithNavController(findNavController(R.id.mainNavHostFragment))
    }

    // Handle when the 'up' button is pressed.
    // When it's the 'nav' icon (at root destination), it opens drawer,
    // when it's the 'up' icon, it pops the stack.
    override fun onSupportNavigateUp(): Boolean {
        return (findNavController(R.id.mainNavHostFragment)).navigateUp(appBarConfiguration)
    }

    companion object {
        private val LOG = RoboLogger(MainActivity::class.java)
    }
}


