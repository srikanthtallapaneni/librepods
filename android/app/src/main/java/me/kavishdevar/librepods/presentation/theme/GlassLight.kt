/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.presentation.theme

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** The direction light comes from, as a unit vector in screen space (y down). Follows the phone's tilt. */
val LocalGlassLight = staticCompositionLocalOf<State<Offset>> { mutableStateOf(lightAt(-125f)) }

private fun lightAt(degrees: Float): Offset {
    val r = Math.toRadians(degrees.toDouble())
    return Offset(cos(r).toFloat(), sin(r).toFloat())
}

/** Tilting the phone sideways swings the light round, so highlights slide along the glass edges. */
@Composable
fun rememberGlassLight(): State<Offset> {
    val context = LocalContext.current
    val reduce = LocalReduceMotion.current
    val owner = LocalLifecycleOwner.current
    val state = remember { mutableStateOf(lightAt(-125f)) }
    DisposableEffect(owner, reduce) {
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        if (reduce || sm == null || sensor == null) return@DisposableEffect onDispose { }
        var gx = 0f
        var shown = -125f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                gx += (e.values[0] - gx) * 0.12f
                val angle = -125f - (gx * 5f).coerceIn(-40f, 40f)
                if (abs(angle - shown) > 1.5f) {
                    shown = angle
                    state.value = lightAt(angle)
                }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_RESUME -> sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                Lifecycle.Event.ON_PAUSE -> sm.unregisterListener(listener)
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            sm.unregisterListener(listener)
        }
    }
    return state
}
