package com.yuanbao.trpgtoolbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yuanbao.trpgtoolbox.ui.AppSurface
import com.yuanbao.trpgtoolbox.ui.AppTheme
import com.yuanbao.trpgtoolbox.ui.CharactersScreen
import com.yuanbao.trpgtoolbox.ui.DiceScreen
import com.yuanbao.trpgtoolbox.ui.ImportPreviewDialog
import com.yuanbao.trpgtoolbox.ui.KpScreen
import com.yuanbao.trpgtoolbox.ui.LibraryScreen
import com.yuanbao.trpgtoolbox.ui.Palette
import com.yuanbao.trpgtoolbox.ui.SettingsScreen
import com.yuanbao.trpgtoolbox.ui.SimpleMessage

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: AppViewModel = viewModel()
            val big by vm.bigText.collectAsState()
            AppTheme(big) { AppNav(vm) }
        }
    }
}

private val tabs = listOf(
    "dice" to "骰子", "characters" to "人物卡", "library" to "库", "kp" to "KP 台", "settings" to "设置"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNav(vm: AppViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route ?: "dice"
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = Palette.Parchment,
        topBar = {
            TopAppBar(
                title = { Text("命轮投掷", color = Palette.Brass) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Palette.Ink,
                    titleContentColor = Palette.Brass
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Palette.Ink, contentColor = Palette.Parchment) {
                tabs.forEach { (route, label) ->
                    NavigationBarItem(
                        selected = current == route,
                        onClick = { nav.toTab(route) },
                        label = { Text(label, color = if (current == route) Palette.Brass else Palette.Parchment.copy(alpha = 0.75f)) },
                        icon = { Box(Modifier.size(1.dp)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Palette.Brass,
                            selectedTextColor = Palette.Brass,
                            indicatorColor = Palette.Brass.copy(alpha = 0.18f),
                            unselectedIconColor = Palette.Parchment.copy(alpha = 0.75f),
                            unselectedTextColor = Palette.Parchment.copy(alpha = 0.75f)
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            AppSurface {
                NavHost(navController = nav, startDestination = "dice") {
                    composable("dice") { DiceScreen(vm) }
                    composable("characters") { CharactersScreen(vm) }
                    composable("library") { LibraryScreen(vm) }
                    composable("kp") { KpScreen(vm) }
                    composable("settings") { SettingsScreen(vm) }
                }
                SimpleMessage(vm)
                ImportPreviewDialog(vm)
            }
        }
    }
}

private fun NavController.toTab(route: String) {
    navigate(route) { popUpTo("dice") { saveState = true }; launchSingleTop = true; restoreState = true }
}
