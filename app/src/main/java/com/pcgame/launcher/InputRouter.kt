package com.pcgame.launcher

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent

/**
 * Normalizes Android keyboard, mouse and gamepad events for the native input bridge.
 * The bridge is a host-side queue; a Wine/X11/SDL input transport is still required
 * before these events can control a Windows game.
 */
class InputRouter(private val submit: (Int, Int, Float, Float, Float) -> Unit) {
    companion object {
        const val KEY_DOWN = 1
        const val KEY_UP = 2
        const val MOUSE_MOVE = 3
        const val MOUSE_BUTTON = 4
        const val GAMEPAD_AXIS = 5
        const val SCROLL = 6
    }

    fun key(event: KeyEvent): Boolean {
        val isGamepad = KeyEvent.isGamepadButton(event.keyCode) || event.source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD
        val type = if (event.action == KeyEvent.ACTION_UP) KEY_UP else KEY_DOWN
        submit(type, event.keyCode, if (event.action == KeyEvent.ACTION_UP) 0f else 1f,
            event.repeatCount.toFloat(), if (isGamepad) 1f else 0f)
        return false
    }

    fun motion(event: MotionEvent): Boolean {
        val source = event.source
        if (source and InputDevice.SOURCE_MOUSE == InputDevice.SOURCE_MOUSE ||
            source and InputDevice.SOURCE_STYLUS == InputDevice.SOURCE_STYLUS) {
            when (event.actionMasked) {
                MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_MOVE ->
                    submit(MOUSE_MOVE, 0, event.x, event.y, 0f)
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP ->
                    submit(MOUSE_BUTTON, event.buttonState, if (event.actionMasked == MotionEvent.ACTION_DOWN) 1f else 0f, event.x, event.y)
                MotionEvent.ACTION_SCROLL ->
                    submit(SCROLL, 0, event.getAxisValue(MotionEvent.AXIS_HSCROLL),
                        event.getAxisValue(MotionEvent.AXIS_VSCROLL), 0f)
            }
            return true
        }
        if (source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
            source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK) {
            val axes = intArrayOf(
                MotionEvent.AXIS_X, MotionEvent.AXIS_Y,
                MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ,
                MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER,
                MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y
            )
            axes.forEach { axis ->
                val value = event.getAxisValue(axis)
                submit(GAMEPAD_AXIS, axis, value, 0f, 0f)
            }
            return true
        }
        return false
    }

    fun touchKey(keyCode: Int, pressed: Boolean) {
        submit(if (pressed) KEY_DOWN else KEY_UP, keyCode, if (pressed) 1f else 0f, 0f, 0f)
    }
}
