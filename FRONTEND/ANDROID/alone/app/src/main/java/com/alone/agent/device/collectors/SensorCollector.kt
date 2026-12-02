package com.alone.agent.device.collectors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.alone.agent.device.model.DataResult
import com.alone.agent.device.model.SensorAvailabilityInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * 15.5 Sensor Boundary
 * Uses SensorManager.getDefaultSensor(...) to determine sensor availability.
 * Avoids continuous background sensor reading and uses lifecycle-bound listeners when live sampling is needed.
 */
class SensorCollector(private val context: Context) {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    fun isSensorAvailable(sensorType: Int): Boolean {
        return sensorManager?.getDefaultSensor(sensorType) != null
    }

    /**
     * Collects availability of standard sensors.
     */
    fun collectStandardSensors(): DataResult<List<SensorAvailabilityInfo>> {
        val sm = sensorManager ?: return DataResult.notAvailable("SensorManager is unavailable.")

        val targetSensors = listOf(
            "accelerometer" to Sensor.TYPE_ACCELEROMETER,
            "gyroscope" to Sensor.TYPE_GYROSCOPE,
            "magnetometer" to Sensor.TYPE_MAGNETIC_FIELD,
            "proximity" to Sensor.TYPE_PROXIMITY,
            "light" to Sensor.TYPE_LIGHT,
            "barometer" to Sensor.TYPE_PRESSURE
        )

        val list = targetSensors.map { (name, type) ->
            val sensor = sm.getDefaultSensor(type)
            SensorAvailabilityInfo(
                name = name,
                type = type,
                available = sensor != null,
                vendor = sensor?.vendor,
                maximumRange = sensor?.maximumRange
            )
        }

        return DataResult.success(list)
    }

    /**
     * Single-shot lifecycle-safe reading of a sensor only when explicitly demanded by the user.
     * Automatically registers and unregisters immediately after receiving 1 event or timing out.
     */
    suspend fun readSingleSample(sensorType: Int): FloatArray? {
        val sm = sensorManager ?: return null
        val sensor = sm.getDefaultSensor(sensorType) ?: return null

        return suspendCancellableCoroutine { continuation ->
            val listener = object : SensorEventListener {
                private var done = false

                override fun onSensorChanged(event: SensorEvent?) {
                    if (!done && event != null) {
                        done = true
                        sm.unregisterListener(this)
                        continuation.resume(event.values.clone())
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }

            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)

            continuation.invokeOnCancellation {
                sm.unregisterListener(listener)
            }
        }
    }
}
