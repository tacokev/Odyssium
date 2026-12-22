package com.skintclub.odyssey.ui.menu

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.skintclub.odyssey.R
import com.skintclub.odyssey.club.PlaylistImportResult
import com.skintclub.odyssey.club.PlaylistTransfer
import com.skintclub.odyssey.club.TransferPlaylist
import com.skintclub.odyssey.ui.component.DefaultDialog
import com.skintclub.odyssey.ui.component.TextFieldDialog
import com.skintclub.odyssey.viewmodels.OdysseyViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Imports [playlists], then says how it went and opens the new playlist (or stays on the
 * library when there are several). */
fun importPlaylists(
    context: Context,
    navController: NavController,
    viewModel: OdysseyViewModel,
    playlists: List<TransferPlaylist>,
) {
    viewModel.importPlaylists(playlists) { result ->
        Toast.makeText(context, importMessage(result), Toast.LENGTH_LONG).show()
        result.playlistIds.singleOrNull()?.let { navController.navigate("odyssey_playlist/${Uri.encode(it)}") }
    }
}

private fun importMessage(result: PlaylistImportResult): String {
    val what = result.names.singleOrNull()?.let { "\"$it\"" } ?: "${result.names.size} playlists"
    val episodes = if (result.episodeCount == 1) "1 episode" else "${result.episodeCount} episodes"
    val unknown = when (result.unknownCount) {
        0 -> ""
        1 -> ". 1 of them isn't on the club"
        else -> ". ${result.unknownCount} of them aren't on the club"
    }
    return "Imported $what ($episodes)$unknown"
}

/** Library > New playlist > "Import from file": a launcher that reads a `.aiopl`, `.json` or
 * `.txt` playlist file the user picks and imports it. */
@Composable
fun rememberPlaylistFileImporter(
    navController: NavController,
    viewModel: OdysseyViewModel,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val playlists = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                }.onFailure { Timber.w(it, "Couldn't read playlist file $uri") }.getOrNull()
            }?.let(PlaylistTransfer::parseFile)
            when {
                playlists == null -> Toast.makeText(context, "Couldn't read that file", Toast.LENGTH_LONG).show()
                playlists.isEmpty() -> Toast.makeText(context, "No playlist found in that file", Toast.LENGTH_LONG).show()
                else -> importPlaylists(context, navController, viewModel, playlists)
            }
        }
    }
    // .aiopl has no registered type, so anything can be picked; the file is checked when read.
    return { launcher.launch(arrayOf("*/*")) }
}

/** Library > New playlist > "Import from list": paste episode links, as the extension's
 * "Import List" takes them. */
@Composable
fun ImportPlaylistListDialog(
    navController: NavController,
    viewModel: OdysseyViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    TextFieldDialog(
        icon = { Icon(painter = painterResource(R.drawable.content_paste), contentDescription = null) },
        title = { Text("Import from list") },
        placeholder = { Text("Episode links, plus name: \"...\" and imageURL: \"...\" if you like") },
        singleLine = false,
        isInputValid = { it.isNotBlank() },
        onDone = { text ->
            val playlist = PlaylistTransfer.parseList(text)
            if (playlist == null) {
                Toast.makeText(context, "No episode links found", Toast.LENGTH_LONG).show()
            } else {
                importPlaylists(context, navController, viewModel, listOf(playlist))
            }
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}

/** A playlist's "Export": save it as a `.json` file, or copy it as a list of episode links. */
@Composable
fun ExportPlaylistDialog(
    viewModel: OdysseyViewModel,
    playlistId: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val playlist = viewModel.playlistForExport(playlistId)
        if (playlist == null) {
            onDismiss()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(PlaylistTransfer.toFile(playlist).toByteArray()) } != null
                }.onFailure { Timber.w(it, "Couldn't save playlist to $uri") }.getOrDefault(false)
            }
            Toast.makeText(
                context,
                if (saved) "Exported \"${playlist.name}\"" else "Couldn't save the playlist",
                Toast.LENGTH_LONG,
            ).show()
            onDismiss()
        }
    }

    DefaultDialog(
        onDismiss = onDismiss,
        icon = { Icon(painter = painterResource(R.drawable.file_save), contentDescription = null) },
        title = { Text("Export playlist") },
        buttons = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    ) {
        Column {
            ExportOption(
                icon = R.drawable.content_copy,
                title = "Copy as list",
                subtitle = "Episode links with the playlist's name and cover",
            ) {
                val playlist = viewModel.playlistForExport(playlistId) ?: return@ExportOption onDismiss()
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard.setPrimaryClip(ClipData.newPlainText(playlist.name, PlaylistTransfer.toList(playlist)))
                Toast.makeText(context, "Copied \"${playlist.name}\" as a list", Toast.LENGTH_SHORT).show()
                onDismiss()
            }
            ExportOption(
                icon = R.drawable.file_save,
                title = "Save as file",
                subtitle = "A .json file for Odyssium, the AiO Playlist Import & Exporter extension or the club",
            ) {
                val playlist = viewModel.playlistForExport(playlistId) ?: return@ExportOption onDismiss()
                saveLauncher.launch(PlaylistTransfer.fileName(playlist.name))
            }
        }
    }
}

@Composable
private fun ExportOption(
    icon: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Icon(painter = painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
