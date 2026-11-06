package com.codefield.snapledger.ui.common

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

class LocationAccess(
    val granted: Boolean,
    val denied: Boolean,
    val request: (onResult: (Boolean) -> Unit) -> Unit,
    val openSettings: () -> Unit,
)

@Composable
fun rememberLocationAccess(): LocationAccess {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(locationAllowed(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val pending = remember { arrayOfNulls<(Boolean) -> Unit>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result.values.any { it }
        denied = !granted
        pending[0]?.invoke(granted)
        pending[0] = null
    }
    LifecycleResumeEffect(Unit) {
        granted = locationAllowed(context)
        onPauseOrDispose { }
    }
    return LocationAccess(
        granted = granted,
        denied = denied,
        request = { onResult ->
            pending[0] = onResult
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        },
        openSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            )
        },
    )
}

private fun locationAllowed(context: Context): Boolean =
    listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
