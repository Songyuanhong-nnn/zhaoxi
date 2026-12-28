package com.zhaoxi.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.zhaoxi.app.R

/**
 * 统一带动画窗口的 Dialog：进场淡入 + 轻上移，关闭时即使调用方直接 if(false) 移除，
 * Android 系统窗口层也会完整播放淡出退场动画，不再生硬直跳。
 */
@Composable
fun AnimatedAppDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { w ->
                val lp = w.attributes
                lp.windowAnimations = R.style.ZhaoxiDialogWindowAnim
                w.attributes = lp
            }
        }
        content()
    }
}
