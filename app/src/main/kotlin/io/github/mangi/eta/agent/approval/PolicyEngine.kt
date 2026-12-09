package io.github.mangi.eta.agent.approval

/**
 * 审批策略引擎：纯函数，不碰 Android API，方便单测。
 *
 * 三档模式的行为：
 * - 完全访问：只拦硬红线，其余一律放行
 * - 智能审批：只读放行；写入、破坏性、凭据、系统级先问
 * - 手动审批：只读放行；其余全部先问
 *
 * 硬红线优先于任何模式：命中即拒绝，且不给用户批准入口。
 */
internal object PolicyEngine {

    /** 工作区 shell：危险命令已由硬红线覆盖，智能审批下不值得每次都打断。 */
    private val shellTools = setOf("terminal", "terminal_job", "terminal_daemon")

    fun evaluate(
        toolName: String,
        argumentsJson: String,
        mode: AgentPermissionMode,
    ): PolicyVerdict {
        val assessment = ApprovalRules.assess(toolName, argumentsJson)
        if (assessment.redLine != null) {
            return PolicyVerdict.Deny(
                code = "HARD_RED_LINE",
                message = "该操作命中硬红线（${assessment.redLine}），已拒绝执行",
            )
        }
        return when (mode) {
            AgentPermissionMode.FULL_ACCESS -> PolicyVerdict.Allow
            AgentPermissionMode.SMART_APPROVAL -> when {
                assessment.risk.allowedInSmartMode -> PolicyVerdict.Allow
                toolName in shellTools -> PolicyVerdict.Allow
                else -> PolicyVerdict.AskUser(assessment)
            }
            AgentPermissionMode.MANUAL_APPROVAL ->
                if (assessment.risk == ApprovalRisk.SAFE) PolicyVerdict.Allow
                else PolicyVerdict.AskUser(assessment)
        }
    }

    /** 待审时给用户看的参数摘要：截断到 200 字，避免弹窗被长命令撑爆。 */
    fun summarizeArguments(argumentsJson: String, limit: Int = 200): String {
        val compact = argumentsJson.replace(Regex("\\s+"), " ").trim()
        if (compact.isEmpty() || compact == "{}") return "（无参数）"
        return if (compact.length <= limit) compact else compact.take(limit) + "…"
    }
}
