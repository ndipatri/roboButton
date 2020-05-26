package com.ndipatri.iot.roboButton.models

import io.realm.RealmObject
import io.realm.annotations.PrimaryKey

open class Config() : RealmObject() {

    constructor (name: String, value: String = "") : this() {
        this.name = name
        this.value = value
    }

    // Will be populated by Realm during default construction.
    @PrimaryKey
    lateinit var name: String

    var value = ""

    override fun equals(o: Any?): Boolean {
        if (this === o) return true
        if (o == null || javaClass != o.javaClass) return false

        val config = o as Config?

        return if (name != null) name == config!!.name else config!!.name == null

    }

    override fun hashCode(): Int {
        return if (name != null) name!!.hashCode() else 0
    }

    override fun toString(): String {
        return "Config(name=$name, name='$name', value='$value')"
    }
}
