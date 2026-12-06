package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.PaintingSpec
import com.example.ui.theme.StudioThemeSpec

@Composable
fun JigsawPaintingBoard(
    painting: PaintingSpec,
    placedPieces: Set<Int>,
    isUnlocked: Boolean,
    availablePieceCount: Int,
    theme: StudioThemeSpec,
    onSlotTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val cols = painting.cols
    val rows = painting.rows
    val framePadDp = 12.dp
    val piecePath = remember { Path() }
    val nextEmptySlot = remember(placedPieces, painting.id) {
        (0 until painting.pieceCount).firstOrNull { it !in placedPieces }
    }

    BoxWithConstraints(
        modifier = modifier.testTag("jigsaw_board"),
        contentAlignment = Alignment.Center
    ) {
        val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else painting.aspectRatio
        val fitModifier = if (containerRatio > painting.aspectRatio) {
            Modifier
                .fillMaxHeight()
                .aspectRatio(painting.aspectRatio, matchHeightConstraintsFirst = true)
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(painting.aspectRatio, matchHeightConstraintsFirst = false)
        }

        Box(modifier = fitModifier, contentAlignment = Alignment.Center) {
            FamousPaintingImage(
                paintingId = painting.id,
                contentDescription = if (isUnlocked) painting.title else null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(framePadDp)
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(painting.id, isUnlocked, placedPieces) {
                        detectTapGestures { tapOffset ->
                            if (!isUnlocked) return@detectTapGestures
                            val pad = framePadDp.toPx()
                            val artW = (size.width - pad * 2f).coerceAtLeast(1f)
                            val artH = (size.height - pad * 2f).coerceAtLeast(1f)
                            val localX = (tapOffset.x - pad).coerceIn(0f, artW - 0.1f)
                            val localY = (tapOffset.y - pad).coerceIn(0f, artH - 0.1f)
                            val col = (localX / (artW / cols)).toInt().coerceIn(0, cols - 1)
                            val row = (localY / (artH / rows)).toInt().coerceIn(0, rows - 1)
                            val idx = row * cols + col
                            if (idx !in placedPieces) {
                                onSlotTap(idx)
                            }
                        }
                    }
            ) {
                val pad = framePadDp.toPx()
                val artLeft = pad
                val artTop = pad
                val artRight = size.width - pad
                val artBottom = size.height - pad
                val artWidth = (artRight - artLeft).coerceAtLeast(1f)
                val artHeight = (artBottom - artTop).coerceAtLeast(1f)
                val cellW = artWidth / cols
                val cellH = artHeight / rows

                // Cover unplaced jigsaw slots with opaque interlocking parchment tiles
                clipRect(left = artLeft, top = artTop, right = artRight, bottom = artBottom) {
                    val coverFill = if (theme.isDark) Color(0xFF393D4E) else Color(0xFFDAD5CB)
                    val coverHighlight = if (theme.isDark) Color(0xFF4B5066) else Color(0xFFEBE7DF)
                    val coverStroke = if (theme.isDark) Color(0xFF7B8299) else Color(0xFF6B655D)

                    for (row in 0 until rows) {
                        for (col in 0 until cols) {
                            val pieceIdx = row * cols + col
                            if (pieceIdx in placedPieces) continue

                            buildJigsawPiecePath(
                                col = col,
                                row = row,
                                cols = cols,
                                rows = rows,
                                originX = artLeft + col * cellW,
                                originY = artTop + row * cellH,
                                cellW = cellW,
                                cellH = cellH,
                                outPath = piecePath
                            )
                            drawPath(path = piecePath, color = coverFill)
                            drawPath(
                                path = piecePath,
                                color = coverHighlight.copy(alpha = 0.45f),
                                style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
                            )
                            val isNextActionable = isUnlocked && availablePieceCount > 0 && pieceIdx == nextEmptySlot
                            drawPath(
                                path = piecePath,
                                color = if (isNextActionable) theme.accent else coverStroke,
                                style = Stroke(
                                    width = if (isNextActionable) 2.2.dp.toPx() else 1.3.dp.toPx(),
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }

                // Sketch-book overlapping ink frame corners (matching classic studio print)
                val inkColor = if (theme.isDark) Color(0xFFDDE2EE) else Color(0xFF1F1E1C)
                val overhang = pad * 0.85f
                val frameStroke = 2.dp.toPx()
                drawLine(inkColor, Offset(artLeft - overhang, artTop), Offset(artRight + overhang, artTop), frameStroke, StrokeCap.Round)
                drawLine(inkColor, Offset(artLeft - overhang, artBottom), Offset(artRight + overhang, artBottom), frameStroke, StrokeCap.Round)
                drawLine(inkColor, Offset(artLeft, artTop - overhang), Offset(artLeft, artBottom + overhang), frameStroke, StrokeCap.Round)
                drawLine(inkColor, Offset(artRight, artTop - overhang), Offset(artRight, artBottom + overhang), frameStroke, StrokeCap.Round)
            }
        }
    }
}

/**
 * Builds an interlocking jigsaw tile [Path] for cell ([col], [row]) in a [cols] x [rows] grid.
 * Adjacent cells share complementary outward-tab / inward-blank polarities so neighbors fit seamlessly.
 */
fun buildJigsawPiecePath(
    col: Int,
    row: Int,
    cols: Int,
    rows: Int,
    originX: Float,
    originY: Float,
    cellW: Float,
    cellH: Float,
    outPath: Path
) {
    val tabDepth = minOf(cellW, cellH) * 0.22f
    val neckHalf = minOf(cellW, cellH) * 0.12f
    val bulbHalf = minOf(cellW, cellH) * 0.18f

    outPath.rewind()
    outPath.moveTo(originX, originY)

    // Top edge: left -> right (polarity matches bottom edge of cell (col, row - 1))
    if (row == 0) {
        outPath.lineTo(originX + cellW, originY)
    } else {
        val dir = if (((col + (row - 1)) % 2) == 0) 1f else -1f
        // Bottom edge of above cell went outward (+Y), so this cell's top edge goes inward (+Y) when dir == +1
        val midX = originX + cellW * 0.5f
        outPath.lineTo(midX - neckHalf, originY)
        outPath.cubicTo(
            midX - bulbHalf, originY + dir * tabDepth * 0.35f,
            midX - bulbHalf, originY + dir * tabDepth,
            midX, originY + dir * tabDepth
        )
        outPath.cubicTo(
            midX + bulbHalf, originY + dir * tabDepth,
            midX + bulbHalf, originY + dir * tabDepth * 0.35f,
            midX + neckHalf, originY
        )
        outPath.lineTo(originX + cellW, originY)
    }

    // Right edge: top -> bottom
    if (col == cols - 1) {
        outPath.lineTo(originX + cellW, originY + cellH)
    } else {
        val dir = if (((col + row) % 2) == 1) 1f else -1f
        val midY = originY + cellH * 0.5f
        val rightX = originX + cellW
        outPath.lineTo(rightX, midY - neckHalf)
        outPath.cubicTo(
            rightX + dir * tabDepth * 0.35f, midY - bulbHalf,
            rightX + dir * tabDepth, midY - bulbHalf,
            rightX + dir * tabDepth, midY
        )
        outPath.cubicTo(
            rightX + dir * tabDepth, midY + bulbHalf,
            rightX + dir * tabDepth * 0.35f, midY + bulbHalf,
            rightX, midY + neckHalf
        )
        outPath.lineTo(rightX, originY + cellH)
    }

    // Bottom edge: right -> left
    if (row == rows - 1) {
        outPath.lineTo(originX, originY + cellH)
    } else {
        val dir = if (((col + row) % 2) == 0) 1f else -1f
        val midX = originX + cellW * 0.5f
        val bottomY = originY + cellH
        outPath.lineTo(midX + neckHalf, bottomY)
        outPath.cubicTo(
            midX + bulbHalf, bottomY + dir * tabDepth * 0.35f,
            midX + bulbHalf, bottomY + dir * tabDepth,
            midX, bottomY + dir * tabDepth
        )
        outPath.cubicTo(
            midX - bulbHalf, bottomY + dir * tabDepth,
            midX - bulbHalf, bottomY + dir * tabDepth * 0.35f,
            midX - neckHalf, bottomY
        )
        outPath.lineTo(originX, bottomY)
    }

    // Left edge: bottom -> top (matches right edge of cell (col - 1, row))
    if (col == 0) {
        outPath.lineTo(originX, originY)
    } else {
        val dir = if ((((col - 1) + row) % 2) == 1) 1f else -1f
        val midY = originY + cellH * 0.5f
        outPath.lineTo(originX, midY + neckHalf)
        outPath.cubicTo(
            originX + dir * tabDepth * 0.35f, midY + bulbHalf,
            originX + dir * tabDepth, midY + bulbHalf,
            originX + dir * tabDepth, midY
        )
        outPath.cubicTo(
            originX + dir * tabDepth, midY - bulbHalf,
            originX + dir * tabDepth * 0.35f, midY - bulbHalf,
            originX, midY - neckHalf
        )
        outPath.lineTo(originX, originY)
    }

    outPath.close()
}

@Composable
fun FullScreenPaintingDialog(
    painting: PaintingSpec,
    theme: StudioThemeSpec,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black.copy(alpha = 0.92f),
            modifier = Modifier
                .fillMaxSize()
                .testTag("fullscreen_painting_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .testTag("close_fullscreen_painting_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close full screen painting",
                            tint = Color.White
                        )
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else painting.aspectRatio
                    val frameModifier = if (containerRatio > painting.aspectRatio) {
                        Modifier
                            .fillMaxHeight()
                            .aspectRatio(painting.aspectRatio, matchHeightConstraintsFirst = true)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(painting.aspectRatio, matchHeightConstraintsFirst = false)
                    }
                    FamousPaintingImage(
                        paintingId = painting.id,
                        contentDescription = painting.title,
                        contentScale = ContentScale.Fit,
                        modifier = frameModifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(3.dp, Color(0xFFD6B97A), RoundedCornerShape(8.dp))
                    )
                }

                Surface(
                    color = theme.cardBackground,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .border(1.dp, theme.cardBorder, RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = painting.title,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = theme.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "${painting.artist} • ${painting.year} (${painting.origin})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = theme.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.accent,
                                contentColor = theme.onAccent
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("Back to Gallery")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PuzzlePieceDropBanner(
    message: String?,
    theme: StudioThemeSpec,
    onOpenGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 }
    ) {
        Surface(
            color = theme.cardBackground,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(vertical = 4.dp)
                .border(1.5.dp, theme.tubeCompletedGlow, RoundedCornerShape(18.dp))
                .testTag("puzzle_piece_drop_banner")
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(theme.tubeCompletedGlow.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_puzzle_piece),
                        contentDescription = null,
                        tint = theme.tubeCompletedGlow,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onOpenGallery,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.accent,
                        contentColor = theme.onAccent
                    ),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Gallery", style = MaterialTheme.typography.labelSmall)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss piece drop notification",
                        tint = theme.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
