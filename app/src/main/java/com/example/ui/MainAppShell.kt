package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.signOutUser
import com.example.data.BoreholeRecord
import com.example.data.BoreholeRepository
import com.example.export.ExcelExporter
import com.example.ui.components.BoreholeEditorSheet
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.RecordsScreen
import com.example.ui.screens.ScanScreen
import kotlinx.coroutines.launch

enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    SCAN(R.string.nav_scan, Icons.Filled.CameraAlt, Icons.Outlined.CameraAlt),
    RECORDS(R.string.nav_records, Icons.Filled.FolderOpen, Icons.Outlined.FolderOpen),
    EXPORT(R.string.nav_export, Icons.Filled.TableChart, Icons.Outlined.TableChart)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppShell(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val repository = remember(context) { BoreholeRepository(context) }

    val viewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer { MainViewModel(userId = currentUserId, repository = repository) }
        }
    )

    val recordsState by viewModel.recordsState.collectAsStateWithLifecycle()
    val selectedUris by viewModel.selectedImageUris.collectAsStateWithLifecycle()
    val userHint by viewModel.userHint.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val activeFilter by viewModel.activeFilter.collectAsStateWithLifecycle()
    val selectedExportIds by viewModel.selectedExportIds.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.SCAN) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    // Editor sheet state
    var editingRecord by remember { mutableStateOf<BoreholeRecord?>(null) }
    var editingIsNew by remember { mutableStateOf(false) }
    var editingDraftId by remember { mutableStateOf<String?>(null) }

    // Pending records for SAF Excel save
    var pendingExportRecords by remember { mutableStateOf<List<BoreholeRecord>>(emptyList()) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val saveExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        val recordsToWrite = pendingExportRecords
        pendingExportRecords = emptyList()
        if (uri != null && recordsToWrite.isNotEmpty()) {
            scope.launch {
                val res = ExcelExporter.writeToUri(context, uri, recordsToWrite)
                res.fold(
                    onSuccess = {
                        viewModel.emitMessage("تم تصدير وحفظ ملف Excel بنجاح (${recordsToWrite.size} منقب).")
                    },
                    onFailure = { err ->
                        viewModel.emitMessage(err.localizedMessage ?: "تعذّر حفظ ملف Excel.")
                    }
                )
            }
        }
    }

    val triggerSaveExcel: (List<BoreholeRecord>) -> Unit = { records ->
        if (records.isEmpty()) {
            viewModel.emitMessage("لا توجد سجلات لتصديرها.")
        } else {
            pendingExportRecords = records
            saveExcelLauncher.launch(ExcelExporter.suggestFileName())
        }
    }

    val triggerShareExcel: (List<BoreholeRecord>) -> Unit = { records ->
        if (records.isEmpty()) {
            viewModel.emitMessage("لا توجد سجلات لمشاركتها.")
        } else {
            scope.launch {
                val res = ExcelExporter.createShareableExcelUri(context, records)
                res.fold(
                    onSuccess = { (uri, fileName) ->
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_SUBJECT, fileName)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(
                            Intent.createChooser(shareIntent, "مشاركة ملف Excel")
                        )
                    },
                    onFailure = { err ->
                        viewModel.emitMessage(err.localizedMessage ?: "تعذّر إنشاء ملف Excel للمشاركة.")
                    }
                )
            }
        }
    }

    val copyToClipboard: (String) -> Unit = { text ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("borehole", text))
        viewModel.emitMessage("تم النسخ إلى الحافظة")
    }

    val shareTextSummary: (String) -> Unit = { text ->
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة بيانات المنقب"))
    }

    val recordCount = (recordsState as? RecordsUiState.Success)?.records?.size ?: 0
    val allRecordsList = (recordsState as? RecordsUiState.Success)?.records.orEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_manaqeb_logo_1797891990498),
                                contentDescription = stringResource(R.string.app_name),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = stringResource(currentTab.labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        if (allRecordsList.isNotEmpty() && currentTab != AppTab.EXPORT) {
                            IconButton(
                                onClick = { triggerSaveExcel(allRecordsList) },
                                modifier = Modifier.testTag("topbar_quick_export_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.TableChart,
                                    contentDescription = stringResource(R.string.export_quick_button),
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                        IconButton(
                            onClick = { showSignOutDialog = true },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = stringResource(R.string.sign_out)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    if (tab == AppTab.RECORDS && recordCount > 0) {
                                        BadgedBox(
                                            badge = { Badge { Text(recordCount.toString()) } }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentTab == AppTab.RECORDS) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            editingDraftId = null
                            editingIsNew = true
                            editingRecord = BoreholeRecord(sourceType = BoreholeRecord.SOURCE_MANUAL)
                        },
                        icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                        text = { Text(stringResource(R.string.records_add_manual)) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("add_manual_fab")
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.width(12.dp))
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    if (tab == AppTab.RECORDS && recordCount > 0) {
                                        BadgedBox(
                                            badge = { Badge { Text(recordCount.toString()) } }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        when (currentTab) {
                            AppTab.SCAN -> ScanScreen(
                                selectedUris = selectedUris,
                                userHint = userHint,
                                scanState = scanState,
                                isSaving = isSaving,
                                onAddImages = viewModel::addImageUris,
                                onRemoveImage = viewModel::removeImageUri,
                                onClearImages = viewModel::clearSelectedImages,
                                onHintChange = viewModel::setUserHint,
                                onExtractClick = { viewModel.analyzeSelectedImages(context) },
                                onEditDraft = { draftItem ->
                                    editingDraftId = draftItem.localId
                                    editingIsNew = false
                                    editingRecord = draftItem.record
                                },
                                onRemoveDraft = viewModel::removeDraft,
                                onSaveSingleDraft = viewModel::saveSingleDraft,
                                onSaveAllDrafts = {
                                    viewModel.saveAllDrafts(onSaved = {
                                        currentTab = AppTab.RECORDS
                                    })
                                },
                                onDiscardDrafts = viewModel::discardDrafts,
                                onPermissionMessage = viewModel::emitMessage
                            )

                            AppTab.RECORDS -> RecordsScreen(
                                recordsState = recordsState,
                                searchQuery = searchQuery,
                                activeFilter = activeFilter,
                                onSearchChange = viewModel::setSearchQuery,
                                onFilterChange = viewModel::setActiveFilter,
                                onRecordClick = { record ->
                                    editingDraftId = null
                                    editingIsNew = false
                                    editingRecord = record
                                },
                                onCopyCoords = copyToClipboard,
                                onQuickExportClick = triggerSaveExcel,
                                onGoToScanClick = { currentTab = AppTab.SCAN },
                                onAddManualClick = {
                                    editingDraftId = null
                                    editingIsNew = true
                                    editingRecord = BoreholeRecord(sourceType = BoreholeRecord.SOURCE_MANUAL)
                                }
                            )

                            AppTab.EXPORT -> ExportScreen(
                                recordsState = recordsState,
                                selectedIds = selectedExportIds,
                                onToggleSelection = viewModel::toggleExportSelection,
                                onSelectAll = viewModel::selectAllForExport,
                                onClearSelection = viewModel::clearExportSelection,
                                onSaveExcelClick = triggerSaveExcel,
                                onShareExcelClick = triggerShareExcel
                            )
                        }
                    }
                }
            }
        }
    }

    // Borehole detail / edit sheet
    val sheetRecord = editingRecord
    if (sheetRecord != null) {
        val draftId = editingDraftId
        BoreholeEditorSheet(
            initialRecord = sheetRecord,
            isNewRecord = editingIsNew,
            isSaving = isSaving,
            onDismiss = {
                editingRecord = null
                editingDraftId = null
            },
            onSave = { updated ->
                when {
                    draftId != null -> {
                        viewModel.updateDraft(draftId, updated)
                        editingRecord = null
                        editingDraftId = null
                    }
                    editingIsNew -> {
                        viewModel.addManualRecord(updated) {
                            editingRecord = null
                        }
                    }
                    else -> {
                        viewModel.updateRecord(updated) {
                            editingRecord = null
                        }
                    }
                }
            },
            onDelete = if (!editingIsNew && draftId == null && sheetRecord.id.isNotBlank()) {
                {
                    viewModel.deleteRecord(sheetRecord.id) {
                        editingRecord = null
                    }
                }
            } else null,
            onCopyText = copyToClipboard,
            onShareText = shareTextSummary
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(stringResource(R.string.sign_out_confirm_title)) },
            text = { Text(stringResource(R.string.sign_out_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        signOutUser(credentialManager, scope)
                    }
                ) {
                    Text(stringResource(R.string.sign_out))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
