package id.famos.app

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Cottage
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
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
import id.famos.app.core.ui.NavMotion
import id.famos.app.core.ui.components.SectionedTopBar
import id.famos.app.core.ui.rememberAnimationsEnabled
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.feature.account.InviteScreen
import id.famos.app.feature.account.JoinScreen
import id.famos.app.feature.account.SignInScreen
import id.famos.app.feature.ai.AiScreen
import id.famos.app.feature.asset.AssetDetailScreen
import id.famos.app.feature.asset.AssetFormScreen
import id.famos.app.feature.asset.AssetListScreen
import id.famos.app.feature.bill.BillDetailScreen
import id.famos.app.feature.bill.BillFormScreen
import id.famos.app.feature.dashboard.DashboardScreen
import id.famos.app.feature.finance.CategoriesScreen
import id.famos.app.feature.finance.CategoryTransactionsScreen
import id.famos.app.feature.finance.FinanceScreen
import id.famos.app.feature.finance.FinanceSection
import id.famos.app.feature.report.ReportScreen
import id.famos.app.feature.finance.QuickAddSheet
import id.famos.app.feature.importing.ImportReviewScreen
import id.famos.app.feature.importing.ImportSamplesScreen
import id.famos.app.feature.importing.ImportSettingsScreen
import id.famos.app.feature.finance.TransactionDetailScreen
import id.famos.app.feature.finance.WalletDetailScreen
import id.famos.app.feature.finance.WalletFormScreen
import id.famos.app.feature.record.RecordFormScreen
import id.famos.app.feature.settings.SettingsScreen
import id.famos.app.feature.stock.StockDetailScreen
import id.famos.app.feature.stock.StockFormScreen
import id.famos.app.feature.stock.StockListScreen

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("dashboard", "Beranda", Icons.Default.Home),
    Tab("home", "Rumah", Icons.Default.Cottage),
    Tab("finance", "Keuangan", Icons.Default.AccountBalanceWallet),
    Tab("settings", "Atur", Icons.Default.Settings),
)


/** Prefix for "create a new transaction" sessions in the quick-add sheet; each opening is a fresh session. */
private const val NEW_TX = "new:"
private const val IMPORT_TX = "import:"

/** Where a notification should take the user: an item, or the budget screen. */
data class DeepLink(val refType: RefType?, val refId: String?, val budget: Boolean = false, val reportMonth: String? = null)

private fun NavHostController.openItem(refType: RefType, refId: String) =
    navigate(
        when (refType) {
            RefType.ASSET -> "asset/$refId"
            RefType.BILL -> "bill/$refId"
            RefType.STOCK -> "stock/$refId"
        },
    )

private fun NavHostController.openTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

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
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val pendingImports by remember { appContext.famosContainer.imports.observePendingCount() }.collectAsState(0)
    var quickAdd by rememberSaveable { mutableStateOf<String?>(null) }
    var financeSection by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(deepLink) {
        if (deepLink != null) {
            if (deepLink.budget) {
                financeSection = FinanceSection.BUDGETS
                nav.openTab("finance")
            } else if (deepLink.reportMonth != null) {
                nav.navigate("report/${deepLink.reportMonth}")
            } else if (deepLink.refType != null && deepLink.refId != null) {
                nav.openItem(deepLink.refType, deepLink.refId)
            }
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
                id.famos.app.core.ui.components.CappedFontScale {
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.HorizontalDivider(color = FamosTheme.colors.rule)
                        NavigationBar(containerColor = FamosTheme.colors.paper) {
                            val itemColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = FamosTheme.colors.folder,
                                selectedTextColor = FamosTheme.colors.folder,
                                unselectedIconColor = FamosTheme.colors.onSurfaceVariant,
                                unselectedTextColor = FamosTheme.colors.onSurfaceVariant,
                                indicatorColor = Color.Transparent,
                            )
                            TABS.take(2).forEach { tab ->
                                NavigationBarItem(route == tab.route, { nav.openTab(tab.route) }, { TabIcon(tab, if (tab.route == "finance") pendingImports else 0) }, label = { id.famos.app.core.ui.components.FitLabel(tab.label, style = androidx.compose.material3.MaterialTheme.typography.labelMedium, minSize = 8f) }, colors = itemColors)
                            }
                            NavigationBarItem(
                                selected = false,
                                onClick = { quickAdd = NEW_TX + System.nanoTime() },
                                icon = {
                                    Box(
                                        Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(FamosTheme.colors.stamp),
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Icons.Default.Add, contentDescription = "Catat transaksi", tint = FamosTheme.colors.onAccent) }
                                },
                                colors = itemColors,
                            )
                            TABS.drop(2).forEach { tab ->
                                NavigationBarItem(route == tab.route, { nav.openTab(tab.route) }, { TabIcon(tab, if (tab.route == "finance") pendingImports else 0) }, label = { id.famos.app.core.ui.components.FitLabel(tab.label, style = androidx.compose.material3.MaterialTheme.typography.labelMedium, minSize = 8f) }, colors = itemColors)
                            }
                        }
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
                    onOpenSettings = { nav.openTab("settings") },
                    onOpenAi = { nav.navigate("ai") },
                    onOpenExpense = { financeSection = FinanceSection.TRANSACTIONS; nav.openTab("finance") },
                    onOpenBudgets = { financeSection = FinanceSection.BUDGETS; nav.openTab("finance") },
                    onOpenReport = { nav.navigate("report/$it") },
                    onOpenImport = { nav.navigate("import/review") },
                )
            }
            composable("home") {
                var section by rememberSaveable { mutableIntStateOf(0) }
                val header: @Composable () -> Unit = { SectionedTopBar("Rumah", listOf("Aset", "Stok"), section) { section = it } }
                if (section == 0) {
                    AssetListScreen(onOpen = { nav.navigate("asset/$it") }, onAdd = { nav.navigate("asset-form") }, topBar = header)
                } else {
                    StockListScreen(onOpen = { nav.navigate("stock/$it") }, onAdd = { nav.navigate("stock-form") }, topBar = header)
                }
            }
            composable("finance") {
                FinanceScreen(
                    section = financeSection,
                    onSection = { financeSection = it },
                    onOpenTransaction = { nav.navigate("tx/$it") },
                    onOpenBill = { nav.navigate("bill/$it") },
                    onAddBill = { nav.navigate("bill-form") },
                    onOpenWallet = { nav.navigate("wallet/$it") },
                    onAddWallet = { nav.navigate("wallet-form") },
                    onOpenCategoryMonth = { cat, month -> nav.navigate("category-month/$cat/$month") },
                    onOpenReport = { nav.navigate("report/$it") },
                    onOpenImport = { nav.navigate("import/review") },
                )
            }
            composable("ai") {
                AiScreen(onBack = { nav.popBackStack() }, onOpenSettings = { nav.openTab("settings") })
            }
            composable("settings") {
                SettingsScreen(
                    onSignIn = { nav.navigate("signin") },
                    onJoin = { nav.navigate("join") },
                    onInvite = { nav.navigate("invite") },
                    onCategories = { nav.navigate("categories") },
                    onImport = { nav.navigate("import/settings") },
                )
            }
            composable("signin") { SignInScreen(onDone = { nav.popBackStack() }) }
            composable("invite") { InviteScreen(onBack = { nav.popBackStack() }) }
            composable("join") { JoinScreen(onDone = { nav.popBackStack() }) }
            composable("categories") { CategoriesScreen(onBack = { nav.popBackStack() }) }
            composable("import/settings") {
                ImportSettingsScreen(onBack = { nav.popBackStack() }, onOpenSamples = { nav.navigate("import/samples") })
            }
            composable("import/samples") { ImportSamplesScreen(onBack = { nav.popBackStack() }) }
            composable("import/review") {
                ImportReviewScreen(onBack = { nav.popBackStack() }, onOpenRow = { quickAdd = IMPORT_TX + it })
            }
            composable("report/{month}") { e ->
                ReportScreen(
                    month = java.time.YearMonth.parse(e.arguments!!.getString("month")!!),
                    onBack = { nav.popBackStack() },
                    onOpenCategory = { cat, month -> nav.navigate("category-month/$cat/$month") },
                )
            }
            composable("category-month/{categoryId}/{month}") { e ->
                CategoryTransactionsScreen(
                    categoryId = e.arguments!!.getString("categoryId")!!,
                    month = java.time.YearMonth.parse(e.arguments!!.getString("month")!!),
                    onBack = { nav.popBackStack() },
                    onOpen = { nav.navigate("tx/$it") },
                )
            }
            composable("tx/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                TransactionDetailScreen(
                    id = e.arguments!!.getString("id")!!,
                    onBack = { nav.popBackStack() },
                    onEdit = { quickAdd = "$it" },
                    onOpenSource = { type, refId -> nav.openItem(type, refId) },
                )
            }
            composable("wallet/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                val id = e.arguments!!.getString("id")!!
                WalletDetailScreen(id = id, onBack = { nav.popBackStack() }, onEdit = { nav.navigate("wallet-form?id=$it") }, onOpenTransaction = { nav.navigate("tx/$it") })
            }
            composable("wallet-form?id={id}", arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true })) { e ->
                WalletFormScreen(id = e.arguments?.getString("id"), onBack = { nav.popBackStack() })
            }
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

    quickAdd?.let { target ->
        QuickAddSheet(
            session = target,
            editId = target.takeIf { !it.startsWith(NEW_TX) && !it.startsWith(IMPORT_TX) },
            importId = target.takeIf { it.startsWith(IMPORT_TX) }?.removePrefix(IMPORT_TX),
            // Only close this session: a slow save must not close a sheet opened after it.
            onDismiss = { if (quickAdd == target) quickAdd = null },
            onSaved = { if (quickAdd == target) quickAdd = null },
        )
    }
}

/** Tab icon, with a count badge when notification imports wait for review. */
@Composable
private fun TabIcon(tab: Tab, badge: Int) {
    if (badge > 0) {
        androidx.compose.material3.BadgedBox(badge = { androidx.compose.material3.Badge { androidx.compose.material3.Text("$badge") } }) {
            Icon(tab.icon, contentDescription = null)
        }
    } else {
        Icon(tab.icon, contentDescription = null)
    }
}
