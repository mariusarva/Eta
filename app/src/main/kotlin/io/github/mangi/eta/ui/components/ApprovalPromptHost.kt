package io.github.mangi.eta.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.github.mangi.eta.agent.approval.PendingApprovalStore
import io.github.mangi.eta.data.model.AppearanceUiStyle
import io.github.mangi.eta.ui.app.LocalUiStyle
import io.github.mangi.eta.ui.components.coui.CouiConfirmDialog
import io.github.mangi.eta.ui.components.currentGlassOverlayBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog

/**
 * 待审弹窗宿主。
 *
 * 挂在 App 根部，观察 [PendingApprovalStore.queue]：工具线程在审批闸门挂起后，
 * 这里按当前界面风格（COUI / MIUIX）弹出确认框，用户点「允许一次 / 拒绝」才继续。
 *
 * 两种风格复用各自既有的确认弹窗组件，避免出现一个和全局观感不一致的原生框。
 */
@Composable
internal fun ApprovalPromptHost() {
    val pending by PendingApprovalStore.queue.collectAsState()
    val request = pending ?: return

    val title = "需要你确认"
    val message = buildString {
        append(request.risk.label)
        // reason 常常与风险标签同义（如「系统级操作」），重复显示会把弹窗撑长
        if (request.reason.isNotBlank() && request.reason != request.risk.label) {
            append(" · ")
            append(request.reason)
        }
        append("\n\n工具：")
        append(request.toolName)
        append("\n参数：")
        append(request.argumentsSummary)
    }
    val onAllow = { PendingApprovalStore.approve(request.id) }
    val onDeny = { PendingApprovalStore.deny(request.id) }

    when (LocalUiStyle.current) {
        AppearanceUiStyle.COUI -> {
            CouiConfirmDialog(
                visible = true,
                title = title,
                message = message,
                confirmText = "允许一次",
                cancelText = "拒绝",
                destructive = false,
                scrollableContent = true,
                onConfirm = onAllow,
                onDismissRequest = onDeny,
            )
        }

        AppearanceUiStyle.MIUIX -> {
            GlassDialog(
                show = true,
                backdrop = currentGlassOverlayBackdrop(),
                title = title,
                summary = message,
                onDismissRequest = onDeny,
            ) {
                MiuixDialogActions(
                    confirmText = "允许一次",
                    cancelText = "拒绝",
                    destructive = false,
                    onCancel = onDeny,
                    onConfirm = onAllow,
                )
            }
        }
    }
}
