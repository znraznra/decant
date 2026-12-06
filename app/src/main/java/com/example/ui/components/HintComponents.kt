package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.COIN_REWARD_DAILY_CHECKIN
import com.example.domain.COIN_REWARD_MINI_PUZZLE
import com.example.domain.HINT_REWARD_DAILY_CHALLENGE
import com.example.domain.HINT_REWARD_DAILY_CHECKIN
import com.example.domain.HINT_REWARD_LEVEL_INTERVAL
import com.example.domain.HINT_REWARD_MINI_PUZZLE
import com.example.ui.theme.StudioThemeSpec
import com.example.ui.viewmodel.EarnHintsUiState
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val HINT_ARC_DASH = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)

@Composable
fun HintMoveOverlay(
    fromLip: Offset,
    toLip: Offset,
    isSourceSelected: Boolean,
    theme: StudioThemeSpec,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "hintOverlay")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hintPulse"
    )
    val bob by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hintBob"
    )

    val arcPath = remember { Path() }
    val arrowPath = remember { Path() }
    val focusAnchor = if (isSourceSelected) toLip else fromLip
    val badgeColor = if (isSourceSelected) theme.tubeCompletedGlow else theme.accent

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("hint_move_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midX = (fromLip.x + toLip.x) * 0.5f
            val controlY = minOf(fromLip.y, toLip.y) - 46.dp.toPx()
            val startY = fromLip.y - 6.dp.toPx()
            val endY = toLip.y - 6.dp.toPx()

            arcPath.rewind()
            arcPath.moveTo(fromLip.x, startY)
            arcPath.quadraticTo(midX, controlY, toLip.x, endY)

            drawPath(
                path = arcPath,
                color = badgeColor.copy(alpha = 0.88f),
                style = Stroke(
                    width = 3.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = HINT_ARC_DASH
                )
            )

            val tangentAngle = atan2((endY - controlY).toDouble(), (toLip.x - midX).toDouble()).toFloat()
            val headLen = 11.dp.toPx()
            val leftAngle = tangentAngle - 2.55f
            val rightAngle = tangentAngle + 2.55f
            arrowPath.rewind()
            arrowPath.moveTo(toLip.x + cos(leftAngle) * headLen, endY + sin(leftAngle) * headLen)
            arrowPath.lineTo(toLip.x, endY)
            arrowPath.lineTo(toLip.x + cos(rightAngle) * headLen, endY + sin(rightAngle) * headLen)
            drawPath(
                path = arrowPath,
                color = badgeColor,
                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
            )

            val tapCenter = Offset(focusAnchor.x, focusAnchor.y + 18.dp.toPx())
            drawCircle(
                color = badgeColor.copy(alpha = (1f - pulse) * 0.65f),
                radius = (11f + pulse * 18f).dp.toPx(),
                center = tapCenter,
                style = Stroke(width = 2.6.dp.toPx())
            )
        }

        Surface(
            color = badgeColor,
            contentColor = theme.onAccent,
            shape = CircleShape,
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (focusAnchor.x - 42.dp.toPx()).roundToInt(),
                        y = (focusAnchor.y - 34.dp.toPx() + bob * 4.dp.toPx()).roundToInt()
                    )
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lightbulb),
                    contentDescription = null,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (isSourceSelected) "Pour here" else "Tap first",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
fun HintFeedbackBanner(
    message: String?,
    theme: StudioThemeSpec,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(visible = message != null) {
        Surface(
            color = theme.cardBackground,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(vertical = 4.dp)
                .border(1.dp, theme.accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                .testTag("hint_feedback_banner")
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lightbulb),
                    contentDescription = null,
                    tint = theme.accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = theme.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss message",
                        tint = theme.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun EarnHintsDialog(
    state: EarnHintsUiState,
    hintBalance: Int,
    dailyCheckInAvailable: Boolean,
    completedCount: Int,
    colorblindEnabled: Boolean,
    theme: StudioThemeSpec,
    onClaimDailyHint: () -> Unit,
    onMiniTubeClick: (Int) -> Unit,
    onResetMiniPuzzle: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isVisible) return

    val progressTowardNext = completedCount % HINT_REWARD_LEVEL_INTERVAL

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = theme.cardBackground,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(theme.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_lightbulb),
                            contentDescription = null,
                            tint = theme.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = "Earn Hints",
                        style = MaterialTheme.typography.titleLarge,
                        color = theme.textPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(theme.accentSoft)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("earn_hints_balance_badge")
                ) {
                    Text(
                        text = "$hintBalance Left",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = theme.accent
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                state.feedbackMessage?.let { msg ->
                    Surface(
                        color = theme.tubeCompletedGlow.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, theme.tubeCompletedGlow.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }

                // 1. Daily Free Flask
                Surface(
                    color = theme.backgroundTop.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Daily Free Flask (+$HINT_REWARD_DAILY_CHECKIN Hint, +$COIN_REWARD_DAILY_CHECKIN Coins)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = theme.textPrimary
                            )
                            Text(
                                text = if (dailyCheckInAvailable) "Ready to claim today" else "Claimed today — resets tomorrow",
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = onClaimDailyHint,
                            enabled = dailyCheckInAvailable,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = theme.accent,
                                contentColor = theme.onAccent
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("claim_daily_hint_button")
                        ) {
                            Text(if (dailyCheckInAvailable) "Claim" else "Done")
                        }
                    }
                }

                // 2. Quick Bonus Sort Mini-Puzzle (+1 Hint immediately on solve)
                Surface(
                    color = theme.backgroundTop.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Potion Spark (+$HINT_REWARD_MINI_PUZZLE Hint, +$COIN_REWARD_MINI_PUZZLE Coins)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = theme.textPrimary
                                )
                                Text(
                                    text = "Sort these 3 flasks to earn a hint and coins right away",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textSecondary
                                )
                            }
                            IconButton(
                                onClick = { onResetMiniPuzzle(state.miniSolvedAwarded) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("mini_puzzle_reset_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Reset or new bonus puzzle",
                                    tint = theme.accent
                                )
                            }
                        }

                        if (state.miniTubes.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                state.miniTubes.forEachIndexed { idx, tube ->
                                    WaterTubeItem(
                                        index = idx,
                                        tube = tube,
                                        theme = theme,
                                        isSelected = state.miniSelectedIndex == idx,
                                        isValidTarget = false,
                                        shakeTrigger = 0,
                                        pourAnimation = null,
                                        colorblindEnabled = colorblindEnabled,
                                        tubeWidth = 42.dp,
                                        tubeHeight = 104.dp,
                                        onClick = { onMiniTubeClick(idx) }
                                    )
                                }
                            }
                        }

                        if (state.miniSolvedAwarded) {
                            OutlinedButton(
                                onClick = { onResetMiniPuzzle(true) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("mini_puzzle_next_button")
                            ) {
                                Text("Play Another Bonus Flask (+1)", color = theme.accent)
                            }
                        }
                    }
                }

                // 3. Stage & Daily Milestone Tracker
                Surface(
                    color = theme.backgroundTop.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Play Milestones",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = theme.textPrimary
                        )
                        Text(
                            text = "• Every $HINT_REWARD_LEVEL_INTERVAL new levels cleared: +1 Hint ($progressTowardNext/$HINT_REWARD_LEVEL_INTERVAL)",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textSecondary
                        )
                        Text(
                            text = "• Clear Daily Challenge: +$HINT_REWARD_DAILY_CHALLENGE Hints",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = theme.accent,
                    contentColor = theme.onAccent
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("close_earn_hints_button")
            ) {
                Text("Done")
            }
        }
    )
}
