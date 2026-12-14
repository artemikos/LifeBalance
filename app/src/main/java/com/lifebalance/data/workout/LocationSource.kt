package com.lifebalance.data.workout

import android.annotation.SuppressLint
import android.location.Location
import android.os.Looper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocationSource @Inject constructor(private val client: FusedLocationProviderClient) {
    fun request(intervalMs: Long = 1500): LocationRequest =
        LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(1000)
            .build()

    /** Поток позиций (нужно разрешение на точную геолокацию). */
    @SuppressLint("MissingPermission")
    fun updates(intervalMs: Long = 1500): Flow<Location> = callbackFlow {
        val cb = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { trySend(it) }
            }
        }
        client.requestLocationUpdates(request(intervalMs), cb, Looper.getMainLooper())
        awaitClose { client.removeLocationUpdates(cb) }
    }
}
