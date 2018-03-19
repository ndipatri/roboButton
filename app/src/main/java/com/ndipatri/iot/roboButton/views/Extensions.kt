package com.ndipatri.iot.roboButton.views

import android.content.Context
import android.support.design.widget.FloatingActionButton
import android.view.View
import android.widget.*

fun Context.toast(message: CharSequence, duration: Int = Toast.LENGTH_SHORT) {
    Toast.makeText(this, message, duration).show()
}

fun View.show(): View {
    visibility = View.VISIBLE
    return this
}

fun TextView.show(): TextView {
    return show()
}

fun EditText.show(): EditText {
    return show()
}

fun FloatingActionButton.show(): FloatingActionButton {
    visibility = View.VISIBLE
    return this
}

fun Switch.show(): Switch {
    return show()
}

fun Switch.hide(): Switch {
    return hide()
}

fun ImageView.show(): ImageView {
    return show()
}

fun ImageView.hide(): ImageView {
    return hide()
}

fun ProgressView.show(): ProgressView {
    return show()
}

fun ProgressView.hide(): ProgressView {
    return hide()
}

fun FloatingActionButton.hide(): FloatingActionButton {
    visibility = View.INVISIBLE
    return this
}

fun View.gone(): View {
    visibility = View.GONE
    return this
}

fun View.hide(): View {
    visibility = View.INVISIBLE
    return this
}