package com.ndipatri.iot.roboButton.fragments.viewmodels

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.utils.RoboLogger
import com.ndipatri.iot.roboButton.utils.apis.particle.ParticleCloudHelper
import io.reactivex.CompletableObserver
import io.reactivex.disposables.Disposable
import io.realm.Realm
import kotlinx.coroutines.launch
import kotlinx.coroutines.rx2.await
import javax.inject.Inject

/**
 * Notice this class imports nothing from 'android.widget': it implies no view technology
 */

open class ButtonDetailsDialogFragmentViewModel(context: Application, buttonId: String) : AndroidViewModel(context) {

    init {
        RBApplication.instance.graph.inject(this)
    }

    protected val realm: Realm = Realm.getDefaultInstance()

    @Inject
    lateinit var particleCloudHelper: ParticleCloudHelper

    val detachedButton by lazy {
        Button.getButtonById(realm, buttonId)?.let {

            // We're now using this as a simple DTO.. not a DAO..
            realm.copyFromRealm(it)
        }
    }

    fun isBeaconNearby(): Boolean {
        return EddystoneBeacon.getClosestBeacon(realm) != null
    }

    fun associateButtonWithClosestBeacon() {
        EddystoneBeacon.getClosestBeacon(realm)?.apply {
            detachedButton?.associatedBeacon = realm.copyFromRealm(this)
        }
    }

    fun updateButton(updatedButton: Button,
                     successCallback: () -> Unit,
                     errorCallback: (Throwable) -> Unit) {

        viewModelScope.launch {
            try {
                particleCloudHelper.updateButton(updatedButton).await()

                successCallback()
            } catch (ex: Exception) {
                errorCallback(ex)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()

        realm.close()
    }

    // We need to provide a custom Factory because our ViewModel needs to be passed in a MODE.
    class ButtonDetailsDialogFragmentViewModelFactory(var context: Context, var buttonId: String): ViewModelProvider.Factory {
        override fun <T : ViewModel?> create(modelClass: Class<T>): T {
            return ButtonDetailsDialogFragmentViewModel(context as Application, buttonId) as T
        }
    }

    companion object {
        private val LOG = RoboLogger(ButtonDetailsDialogFragmentViewModel::class.java)
    }
}