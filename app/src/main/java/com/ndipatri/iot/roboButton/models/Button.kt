package com.ndipatri.iot.roboButton.models

import com.ndipatri.iot.roboButton.enums.ButtonState
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.realm.Realm
import io.realm.RealmList
import io.realm.RealmObject
import io.realm.RealmResults
import io.realm.annotations.PrimaryKey
import java.io.File
import java.util.*

open class Button() : RealmObject() {

    constructor (id : String, name : String) : this() {
        this.id = id
        this.name = name
    }

    // Will be populated by Realm during default construction.
    @PrimaryKey
    lateinit var id: String

    var name: String? = null

    var isAutoMode = false

    var associatedBeacon: EddystoneBeacon? = null

    var state: String = ButtonState.offline.name
        set(state) {
            field = state

            lastStateChangeRequested = Date()
        }

    var config: RealmList<Config> = RealmList()

    //var isStatePending = (state in listOf(ButtonState.on_pending.name, ButtonState.off_pending.name))
    val isStatePending: Boolean
        get() =
            state in listOf(ButtonState.on_pending.name, ButtonState.off_pending.name)

    var lastStateChangeRequested: Date? = null

    val isEnabled: Boolean
        get() = this.state != ButtonState.disabled.name

    val isOff: Boolean
        get() = this.state == ButtonState.off.name

    /**
     * @param enabled
     */
    fun setEnabled(enabled: Boolean) {

        // only if we're changing 'enabled' status do we update
        // actual state.
        if (!isEnabled && enabled) {

            // we wish to enable the button in
            // the 'off' state
            state = ButtonState.off_pending.name
        } else if (isEnabled && !enabled) {
            state = ButtonState.disabled.name
        }
    }

    fun toggle() {
        Log.d("toggle()")
        if (state == ButtonState.on.name) {
            state = ButtonState.off_pending.name
        } else if (state == ButtonState.off.name) {
            state = ButtonState.on_pending.name
        }
    }

    override fun equals(o: Any?): Boolean {
        if (this === o) return true
        if (o == null || javaClass != o.javaClass) return false

        val button = o as Button?

        return if (id != null) id == button!!.id else button!!.id == null

    }

    fun getPhotoFile(filesDir: File, buttonState: ButtonState): File {
        var buttonState = buttonState

        if (buttonState == ButtonState.on_pending) {
            buttonState = ButtonState.off
        } else if (buttonState == ButtonState.off_pending) {
            buttonState = ButtonState.on
        }

        return File(File(filesDir, "photos"), "btn_" + buttonState + "_" + id + ".jpg")
    }

    override fun hashCode(): Int {
        return if (id != null) id!!.hashCode() else 0
    }

    override fun toString(): String {
        return "Button(id=$id, name='$name', isAutoMode=$isAutoMode, associatedBeacon=$associatedBeacon, state='$state', config='${config}', lastStateChangeRequested=$lastStateChangeRequested)"
    }

    companion object {
        private val Log = RoboLogger(Button::class.java)

        fun getButtonById(realm: Realm, id: String): Button? {
            return realm.where(Button::class.java)
                    .equalTo("id", id)
                    .findFirst()
        }

        fun getAllConnectedButtons(realm: Realm): RealmResults<Button> {
            return realm.where(Button::class.java)
                    .notEqualTo("state", ButtonState.offline.name)
                    .findAll()
        }

        fun getAllNearbyButtons(realm: Realm): RealmResults<Button> {
            return realm.where(Button::class.java)
                    .notEqualTo("state", ButtonState.offline.name)
                    .equalTo("associatedBeacon.inRange", true)
                    .findAll()
        }

        fun getAllButtonsInPendingState(realm: Realm): RealmResults<Button> {

            val buttonQuery = realm.where(Button::class.java)
                    .equalTo("state", ButtonState.off_pending.name)
                    .or()
                    .equalTo("state", ButtonState.on_pending.name)

            return buttonQuery.findAll()
        }
    }
}
