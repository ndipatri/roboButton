package com.ndipatri.iot.roboButton.fragments

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.ndipatri.iot.roboButton.RBApplication
import io.realm.Realm

/**
 * Notice this class imports nothing from 'android.widget': it implies no view technology
 */

open class FragmentViewModel(context: Application) : AndroidViewModel(context) {

    protected val realm: Realm = Realm.getDefaultInstance()

    init {
        RBApplication.instance.graph.inject(this)
    }

    override fun onCleared() {
        super.onCleared()

        realm.close()
    }

    companion object {
        private val TAG = FragmentViewModel::class.java.simpleName
    }
}