package com.bostondynamics.rccar

import android.Manifest
import android.os.Build
import androidx.annotation.RequiresApi

object PermissionHelper {
    
    val requiredPermissions: List<String>
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    
    fun getPermissionRationale(permission: String): String {
        return when (permission) {
            Manifest.permission.BLUETOOTH_CONNECT -> 
                "Bluetooth Connect permission is required to communicate with the HC-05 module and control your RC car."
            Manifest.permission.BLUETOOTH_SCAN -> 
                "Bluetooth Scan permission is required to find and connect to your HC-05 Bluetooth module."
            Manifest.permission.ACCESS_FINE_LOCATION -> 
                "Location permission is required for Bluetooth scanning on Android versions below 12."
            else -> "This permission is required for the app to function properly."
        }
    }
}
