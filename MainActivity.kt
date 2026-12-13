package com.hamoudi.obdscanner

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.hamoudi.obdscanner.bluetooth.Elm327BluetoothManager
import com.hamoudi.obdscanner.ui.ScannerScreen

class MainActivity : ComponentActivity() {

    private lateinit var btManager: Elm327BluetoothManager

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        btManager = Elm327BluetoothManager(this)

        setContent {
            ScannerScreen(
                btManager = btManager,
                onRequestPermissions = { requestBtPermissions() }
            )
        }
    }

    private fun requestBtPermissions() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
        permissionLauncher.launch(perms)
    }

    override fun onDestroy() {
        btManager.disconnect()
        super.onDestroy()
    }
}
