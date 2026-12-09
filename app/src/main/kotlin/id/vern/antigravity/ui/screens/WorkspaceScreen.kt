package id.vern.antigravity.ui.screens

import android.content.res.Configuration
import android.os.Environment
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.antigravity.R
import id.vern.antigravity.oauth.AuthModeStore
import id.vern.antigravity.peoplechat.CeoService
import id.vern.antigravity.peoplechat.CeoState
import id.vern.antigravity.peoplechat.MessageNotifier
import id.vern.antigravity.ui.components.AgentDetailsPanelContent
import id.vern.antigravity.ui.components.CodeEditor
import id.vern.antigravity.ui.components.DiffViewer
import id.vern.antigravity.ui.components.FileTree
import id.vern.antigravity.ui.components.ModelSelectorDialog
import id.vern.antigravity.ui.components.TerminalView
import id.vern.antigravity.util.ExternalFileOpener
import id.vern.antigravity.viewmodel.AntigravityViewModel
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class ActiveToolView {
    CHAT,
    PUBLICAR,
    HISTORIAS,
    PERFIL,
    MUSICA,
    JUEGOS,
    SISMOS,
    REFLEXION,
    IMAGENES,
    FILES,
    EDITOR,
    TERMINAL,
    SETTINGS
}

/** Que seccion de la comunidad se muestra en el area principal (pantalla ancha). */
enum class CommunityView {
    CHAT,
    PUBLICAR,
    HISTORIAS,
    PERFIL,
    MUSICA,
    JUEGOS,
    SISMOS,
    REFLEXION,
    IMAGENES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    viewModel: AntigravityViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val layoutDirection = LocalLayoutDirection.current
    var activeView by remember { mutableStateOf(ActiveToolView.CHAT) }
    val selectedModel by viewModel.selectedModel.collectAsStateWithLifecycle()
    val thinkingBudget by viewModel.thinkingBudget.collectAsStateWithLifecycle()
    val userQuotaSummary by viewModel.userQuotaSummary.collectAsStateWithLifecycle()
    val codeAssistTier by viewModel.codeAssistTier.collectAsStateWithLifecycle()
    val cliModels by viewModel.cliModels.collectAsStateWithLifecycle()
    val quotaErrorMessage by viewModel.quotaErrorMessage.collectAsStateWithLifecycle()
    var showModelDialog by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }

    var isRightPanelOpen by rememberSaveable { mutableStateOf(true) }
    var rightPanelTab by rememberSaveable { mutableIntStateOf(0) }
    var communityView by rememberSaveable { mutableStateOf(CommunityView.CHAT) }

    // Pantalla de carga al cambiar de seccion (Chat, Publicar,
    // Historias, Perfil o Musica): muestra la pantalla de carga con
    // el nombre de la seccion durante un momento breve y luego abre
    // la seccion. Si el usuario vuelve a la seccion actual antes de
    // que termine, se cancela el cambio.
    var loadingSectionLabel by remember { mutableStateOf<String?>(null) }
    val sectionScope = rememberCoroutineScope()
    var sectionSwitchJob by remember { mutableStateOf<Job?>(null) }

    fun selectCommunity(view: CommunityView, label: String) {
        if (view == communityView) {
            sectionSwitchJob?.cancel()
            sectionSwitchJob = null
            loadingSectionLabel = null
            return
        }
        sectionSwitchJob?.cancel()
        loadingSectionLabel = label
        sectionSwitchJob = sectionScope.launch {
            delay(450)
            communityView = view
            loadingSectionLabel = null
        }
    }

    fun selectTool(view: ActiveToolView, label: String) {
        if (view == activeView) {
            sectionSwitchJob?.cancel()
            sectionSwitchJob = null
            loadingSectionLabel = null
            return
        }
        sectionSwitchJob?.cancel()
        loadingSectionLabel = label
        sectionSwitchJob = sectionScope.launch {
            delay(450)
            activeView = view
            loadingSectionLabel = null
        }
    }
    var pendingRightPanelFile by remember { mutableStateOf<String?>(null) }
    var openDrawerTrigger by remember { mutableIntStateOf(0) }
    var openSettingsTrigger by remember { mutableIntStateOf(0) }
    var isSettingsSheetOpen by remember { mutableStateOf(false) }

    val openTabs by viewModel.openEditorTabs.collectAsStateWithLifecycle()
    val activeTabId by viewModel.activeEditorTabId.collectAsStateWithLifecycle()

    // Estado del CEO (bans, secciones bloqueadas, chat cerrado): se lee
    // cada 30 segundos. El CEO (AngelSaid) nunca ve una seccion como
    // bloqueada para el mismo: el bloqueo es para los demas.
    var ceoState by remember { mutableStateOf(CeoState.EMPTY) }
    val myUsername = AuthModeStore.getUsername(context)
    val isCeoUser = CeoService.isCeo(myUsername)

    LaunchedEffect(Unit) {
        while (true) {
            try {
                ceoState = CeoService.getCachedOrFetch(force = true)
            } catch (_: Exception) {
            }
            delay(30_000)
        }
    }

    /** Bloqueo activo de la seccion, o null si esta abierta o soy el CEO. */
    fun blockedSection(id: String) =
        if (isCeoUser) null else CeoService.activeSectionBlock(ceoState, id)

    // Notificaciones cuando llega un mensaje nuevo del chat entre
    // personas. No toca el chat: este sondeo vive aqui, en la
    // pantalla principal, y avisa solo si la app no esta en primer
    // plano. Funciona mientras la app esta abierta o en segundo
    // plano (viva); si el sistema la cierra, no hay avisos hasta
    // volver a abrirla (no hay servidor de push).
    LaunchedEffect(Unit) {
        while (true) {
            try {
                MessageNotifier.pollAndNotify(context)
            } catch (_: Exception) {
            }
            delay(20_000)
        }
    }

    val rootDir = remember {
        val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        if (docs != null && docs.exists()) docs else (Environment.getExternalStorageDirectory() ?: File("/"))
    }

    fun openFile(file: File) {
        if (ExternalFileOpener.isExternalBinaryFile(file)) {
            ExternalFileOpener.openFile(context, file)
            return
        }
        viewModel.openFileInEditor(file)
        selectTool(ActiveToolView.EDITOR, context.getString(R.string.nav_item_editor))
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp ||
            (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE && maxWidth >= 520.dp)

        if (isWideScreen) {
            val isCompactHeight = maxHeight < 430.dp
            val showRailLabels = maxHeight >= 365.dp
            val headerHeight = if (isCompactHeight) 42.dp else 48.dp

            val cutoutPadding = WindowInsets.displayCutout.asPaddingValues()
            val cutoutStart = cutoutPadding.calculateStartPadding(layoutDirection)
            val cutoutEnd = cutoutPadding.calculateEndPadding(layoutDirection)

            val railBaseWidth = when {
                maxWidth < 680.dp -> 52.dp
                maxWidth < 960.dp -> 60.dp
                else -> 68.dp
            }
            val rightPanelRatio = when {
                maxWidth < 680.dp -> 0.38f
                maxWidth < 960.dp -> 0.37f
                else -> 0.35f
            }
            val usableWorkspaceWidth = (maxWidth - cutoutStart - cutoutEnd - railBaseWidth - 2.dp).coerceAtLeast(300.dp)
            val rightPanelContentWidth = (usableWorkspaceWidth * rightPanelRatio).coerceIn(216.dp, 400.dp)
            val rightPanelTotalWidth = rightPanelContentWidth + cutoutEnd

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clipToBounds(),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Column(
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))
                            .width(railBaseWidth)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(headerHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (isCompactHeight) 36.dp else 42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { openDrawerTrigger++ },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_michihub_paw),
                                    contentDescription = stringResource(R.string.nav_drawer_toggle),
                                    modifier = Modifier.size(if (isCompactHeight) 21.dp else 24.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.18f))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = if (isCompactHeight) 3.dp else 6.dp),
                            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 1.dp else 3.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val isChatFocused = !isSettingsSheetOpen && !isRightPanelOpen
                            WorkspaceRailItem(
                                selected = isChatFocused && communityView == CommunityView.CHAT,
                                icon = if (isChatFocused && communityView == CommunityView.CHAT) Icons.AutoMirrored.Filled.Chat else Icons.AutoMirrored.Outlined.Chat,
                                label = stringResource(R.string.nav_item_chat),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = {
                                    selectCommunity(CommunityView.CHAT, context.getString(R.string.nav_item_chat))
                                    if (isRightPanelOpen) {
                                        isRightPanelOpen = false
                                    } else {
                                        openDrawerTrigger++
                                    }
                                }
                            )

                            WorkspaceRailItem(
                                selected = communityView == CommunityView.PUBLICAR,
                                icon = Icons.Filled.Public,
                                label = stringResource(R.string.nav_item_publicar),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = { selectCommunity(CommunityView.PUBLICAR, context.getString(R.string.nav_item_publicar)) }
                            )

                            WorkspaceRailItem(
                                selected = communityView == CommunityView.HISTORIAS,
                                icon = Icons.Filled.AutoStories,
                                label = stringResource(R.string.nav_item_historias),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = { selectCommunity(CommunityView.HISTORIAS, context.getString(R.string.nav_item_historias)) }
                            )

                            WorkspaceRailItem(
                                selected = communityView == CommunityView.PERFIL,
                                icon = Icons.Filled.Person,
                                label = stringResource(R.string.nav_item_perfil),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = { selectCommunity(CommunityView.PERFIL, context.getString(R.string.nav_item_perfil)) }
                            )

                            WorkspaceRailItem(
                                selected = communityView == CommunityView.MUSICA,
                                icon = Icons.Filled.MusicNote,
                                label = stringResource(R.string.nav_item_musica),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = { selectCommunity(CommunityView.MUSICA, context.getString(R.string.nav_item_musica)) }
                            )

                            WorkspaceRailItem(
                                selected = communityView == CommunityView.JUEGOS,
                                icon = Icons.Filled.SportsEsports,
                                label = stringResource(R.string.nav_item_juegos),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = { selectCommunity(CommunityView.JUEGOS, context.getString(R.string.nav_item_juegos)) }
                            )

                            WorkspaceRailItem(
                                selected = communityView == CommunityView.SISMOS,
                                icon = Icons.Filled.Vibration,
                                label = stringResource(R.string.nav_item_sismos),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = { selectCommunity(CommunityView.SISMOS, context.getString(R.string.nav_item_sismos)) }
                            )

                            WorkspaceRailItem(
                                selected = communityView == CommunityView.REFLEXION,
                                icon = Icons.Filled.Lightbulb,
                                label = stringResource(R.string.nav_item_reflexion),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = { selectCommunity(CommunityView.REFLEXION, context.getString(R.string.nav_item_reflexion)) }
                            )

                            WorkspaceRailItem(
                                selected = communityView == CommunityView.IMAGENES,
                                icon = Icons.Filled.Image,
                                label = stringResource(R.string.nav_item_imagenes),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = { selectCommunity(CommunityView.IMAGENES, context.getString(R.string.nav_item_imagenes)) }
                            )

                            WorkspaceRailItem(
                                selected = !isSettingsSheetOpen && isRightPanelOpen && rightPanelTab == 0,
                                icon = Icons.AutoMirrored.Filled.Article,
                                label = stringResource(R.string.agent_tab_overview),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = {
                                    if (isRightPanelOpen && rightPanelTab == 0) {
                                        isRightPanelOpen = false
                                    } else {
                                        rightPanelTab = 0
                                        isRightPanelOpen = true
                                    }
                                }
                            )

                            WorkspaceRailItem(
                                selected = !isSettingsSheetOpen && isRightPanelOpen && rightPanelTab == 1,
                                icon = Icons.Default.Difference,
                                label = stringResource(R.string.agent_tab_review),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = {
                                    if (isRightPanelOpen && rightPanelTab == 1) {
                                        isRightPanelOpen = false
                                    } else {
                                        rightPanelTab = 1
                                        isRightPanelOpen = true
                                    }
                                }
                            )

                            WorkspaceRailItem(
                                selected = !isSettingsSheetOpen && isRightPanelOpen && rightPanelTab == 2,
                                icon = Icons.Default.Terminal,
                                label = stringResource(R.string.nav_item_terminal),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = {
                                    if (isRightPanelOpen && rightPanelTab == 2) {
                                        isRightPanelOpen = false
                                    } else {
                                        rightPanelTab = 2
                                        isRightPanelOpen = true
                                    }
                                }
                            )

                            WorkspaceRailItem(
                                selected = !isSettingsSheetOpen && isRightPanelOpen && rightPanelTab == 3,
                                icon = Icons.Default.Folder,
                                label = stringResource(R.string.nav_item_files),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = {
                                    val currentEditorTab = openTabs.find { it.id == activeTabId }
                                    if (isRightPanelOpen && rightPanelTab == 3) {
                                        if (currentEditorTab != null) {
                                            viewModel.closeEditorTab(currentEditorTab.id)
                                        } else {
                                            isRightPanelOpen = false
                                        }
                                    } else {
                                        rightPanelTab = 3
                                        isRightPanelOpen = true
                                    }
                                }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.18f))

                        Box(
                            modifier = Modifier.padding(vertical = if (isCompactHeight) 3.dp else 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            WorkspaceRailItem(
                                selected = isSettingsSheetOpen,
                                icon = Icons.Default.Settings,
                                label = stringResource(R.string.nav_item_settings),
                                compact = isCompactHeight,
                                showLabel = showRailLabels,
                                railWidth = railBaseWidth,
                                onClick = { openSettingsTrigger++ }
                            )
                        }
                    }
                }

                VerticalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clipToBounds()
                        .then(
                            if (!isRightPanelOpen) {
                                Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                            } else {
                                Modifier
                            }
                        )
                ) {
                    when (communityView) {
                        CommunityView.CHAT -> {
                            val block = blockedSection("chat")
                            if (block != null) {
                                SectionClosedScreen(
                                    block = block,
                                    sectionName = stringResource(R.string.nav_item_chat),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                PeopleChatScreen(
                                    viewModel = viewModel,
                                    onNavigateToSettings = { openSettingsTrigger++ },
                                    openSettingsRequestTrigger = openSettingsTrigger,
                                    onSettingsSheetVisibleChange = { isOpen -> isSettingsSheetOpen = isOpen },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        CommunityView.PUBLICAR -> {
                            val block = blockedSection("publicar")
                            if (block != null) {
                                SectionClosedScreen(
                                    block = block,
                                    sectionName = stringResource(R.string.nav_item_publicar),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                PublishScreen(modifier = Modifier.fillMaxSize())
                            }
                        }
                        CommunityView.HISTORIAS -> {
                            val block = blockedSection("historias")
                            if (block != null) {
                                SectionClosedScreen(
                                    block = block,
                                    sectionName = stringResource(R.string.nav_item_historias),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                StoriesScreen(modifier = Modifier.fillMaxSize())
                            }
                        }
                        CommunityView.PERFIL -> {
                            val block = blockedSection("perfil")
                            if (block != null) {
                                SectionClosedScreen(
                                    block = block,
                                    sectionName = stringResource(R.string.nav_item_perfil),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                ProfileScreen(modifier = Modifier.fillMaxSize())
                            }
                        }
                        CommunityView.MUSICA -> {
                            val block = blockedSection("musica")
                            if (block != null) {
                                SectionClosedScreen(
                                    block = block,
                                    sectionName = stringResource(R.string.nav_item_musica),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                MusicScreen(modifier = Modifier.fillMaxSize())
                            }
                        }
                        CommunityView.JUEGOS -> {
                            val block = blockedSection("juegos")
                            if (block != null) {
                                SectionClosedScreen(
                                    block = block,
                                    sectionName = stringResource(R.string.nav_item_juegos),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                GamesScreen(modifier = Modifier.fillMaxSize())
                            }
                        }
                        CommunityView.SISMOS -> {
                            val block = blockedSection("sismos")
                            if (block != null) {
                                SectionClosedScreen(
                                    block = block,
                                    sectionName = stringResource(R.string.nav_item_sismos),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                SismosScreen(modifier = Modifier.fillMaxSize())
                            }
                        }
                        CommunityView.REFLEXION -> {
                            val block = blockedSection("reflexion")
                            if (block != null) {
                                SectionClosedScreen(
                                    block = block,
                                    sectionName = stringResource(R.string.nav_item_reflexion),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                ReflexionScreen(modifier = Modifier.fillMaxSize())
                            }
                        }
                        CommunityView.IMAGENES -> {
                            val block = blockedSection("imagenes")
                            if (block != null) {
                                SectionClosedScreen(
                                    block = block,
                                    sectionName = stringResource(R.string.nav_item_imagenes),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                ImagenesScreen(modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                    if (loadingSectionLabel != null) {
                        SectionLoadingScreen(sectionName = loadingSectionLabel!!)
                    }
                }

                AnimatedVisibility(
                    visible = isRightPanelOpen,
                    enter = expandHorizontally(
                        animationSpec = tween(durationMillis = 250),
                        expandFrom = Alignment.Start
                    ) + fadeIn(animationSpec = tween(durationMillis = 200)),
                    exit = shrinkHorizontally(
                        animationSpec = tween(durationMillis = 220),
                        shrinkTowards = Alignment.Start
                    ) + fadeOut(animationSpec = tween(durationMillis = 170))
                ) {
                    Row(
                        modifier = Modifier
                            .width(rightPanelTotalWidth)
                            .fillMaxHeight()
                            .clipToBounds()
                    ) {
                        VerticalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                        )
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            AgentDetailsPanelContent(
                                viewModel = viewModel,
                                selectedTab = rightPanelTab,
                                onSelectTab = { rightPanelTab = it },
                                initialFileToOpen = pendingRightPanelFile,
                                onInitialFileConsumed = { pendingRightPanelFile = null },
                                isDockedPanel = true,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))
                            )
                        }
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = activeView,
                    transitionSpec = {
                        if (targetState == ActiveToolView.CHAT) {
                            (slideInHorizontally(animationSpec = tween(300), initialOffsetX = { -it }) + fadeIn(tween(300)))
                                .togetherWith(slideOutHorizontally(animationSpec = tween(250), targetOffsetX = { it }) + fadeOut(tween(250)))
                        } else {
                            (slideInHorizontally(animationSpec = tween(300), initialOffsetX = { it }) + fadeIn(tween(300)))
                                .togetherWith(slideOutHorizontally(animationSpec = tween(250), targetOffsetX = { -it }) + fadeOut(tween(250)))
                        }
                    },
                    label = "MobileToolViewTransition",
                    modifier = Modifier.fillMaxSize()
                ) { view ->
                when (view) {
                    ActiveToolView.CHAT -> {
                        val block = blockedSection("chat")
                        if (block != null) {
                            SectionClosedScreen(
                                block = block,
                                sectionName = stringResource(R.string.nav_item_chat),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            PeopleChatScreen(
                                viewModel = viewModel,
                                onNavigateToSettings = { selectTool(ActiveToolView.SETTINGS, context.getString(R.string.nav_item_settings)) }
                            )
                        }
                    }

                    ActiveToolView.PUBLICAR -> {
                        val block = blockedSection("publicar")
                        if (block != null) {
                            SectionClosedScreen(
                                block = block,
                                sectionName = stringResource(R.string.nav_item_publicar),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            PublishScreen(modifier = Modifier.fillMaxSize())
                        }
                    }

                    ActiveToolView.HISTORIAS -> {
                        val block = blockedSection("historias")
                        if (block != null) {
                            SectionClosedScreen(
                                block = block,
                                sectionName = stringResource(R.string.nav_item_historias),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            StoriesScreen(modifier = Modifier.fillMaxSize())
                        }
                    }

                    ActiveToolView.PERFIL -> {
                        val block = blockedSection("perfil")
                        if (block != null) {
                            SectionClosedScreen(
                                block = block,
                                sectionName = stringResource(R.string.nav_item_perfil),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            ProfileScreen(modifier = Modifier.fillMaxSize())
                        }
                    }

                    ActiveToolView.MUSICA -> {
                        val block = blockedSection("musica")
                        if (block != null) {
                            SectionClosedScreen(
                                block = block,
                                sectionName = stringResource(R.string.nav_item_musica),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            MusicScreen(modifier = Modifier.fillMaxSize())
                        }
                    }

                    ActiveToolView.JUEGOS -> {
                        val block = blockedSection("juegos")
                        if (block != null) {
                            SectionClosedScreen(
                                block = block,
                                sectionName = stringResource(R.string.nav_item_juegos),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            GamesScreen(modifier = Modifier.fillMaxSize())
                        }
                    }

                    ActiveToolView.SISMOS -> {
                        val block = blockedSection("sismos")
                        if (block != null) {
                            SectionClosedScreen(
                                block = block,
                                sectionName = stringResource(R.string.nav_item_sismos),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            SismosScreen(modifier = Modifier.fillMaxSize())
                        }
                    }

                    ActiveToolView.REFLEXION -> {
                        val block = blockedSection("reflexion")
                        if (block != null) {
                            SectionClosedScreen(
                                block = block,
                                sectionName = stringResource(R.string.nav_item_reflexion),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            ReflexionScreen(modifier = Modifier.fillMaxSize())
                        }
                    }

                    ActiveToolView.IMAGENES -> {
                        val block = blockedSection("imagenes")
                        if (block != null) {
                            SectionClosedScreen(
                                block = block,
                                sectionName = stringResource(R.string.nav_item_imagenes),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            ImagenesScreen(modifier = Modifier.fillMaxSize())
                        }
                    }

                    ActiveToolView.FILES -> {
                        Scaffold(
                            topBar = {
                                TopAppBar(
                                    navigationIcon = {
                                        IconButton(onClick = { activeView = ActiveToolView.CHAT }) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = stringResource(R.string.nav_back_to_chat),
                                                tint = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    },
                                    title = {
                                        Text(
                                            text = stringResource(R.string.nav_item_files),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    actions = {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.padding(end = 4.dp)
                                        ) {
                                            IconButton(onClick = { activeView = ActiveToolView.CHAT }) {
                                                Icon(
                                                    imageVector = Icons.Default.Folder,
                                                    contentDescription = stringResource(R.string.nav_item_files_active),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }

                                        IconButton(onClick = { selectTool(ActiveToolView.EDITOR, context.getString(R.string.nav_item_editor)) }) {
                                            Icon(
                                                imageVector = Icons.Default.Code,
                                                contentDescription = stringResource(R.string.nav_item_editor),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        IconButton(onClick = { selectTool(ActiveToolView.TERMINAL, context.getString(R.string.nav_item_terminal)) }) {
                                            Icon(
                                                imageVector = Icons.Default.Terminal,
                                                contentDescription = stringResource(R.string.nav_item_terminal),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    )
                                )
                            },
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            modifier = Modifier.fillMaxSize()
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                FileTree(
                                    rootDirectory = rootDir,
                                    onFileSelected = { openFile(it) },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    ActiveToolView.EDITOR -> {
                        val activeTab = openTabs.find { it.id == activeTabId }
                        Scaffold(
                            topBar = {
                                TopAppBar(
                                    navigationIcon = {
                                        IconButton(onClick = { activeView = ActiveToolView.CHAT }) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = stringResource(R.string.nav_back_to_chat),
                                                tint = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    },
                                    title = {
                                        Text(
                                            text = activeTab?.title ?: stringResource(R.string.nav_item_editor),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    actions = {
                                        IconButton(onClick = { selectTool(ActiveToolView.FILES, context.getString(R.string.nav_item_files)) }) {
                                            Icon(
                                                imageVector = Icons.Default.Folder,
                                                contentDescription = stringResource(R.string.nav_item_files),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.padding(end = 4.dp)
                                        ) {
                                            IconButton(onClick = { activeView = ActiveToolView.CHAT }) {
                                                Icon(
                                                    imageVector = Icons.Default.Code,
                                                    contentDescription = stringResource(R.string.nav_item_editor_active),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }

                                        IconButton(onClick = { selectTool(ActiveToolView.TERMINAL, context.getString(R.string.nav_item_terminal)) }) {
                                            Icon(
                                                imageVector = Icons.Default.Terminal,
                                                contentDescription = stringResource(R.string.nav_item_terminal),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    )
                                )
                            },
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            modifier = Modifier.fillMaxSize()
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (activeTab != null) {
                                    if (activeTab.isDiffView) {
                                        DiffViewer(
                                            fileName = activeTab.title,
                                            originalText = activeTab.originalContent,
                                            modifiedText = activeTab.content,
                                            onApplyChanges = {
                                                activeTab.file.writeText(activeTab.content)
                                                viewModel.updateEditorContent(activeTab.id, activeTab.content)
                                                viewModel.saveEditorTab(context, activeTab.id)
                                            },
                                            onDiscardChanges = {
                                                viewModel.updateEditorContent(activeTab.id, activeTab.originalContent)
                                            },
                                            onBack = {
                                                viewModel.setEditorTabDiffView(activeTab.id, false)
                                            }
                                        )
                                    } else {
                                        CodeEditor(
                                            tab = activeTab,
                                            onSaveFile = { _, content ->
                                                viewModel.updateEditorContent(activeTab.id, content)
                                                viewModel.saveEditorTab(context, activeTab.id)
                                            },
                                            onCloseTab = {
                                                viewModel.closeEditorTab(activeTab.id)
                                            },
                                            onToggleDiff = {
                                                viewModel.setEditorTabDiffView(activeTab.id, true)
                                            }
                                        )
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Code,
                                            contentDescription = null,
                                            modifier = Modifier.size(48.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = stringResource(R.string.editor_empty_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.editor_empty_subtitle),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ActiveToolView.TERMINAL -> {
                        Scaffold(
                            topBar = {
                                TopAppBar(
                                    navigationIcon = {
                                        IconButton(onClick = { activeView = ActiveToolView.CHAT }) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = stringResource(R.string.nav_back_to_chat),
                                                tint = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    },
                                    title = {
                                        Text(
                                            text = stringResource(R.string.nav_item_terminal),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    actions = {
                                        IconButton(onClick = { selectTool(ActiveToolView.FILES, context.getString(R.string.nav_item_files)) }) {
                                            Icon(
                                                imageVector = Icons.Default.Folder,
                                                contentDescription = stringResource(R.string.nav_item_files),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        IconButton(onClick = { selectTool(ActiveToolView.EDITOR, context.getString(R.string.nav_item_editor)) }) {
                                            Icon(
                                                imageVector = Icons.Default.Code,
                                                contentDescription = stringResource(R.string.nav_item_editor),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.padding(end = 4.dp)
                                        ) {
                                            IconButton(onClick = { activeView = ActiveToolView.CHAT }) {
                                                Icon(
                                                    imageVector = Icons.Default.Terminal,
                                                    contentDescription = stringResource(R.string.nav_item_terminal_active),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    )
                                )
                            },
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            modifier = Modifier.fillMaxSize()
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                TerminalView(modifier = Modifier.fillMaxSize())
                            }
                        }
                    }

                    ActiveToolView.SETTINGS -> {
                        SettingsScreen(
                            viewModel = viewModel,
                            onNavigateBack = { activeView = ActiveToolView.CHAT }
                        )
                    }
                }
                }
                    if (loadingSectionLabel != null) {
                        SectionLoadingScreen(sectionName = loadingSectionLabel!!)
                    }
                }
                if (activeView == ActiveToolView.CHAT || activeView == ActiveToolView.PUBLICAR || activeView == ActiveToolView.HISTORIAS || activeView == ActiveToolView.PERFIL || activeView == ActiveToolView.MUSICA || activeView == ActiveToolView.JUEGOS || activeView == ActiveToolView.SISMOS || activeView == ActiveToolView.REFLEXION || activeView == ActiveToolView.IMAGENES) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = activeView == ActiveToolView.CHAT,
                            onClick = { selectTool(ActiveToolView.CHAT, context.getString(R.string.nav_item_chat)) },
                            icon = {
                                Icon(
                                    imageVector = if (activeView == ActiveToolView.CHAT) {
                                        Icons.AutoMirrored.Filled.Chat
                                    } else {
                                        Icons.AutoMirrored.Outlined.Chat
                                    },
                                    contentDescription = stringResource(R.string.nav_item_chat)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_item_chat)) }
                        )
                        NavigationBarItem(
                            selected = activeView == ActiveToolView.PUBLICAR,
                            onClick = { selectTool(ActiveToolView.PUBLICAR, context.getString(R.string.nav_item_publicar)) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = stringResource(R.string.nav_item_publicar)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_item_publicar)) }
                        )
                        NavigationBarItem(
                            selected = activeView == ActiveToolView.HISTORIAS,
                            onClick = { selectTool(ActiveToolView.HISTORIAS, context.getString(R.string.nav_item_historias)) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.AutoStories,
                                    contentDescription = stringResource(R.string.nav_item_historias)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_item_historias)) }
                        )
                        NavigationBarItem(
                            selected = activeView == ActiveToolView.PERFIL,
                            onClick = { selectTool(ActiveToolView.PERFIL, context.getString(R.string.nav_item_perfil)) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = stringResource(R.string.nav_item_perfil)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_item_perfil)) }
                        )
                        NavigationBarItem(
                            selected = activeView == ActiveToolView.MUSICA,
                            onClick = { selectTool(ActiveToolView.MUSICA, context.getString(R.string.nav_item_musica)) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = stringResource(R.string.nav_item_musica)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_item_musica)) }
                        )
                        NavigationBarItem(
                            selected = activeView == ActiveToolView.JUEGOS || activeView == ActiveToolView.SISMOS || activeView == ActiveToolView.REFLEXION || activeView == ActiveToolView.IMAGENES,
                            onClick = { showMoreSheet = true },
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.MoreHoriz,
                                    contentDescription = stringResource(R.string.nav_item_mas)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_item_mas)) }
                        )
                    }
                }
                if (showMoreSheet) {
                    ModalBottomSheet(onDismissRequest = { showMoreSheet = false }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.nav_item_mas),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 12.dp, bottom = 8.dp)
                            )
                            val moreSections = listOf(
                                Triple(ActiveToolView.JUEGOS, R.string.nav_item_juegos, Icons.Filled.SportsEsports),
                                Triple(ActiveToolView.SISMOS, R.string.nav_item_sismos, Icons.Filled.Vibration),
                                Triple(ActiveToolView.REFLEXION, R.string.nav_item_reflexion, Icons.Filled.Lightbulb),
                                Triple(ActiveToolView.IMAGENES, R.string.nav_item_imagenes, Icons.Filled.Image)
                            )
                            moreSections.forEach { (view, labelRes, icon) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            showMoreSheet = false
                                            selectTool(view, context.getString(labelRes))
                                        }
                                        .padding(horizontal = 12.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (activeView == view) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }

    if (showModelDialog) {
        ModelSelectorDialog(
            selectedModel = selectedModel,
            selectedThinking = thinkingBudget,
            userQuotaSummary = userQuotaSummary,
            codeAssistTier = codeAssistTier,
            cliModels = cliModels,
            modelsErrorMessage = quotaErrorMessage,
            onModelSelected = { model, thinking, cliId ->
                viewModel.setModel(context, model, thinking, cliId)
                showModelDialog = false
            },
            onDismissRequest = { showModelDialog = false }
        )
    }
}

@Composable
private fun WorkspaceRailItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    compact: Boolean,
    showLabel: Boolean,
    railWidth: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "RailPillColor"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 180),
        label = "RailIconTint"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 180),
        label = "RailLabelColor"
    )

    val itemWidth = (railWidth - 6.dp).coerceAtLeast(44.dp)
    val pillWidth = (itemWidth - 10.dp).coerceIn(36.dp, 46.dp)
    val pillHeight = when {
        !showLabel -> 30.dp
        compact -> 22.dp
        else -> 26.dp
    }
    val minHeight = when {
        !showLabel -> 34.dp
        compact -> 36.dp
        else -> 46.dp
    }

    Column(
        modifier = modifier
            .width(itemWidth)
            .heightIn(min = minHeight)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = if (compact) 2.dp else 3.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(9.dp),
            color = pillColor,
            modifier = Modifier
                .width(pillWidth)
                .height(pillHeight)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(if (compact) 17.dp else 18.dp)
                )
            }
        }
        if (showLabel) {
            Spacer(modifier = Modifier.height(if (compact) 1.dp else 2.dp))
            Text(
                text = label,
                fontSize = if (compact) 8.8.sp else 9.5.sp,
                lineHeight = if (compact) 10.sp else 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

