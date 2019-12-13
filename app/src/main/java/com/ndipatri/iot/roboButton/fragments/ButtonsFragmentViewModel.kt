package com.ndipatri.iot.roboButton.fragments

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.ImageView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.enums.ButtonState
import com.ndipatri.iot.roboButton.enums.MODE
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.utils.RoboLogger
import com.ndipatri.iot.roboButton.views.hide
import com.ndipatri.iot.roboButton.views.show
import io.realm.Realm
import io.realm.RealmResults

/**
 * Notice this class imports nothing from 'android.widget': it implies no view technology
 */

open class ButtonsFragmentViewModel(context: Application) : FragmentViewModel(context) {

    private lateinit var relevantRealmButtons: RealmResults<Button>

    // This ViewModel will abstract out the fact that we are using Realm for our
    // persistence layer.
    var relevantButtons = MutableLiveData<List<Button>>()

    lateinit var mode: MODE

    init {
        RBApplication.instance.graph.inject(this)
    }

    fun initialize(_mode: MODE) {

        mode = _mode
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

    companion object {
        private val LOG = RoboLogger(ButtonsFragmentViewModel::class.java)

    }
}