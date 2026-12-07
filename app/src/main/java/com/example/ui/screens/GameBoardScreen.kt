package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.prefs.UserPreferences
import com.example.domain.PuzzleEngine
import com.example.domain.formatElapsedDuration
import com.example.ui.components.EarnHintsDialog
import com.example.ui.components.GestureTutorialOverlay
import com.example.ui.components.HintFeedbackBanner
import com.example.ui.components.HintMoveOverlay
import com.example.ui.components.HintTubeRole
import com.example.ui.components.PhoneBottomActionDock
import com.example.ui.components.PuzzlePieceDropBanner
import com.example.ui.components.StuckBanner
import com.example.ui.components.TabletControlRail
import com.example.ui.components.VictoryCelebrationOverlay
import com.example.ui.components.WaterTubeItem
import com.example.ui.theme.StudioThemeSpec
import com.example.ui.theme.StudioThemes
import com.example.ui.viewmodel.EarnHintsUiState
import com.example.ui.viewmodel.GameBoardViewModel
import com.example.ui.viewmodel.GameUiState
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay

@Composable
fun GameBoardScreen(
    viewModel: GameBoardViewModel,
    widthSizeClass: WindowWidthSizeClass,
    onOpenHome: () -> Unit = {},
    onOpenLevels: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCollectibles: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val completedProgress by viewModel.completedProgress.collectAsStateWithLifecycle()
    val dailySummary by viewModel.dailyChallengeSummary.collectAsStateWithLifecycle()
    val earnHintsState by viewModel.earnHintsState.collectAsStateWithLifecycle()
    val theme = StudioThemes.get(uiState.activeTheme)
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.setBoardActive(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.setBoardActive(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.setBoardActive(true)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setBoardActive(false)
        }
    }

    GameBoardContent(
        uiState = uiState,
        preferences = preferences,
        earnHintsState = earnHintsState,
        completedCount = completedProgress.count { it.isCompleted },
        dailyCheckInAvailable = preferences.lastDailyHintDate != dailySummary.dateKey,
        dailyStreak = dailySummary.currentStreak,
        theme = theme,
        widthSizeClass = widthSizeClass,
        onTubeClick = viewModel::onTubeClick,
        onUndoClick = viewModel::onUndoClick,
        onHintClick = viewModel::onHintClick,
        onOpenEarnHints = viewModel::openEarnHintsDialog,
        onDismissHintFeedback = viewModel::dismissHintFeedback,
        onDismissEarnHints = viewModel::dismissEarnHintsDialog,
        onClaimDailyHint = viewModel::claimDailyFreeHint,
        onMiniTubeClick = viewModel::onMiniPuzzleTubeClick,
        onResetMiniPuzzle = viewModel::resetMiniPuzzle,
        onRestartClick = viewModel::restartLevel,
        onAddExtraTubeClick = viewModel::onAddExtraTubeClick,
        onShuffleThemeClick = viewModel::onShuffleThemeClick,
        onNextLevelClick = viewModel::onNextLevelClick,
        onToggleColorblind = { viewModel.setColorblindEnabled(!preferences.colorblindEnabled) },
        onToggleSound = { viewModel.setSoundEnabled(!preferences.soundEnabled) },
        onOpenHome = onOpenHome,
        onOpenLevels = onOpenLevels,
        onOpenSettings = onOpenSettings,
        onOpenCollectibles = onOpenCollectibles,
        onDismissPuzzlePieceBanner = viewModel::dismissPuzzlePieceBanner
    )
}

@Composable
fun GameBoardContent(
    uiState: GameUiState,
    preferences: UserPreferences,
    earnHintsState: EarnHintsUiState = EarnHintsUiState(),
    completedCount: Int = 0,
    dailyCheckInAvailable: Boolean = true,
    dailyStreak: Int = 0,
    theme: StudioThemeSpec,
    widthSizeClass: WindowWidthSizeClass,
    onTubeClick: (Int) -> Unit,
    onUndoClick: () -> Unit,
    onHintClick: () -> Unit = {},
    onOpenEarnHints: () -> Unit = {},
    onDismissHintFeedback: () -> Unit = {},
    onDismissEarnHints: () -> Unit = {},
    onClaimDailyHint: () -> Unit = {},
    onMiniTubeClick: (Int) -> Unit = {},
    onResetMiniPuzzle: (Boolean) -> Unit = {},
    onRestartClick: () -> Unit,
    onAddExtraTubeClick: () -> Unit,
    onShuffleThemeClick: () -> Unit,
    onNextLevelClick: () -> Unit,
    onToggleColorblind: () -> Unit,
    onToggleSound: () -> Unit,
    onOpenHome: () -> Unit = {},
    onOpenLevels: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCollectibles: () -> Unit = {},
    onDismissPuzzlePieceBanner: () -> Unit = {}
) {
    val bgTop by animateColorAsState(theme.backgroundTop, tween(450), label = "bgTop")
    val bgBottom by animateColorAsState(theme.backgroundBottom, tween(450), label = "bgBottom")
    val ambientColor by animateColorAsState(theme.ambientAccent, tween(450), label = "ambient")

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ambientColor.copy(alpha = if (theme.isDark) 0.16f else 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.42f),
                        radius = size.maxDimension * 0.55f
                    )
                )
            }
            .statusBarsPadding()
    ) {
        // Use two-pane layout on wide/tablet/landscape displays, vertical studio layout on compact portrait phones
        val useTwoPane = widthSizeClass == WindowWidthSizeClass.Expanded ||
            (widthSizeClass == WindowWidthSizeClass.Medium && maxWidth > maxHeight)

        if (useTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    CompactTopHeader(
                        uiState = uiState,
                        coinBalance = preferences.coinBalance,
                        puzzlePieceBalance = preferences.puzzlePieceBalance,
                        timerEnabled = preferences.timerEnabled,
                        theme = theme,
                        showNavActions = false,
                        onShuffleThemeClick = onShuffleThemeClick,
                        onOpenHome = onOpenHome,
                        onOpenLevels = onOpenLevels,
                        onOpenSettings = onOpenSettings,
                        onOpenCollectibles = onOpenCollectibles
                    )
                    PuzzlePieceDropBanner(
                        message = uiState.puzzlePieceBannerText,
                        theme = theme,
                        onOpenGallery = onOpenCollectibles,
                        onDismiss = onDismissPuzzlePieceBanner
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    PuzzleStageArea(
                        uiState = uiState,
                        theme = theme,
                        colorblindEnabled = preferences.colorblindEnabled,
                        isWideStage = true,
                        onTubeClick = onTubeClick,
                        modifier = Modifier.weight(1f)
                    )
                    HintFeedbackBanner(
                        message = uiState.hintFeedback,
                        theme = theme,
                        onDismiss = onDismissHintFeedback
                    )
                    StuckBanner(
                        visible = !uiState.hasValidMovesLeft && !uiState.isLevelComplete,
                        theme = theme,
                        canUndo = uiState.canUndo,
                        canAddTube = !uiState.extraTubeUsed,
                        onUndoClick = onUndoClick,
                        onAddExtraTubeClick = onAddExtraTubeClick
                    )
                }

                TabletControlRail(
                    uiState = uiState,
                    preferences = preferences,
                    theme = theme,
                    onUndoClick = onUndoClick,
                    onHintClick = onHintClick,
                    onOpenEarnHints = onOpenEarnHints,
                    onRestartClick = onRestartClick,
                    onAddExtraTubeClick = onAddExtraTubeClick,
                    onShuffleThemeClick = onShuffleThemeClick,
                    onToggleColorblind = onToggleColorblind,
                    onToggleSound = onToggleSound,
                    onOpenHome = onOpenHome,
                    onOpenLevels = onOpenLevels,
                    onOpenSettings = onOpenSettings
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CompactTopHeader(
                    uiState = uiState,
                    coinBalance = preferences.coinBalance,
                    puzzlePieceBalance = preferences.puzzlePieceBalance,
                    timerEnabled = preferences.timerEnabled,
                    theme = theme,
                    showNavActions = true,
                    onShuffleThemeClick = onShuffleThemeClick,
                    onOpenHome = onOpenHome,
                    onOpenLevels = onOpenLevels,
                    onOpenSettings = onOpenSettings,
                    onOpenCollectibles = onOpenCollectibles
                )

                PuzzlePieceDropBanner(
                    message = uiState.puzzlePieceBannerText,
                    theme = theme,
                    onOpenGallery = onOpenCollectibles,
                    onDismiss = onDismissPuzzlePieceBanner
                )

                PuzzleStageArea(
                    uiState = uiState,
                    theme = theme,
                    colorblindEnabled = preferences.colorblindEnabled,
                    isWideStage = widthSizeClass != WindowWidthSizeClass.Compact,
                    onTubeClick = onTubeClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )

                HintFeedbackBanner(
                    message = uiState.hintFeedback,
                    theme = theme,
                    onDismiss = onDismissHintFeedback
                )

                StuckBanner(
                    visible = !uiState.hasValidMovesLeft && !uiState.isLevelComplete,
                    theme = theme,
                    canUndo = uiState.canUndo,
                    canAddTube = !uiState.extraTubeUsed,
                    onUndoClick = onUndoClick,
                    onAddExtraTubeClick = onAddExtraTubeClick
                )

                Spacer(modifier = Modifier.height(6.dp))

                PhoneBottomActionDock(
                    uiState = uiState,
                    hintBalance = preferences.hintBalance,
                    theme = theme,
                    onUndoClick = onUndoClick,
                    onHintClick = onHintClick,
                    onRestartClick = onRestartClick,
                    onAddExtraTubeClick = onAddExtraTubeClick
                )
            }
        }

        AnimatedVisibility(
            visible = uiState.isLevelComplete,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut()
        ) {
            VictoryCelebrationOverlay(
                levelNumber = uiState.levelNumber,
                moveCount = uiState.moveCount,
                isNewBest = uiState.isNewBestMoves,
                isNewBestTime = uiState.isNewBestTime,
                timerEnabled = preferences.timerEnabled,
                elapsedTimeMs = uiState.elapsedTimeMs,
                bestTierTimeMs = uiState.bestTierTimeMs,
                tierLabel = uiState.tier.label,
                hintsEarned = uiState.hintsEarnedOnWin,
                coinsEarned = uiState.coinsEarnedOnWin,
                puzzlePiecesEarned = uiState.puzzlePiecesEarnedInStage,
                isDailyChallenge = uiState.isDailyChallenge,
                dailyDisplayDate = uiState.dailyDisplayDate,
                dailyStreak = dailyStreak,
                theme = theme,
                onNextLevel = if (uiState.isDailyChallenge) onOpenHome else onNextLevelClick,
                onReplay = onRestartClick
            )
        }

        EarnHintsDialog(
            state = earnHintsState,
            hintBalance = preferences.hintBalance,
            dailyCheckInAvailable = dailyCheckInAvailable,
            completedCount = completedCount,
            colorblindEnabled = preferences.colorblindEnabled,
            theme = theme,
            onClaimDailyHint = onClaimDailyHint,
            onMiniTubeClick = onMiniTubeClick,
            onResetMiniPuzzle = onResetMiniPuzzle,
            onDismiss = onDismissEarnHints
        )
    }
}

@Composable
private fun CompactTopHeader(
    uiState: GameUiState,
    coinBalance: Int,
    puzzlePieceBalance: Int,
    timerEnabled: Boolean,
    theme: StudioThemeSpec,
    showNavActions: Boolean,
    onShuffleThemeClick: () -> Unit,
    onOpenHome: () -> Unit,
    onOpenLevels: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCollectibles: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showNavActions) {
            HeaderActionCircle(theme = theme, testTag = "home_button", onClick = onOpenHome) {
                Icon(Icons.Default.Home, contentDescription = "Main menu", tint = theme.textPrimary)
            }
        }

        Surface(
            color = theme.cardBackground,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .weight(1f, fill = showNavActions)
                .border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (uiState.isDailyChallenge) {
                                "Daily • ${uiState.dailyDisplayDate}"
                            } else {
                                "Lv. ${uiState.levelNumber}"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = theme.textPrimary,
                            maxLines = 1
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (uiState.isMysteryStage) Color(0xFF3A3F54) else theme.accentSoft)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .let { mod ->
                                    if (uiState.isMysteryStage) mod.testTag("mystery_stage_badge") else mod
                                }
                        ) {
                            Text(
                                text = when {
                                    uiState.isDailyChallenge -> "Daily"
                                    uiState.isMysteryStage -> "? Mystery"
                                    else -> uiState.tier.label
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.isMysteryStage) Color(0xFFF6D365) else theme.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (uiState.activeGlowingPieceColorId != null && !uiState.isLevelComplete) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFFFFCA28).copy(alpha = 0.20f))
                                    .border(1.dp, Color(0xFFFFCA28).copy(alpha = 0.70f), CircleShape)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("glowing_piece_badge")
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_puzzle_piece),
                                    contentDescription = "Puzzle piece hiding in glowing fluid",
                                    tint = Color(0xFFE09F1F),
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "Glow",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (theme.isDark) Color(0xFFFFE082) else Color(0xFF9A6700),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${uiState.tubes.size} tubes • ${uiState.moveCount} moves",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(theme.accentSoft.copy(alpha = 0.7f))
                                .clickable(onClick = onOpenCollectibles)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                .testTag("board_economy_pill")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_coin),
                                contentDescription = "Coins",
                                tint = Color(0xFFD99A1E),
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "$coinBalance",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.textPrimary
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_puzzle_piece),
                                contentDescription = "Puzzle pieces",
                                tint = theme.accent,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "$puzzlePieceBalance",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.textPrimary
                            )
                        }
                    }
                    if (timerEnabled) {
                        val currentTime = formatElapsedDuration(uiState.elapsedTimeMs)
                        val bestText = uiState.bestTierTimeMs?.let { best ->
                            " • Best ${formatElapsedDuration(best)}"
                        }.orEmpty()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.testTag("level_timer_label")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_timer),
                                contentDescription = null,
                                tint = theme.textSecondary.copy(alpha = 0.78f),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "$currentTime$bestText",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                color = theme.textSecondary.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (showNavActions) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                HeaderActionCircle(theme = theme, testTag = "shuffle_theme_button", onClick = onShuffleThemeClick) {
                    Icon(painter = painterResource(R.drawable.ic_palette), contentDescription = "Switch studio theme", tint = theme.accent, modifier = Modifier.size(22.dp))
                }
                HeaderActionCircle(theme = theme, testTag = "levels_button", onClick = onOpenLevels) {
                    Icon(painter = painterResource(R.drawable.ic_grid_view), contentDescription = "Level select", tint = theme.textPrimary, modifier = Modifier.size(22.dp))
                }
                HeaderActionCircle(theme = theme, testTag = "settings_button", onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = theme.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun HeaderActionCircle(
    theme: StudioThemeSpec,
    testTag: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Surface(
        color = theme.cardBackground,
        shape = CircleShape,
        modifier = Modifier.border(1.dp, theme.cardBorder, CircleShape)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag),
            content = icon
        )
    }
}

@Composable
private fun PuzzleStageArea(
    uiState: GameUiState,
    theme: StudioThemeSpec,
    colorblindEnabled: Boolean,
    isWideStage: Boolean,
    onTubeClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (uiState.isLoading) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = theme.accent)
        }
        return
    }

    val tubes = uiState.tubes
    val tubeLipCenters = remember { mutableStateMapOf<Int, Offset>() }
    val stageRootOrigin = remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(tubes.size) {
        tubeLipCenters.clear()
    }

    BoxWithConstraints(
        modifier = modifier.onGloballyPositioned { coords ->
            stageRootOrigin.value = coords.positionInRoot()
        },
        contentAlignment = Alignment.Center
    ) {
        val count = tubes.size.coerceAtLeast(1)
        val maxPerRow = when {
            isWideStage && count <= 7 -> count
            isWideStage -> ceil(count / 2.0).toInt().coerceIn(4, 7)
            count <= 5 -> count
            count <= 10 -> ceil(count / 2.0).toInt()
            else -> ceil(count / 3.0).toInt().coerceAtMost(5)
        }

        val rows = remember(tubes, maxPerRow) { tubes.chunked(maxPerRow) }
        val numRows = rows.size.coerceAtLeast(1)
        val hGap = if (isWideStage) 18.dp else 10.dp
        val vGap = if (isWideStage) 20.dp else 16.dp

        val availableW = (maxWidth - hGap * (maxPerRow - 1) - 16.dp).coerceAtLeast(180.dp)
        val availableH = (maxHeight - vGap * (numRows - 1) - 24.dp).coerceAtLeast(160.dp)

        val maxTubeW = availableW / maxPerRow
        val maxTubeH = availableH / numRows
        val aspect = 0.37f

        val rawWidth = min(maxTubeW.value, maxTubeH.value * aspect)
        val tubeWidth: Dp = rawWidth.coerceIn(44f, 88f).dp
        val tubeHeight: Dp = (tubeWidth.value / aspect).coerceIn(118f, 238f).dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(vGap, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            var globalIndex = 0
            rows.forEach { rowTubes ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(hGap, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowTubes.forEach { tube ->
                        val idx = globalIndex++
                        val hintRole = when (idx) {
                            uiState.activeHint?.fromIndex -> HintTubeRole.SOURCE
                            uiState.activeHint?.toIndex -> HintTubeRole.TARGET
                            else -> null
                        }
                        WaterTubeItem(
                            index = idx,
                            tube = tube,
                            theme = theme,
                            isSelected = uiState.selectedTubeIndex == idx,
                            isValidTarget = idx in uiState.validTargetIndices,
                            hintRole = hintRole,
                            glowingColorId = uiState.activeGlowingPieceColorId,
                            shakeTrigger = if (uiState.invalidShakeIndex == idx) uiState.invalidShakeTick else 0,
                            pourAnimation = uiState.pourAnimation,
                            colorblindEnabled = colorblindEnabled,
                            tubeWidth = tubeWidth,
                            tubeHeight = tubeHeight,
                            onClick = { onTubeClick(idx) },
                            modifier = Modifier.onGloballyPositioned { coords ->
                                val rootPos = coords.positionInRoot() - stageRootOrigin.value
                                val lipX = rootPos.x + coords.size.width * 0.5f
                                val lipY = rootPos.y + coords.size.height * 0.06f
                                tubeLipCenters[idx] = Offset(lipX, lipY)
                            }
                        )
                    }
                }
            }
        }

        val showTutorial = uiState.levelNumber == 1 &&
            !uiState.isDailyChallenge &&
            uiState.moveCount == 0 &&
            !uiState.isLevelComplete &&
            uiState.activeHint == null &&
            uiState.pourAnimation == null
        val tutorialMove = remember(tubes, uiState.selectedTubeIndex, showTutorial) {
            if (showTutorial) PuzzleEngine.findTutorialMove(tubes, uiState.selectedTubeIndex) else null
        }

        val anim = uiState.pourAnimation
        val hint = uiState.activeHint
        if (anim != null) {
            val fromPos = tubeLipCenters[anim.fromIndex]
            val toPos = tubeLipCenters[anim.toIndex]
            if (fromPos != null && toPos != null) {
                val colorSpec = theme.liquids.getOrElse(anim.colorId) { theme.liquids.first() }
                PourStreamCanvas(
                    from = fromPos,
                    to = toPos,
                    color = colorSpec.topColor,
                    progress = anim.progress,
                    isGlowing = anim.colorId == uiState.activeGlowingPieceColorId
                )
            }
        } else if (hint != null) {
            val fromPos = tubeLipCenters[hint.fromIndex]
            val toPos = tubeLipCenters[hint.toIndex]
            if (fromPos != null && toPos != null) {
                HintMoveOverlay(
                    fromLip = fromPos,
                    toLip = toPos,
                    isSourceSelected = uiState.selectedTubeIndex == hint.fromIndex,
                    theme = theme
                )
            }
        } else if (tutorialMove != null) {
            val fromPos = tubeLipCenters[tutorialMove.first]
            val toPos = tubeLipCenters[tutorialMove.second]
            if (fromPos != null && toPos != null) {
                GestureTutorialOverlay(
                    fromLip = fromPos,
                    toLip = toPos,
                    isTargetStep = uiState.selectedTubeIndex == tutorialMove.first,
                    theme = theme
                )
            }
        }
    }
}

@Composable
private fun PourStreamCanvas(
    from: Offset,
    to: Offset,
    color: Color,
    progress: Float,
    isGlowing: Boolean = false
) {
    val streamPath = remember { Path() }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val midX = (from.x + to.x) * 0.5f
        val arcHeight = minOf(from.y, to.y) - 42.dp.toPx()
        streamPath.rewind()
        streamPath.moveTo(from.x, from.y)
        streamPath.quadraticTo(midX, arcHeight, to.x, to.y + 18.dp.toPx())
        val alpha = sin(progress * PI.toFloat()).coerceIn(0.25f, 1f)
        if (isGlowing) {
            drawPath(
                path = streamPath,
                color = Color(0xFFFFD54F).copy(alpha = alpha * 0.55f),
                style = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        drawPath(
            path = streamPath,
            color = color.copy(alpha = alpha * 0.85f),
            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = streamPath,
            color = if (isGlowing) Color(0xFFFFF8C4).copy(alpha = alpha * 0.78f) else Color.White.copy(alpha = alpha * 0.35f),
            style = Stroke(width = if (isGlowing) 3.4.dp.toPx() else 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
