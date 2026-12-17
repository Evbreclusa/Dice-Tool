package com.yuanbao.trpgtoolbox.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.trpgtoolbox.R
import com.yuanbao.trpgtoolbox.AppViewModel
import com.yuanbao.trpgtoolbox.core.CardJson

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val big by vm.bigText.collectAsState()
    val logs by vm.logs.collectAsState()
    var exportText by remember { mutableStateOf("") }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.readUri(it)?.let { t -> vm.previewImport(t) } }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.writeUri(it, exportText) }
    }

    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle("设置")
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("投屏 / 大字号结果", fontWeight = FontWeight.Bold)
                    Text("线下同屏时让骰子结果更醒目", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = big, onCheckedChange = { vm.setBigText(it) })
            }
        }

        SectionTitle("导入导出")
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) }, modifier = Modifier.weight(1f)) { Text("导入文件") }
                OutlinedButton(onClick = { exportText = vm.exportBundleText(); exportLauncher.launch("跑团库整体备份.json") }, modifier = Modifier.weight(1f)) { Text("整库导出") }
            }
            Text("支持：自有 JSON 人物卡（可带跑团记录）、库整体包、跑团结算文件、纯文本键值卡；导入前必预览确认。",
                style = MaterialTheme.typography.bodySmall)
            Text("不承诺兼容 D&D Beyond / Roll20 / Fantasy Grounds 格式。", style = MaterialTheme.typography.bodySmall)
        }

        SectionTitle("数据")
        Panel {
            Text("本地检定日志 ${logs.size} 条（上限 5000 滚动清理）", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { vm.clearLogs() }) { Text("清空检定日志") }
        }

        SectionTitle("隐私与口径")
        Panel {
            Text("· 默认不声明网络权限，全部数据留在设备本地", style = MaterialTheme.typography.bodySmall)
            Text("· 不上传、不分析、无埋点；导出位置由你通过系统文件选择器决定", style = MaterialTheme.typography.bodySmall)
            Text("· 卸载或清除数据会丢失数据，建议定期整库导出备份", style = MaterialTheme.typography.bodySmall)
            Text("· 仅用于线下面对面跑团：无联机房间、无账号、无云同步、无自动战斗裁决", style = MaterialTheme.typography.bodySmall)
            Text("· 规则口径：COC 第七版；DND 锁定 5e 2014 / SRD 5.1；技能基础值个别中文转录有差异，以规则书或 KP 确认为准",
                style = MaterialTheme.typography.bodySmall)
            Text("· 字段提示为自撰简述，不内置规则书原文；Chaosium 与 Wizards of the Coast 相关商标归各自所有者，本 App 与二者无关联",
                style = MaterialTheme.typography.bodySmall)
            Text("· 文件 schema_version v${CardJson.SCHEMA_VERSION}；低版本自动迁移，高版本拒绝导入",
                style = MaterialTheme.typography.bodySmall)
        }

        SectionTitle("关于 · 命轮投掷")
        Panel {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.art_hero),
                contentDescription = "命轮投掷主题插画",
                modifier = Modifier.fillMaxWidth().height(220.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
            Spacer(Modifier.height(8.dp))
            Text("命轮投掷 v1.0.0 · 私人本地使用", style = MaterialTheme.typography.bodySmall)
            Text("主题配色取自素材：深墨蓝底 / 做旧古铜金 / 羊皮纸浅字；启动徽记、背景暗纹、主视觉与装饰边框均为本 App 自带的原创风格插画。",
                style = MaterialTheme.typography.bodySmall)
            Text("素材存放：res/drawable/ 与 assets/art/（原始尺寸备份，可自行替换同名文件）。",
                style = MaterialTheme.typography.bodySmall)
            Text("字段提示若有译名或数值异议，请以规则书为准并告知 KP/DM 后手动覆写。", style = MaterialTheme.typography.bodySmall)
        }
    }
}
