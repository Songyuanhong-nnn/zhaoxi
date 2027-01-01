package com.zhaoxi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans

/** 支持项目入口：仅展示「敬请期待」，不跳转任何外部链接、不含任何链接密文或解密逻辑。 */
@Composable
fun StarSupportCard(state: ZhaoxiState, onBanner: (String) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onBanner("敬请期待") }) {
            Text("⭐ 支持项目", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkSoft, modifier = Modifier.weight(1f))
            Text("敬请期待", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft, modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 10.dp, vertical = 6.dp))
        }
    }
}
