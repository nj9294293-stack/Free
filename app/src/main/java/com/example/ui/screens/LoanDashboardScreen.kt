package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.InstallmentEntity
import com.example.data.local.LoanEntity
import com.example.domain.LoanFilter
import com.example.domain.LoanUiItem
import com.example.domain.MonthlySummary
import com.example.ui.components.AddEditLoanSheet
import com.example.ui.components.BackupRestoreSheet
import com.example.ui.components.ForecastMonthCard
import com.example.ui.components.LoanCard
import com.example.ui.components.MonthlyDueInstallmentRow
import com.example.ui.components.MonthlySummaryBanner
import com.example.ui.components.ProfileSwitcherBar
import com.example.ui.components.RenameProfilesDialog
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.viewmodel.LoanTrackerViewModel
import com.example.ui.viewmodel.LoanUiEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Primary Home/Dashboard screen for EMI Ledger, hosting:
 * - Tab 0 (`Dashboard`): Interactive month switcher banner, exact list of installments
 *   due in that selected month, loan status filters, and Loan Cards.
 * - Tab 1 (`Forecast`): Expandable month-by-month overview of all scheduled Fixed &
 *   Custom/Variable EMIs grouped by Month & Year.
 * - Full-screen navigation into `LoanDetailsScreen` when tapping any loan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDashboardScreen(
    viewModel: LoanTrackerViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTabIndex by remember { mutableIntStateOf(0) } // 0 = Dashboard, 1 = Forecast
    var expandedForecastMonths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedLoanId by remember { mutableStateOf<Long?>(null) }
    var showAddEditSheet by remember { mutableStateOf(false) }
    var editingLoan by remember { mutableStateOf<LoanEntity?>(null) }
    var editingInstallments by remember { mutableStateOf<List<InstallmentEntity>>(emptyList()) }
    var loanPendingDelete by remember { mutableStateOf<LoanEntity?>(null) }
    var showBackupSheet by remember { mutableStateOf(false) }
    var showRenameProfilesDialog by remember { mutableStateOf(false) }
    var pendingImportReplaceMode by remember { mutableStateOf(false) }

    // Automatically refresh active calendar month when returning to the app
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshCurrentMonth()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // SAF launcher for exporting JSON backup
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                runCatching {
                    val (jsonContent, count) = viewModel.generateJsonBackup()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                            it.write(jsonContent)
                        } ?: error("Unable to open destination file.")
                    }
                    viewModel.notifyExportSuccess(count)
                }.onFailure { err ->
                    viewModel.notifyError(err.message ?: "Export failed.")
                }
            }
        }
    }

    // SAF launcher for exporting CSV spreadsheet
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                runCatching {
                    val (csvContent, count) = viewModel.generateCsvBackup()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                            it.write(csvContent)
                        } ?: error("Unable to open destination file.")
                    }
                    viewModel.notifyExportSuccess(count)
                }.onFailure { err ->
                    viewModel.notifyError(err.message ?: "Export failed.")
                }
            }
        }
    }

    // SAF launcher for importing JSON or CSV backup
    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val replace = pendingImportReplaceMode
            coroutineScope.launch {
                runCatching {
                    val text = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                            it.readText()
                        } ?: error("Unable to read selected file.")
                    }
                    viewModel.importBackupContent(text, replaceExisting = replace)
                }.onFailure { err ->
                    viewModel.notifyError(err.message ?: "Import failed.")
                }
            }
        }
    }

    // Collect one-shot events for Snackbars (with Undo action on Mark Paid)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            when (event) {
                is LoanUiEvent.MarkedPaid -> {
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(
                            R.string.snackbar_marked_paid,
                            event.loanName,
                            event.dueLabel
                        ),
                        actionLabel = context.getString(R.string.snackbar_undo),
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoInstallmentPaid(event.loanName, event.installment)
                    }
                }

                is LoanUiEvent.MarkedPending -> {
                    snackbarHostState.showSnackbar(
                        message = context.getString(
                            R.string.snackbar_marked_pending,
                            "${event.loanName} #${event.installmentNumber}"
                        ),
                        duration = SnackbarDuration.Short
                    )
                }

                is LoanUiEvent.InstallmentUpdated -> {
                    snackbarHostState.showSnackbar(
                        message = context.getString(
                            R.string.snackbar_installment_updated,
                            event.installmentNumber
                        ),
                        duration = SnackbarDuration.Short
                    )
                }

                LoanUiEvent.ProfilesRenamed -> {
                    snackbarHostState.showSnackbar(
                        message = context.getString(R.string.snackbar_profiles_renamed),
                        duration = SnackbarDuration.Short
                    )
                }

                LoanUiEvent.LoanSaved -> {
                    snackbarHostState.showSnackbar(
                        message = context.getString(R.string.snackbar_loan_saved),
                        duration = SnackbarDuration.Short
                    )
                }

                LoanUiEvent.LoanUpdated -> {
                    snackbarHostState.showSnackbar(
                        message = context.getString(R.string.snackbar_loan_updated),
                        duration = SnackbarDuration.Short
                    )
                }

                LoanUiEvent.LoanDeleted -> {
                    snackbarHostState.showSnackbar(
                        message = context.getString(R.string.snackbar_loan_deleted),
                        duration = SnackbarDuration.Short
                    )
                }

                is LoanUiEvent.ExportSuccess -> {
                    snackbarHostState.showSnackbar(
                        message = context.getString(R.string.backup_export_success, event.count),
                        duration = SnackbarDuration.Short
                    )
                }

                is LoanUiEvent.ImportSuccess -> {
                    snackbarHostState.showSnackbar(
                        message = context.getString(R.string.backup_import_success, event.count),
                        duration = SnackbarDuration.Short
                    )
                }

                is LoanUiEvent.ErrorMessage -> {
                    snackbarHostState.showSnackbar(
                        message = context.getString(R.string.backup_error_failed, event.reason),
                        duration = SnackbarDuration.Long
                    )
                }
            }
        }
    }

    val selectedLoanItem = selectedLoanId?.let { id ->
        uiState.allLoansEveryProfile.firstOrNull { it.entity.id == id }
    }

    if (selectedLoanItem != null) {
        LoanDetailsScreen(
            item = selectedLoanItem,
            currentYearMonth = uiState.todayYearMonth,
            snackbarHostState = snackbarHostState,
            onBack = { selectedLoanId = null },
            onEditLoan = {
                editingLoan = selectedLoanItem.entity
                editingInstallments = selectedLoanItem.installments
                showAddEditSheet = true
            },
            onDeleteLoan = {
                loanPendingDelete = selectedLoanItem.entity
            },
            onToggleInstallmentPaid = { installment ->
                viewModel.toggleInstallmentPaid(selectedLoanItem.entity.name, installment)
            },
            onSaveEditedInstallment = { updated ->
                viewModel.updateSingleInstallment(updated)
            },
            modifier = modifier
        )
    } else {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.app_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showBackupSheet = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Backup,
                                contentDescription = stringResource(R.string.cd_backup_restore),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = {
                        editingLoan = null
                        editingInstallments = emptyList()
                        showAddEditSheet = true
                    },
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.action_add_loan),
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("add_loan_fab")
                )
            }
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                val isWideLayout = maxWidth >= 680.dp

                if (uiState.isLoading) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 920.dp)
                    ) {
                        // Top Profile Switcher: [ Profile 1 ] [ Profile 2 ] [ All ] + Edit
                        ProfileSwitcherBar(
                            profiles = uiState.profiles,
                            selectedProfileId = uiState.selectedProfileId,
                            onSelectProfile = viewModel::selectProfile,
                            onRenameProfilesClick = { showRenameProfilesDialog = true }
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // Segmented View Switcher: Dashboard | Forecast
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            SegmentedButton(
                                selected = activeTabIndex == 0,
                                onClick = { activeTabIndex = 0 },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Dashboard,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("tab_dashboard")
                            ) {
                                Text(stringResource(R.string.tab_overview))
                            }
                            SegmentedButton(
                                selected = activeTabIndex == 1,
                                onClick = { activeTabIndex = 1 },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("tab_forecast")
                            ) {
                                Text(
                                    text = if (uiState.monthlyForecast.isNotEmpty()) {
                                        "${stringResource(R.string.tab_forecast)} (${uiState.monthlyForecast.size})"
                                    } else {
                                        stringResource(R.string.tab_forecast)
                                    }
                                )
                            }
                        }

                        if (activeTabIndex == 0) {
                            // DASHBOARD TAB
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 8.dp,
                                    bottom = 96.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // 1. Interactive Month Switcher Summary Banner
                                item(key = "summary_banner") {
                                    MonthlySummaryBanner(
                                        summary = uiState.summary,
                                        isViewingCurrentMonth = uiState.isViewingCurrentMonth,
                                        onPreviousMonth = viewModel::selectPreviousMonth,
                                        onNextMonth = viewModel::selectNextMonth,
                                        onJumpToToday = viewModel::jumpToCurrentMonth
                                    )
                                }

                                // 2. Exact Installments Due in Selected Month
                                if (uiState.allLoans.isNotEmpty()) {
                                    item(key = "selected_month_dues_header") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    R.string.selected_month_dues_heading,
                                                    uiState.summary.monthLabel,
                                                    uiState.selectedMonthEntries.size
                                                ),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                            if (uiState.monthlyForecast.isNotEmpty()) {
                                                TextButton(
                                                    onClick = { activeTabIndex = 1 },
                                                    modifier = Modifier.testTag("see_all_forecast_button")
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.forecast_title),
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (uiState.selectedMonthEntries.isEmpty()) {
                                        item(key = "selected_month_empty") {
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                                border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("selected_month_empty_card")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 16.dp, vertical = 16.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.EventBusy,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(28.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Column {
                                                        Text(
                                                            text = stringResource(
                                                                R.string.selected_month_no_dues,
                                                                uiState.summary.monthLabel
                                                            ),
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = stringResource(R.string.selected_month_no_dues_hint),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        items(
                                            items = uiState.selectedMonthEntries,
                                            key = { "due_${it.installment.id}" }
                                        ) { entry ->
                                            MonthlyDueInstallmentRow(
                                                entry = entry,
                                                showProfileBadge = uiState.isAllProfilesSelected,
                                                onTogglePaid = {
                                                    viewModel.toggleInstallmentPaid(
                                                        entry.loanName,
                                                        entry.installment
                                                    )
                                                },
                                                onOpenLoanDetails = { selectedLoanId = entry.loanId }
                                            )
                                        }
                                    }
                                }

                                // 3. Loan Filter Chip Bar
                                item(key = "filter_bar") {
                                    FilterChipsRow(
                                        selectedFilter = uiState.selectedFilter,
                                        summary = uiState.summary,
                                        onSelectFilter = viewModel::selectFilter
                                    )
                                }

                                // 4. Loan List or Empty State
                                if (uiState.visibleLoans.isEmpty()) {
                                    item(key = "empty_state") {
                                        EmptyLoansState(
                                            filter = uiState.selectedFilter,
                                            hasAnyLoans = uiState.allLoans.isNotEmpty(),
                                            onAddLoanClick = {
                                                editingLoan = null
                                                editingInstallments = emptyList()
                                                showAddEditSheet = true
                                            }
                                        )
                                    }
                                } else if (isWideLayout) {
                                    val rows = uiState.visibleLoans.chunked(2)
                                    items(
                                        items = rows,
                                        key = { pair -> pair.joinToString("_") { it.entity.id.toString() } }
                                    ) { rowItems ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .animateItem(),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            rowItems.forEach { item ->
                                                LoanCard(
                                                    item = item,
                                                    showProfileBadge = uiState.isAllProfilesSelected,
                                                    onOpenDetails = { selectedLoanId = item.entity.id },
                                                    onMarkInstallmentPaid = { inst ->
                                                        viewModel.markInstallmentPaid(item.entity.name, inst)
                                                    },
                                                    onUndoInstallmentPaid = { inst ->
                                                        viewModel.undoInstallmentPaid(item.entity.name, inst)
                                                    },
                                                    onEdit = {
                                                        editingLoan = item.entity
                                                        editingInstallments = item.installments
                                                        showAddEditSheet = true
                                                    },
                                                    onDelete = { loanPendingDelete = item.entity },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            if (rowItems.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                } else {
                                    items(
                                        items = uiState.visibleLoans,
                                        key = { it.entity.id }
                                    ) { item: LoanUiItem ->
                                        LoanCard(
                                            item = item,
                                            showProfileBadge = uiState.isAllProfilesSelected,
                                            onOpenDetails = { selectedLoanId = item.entity.id },
                                            onMarkInstallmentPaid = { inst ->
                                                viewModel.markInstallmentPaid(item.entity.name, inst)
                                            },
                                            onUndoInstallmentPaid = { inst ->
                                                viewModel.undoInstallmentPaid(item.entity.name, inst)
                                            },
                                            onEdit = {
                                                editingLoan = item.entity
                                                editingInstallments = item.installments
                                                showAddEditSheet = true
                                            },
                                            onDelete = { loanPendingDelete = item.entity },
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }
                            }
                        } else {
                            // MONTHLY FORECAST TAB
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 8.dp,
                                    bottom = 96.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item(key = "forecast_header") {
                                    Column(modifier = Modifier.padding(horizontal = 2.dp)) {
                                        Text(
                                            text = stringResource(R.string.forecast_title),
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.forecast_subtitle),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (uiState.monthlyForecast.isEmpty()) {
                                    item(key = "forecast_empty") {
                                        Surface(
                                            shape = RoundedCornerShape(22.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("forecast_empty_card")
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CalendarMonth,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(44.dp)
                                                )
                                                Spacer(modifier = Modifier.height(12.dp))
                                                Text(
                                                    text = stringResource(R.string.forecast_empty_title),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    textAlign = TextAlign.Center
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = stringResource(R.string.forecast_empty_subtitle),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    items(
                                        items = uiState.monthlyForecast,
                                        key = { it.yearMonth }
                                    ) { group ->
                                        val isExpanded = group.yearMonth in expandedForecastMonths
                                        ForecastMonthCard(
                                            group = group,
                                            isCurrentMonth = group.yearMonth == uiState.todayYearMonth,
                                            isExpanded = isExpanded,
                                            showProfileBadge = uiState.isAllProfilesSelected,
                                            onToggleExpand = {
                                                expandedForecastMonths = if (isExpanded) {
                                                    expandedForecastMonths - group.yearMonth
                                                } else {
                                                    expandedForecastMonths + group.yearMonth
                                                }
                                            },
                                            onOpenMonthInDashboard = {
                                                viewModel.selectMonth(group.yearMonth)
                                                activeTabIndex = 0
                                            },
                                            onToggleInstallmentPaid = { entry ->
                                                viewModel.toggleInstallmentPaid(
                                                    entry.loanName,
                                                    entry.installment
                                                )
                                            },
                                            onOpenLoanDetails = { loanId ->
                                                selectedLoanId = loanId
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add / Edit Loan Bottom Sheet
    if (showAddEditSheet) {
        AddEditLoanSheet(
            existingLoan = editingLoan,
            existingInstallments = editingInstallments,
            profiles = uiState.profiles,
            defaultProfileId = uiState.defaultNewLoanProfileId,
            onDismiss = {
                showAddEditSheet = false
                editingLoan = null
                editingInstallments = emptyList()
            },
            onSave = { input ->
                viewModel.saveLoan(input)
                showAddEditSheet = false
                editingLoan = null
                editingInstallments = emptyList()
            },
            onRequestDelete = { loan ->
                showAddEditSheet = false
                editingLoan = null
                editingInstallments = emptyList()
                loanPendingDelete = loan
            }
        )
    }

    // Delete Confirmation Dialog
    val deleteTarget = loanPendingDelete
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { loanPendingDelete = null },
            title = { Text(stringResource(R.string.delete_dialog_title)) },
            text = {
                Text(stringResource(R.string.delete_dialog_message, deleteTarget.name))
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (selectedLoanId == deleteTarget.id) {
                            selectedLoanId = null
                        }
                        viewModel.deleteLoan(deleteTarget)
                        loanPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { loanPendingDelete = null }) {
                    Text(stringResource(R.string.form_cancel))
                }
            }
        )
    }

    // Backup & Restore Bottom Sheet
    if (showBackupSheet) {
        BackupRestoreSheet(
            loanCount = uiState.allLoansEveryProfile.size,
            onDismiss = { showBackupSheet = false },
            onExportJson = {
                showBackupSheet = false
                val fileName = "emi_ledger_backup_${uiState.todayYearMonth}.json"
                exportJsonLauncher.launch(fileName)
            },
            onExportCsv = {
                showBackupSheet = false
                val fileName = "emi_ledger_loans_${uiState.todayYearMonth}.csv"
                exportCsvLauncher.launch(fileName)
            },
            onImportFile = { replaceExisting ->
                showBackupSheet = false
                pendingImportReplaceMode = replaceExisting
                importFileLauncher.launch(
                    arrayOf(
                        "application/json",
                        "text/csv",
                        "text/comma-separated-values",
                        "text/plain",
                        "*/*"
                    )
                )
            }
        )
    }

    // Rename Profiles Dialog
    if (showRenameProfilesDialog) {
        RenameProfilesDialog(
            profiles = uiState.profiles,
            onDismiss = { showRenameProfilesDialog = false },
            onSave = { p1, p2 ->
                viewModel.renameProfiles(p1, p2)
                showRenameProfilesDialog = false
            }
        )
    }
}

@Composable
private fun FilterChipsRow(
    selectedFilter: LoanFilter,
    summary: MonthlySummary,
    onSelectFilter: (LoanFilter) -> Unit
) {
    val chips = listOf(
        Triple(LoanFilter.ALL, "${stringResource(R.string.filter_all)} (${summary.totalLoanCount})", "filter_all"),
        Triple(LoanFilter.PENDING_THIS_MONTH, "${stringResource(R.string.filter_pending)} (${summary.pendingCount})", "filter_pending"),
        Triple(LoanFilter.PAID_THIS_MONTH, "${stringResource(R.string.filter_paid)} (${summary.paidThisMonthCount})", "filter_paid"),
        Triple(LoanFilter.COMPLETED, "${stringResource(R.string.filter_completed)} (${summary.completedLoanCount})", "filter_completed")
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        chips.forEach { (filter, label, tag) ->
            val selected = selectedFilter == filter
            FilterChip(
                selected = selected,
                onClick = { onSelectFilter(filter) },
                label = {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag(tag)
            )
        }
    }
}

@Composable
private fun EmptyLoansState(
    filter: LoanFilter,
    hasAnyLoans: Boolean,
    onAddLoanClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .testTag("empty_state_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!hasAnyLoans) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_loans_1797312393883),
                    contentDescription = stringResource(R.string.cd_empty_illustration),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 210.dp, height = 156.dp)
                        .clip(RoundedCornerShape(18.dp))
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.empty_all_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.empty_all_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onAddLoanClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("empty_add_loan_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_add_loan))
                }
            } else {
                val (icon, titleRes, subtitleRes) = when (filter) {
                    LoanFilter.PENDING_THIS_MONTH -> Triple(
                        Icons.Rounded.CheckCircleOutline,
                        R.string.empty_pending_title,
                        R.string.empty_pending_subtitle
                    )
                    LoanFilter.PAID_THIS_MONTH -> Triple(
                        Icons.Rounded.Schedule,
                        R.string.empty_paid_title,
                        R.string.empty_paid_subtitle
                    )
                    LoanFilter.COMPLETED -> Triple(
                        Icons.Rounded.EmojiEvents,
                        R.string.empty_completed_title,
                        R.string.empty_completed_subtitle
                    )
                    LoanFilter.ALL -> Triple(
                        Icons.Rounded.Schedule,
                        R.string.empty_all_title,
                        R.string.empty_all_subtitle
                    )
                }

                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(subtitleRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
