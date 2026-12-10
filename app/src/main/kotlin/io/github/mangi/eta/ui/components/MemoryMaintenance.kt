package io.github.mangi.eta.ui.components

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 应用级内存清理结果。
 *
 * [cacheFreedBytes] 是删掉的缓存文件体积，[javaHeapFreedBytes] 是一次 GC 后本进程堆占用的下降量。
 * 两者都不是「系统可用内存」，普通应用拿不到那项权限。
 */
internal data class MemoryCleanResult(
    val cacheFreedBytes: Long,
    val javaHeapFreedBytes: Long,
) {
    val totalFreedBytes: Long get() = cacheFreedBytes + javaHeapFreedBytes
}

/**
 * 清理本应用能真正清掉的东西：
 * 1. `cacheDir` 下的文件（含 `shared_images` 里待分享/待安装的副本、旧更新包）；
 * 2. 请求一次 GC，回收本进程 Java 堆里的垃圾。
 *
 * 不做、也做不到的事：回收其它应用的常驻内存（需要杀进程权限），或者改系统内存参数。
 * 所以按钮文案写「清理应用内存」而不是「清理内存」。
 */
internal suspend fun cleanAppMemory(context: Context): MemoryCleanResult = withContext(Dispatchers.IO) {
    val runtime = Runtime.getRuntime()
    // GC 前的堆占用只作比较基准；两次 gc() 之间必须留出时间让引用真正释放。
    runtime.gc()
    Thread.sleep(60)
    val before = runtime.totalMemory() - runtime.freeMemory()
    val cacheFreed = runCatching { deleteChildren(context.cacheDir) }.getOrDefault(0L)
    runtime.gc()
    Thread.sleep(140)
    val after = runtime.totalMemory() - runtime.freeMemory()
    MemoryCleanResult(
        cacheFreedBytes = cacheFreed,
        javaHeapFreedBytes = (before - after).coerceAtLeast(0L),
    )
}

/** 递归删除目录内容但保留目录本身；删不掉的项（被占用）跳过，返回实际删除的字节数。 */
private fun deleteChildren(dir: File): Long {
    val children = dir.listFiles() ?: return 0L
    var freed = 0L
    for (child in children) {
        // 保留壁纸/生成图等非缓存资产不在 cacheDir 内，这里整目录清是安全的。
        freed += if (child.isDirectory) {
            val inner = deleteChildren(child)
            if (child.list()?.isEmpty() == true) child.delete()
            inner
        } else {
            val size = child.length()
            if (child.delete()) size else 0L
        }
    }
    return freed
}
