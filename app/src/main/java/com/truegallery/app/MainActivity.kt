package com.truegallery.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.viewModels
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truegallery.app.data.Access
import com.truegallery.app.ui.GalleryTheme
import com.truegallery.app.ui.GalleryViewModel
import com.truegallery.app.ui.Home
import com.truegallery.app.ui.Message

class MainActivity : ComponentActivity() {
    private val vm: GalleryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { GalleryTheme { Root(vm) } }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        Interaction.touched()
        return super.dispatchTouchEvent(event)
    }

    override fun onResume() {
        super.onResume()
        vm.refresh() // access may have changed in Settings, and photos while the app was away
    }
}

@Composable
private fun Root(vm: GalleryViewModel) {
    val access by vm.access.collectAsStateWithLifecycle()
    var refused by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        vm.refresh()
        refused = vm.access.value == Access.None
    }
    val ask = {
        launcher.launch(
            when {
                Build.VERSION.SDK_INT >= 34 -> arrayOf(
                    Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                )
                Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
                else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            },
        )
    }
    if (access != Access.None) return Home(vm, ask)

    val context = LocalContext.current
    Scaffold { padding ->
        Message(
            Icons.Outlined.Lock,
            stringResource(if (refused) R.string.permission_denied else R.string.permission_body),
            title = stringResource(R.string.permission_title),
            button = stringResource(if (refused) R.string.permission_settings else R.string.permission_button),
            padding = padding,
        ) {
            // After a refusal Android may no longer show its dialog, so Settings is the sure way.
            if (refused) {
                context.startActivity(
                    Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            } else {
                ask()
            }
        }
    }
}
