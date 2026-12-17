package com.yuanbao.trpgtoolbox.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.trpgtoolbox.AppViewModel
import com.yuanbao.trpgtoolbox.R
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

    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState())) {
        SectionTitle("设置")
        Panel {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("投屏 / 大字号结果", fontWeight = FontWeight.Bold, color = Palette.Parchment)
                    Text("线下同屏时让骰子结果更醒目", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                Switch(checked = big, onCheckedChange = { vm.setBigText(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Palette.Ink,
                        checkedTrackColor = Palette.Brass, uncheckedTrackColor = Palette.Muted))
            }
        }

        SectionTitle("导入导出")
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink),
                    modifier = Modifier.weight(1f)) { Text("导入文件") }
                OutlinedButton(onClick = { exportText = vm.exportBundleText(); exportLauncher.launch("命轮投掷_整库备份.json") },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment),
                    modifier = Modifier.weight(1f)) { Text("整库导出") }
            }
            InfoLine("支持", "自有 JSON 人物卡（可带跑团记录）、库整体包、跑团结算文件、纯文本键值卡；导入前必预览确认")
            InfoLine("不兼容", "D&D Beyond / Roll20 / Fantasy Grounds 格式")
            InfoLine("文件格式", "schema_version v${CardJson.SCHEMA_VERSION}；v1 由单一迁移器升级，高版本拒绝导入")
            InfoLine("整库包", "含三库 + 关联 + 会话 + 时间线 + 日志 + 敌人实例 + KP 存档 + 自定义武器模板 + 压缩头像")
            InfoLine("单卡/结算卡", "单卡可选「含头像」；结算卡默认不带头像、不携带 KP 侧敌人数据")
        }

        SectionTitle("数据")
        Panel {
            InfoLine("检定日志", "${logs.size} 条（上限 5000 滚动清理）")
            TextButton(onClick = { vm.clearLogs() },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("清空检定日志") }
        }

        SectionTitle("隐私与口径")
        Panel {
            listOf(
                "网络" to "默认不声明网络权限，全部数据留在设备本地",
                "上传" to "不上传、不分析、无埋点；导出位置由系统文件选择器决定",
                "备份" to "卸载或清除数据会丢失数据，建议定期整库导出",
                "用途" to "仅线下面对面跑团：无联机房间、无账号、无云同步、无自动战斗裁决",
                "规则" to "COC 第七版；DND 锁定 5e 2014 / SRD 5.1；个别技能基础值以规则书或 KP 为准",
                "版权" to "字段提示与美术为自撰/原创风格，不内置官方插图；相关商标归各自所有者，仅私人本地非商用"
            ).forEach { (k, v) -> InfoLine(k, v) }
        }

        SectionTitle("关于 · 命轮投掷")
        Panel {
            Image(
                painter = painterResource(R.drawable.art_hero),
                contentDescription = "命轮投掷主题插画",
                modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.height(8.dp))
            Text("命轮投掷 v1.0.0 · 私人本地使用", fontWeight = FontWeight.Bold, color = Palette.Brass)
            InfoLine("配色", "深墨蓝底 / 做旧古铜金 / 羊皮纸浅字")
            InfoLine("素材", "启动徽记、背景暗纹、主视觉与装饰边框均为本 App 自带的原创风格插画")
            InfoLine("存放", "res/drawable/ 与 assets/art/（原始尺寸备份，可自行替换）")
            InfoLine("提示", "字段提示若有译名或数值异议，请以规则书为准并告知 KP/DM 后手动覆写")
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun InfoLine(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(key, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Palette.Brass)
        Text(value, Modifier.weight(3f), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
    }
}
