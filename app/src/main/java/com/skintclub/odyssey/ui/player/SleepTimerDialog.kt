@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.skintclub.odyssey.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.SleepTimerDefaultFadeOutKey
import com.skintclub.odyssey.constants.SleepTimerDefaultFinishCurrentKey
import com.skintclub.odyssey.constants.SleepTimerDefaultMinutesKey
import com.skintclub.odyssey.playback.SleepTimer
import com.skintclub.odyssey.utils.makeTimeString
import com.skintclub.odyssey.utils.rememberPreference

/*
 * Metrolist's sleep timer dialog (GPL-3.0): hours and minutes typed into two big fields, an
 * "End of episode" shortcut, advanced options (finish the current episode, fade out) that fold
 * away, and a saveable default. While a timer runs it shows what's left and offers to cancel.
 */

@Composable
fun SleepTimerDialog(
    sleepTimer: SleepTimer,
    timeLeftMs: Long,
    onDismiss: () -> Unit,
) {
    var defaultMinutes by rememberPreference(SleepTimerDefaultMinutesKey, 15)
    var defaultFinishCurrent by rememberPreference(SleepTimerDefaultFinishCurrentKey, false)
    var defaultFadeOut by rememberPreference(SleepTimerDefaultFadeOutKey, false)

    var hours by rememberSaveable { mutableStateOf((defaultMinutes / 60).toString().padStart(2, '0')) }
    var minutes by rememberSaveable { mutableStateOf((defaultMinutes % 60).toString().padStart(2, '0')) }
    var finishCurrentSong by rememberSaveable { mutableStateOf(defaultFinishCurrent) }
    var fadeOut by rememberSaveable { mutableStateOf(defaultFadeOut) }
    var expanded by rememberSaveable { mutableStateOf(true) }
    val durationMs = sleepTimerDurationMs(hours, minutes)
    val isActive = sleepTimer.isActive
    val stopsAtEpisodeEnd = sleepTimer.pauseWhenSongEnd && sleepTimer.triggerTime == -1L

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    // Taps on the card itself mustn't fall through to the dismissing backdrop.
                    .pointerInput(Unit) { detectTapGestures { } },
                shape = AlertDialogDefaults.shape,
                color = AlertDialogDefaults.containerColor,
                tonalElevation = AlertDialogDefaults.TonalElevation,
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Icon(painterResource(R.drawable.ml_bedtime), contentDescription = null, tint = AlertDialogDefaults.iconContentColor)
                    Text("Sleep timer", style = MaterialTheme.typography.headlineSmall)
                    Column(
                        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (isActive) {
                            Text(
                                if (stopsAtEpisodeEnd) {
                                    "Stopping at the end of this episode"
                                } else {
                                    "${makeTimeString(timeLeftMs.coerceAtLeast(0L))} remaining"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            if (sleepTimer.finishCurrentSong) Text("Finish current episode")
                            if (sleepTimer.fadeOut) Text("Fade out enabled")
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                DurationField(hours, { hours = it }, "Hour", 23, Modifier.weight(1f))
                                Text(
                                    ":",
                                    modifier = Modifier.padding(top = 12.dp),
                                    style = MaterialTheme.typography.displayMedium,
                                )
                                DurationField(minutes, { minutes = it }, "Minute", 59, Modifier.weight(1f), last = true)
                            }
                            FilledTonalButton(
                                onClick = {
                                    sleepTimer.stopAfterCurrentSong(fadeOut)
                                    onDismiss()
                                },
                                shapes = ButtonDefaults.shapes(),
                            ) { Text("End of episode") }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    shape = segmentedGroupShape(isFirst = true, isLast = !expanded, pressed = false),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("Advanced options", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                        val rotation by animateFloatAsState(
                                            if (expanded) 180f else 0f,
                                            MaterialTheme.motionScheme.fastSpatialSpec(),
                                            label = "advancedOptionsArrow",
                                        )
                                        FilledTonalIconButton(
                                            onClick = { expanded = !expanded },
                                            shapes = IconButtonDefaults.shapes(),
                                        ) {
                                            Icon(
                                                painterResource(R.drawable.ml_keyboard_arrow_down),
                                                if (expanded) "Collapse" else "Expand",
                                                Modifier.rotate(rotation),
                                            )
                                        }
                                    }
                                }
                                AnimatedVisibility(
                                    visible = expanded,
                                    enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                                        fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                                    exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                                        fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TimerCheckboxRow("Finish current episode", finishCurrentSong, last = false) { finishCurrentSong = it }
                                        TimerCheckboxRow("Fade out", fadeOut, last = true) { fadeOut = it }
                                    }
                                }
                            }

                            Surface(
                                onClick = {
                                    durationMs?.let {
                                        defaultMinutes = (it / 60_000L).toInt()
                                        defaultFinishCurrent = finishCurrentSong
                                        defaultFadeOut = fadeOut
                                    }
                                },
                                enabled = durationMs != null,
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.extraLarge,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ) {
                                Text("Set as default", Modifier.padding(16.dp), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!isActive) {
                            OutlinedButton(
                                onClick = {
                                    hours = (defaultMinutes / 60).toString().padStart(2, '0')
                                    minutes = (defaultMinutes % 60).toString().padStart(2, '0')
                                    finishCurrentSong = defaultFinishCurrent
                                    fadeOut = defaultFadeOut
                                },
                                shapes = ButtonDefaults.shapes(),
                            ) { Text("Reset") }
                        }
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                            Text(if (isActive) "Close" else "Cancel")
                        }
                        Button(
                            onClick = {
                                if (isActive) {
                                    sleepTimer.clear()
                                } else {
                                    durationMs?.let { sleepTimer.start(it, fadeOut, finishCurrentSong) }
                                }
                                onDismiss()
                            },
                            enabled = isActive || durationMs != null,
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(if (isActive) "Cancel timer" else "OK") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    maximum: Int,
    modifier: Modifier,
    last: Boolean = false,
) {
    val focusManager = LocalFocusManager.current
    var input by remember { mutableStateOf(TextFieldValue(value)) }
    LaunchedEffect(value) {
        if (input.text != value) input = TextFieldValue(value, TextRange(0, value.length))
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = input,
            onValueChange = {
                if (it.text.length <= 2 && it.text.all { char -> char in '0'..'9' }) {
                    input = it
                    onValueChange(it.text)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { if (it.isFocused) input = input.copy(selection = TextRange(0, input.text.length)) }
                .semantics { contentDescription = label },
            textStyle = MaterialTheme.typography.displayMedium.copy(textAlign = TextAlign.Center),
            singleLine = true,
            isError = value.toIntOrNull()?.let { it > maximum } == true,
            shape = MaterialTheme.shapes.small,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                focusedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = if (last) ImeAction.Done else ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Next) },
                onDone = { focusManager.clearFocus() },
            ),
        )
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TimerCheckboxRow(
    text: String,
    checked: Boolean,
    last: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Surface(
        shape = segmentedGroupShape(isFirst = false, isLast = last, pressed = pressed),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = checked,
                    role = Role.Checkbox,
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onValueChange = onCheckedChange,
                ).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Metrolist's segmented list shape: big outer corners on the group's ends, small ones between
 * (rounding fully while pressed). */
@Composable
private fun segmentedGroupShape(
    isFirst: Boolean,
    isLast: Boolean,
    pressed: Boolean,
    outer: Dp = 20.dp,
    inner: Dp = 5.dp,
): Shape {
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val top by animateDpAsState(if (isFirst || pressed) outer else inner, spec, label = "segmentTop")
    val bottom by animateDpAsState(if (isLast || pressed) outer else inner, spec, label = "segmentBottom")
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** Hours and minutes as typed, or null when they're not a valid time over zero. */
private fun sleepTimerDurationMs(hours: String, minutes: String): Long? {
    if (hours.length > 2 || minutes.length > 2 || (hours + minutes).any { it !in '0'..'9' }) return null
    val hour = if (hours.isEmpty()) 0 else hours.toIntOrNull() ?: return null
    val minute = if (minutes.isEmpty()) 0 else minutes.toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return ((hour * 60L + minute) * 60_000L).takeIf { it > 0L }
}
