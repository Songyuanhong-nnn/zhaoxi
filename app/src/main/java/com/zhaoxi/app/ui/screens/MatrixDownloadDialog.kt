package com.zhaoxi.app.ui.screens

import androidx.compose.runtime.Composable

/** 矩阵化简器下载入口：在 App 内确认后再下载安装包，不跳转外部网页。 */
@Composable
fun MatrixDownloadDialog(onClose: () -> Unit) {
    ProjectDirectDownloadDialog(projectKey = "matrix", onClose = onClose)
}
