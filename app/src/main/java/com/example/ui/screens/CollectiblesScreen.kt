package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.prefs.UserPreferences
import com.example.domain.CollectiblePaintings
import com.example.domain.PaintingGallery
import com.example.domain.PaintingSpec
import com.example.ui.components.FamousPaintingImage
import com.example.ui.components.FullScreenPaintingDialog
import com.example.ui.components.JigsawPaintingBoard
import com.example.ui.theme.StudioThemeSpec

@Composable
fun CollectiblesScreen(
    theme: StudioThemeSpec,
    preferences: UserPreferences,
    feedbackMessage: String?,
    widthSizeClass: WindowWidthSizeClass,
    onPlacePiece: (String, Int) -> Unit,
    onAutoPlaceNextPiece: (String) -> Unit,
    onDismissFeedback: () -> Unit,
    onBack: () -> Unit
) {
    var selectedGallery by remember { mutableStateOf(PaintingGallery.MASTERS) }
    val galleryPaintings = remember(selectedGallery) {
        CollectiblePaintings.paintingsForGallery(selectedGallery)
    }
    var selectedPaintingId by remember(selectedGallery) {
        mutableStateOf(
            galleryPaintings.firstOrNull { spec ->
                CollectiblePaintings.isPaintingUnlocked(spec.id, preferences.paintingPlacedPieces) &&
                    !CollectiblePaintings.isPaintingCompleted(spec, preferences.paintingPlacedPieces)
            }?.id ?: galleryPaintings.first().id
        )
    }
    var showFullScreen by remember { mutableStateOf(false) }

    val selectedPainting = remember(selectedPaintingId, galleryPaintings) {
        CollectiblePaintings.findById(selectedPaintingId) ?: galleryPaintings.first()
    }
    val placedSet = remember(preferences.paintingPlacedPieces, selectedPainting.id) {
        preferences.paintingPlacedPieces[selectedPainting.id].orEmpty().toSet()
    }
    val isUnlocked = remember(preferences.paintingPlacedPieces, selectedPainting.id) {
        CollectiblePaintings.isPaintingUnlocked(selectedPainting.id, preferences.paintingPlacedPieces)
    }
    val isCompleted = placedSet.size >= selectedPainting.pieceCount

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(theme.backgroundTop, theme.backgroundBottom)))
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        val useTwoPane = widthSizeClass == WindowWidthSizeClass.Expanded ||
            (widthSizeClass == WindowWidthSizeClass.Medium && maxWidth > maxHeight)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CollectiblesTopBar(
                painting = selectedPainting,
                isUnlocked = isUnlocked,
                pieceBalance = preferences.puzzlePieceBalance,
                coinBalance = preferences.coinBalance,
                theme = theme,
                onBack = onBack
            )

            Spacer(modifier = Modifier.height(8.dp))

            AnimatedVisibility(visible = feedbackMessage != null) {
                Surface(
                    color = theme.tubeCompletedGlow.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .border(1.dp, theme.tubeCompletedGlow, RoundedCornerShape(14.dp))
                        .testTag("collectibles_feedback_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = feedbackMessage.orEmpty(),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissFeedback,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss notification",
                                tint = theme.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (useTwoPane) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GalleryTabsRow(
                            selectedGallery = selectedGallery,
                            placedPieces = preferences.paintingPlacedPieces,
                            theme = theme,
                            onSelectGallery = { selectedGallery = it }
                        )
                        PaintingThumbnailStrip(
                            paintings = galleryPaintings,
                            selectedId = selectedPainting.id,
                            placedPieces = preferences.paintingPlacedPieces,
                            theme = theme,
                            onSelectPainting = { selectedPaintingId = it }
                        )
                        PaintingDetailsCard(
                            painting = selectedPainting,
                            placedCount = placedSet.size,
                            isUnlocked = isUnlocked,
                            isCompleted = isCompleted,
                            pieceBalance = preferences.puzzlePieceBalance,
                            theme = theme,
                            onAutoPlace = { onAutoPlaceNextPiece(selectedPainting.id) },
                            onOpenFullScreen = { showFullScreen = true }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        PaintingCanvasFrame(
                            painting = selectedPainting,
                            placedSet = placedSet,
                            isUnlocked = isUnlocked,
                            availablePieceCount = preferences.puzzlePieceBalance,
                            theme = theme,
                            onSlotTap = { slotIdx -> onPlacePiece(selectedPainting.id, slotIdx) },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                        )
                    }
                }
            } else {
                GalleryTabsRow(
                    selectedGallery = selectedGallery,
                    placedPieces = preferences.paintingPlacedPieces,
                    theme = theme,
                    onSelectGallery = { selectedGallery = it }
                )

                Spacer(modifier = Modifier.height(8.dp))

                PaintingThumbnailStrip(
                    paintings = galleryPaintings,
                    selectedId = selectedPainting.id,
                    placedPieces = preferences.paintingPlacedPieces,
                    theme = theme,
                    onSelectPainting = { selectedPaintingId = it }
                )

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    PaintingCanvasFrame(
                        painting = selectedPainting,
                        placedSet = placedSet,
                        isUnlocked = isUnlocked,
                        availablePieceCount = preferences.puzzlePieceBalance,
                        theme = theme,
                        onSlotTap = { slotIdx -> onPlacePiece(selectedPainting.id, slotIdx) },
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 460.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                BottomActionPill(
                    painting = selectedPainting,
                    placedCount = placedSet.size,
                    isUnlocked = isUnlocked,
                    isCompleted = isCompleted,
                    pieceBalance = preferences.puzzlePieceBalance,
                    theme = theme,
                    onAutoPlace = { onAutoPlaceNextPiece(selectedPainting.id) },
                    onOpenFullScreen = { showFullScreen = true }
                )

                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        if (showFullScreen && isCompleted) {
            FullScreenPaintingDialog(
                painting = selectedPainting,
                theme = theme,
                onDismiss = { showFullScreen = false }
            )
        }
    }
}

@Composable
private fun CollectiblesTopBar(
    painting: PaintingSpec,
    isUnlocked: Boolean,
    pieceBalance: Int,
    coinBalance: Int,
    theme: StudioThemeSpec,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(theme.cardBackground)
                .border(1.dp, theme.cardBorder, CircleShape)
                .testTag("collectibles_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = theme.textPrimary
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isUnlocked) painting.title else "Locked Masterwork",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isUnlocked) "${painting.artist} • ${painting.year}" else "Complete previous work to unlock",
                style = MaterialTheme.typography.labelSmall,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                color = theme.cardBackground,
                shape = CircleShape,
                modifier = Modifier
                    .border(1.dp, theme.cardBorder, CircleShape)
                    .testTag("collectibles_piece_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_puzzle_piece),
                        contentDescription = "Puzzle pieces",
                        tint = theme.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "$pieceBalance",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = theme.textPrimary
                    )
                }
            }

            Surface(
                color = theme.cardBackground,
                shape = CircleShape,
                modifier = Modifier
                    .border(1.dp, theme.cardBorder, CircleShape)
                    .testTag("collectibles_coin_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_coin),
                        contentDescription = "Coins",
                        tint = Color(0xFFD99A1E),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "$coinBalance",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = theme.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryTabsRow(
    selectedGallery: PaintingGallery,
    placedPieces: Map<String, List<Int>>,
    theme: StudioThemeSpec,
    onSelectGallery: (PaintingGallery) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PaintingGallery.entries.forEach { gallery ->
            val selected = gallery == selectedGallery
            val galleryPaintings = remember(gallery) {
                CollectiblePaintings.paintingsForGallery(gallery)
            }
            val completedCount = remember(galleryPaintings, placedPieces) {
                galleryPaintings.count { CollectiblePaintings.isPaintingCompleted(it, placedPieces) }
            }
            Surface(
                color = if (selected) theme.accentSoft else theme.cardBackground,
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) theme.accent else theme.cardBorder,
                        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                    )
                    .clickable { onSelectGallery(gallery) }
                    .testTag("gallery_tab_${gallery.name.lowercase()}")
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = gallery.title.uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) theme.accent else theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$completedCount/${galleryPaintings.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) theme.accent.copy(alpha = 0.85f) else theme.textSecondary.copy(alpha = 0.8f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun PaintingThumbnailStrip(
    paintings: List<PaintingSpec>,
    selectedId: String,
    placedPieces: Map<String, List<Int>>,
    theme: StudioThemeSpec,
    onSelectPainting: (String) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(paintings, selectedId) {
        val idx = paintings.indexOfFirst { it.id == selectedId }
        if (idx >= 0) {
            listState.animateScrollToItem(idx)
        }
    }

    Surface(
        color = theme.cardBackground.copy(alpha = 0.85f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp))
    ) {
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(paintings, key = { it.id }) { spec ->
                val unlocked = CollectiblePaintings.isPaintingUnlocked(spec.id, placedPieces)
                val completed = CollectiblePaintings.isPaintingCompleted(spec, placedPieces)
                val count = placedPieces[spec.id].orEmpty().distinct().size
                val isSelected = spec.id == selectedId

                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 74.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (unlocked) theme.accentSoft else theme.cardBorder.copy(alpha = 0.35f))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.2.dp,
                            color = when {
                                isSelected -> Color(0xFFE6B422)
                                completed -> theme.tubeCompletedGlow
                                else -> theme.cardBorder
                            },
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectPainting(spec.id) }
                        .testTag("painting_thumb_${spec.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (unlocked) {
                        FamousPaintingImage(
                            paintingId = spec.id,
                            contentDescription = spec.title,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.68f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            if (completed) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Completed",
                                    tint = Color(0xFF7BE495),
                                    modifier = Modifier.size(13.dp)
                                )
                            } else {
                                Text(
                                    text = "$count/${spec.pieceCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_lock),
                            contentDescription = "Locked",
                            tint = theme.textSecondary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaintingCanvasFrame(
    painting: PaintingSpec,
    placedSet: Set<Int>,
    isUnlocked: Boolean,
    availablePieceCount: Int,
    theme: StudioThemeSpec,
    onSlotTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (isUnlocked) {
        JigsawPaintingBoard(
            painting = painting,
            placedPieces = placedSet,
            isUnlocked = true,
            availablePieceCount = availablePieceCount,
            theme = theme,
            onSlotTap = onSlotTap,
            modifier = modifier
        )
    } else {
        Surface(
            color = theme.cardBackground,
            shape = RoundedCornerShape(20.dp),
            modifier = modifier
                .widthIn(max = 340.dp)
                .aspectRatio(painting.aspectRatio)
                .border(1.5.dp, theme.cardBorder, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lock),
                    contentDescription = "Locked painting",
                    tint = theme.textSecondary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Painting Locked",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = theme.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Restore the previous painting in ${painting.gallery.title} to unlock this masterwork.",
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun BottomActionPill(
    painting: PaintingSpec,
    placedCount: Int,
    isUnlocked: Boolean,
    isCompleted: Boolean,
    pieceBalance: Int,
    theme: StudioThemeSpec,
    onAutoPlace: () -> Unit,
    onOpenFullScreen: () -> Unit
) {
    when {
        !isUnlocked -> {
            Surface(
                color = theme.cardBackground,
                shape = CircleShape,
                modifier = Modifier.border(1.dp, theme.cardBorder, CircleShape)
            ) {
                Text(
                    text = "Locked • Complete previous painting",
                    style = MaterialTheme.typography.labelLarge,
                    color = theme.textSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }
        }
        isCompleted -> {
            Button(
                onClick = onOpenFullScreen,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = theme.accentSoft,
                    contentColor = theme.accent
                ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .border(1.5.dp, theme.accent.copy(alpha = 0.55f), CircleShape)
                    .testTag("fullscreen_painting_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_fullscreen),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Full Screen",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
        else -> {
            Button(
                onClick = onAutoPlace,
                enabled = pieceBalance > 0,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = theme.accent,
                    contentColor = theme.onAccent,
                    disabledContainerColor = theme.cardBackground,
                    disabledContentColor = theme.textSecondary
                ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .border(
                        1.dp,
                        if (pieceBalance > 0) theme.accent else theme.cardBorder,
                        CircleShape
                    )
                    .testTag("place_piece_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_puzzle_piece),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (pieceBalance > 0) {
                        "Place Piece ($placedCount/${painting.pieceCount})"
                    } else {
                        "$placedCount/${painting.pieceCount} Placed • Sort Glowing Fluid in Stages"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PaintingDetailsCard(
    painting: PaintingSpec,
    placedCount: Int,
    isUnlocked: Boolean,
    isCompleted: Boolean,
    pieceBalance: Int,
    theme: StudioThemeSpec,
    onAutoPlace: () -> Unit,
    onOpenFullScreen: () -> Unit
) {
    Surface(
        color = theme.cardBackground,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isUnlocked) "${painting.title} (${painting.origin})" else "Locked Masterwork",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary
            )
            Text(
                text = if (isUnlocked) {
                    "$placedCount of ${painting.pieceCount} jigsaw pieces restored • Complete any painting for +40 Coins."
                } else {
                    "Unlock by completing the previous painting in ${painting.gallery.title}."
                },
                style = MaterialTheme.typography.bodySmall,
                color = theme.textSecondary
            )
            BottomActionPill(
                painting = painting,
                placedCount = placedCount,
                isUnlocked = isUnlocked,
                isCompleted = isCompleted,
                pieceBalance = pieceBalance,
                theme = theme,
                onAutoPlace = onAutoPlace,
                onOpenFullScreen = onOpenFullScreen
            )
        }
    }
}
