package com.meuplayer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meuplayer.app.MusicViewModel

private class FolderNode(
    val prefix: String,
    val label: String,
    val count: Int,
    val children: List<FolderNode>,
)

/** Tela para escolher de quais pastas a biblioteca lê as músicas. */
@Composable
fun FoldersScreen(vm: MusicViewModel, onDone: () -> Unit) {
    val tops = remember(vm.folderCounts) {
        vm.folderCounts.entries
            .filter { it.key.isNotEmpty() }
            .groupBy { it.key.substringBefore('/') }
            .map { (top, entries) ->
                val children = entries
                    .mapNotNull { e ->
                        val parts = e.key.trim('/').split('/')
                        if (parts.size >= 2) "${parts[0]}/${parts[1]}/" to e.value else null
                    }
                    .groupBy({ it.first }, { it.second })
                    .map { (prefix, counts) ->
                        FolderNode(prefix, prefix.trim('/').substringAfter('/'), counts.sum(), emptyList())
                    }
                    .sortedBy { it.label.lowercase() }
                FolderNode("$top/", top, entries.sumOf { it.value }, children)
            }
            .sortedBy { it.label.lowercase() }
    }
    var expanded by remember { mutableStateOf(setOf<String>()) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Bar)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Text("Pastas", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(
                "Marque onde estão as suas músicas. Marcar uma pasta inclui as subpastas dela.",
                color = Color(0xCCFFFFFF),
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        if (tops.isEmpty()) {
            Text(
                "Procurando músicas no celular...",
                color = Muted,
                modifier = Modifier.padding(24.dp),
            )
        }

        LazyColumn(Modifier.weight(1f)) {
            tops.forEach { top ->
                item(key = top.prefix) {
                    FolderRow(
                        node = top,
                        indent = 0,
                        checked = top.prefix in vm.selectedFolders,
                        expandable = top.children.isNotEmpty(),
                        isExpanded = top.prefix in expanded,
                        onToggle = { vm.toggleFolder(top.prefix) },
                        onExpand = {
                            expanded = if (top.prefix in expanded) expanded - top.prefix else expanded + top.prefix
                        },
                    )
                }
                if (top.prefix in expanded) {
                    items(top.children, key = { it.prefix }) { child ->
                        FolderRow(
                            node = child,
                            indent = 1,
                            checked = child.prefix in vm.selectedFolders,
                            expandable = false,
                            isExpanded = false,
                            onToggle = { vm.toggleFolder(child.prefix) },
                            onExpand = {},
                        )
                    }
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .background(Bar)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp),
        ) {
            Text(
                "${vm.library.tracks.size} músicas selecionadas",
                color = Color.White,
                fontSize = 15.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Button(
                onClick = onDone,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Bg),
            ) {
                Text("Concluído", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FolderRow(
    node: FolderNode,
    indent: Int,
    checked: Boolean,
    expandable: Boolean,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onExpand: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(start = (12 + indent * 28).dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = Color.White,
                checkmarkColor = Bg,
                uncheckedColor = Muted,
            ),
        )
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(
                node.label,
                color = Color.White,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("${node.count} músicas", color = Muted, fontSize = 13.sp)
        }
        if (expandable) {
            TextButton(onClick = onExpand) {
                Text(if (isExpanded) "Fechar" else "Subpastas", color = Muted, fontSize = 13.sp)
            }
        }
    }
}
