package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pdf.PdfReportResult
import com.example.ui.AppScreen
import com.example.ui.HomeTab
import com.example.ui.MainViewModel
import com.example.ui.screens.AddEditPaymentScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SmartParseScreen
import com.example.ui.screens.TransactionDetailsScreen
import com.example.ui.theme.MyMoneyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as MyMoneyApplication
        setContent {
            MyMoneyTheme {
                val vm: MainViewModel = viewModel(factory = MainViewModel.factory(app.repository))
                MyMoneyApp(viewModel = vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyMoneyApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    fun sharePdf(result: PdfReportResult) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            result.file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "My Money Payment Report")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share PDF Report"))
    }

    Crossfade(
        targetState = state.currentScreen,
        label = "screen_transition"
    ) { screen ->
        when (screen) {
            is AppScreen.Details -> {
                TransactionDetailsScreen(
                    transaction = state.selectedTransaction,
                    categories = state.categories,
                    onBack = { viewModel.navigateBack() },
                    onEdit = { tx -> viewModel.openEditPayment(tx) },
                    onDelete = { id -> viewModel.deleteTransaction(id) },
                    onStatusChange = { id, status -> viewModel.updateTransactionStatus(id, status) }
                )
            }

            is AppScreen.AddEdit -> {
                AddEditPaymentScreen(
                    editTransactionId = screen.editTransactionId,
                    prefill = screen.prefill,
                    initialWarnings = screen.prefillWarnings,
                    categories = state.categories,
                    onBack = { viewModel.navigateBack() },
                    onSave = { entity, allowDup, cb ->
                        viewModel.saveTransaction(entity, allowDup, cb)
                    }
                )
            }

            AppScreen.Home -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Row(modifier = Modifier.fillMaxSize()) {
                        if (useRail) {
                            NavigationRail(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .windowInsetsPadding(WindowInsets.safeDrawing),
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                HomeTab.entries.forEach { tab ->
                                    val selected = state.currentTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}"),
                                        icon = {
                                            Icon(
                                                imageVector = tabIcon(tab, selected),
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) }
                                    )
                                }
                            }
                        }

                        Scaffold(
                            modifier = Modifier.weight(1f),
                            containerColor = MaterialTheme.colorScheme.background,
                            contentWindowInsets = WindowInsets.safeDrawing,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            topBar = {
                                TopAppBar(
                                    title = {
                                        Text(
                                            text = when (state.currentTab) {
                                                HomeTab.HISTORY -> "My Money"
                                                HomeTab.PARSE -> "Smart Parse"
                                                HomeTab.REPORTS -> "Reports & Audit"
                                            },
                                            style = MaterialTheme.typography.headlineSmall
                                        )
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.background
                                    )
                                )
                            },
                            bottomBar = {
                                if (!useRail) {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 2.dp
                                    ) {
                                        HomeTab.entries.forEach { tab ->
                                            val selected = state.currentTab == tab
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { viewModel.selectTab(tab) },
                                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                                icon = {
                                                    Icon(
                                                        imageVector = tabIcon(tab, selected),
                                                        contentDescription = tab.label
                                                    )
                                                },
                                                label = { Text(tab.label) }
                                            )
                                        }
                                    }
                                }
                            },
                            floatingActionButton = {
                                if (state.currentTab == HomeTab.HISTORY) {
                                    ExtendedFloatingActionButton(
                                        onClick = { viewModel.openAddPayment() },
                                        modifier = Modifier.testTag("fab_add_payment"),
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        icon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Add,
                                                contentDescription = "Add Payment"
                                            )
                                        },
                                        text = { Text("Add Payment") }
                                    )
                                }
                            }
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                val contentModifier = Modifier.widthIn(max = 760.dp)
                                when (state.currentTab) {
                                    HomeTab.HISTORY -> HistoryScreen(
                                        state = state,
                                        onSearchChange = viewModel::updateSearchQuery,
                                        onFilterSelect = viewModel::selectFilter,
                                        onTransactionClick = { tx -> viewModel.openDetails(tx.id) },
                                        onAddClick = { viewModel.openAddPayment() },
                                        onLoadScenarios = viewModel::importAllTestScenarios,
                                        onExportPdf = {
                                            viewModel.exportPdfReport(
                                                context = context,
                                                onlyFiltered = false,
                                                onReady = { res -> sharePdf(res) }
                                            )
                                        },
                                        modifier = contentModifier
                                    )

                                    HomeTab.PARSE -> SmartParseScreen(
                                        state = state,
                                        onInputChange = viewModel::updateParserInput,
                                        onSourceChange = viewModel::updateParserSource,
                                        onParseClick = viewModel::parseCurrentInput,
                                        onReviewAndSave = viewModel::reviewParsedInAddScreen,
                                        onLoadScenario = viewModel::loadScenarioIntoParser,
                                        onImportAllScenarios = {
                                            viewModel.importAllTestScenarios()
                                            viewModel.selectTab(HomeTab.HISTORY)
                                        },
                                        modifier = contentModifier
                                    )

                                    HomeTab.REPORTS -> ReportsScreen(
                                        state = state,
                                        onExportAllPdf = {
                                            viewModel.exportPdfReport(
                                                context = context,
                                                onlyFiltered = false,
                                                onReady = { res -> sharePdf(res) }
                                            )
                                        },
                                        onExportFilteredPdf = {
                                            viewModel.exportPdfReport(
                                                context = context,
                                                onlyFiltered = true,
                                                onReady = { res -> sharePdf(res) }
                                            )
                                        },
                                        onSharePdf = ::sharePdf,
                                        onOpenFilter = { filter ->
                                            viewModel.selectFilter(filter)
                                            viewModel.selectTab(HomeTab.HISTORY)
                                        },
                                        modifier = contentModifier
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

private fun tabIcon(tab: HomeTab, selected: Boolean) = when (tab) {
    HomeTab.HISTORY -> if (selected) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong
    HomeTab.PARSE -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
    HomeTab.REPORTS -> if (selected) Icons.Filled.Assessment else Icons.Outlined.Assessment
}
