package com.meuplayer.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.meuplayer.app.Album
import com.meuplayer.app.CoverStore
import com.meuplayer.app.MusicViewModel
import com.meuplayer.app.Track

/** Ações que as telas de baixo pedem para o App (abrir telas, abrir menus). */
class Actions(
    val trackMenu: (Track, String?) -> Unit,
    val albumMenu: (Album) -> Unit,
    val openAlbum: (Long) -> Unit,
    val openArtist: (String) -> Unit,
    val openGroup: (String, String) -> Unit,
    val openPlaylist: (String) -> Unit,
)

val LocalActions = staticCompositionLocalOf<Actions> { error("Actions não foi fornecido") }

/** O que o menu de "segurar" vai afetar: uma música ou um álbum inteiro. */
class MenuTarget(
    val title: String,
    val tracks: List<Track>,
    val album: Album?,
    val single: Track?,
    val playlist: String? = null,
)

private fun toast(context: android.content.Context, text: String) {
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

@Composable
fun TrackMenuDialog(
    vm: MusicViewModel,
    target: MenuTarget,
    onDismiss: () -> Unit,
    onPickCover: (Album) -> Unit,
    onDownloadCover: (Album) -> Unit,
    onRemoveCover: (Album) -> Unit,
    onDelete: (List<Track>) -> Unit,
    onShare: (Track) -> Unit,
    onOpenArtist: (String) -> Unit,
    onAddToPlaylist: (List<Track>) -> Unit,
) {
    val context = LocalContext.current
    val single = target.single
    val album = target.album
    val playlist = target.playlist
    val tracks = target.tracks

    val artistName: String? = (single ?: tracks.firstOrNull())?.let { vm.library.artistOf(it)?.name }

    val items = buildList<Pair<String, () -> Unit>> {
        add("Reproduzir" to { vm.play(tracks, 0) })
        add(
            "Reproduzir a Seguir" to {
                vm.playNext(tracks)
                toast(context, "Vai tocar a seguir")
            },
        )
        add(
            "Enfileirar" to {
                vm.enqueue(tracks)
                toast(context, "Adicionado à fila")
            },
        )
        add("Adicionar à Playlist" to { onAddToPlaylist(tracks) })
        if (artistName != null) add("Artista" to { onOpenArtist(artistName) })
        if (single != null) {
            if (vm.isCrowned(single)) {
                add(
                    "Tirar de coroada do mês" to {
                        vm.toggleCrowned(single)
                        toast(context, "Não é mais coroada")
                    },
                )
            } else {
                add(
                    "Marcar como coroada do mês" to {
                        vm.toggleCrowned(single)
                        toast(context, "Coroada do mês!")
                    },
                )
            }
        }
        if (playlist != null && single != null) {
            add("Remover da playlist" to { vm.removeFromPlaylist(playlist, single.fileKey) })
        }
        if (album != null) {
            add("Baixar nova capa automaticamente" to { onDownloadCover(album) })
            add("Definir capa de álbum" to { onPickCover(album) })
            if (CoverStore.albumFile(context, album.key).exists()) {
                add("Remover capa definida" to { onRemoveCover(album) })
            }
        }
        add("Excluir" to { onDelete(tracks) })
        if (single != null) add("Compartilhar" to { onShare(single) })
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .background(DialogBg, RoundedCornerShape(10.dp))
                .padding(vertical = 12.dp),
        ) {
            Text(
                target.title,
                color = Color.White,
                fontSize = 22.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                items.forEach { (label, action) ->
                    Text(
                        label,
                        color = if (label == "Excluir") DangerRed else Color.White,
                        fontSize = 17.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                action()
                            }
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}

/** Escolher a playlist onde as músicas entram (ou criar uma nova). */
@Composable
fun PlaylistPickerDialog(vm: MusicViewModel, tracks: List<Track>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var creating by remember { mutableStateOf(false) }
    val keys = tracks.map { it.fileKey }

    if (creating) {
        NameDialog(
            title = "Nova playlist",
            onConfirm = { name ->
                vm.createPlaylist(name, keys)
                toast(context, "Playlist \"$name\" salva")
                onDismiss()
            },
            onDismiss = { creating = false },
        )
        return
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .background(DialogBg, RoundedCornerShape(10.dp))
                .padding(vertical = 12.dp),
        ) {
            Text(
                "Adicionar à playlist",
                color = Color.White,
                fontSize = 22.sp,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text(
                    "+ Nova playlist",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { creating = true }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                )
                vm.playlists.forEach { p ->
                    Text(
                        p.name,
                        color = Color.White,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                vm.addToPlaylist(p.name, keys)
                                toast(context, "Adicionado a \"${p.name}\"")
                                onDismiss()
                            }
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}

/** Caixa para digitar um texto (nome de playlist, texto do artista...). */
@Composable
fun NameDialog(
    title: String,
    initial: String = "",
    singleLine: Boolean = true,
    extraButton: Pair<String, () -> Unit>? = null,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DialogBg,
        title = { Text(title, color = Color.White) },
        text = {
            TextField(
                value = text,
                onValueChange = { text = it },
                singleLine = singleLine,
                minLines = if (singleLine) 1 else 4,
            )
        },
        confirmButton = {
            Row {
                if (extraButton != null) {
                    TextButton(onClick = extraButton.second) { Text(extraButton.first) }
                }
                TextButton(onClick = { onConfirm(text.trim()) }) { Text("Salvar") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Pergunta de confirmação (usada para excluir, apagar histórico etc.). */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    danger: Boolean = true,
    extraButton: Pair<String, () -> Unit>? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DialogBg,
        title = { Text(title, color = Color.White) },
        text = { Text(text, color = Color(0xCCFFFFFF)) },
        confirmButton = {
            Row {
                if (extraButton != null) {
                    TextButton(onClick = extraButton.second) { Text(extraButton.first) }
                }
                TextButton(onClick = onConfirm) {
                    Text(confirmLabel, color = if (danger) DangerRed else Color.White)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
