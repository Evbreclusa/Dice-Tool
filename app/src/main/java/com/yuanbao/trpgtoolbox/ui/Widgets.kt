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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
fun Panel(modifier: Modifier = Modifier, dark: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (dark) Color(0xFF080F18).copy(alpha = 0.96f) else Palette.PanelBg.copy(alpha = 0.90f),
            contentColor = Palette.Parchment
        ),
        border = BorderStroke(if (dark) 2.dp else 1.dp, Palette.Brass.copy(alpha = if (dark) 0.7f else 0.35f))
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
/** 矮框：约比文字厚一些（34dp），标签移到框外，行间留 4dp 不挤 */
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
    enabled: Boolean = true,
    placeholder: String = ""
) {
    val align = if (numeric) TextAlign.Center else TextAlign.Start
    val style = MaterialTheme.typography.bodySmall.copy(
        color = if (enabled) Palette.Parchment else Palette.Muted, textAlign = align)
    val field: @Composable (Modifier) -> Unit = { m ->
        // 自绘矮框：Material3 OutlinedTextField 自带约 56dp 内边距，压不下去
        val box = if (singleLine) m.height(34.dp) else m.heightIn(min = 34.dp)
        Box(box.border(1.dp, if (enabled) Palette.BrassDim else Palette.BrassDim.copy(alpha = 0.45f),
            RoundedCornerShape(6.dp))
            .background(Palette.PanelBg.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
            BasicTextField(
                value = value,
                onValueChange = { s -> if (!numeric || s.isEmpty() || s.all { it.isDigit() || it == '-' }) onValue(s) },
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                singleLine = singleLine,
                maxLines = maxLines,
                textStyle = style,
                cursorBrush = SolidColor(Palette.Brass)
            ) { inner ->
                Box(Modifier.fillMaxWidth(), contentAlignment = if (singleLine) Alignment.Center else Alignment.TopStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, modifier = Modifier.fillMaxWidth(), textAlign = align,
                            style = MaterialTheme.typography.bodySmall.copy(color = Palette.Muted))
                    }
                    inner()
                }
            }
        }
    }
    if (label != null) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            field(Modifier.fillMaxWidth())
        }
    } else field(modifier)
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
/** 列间/边界的铜金细竖线；strong=true 用于冻结区与横滑区之间的高对比分割 */
@Composable
private fun DividerV(strong: Boolean = false) {
    Box(Modifier.width(if (strong) 2.dp else 1.dp).height(34.dp)
        .background(if (strong) Palette.Brass.copy(alpha = 0.85f) else Palette.Brass.copy(alpha = 0.28f)))
}

@Composable
fun WideTable(
    columns: List<Col>,
    count: Int,
    modifier: Modifier = Modifier,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    frozen: Boolean = true,
    frozenCount: Int = if (frozen) 1 else 0,
    highlightRow: (Int) -> Boolean = { false },
    cell: @Composable RowScope.(col: Int, row: Int) -> Unit
) {
    val first = frozenCount.coerceIn(0, columns.size)
    // 冻结列收窄，把宽度让给右侧横滑区
    val frozenWidths = columns.take(first).map { (it.width.value * 0.72f).dp }
    Column(modifier.fillMaxWidth()
        .border(1.dp, Palette.Brass.copy(alpha = 0.35f), RoundedCornerShape(4.dp))) {
        Text("← 左右滑动查看更多列 →", Modifier.padding(start = 6.dp, top = 3.dp),
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        // 表头：灰底 + 上下分割线 + 冻结区高对比竖线
        HorizontalDivider(color = Palette.Brass.copy(alpha = 0.45f))
        Row(Modifier.fillMaxWidth().background(Palette.Brass.copy(alpha = 0.12f)),
            verticalAlignment = Alignment.CenterVertically) {
            columns.take(first).forEachIndexed { i, c ->
                Box(Modifier.width(frozenWidths[i]).padding(start = 6.dp, top = 4.dp, bottom = 4.dp)) {
                    Text(c.header, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold, color = Palette.Brass)
                }
                DividerV(strong = i == first - 1)
            }
            Row(Modifier.weight(1f).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
                columns.drop(first).forEach { c ->
                    Box(Modifier.width(c.width).padding(start = 5.dp, top = 4.dp, bottom = 4.dp)) {
                        Text(c.header, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold, color = Palette.Brass)
                    }
                    DividerV()
                }
            }
        }
        HorizontalDivider(color = Palette.Brass.copy(alpha = 0.55f))
        for (r in 0 until count) {
            Row(Modifier.fillMaxWidth().background(
                if (highlightRow(r)) Palette.Brass.copy(alpha = 0.16f) else Color.Transparent),
                verticalAlignment = Alignment.CenterVertically) {
                columns.take(first).forEachIndexed { i, c ->
                    Box(Modifier.width(frozenWidths[i])) { Row { cell(i, r) } }
                    DividerV(strong = i == first - 1)
                }
                Row(Modifier.weight(1f).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
                    columns.drop(first).forEachIndexed { i, c ->
                        Box(Modifier.width(c.width)) { Row { cell(i + first, r) } }
                        DividerV()
                    }
                }
            }
            HorizontalDivider(color = Palette.Brass.copy(alpha = 0.22f))
        }
    }
}

@Composable
fun RowScope.WText(text: String, bold: Boolean = false, color: Color = Palette.Parchment,
                   center: Boolean = true) {
    Text(text, modifier = Modifier.fillMaxWidth(), textAlign = if (center) TextAlign.Center else TextAlign.Start,
        style = MaterialTheme.typography.bodySmall,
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

/** 分类 chips 单行横滑，不堆多行；选中态用铜金高亮 */
@Composable
fun ChipScrollRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) { content() }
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

/** 参考页位置：基础信息卡片上方的独立大肖像方框，点击可更换/移除 */
@Composable
fun PortraitBox(data: String, name: String, onChange: () -> Unit, onRemove: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val bmp = remember(data) {
            if (data.isBlank()) null else try {
                val bytes = Base64.decode(data, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            } catch (e: Exception) { null }
        }
        Box(Modifier.fillMaxWidth().height(250.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Palette.Ink.copy(alpha = 0.6f))
            .border(1.dp, Palette.BrassDim, RoundedCornerShape(8.dp))
            .clickable { onChange() }, contentAlignment = Alignment.Center) {
            if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text("点击上传头像", color = Palette.Muted, style = MaterialTheme.typography.bodyMedium)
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
                // 旧版把打码结果存成 0，升级后无法还原，明确标注可单行删除
                val lost = l.secret && l.diceDetail.isBlank() && l.total == 0
                Text(if (lost) "结果不可恢复（旧版记录），可删除后重掷"
                     else "$result${if (l.grade.isNotBlank()) " · ${l.grade}" else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (lost) Palette.Muted else Palette.Parchment)
            }
        }
        if (showActions) {
            if (l.hidden) TextButton(onClick = { vm.revealLog(l.id) },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("揭示") }
            else if (l.secret || l.revealed) TextButton(onClick = { vm.hideLog(l.id) },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.BrassDim)) { Text("隐藏") }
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
