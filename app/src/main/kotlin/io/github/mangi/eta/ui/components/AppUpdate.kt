package io.github.mangi.eta.ui.components

import android.content.Context
import androidx.compose.foundation.background
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.mangi.eta.BuildConfig
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 自动检测更新。
 *
 * 数据源是仓库的 `releases/latest`；比较依据是 tag 里的 `fork.N`，
 * 因为 Eta fork 的 versionName 长这样：`3.6-fork.56+f94185b`。
 *
 * 默认行为：
 * - 启动后按需检查（至少间隔 24 小时，忽略的版本不再提示）
 * - 只提示，不后台自动装；下载需要用户点，安装交给系统安装器
 */
internal object AppUpdateChecker {

    private const val REPO = "mariusarva/Eta"
    private const val PREFS = "eta_update_check"
    private const val KEY_LAST_CHECK = "last_check_at"
    private const val KEY_IGNORED = "ignored_tag"
    private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
    private const val APK_LIMIT_BYTES = 200L * 1024 * 1024

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    internal data class UpdateInfo(
        val tag: String,
        val title: String,
        val notes: String,
        val apkUrl: String,
        val sizeBytes: Long,
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    internal fun currentFork(): Int =
        Regex("fork\\.(\\d+)").find(BuildConfig.VERSION_NAME)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    private fun forkOf(tag: String): Int =
        Regex("fork\\.(\\d+)").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    /** 距上次检查是否已过 24 小时，且该 tag 未被用户忽略。 */
    internal fun shouldCheck(context: Context): Boolean {
        val now = System.currentTimeMillis()
        val last = prefs(context).getLong(KEY_LAST_CHECK, 0L)
        return now - last >= CHECK_INTERVAL_MS
    }

    internal fun ignore(context: Context, tag: String) {
        prefs(context).edit().putString(KEY_IGNORED, tag).apply()
    }

    internal suspend fun fetchLatest(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        prefs(context).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
        val request = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "eta-update-check")
            .build()
        val body = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext null
            response.body?.string().orEmpty()
        }
        if (body.isBlank()) return@withContext null
        val json = JSONObject(body)
        val tag = json.optString("tag_name").ifBlank { return@withContext null }
        if (tag == prefs(context).getString(KEY_IGNORED, null)) return@withContext null
        if (forkOf(tag) <= currentFork()) return@withContext null
        val assets = json.optJSONArray("assets")
        var apkUrl = ""
        var size = 0L
        if (assets != null) {
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                val name = asset.optString("name")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                apkUrl = asset.optString("browser_download_url")
                size = asset.optLong("size", 0L)
                break
            }
        }
        if (apkUrl.isBlank()) return@withContext null
        UpdateInfo(
            tag = tag,
            title = json.optString("name").ifBlank { tag },
            notes = json.optString("body").take(2000),
            apkUrl = apkUrl,
            sizeBytes = size,
        )
    }

    suspend fun download(
        context: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        // 必须落在 FileProvider 覆盖范围内（eta_file_paths.xml 的 shared_images/）。
        val dir = File(context.cacheDir, "shared_images").apply { check(isDirectory || mkdirs()) }
        dir.listFiles()?.filter { it.name.startsWith("eta-update-") && it.extension == "apk" }?.forEach { it.delete() }
        val target = File(dir, "eta-update-${info.tag}.apk")
        val request = Request.Builder().url(info.apkUrl).header("User-Agent", "eta-update-check").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("下载失败：HTTP ${response.code}")
            val total = response.body?.contentLength()?.takeIf { it > 0 } ?: info.sizeBytes
            val sink = target.outputStream()
            sink.use { output ->
                response.body?.byteStream()?.use { stream ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = stream.read(buffer)
                        if (read < 0) break
                        written += read
                        require(written <= APK_LIMIT_BYTES) { "安装包超过 200 MiB，请到 Release 页手动下载" }
                        output.write(buffer, 0, read)
                        if (total > 0) onProgress(((written * 100) / total).toInt().coerceIn(0, 100))
                    }
                }
            }
        }
        if (target.length() <= 0L) {
            target.delete()
            error("下载为空文件")
        }
        target
    }

    fun install(context: Context, file: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            Toast.makeText(context, "允许此来源后返回，再点一次安装", Toast.LENGTH_LONG).show()
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

/**
 * 有新版本时弹出的提示。只做三件事：显示版本、下载并安装、跳过此版本。
 */
@Composable
internal fun AppUpdateDialog(info: AppUpdateChecker.UpdateInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember(info.tag) { mutableStateOf<Int?>(null) }
    var error by remember(info.tag) { mutableStateOf<String?>(null) }

    EtaWindowDialog(show = true, title = "发现新版本 ${info.tag}", onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "当前 ${BuildConfig.VERSION_NAME}" + if (info.sizeBytes > 0) " · 新包 ${formatFileSize(info.sizeBytes)}" else "",
                style = MiuixTheme.textStyles.footnote2,
            )
            if (info.notes.isNotBlank()) {
                Text(
                    text = info.notes,
                    modifier = Modifier.height(180.dp).verticalScroll(rememberScrollState()),
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            progress?.let { percent ->
                // 自绘进度条：不引入 material3，避免与 Miuix 主题混用
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(MiuixTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(2.dp)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(percent / 100f)
                            .height(4.dp)
                            .background(MiuixTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
                    )
                }
                Text("正在下载 $percent%", style = MiuixTheme.textStyles.footnote2)
            }
            error?.let { Text(it, style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.primary) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FileCardPill(
                    text = if (progress == null) "下载并安装" else "下载中",
                    enabled = progress == null,
                    selected = true,
                ) {
                    progress = 0
                    error = null
                    scope.launch {
                        try {
                            val file = AppUpdateChecker.download(context, info) { progress = it }
                            progress = null
                            AppUpdateChecker.install(context, file)
                            onDismiss()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            progress = null
                            error = failure.message ?: "下载失败"
                        }
                    }
                }
                FileCardPill("跳过此版本") {
                    AppUpdateChecker.ignore(context, info.tag)
                    onDismiss()
                }
                FileCardPill("稍后", icon = null) { onDismiss() }
            }
        }
    }
}

/**
 * 启动后按需检查一次；有更新时把 [info] 抛出到界面上显示。
 */
@Composable
internal fun rememberAppUpdate(): AppUpdateChecker.UpdateInfo? {
    val context = LocalContext.current
    var info by remember { mutableStateOf<AppUpdateChecker.UpdateInfo?>(null) }
    LaunchedEffect(Unit) {
        if (!AppUpdateChecker.shouldCheck(context)) return@LaunchedEffect
        info = runCatching { AppUpdateChecker.fetchLatest(context) }.getOrNull()
    }
    return info
}
