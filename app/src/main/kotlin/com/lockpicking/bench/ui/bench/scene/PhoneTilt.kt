package com.lockpicking.bench.ui.bench.scene

import android.animation.ValueAnimator
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.sqrt

/** Reports the phone's tilt to [onTurn] while the app is in front, unless animations are turned off. */
@Composable
internal fun PhoneTiltEffect(onTurn: (degrees: Float) -> Unit) {
  val context = LocalContext.current
  val view = LocalView.current
  val report by rememberUpdatedState(onTurn)
  LifecycleResumeEffect(context, view) {
    val sensors = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    val gravity = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    val filter = TiltFilter()
    val listener = object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        val right = when (view.display?.rotation) {
          Surface.ROTATION_90 -> -y
          Surface.ROTATION_270 -> y
          Surface.ROTATION_180 -> -x
          else -> x
        }
        filter.onGravity(right, sqrt(x * x + y * y + z * z))?.let { report(it) }
      }

      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    if (gravity != null && ValueAnimator.areAnimatorsEnabled()) {
      sensors.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_GAME)
    }
    onPauseOrDispose { sensors?.unregisterListener(listener) }
  }
}
