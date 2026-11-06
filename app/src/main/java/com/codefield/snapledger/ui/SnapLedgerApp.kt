package com.codefield.snapledger.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.codefield.snapledger.R
import com.codefield.snapledger.logic.BudgetLevel
import com.codefield.snapledger.logic.LocationPolicy
import com.codefield.snapledger.logic.MonthlyReview
import com.codefield.snapledger.model.Entry
import com.codefield.snapledger.model.Money
import com.codefield.snapledger.ui.common.formatMoney
import com.codefield.snapledger.ui.common.rememberLocationAccess
import com.codefield.snapledger.logic.MonthlyStats
import com.codefield.snapledger.ui.ledger.ImportDialog
import com.codefield.snapledger.ui.ledger.LedgerScreen
import com.codefield.snapledger.ui.map.MapScreen
import com.codefield.snapledger.ui.review.ReviewScreen
import com.codefield.snapledger.ui.review.StoryScreen
import com.codefield.snapledger.ui.settings.SettingsScreen
import com.codefield.snapledger.ui.stats.StatsScreen
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.launch

object Routes {
    const val LEDGER = "ledger"
    const val STATS = "stats"
    const val REVIEW = "review"
    const val MAP = "map"
    const val SETTINGS = "settings"
    const val REVIEW_STORY = "review_story/{month}"

    fun reviewStory(month: YearMonth) = "review_story/$month"
}

enum class TopLevel(val route: String, @param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    Ledger(Routes.LEDGER, R.string.tab_ledger, R.drawable.ic_tab_ledger),
    Stats(Routes.STATS, R.string.tab_stats, R.drawable.ic_tab_stats),
    Review(Routes.REVIEW, R.string.tab_review, R.drawable.ic_tab_review),
    Map(Routes.MAP, R.string.tab_map, R.drawable.ic_tab_map),
}

private const val MAX_PICK = 20

@Composable
fun SnapLedgerApp(viewModel: LedgerViewModel = viewModel(factory = LedgerViewModel.Factory)) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = TopLevel.entries.any { it.route == currentRoute }

    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val rates by viewModel.rates.collectAsStateWithLifecycle()
    val homeCurrency by viewModel.homeCurrency.collectAsStateWithLifecycle()
    val rateStatus by viewModel.rateStatus.collectAsStateWithLifecycle()
    val reviewReminder by viewModel.reviewReminder.collectAsStateWithLifecycle()
    val openReview by viewModel.openReview.collectAsStateWithLifecycle()
    val recordLocation by viewModel.recordLocation.collectAsStateWithLifecycle()
    val budget by viewModel.budget.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val summary = remember(entries, rates, homeCurrency) {
        entries?.let { MonthlyStats.summarize(it, YearMonth.now(zone), homeCurrency, rates, zone) }
    }
    val budgetInHome = remember(budget, homeCurrency, rates) { viewModel.budgetInHome() }

    val location = rememberLocationAccess()
    val askLocationThen: (List<Entry>, () -> Unit) -> Unit = { list, save ->
        val now = System.currentTimeMillis()
        if (viewModel.shouldAskLocation && list.any { it.id == 0L && LocationPolicy.shouldAttach(it.time, now) }) {
            viewModel.locationAsked()
            location.request { save() }
        } else {
            save()
        }
    }

    LifecycleStartEffect(viewModel) {
        viewModel.refreshRates()
        onStopOrDispose { }
    }

    var ledgerDialog by rememberSaveable { mutableStateOf<Long?>(null) }
    val importQueue by viewModel.imports.collectAsStateWithLifecycle()
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
        viewModel.importImages(uris)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            scope.launch {
                when (message) {
                    LedgerMessage.Saved -> snackbarHostState.showSnackbar(resources.getString(R.string.msg_saved))
                    is LedgerMessage.SavedSeveral ->
                        snackbarHostState.showSnackbar(resources.getQuantityString(R.plurals.msg_saved_several, message.count, message.count))
                    is LedgerMessage.Deleted -> {
                        val result = snackbarHostState.showSnackbar(
                            message = resources.getString(R.string.msg_deleted),
                            actionLabel = resources.getString(R.string.undo),
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) viewModel.restore(message.entry)
                    }
                    LedgerMessage.ImageFailed -> snackbarHostState.showSnackbar(resources.getString(R.string.msg_image_failed))
                    LedgerMessage.DemoFilled -> snackbarHostState.showSnackbar(resources.getString(R.string.msg_demo_filled))
                    is LedgerMessage.Exported ->
                        snackbarHostState.showSnackbar(resources.getQuantityString(R.plurals.msg_exported, message.count, message.count))
                    LedgerMessage.ExportFailed -> snackbarHostState.showSnackbar(resources.getString(R.string.msg_export_failed))
                    is LedgerMessage.Budget -> snackbarHostState.showSnackbar(
                        message = when (message.level) {
                            BudgetLevel.WARNING ->
                                resources.getString(R.string.msg_budget_warning, formatMoney(message.spent), formatMoney(message.budget))
                            BudgetLevel.OVER -> resources.getString(
                                R.string.msg_budget_over,
                                formatMoney(Money(message.spent.minor - message.budget.minor, message.budget.currency)),
                            )
                        },
                        duration = SnackbarDuration.Long,
                    )
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (currentRoute == Routes.LEDGER) {
                AddButtons(
                    onScan = { pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onAdd = { ledgerDialog = 0L },
                )
            }
        },
        bottomBar = {
            if (showBottomBar) {
                BottomBar(currentRoute = currentRoute, navController = navController)
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.LEDGER,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.LEDGER) {
                LedgerScreen(
                    entries = entries,
                    summary = summary,
                    homeCurrency = homeCurrency,
                    rates = rates,
                    budget = budgetInHome,
                    zone = zone,
                    dialogFor = ledgerDialog,
                    onDialogFor = { ledgerDialog = it },
                    onSave = { entry -> askLocationThen(listOf(entry)) { viewModel.save(entry) } },
                    onDelete = viewModel::delete,
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    imageFor = viewModel::imageFile,
                )
            }
            composable(Routes.STATS) { StatsScreen(entries = entries, rates = rates, homeCurrency = homeCurrency, zone = zone) }
            composable(Routes.REVIEW) {
                ReviewScreen(
                    entries = entries,
                    rates = rates,
                    homeCurrency = homeCurrency,
                    zone = zone,
                    reminderOn = reviewReminder,
                    onOpenStory = { navController.navigate(Routes.reviewStory(it)) },
                )
            }
            composable(Routes.REVIEW_STORY) { backStackEntry ->
                val month = backStackEntry.arguments?.getString("month")
                    ?.let { runCatching { YearMonth.parse(it) }.getOrNull() } ?: YearMonth.now(zone)
                StoryScreen(
                    month = month,
                    entries = entries,
                    rates = rates,
                    homeCurrency = homeCurrency,
                    zone = zone,
                    onClose = { navController.popBackStack() },
                    onShare = { bitmap ->
                        scope.launch {
                            val title = resources.getString(R.string.review_share_title)
                            context.startActivity(viewModel.shareImage(bitmap, "review-$month", title))
                        }
                    },
                )
            }
            composable(Routes.MAP) { MapScreen(entries = entries, rates = rates, homeCurrency = homeCurrency, zone = zone) }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    homeCurrency = homeCurrency,
                    onHomeCurrency = viewModel::setHomeCurrency,
                    rates = rates,
                    rateStatus = rateStatus,
                    onUpdateRates = { viewModel.refreshRates(force = true) },
                    reviewReminder = reviewReminder,
                    onReviewReminder = viewModel::setReviewReminder,
                    debug = viewModel.debuggable,
                    onTestReminder = {
                        val today = LocalDate.now(zone)
                        viewModel.sendTestReminder(entries?.let { MonthlyReview.defaultMonth(it, today, zone) } ?: YearMonth.from(today))
                    },
                    recordLocation = recordLocation,
                    onRecordLocation = viewModel::setRecordLocation,
                    budget = budget,
                    onBudget = viewModel::setBudget,
                    entryCount = entries?.size ?: 0,
                    onExport = viewModel::exportCsv,
                    onFillDemo = viewModel::fillDemoData,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }

    LaunchedEffect(openReview) {
        val month = openReview ?: return@LaunchedEffect
        navController.navigate(Routes.reviewStory(month))
        viewModel.reviewOpened()
    }

    ImportDialog(
        queue = importQueue,
        entries = entries.orEmpty(),
        defaultCurrency = homeCurrency,
        zone = zone,
        imageFor = viewModel::imageFile,
        onConfirm = { entry -> askLocationThen(listOf(entry)) { viewModel.confirmImport(entry) } },
        onConfirmItems = { items -> askLocationThen(items) { viewModel.confirmImportItems(items) } },
        onSelectItems = viewModel::selectImportItems,
        onEditItem = viewModel::editImportItem,
        onSkip = viewModel::skipImport,
    )
}

@Composable
private fun AddButtons(onScan: () -> Unit, onAdd: () -> Unit) {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val addLabel = stringResource(R.string.add_manually)
        SmallFloatingActionButton(
            onClick = onAdd,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.clearAndSetSemantics { contentDescription = addLabel },
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null)
        }
        val scanLabel = stringResource(R.string.import_screenshot)
        ExtendedFloatingActionButton(
            onClick = onScan,
            icon = { Icon(painterResource(R.drawable.ic_scan), contentDescription = scanLabel) },
            text = { Text(scanLabel) },
        )
    }
}

@Composable
private fun BottomBar(currentRoute: String?, navController: NavHostController) {
    NavigationBar {
        TopLevel.entries.forEach { destination ->
            val label = stringResource(destination.label)
            NavigationBarItem(
                selected = currentRoute == destination.route,
                onClick = {
                    navController.navigate(destination.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(painterResource(destination.icon), contentDescription = null) },
                label = { Text(label) },
            )
        }
    }
}
