package com.skintclub.odyssey.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.ui.node.Ref
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import coil.compose.AsyncImage
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.R
import com.skintclub.odyssey.club.COMMENT_GUIDELINES_ID
import com.skintclub.odyssey.club.COMMENT_MAX_LENGTH
import com.skintclub.odyssey.club.CORNER_BOOTH_ID
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.club.ClubComment
import com.skintclub.odyssey.club.ClubContentDetails
import com.skintclub.odyssey.club.ClubLink
import com.skintclub.odyssey.club.ODYSSEY_COMMENT_BOARD_ROUTE
import com.skintclub.odyssey.club.parseCommentsPage
import com.skintclub.odyssey.club.parsePostedComment
import com.skintclub.odyssey.constants.CommentReviewNotifyKey
import com.skintclub.odyssey.constants.OwnCommentIdsKey
import com.skintclub.odyssey.notifications.CommentReviewNotifier
import com.skintclub.odyssey.notifications.PendingCommentReview
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.utils.backToMain
import com.skintclub.odyssey.ui.utils.collapsingTopAppBarColors
import com.skintclub.odyssey.utils.rememberPreference
import com.skintclub.odyssey.viewmodels.OdysseyViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import timber.log.Timber

private const val COMMENTS_PAGE_SIZE = 20

/** The Corner Booth's comments, loaded a page at a time. */
private class CommentFeed(val relatedToId: String) {
    val comments = mutableStateListOf<ClubComment>()
    var nextPage by mutableIntStateOf(1)
    var endReached by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var failed by mutableStateOf(false)
    /** The last page's JSON, for "View response". */
    var lastResponse by mutableStateOf<String?>(null)

    suspend fun loadMore(clubClient: ClubClient, fromStart: Boolean = false) {
        if (loading || (endReached && !fromStart)) return
        loading = true
        failed = false
        val page = if (fromStart) 1 else nextPage
        try {
            val json = clubClient.fetchComments(relatedToId, page, COMMENTS_PAGE_SIZE)
            val parsed = parseCommentsPage(json)
            if (fromStart) {
                // Keep this phone's own comments the club hasn't approved yet: it may not list them.
                val ownPending = comments.filter { it.isPending }
                comments.clear()
                comments += ownPending.filter { own -> parsed.comments.none { it.id == own.id } }
            }
            val seen = comments.mapTo(HashSet()) { it.id }
            comments += parsed.comments.filter { seen.add(it.id) }
            lastResponse = json
            nextPage = page + 1
            endReached = parsed.comments.isEmpty() ||
                parsed.totalPages?.let { page >= it } ?: (parsed.comments.size < COMMENTS_PAGE_SIZE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Couldn't load comments for $relatedToId")
            failed = true
        } finally {
            loading = false
        }
    }
}

/**
 * The club's comment board: the Corner Booth (an article the club sometimes puts news on) and
 * its comments, with a box to comment or reply.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CommentBoardScreen(
    navController: NavController,
    viewModel: OdysseyViewModel,
) {
    val context = LocalContext.current
    val clubClient = remember { ClubClient(context) }
    val scope = rememberCoroutineScope()
    val feed = remember { CommentFeed(CORNER_BOOTH_ID) }
    val listState = rememberLazyListState()
    var booth by remember { mutableStateOf<ClubContentDetails?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val refreshState = rememberPullToRefreshState()
    var showTitleMenu by remember { mutableStateOf(false) }
    var responseToShow by remember { mutableStateOf<String?>(null) }
    var ownIds by rememberPreference(OwnCommentIdsKey, emptySet())
    val expandedIds = remember { mutableStateListOf<String>() }

    // The comment being replied to, if any: always a top-level one, since the club's replies
    // don't nest.
    var replyingTo by remember { mutableStateOf<ClubComment?>(null) }
    var draft by remember { mutableStateOf(TextFieldValue("")) }
    var posting by remember { mutableStateOf(false) }
    var notifyOnReview by rememberPreference(CommentReviewNotifyKey, true)
    val focusRequester = remember { FocusRequester() }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    val openGuidelines = { viewModel.openClubLink(ClubLink.Content(COMMENT_GUIDELINES_ID)) }

    LaunchedEffect(Unit) {
        booth = runCatching { clubClient.getContentDetails(CORNER_BOOTH_ID) }
            .onFailure { if (it is CancellationException) throw it else Timber.w(it, "Couldn't load the Corner Booth") }
            .getOrNull()
    }
    LaunchedEffect(Unit) {
        if (feed.comments.isEmpty()) feed.loadMore(clubClient)
    }
    // Nearing the end of the list loads the next page; checked again after each page lands, in
    // case it didn't fill the screen.
    LaunchedEffect(Unit) {
        snapshotFlow {
            val layout = listState.layoutInfo
            val nearEnd = (layout.visibleItemsInfo.lastOrNull()?.index ?: 0) >= layout.totalItemsCount - 4
            nearEnd to feed.comments.size
        }
            .distinctUntilChanged()
            .collect { (nearEnd, size) ->
                if (nearEnd && size > 0) feed.loadMore(clubClient)
            }
    }

    responseToShow?.let { raw -> ContentResponseDialog(raw, onDismiss = { responseToShow = null }) }

    fun startReply(comment: ClubComment, root: ClubComment) {
        replyingTo = root
        // Replying to a reply: the club keeps replies one level deep, so it goes under the same
        // comment, addressed to whoever wrote the reply.
        draft = if (comment.id != root.id) {
            val mention = "@${comment.userName} "
            TextFieldValue(mention, selection = TextRange(mention.length))
        } else {
            TextFieldValue("")
        }
        focusRequester.requestFocus()
    }

    fun post() {
        val message = draft.text.trim()
        if (message.isEmpty() || posting) return
        val parent = replyingTo
        val notify = notifyOnReview
        if (notify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        scope.launch {
            posting = true
            try {
                val relatedToId = parent?.id ?: CORNER_BOOTH_ID
                val response = clubClient.postComment(relatedToId, message)
                // The club's reply to a post has only the id and text, so look the comment up
                // for the name and picture it shows under.
                val posted = parsePostedComment(response)?.let { bare ->
                    runCatching { parseCommentsPage(clubClient.fetchComment(bare.id)).comments.firstOrNull { it.id == bare.id } }
                        .getOrNull() ?: bare
                }
                if (posted != null) ownIds = ownIds + posted.id
                if (posted == null) Timber.w("Posted a comment but couldn't read it back: $response")
                // Shown straight away, marked as waiting, since the club only lists it for
                // everyone once it's approved.
                val shown = (posted ?: ClubComment(
                    id = "local-${System.currentTimeMillis()}",
                    userName = "You",
                    userPicture = null,
                    message = message,
                    isPending = true,
                    createdAt = null,
                    relatedToId = relatedToId,
                    relatedToName = null,
                    relatedToObject = null,
                    replies = emptyList(),
                )).let {
                    it.copy(
                        isPending = true,
                        createdAt = it.createdAt ?: Instant.now(),
                        message = it.message.ifBlank { message },
                    )
                }
                if (parent == null) {
                    feed.comments.add(0, shown)
                    listState.animateScrollToItem(0)
                } else {
                    val index = feed.comments.indexOfFirst { it.id == parent.id }
                    if (index >= 0) {
                        val current = feed.comments[index]
                        feed.comments[index] = current.copy(replies = current.replies + shown)
                    }
                    if (parent.id !in expandedIds) expandedIds += parent.id
                }
                if (notify && posted != null) {
                    CommentReviewNotifier.watch(
                        context,
                        PendingCommentReview(
                            id = posted.id,
                            relatedToId = relatedToId,
                            message = message,
                            postedAt = System.currentTimeMillis(),
                            openRoute = ODYSSEY_COMMENT_BOARD_ROUTE,
                        ),
                    )
                }
                draft = TextFieldValue("")
                replyingTo = null
                Toast.makeText(context, "Posted - everyone will see it once the club approves it", Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Couldn't post a comment")
                Toast.makeText(context, "Couldn't post your comment", Toast.LENGTH_LONG).show()
            } finally {
                posting = false
            }
        }
    }

    // Going back brings the bottom bar's space back at once, which would make the message box jump
    // up while this page is still fading out. So it's only followed while this page is current.
    val currentEntry by navController.currentBackStackEntryAsState()
    val latestInsets = LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)
    val bottomInsets = remember { Ref<WindowInsets>().apply { value = latestInsets } }
    if (currentEntry?.destination?.route == ODYSSEY_COMMENT_BOARD_ROUTE) bottomInsets.value = latestInsets

    Column(modifier = Modifier.fillMaxSize()) {
        // Stays put: collapsing would resize the list below it mid-scroll, moving it twice as fast.
        TopAppBar(
            title = {
                Box {
                    Text(
                        "Comment Board",
                        modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { showTitleMenu = true }),
                    )
                    DropdownMenu(expanded = showTitleMenu, onDismissRequest = { showTitleMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("View response") },
                            enabled = feed.lastResponse != null,
                            onClick = {
                                showTitleMenu = false
                                responseToShow = feed.lastResponse
                            },
                        )
                    }
                }
            },
            colors = collapsingTopAppBarColors(),
            navigationIcon = {
                IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                    Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                }
            },
        )

        PullToRefreshBox(
            isRefreshing = refreshing,
            state = refreshState,
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = refreshState,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
            onRefresh = {
                scope.launch {
                    refreshing = true
                    feed.loadMore(clubClient, fromStart = true)
                    refreshing = false
                }
            },
            modifier = Modifier.weight(1f),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Always first, so the list holds on to the top as comments load in below it,
                // rather than on to the loading spinner (which would scroll it to the end).
                item(key = "top") { Spacer(Modifier.height(1.dp)) }
                booth?.let { details ->
                    item(key = "booth") {
                        CornerBoothHeader(details, onClubLink = viewModel::openClubLink, onGuidelines = openGuidelines)
                    }
                }
                itemsIndexed(feed.comments, key = { _, comment -> comment.id }) { index, comment ->
                    val day = comment.day
                    Column {
                        if (day != null && day != feed.comments.getOrNull(index - 1)?.day) DayLabel(day)
                        CommentThread(
                            comment = comment,
                            ownIds = ownIds,
                            expanded = comment.id in expandedIds,
                            onToggleReplies = { if (!expandedIds.remove(comment.id)) expandedIds += comment.id },
                            onReply = { startReply(it, comment) },
                        )
                    }
                }
                item(key = "footer") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    ) {
                        when {
                            // Pulling to refresh shows its own.
                            feed.loading -> if (!refreshing) LoadingIndicator()
                            feed.failed -> TextButton(onClick = { scope.launch { feed.loadMore(clubClient) } }) {
                                Text("Couldn't load comments - retry")
                            }
                            feed.endReached && feed.comments.isEmpty() -> NoComments()
                        }
                    }
                }
            }
        }

        CommentComposer(
            draft = draft,
            onDraftChange = { if (it.text.length <= COMMENT_MAX_LENGTH) draft = it },
            replyingTo = replyingTo,
            onCancelReply = {
                replyingTo = null
                draft = TextFieldValue("")
            },
            posting = posting,
            notifyOnReview = notifyOnReview,
            onNotifyOnReviewChange = { notifyOnReview = it },
            onPost = ::post,
            focusRequester = focusRequester,
            bottomInsets = bottomInsets.value ?: latestInsets,
        )
    }
}

/** The box at the bottom for writing a comment or reply, above the keyboard and mini player. */
@Composable
private fun CommentComposer(
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    replyingTo: ClubComment?,
    onCancelReply: () -> Unit,
    posting: Boolean,
    notifyOnReview: Boolean,
    onNotifyOnReviewChange: (Boolean) -> Unit,
    onPost: () -> Unit,
    focusRequester: FocusRequester,
    bottomInsets: WindowInsets,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(bottomInsets.union(WindowInsets.ime))
                .padding(12.dp)
                .animateContentSize(),
        ) {
            if (replyingTo != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(start = 16.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.reply),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            "Replying to ${replyingTo.userName}",
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            replyingTo.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onCancelReply, onLongClick = {}) {
                        Icon(painterResource(R.drawable.close), contentDescription = "Cancel reply", modifier = Modifier.size(18.dp))
                    }
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                TextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    placeholder = { Text(if (replyingTo != null) "Write a reply" else "Message") },
                    enabled = !posting,
                    maxLines = 5,
                    shape = RoundedCornerShape(28.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                )
                Spacer(Modifier.width(8.dp))
                if (posting) {
                    LoadingIndicator(Modifier.size(56.dp))
                } else {
                    FilledIconButton(
                        onClick = onPost,
                        enabled = draft.text.isNotBlank(),
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(painterResource(R.drawable.send), contentDescription = "Post")
                    }
                }
            }
            if (draft.text.isNotEmpty() || replyingTo != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = notifyOnReview, onCheckedChange = onNotifyOnReviewChange)
                    Text(
                        "Notify me when it's reviewed",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f).clickable { onNotifyOnReviewChange(!notifyOnReview) },
                    )
                    Text(
                        "${draft.text.length}/$COMMENT_MAX_LENGTH",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (draft.text.length >= COMMENT_MAX_LENGTH - 20) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
            }
        }
    }
}

/** The Corner Booth article, like a chat's pinned message: its picture and title, with any news
 * in it collapsed until tapped, and the posting guidelines. */
@Composable
private fun CornerBoothHeader(details: ClubContentDetails, onClubLink: (ClubLink) -> Unit, onGuidelines: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val body = details.contentBody?.takeIf { it.isNotBlank() } ?: details.contentBodyHtml?.takeIf { it.isNotBlank() }
    val image = listOf(details.thumbnailLarge, details.thumbnailMedium, details.thumbnailSmall).firstOrNull { !it.isNullOrBlank() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .animateContentSize()
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (image != null) {
                AsyncImage(
                    model = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp).clip(MaterialShapes.Cookie9Sided.toShape()),
                )
                Spacer(Modifier.width(16.dp))
            }
            Column {
                Text(
                    text = details.shortName?.takeIf { it.isNotBlank() } ?: details.name ?: "Corner Booth",
                    style = MaterialTheme.typography.titleLargeEmphasized,
                )
                details.description?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (body != null && expanded) {
            Spacer(Modifier.height(12.dp))
            ArticleBody(html = body, onClubLink = onClubLink)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 12.dp),
        ) {
            if (body != null) {
                FilledTonalButton(onClick = { expanded = !expanded }, shapes = ButtonDefaults.shapes()) {
                    Text(if (expanded) "Show less" else "Read the latest")
                }
            }
            TextButton(onClick = onGuidelines, shapes = ButtonDefaults.shapes()) { Text("Guidelines") }
        }
    }
}

private val ClubComment.day: LocalDate?
    get() = createdAt?.atZone(ZoneId.systemDefault())?.toLocalDate()

/** The day the messages under it were posted. */
@Composable
private fun DayLabel(day: LocalDate) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val label = when (day) {
        today -> stringResource(R.string.today)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> DateUtils.formatDateTime(
            context,
            day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL,
        )
    }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** A comment, and below it a button that opens and closes its replies. */
@Composable
private fun CommentThread(
    comment: ClubComment,
    ownIds: Set<String>,
    expanded: Boolean,
    onToggleReplies: () -> Unit,
    onReply: (ClubComment) -> Unit,
) {
    // Only the poster gets to see a comment before it's approved.
    fun isOwn(it: ClubComment) = it.isPending || it.id in ownIds
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        MessageBubble(
            comment = comment,
            isOwn = isOwn(comment),
            onReply = { onReply(comment) },
            besideReply = {
                if (comment.replies.isNotEmpty()) RepliesButton(comment.replies, expanded, onToggleReplies)
            },
        )
        if (comment.replies.isNotEmpty()) {
            AnimatedVisibility(
                visible = expanded,
                // Springs without a bounce, since the comments below move along with it.
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            ) {
                Column(Modifier.padding(start = 44.dp)) {
                    comment.replies.forEach { reply ->
                        MessageBubble(
                            comment = reply,
                            isOwn = isOwn(reply),
                            isReply = true,
                            shownDay = comment.day,
                            onReply = { onReply(reply) },
                        )
                    }
                }
            }
        }
    }
}

/** "3 replies" beside the pictures of who wrote them, after YouTube's. */
@Composable
private fun RepliesButton(
    replies: List<ClubComment>,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "repliesArrow",
    )
    val count = if (replies.size == 1) "1 reply" else "${replies.size} replies"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClickLabel = if (expanded) "Hide replies" else "Show replies", onClick = onClick)
            .heightIn(min = 32.dp)
            .padding(horizontal = 8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            replies.distinctBy { it.userName to it.userPicture }.take(3).forEach { reply ->
                Avatar(reply.userName, reply.userPicture, size = 20)
            }
        }
        Text(
            count,
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp),
        )
        Icon(
            painterResource(R.drawable.expand_more),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = rotation },
        )
    }
}

/** One message: yours on the right, everyone else's on the left with their name and picture.
 * [shownDay] is the day already shown above it; from any other day, its time includes the date. */
@Composable
private fun MessageBubble(
    comment: ClubComment,
    isOwn: Boolean,
    onReply: () -> Unit,
    isReply: Boolean = false,
    shownDay: LocalDate? = comment.day,
    besideReply: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val contentColor = if (isOwn) colors.onPrimaryContainer else colors.onSurface
    val time = remember(comment.createdAt, shownDay) {
        comment.createdAt?.let { at ->
            val date = if (comment.day == shownDay) 0 else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
            DateUtils.formatDateTime(context, at.toEpochMilli(), DateUtils.FORMAT_SHOW_TIME or date)
        }
    }
    Row(
        horizontalArrangement = if (isOwn) Arrangement.End else Arrangement.Start,
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
    ) {
        if (!isOwn) {
            Avatar(comment.userName, comment.userPicture, size = if (isReply) 28 else 36)
            Spacer(Modifier.width(8.dp))
        }
        Column(
            horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(start = if (isOwn) 48.dp else 0.dp, end = if (isOwn) 0.dp else 24.dp),
        ) {
            Column(
                modifier = Modifier
                    // The squarer corner points at whoever's talking.
                    .clip(
                        RoundedCornerShape(
                            topStart = if (isOwn) 22.dp else 6.dp,
                            topEnd = if (isOwn) 6.dp else 22.dp,
                            bottomStart = 22.dp,
                            bottomEnd = 22.dp,
                        ),
                    )
                    .background(if (isOwn) colors.primaryContainer else colors.surfaceContainerHigh)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                if (!isOwn) {
                    Text(
                        comment.userName,
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        // The same person always gets the same color.
                        color = listOf(colors.primary, colors.tertiary, colors.secondary)[comment.userName.hashCode().mod(3)],
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(comment.message, style = MaterialTheme.typography.bodyLarge, color = contentColor)
                Text(
                    listOfNotNull(time, "Waiting for approval".takeIf { comment.isPending }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The club can't take a reply to something it hasn't approved.
                if (!comment.isPending) {
                    Text(
                        "Reply",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onReply)
                            .padding(vertical = 6.dp, horizontal = 14.dp),
                    )
                }
                besideReply()
            }
        }
    }
}

@Composable
private fun NoComments() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 32.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(96.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(MaterialTheme.colorScheme.primaryContainer),
        ) {
            Icon(
                painterResource(R.drawable.comment),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(40.dp),
            )
        }
        Text("No comments yet", style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.padding(top = 16.dp))
    }
}

/** The commenter's picture, or their initial while it loads or if they have none. */
@Composable
private fun Avatar(name: String, picture: String?, size: Int) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "?",
            style = if (size > 30) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        if (picture != null) {
            AsyncImage(
                model = picture,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
