package com.truegallery.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.viewModels
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.truegallery.app.data.Access
import com.truegallery.app.data.Photo
import com.truegallery.app.ui.FoldersScreen
import com.truegallery.app.ui.GalleryTheme
import com.truegallery.app.ui.GalleryViewModel
import com.truegallery.app.ui.GridScreen
import com.truegallery.app.ui.Message
import com.truegallery.app.ui.PeopleScreen
import com.truegallery.app.ui.PersonScreen
import com.truegallery.app.ui.PhotosScreen
import com.truegallery.app.ui.SearchScreen
import com.truegallery.app.ui.ViewerScreen

class MainActivity : ComponentActivity() {
    private val vm: GalleryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { GalleryTheme { Root(vm) } }
    }

    override fun onResume() {
        super.onResume()
        vm.refresh() // access may have changed in Settings, and photos while the app was away
    }
}

private enum class Tab(val label: Int, val icon: ImageVector, val active: ImageVector) {
    Photos(R.string.tab_photos, Icons.Outlined.Photo, Icons.Filled.Photo),
    Folders(R.string.tab_folders, Icons.Outlined.Folder, Icons.Filled.Folder),
    People(R.string.tab_people, Icons.Outlined.Face, Icons.Filled.Face),
    Search(R.string.tab_search, Icons.Outlined.Search, Icons.Filled.Search),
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
    if (access != Access.None) return Gallery(vm, ask)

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

@Composable
private fun Gallery(vm: GalleryViewModel, onAskAccess: () -> Unit) {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val tab = Tab.entries.find { it.name == route }

    fun view(source: String, photo: Photo) =
        nav.navigate("viewer/${Uri.encode(source)}/${photo.id}") { launchSingleTop = true }
    fun person(id: Long) = nav.navigate("person/$id") { launchSingleTop = true }
    fun folder(id: Long) = nav.navigate("folder/$id") { launchSingleTop = true }
    val id = listOf(navArgument("id") { type = NavType.LongType })

    Scaffold(
        bottomBar = {
            if (tab != null) {
                NavigationBar {
                    for (t in Tab.entries) {
                        NavigationBarItem(
                            selected = t == tab,
                            onClick = {
                                nav.navigate(t.name) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(if (t == tab) t.active else t.icon, null) },
                            label = { Text(stringResource(t.label)) },
                        )
                    }
                }
            }
        },
    ) { bars ->
        NavHost(nav, Tab.Photos.name) {
            composable(Tab.Photos.name) {
                PhotosScreen(vm, bars, onAskAccess) { view(GalleryViewModel.ALL, it) }
            }
            composable(Tab.Folders.name) { FoldersScreen(vm, bars, ::folder) }
            composable(Tab.People.name) { PeopleScreen(vm, bars, ::person) }
            composable(Tab.Search.name) {
                SearchScreen(vm, bars, { view(GalleryViewModel.SEARCH, it) }, ::person, ::folder)
            }
            composable("folder/{id}", id) { entry ->
                val folderId = entry.arguments!!.getLong("id")
                val folders by vm.folders.collectAsStateWithLifecycle()
                val photos by vm.photos.collectAsStateWithLifecycle()
                GridScreen(
                    vm, photos?.filter { it.bucketId == folderId },
                    folders.find { it.id == folderId }?.name.orEmpty(), PaddingValues(),
                    onOpen = { view("folder:$folderId", it) }, onBack = { nav.popBackStack() },
                )
            }
            composable("person/{id}", id) { entry ->
                val personId = entry.arguments!!.getLong("id")
                PersonScreen(vm, personId, { nav.popBackStack() }, { view("person:$personId", it) }) { into ->
                    nav.popBackStack()
                    person(into)
                }
            }
            composable("viewer/{source}/{id}", id) { entry ->
                val args = entry.arguments!!
                ViewerScreen(
                    vm, args.getString("source")!!, args.getLong("id"), { nav.popBackStack() }, ::person,
                )
            }
        }
    }
}
