package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.InfinitySettings
import com.example.data.local.StudioProjectEntity
import com.example.domain.model.CoreModuleId
import com.example.ui.theme.InfinityGold
import com.example.ui.theme.LocalInfinityTokens
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.roundToInt

private enum class BubbleVisualState {
    DOCKED_LINE,
    FLOATING_BUBBLE,
    EXPANDED_PANEL
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingBubbleOverlay(
    currentRoute: String,
    activeProject: StudioProjectEntity?,
    settings: InfinitySettings,
    shieldActive: Boolean,
    onQuickPrompt: (String) -> Unit,
    onCaptureContext: () -> Unit,
    onCompileBuild: () -> Unit,
    onPurgeRam: () -> Unit,
    onToggleQuickShield: () -> Unit,
    onOpenTerminalShizuku: () -> Unit,
    onNavigateModule: (CoreModuleId) -> Unit,
    onPersistBubbleState: (side: String?, yFraction: Float?, hidden: Boolean?) -> Unit
) {
    if (!settings.floatingBubbleEnabled || settings.bubbleHidden) return

    val cs = MaterialTheme.colorScheme
    val tokens = LocalInfinityTokens.current
    val density = LocalDensity.current

    val obsidianVoid = Color(0xFF090710)
    val neonViolet = Color(0xFF9D4EDD)
    val electricBlue = Color(0xFF38BDF8)

    var visualState by remember { mutableStateOf(BubbleVisualState.DOCKED_LINE) }
    var isDragging by remember { mutableStateOf(false) }
    var showComposePreview by remember { mutableStateOf(false) }
    var quickQuery by remember { mutableStateOf("") }
    var lastInteractionEpoch by remember { mutableStateOf(0L) }

    var currentSide by remember(settings.bubbleSide) { mutableStateOf(settings.bubbleSide) }
    var yFraction by remember(settings.bubbleYFraction) { mutableFloatStateOf(settings.bubbleYFraction) }
    var freeOffsetX by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(visualState, isDragging, lastInteractionEpoch, settings.assistantBubbleMagneticSnap) {
        if (visualState == BubbleVisualState.FLOATING_BUBBLE && !isDragging && settings.assistantBubbleMagneticSnap) {
            delay(4200L)
            if (!isDragging && visualState == BubbleVisualState.FLOATING_BUBBLE) {
                visualState = BubbleVisualState.DOCKED_LINE
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val maxW = with(density) { maxWidth.toPx() }.coerceAtLeast(320f)
        val maxH = with(density) { maxHeight.toPx() }.coerceAtLeast(320f)

        val bubbleSizeDp = settings.bubbleSizeDp.dp
        val bubblePx = with(density) { bubbleSizeDp.toPx() }
        val lineWidthDp = (6.dp + (settings.bubbleSizeDp - 40f).coerceAtLeast(0f).dp * 0.08f)
        val lineWidthPx = with(density) { lineWidthDp.toPx() }
        val lineHeightDp = (58.dp + (settings.bubbleSizeDp - 40f).coerceAtLeast(0f).dp * 0.85f)
        val panelWidthPx = with(density) { 300.dp.toPx().coerceAtMost(maxW - 32f) }
        val panelHeightPx = with(density) { 340.dp.toPx().coerceAtMost(maxH - 40f) }

        val targetX = when {
            isDragging -> freeOffsetX.coerceIn(0f, (maxW - bubblePx).coerceAtLeast(0f))
            visualState == BubbleVisualState.EXPANDED_PANEL -> {
                if (currentSide == "left") with(density) { 12.dp.toPx() }
                else (maxW - panelWidthPx - with(density) { 12.dp.toPx() }).coerceAtLeast(12f)
            }
            visualState == BubbleVisualState.DOCKED_LINE -> {
                val touchWrapperPx = with(density) { 20.dp.toPx() }.coerceAtLeast(lineWidthPx)
                if (currentSide == "left") 0f else (maxW - touchWrapperPx).coerceAtLeast(0f)
            }
            else -> {
                val edgeMargin = with(density) { 10.dp.toPx() }
                if (currentSide == "left") edgeMargin else (maxW - bubblePx - edgeMargin).coerceAtLeast(edgeMargin)
            }
        }

        val maxTopY = when (visualState) {
            BubbleVisualState.EXPANDED_PANEL -> (maxH - panelHeightPx - with(density) { 16.dp.toPx() }).coerceAtLeast(12f)
            BubbleVisualState.DOCKED_LINE -> (maxH - with(density) { lineHeightDp.toPx() } - 24f).coerceAtLeast(16f)
            BubbleVisualState.FLOATING_BUBBLE -> (maxH - bubblePx - 24f).coerceAtLeast(16f)
        }
        val targetY = (yFraction * maxH).coerceIn(12f, maxTopY)

        val animX by animateFloatAsState(
            targetValue = targetX,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            label = "bubble_anim_x"
        )
        val animY by animateFloatAsState(
            targetValue = targetY,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            label = "bubble_anim_y"
        )
        val glowElevation by animateDpAsState(
            targetValue = (14f * settings.bubbleGlowIntensity).dp,
            animationSpec = tween(250),
            label = "bubble_glow"
        )

        val baseAlpha = when (visualState) {
            BubbleVisualState.EXPANDED_PANEL -> 1f
            BubbleVisualState.DOCKED_LINE -> (0.72f + settings.bubbleGlowIntensity * 0.28f).coerceIn(0.65f, 1f)
            BubbleVisualState.FLOATING_BUBBLE -> settings.assistantBubbleOpacity.coerceIn(0.45f, 1f)
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(animX.roundToInt(), animY.roundToInt()) }
                .alpha(baseAlpha)
                .pointerInput(visualState, maxW, maxH, settings.assistantBubbleMagneticSnap) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            lastInteractionEpoch = System.currentTimeMillis()
                            if (visualState == BubbleVisualState.DOCKED_LINE) {
                                freeOffsetX = if (currentSide == "left") 4f else (maxW - bubblePx - 4f).coerceAtLeast(4f)
                                visualState = BubbleVisualState.FLOATING_BUBBLE
                            } else if (visualState == BubbleVisualState.FLOATING_BUBBLE) {
                                freeOffsetX = targetX
                            }
                        },
                        onDragEnd = {
                            isDragging = false
                            lastInteractionEpoch = System.currentTimeMillis()
                            if (visualState != BubbleVisualState.EXPANDED_PANEL) {
                                val nextSide = if (freeOffsetX + bubblePx / 2f < maxW / 2f) "left" else "right"
                                currentSide = nextSide
                                val clampedFrac = (yFraction).coerceIn(0.08f, 0.85f)
                                val nearLeftEdge = freeOffsetX <= with(density) { 26.dp.toPx() }
                                val nearRightEdge = freeOffsetX >= (maxW - bubblePx - with(density) { 26.dp.toPx() })
                                if (settings.assistantBubbleMagneticSnap && (nearLeftEdge || nearRightEdge)) {
                                    visualState = BubbleVisualState.DOCKED_LINE
                                }
                                onPersistBubbleState(nextSide, clampedFrac, null)
                            }
                        },
                        onDragCancel = { isDragging = false },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (visualState != BubbleVisualState.EXPANDED_PANEL) {
                                freeOffsetX = (freeOffsetX + dragAmount.x).coerceIn(0f, (maxW - bubblePx).coerceAtLeast(0f))
                                val nextY = ((yFraction * maxH) + dragAmount.y).coerceIn(12f, (maxH - bubblePx - 16f).coerceAtLeast(16f))
                                yFraction = (nextY / maxH).coerceIn(0.08f, 0.85f)
                            }
                        }
                    )
                }
                .testTag("floating_infinity_bubble")
        ) {
            AnimatedContent(
                targetState = visualState,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.86f, animationSpec = tween(220))) togetherWith
                        (fadeOut(tween(180)) + scaleOut(targetScale = 0.86f, animationSpec = tween(180)))
                },
                label = "bubble_morph"
            ) { state ->
                when (state) {
                    BubbleVisualState.DOCKED_LINE -> {
                        // Sleek luminous golden vertical lateral contour integrated into the screen edge
                        val edgeShape = RoundedCornerShape(
                            topStart = if (currentSide == "left") 0.dp else 10.dp,
                            bottomStart = if (currentSide == "left") 0.dp else 10.dp,
                            topEnd = if (currentSide == "left") 10.dp else 0.dp,
                            bottomEnd = if (currentSide == "left") 10.dp else 0.dp
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(20.dp)
                                .height(lineHeightDp + 12.dp)
                                .clickable {
                                    lastInteractionEpoch = System.currentTimeMillis()
                                    visualState = BubbleVisualState.FLOATING_BUBBLE
                                }
                                .testTag("floating_bubble_docked_line")
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(if (currentSide == "left") Alignment.CenterStart else Alignment.CenterEnd)
                                    .width(lineWidthDp)
                                    .height(lineHeightDp)
                                    .shadow(glowElevation, edgeShape, ambientColor = InfinityGold, spotColor = InfinityGold)
                                    .clip(edgeShape)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                neonViolet.copy(alpha = 0.7f * settings.bubbleGlowIntensity),
                                                InfinityGold,
                                                electricBlue.copy(alpha = 0.75f * settings.bubbleGlowIntensity)
                                            )
                                        )
                                    )
                            )
                        }
                    }

                    BubbleVisualState.FLOATING_BUBBLE -> {
                        Surface(
                            color = obsidianVoid.copy(alpha = 0.94f),
                            shape = CircleShape,
                            border = BorderStroke(
                                width = 1.8.dp,
                                brush = Brush.sweepGradient(listOf(InfinityGold, neonViolet, electricBlue, InfinityGold))
                            ),
                            shadowElevation = glowElevation,
                            modifier = Modifier
                                .size(bubbleSizeDp)
                                .clip(CircleShape)
                                .clickable {
                                    lastInteractionEpoch = System.currentTimeMillis()
                                    visualState = BubbleVisualState.EXPANDED_PANEL
                                }
                                .testTag("floating_bubble_orb")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(id = R.drawable.infinity_logo),
                                    contentDescription = "Burbuja flotante Infinity",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(bubbleSizeDp - 12.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }

                    BubbleVisualState.EXPANDED_PANEL -> {
                        Surface(
                            color = obsidianVoid.copy(alpha = 0.97f),
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(
                                width = 1.4.dp,
                                brush = Brush.linearGradient(listOf(InfinityGold, neonViolet, electricBlue))
                            ),
                            shadowElevation = glowElevation + 6.dp,
                            modifier = Modifier.widthIn(min = 276.dp, max = 324.dp)
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column {
                                            Text("Infinity Overlay", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfinityGold)
                                            Text("${activeProject?.name ?: "Ecosistema"} · $currentRoute", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                        }
                                    }
                                    IconButton(
                                        onClick = { onPersistBubbleState(null, null, true) },
                                        modifier = Modifier.size(32.dp).testTag("bubble_hide_button")
                                    ) {
                                        Icon(Icons.Rounded.VisibilityOff, contentDescription = "Ocultar burbuja", tint = cs.onSurfaceVariant, modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(
                                        onClick = { visualState = BubbleVisualState.DOCKED_LINE },
                                        modifier = Modifier.size(32.dp).testTag("bubble_dock_button")
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Acoplar al borde", tint = InfinityGold, modifier = Modifier.size(18.dp))
                                    }
                                }

                                HorizontalDivider(color = tokens.borderColor)

                                OutlinedTextField(
                                    value = quickQuery,
                                    onValueChange = { quickQuery = it },
                                    label = { Text("Consulta rápida (${settings.activeLocalModel})") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Button(
                                        onClick = {
                                            val textToSend = quickQuery.ifBlank { "Asiste con $currentRoute" }
                                            quickQuery = ""
                                            visualState = BubbleVisualState.DOCKED_LINE
                                            onQuickPrompt(textToSend)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = Color(0xFF0A0A0E)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Rounded.QuestionAnswer, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Consultar", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = { visualState = BubbleVisualState.DOCKED_LINE; onCaptureContext() },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Capturar", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(onClick = onPurgeRam, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Purgar RAM", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(onClick = onToggleQuickShield, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                        Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (shieldActive) "Escudo ON" else "Escudo OFF", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = { visualState = BubbleVisualState.DOCKED_LINE; onOpenTerminalShizuku() },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Shizuku", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(onClick = onCompileBuild, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Compilar", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(onClick = { showComposePreview = !showComposePreview }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                                        Icon(Icons.Rounded.Preview, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("UI", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val flipped = if (currentSide == "left") "right" else "left"
                                            currentSide = flipped
                                            onPersistBubbleState(flipped, null, null)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(if (currentSide == "left") "Borde Der." else "Borde Izq.", style = MaterialTheme.typography.labelMedium)
                                    }
                                }

                                Text("Cambio rápido de módulo:", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(
                                        CoreModuleId.STUDIO to Icons.Rounded.Code,
                                        CoreModuleId.TOOLS to Icons.Rounded.Build,
                                        CoreModuleId.SYSTEM to Icons.Rounded.Security,
                                        CoreModuleId.FILES to Icons.Rounded.FolderOpen,
                                        CoreModuleId.BROWSER to Icons.Rounded.Public,
                                        CoreModuleId.TERMINAL to Icons.Rounded.Terminal
                                    ).forEach { (mod, icon) ->
                                        FilterChip(
                                            selected = currentRoute == mod.route,
                                            onClick = { visualState = BubbleVisualState.DOCKED_LINE; onNavigateModule(mod) },
                                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                            label = { Text(mod.title.substringBefore(" "), style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }

                                if (showComposePreview) {
                                    val previewSummary = remember(activeProject?.schematicJson) {
                                        runCatching {
                                            val root = JSONObject(activeProject?.schematicJson ?: "{}")
                                            val count = root.optJSONArray("screens")?.length() ?: 0
                                            "Esquemático Compose: $count pantallas · ${activeProject?.name ?: "N/D"}"
                                        }.getOrDefault("Vista previa Compose en proceso lista")
                                    }
                                    Surface(
                                        color = tokens.cardColor,
                                        shape = MaterialTheme.shapes.small,
                                        border = BorderStroke(1.dp, tokens.borderColor),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(previewSummary, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = cs.onSurface, modifier = Modifier.padding(8.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
