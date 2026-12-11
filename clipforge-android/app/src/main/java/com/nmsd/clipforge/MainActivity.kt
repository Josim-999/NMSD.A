package com.nmsd.clipforge

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nmsd.clipforge.ui.AccountsScreen
import com.nmsd.clipforge.ui.ClipScreen
import com.nmsd.clipforge.ui.CreateScreen
import com.nmsd.clipforge.ui.ProjectScreen
import com.nmsd.clipforge.ui.ProjectsScreen
import com.nmsd.clipforge.ui.SettingsScreen
import com.nmsd.clipforge.ui.theme.ClipForgeTheme
import com.nmsd.clipforge.ui.theme.Surface1

class MainActivity : ComponentActivity() {
    /** Shared-in YouTube link or video from other apps. */
    val incomingLink = mutableStateOf<String?>(null)
    val incomingVideo = mutableStateOf<Uri?>(null)
    val openProject = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        if (Build.VERSION.SDK_INT >= 33) {
            registerForActivityResult(ActivityResultContracts.RequestPermission()) {}.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent { ClipForgeTheme { AppRoot(this) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        intent.getStringExtra("projectId")?.let { openProject.value = it }
        if (intent.action == Intent.ACTION_SEND) {
            if (intent.type?.startsWith("text/") == true) {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
                Regex("""https?://\S+""").find(text)?.value?.let { incomingLink.value = it }
            } else if (intent.type?.startsWith("video/") == true) {
                @Suppress("DEPRECATION")
                (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))?.let { incomingVideo.value = it }
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
private fun AppRoot(activity: MainActivity) {
    val nav = rememberNavController()
    val tabs = listOf(
        Tab("create", "Create", Icons.Filled.AutoAwesome),
        Tab("projects", "Clips", Icons.Filled.VideoLibrary),
        Tab("accounts", "Accounts", Icons.Filled.Link),
        Tab("settings", "Settings", Icons.Filled.Settings),
    )
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val openProject by activity.openProject
    LaunchedEffect(openProject) { openProject?.let { nav.navigate("project/$it"); activity.openProject.value = null } }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            if (route in tabs.map { it.route }) {
                NavigationBar(containerColor = Surface1) {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = { nav.navigateTab(t.route) },
                            icon = { Icon(t.icon, null) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(indicatorColor = com.nmsd.clipforge.ui.theme.Brand.copy(alpha = 0.35f)),
                        )
                    }
                }
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = "create", modifier = Modifier.padding(pad)) {
            composable("create") {
                CreateScreen(activity, onCreated = { id -> nav.navigate("project/$id") }, onOpenSettings = { nav.navigateTab("settings") })
            }
            composable("projects") { ProjectsScreen(onOpen = { nav.navigate("project/$it") }) }
            composable("accounts") { AccountsScreen() }
            composable("settings") { SettingsScreen() }
            composable("project/{id}") { e ->
                ProjectScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() },
                    onOpenClip = { pid, cid -> nav.navigate("clip/$pid/$cid") }, onOpenAccounts = { nav.navigateTab("accounts") })
            }
            composable("clip/{pid}/{cid}") { e ->
                ClipScreen(e.arguments?.getString("pid") ?: "", e.arguments?.getString("cid") ?: "",
                    onBack = { nav.popBackStack() }, onOpenAccounts = { nav.navigateTab("accounts") })
            }
        }
    }
}

private fun NavHostController.navigateTab(route: String) = navigate(route) {
    popUpTo(graph.startDestinationId) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
