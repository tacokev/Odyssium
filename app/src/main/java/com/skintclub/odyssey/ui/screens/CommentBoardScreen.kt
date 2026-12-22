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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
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
import com.skintclub.odyssey.constants.CommentsExpandRepliesKey
import com.skintclub.odyssey.notifications.CommentReviewNotifier
import com.skintclub.odyssey.notifications.PendingCommentReview
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.theme.capsuleColor
import com.skintclub.odyssey.ui.utils.appBarScrollBehavior
import com.skintclub.odyssey.ui.utils.backToMain
import com.skintclub.odyssey.ui.utils.collapsingTopAppBarColors
import com.skintclub.odyssey.utils.rememberPreference
import com.skintclub.odyssey.viewmodels.OdysseyViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Instant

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
    var showTitleMenu by remember { mutableStateOf(false) }
    var responseToShow by remember { mutableStateOf<String?>(null) }
    var expandAllReplies by rememberPreference(CommentsExpandRepliesKey, false)
    val expandedIds = remember { mutableStateListOf<String>() }
    val scrollBehavior = appBarScrollBehavior()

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
    ) {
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
            scrollBehavior = scrollBehavior,
            colors = collapsingTopAppBarColors(),
            navigationIcon = {
                IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                    Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                }
            },
            actions = {
                IconButton(onClick = openGuidelines, onLongClick = {}) {
                    Icon(painterResource(R.drawable.info), contentDescription = "Posting guidelines")
                }
            },
        )

        PullToRefreshBox(
            isRefreshing = refreshing,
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
                contentPadding = PaddingValues(bottom = 8.dp),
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
                item(key = "expand") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandAllReplies = !expandAllReplies }
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Text("Expand replies", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Switch(checked = expandAllReplies, onCheckedChange = { expandAllReplies = it })
                    }
                }
                items(feed.comments, key = { it.id }) { comment ->
                    val expanded = expandAllReplies || comment.id in expandedIds
                    Column {
                        CommentItem(comment = comment, onReply = { startReply(comment, comment) })
                        if (comment.replies.isNotEmpty()) {
                            if (!expandAllReplies) {
                                TextButton(
                                    onClick = { if (expanded) expandedIds -= comment.id else expandedIds += comment.id },
                                    modifier = Modifier.padding(start = 56.dp),
                                ) {
                                    Text(
                                        when {
                                            expanded -> "Hide replies"
                                            comment.replies.size == 1 -> "View 1 reply"
                                            else -> "View ${comment.replies.size} replies"
                                        },
                                    )
                                }
                            }
                            AnimatedVisibility(visible = expanded) {
                                Column {
                                    comment.replies.forEach { reply ->
                                        CommentItem(reply, isReply = true, onReply = { startReply(reply, comment) })
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "footer") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    ) {
                        when {
                            feed.loading -> CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                            feed.failed -> TextButton(onClick = { scope.launch { feed.loadMore(clubClient) } }) {
                                Text("Couldn't load comments - retry")
                            }
                            feed.endReached && feed.comments.isEmpty() -> Text(
                                "No comments yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom).union(WindowInsets.ime),
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .animateContentSize(),
        ) {
            if (replyingTo != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.reply), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Replying to ${replyingTo.userName}",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onCancelReply, onLongClick = {}) {
                        Icon(painterResource(R.drawable.close), contentDescription = "Cancel reply", modifier = Modifier.size(18.dp))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    placeholder = { Text(if (replyingTo != null) "Write a reply" else "Add a comment") },
                    enabled = !posting,
                    maxLines = 5,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                )
                Spacer(Modifier.width(4.dp))
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp)) {
                    if (posting) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                    } else {
                        IconButton(onClick = onPost, onLongClick = {}, enabled = draft.text.isNotBlank()) {
                            Icon(
                                painterResource(R.drawable.send),
                                contentDescription = "Post",
                                tint = if (draft.text.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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

/** The Corner Booth article at the top: its picture and title, with any news in it collapsed
 * until tapped, and the posting guidelines. */
@Composable
private fun CornerBoothHeader(details: ClubContentDetails, onClubLink: (ClubLink) -> Unit, onGuidelines: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val body = details.contentBody?.takeIf { it.isNotBlank() } ?: details.contentBodyHtml?.takeIf { it.isNotBlank() }
    val image = listOf(details.thumbnailLarge, details.thumbnailMedium, details.thumbnailSmall).firstOrNull { !it.isNullOrBlank() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.capsuleColor)
            .animateContentSize()
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (image != null) {
                AsyncImage(
                    model = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)),
                )
                Spacer(Modifier.width(16.dp))
            }
            Text(
                text = details.shortName?.takeIf { it.isNotBlank() } ?: details.name ?: "Corner Booth",
                style = MaterialTheme.typography.titleLarge,
            )
        }
        details.description?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (body != null && expanded) {
            Spacer(Modifier.height(8.dp))
            ArticleBody(html = body, onClubLink = onClubLink)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            if (body != null) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Show less" else "Read the latest")
                    Icon(
                        painterResource(if (expanded) R.drawable.expand_less else R.drawable.expand_more),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            TextButton(onClick = onGuidelines) {
                Icon(painterResource(R.drawable.info), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Posting guidelines")
            }
        }
    }
}

/** A comment: who, when and what, with a Reply button. */
@Composable
private fun CommentItem(
    comment: ClubComment,
    onReply: () -> Unit,
    isReply: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isReply) 64.dp else 16.dp, end = 16.dp, top = 8.dp),
    ) {
        Avatar(comment.userName, comment.userPicture, size = if (isReply) 28 else 36)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    comment.userName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                comment.createdAt?.let { at ->
                    val now = System.currentTimeMillis()
                    Text(
                        "  " + if (now - at.toEpochMilli() < DateUtils.MINUTE_IN_MILLIS) {
                            "Just now"
                        } else {
                            DateUtils.getRelativeTimeSpanString(at.toEpochMilli(), now, DateUtils.MINUTE_IN_MILLIS)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(comment.message, style = MaterialTheme.typography.bodyMedium)
            if (comment.isPending) {
                Text(
                    "Waiting for approval",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            } else {
                Text(
                    "Reply",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onReply)
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                )
            }
        }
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
