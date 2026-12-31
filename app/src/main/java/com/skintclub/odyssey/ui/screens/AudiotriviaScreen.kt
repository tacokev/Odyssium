@file:kotlin.OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.skintclub.odyssey.ui.screens

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.format.DateUtils
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.skintclub.odyssey.LocalDownloadUtil
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.R
import com.skintclub.odyssey.audiotrivia.AudiotriviaAnswer
import com.skintclub.odyssey.audiotrivia.AudiotriviaHistory
import com.skintclub.odyssey.audiotrivia.AudiotriviaRound
import com.skintclub.odyssey.audiotrivia.AudiotriviaSession
import com.skintclub.odyssey.audiotrivia.AudiotriviaVerdict
import com.skintclub.odyssey.audiotrivia.audiotriviaAnswerOf
import com.skintclub.odyssey.audiotrivia.audiotriviaSuggestions
import com.skintclub.odyssey.audiotrivia.judgeAudiotriviaGuess
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.constants.AudiotriviaAutocompleteKey
import com.skintclub.odyssey.constants.AudiotriviaClipSecondsKey
import com.skintclub.odyssey.constants.AudiotriviaRequirePartKey
import com.skintclub.odyssey.playback.odysseyNetworkDataSource
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaItem
import com.skintclub.odyssey.playback.resolveOdysseyDataSpec
import com.skintclub.odyssey.ui.component.PreferenceEntry
import com.skintclub.odyssey.ui.component.PreferenceGroup
import com.skintclub.odyssey.ui.component.SwitchPreference
import com.skintclub.odyssey.utils.rememberPreference
import com.skintclub.odyssey.viewmodels.OdysseyViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Route pattern for [AudiotriviaScreen]. [audiotriviaRoute] fills it in. */
const val AUDIOTRIVIA_ROUTE = "audiotrivia?quick={quick}"

/** The start page, or with [quick] (holding the dice button) straight into a game. */
fun audiotriviaRoute(quick: Boolean = false) = "audiotrivia?quick=$quick"

const val AUDIOTRIVIA_DEFAULT_CLIP_SECONDS = 30
private const val MIN_CLIP_SECONDS = 10
private const val MAX_CLIP_SECONDS = 50

private enum class Phase { START, WAITING, LOADING, PLAYING, REVEAL, OVER }

private val Phase.inGame get() = this != Phase.START && this != Phase.OVER

/**
 * Audiotrivia: a random clip from a random (non-bonus) episode, and the episode's name to type
 * in before it runs out. Opens on a start page (settings and past sessions); during a game the
 * keyboard stays up the whole time so a guess is only ever a few keystrokes away.
 *
 * Plays through its own small player rather than the app's, so the game's episodes never show
 * up in the mini player, the queue or history (which would give the answer away). It takes
 * audio focus, which pauses whatever the app was playing.
 */
@Composable
fun AudiotriviaScreen(
    navController: NavController,
    viewModel: OdysseyViewModel,
    quickStart: Boolean,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val downloadCache = LocalDownloadUtil.current.downloadCache
    val playerConnection = LocalPlayerConnection.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    val clip = remember { TriviaClipPlayer(context, downloadCache) }
    DisposableEffect(clip) { onDispose { clip.release() } }

    val (clipSeconds, onClipSecondsChange) = rememberPreference(AudiotriviaClipSecondsKey, defaultValue = AUDIOTRIVIA_DEFAULT_CLIP_SECONDS)
    val (requirePart, onRequirePartChange) = rememberPreference(AudiotriviaRequirePartKey, defaultValue = false)
    val (autocomplete, onAutocompleteChange) = rememberPreference(AudiotriviaAutocompleteKey, defaultValue = false)

    LaunchedEffect(Unit) { AudiotriviaHistory.load(context) }
    val history by AudiotriviaHistory.sessions.collectAsState()

    val albums by viewModel.albums.collectAsState()
    val pool = remember(albums) { viewModel.everyEpisode().filter { (it["id"] as? String).orEmpty().isNotBlank() } }
    // Every possible answer, for autocomplete: with or without parts, to match the setting.
    val answerNames = remember(pool, requirePart) {
        pool.map { audiotriviaAnswerOf(it).let { answer -> if (requirePart) answer.full else answer.base } }.distinct().sorted()
    }

    var session by remember { mutableIntStateOf(if (quickStart) 1 else 0) }
    var phase by remember { mutableStateOf(if (quickStart) Phase.WAITING else Phase.START) }
    var round by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var bestStreak by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var guess by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }
    var current by remember { mutableStateOf<AudiotriviaAnswer?>(null) }
    var solved by remember { mutableStateOf(false) }
    var skipped by remember { mutableStateOf(false) }
    var revealSkipped by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf<AudiotriviaRound?>(null) }
    var confetti by remember { mutableIntStateOf(0) }
    var sessionStartedAt by remember { mutableLongStateOf(0L) }
    var sessionClipSeconds by remember { mutableIntStateOf(clipSeconds) }
    var sessionRequirePart by remember { mutableStateOf(requirePart) }
    val wrongGuesses = remember { mutableStateListOf<String>() }
    val rounds = remember { mutableStateListOf<AudiotriviaRound>() }
    var finished by remember { mutableStateOf<AudiotriviaSession?>(null) }
    var viewing by remember { mutableStateOf<AudiotriviaSession?>(null) }
    val shake = remember { Animatable(0f) }
    val focusRequester = remember { FocusRequester() }

    fun buildSession() = AudiotriviaSession(
        startedAt = sessionStartedAt,
        endedAt = System.currentTimeMillis(),
        clipSeconds = sessionClipSeconds,
        requirePartName = sessionRequirePart,
        autocomplete = autocomplete,
        score = score,
        bestStreak = bestStreak,
        rounds = rounds.toList(),
    )

    fun startSession() {
        finished = null
        viewing = null
        phase = Phase.WAITING
        session++
    }

    fun endSession() {
        clip.stop()
        focusManager.clearFocus()
        if (rounds.isEmpty()) {
            phase = Phase.START
        } else {
            val done = buildSession()
            AudiotriviaHistory.add(context, done)
            rounds.clear()
            finished = done
            phase = Phase.OVER
        }
    }

    // Leaving mid-game (back to the app, not the system back - that ends the session) still
    // saves what was played.
    DisposableEffect(Unit) {
        onDispose { if (rounds.isNotEmpty()) AudiotriviaHistory.add(context, buildSession()) }
    }

    BackHandler(enabled = phase != Phase.START || viewing != null) {
        when {
            phase.inGame -> endSession()
            viewing != null -> viewing = null
            else -> phase = Phase.START
        }
    }

    fun submit() {
        if (phase == Phase.REVEAL) {
            revealSkipped = true
            return
        }
        val answer = current
        if (phase != Phase.PLAYING || answer == null || guess.isBlank()) return
        when (val verdict = judgeAudiotriviaGuess(guess, answer, sessionRequirePart)) {
            AudiotriviaVerdict.RIGHT -> solved = true
            else -> {
                wrongGuesses.add(guess.trim())
                feedback = when (verdict) {
                    AudiotriviaVerdict.WRONG_PART -> "Right story - which part?"
                    AudiotriviaVerdict.CLOSE -> "So close!"
                    else -> "Nope - keep listening"
                }
                view.reject()
                scope.launch {
                    shake.snapTo(0f)
                    shake.animateTo(
                        0f,
                        keyframes {
                            durationMillis = 420
                            -22f at 50
                            18f at 110
                            -12f at 180
                            8f at 250
                            -3f at 330
                        },
                    )
                }
            }
        }
    }

    // The game loop: one round after another until the session's ended. The next clip loads
    // while the last round's answer is still showing, so rounds flow straight into each other.
    // Leaving the game phases restarts this effect, which cancels the running loop.
    LaunchedEffect(session, pool.isNotEmpty(), phase.inGame) {
        if (!phase.inGame || pool.isEmpty()) return@LaunchedEffect
        playerConnection?.player?.pause()
        rounds.clear(); score = 0; streak = 0; bestStreak = 0; round = 0
        sessionStartedAt = System.currentTimeMillis()
        sessionClipSeconds = clipSeconds.coerceIn(MIN_CLIP_SECONDS, MAX_CLIP_SECONDS)
        sessionRequirePart = requirePart
        val clipMs = sessionClipSeconds * 1000L
        val bag = ArrayDeque<Map<String, Any>>()
        fun next(): Map<String, Any> {
            if (bag.isEmpty()) bag.addAll(pool.shuffled())
            return bag.removeFirst()
        }
        var failures = 0
        var episode = next()
        phase = Phase.LOADING
        var start = clip.load(episode, clipMs)
        while (true) {
            if (start == null) {
                if (++failures >= 3) {
                    feedback = "Couldn't load any clips - check your connection"
                    phase = Phase.WAITING
                    return@LaunchedEffect
                }
                episode = next()
                phase = Phase.LOADING
                start = clip.load(episode, clipMs)
                continue
            }
            failures = 0
            val answer = audiotriviaAnswerOf(episode)
            current = answer
            round++
            solved = false; skipped = false; feedback = null; progress = 0f
            wrongGuesses.clear()
            val imageUrl = (episode["image_medium"] as? String)?.takeIf { it.isNotBlank() }
                ?: (episode["image_large"] as? String)
            // Fetched while the clip plays, so the cover's there the moment it's revealed -
            // the full-size art often takes longer to download than the answer stays up.
            imageUrl?.let { context.imageLoader.enqueue(revealCoverRequest(context, it)) }
            phase = Phase.PLAYING
            clip.play()
            var elapsed = 0L
            while (!solved && !skipped) {
                withFrameMillis { }
                elapsed = (clip.position - start).coerceIn(0L, clipMs)
                progress = elapsed / clipMs.toFloat()
                // Fade in at the start and out at the end, rather than chopping mid-word.
                clip.volume = min(1f, min(elapsed / 400f, (clipMs - elapsed) / 700f)).coerceAtLeast(0f)
                if (elapsed >= clipMs || clip.ended) break
            }
            clip.pause()
            val shownTitle = answer.full
            val points = if (solved) {
                streak++
                bestStreak = max(bestStreak, streak)
                // 100 for getting it, up to 100 more for speed, and a little extra per streak.
                (100 + (100 * (1f - progress)).roundToInt() + 10 * (streak - 1).coerceAtMost(10)).also {
                    score += it
                    confetti++
                    view.confirm()
                }
            } else {
                streak = 0
                0
            }
            val result = AudiotriviaRound(
                episodeId = episode["id"] as? String ?: "",
                title = shownTitle,
                imageUrl = imageUrl,
                clipStartMs = start,
                correct = solved,
                skipped = skipped && !solved,
                answerMs = if (solved) elapsed else null,
                points = points,
                wrongGuesses = wrongGuesses.toList(),
            )
            rounds.add(result)
            lastResult = result
            guess = ""
            revealSkipped = false
            phase = Phase.REVEAL
            // The answer shows for a moment (a tap, or Send, cuts it short) while the next
            // clip loads behind it.
            episode = next()
            val nextClip = async { clip.load(episode, clipMs) }
            val revealUntil = System.currentTimeMillis() + if (result.correct) 1100L else 1900L
            while (!revealSkipped && System.currentTimeMillis() < revealUntil) withFrameMillis { }
            if (!nextClip.isCompleted) phase = Phase.LOADING
            start = nextClip.await()
        }
    }

    // Keyboard up for the whole game.
    LaunchedEffect(phase.inGame) {
        if (phase.inGame) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(colors.surface)) {
        AnimatedContent(
            targetState = phase == Phase.START,
            transitionSpec = {
                (fadeIn(tween(220)) + scaleIn(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow), initialScale = 0.94f)) togetherWith
                    fadeOut(tween(150))
            },
            label = "audiotriviaPage",
        ) { onStartPage ->
            if (onStartPage) {
                AudiotriviaStartPage(
                    sessions = history,
                    clipSeconds = clipSeconds,
                    onClipSecondsChange = onClipSecondsChange,
                    requirePart = requirePart,
                    onRequirePartChange = onRequirePartChange,
                    autocomplete = autocomplete,
                    onAutocompleteChange = onAutocompleteChange,
                    onStart = ::startSession,
                    onOpenSession = { viewing = it },
                    onBack = navController::navigateUp,
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        // A tap anywhere moves on from the answer.
                        .pointerInput(Unit) {
                            detectTapGestures { if (phase == Phase.REVEAL) revealSkipped = true }
                        },
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(horizontal = 20.dp),
                    ) {
                        // Score, streak and the end button.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Score", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                                AnimatedContent(
                                    targetState = score,
                                    transitionSpec = {
                                        (slideInVertically(spring(Spring.DampingRatioMediumBouncy)) { it } + fadeIn()) togetherWith
                                            (slideOutVertically { -it } + fadeOut())
                                    },
                                    label = "score",
                                ) { value ->
                                    Text("$value", style = MaterialTheme.typography.headlineMediumEmphasized)
                                }
                            }
                            AnimatedVisibility(visible = streak >= 2, enter = scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn(), exit = fadeOut()) {
                                Surface(shape = CircleShape, color = colors.tertiaryContainer, modifier = Modifier.padding(end = 12.dp)) {
                                    Text(
                                        "$streak in a row",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                            FilledTonalButton(onClick = ::endSession, shapes = ButtonDefaults.shapes()) {
                                Icon(painterResource(R.drawable.stop), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("End")
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        Text(
                            if (round > 0) "Round $round" else "Audiotrivia",
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))

                        // The clip: a ring that runs down over the clip around a bouncing
                        // equalizer, turning into the episode's cover when the answer's revealed.
                        val pulse = remember { Animatable(1f) }
                        LaunchedEffect(confetti) {
                            if (confetti == 0) return@LaunchedEffect
                            pulse.snapTo(1.12f)
                            pulse.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(200.dp)
                                .graphicsLayer {
                                    scaleX = pulse.value
                                    scaleY = pulse.value
                                },
                        ) {
                            ClipRing(phase = phase, progress = progress, modifier = Modifier.fillMaxSize())
                            AnimatedContent(
                                targetState = if (phase == Phase.REVEAL) lastResult else null,
                                transitionSpec = {
                                    (scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), initialScale = 0.6f) + fadeIn()) togetherWith
                                        fadeOut(tween(150))
                                },
                                label = "clipCenter",
                            ) { reveal ->
                                if (reveal != null) {
                                    AsyncImage(
                                        model = reveal.imageUrl?.let { revealCoverRequest(context, it) },
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(REVEAL_COVER_DP.dp)
                                            .clip(MaterialShapes.Cookie9Sided.toShape())
                                            .background(colors.surfaceVariant),
                                    )
                                } else if (phase == Phase.LOADING || phase == Phase.WAITING) {
                                    LoadingIndicator(modifier = Modifier.size(96.dp))
                                } else {
                                    ClipCookie(spinning = phase == Phase.PLAYING, size = 156.dp) {
                                        Equalizer(
                                            active = phase == Phase.PLAYING,
                                            color = colors.onPrimaryContainer,
                                            modifier = Modifier.size(88.dp, 52.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(20.dp))

                        // What happened: the answer once revealed, otherwise a nudge after a wrong guess.
                        val message = when {
                            phase == Phase.REVEAL && lastResult?.correct == true -> "Correct! +${lastResult?.points}"
                            phase == Phase.REVEAL -> "It was…"
                            phase == Phase.LOADING -> "Finding a clip…"
                            phase == Phase.WAITING && feedback == null -> "Loading episodes…"
                            else -> feedback ?: "What episode is this?"
                        }
                        AnimatedContent(
                            targetState = message,
                            transitionSpec = { (fadeIn() + slideInVertically { it / 2 }) togetherWith fadeOut() },
                            label = "message",
                        ) { text ->
                            Text(
                                text,
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                color = when {
                                    phase == Phase.REVEAL && lastResult?.correct == true -> colors.primary
                                    text == feedback && phase == Phase.PLAYING -> colors.error
                                    else -> colors.onSurface
                                },
                                textAlign = TextAlign.Center,
                            )
                        }
                        AnimatedVisibility(visible = phase == Phase.REVEAL, enter = fadeIn(tween(250, delayMillis = 120)) + slideInVertically { it / 3 }, exit = fadeOut()) {
                            Text(
                                lastResult?.title.orEmpty(),
                                style = MaterialTheme.typography.headlineSmallEmphasized,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        // Matching episode names, just above the keyboard; tapping one guesses it.
                        val suggestions = remember(guess, answerNames, autocomplete) {
                            if (autocomplete) audiotriviaSuggestions(guess, answerNames) else emptyList()
                        }
                        AnimatedVisibility(
                            visible = phase == Phase.PLAYING && suggestions.isNotEmpty(),
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                            ) {
                                items(suggestions, key = { it }) { name ->
                                    SuggestionChip(
                                        onClick = {
                                            guess = name
                                            submit()
                                        },
                                        label = { Text(name, maxLines = 1) },
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                            }
                        }

                        // The guess box, which keeps the keyboard up: submitting doesn't dismiss it.
                        OutlinedTextField(
                            value = guess,
                            onValueChange = {
                                guess = it
                                if (phase == Phase.PLAYING) feedback = null
                            },
                            singleLine = true,
                            shape = CircleShape,
                            placeholder = { Text(if (sessionRequirePart) "Episode name (and part)" else "Episode name") },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submit() }),
                            trailingIcon = {
                                IconButton(onClick = ::submit, enabled = phase == Phase.PLAYING && guess.isNotBlank()) {
                                    Icon(painterResource(R.drawable.arrow_forward), contentDescription = "Guess")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .graphicsLayer { translationX = shake.value.dp.toPx() },
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        ) {
                            Text(
                                "${rounds.count { it.correct }} of ${rounds.size} right",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalButton(
                                onClick = { skipped = true },
                                enabled = phase == Phase.PLAYING,
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text("Skip")
                                Spacer(Modifier.width(4.dp))
                                Icon(painterResource(R.drawable.skip_next), contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        ConfettiBurst(trigger = confetti, modifier = Modifier.fillMaxSize())

        // The summary: at the end of a game, or a past session opened from the start page.
        val summary = if (phase == Phase.OVER) finished else viewing
        AnimatedVisibility(
            visible = summary != null,
            enter = fadeIn(tween(250)) + scaleIn(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow), initialScale = 0.92f),
            exit = fadeOut(),
        ) {
            // Keeps showing the last session while fading out.
            var shown by remember { mutableStateOf(summary) }
            if (summary != null) shown = summary
            shown?.let { s ->
                SessionSummary(
                    session = s,
                    isPast = phase != Phase.OVER,
                    onPlayAgain = ::startSession,
                    onDone = {
                        if (phase == Phase.OVER) phase = Phase.START else viewing = null
                    },
                )
            }
        }
    }
}

@Composable
private fun AudiotriviaStartPage(
    sessions: List<AudiotriviaSession>?,
    clipSeconds: Int,
    onClipSecondsChange: (Int) -> Unit,
    requirePart: Boolean,
    onRequirePartChange: (Boolean) -> Unit,
    autocomplete: Boolean,
    onAutocompleteChange: (Boolean) -> Unit,
    onStart: () -> Unit,
    onOpenSession: (AudiotriviaSession) -> Unit,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    // Moved locally while dragging, saved when let go.
    var sliderValue by remember(clipSeconds) { mutableFloatStateOf(clipSeconds.toFloat()) }
    LazyColumn(
        contentPadding = WindowInsets.safeDrawing.asPaddingValues(),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                }
            }
        }
        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            ) {
                ClipCookie(spinning = true, size = 148.dp) {
                    Equalizer(active = true, color = colors.onPrimaryContainer, modifier = Modifier.size(80.dp, 48.dp))
                }
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Audiotrivia", style = MaterialTheme.typography.displaySmallEmphasized)
                    Surface(
                        shape = CircleShape,
                        color = colors.tertiaryContainer,
                        modifier = Modifier.padding(start = 10.dp),
                    ) {
                        Text(
                            "BETA",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Text(
                    "Hear a clip, name the episode.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                val best = sessions?.maxOfOrNull { it.score }
                if (best != null) {
                    Text(
                        "Best score $best · ${sessions.size} ${if (sessions.size == 1) "session" else "sessions"} played",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Button(
                    onClick = onStart,
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
                    modifier = Modifier
                        .padding(vertical = 20.dp)
                        .heightIn(min = ButtonDefaults.MediumContainerHeight)
                        .widthIn(min = 200.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.play),
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.iconSizeFor(ButtonDefaults.MediumContainerHeight)),
                    )
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(ButtonDefaults.MediumContainerHeight)))
                    Text("Start", style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight))
                }
            }
        }
        item {
            PreferenceGroup(title = "Settings") {
                PreferenceEntry(
                    title = { Text("Clip length") },
                    description = "${sliderValue.roundToInt()} seconds",
                    content = {
                        Slider(
                            value = sliderValue,
                            onValueChange = { sliderValue = it },
                            onValueChangeFinished = { onClipSecondsChange(sliderValue.roundToInt()) },
                            valueRange = MIN_CLIP_SECONDS.toFloat()..MAX_CLIP_SECONDS.toFloat(),
                            steps = (MAX_CLIP_SECONDS - MIN_CLIP_SECONDS) / 5 - 1,
                        )
                    },
                )
                SwitchPreference(
                    title = { Text("Require part name") },
                    description = "For a multi-part episode, name the part too: \"The Long End, Part 2\", not just \"The Long End\".",
                    checked = requirePart,
                    onCheckedChange = onRequirePartChange,
                )
                SwitchPreference(
                    title = { Text("Autocomplete name") },
                    description = "Show episodes matching what you've typed above the keyboard.",
                    checked = autocomplete,
                    onCheckedChange = onAutocompleteChange,
                )
            }
        }
        if (!sessions.isNullOrEmpty()) {
            item {
                Text(
                    "Past sessions",
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp),
                )
            }
            itemsIndexed(sessions, key = { _, it -> it.startedAt }) { index, session ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 1.5.dp)
                        .clip(segmentShape(index, sessions.size))
                        .background(colors.surfaceContainerHigh)
                        .clickable { onOpenSession(session) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            DateUtils.formatDateTime(
                                context,
                                session.startedAt,
                                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            "${session.correctCount} of ${session.rounds.size} right · ${session.clipSeconds}s clips",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Text("${session.score}", style = MaterialTheme.typography.titleLargeEmphasized, color = colors.primary)
                }
            }
        }
    }
}

@Composable
private fun SessionSummary(
    session: AudiotriviaSession,
    isPast: Boolean,
    onPlayAgain: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var counted by remember(session) { mutableStateOf(isPast) }
    LaunchedEffect(session) { counted = true }
    val shownScore by animateIntAsState(if (counted) session.score else 0, tween(1400, easing = FastOutSlowInEasing), label = "finalScore")
    val correct = session.correctCount
    val results = session.rounds
    Surface(color = colors.surface, modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Text(
                if (isPast) {
                    DateUtils.formatDateTime(context, session.startedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
                } else {
                    "Final score"
                },
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfaceVariant,
            )
            Text("$shownScore", style = MaterialTheme.typography.displayLargeEmphasized, fontSize = 72.sp, color = colors.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 12.dp)) {
                SummaryStat("$correct/${results.size}", "correct")
                SummaryStat("${if (results.isEmpty()) 0 else correct * 100 / results.size}%", "accuracy")
                SummaryStat("${session.bestStreak}", "best streak")
            }
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(results) { index, result ->
                    // Each row drops in a beat after the one above it.
                    val shown = remember { Animatable(0f) }
                    LaunchedEffect(Unit) {
                        delay(80L * index.coerceAtMost(12))
                        shown.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = shown.value.coerceIn(0f, 1f)
                                translationY = (1f - shown.value) * 24.dp.toPx()
                            }
                            .padding(vertical = 1.5.dp)
                            .clip(segmentShape(index, results.size))
                            .background(colors.surfaceContainerHigh)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        AsyncImage(
                            model = result.imageUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(colors.surfaceVariant),
                        )
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(result.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val detail = when {
                                result.correct && result.answerMs != null -> "in ${"%.1f".format(result.answerMs / 1000f)}s"
                                result.skipped -> "skipped"
                                else -> "ran out of time"
                            }
                            val misses = result.wrongGuesses.size.takeIf { it > 0 }?.let { " · $it wrong ${if (it == 1) "guess" else "guesses"}" }.orEmpty()
                            Text(detail + misses, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        if (result.correct) {
                            Text("+${result.points}", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        }
                        Icon(
                            painterResource(if (result.correct) R.drawable.done else R.drawable.close),
                            contentDescription = if (result.correct) "Correct" else "Missed",
                            tint = if (result.correct) colors.primary else colors.error,
                            modifier = Modifier.padding(start = 8.dp).size(20.dp),
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 12.dp)) {
                if (isPast) {
                    Button(onClick = onDone, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) { Text("Back") }
                } else {
                    OutlinedButton(onClick = onDone, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) { Text("Done") }
                    Button(onClick = onPlayAgain, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) { Text("Play again") }
                }
            }
        }
    }
}

@Composable
private fun SummaryStat(value: String, label: String) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(value, style = MaterialTheme.typography.titleLargeEmphasized)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The countdown ring: runs down over the clip, warming to the error color in its last few
 * seconds; just its track while a clip loads (the loading indicator inside shows that). */
@Composable
private fun ClipRing(phase: Phase, progress: Float, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shown by animateFloatAsState(
        if (phase == Phase.PLAYING) 1f - progress else if (phase == Phase.REVEAL) 1f else 0f,
        if (phase == Phase.PLAYING) tween(80, easing = LinearEasing) else spring(Spring.DampingRatioMediumBouncy),
        label = "ringProgress",
    )
    val urgency = ((progress - 0.8f) / 0.2f).coerceIn(0f, 1f)
    val arcColor = if (phase == Phase.PLAYING) lerp(colors.primary, colors.error, urgency) else colors.primary
    Canvas(modifier) {
        val stroke = 10.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(colors.surfaceContainerHighest, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        if (phase != Phase.LOADING && phase != Phase.WAITING) {
            drawArc(arcColor, -90f, 360f * shown, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}

/** A cookie-shaped badge in the primary container color, slowly turning while [spinning]. */
@Composable
private fun ClipCookie(spinning: Boolean, size: Dp, content: @Composable () -> Unit) {
    val turn = remember { Animatable(0f) }
    LaunchedEffect(spinning) {
        if (!spinning) return@LaunchedEffect
        while (true) {
            turn.animateTo(turn.value + 360f, tween(24_000, easing = LinearEasing))
        }
    }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { rotationZ = turn.value }
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
        content()
    }
}

/** How many times faster than the slowest each bar moves; whole numbers, so the loop is seamless. */
private val EqualizerSpeeds = intArrayOf(1, 2, 1, 3, 2, 1, 2)

/** Seven bars swaying out of step - just for show, not driven by the audio. */
@Composable
private fun Equalizer(active: Boolean, color: Color, modifier: Modifier) {
    val t by rememberInfiniteTransition(label = "eq").animateFloat(
        0f,
        (2 * PI).toFloat(),
        infiniteRepeatable(tween(4800, easing = LinearEasing)),
        label = "eqPhase",
    )
    val level by animateFloatAsState(if (active) 1f else 0.12f, spring(Spring.DampingRatioMediumBouncy), label = "eqLevel")
    Canvas(modifier) {
        val bars = 7
        val gap = size.width / (bars * 2f)
        val barWidth = gap
        for (i in 0 until bars) {
            // A smooth rise and fall (not abs(sin), which bounces twice as often with a hard
            // edge at the bottom): the slowest bar takes 4.8s, the quickest 1.6s.
            val wave = (sin(t * EqualizerSpeeds[i] + i * 1.7f) + 1f) / 2f
            val h = size.height * (0.15f + 0.85f * wave * level).coerceAtMost(1f)
            val x = i * (barWidth + gap) + gap / 2
            drawRoundRect(
                color,
                topLeft = Offset(x, (size.height - h) / 2),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2),
            )
        }
    }
}

private class Particle(val angle: Float, val speed: Float, val spin: Float, val size: Float, val color: Color)

/** A burst of confetti from the middle of the screen each time [trigger] goes up. */
@Composable
private fun ConfettiBurst(trigger: Int, modifier: Modifier) {
    if (trigger == 0) return
    val colors = MaterialTheme.colorScheme
    val palette = listOf(colors.primary, colors.tertiary, colors.secondary, colors.error, colors.primaryContainer)
    val particles = remember(trigger) {
        List(56) {
            Particle(
                // Mostly upward, fanning out to the sides.
                angle = (-PI / 2 + (Random.nextFloat() - 0.5f) * PI * 1.1f).toFloat(),
                speed = 0.35f + Random.nextFloat() * 0.65f,
                spin = (Random.nextFloat() - 0.5f) * 1080f,
                size = 6f + Random.nextFloat() * 8f,
                color = palette.random(),
            )
        }
    }
    val progress = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) { progress.animateTo(1f, tween(1500, easing = LinearOutSlowInEasing)) }
    Canvas(modifier) {
        val p = progress.value
        if (p >= 1f) return@Canvas
        val origin = Offset(size.width / 2, size.height * 0.4f)
        val reach = size.minDimension * 0.9f
        particles.forEach { particle ->
            val x = origin.x + cos(particle.angle) * particle.speed * reach * p
            val y = origin.y + sin(particle.angle) * particle.speed * reach * p + size.height * 0.5f * p * p
            val s = particle.size.dp.toPx() / 2
            rotate(particle.spin * p, Offset(x, y)) {
                drawRect(
                    particle.color.copy(alpha = (1f - p * p * p).coerceIn(0f, 1f)),
                    topLeft = Offset(x - s, y - s / 2),
                    size = Size(s * 2, s),
                )
            }
        }
    }
}

/** The game's own player: reads a downloaded episode from the download cache, streams the
 * rest, resolving the club's URLs just like the main player does - but never touches the
 * main player's queue, mini player or history. */
@OptIn(UnstableApi::class)
private class TriviaClipPlayer(context: Context, downloadCache: SimpleCache) {
    private val appContext = context.applicationContext
    private val player: ExoPlayer = run {
        val clubClient = ClubClient(appContext)
        val network = odysseyNetworkDataSource(
            DefaultDataSource.Factory(
                appContext,
                OkHttpDataSource.Factory(OkHttpClient()).setUserAgent(USER_AGENT),
            ),
        )
        val cached = CacheDataSource.Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(network)
            .setCacheWriteDataSinkFactory(null)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val resolving = ResolvingDataSource.Factory(cached) { resolveOdysseyDataSpec(clubClient, it) }
        ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(resolving, DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)),
            )
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
                true,
            )
            .build()
    }

    val position: Long get() = player.currentPosition
    val ended: Boolean get() = player.playbackState == Player.STATE_ENDED
    var volume: Float
        get() = player.volume
        set(value) { player.volume = value }

    /** Loads [episode] and seeks to a random spot with room for a [clipMs] clip, ready to
     * play; returns where the clip starts, or null if it couldn't be loaded. */
    suspend fun load(episode: Map<String, Any>, clipMs: Long): Long? {
        player.playWhenReady = false
        player.volume = 0f
        // The radio version could make the clip an ad.
        player.setMediaItem(odysseyEpisodeToMediaItem(appContext, episode, allowRadioVersion = false))
        player.prepare()
        if (!player.awaitReady()) {
            player.stop()
            return null
        }
        val start = clipStart(player.duration, clipMs)
        player.seekTo(start)
        return if (player.awaitReady()) start else null.also { player.stop() }
    }

    fun play() = player.play()
    fun pause() = player.pause()
    fun stop() = player.stop()
    fun release() = player.release()

    private companion object {
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
    }
}

/** One row of a segmented group, like the app's info cards: round outer corners on the first
 * and last rows, small ones between. */
private fun segmentShape(index: Int, count: Int): RoundedCornerShape {
    val outer = 20.dp
    val inner = 4.dp
    return RoundedCornerShape(
        topStart = if (index == 0) outer else inner,
        topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == count - 1) outer else inner,
        bottomEnd = if (index == count - 1) outer else inner,
    )
}

/** The size the answer's cover is shown at. */
private const val REVEAL_COVER_DP = 160

/** The request for a revealed cover, shared by the prefetch and the reveal itself so the
 * prefetched image lands under the exact memory cache key the reveal asks for. */
private fun revealCoverRequest(context: Context, url: String): ImageRequest {
    val px = (REVEAL_COVER_DP * context.resources.displayMetrics.density).roundToInt()
    return ImageRequest.Builder(context).data(url).size(px, px).build()
}

/** A random clip start that skips the opening theme and the closing credits. */
private fun clipStart(durationMs: Long, clipMs: Long): Long {
    if (durationMs == C.TIME_UNSET || durationMs <= clipMs) return 0L
    val earliest = min(60_000L, durationMs / 10)
    val latest = durationMs - clipMs - min(75_000L, durationMs / 8)
    return if (latest > earliest) Random.nextLong(earliest, latest) else (durationMs - clipMs) / 2
}

private suspend fun Player.awaitReady(timeoutMs: Long = 20_000): Boolean =
    withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            val main = Handler(Looper.getMainLooper())
            val listener = object : Player.Listener {
                fun finish(value: Boolean) {
                    removeListener(this)
                    if (cont.isActive) cont.resume(value)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) finish(true)
                }

                override fun onPlayerError(error: PlaybackException) = finish(false)
            }
            cont.invokeOnCancellation { main.post { removeListener(listener) } }
            when {
                playerError != null -> cont.resume(false)
                playbackState == Player.STATE_READY -> cont.resume(true)
                else -> addListener(listener)
            }
        }
    } ?: false

private fun View.confirm() {
    performHapticFeedback(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
}

private fun View.reject() {
    performHapticFeedback(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
}
