package io.github.mangi.eta.agent.approval

import org.json.JSONObject

/**
 * 工具风险判定与硬红线。
 *
 * 判定原则：**宁可多问，不要漏问**。没被明确列进白名单的工具一律按写入处理，
 * 这样以后新增工具不会默认获得静默执行权。
 */
internal object ApprovalRules {

    private val safeTools = setOf(
        "get_current_context", "device_status", "network_info", "search_apps",
        "observe_screen", "get_display_state", "get_sound_state", "get_device_state",
        "get_flashlight", "get_hotspot", "inspect_app", "stat_file", "get_page_info",
        "list_directory", "glob_files", "grep_files", "skills_list", "skills_read",
        "skills_list_curated", "tasks_list", "list_calendars", "read_calendar_event",
        "list_alarms", "list_active_timers", "get_readable", "find_elements", "get_text",
        "memory_get", "character_memory_get",
    )

    private val credentialTools = setOf(
        "wifi_credentials", "read_sms_code", "get_setting", "get_clipboard",
        "search_clipboard_history", "set_setting",
    )

    private val sensitiveReadTools = setOf(
        "get_logcat", "recent_notifications", "search_notification_history",
        "recent_app_activity", "app_usage_summary", "get_health_summary",
        "get_current_location", "read_image", "read_file",
        "search_media", "search_audio", "search_recordings", "search_files",
        "search_messages", "search_contacts", "search_call_history",
        "search_calendar_events", "search_downloads", "search_personal_orders",
        "search_qq_chat_images", "search_wechat_chat_images", "search_notes",
        "search_coloros_notes", "search_system_memories", "search_coloros_memories",
        "search_memory_collections", "search_bills", "search_flights", "search_hotels",
        "search_trains", "search_daily_events", "search_todos", "search_calendar_todos",
        "search_saved_places", "search_recordings", "search_recording_summaries",
        "search_url", "top_memory_apps", "top_storage_apps", "app_usage_summary",
    )

    private val destructiveTools = setOf(
        "delete_alarm", "delete_calendar_event", "delete_note", "tasks_delete",
        "force_stop", "freeze", "app_state_control",
    )

    private val systemTools = setOf(
        "terminal", "terminal_job", "terminal_daemon", "set_device_state",
        "open_system_panel", "set_alarm", "set_timer",
    )

    /** 命中即拒绝、不给批准机会的硬红线。 */
    private val terminalRedLines = listOf(
        "rm -rf /" to "尝试删除根目录",
        "rm -rf /*" to "尝试删除根目录",
        "mkfs" to "尝试格式化分区",
        "pm uninstall io.github.mangi.eta" to "尝试卸载 Eta 自身",
        "pm clear io.github.mangi.eta" to "尝试清空 Eta 自身数据",
        "dd if=" to "直接写块设备",
    )

    fun assess(toolName: String, argumentsJson: String): ApprovalAssessment {
        redLine(toolName, argumentsJson)?.let { reason ->
            return ApprovalAssessment(ApprovalRisk.DESTRUCTIVE, reason, redLine = reason)
        }
        return when {
            toolName.startsWith("mcp_") ->
                ApprovalAssessment(ApprovalRisk.CREDENTIAL, "调用外部 MCP 服务")
            toolName in credentialTools ->
                ApprovalAssessment(ApprovalRisk.CREDENTIAL, "读取凭据或系统设置")
            toolName in safeTools ->
                ApprovalAssessment(ApprovalRisk.SAFE, "只读查询")
            toolName in sensitiveReadTools ->
                ApprovalAssessment(ApprovalRisk.SENSITIVE_READ, "读取个人数据")
            toolName in destructiveTools ->
                ApprovalAssessment(ApprovalRisk.DESTRUCTIVE, "会删除或中断数据")
            toolName in systemTools ->
                ApprovalAssessment(ApprovalRisk.SYSTEM, "系统级操作")
            else ->
                ApprovalAssessment(ApprovalRisk.SENSITIVE_WRITE, "会改变设备状态")
        }
    }

    private fun redLine(toolName: String, argumentsJson: String): String? {
        if (toolName != "terminal" && toolName != "terminal_job" && toolName != "terminal_daemon") {
            return null
        }
        val command = runCatching {
            JSONObject(argumentsJson.ifBlank { "{}" }).optString("command", "")
        }.getOrNull().orEmpty()
        if (command.isBlank()) return null
        val normalized = command.lowercase().replace(Regex("\\s+"), " ")
        terminalRedLines.forEach { (needle, reason) ->
            if (normalized.contains(needle)) return reason
        }
        return null
    }
}
