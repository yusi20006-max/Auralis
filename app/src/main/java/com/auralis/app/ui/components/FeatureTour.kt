package com.auralis.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.content.Context

data class FeatureTourStep(
    val targetId: String,
    val title: String,
    val description: String,
)

private class FeatureTourRegistry {
    private var hostCoordinates: LayoutCoordinates? = null
    private val targetCoordinates = mutableMapOf<String, LayoutCoordinates>()
    val targets = mutableStateMapOf<String, Rect>()
    var replayToken by mutableStateOf(0)
    var optInToken by mutableStateOf(0)
    var activeTargetId by mutableStateOf<String?>(null)

    fun setHost(coordinates: LayoutCoordinates) {
        hostCoordinates = coordinates
        targetCoordinates.forEach { (id, target) -> updateBounds(id, target) }
    }

    fun update(id: String, coordinates: LayoutCoordinates) {
        targetCoordinates[id] = coordinates
        updateBounds(id, coordinates)
    }

    private fun updateBounds(id: String, coordinates: LayoutCoordinates) {
        val host = hostCoordinates ?: return
        if (!host.isAttached || !coordinates.isAttached) return
        val origin = host.localPositionOf(coordinates, Offset.Zero)
        targets[id] = Rect(
            origin.x,
            origin.y,
            origin.x + coordinates.size.width,
            origin.y + coordinates.size.height,
        )
    }
}

private val LocalFeatureTourRegistry = compositionLocalOf<FeatureTourRegistry?> { null }

@Composable
fun FeatureTourIsHosted(): Boolean = LocalFeatureTourRegistry.current != null

fun Modifier.featureTourTarget(targetId: String): Modifier = composed {
    val registry = LocalFeatureTourRegistry.current
    val requester = remember(targetId) { BringIntoViewRequester() }
    LaunchedEffect(registry?.activeTargetId == targetId) {
        if (registry?.activeTargetId == targetId) runCatching { requester.bringIntoView() }
    }
    if (registry == null) this else this
        .bringIntoViewRequester(requester)
        .onGloballyPositioned { coordinates -> registry.update(targetId, coordinates) }
}

object FeatureTourPreferences {
    private const val FILE = "auralis_feature_tours"
    private const val ENABLED_KEY = "enabled"
    private const val PROMPTED_KEY = "prompted"

    internal fun hasPrompted(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(PROMPTED_KEY, false)

    internal fun markPrompted(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(PROMPTED_KEY, true).apply()
    }

    internal fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(ENABLED_KEY, false)

    internal fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(ENABLED_KEY, enabled).apply()
    }

    internal fun completed(context: Context, screen: String): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("done_$screen", false)

    internal fun progress(context: Context, screen: String): Int =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt("step_$screen", 0)

    internal fun saveProgress(context: Context, screen: String, index: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt("step_$screen", index).apply()
    }

    internal fun finish(context: Context, screen: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean("done_$screen", true)
            .remove("step_$screen")
            .apply()
    }

    internal fun resetAll(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().clear().apply()
    }
}

@Composable
fun FeatureTourHost(
    screenKey: String,
    steps: List<FeatureTourStep>,
    replayRequest: Int = 0,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val registry = remember(screenKey) { FeatureTourRegistry() }
    var optedIn by remember {
        mutableStateOf(FeatureTourPreferences.isEnabled(context))
    }
    var showOptInPrompt by remember {
        mutableStateOf(steps.isNotEmpty() && !FeatureTourPreferences.hasPrompted(context))
    }
    var active by remember(screenKey) {
        mutableStateOf(
            optedIn && FeatureTourPolicy.shouldStart(
                completed = FeatureTourPreferences.completed(context, screenKey),
                stepCount = steps.size,
            ),
        )
    }
    var stepIndex by remember(screenKey) {
        mutableStateOf(FeatureTourPolicy.initialIndex(FeatureTourPreferences.progress(context, screenKey), steps.size))
    }

    LaunchedEffect(registry.optInToken) {
        if (registry.optInToken > 0 && enabled) {
            optedIn = true
            active = steps.isNotEmpty()
            stepIndex = 0
        }
    }

    LaunchedEffect(replayRequest, registry.replayToken, screenKey, enabled, optedIn) {
        if (enabled && optedIn && (replayRequest > 0 || registry.replayToken > 0)) {
            stepIndex = 0
            active = steps.isNotEmpty()
        }
    }
    SideEffect {
        registry.activeTargetId = steps.getOrNull(stepIndex)?.targetId.takeIf { enabled && optedIn && active }
        if (enabled && optedIn && active) FeatureTourPreferences.saveProgress(context, screenKey, stepIndex)
    }
    LaunchedEffect(active, stepIndex, screenKey) {
        val targetId = steps.getOrNull(stepIndex)?.targetId ?: return@LaunchedEffect
        if (enabled && active && registry.targets[targetId] == null) {
            delay(900)
            if (registry.targets[targetId] == null && active) {
                if (stepIndex < steps.lastIndex) stepIndex += 1
                else {
                    FeatureTourPreferences.finish(context, screenKey)
                    active = false
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { registry.setHost(it) },
    ) {
        CompositionLocalProvider(LocalFeatureTourRegistry provides registry) {
            content()
        }

        val step = steps.getOrNull(stepIndex)
        val target = step?.let { registry.targets[it.targetId] }
        if (showOptInPrompt) {
            AlertDialog(
                onDismissRequest = {
                    FeatureTourPreferences.markPrompted(context)
                    FeatureTourPreferences.setEnabled(context, false)
                    optedIn = false
                    showOptInPrompt = false
                },
                title = { Text("راهنمای تعاملی Auralis") },
                text = { Text("مایلی راهنمای کوتاهی برای آشنایی با امکانات این بخش نمایش داده شود؟ هر زمان بخواهی می‌توانی دوباره آن را فعال کنی.") },
                confirmButton = {
                    TextButton(onClick = {
                        FeatureTourPreferences.markPrompted(context)
                        FeatureTourPreferences.setEnabled(context, true)
                        optedIn = true
                        showOptInPrompt = false
                        stepIndex = FeatureTourPolicy.initialIndex(FeatureTourPreferences.progress(context, screenKey), steps.size)
                        active = steps.isNotEmpty()
                    }) { Text("بله، راهنما فعال شود") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        FeatureTourPreferences.markPrompted(context)
                        FeatureTourPreferences.setEnabled(context, false)
                        optedIn = false
                        showOptInPrompt = false
                        active = false
                    }) { Text("فعلاً نه") }
                },
            )
        }

        if (enabled && optedIn && active && step != null && target != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.64f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ) { }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(target.center.x, target.center.y)
                    val radius = (maxOf(target.width, target.height) / 2f + 13.dp.toPx()).coerceAtLeast(28.dp.toPx())
                    drawCircle(
                        color = Color(0xFF37D6B0),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    drawCircle(
                        color = Color(0x5537D6B0),
                        radius = radius + 5.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    shadowElevation = 12.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF37D6B0)),
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = "${stepIndex + 1} از ${steps.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = {
                                FeatureTourPreferences.finish(context, screenKey)
                                active = false
                            }) { Text("رد کردن") }
                        }
                        Text(step.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(step.description, style = MaterialTheme.typography.bodyLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                enabled = stepIndex > 0,
                                onClick = { stepIndex = FeatureTourPolicy.previousIndex(stepIndex, steps.size) },
                            ) { Text("قبلی") }
                            TextButton(onClick = {
                                if (stepIndex == steps.lastIndex) {
                                    FeatureTourPreferences.finish(context, screenKey)
                                    active = false
                                } else {
                                    stepIndex = FeatureTourPolicy.nextIndex(stepIndex, steps.size)
                                }
                            }) {
                                Text(if (stepIndex == steps.lastIndex) "پایان" else "بعدی")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FeatureTourReplayAction(
    modifier: Modifier = Modifier,
    label: String = "مشاهده دوباره راهنمای امکانات",
) {
    val registry = LocalFeatureTourRegistry.current
    val context = LocalContext.current
    TextButton(
        modifier = modifier,
        onClick = {
            FeatureTourPreferences.setEnabled(context, true)
            FeatureTourPreferences.markPrompted(context)
            registry?.let {
                it.optInToken += 1
                it.replayToken += 1
            }
        },
    ) { Text(label) }
}
