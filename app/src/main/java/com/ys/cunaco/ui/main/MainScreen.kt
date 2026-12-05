package com.yas.cunaco.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalUriHandler
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yas.cunaco.navigation.NavRoutes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yas.cunaco.R
import com.yas.cunaco.ui.components.PhdBoldText
import com.yas.cunaco.viewmodel.BabyDataViewModel
import com.yas.cunaco.viewmodel.LoginViewModel

data class NavBarItem(
    val route: String? = null,
    val label: Int,
    val icon: ImageVector,
    val shoPremiumIcon: Boolean = false,
    val urlRes: Int? = null
)

val navItems = listOf(
    NavBarItem("home", R.string.side_navigation_home_label, Icons.Default.Home),
    NavBarItem("counters", R.string.side_navigation_controls_label, Icons.Default.AddCircle),
    NavBarItem("resources", R.string.side_navigation_checklist_label, Icons.Default.Menu),
    NavBarItem("baby", R.string.side_navigation_baby_label, Icons.Default.Face)
)

val sideNavItemsWaiting = listOf(
    NavBarItem(NavRoutes.SIDEBAR_BABY_PROFILE, R.string.side_navigation_baby_profile_label, Icons.Default.Edit, shoPremiumIcon = true),
    NavBarItem(NavRoutes.BORN_RESOURCES, R.string.side_navigation_checklist_label, Icons.Default.Checklist),
    NavBarItem(label = R.string.side_navigation_terms_label, icon = Icons.Default.Policy,  urlRes = R.string.legal_terms_url),
)

val sideNavItemsBorn = listOf(
    NavBarItem(NavRoutes.SIDEBAR_BABY_PROFILE, R.string.side_navigation_baby_profile_label, Icons.Default.Edit, shoPremiumIcon = false),
    NavBarItem(NavRoutes.EMERGENCY_SCREEN, R.string.side_navigation_emergency_label, Icons.Default.Emergency),
    NavBarItem(NavRoutes.CARBON_FOOTPRINT, R.string.side_navigation_carbon_label, Icons.Default.Eco),
    NavBarItem(NavRoutes.BORN_COUNTERS, R.string.bottom_navigation_counters_label, Icons.Default.EditNote),
    NavBarItem(NavRoutes.BORN_RESOURCES, R.string.side_navigation_checklist_label, Icons.Default.Checklist),
    NavBarItem(NavRoutes.BORN_MENU, R.string.bottom_navigation_baby_label, Icons.Default.Face),
    NavBarItem( label = R.string.side_navigation_terms_label, icon = Icons.Default.Policy, urlRes = R.string.legal_terms_url),
)

val sideNavItemsDefault = sideNavItemsWaiting

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    navController: NavController = rememberNavController(),
    loginViewModel: LoginViewModel = hiltViewModel(LocalContext.current as ComponentActivity),
    openDrawer: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("CunaCo") },
                navigationIcon = {
                    IconButton(onClick = { openDrawer() }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                }
            )
        },
        bottomBar = { BottomNavigationBar(navController) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Text(
                text = "¡Bienvenido a tu Panel!",
                modifier = Modifier.align(Alignment.Center),
                style = MaterialTheme.typography.titleLarge
            )
        }
    }
}

@Composable
fun BottomNavigationBar(navController: NavController) {
    NavigationBar {
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route

        navItems.forEach { screen ->
            val label = stringResource(screen.label)
            NavigationBarItem(
                icon = { Icon(screen.icon, contentDescription = label) },
                label = { Text(label) },
                selected = currentRoute == screen.route,
                onClick = {
                    screen.route?.let { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun SideNavigationBar(
    navController: NavController,
    loginViewModel: LoginViewModel = hiltViewModel(LocalContext.current as ComponentActivity),
    babyDataViewModel: BabyDataViewModel = hiltViewModel(LocalContext.current as ComponentActivity),
    closeDrawer: () -> Unit
) {
    val userRole by loginViewModel.userRole.collectAsStateWithLifecycle()
    var showPremiumOption by remember { mutableStateOf(true) }
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(userRole) {
        userRole?.let {
            showPremiumOption = when (it) {
                "born" -> false
                "waiting" -> true
                else -> true
            }
        }
    }

    val currentSideNavItems = when (userRole) {
        "born" -> sideNavItemsBorn
        "waiting" -> sideNavItemsWaiting
        else -> sideNavItemsDefault
    }

    ModalDrawerSheet {
        Text(
            stringResource(R.string.side_navigation_label),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(12.dp)
        )
        HorizontalDivider()

        Spacer(modifier = Modifier.height(8.dp))

        // Renderizado de ítems
        currentSideNavItems.forEach { item ->
            val label = stringResource(item.label)
            val url = item.urlRes?.let { stringResource(it) }

            NavigationDrawerItem(
                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                icon = {
                    if (item.shoPremiumIcon && showPremiumOption) {
                        BadgedBox(
                            badge = {
                                Box(modifier = Modifier.padding(start = 150.dp)) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_premium),
                                        contentDescription = "Pregnant women",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp, 4.dp)
                                    )
                                }
                            }
                        ) {
                            Icon(item.icon, contentDescription = label)
                        }
                    } else {
                        Icon(item.icon, contentDescription = label)
                    }
                },
                selected = false,
                onClick = {
                    if (url != null) {
                        runCatching { uriHandler.openUri(url) }
                    } else {
                        item.route?.let { navController.navigate(it) }
                    }
                    closeDrawer()
                },
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )
        }

        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Button(onClick = {
                loginViewModel.logout(navController, loginViewModel, babyDataViewModel)
                closeDrawer()
            }) {
                PhdBoldText(stringResource(R.string.side_navigation_logout_label))
            }
        }
    }
}
