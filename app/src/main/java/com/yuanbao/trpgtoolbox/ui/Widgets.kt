package com.yuanbao.trpgtoolbox.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuanbao.trpgtoolbox.AppViewModel
import com.yuanbao.trpgtoolbox.core.CardMerge
import com.yuanbao.trpgtoolbox.core.Hints
import com.yuanbao.trpgtoolbox.core.RollResult
import com.yuanbao.trpgtoolbox.core.RulesetId

/** 分区块标题：铜金色，带一条细分隔线 */
@Composable
fun SectionTitle(text: String) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = Palette.Brass)
        HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f), thickness = 1.dp)
    }
}

/** 统一卡片：面板底色 + 铜金描边 + 浅色文字兜底 */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = Palette.PanelBg.copy(alpha = 0.90f),
            contentColor = Palette.Parchment
        ),
        border = BorderStroke(1.dp, Palette.Brass.copy(alpha = 0.35f))
    ) {
        CompositionLocalProvider(LocalContentColor provides Palette.Parchment) {
            Column(Modifier.padding(10.dp), content = content)
        }
    }
}

/** 分区块：标题行 + 可选问号 + 表格化内容 */
@Composable
fun Block(title: String, ruleset: RulesetId? = null, hintKey: String? = null,
          content: @Composable ColumnScope.() -> Unit) {
    SectionTitle(title)
    Panel {
        if (ruleset != null && hintKey != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Hints.get(ruleset, hintKey).body, modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                HintButton(ruleset, hintKey)
            }
        }
        content()
    }
}

/** 行内问号：一两句浮层，只讲这个框是干什么的、规则里影响什么 */
@Composable
fun HintButton(ruleset: RulesetId, key: String) {
    var show by remember { mutableStateOf(false) }
    IconButton(onClick = { show = true }, modifier = Modifier.size(28.dp)) {
        Surface(shape = RoundedCornerShape(50), color = Palette.Brass.copy(alpha = 0.20f),
            contentColor = Palette.Brass) {
            Text("?", modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                color = Palette.Brass)
        }
    }
    if (show) {
        val h = Hints.get(ruleset, key)
        AppDialog(onDismiss = { show = false }, title = h.title) {
            Text(h.body, style = MaterialTheme.typography.bodyMedium, color = Palette.Parchment)
        }
    }
}

/** 统一弹层容器：深色面板、铜金标题、所有文字显式给色 */
@Composable
fun AppDialog(onDismiss: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.PanelBg,
        titleContentColor = Palette.Brass,
        textContentColor = Palette.Parchment,
        title = { Text(title, fontWeight = FontWeight.Bold, color = Palette.Brass) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp),
                content = content)
        },
        confirmButton = { TextButton(onClick = onDismiss,
            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("关闭") } }
    )
}

/** 统一输入框：所有文字色显式给定，深色背景下不出现黑字 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldBox(
    value: String,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    singleLine: Boolean = true,
    numeric: Boolean = false,
    maxLines: Int = 1,
    enabled: Boolean = true
) {
    val labelContent: @Composable (() -> Unit)? = if (label != null) {
        { Text(label, color = Palette.Muted, style = MaterialTheme.typography.bodySmall) }
    } else null
    OutlinedTextField(
        value = value,
        onValueChange = { s -> if (!numeric || s.isEmpty() || s.all { it.isDigit() || it == '-' }) onValue(s) },
        modifier = modifier,
        enabled = enabled,
        label = labelContent,
        singleLine = singleLine,
        maxLines = maxLines,
        shape = RoundedCornerShape(6.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Palette.Parchment,
            unfocusedTextColor = Palette.Parchment,
            disabledTextColor = Palette.Muted,
            focusedLabelColor = Palette.Brass,
            unfocusedLabelColor = Palette.Muted,
            focusedBorderColor = Palette.Brass,
            unfocusedBorderColor = Palette.BrassDim,
            disabledBorderColor = Palette.BrassDim,
            cursorColor = Palette.Brass,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent
        ),
        textStyle = MaterialTheme.typography.bodyMedium
    )
}

@Composable
fun IntFieldBox(value: Int, onValue: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    FieldBox(value.toString(), { s -> if (s.isEmpty()) onValue(0) else s.toIntOrNull()?.let(onValue) },
        modifier = modifier, numeric = true, enabled = enabled)
}

// ---------------- 宽表：首列冻结 + 左右滑动 ----------------

data class Col(val header: String, val width: Dp)

/**
 * 表格化紧凑呈现：每列固定最小宽度，表格整体可左右滑动。
 * 表头与所有数据行共享同一 scrollState，滑动不错位；首列冻结。
 * 外部整页纵向滚动，横滑嵌套在内，不同方向不冲突。
 */
@Composable
fun WideTable(
    columns: List<Col>,
    count: Int,
    modifier: Modifier = Modifier,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    frozen: Boolean = true,
    highlightRow: (Int) -> Boolean = { false },
    cell: @Composable RowScope.(col: Int, row: Int) -> Unit
) {
    val first = if (frozen) 1 else 0
    Column(modifier.fillMaxWidth()) {
        Text("← 左右滑动查看更多列 →", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        // 表头
        Row(Modifier.fillMaxWidth().background(Palette.Brass.copy(alpha = 0.10f)),
            verticalAlignment = Alignment.CenterVertically) {
            if (frozen) Box(Modifier.width(columns[0].width).padding(vertical = 4.dp)) {
                Text(columns[0].header, style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold, color = Palette.Brass)
            }
            Row(Modifier.weight(1f).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
                columns.drop(first).forEachIndexed { i, c ->
                    Box(Modifier.width(c.width).padding(vertical = 4.dp)) {
                        Text(c.header, style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold, color = Palette.Brass)
                    }
                }
            }
        }
        HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
        for (r in 0 until count) {
            Row(Modifier.fillMaxWidth().background(
                if (highlightRow(r)) Palette.Brass.copy(alpha = 0.16f) else Color.Transparent),
                verticalAlignment = Alignment.CenterVertically) {
                if (frozen) Box(Modifier.width(columns[0].width)) { Row { cell(0, r) } }
                Row(Modifier.weight(1f).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
                    columns.drop(first).forEachIndexed { i, c ->
                        Box(Modifier.width(c.width)) { Row { cell(i + first, r) } }
                    }
                }
            }
            HorizontalDivider(color = Palette.Brass.copy(alpha = 0.10f))
        }
    }
}

@Composable
fun RowScope.WText(text: String, bold: Boolean = false, color: Color = Palette.Parchment) {
    Text(text, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall,
        color = color, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagChip(text: String, system: Boolean = false, onRemove: (() -> Unit)? = null) {
    AssistChip(
        onClick = { onRemove?.invoke() },
        label = { Text(if (system) "【系统】$text" else text,
            style = MaterialTheme.typography.bodySmall, color = Palette.Parchment) },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = if (system) Palette.Teal.copy(alpha = 0.25f) else Palette.Brass.copy(alpha = 0.20f),
            labelColor = Palette.Parchment
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickChip(text: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick, enabled = enabled,
        label = { Text(text, style = MaterialTheme.typography.bodySmall) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Palette.PanelBg,
            labelColor = Palette.Parchment,
            disabledContainerColor = Palette.PanelBg,
            disabledLabelColor = Palette.Muted,
            selectedContainerColor = Palette.Brass.copy(alpha = 0.28f),
            selectedLabelColor = Palette.Brass
        )
    )
}

/** 自动换行 chip 行，避免硬塞一行导致拥挤 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ChipFlow(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = { content() }
    )
}

// ---------------- 头像 ----------------

/** 圆形头像：从本机 base64 解码；无图时显示铜金占位字 */
@Composable
fun Avatar(data: String, size: Dp = 40.dp, label: String = "", onClick: (() -> Unit)? = null) {
    val bmp = remember(data) {
        if (data.isBlank()) null else try {
            val bytes = Base64.decode(data, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (e: Exception) { null }
    }
    var m = Modifier.size(size).clip(CircleShape).background(Palette.Brass.copy(alpha = 0.15f))
        .border(1.dp, Palette.Brass.copy(alpha = 0.6f), CircleShape)
    if (onClick != null) m = m.clickable { onClick() }
    Box(m, contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(label.take(1).ifBlank { "?" }, color = Palette.Brass,
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

/** 参考页位置：基础信息区旁的方形肖像框（约 110dp），点击可更换/移除 */
@Composable
fun PortraitBox(data: String, name: String, onChange: () -> Unit, onRemove: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val bmp = remember(data) {
            if (data.isBlank()) null else try {
                val bytes = Base64.decode(data, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            } catch (e: Exception) { null }
        }
        Box(Modifier.size(110.dp).clip(RoundedCornerShape(6.dp))
            .background(Palette.Ink.copy(alpha = 0.6f))
            .border(1.dp, Palette.Brass, RoundedCornerShape(6.dp))
            .clickable { onChange() }, contentAlignment = Alignment.Center) {
            if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text("肖像\n点击设置", color = Palette.Muted, style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onChange,
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("更换") }
            if (data.isNotBlank()) TextButton(onClick = onRemove,
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("移除") }
        }
    }
}

// ---------------- 大白话结果卡（首页与检定弹层共用） ----------------

@Composable
fun ResultCard(r: RollResult, big: Boolean, verdict: String = "") {
    val kept = r.dice.filter { it.kept }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("合计", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            Text("${r.total}", fontSize = if (big) 34.sp else 28.sp,
                fontWeight = FontWeight.Bold, color = Palette.Brass)
        }
        Text("${r.expression} 掷出 ${kept.joinToString("/") { "${it.value}" }}"
                + (if (r.dice.size != kept.size) "（另有 ${r.dice.size - kept.size} 颗未取用）" else "")
                + " → ${r.total}",
            style = MaterialTheme.typography.bodyMedium, color = Palette.Parchment)
        Text("逐骰：" + r.dice.joinToString(" ") { d ->
            "${if (d.kept) "" else "✗"}${d.value}${if (d.tag.isBlank()) "" else "(${d.tag})"}"
        }, style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
        r.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Muted) }
        if (verdict.isNotBlank()) Text(verdict, fontWeight = FontWeight.Bold, color = Palette.Brass)
        Text("图例：✗ = 未取用的骰；括号为奖励/惩罚或优劣势标记；b/p 档位决定取高位或低位。",
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }
}

// ---------------- 统一日志行（判定/暗骰/首页共用） ----------------

@Composable
fun LogRow(l: com.yuanbao.trpgtoolbox.core.RollLogEntry, vm: AppViewModel, showActions: Boolean = true) {
    val time = CardMerge.fmt(l.at)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (l.hidden) {
                Text("$time · ${l.cardName} · ${l.fieldLabel.ifBlank { "暗骰" }} · 结果已打码",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted, fontWeight = FontWeight.Bold)
            } else {
                val head = buildString {
                    append(time)
                    if (l.cardName.isNotBlank()) append(" · ${l.cardName}")
                    if (l.fieldLabel.isNotBlank()) append(" · ${l.fieldLabel}")
                }
                Text(head, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                val result = if (l.diceDetail.isNotBlank()) "${l.expression} → ${l.diceDetail}"
                else "${l.expression} → ${l.total}"
                Text("$result${if (l.grade.isNotBlank()) " · ${l.grade}" else ""}",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
            }
        }
        if (showActions) {
            if (l.hidden) TextButton(onClick = { vm.revealLog(l.id) },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("揭示") }
            TextButton(onClick = { vm.deleteLog(l.id) },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("删除") }
        }
    }
}

// ---------------- 导入预览 ----------------

@Composable
fun ImportPreviewDialog(vm: AppViewModel) {
    val pending by vm.pendingImport.collectAsState()
    val p = pending ?: return
    AlertDialog(
        onDismissRequest = { vm.cancelImport() },
        containerColor = Palette.PanelBg,
        titleContentColor = Palette.Brass,
        textContentColor = Palette.Parchment,
        title = { Text("导入预览确认", fontWeight = FontWeight.Bold, color = Palette.Brass) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(p.summary, color = Palette.Parchment)
                if (p.sameUuidCount > 0) {
                    Text("检测到 ${p.sameUuidCount} 张 uuid 一致的角色卡，请选择处理方式：",
                        fontWeight = FontWeight.Bold, color = Palette.Parchment)
                    if (p.conflictedCount > 0) {
                        Text("其中 ${p.conflictedCount} 张本地已改动（基线版本不同），整卡覆盖会吃掉你自己的加点与装备。",
                            color = Palette.Error, style = MaterialTheme.typography.bodySmall)
                    }
                } else Text("未检测到 uuid 冲突，将直接加入角色卡库。", color = Palette.Parchment)
                Text("系统时间只作展示；时间线按本地序号排序，覆盖前会备份旧卡。头像只在整卡覆盖时更换。",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.commitImport(CardMerge.Decision.STATE_ONLY) },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) {
                Text(if (p.sameUuidCount > 0) "只合并状态字段（推荐）" else "导入")
            }
        },
        dismissButton = {
            Row {
                if (p.sameUuidCount > 0) TextButton(onClick = { vm.commitImport(CardMerge.Decision.OVERWRITE) },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("整卡覆盖") }
                TextButton(onClick = { vm.cancelImport() },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("取消") }
            }
        }
    )
}

@Composable
fun SimpleMessage(vm: AppViewModel) {
    val msg by vm.message.collectAsState()
    if (msg.isNotBlank()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Snackbar(
                modifier = Modifier.padding(12.dp),
                containerColor = Palette.PanelBg,
                contentColor = Palette.Parchment,
                action = { TextButton(onClick = { vm.clearMessage() },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("关闭") } }
            ) { Text(msg, color = Palette.Parchment) }
        }
    }
}
