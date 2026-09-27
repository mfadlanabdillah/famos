package id.famos.app

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.navigation.NavBackStackEntry
import id.famos.app.core.ui.NavMotion
import id.famos.app.core.ui.rememberAnimationsEnabled
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.feature.expense.ExpenseScreen
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.famos.app.core.domain.RefType
import id.famos.app.core.reminder.DueItem
import id.famos.app.feature.ai.AiScreen
import id.famos.app.feature.account.InviteScreen
import id.famos.app.feature.account.JoinScreen
import id.famos.app.feature.account.SignInScreen
import id.famos.app.feature.asset.AssetDetailScreen
import id.famos.app.feature.asset.AssetFormScreen
import id.famos.app.feature.asset.AssetListScreen
import id.famos.app.feature.bill.BillDetailScreen
import id.famos.app.feature.bill.BillFormScreen
import id.famos.app.feature.bill.BillListScreen
import id.famos.app.feature.dashboard.DashboardScreen
import id.famos.app.feature.record.RecordFormScreen
import id.famos.app.feature.settings.SettingsScreen
import id.famos.app.feature.stock.StockDetailScreen
import id.famos.app.feature.stock.StockFormScreen
import id.famos.app.feature.stock.StockListScreen

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("dashboard", "Beranda", Icons.Default.Home),
    Tab("assets", "Aset", Icons.Default.Build),
    Tab("bills", "Tagihan", Icons.Default.ReceiptLong),
    Tab("stock", "Stok", Icons.Default.Inventory2),
    Tab("settings", "Atur", Icons.Default.Settings),
)

data class DeepLink(val refType: RefType, val refId: String)

private fun NavHostController.openItem(refType: RefType, refId: String) =
    navigate(
        when (refType) {
            RefType.ASSET -> "asset/$refId"
            RefType.BILL -> "bill/$refId"
            RefType.STOCK -> "stock/$refId"
        },
    )

@Composable
fun FamosNav(deepLink: DeepLink?, onDeepLinkHandled: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = TABS.any { it.route == route }
    val animations = rememberAnimationsEnabled()
    val tabRoutes = remember { TABS.map { it.route }.toSet() }
    fun AnimatedContentTransitionScope<NavBackStackEntry>.motion() =
        NavMotion.kind(initialState.destination.route, targetState.destination.route, tabRoutes, animations)

    LaunchedEffect(deepLink) {
        if (deepLink != null) {
            nav.openItem(deepLink.refType, deepLink.refId)
            onDeepLinkHandled()
        }
    }

    Scaffold(
        bottomBar = {
            AnimatedVisibility(
                visible = showBar,
                enter = expandVertically(tween(if (animations) NavMotion.DEPTH_MS else 0), expandFrom = Alignment.Top) + fadeIn(tween(if (animations) NavMotion.DEPTH_MS else 0)),
                exit = shrinkVertically(tween(if (animations) NavMotion.DEPTH_MS else 0), shrinkTowards = Alignment.Top) + fadeOut(tween(if (animations) NavMotion.DEPTH_MS else 0)),
            ) {
                NavigationBar(containerColor = FamosTheme.colors.surface) {
                    TABS.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = FamosTheme.colors.onPrimary,
                                selectedTextColor = FamosTheme.colors.primary,
                                indicatorColor = FamosTheme.colors.primary,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            nav,
            startDestination = "dashboard",
            modifier = Modifier.padding(bottom = padding.calculateBottomPadding()),
            enterTransition = { NavMotion.enter(motion(), pop = false) },
            exitTransition = { NavMotion.exit(motion(), pop = false) },
            popEnterTransition = { NavMotion.enter(motion(), pop = true) },
            popExitTransition = { NavMotion.exit(motion(), pop = true) },
        ) {
            composable("dashboard") {
                DashboardScreen(
                    onOpen = { item: DueItem -> nav.openItem(item.refType, item.refId) },
                    onComplete = { item: DueItem ->
                        if (item.refType == RefType.STOCK) nav.openItem(item.refType, item.refId)
                        else nav.navigate("record/${item.refType}/${item.refId}")
                    },
                    onOpenSettings = { nav.navigate("settings") { launchSingleTop = true } },
                    onOpenAi = { nav.navigate("ai") },
                    onOpenExpense = { nav.navigate("expense") },
                )
            }
            composable("assets") { AssetListScreen(onOpen = { nav.navigate("asset/$it") }, onAdd = { nav.navigate("asset-form") }) }
            composable("bills") { BillListScreen(onOpen = { nav.navigate("bill/$it") }, onAdd = { nav.navigate("bill-form") }) }
            composable("expense") { ExpenseScreen(onBack = { nav.popBackStack() }) }
            composable("ai") {
                AiScreen(onBack = { nav.popBackStack() }, onOpenSettings = { nav.navigate("settings") { launchSingleTop = true } })
            }
            composable("stock") { StockListScreen(onOpen = { nav.navigate("stock/$it") }, onAdd = { nav.navigate("stock-form") }) }
            composable("settings") {
                SettingsScreen(
                    onSignIn = { nav.navigate("signin") },
                    onJoin = { nav.navigate("join") },
                    onInvite = { nav.navigate("invite") },
                )
            }
            composable("signin") { SignInScreen(onDone = { nav.popBackStack() }) }
            composable("invite") { InviteScreen(onBack = { nav.popBackStack() }) }
            composable("join") { JoinScreen(onDone = { nav.popBackStack() }) }
            composable("stock/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                val id = e.arguments!!.getString("id")!!
                StockDetailScreen(id = id, onBack = { nav.popBackStack() }, onEdit = { nav.navigate("stock-form?id=$id") })
            }
            composable("stock-form?id={id}", arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true })) { e ->
                StockFormScreen(id = e.arguments?.getString("id"), onBack = { nav.popBackStack() })
            }

            composable("asset/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                val id = e.arguments!!.getString("id")!!
                AssetDetailScreen(
                    id = id,
                    onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate("asset-form?id=$id") },
                    onComplete = { nav.navigate("record/${RefType.ASSET}/$id") },
                )
            }
            composable("asset-form?id={id}", arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true })) { e ->
                AssetFormScreen(id = e.arguments?.getString("id"), onBack = { nav.popBackStack() })
            }
            composable("bill/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                val id = e.arguments!!.getString("id")!!
                BillDetailScreen(
                    id = id,
                    onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate("bill-form?id=$id") },
                    onPay = { nav.navigate("record/${RefType.BILL}/$id") },
                )
            }
            composable("bill-form?id={id}", arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true })) { e ->
                BillFormScreen(id = e.arguments?.getString("id"), onBack = { nav.popBackStack() })
            }
            composable("record/{type}/{id}") { e ->
                RecordFormScreen(
                    refType = RefType.valueOf(e.arguments!!.getString("type")!!),
                    refId = e.arguments!!.getString("id")!!,
                    onBack = { nav.popBackStack() },
                )
            }
        }
    }
}
