package com.ndipatri.iot.roboButton.fragments.viewmodels

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.enums.ButtonState
import com.ndipatri.iot.roboButton.enums.MODE
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.realm.Realm
import io.realm.RealmResults

// DISCLAIMER:
// From an OO perspective, it would be better to create two derived
// classes: NearbyButtonsFragmentViewModel and AllButtonsFragmentViewModel.  I wanted to demonstrate
// ViewModel Factory (because we're passing in MODE during construction).
// Use derived classes would negate the need for these so it would be too easy
// for the purposes of exploring these nuances of Fragments and ViewModels...
class ButtonsFragmentViewModel(var context: Application, var mode: MODE) : AndroidViewModel(context) {

    private val realm: Realm = Realm.getDefaultInstance()

    private var relevantRealmButtons: RealmResults<Button>

    var relevantButtons = MutableLiveData<List<Button>>()

    init {
        LOG.d("Creating ButtonsFragementViewModel in '$mode' mode.")

        RBApplication.instance.graph.inject(this)

        relevantRealmButtons =
                if (mode == MODE.ALL)
                    Button.getAllConnectedButtons(realm)
                else
                    Button.getAllNearbyButtons(realm)

        relevantButtons.postValue(realm.copyFromRealm(relevantRealmButtons))

        // Proxy listener so our views do not have to know anything about our persistence layer,
        // Realm
        relevantRealmButtons.addChangeListener { buttons ->
            LOG.d("Button list updated: $buttons")

            relevantButtons.postValue(realm.copyFromRealm(relevantRealmButtons))
        }
    }

    fun renderButtonBitmap(button: Button, width: Int, height: Int): Bitmap? {
        val buttonPhotoFile = button.getPhotoFile(getApplication<RBApplication>().filesDir, ButtonState.valueOf(button.state))

        if (buttonPhotoFile.exists()) {

            /* Get the size of the image */
            val bmOptions = BitmapFactory.Options()
            bmOptions.inJustDecodeBounds = true
            BitmapFactory.decodeFile(buttonPhotoFile.absolutePath, bmOptions)
            val photoW = bmOptions.outWidth
            val photoH = bmOptions.outHeight

            /* Figure out which way needs to be reduced less */
            var scaleFactor = 1
            if (width > 0 || height > 0) {
                scaleFactor = Math.min(photoW / width, photoH / height)
            }

            /* Set bitmap options to scale the image decode target */
            bmOptions.inJustDecodeBounds = false
            bmOptions.inSampleSize = scaleFactor

            /* Decode the JPEG file into a Bitmap */
            return BitmapFactory.decodeFile(buttonPhotoFile.absolutePath, bmOptions)
        } else {
            return null
        }
    }

    override fun onCleared() {
        super.onCleared()

        LOG.d("onCleared()")

        realm.close()
    }

    // We need to provide a custom Factory because our ViewModel needs to be passed in a MODE.
    class ButtonsFragmentViewModelFactory(var context: Context, var mode: MODE): ViewModelProvider.Factory {
        override fun <T : ViewModel?> create(modelClass: Class<T>): T {
            return ButtonsFragmentViewModel(context as Application, mode) as T
        }
    }

    companion object {
        private val LOG = RoboLogger(ButtonsFragmentViewModel::class.java)
    }
}