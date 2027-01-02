package com.zhaoxi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.StarUi

/**
 * 星舰统一「玩法帮助文档」弹窗：界面主流程只保留简洁操作与关键数字，
 * 详细规则、收益口径、守卫细则、母港简介与数据口径都集中在这里，想看时点「? 说明」查阅。
 */
@Composable
fun StarshipHelpDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = StarUi.Card,
        shape = RoundedCornerShape(24.dp),
        title = { Text("星舰玩法说明", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink) },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                HelpSection("1. 免费体验与正式乘坐") {
                    HelpLine("• " + RocketFlightLogic.FREE_TRIAL_NO_CHARGE_ZH + " 默认流萤简版模型，也可自由切换 R1–R4 四款火箭模型演练；仍须完成开启飞行模式、关闭 WiFi 与移动数据硬自检并全程断网飞行（网络违规同样伞降中止），安检可一键快进，10 秒直接报数后点火。")
                    HelpLine("• " + RocketFlightLogic.FORMAL_RIDE_CONDITIONS_ZH)
                    HelpLine("• 工分与专注时长从哪来：去前面的像素小镇（专注小镇），通过日常专注、生活互动、完成任务赚取工分并累积专注时长。")
                }
                HelpSection("2. 火箭 · 助推 · 射程") {
                    HelpLine("• 四款火箭 R1–R4 与四种助推构型均可自由组合；火箭推力数值与助推推力数值相加，决定组合射程上限（小火箭配强助推可达更高距离档）。")
                    HelpLine("• 助推额外利率加成：" + AstroCatalog.boosterOptions.joinToString("；") { "${it.shortName} 推力+${it.thrustValue.toInt()}、利率+${(it.profitRateBonus * 100).toInt()}%" } + "。组合射程范围内才能选定对应目的地。")
                }
                HelpSection("3. 座位与 5 档抵押回报") {
                    HelpLine("• 每款火箭有专属座舱席位，直接在俯视座位图上点选；座位标价不同，对应最低底押基准不同。")
                    HelpLine("• 抵押只能选 5 个固定档位（最低底押到 3 倍底押之间），不支持手动输入；档位越高，成功时的阶梯抵押净回报与利率加成越高，失败则已交抵押全部扣除。")
                    HelpLine("• 正常抵达：退还全部抵押本金 + 发放阶梯抵押净回报 + 正常专注工分。航空日志默认只展示最新 5 条。")
                }
                HelpSection("4. 点火反悔期与飞行守卫") {
                    HelpLine("• 10..1 直接报数倒计时期间属于反悔期：点「反悔取消」、按系统返回键或切出 App，均全额退还押金、工分零扣除；倒计时结束正式起飞后才开始计时并锁定抵押。")
                    HelpLine("• 正式起飞后需保持飞行模式、关闭 WiFi 与移动数据；网络违规超过 10 秒触发返回舱伞降中止、抵押全扣；手动中止航程须二次确认后才会执行；航行中划掉 App 后台卡片或杀进程本次直接作废、没收抵押。")
                    HelpLine("• 好友组队一起升空：在星图上方进入组队大厅，伙伴加入时只领取一次编队航线卡，随后各自开启飞行模式在本机独立航行，飞行全程互不传数据。")
                    HelpLine("• 航行时长规则：最低 30 分钟，且不少于当前目的地推荐时长（推荐值随距离正比增长）。")
                }
                HelpSection("5. 发射母港与星图") {
                    HelpLine("• 切换母港后，上方大地球与下方母港定位小地球都会自转到对应发射场上空；两张图都完整绘制真实世界周边陆地与标准中国疆域（含台湾岛、南沙群岛）。")
                    AstroCatalog.launchSites.forEach { s ->
                        HelpLine("• ${s.nameZh}：${s.noteZh}")
                    }
                    HelpLine("• 星图三标签：银河系图看深空目标、今日行星看行星位置与距离航线、近地轨道看发射母港与轨道倾角。")
                }
                HelpSection("6. 目的地与天文数据口径") {
                    HelpLine("• 共 ${AstroCatalog.destinations.size} 个真实天体/站位，按 D1–D12 距离区间分档；距离采用真实天文参数（近地轨道按真实高度公里计），航行画面按专注时长做时间尺度映射，并非宣称几十分钟实飞数光年。")
                    HelpLine("• 天体轨道高度/周期与描述详情可在「目的地」展开列表里点选查看，公开来源为 JPL / 公开天文资料。")
                }
            }
        },
        confirmButton = {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(StarUi.TealStrong).clickable(onClick = onClose).padding(horizontal = 20.dp, vertical = 9.dp)
            ) { Text("知道了", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
        }
    )
}

@Composable
private fun HelpSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StarUi.Subtle).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StarUi.TealStrong)
        content()
    }
}

@Composable
private fun HelpLine(text: String) {
    Text(text, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = StarUi.Ink)
}
