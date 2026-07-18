package com.workflowai.gemora.feature.matrix

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.workflowai.gemora.core.design.GemoraAvatar
import com.workflowai.gemora.core.design.GemoraEmptyState
import com.workflowai.gemora.core.design.GemoraTheme

@Immutable
data class MatrixMoraItem(
    val id: String,
    val name: String,
    val description: String,
    val emoji: String,
    val category: String,
    val tags: List<String>,
    val recentText: String,
    val recentTime: String,
    val conversationCount: Int,
    val lastChatAt: Long? = null,
    val createdAt: Long = 0L,
    val avatarImagePath: String? = null,
    val avatarFocalX: Float = 0.5f,
    val avatarFocalY: Float = 0.5f,
    val avatarZoom: Float = 1f,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MatrixScreen(
    items: List<MatrixMoraItem>,
    onOpenMora: (String) -> Unit,
    onCreateMora: () -> Unit,
    onEditMora: (String) -> Unit,
    onDeleteMora: (String) -> Unit,
    onOpenProfile: () -> Unit,
    sortByCreatedAt: Boolean = false,
    newestFirst: Boolean = true,
    onToggleSortField: () -> Unit = {},
    onToggleSortDirection: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTagState by rememberSaveable { mutableStateOf("") }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    val selectedTags = selectedTagState.split('\u001f').filter(String::isNotBlank).toSet()
    val reusableTags = items.flatMap { it.tags }.map(String::trim).filter(String::isNotBlank)
        .distinctBy(String::lowercase).sortedBy(String::lowercase)
    val visibleItems = sortMatrixItems(items.filter { item ->
        (selectedTags.isEmpty() || item.tags.any { tag -> selectedTags.any { it.equals(tag, true) } }) &&
            (search.isBlank() || item.name.contains(search, true) ||
                item.description.contains(search, true) || item.tags.any { it.contains(search, true) })
    }, sortByCreatedAt, newestFirst)

    Scaffold(
        modifier = modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Mora 矩阵", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "你的 AI 应用与最近对话",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onOpenProfile) {
                        Surface(
                            modifier = Modifier.size(38.dp),
                            shape = CircleShape,
                            color = GemoraTheme.extraColors.subtleBrand,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("我", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { searchVisible = !searchVisible }) {
                        Icon(Icons.Outlined.Search, contentDescription = "搜索")
                    }
                    FilledIconButton(onClick = onCreateMora) {
                        Icon(Icons.Outlined.Add, contentDescription = "创建 Mora")
                    }
                    Spacer(Modifier.width(8.dp))
                },
            )
        },
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (searchVisible) {
                androidx.compose.material3.OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    singleLine = true,
                    placeholder = { Text("搜索名称、简介或标签") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                )
            }
            if (reusableTags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedTags.isNotEmpty(),
                        onClick = { filtersExpanded = !filtersExpanded },
                        leadingIcon = { Icon(Icons.Outlined.FilterList, contentDescription = null) },
                        label = {
                            Text(if (selectedTags.isEmpty()) "筛选标签" else "标签 ${selectedTags.size}")
                        },
                    )
                    FilterChip(
                        selected = !sortByCreatedAt,
                        onClick = onToggleSortField,
                        label = { Text(if (sortByCreatedAt) "最近创建" else "最近聊天") },
                    )
                    IconButton(
                        onClick = onToggleSortDirection,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            Icons.Outlined.SwapVert,
                            contentDescription = if (newestFirst) "从新到旧" else "从旧到新",
                        )
                    }
                    IconButton(
                        onClick = { filtersExpanded = !filtersExpanded },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            if (filtersExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (filtersExpanded) "收起筛选" else "展开筛选",
                        )
                    }
                }
                if (filtersExpanded) {
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        reusableTags.forEach { tag ->
                            val selected = selectedTags.any { it.equals(tag, true) }
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) {
                                        selectedTags.filterNot { it.equals(tag, true) }
                                    } else {
                                        selectedTags + tag
                                    }
                                    selectedTagState = next.joinToString("\u001f")
                                },
                                label = { Text("#$tag") },
                            )
                        }
                        if (selectedTags.isNotEmpty()) {
                            TextButton(onClick = { selectedTagState = "" }) { Text("清除") }
                        }
                    }
                }
            }

            if (items.isEmpty()) {
                GemoraEmptyState(
                    title = "创建你的第一个 Mora",
                    body = "写下角色或工具提示词，第一句话由你发起。",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    actionLabel = "开始创建",
                    onAction = onCreateMora,
                )
            } else if (visibleItems.isEmpty()) {
                GemoraEmptyState(
                    title = "没有匹配内容",
                    body = "换一个标签或关键词试试。",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(visibleItems, key = MatrixMoraItem::id) { item ->
                        MatrixRow(item, onOpenMora, onEditMora, onDeleteMora = { pendingDeleteId = it })
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 84.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
            }
        }
    }
    pendingDeleteId?.let { id ->
        val target = items.firstOrNull { it.id == id }
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("确认删除") },
            text = { Text("将删除 ${target?.name ?: "该提示词产品"} 及其关联对话。此操作无法撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeleteId = null
                    onDeleteMora(id)
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteId = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun MatrixRow(
    item: MatrixMoraItem,
    onOpenMora: (String) -> Unit,
    onEditMora: (String) -> Unit,
    onDeleteMora: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenMora(item.id) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GemoraAvatar(
            emoji = item.emoji,
            modifier = Modifier.size(54.dp),
            contentDescription = item.name,
            imagePath = item.avatarImagePath,
            focalX = item.avatarFocalX,
            focalY = item.avatarFocalY,
            zoom = item.avatarZoom,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.recentTime,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                item.recentText.ifBlank { item.description.ifBlank { "还没有对话，点这里说第一句话" } },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                buildString {
                    if (item.tags.isNotEmpty()) append(item.tags.take(3).joinToString(" · "))
                    else append("暂无标签")
                    if (item.conversationCount > 0) append(" · ${item.conversationCount} 个历史会话")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = { onEditMora(item.id) }) {
            Icon(Icons.Outlined.Edit, contentDescription = "编辑 ${item.name}")
        }
        IconButton(onClick = { onDeleteMora(item.id) }) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete ${item.name}")
        }
    }
}
