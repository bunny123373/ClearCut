package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.media.ExportedMediaItem
import com.example.ui.screens.AuditScreen
import com.example.ui.screens.ExportsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.CleanEmerald
import com.example.ui.theme.CleanEmeraldDark
import com.example.ui.theme.ClearCutTheme
import com.example.ui.theme.SaasIndigo
import com.example.ui.theme.SaasIndigoBright
import com.example.ui.theme.SaasIndigoDark
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.viewmodel.StudioViewModel

const val ROUTE_STUDIO = "studio"
const val ROUTE_AUDIT = "audit"
const val ROUTE_EXPORTS = "exports"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            ClearCutTheme {
                ClearCutApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClearCutApp(
    viewModel: StudioViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_STUDIO
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingSaveItem by remember { mutableStateOf<ExportedMediaItem?>(null) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadMedia(uri)
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadMedia(uri)
    }

    val allMediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadMedia(uri)
    }

    val replacementAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadReplacementAudio(uri)
    }

    val saveCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri: Uri? ->
        val item = pendingSaveItem
        pendingSaveItem = null
        if (destUri != null && item != null) {
            viewModel.saveExportCopyToUri(item, destUri)
        }
    }

    fun navigateTo(route: String) {
        if (route == ROUTE_EXPORTS) viewModel.refreshExports()
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(ROUTE_STUDIO) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LaunchedEffect(state.errorMessage, state.statusMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            viewModel.dismissMessages()
        }
    }

    val isBusy = state.processingProgress != null || state.isAuditing

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioObsidian)
    ) {
        val useNavRail = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = StudioObsidian,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = StudioObsidian,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SaasIndigoDark)
                                    .border(1.dp, SaasIndigo.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(CleanEmerald)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    },
                    actions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .padding(end = 14.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(StudioSurface)
                                .border(
                                    1.dp,
                                    if (isBusy) StudioAmber.copy(alpha = 0.6f) else StudioOutline,
                                    RoundedCornerShape(999.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isBusy) StudioAmber else CleanEmerald)
                            )
                            Text(
                                text = if (isBusy) "PROCESSING" else "ENGINE READY",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isBusy) StudioAmber else CleanEmerald
                            )
                        }
                    }
                )
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = if (state.errorMessage != null) SignalCrimson else StudioSurface,
                        contentColor = Color.White
                    )
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        tonalElevation = 0.dp
                    ) {
                        NavigationBarItem(
                            selected = currentRoute == ROUTE_STUDIO,
                            onClick = { navigateTo(ROUTE_STUDIO) },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_STUDIO) Icons.Filled.GraphicEq else Icons.Outlined.GraphicEq,
                                    contentDescription = stringResource(R.string.nav_studio)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_studio)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = CleanEmerald,
                                selectedTextColor = CleanEmerald,
                                indicatorColor = CleanEmeraldDark
                            ),
                            modifier = Modifier.testTag("nav_studio_tab")
                        )

                        NavigationBarItem(
                            selected = currentRoute == ROUTE_AUDIT,
                            onClick = { navigateTo(ROUTE_AUDIT) },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_AUDIT) Icons.Filled.Radar else Icons.Outlined.Radar,
                                    contentDescription = stringResource(R.string.nav_audit)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_audit)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = SaasIndigoBright,
                                selectedTextColor = SaasIndigoBright,
                                indicatorColor = SaasIndigoDark
                            ),
                            modifier = Modifier.testTag("nav_audit_tab")
                        )

                        NavigationBarItem(
                            selected = currentRoute == ROUTE_EXPORTS,
                            onClick = { navigateTo(ROUTE_EXPORTS) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (state.exports.isNotEmpty()) {
                                            Badge(
                                                containerColor = CleanEmerald,
                                                contentColor = StudioObsidian
                                            ) {
                                                Text(state.exports.size.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (currentRoute == ROUTE_EXPORTS) Icons.Filled.FolderCopy else Icons.Outlined.FolderCopy,
                                        contentDescription = stringResource(R.string.nav_exports)
                                    )
                                }
                            },
                            label = { Text(stringResource(R.string.nav_exports)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = CleanEmerald,
                                selectedTextColor = CleanEmerald,
                                indicatorColor = CleanEmeraldDark
                            ),
                            modifier = Modifier.testTag("nav_exports_tab")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = StudioSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.size(12.dp))
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_STUDIO,
                            onClick = { navigateTo(ROUTE_STUDIO) },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_STUDIO) Icons.Filled.GraphicEq else Icons.Outlined.GraphicEq,
                                    contentDescription = stringResource(R.string.nav_studio)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_studio)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = CleanEmerald,
                                selectedTextColor = CleanEmerald,
                                indicatorColor = CleanEmeraldDark
                            ),
                            modifier = Modifier.testTag("nav_rail_studio")
                        )
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_AUDIT,
                            onClick = { navigateTo(ROUTE_AUDIT) },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_AUDIT) Icons.Filled.Radar else Icons.Outlined.Radar,
                                    contentDescription = stringResource(R.string.nav_audit)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_audit)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = SaasIndigoBright,
                                selectedTextColor = SaasIndigoBright,
                                indicatorColor = SaasIndigoDark
                            ),
                            modifier = Modifier.testTag("nav_rail_audit")
                        )
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_EXPORTS,
                            onClick = { navigateTo(ROUTE_EXPORTS) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (state.exports.isNotEmpty()) {
                                            Badge(
                                                containerColor = CleanEmerald,
                                                contentColor = StudioObsidian
                                            ) {
                                                Text(state.exports.size.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (currentRoute == ROUTE_EXPORTS) Icons.Filled.FolderCopy else Icons.Outlined.FolderCopy,
                                        contentDescription = stringResource(R.string.nav_exports)
                                    )
                                }
                            },
                            label = { Text(stringResource(R.string.nav_exports)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = CleanEmerald,
                                selectedTextColor = CleanEmerald,
                                indicatorColor = CleanEmeraldDark
                            ),
                            modifier = Modifier.testTag("nav_rail_exports")
                        )
                    }
                    VerticalDivider(color = StudioOutline)
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_STUDIO,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_STUDIO) {
                        StudioScreen(
                            state = state,
                            onPickVideo = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onPickAudio = {
                                audioPickerLauncher.launch(arrayOf("audio/*"))
                            },
                            onBrowseAllFiles = {
                                allMediaPickerLauncher.launch(arrayOf("video/*", "audio/*"))
                            },
                            onOpenYouTubeStudio = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://studio.youtube.com"))
                                context.startActivity(intent)
                            },
                            onOpenAudit = {
                                navigateTo(ROUTE_AUDIT)
                                if (state.auditReport == null && !state.isAuditing) {
                                    viewModel.runAudioAudit()
                                }
                            },
                            onOpenLibrary = { navigateTo(ROUTE_EXPORTS) },
                            onClearMedia = viewModel::clearSelectedMedia,
                            onSelectMode = viewModel::selectMode,
                            onSelectAudioFormat = viewModel::selectAudioExportFormat,
                            onUpdateVocalStrength = viewModel::updateVocalStrength,
                            onToggleVocalOnlyInRanges = viewModel::toggleVocalOnlyInRanges,
                            onMarkStart = viewModel::markStartAt,
                            onMarkEnd = viewModel::markEndAt,
                            onAddParsedRange = viewModel::addParsedTimestampRange,
                            onRemoveRange = viewModel::removeClaimRange,
                            onClearRanges = viewModel::clearAllRanges,
                            onPickReplacementAudio = {
                                replacementAudioLauncher.launch(arrayOf("audio/*"))
                            },
                            onStartProcessing = viewModel::startProcessing,
                            onCancelProcessing = viewModel::cancelProcessing,
                            onSetPreviewAfter = viewModel::setPreviewAfterExport,
                            onShareExport = { item ->
                                context.startActivity(viewModel.createShareIntent(item))
                            },
                            onSaveCopyExport = { item ->
                                pendingSaveItem = item
                                saveCopyLauncher.launch(item.displayName)
                            }
                        )
                    }

                    composable(ROUTE_AUDIT) {
                        AuditScreen(
                            state = state,
                            onPickVideo = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onPickAudio = {
                                audioPickerLauncher.launch(arrayOf("audio/*"))
                            },
                            onRunAudit = viewModel::runAudioAudit,
                            onApplyPattern = viewModel::applyDetectedPattern,
                            onApplyAllPatterns = viewModel::applyAllDetectedPatterns,
                            onGoToWorkspace = { navigateTo(ROUTE_STUDIO) }
                        )
                    }

                    composable(ROUTE_EXPORTS) {
                        ExportsScreen(
                            exports = state.exports,
                            selectedFilter = state.exportFilter,
                            activePlaybackItem = state.activeExportPlaybackItem,
                            onSelectFilter = viewModel::setExportFilter,
                            onSelectPlayback = viewModel::setActiveExportPlayback,
                            onShare = { item ->
                                context.startActivity(viewModel.createShareIntent(item))
                            },
                            onSaveCopy = { item ->
                                pendingSaveItem = item
                                saveCopyLauncher.launch(item.displayName)
                            },
                            onDelete = viewModel::deleteExport,
                            onGoToStudio = { navigateTo(ROUTE_STUDIO) }
                        )
                    }
                }
            }
        }
    }
}
