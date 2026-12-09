package io.github.mangi.eta.ui.components

import android.app.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.mangi.eta.agent.approval.PendingApprovalStore

/**
 * 待审弹窗宿主。
 *
 * 挂在 App 根部，观察 [PendingApprovalStore.queue]：工具线程在审批闸门挂起后，
 * 这里弹出确认框，用户点「允许一次 / 拒绝」才继续。
 *
 * 用系统 AlertDialog 而不是 Compose 弹窗：它能在任意界面层级上稳定显示，
 * 且不依赖当前主题；审批这种一次性、需要明确点击的交互，原生框最不容易出错。
 */
@Composable
internal fun ApprovalPromptHost() {
    val context = LocalContext.current
    val pending by PendingApprovalStore.queue.collectAsState()
    var dialog by remember { mutableStateOf<AlertDialog?>(null) }

    LaunchedEffect(pending?.id) {
        val request = pending
        if (request == null) {
            dialog?.dismiss()
            dialog = null
            return@LaunchedEffect
        }
        val created = AlertDialog.Builder(context)
            .setTitle("需要你确认：${request.risk.label}")
            .setMessage(
                buildString {
                    append(request.reason)
                    append("\n\n工具：")
                    append(request.toolName)
                    append("\n参数：")
                    append(request.argumentsSummary)
                },
            )
            .setPositiveButton("允许一次") { _, _ -> PendingApprovalStore.approve(request.id) }
            .setNegativeButton("拒绝") { _, _ -> PendingApprovalStore.deny(request.id) }
            .setCancelable(false)
            .create()
        created.setOnDismissListener {
            if (dialog === created) dialog = null
        }
        runCatching { created.show() }
        dialog = created
    }
}
