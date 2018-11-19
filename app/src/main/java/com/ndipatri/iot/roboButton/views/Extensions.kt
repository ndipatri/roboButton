package com.ndipatri.iot.roboButton.views

import android.content.Context
import com.google.android.material.floatingactionbutton.FloatingActionButton
import android.view.View
import android.widget.*

fun Context.toast(message: CharSequence, duration: Int = Toast.LENGTH_SHORT) {
    Toast.makeText(this, message, duration).show()
}

fun View.show(): View {
    return _show(this)
}

fun EditText.show(): EditText {
    return _show(this) as EditText
}

fun TextView.show(): TextView {
    return _show(this) as TextView
}

fun FloatingActionButton.show(): FloatingActionButton {
    return _show(this) as FloatingActionButton
}

fun ProgressView.show(): ProgressView {
    return _show(this) as ProgressView
}

fun Switch.show(): Switch {
    return _show(this) as Switch
}

fun ImageView.show(): ImageView {
    return _show(this) as ImageView
}

private fun _show(view: View): View {
    view.visibility = View.VISIBLE
    return view
}

fun View.hide(): View {
    return _hide(this)
}

fun EditText.hide(): EditText {
    return _hide(this) as EditText
}

fun TextView.hide(): TextView {
    return _hide(this) as TextView
}

fun FloatingActionButton.hide(): FloatingActionButton {
    return _hide(this) as FloatingActionButton
}

fun ProgressView.hide(): ProgressView {
    return _hide(this) as ProgressView
}

fun Switch.hide(): Switch {
    return _hide(this) as Switch
}

fun ImageView.hide(): ImageView {
    return _hide(this) as ImageView
}

private fun _hide(view: View): View {
    view.visibility = View.INVISIBLE
    return view
}

fun View.gone(): View {
    return _gone(this)
}

fun EditText.gone(): EditText {
    return _gone(this) as EditText
}

fun TextView.gone(): TextView {
    return _gone(this) as TextView
}

fun FloatingActionButton.gone(): FloatingActionButton {
    return _gone(this) as FloatingActionButton
}

fun ProgressView.gone(): ProgressView {
    return _gone(this) as ProgressView
}

fun Switch.gone(): Switch {
    return _gone(this) as Switch
}

fun ImageView.gone(): ImageView {
    return _gone(this) as ImageView
}

private fun _gone(view: View): View {
    view.visibility = View.GONE
    return view
}