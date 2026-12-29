package com.danbooru.grabber.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicLong

enum class TaskState { QUEUED, DOWNLOADING, DONE, SKIPPED, FAILED, CANCELLED }

data class DownloadTaskStatus(
    val postId: Long,
    val fileName: String,
    val status: TaskState = TaskState.QUEUED,
    val bytesWritten: Long = 0,
    val totalBytes: Long = 0,
    val error: String = ""
)

data class BatchProgress(
    val active: Boolean = false,
    val targetLabel: String = "Pictures/DanbooruGrabber",
    val total: Int = 0,
    val done: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val cancelled: Int = 0,
    val bytesDone: Long = 0,
    val speedBps: Long = 0,
    val tasks: List<DownloadTaskStatus> = emptyList()
)

class DownloadManager(
    private val context: Context,
    private val configStore: ConfigStore,
    private val httpFactory: HttpClientFactory
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _progress = MutableStateFlow(BatchProgress())
    val progress: StateFlow<BatchProgress> = _progress.asStateFlow()

    private val lock = Any()
    private var batchJob: Job? = null
    private var lastPostsById: Map<Long, PostItem> = emptyMap()
    private var lastSearchQuery: String = ""
    private val bytesDoneAtomic = AtomicLong(0)
    private var startedAtMs: Long = 0

    fun resolveDisplayPath(cfg: AppConfig, searchQuery: String): String {
        val base = if (cfg.customTreeUri.isNotEmpty()) {
            cfg.customTreeLabel.ifBlank { "自定义目录" }
        } else {
            "相册/Pictures/DanbooruGrabber"
        }
        if (!cfg.subfolderByTag) return base
        val sub = TagFilter.sanitizePathSegment(searchQuery, 60)
        return if (sub.isNotEmpty()) "$base/$sub" else base
    }

    fun start(posts: List<PostItem>, searchQuery: String): Result<Int> {
        val uniquePosts = posts.distinctBy { it.id }
        if (uniquePosts.isEmpty()) return Result.failure(IllegalArgumentException("未勾选任何图片"))

        synchronized(lock) {
            if (_progress.value.active) {
                return Result.failure(IllegalStateException("当前有下载任务正在进行，请等待完成或先取消"))
            }
            val cfg = configStore.get()
            val targetLabel = resolveDisplayPath(cfg, searchQuery)
            val subfolder = if (cfg.subfolderByTag) TagFilter.sanitizePathSegment(searchQuery, 60) else ""

            lastPostsById = uniquePosts.associateBy { it.id }
            lastSearchQuery = searchQuery
            bytesDoneAtomic.set(0)
            startedAtMs = System.currentTimeMillis()

            val initialTasks = uniquePosts.map { p ->
                val url = selectUrl(p, cfg.downloadQuality)
                val fileName = TagFilter.buildFileName(p, cfg.namingMode, url)
                DownloadTaskStatus(postId = p.id, fileName = fileName, totalBytes = p.fileSize)
            }

            _progress.value = BatchProgress(
                active = true,
                targetLabel = targetLabel,
                total = initialTasks.size,
                tasks = initialTasks
            )

            val httpClient = httpFactory.buildDownloadClient(cfg)
            val sem = Semaphore(cfg.concurrency.coerceIn(1, 6))

            batchJob = scope.launch {
                val jobs = uniquePosts.mapIndexed { idx, post ->
                    launch {
                        sem.withPermit {
                            processOne(httpClient, cfg, idx, post, initialTasks[idx].fileName, subfolder)
                        }
                    }
                }
                jobs.forEach { it.join() }
                finalizeBatch()
            }
            return Result.success(initialTasks.size)
        }
    }

    fun retryFailed(): Result<Int> {
        val snap = _progress.value
        if (snap.active) return Result.failure(IllegalStateException("当前有任务正在下载中"))
        val retryPosts = snap.tasks
            .filter { it.status == TaskState.FAILED || it.status == TaskState.CANCELLED }
            .mapNotNull { lastPostsById[it.postId] }
        if (retryPosts.isEmpty()) return Result.failure(IllegalStateException("没有需要重试的失败项"))
        return start(retryPosts, lastSearchQuery)
    }

    fun cancel() {
        batchJob?.cancel()
        synchronized(lock) {
            val cur = _progress.value
            val updated = cur.tasks.map { t ->
                if (t.status == TaskState.QUEUED || t.status == TaskState.DOWNLOADING) {
                    t.copy(status = TaskState.CANCELLED)
                } else t
            }
            _progress.value = rebuildSummary(cur.copy(active = false, tasks = updated))
        }
    }

    private suspend fun processOne(
        http: OkHttpClient,
        cfg: AppConfig,
        idx: Int,
        post: PostItem,
        fileName: String,
        subfolder: String
    ) {
        val url = selectUrl(post, cfg.downloadQuality)
        val mime = guessMimeType(fileName)

        if (cfg.skipExisting && checkAlreadyExists(cfg, fileName, subfolder, mime)) {
            updateTask(idx) { it.copy(status = TaskState.SKIPPED, bytesWritten = it.totalBytes) }
            return
        }

        updateTask(idx) { it.copy(status = TaskState.DOWNLOADING, error = "", bytesWritten = 0) }

        var lastError = ""
        for (attempt in 0 until 3) {
            if (attempt > 0) delay(attempt * 1500L)
            try {
                val written = downloadAndSave(http, cfg, idx, url, fileName, subfolder, mime)
                updateTask(idx) {
                    it.copy(
                        status = TaskState.DONE,
                        bytesWritten = written,
                        totalBytes = if (it.totalBytes > 0) it.totalBytes else written
                    )
                }
                return
            } catch (e: CancellationException) {
                updateTask(idx) { it.copy(status = TaskState.CANCELLED, error = "") }
                throw e
            } catch (e: RetryableHttpException) {
                lastError = e.message ?: "服务器响应异常"
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
                if (e !is IOException) break
            }
        }
        updateTask(idx) { it.copy(status = TaskState.FAILED, error = lastError) }
    }

    private class RetryableHttpException(msg: String) : IOException(msg)

    private fun downloadAndSave(
        http: OkHttpClient,
        cfg: AppConfig,
        idx: Int,
        url: String,
        fileName: String,
        subfolder: String,
        mime: String
    ): Long {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DanbooruClient.USER_AGENT)
            .header("Referer", BooruSources.refererForMediaUrl(url, cfg.baseUrl))
            .build()

        http.newCall(req).execute().use { resp ->
            if (resp.code == 429 || resp.code >= 500) {
                throw RetryableHttpException("服务器响应 ${resp.code}")
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("下载失败 (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw IOException("响应体为空")
            val contentLen = body.contentLength()
            if (contentLen > 0) {
                updateTask(idx) { it.copy(totalBytes = contentLen) }
            }

            return if (cfg.customTreeUri.isNotEmpty()) {
                saveToCustomSafTree(Uri.parse(cfg.customTreeUri), subfolder, fileName, mime, body.byteStream(), idx)
            } else {
                saveToSystemPictures(subfolder, fileName, mime, body.byteStream(), idx)
            }
        }
    }

    private fun checkAlreadyExists(cfg: AppConfig, fileName: String, subfolder: String, mime: String): Boolean {
        return try {
            if (cfg.customTreeUri.isNotEmpty()) {
                val root = DocumentFile.fromTreeUri(context, Uri.parse(cfg.customTreeUri)) ?: return false
                val dir = if (subfolder.isNotEmpty()) root.findFile(subfolder) ?: return false else root
                val existing = dir.findFile(fileName)
                existing != null && existing.isFile && existing.length() > 0
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val relPath = buildPicturesRelPath(subfolder)
                val collection = mediaCollectionUri(mime)
                val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.SIZE)
                val selection = "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?"
                context.contentResolver.query(collection, projection, selection, arrayOf(fileName, relPath), null)?.use { c ->
                    c.moveToFirst() && c.getLong(1) > 0
                } ?: false
            } else {
                @Suppress("DEPRECATION")
                val base = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "DanbooruGrabber")
                val dir = if (subfolder.isNotEmpty()) File(base, subfolder) else base
                val target = File(dir, fileName)
                target.exists() && target.length() > 0
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun saveToSystemPictures(
        subfolder: String,
        fileName: String,
        mime: String,
        input: InputStream,
        idx: Int
    ): Long {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relPath = buildPicturesRelPath(subfolder)
            val collection = mediaCollectionUri(mime)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(collection, values)
                ?: throw IOException("无法写入系统相册目录")
            try {
                val written = resolver.openOutputStream(itemUri)?.use { out ->
                    copyWithProgress(input, out, idx)
                } ?: throw IOException("打开输出流失败")
                val doneValues = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(itemUri, doneValues, null, null)
                return written
            } catch (e: Exception) {
                resolver.delete(itemUri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val base = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "DanbooruGrabber")
            val dir = if (subfolder.isNotEmpty()) File(base, subfolder) else base
            if (!dir.exists()) dir.mkdirs()
            val dest = File(dir, fileName)
            val part = File(dir, "$fileName.part")
            try {
                val written = FileOutputStream(part).use { out -> copyWithProgress(input, out, idx) }
                if (dest.exists()) dest.delete()
                if (!part.renameTo(dest)) throw IOException("重命名文件失败")
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mime), null)
                return written
            } catch (e: Exception) {
                part.delete()
                throw e
            }
        }
    }

    private fun saveToCustomSafTree(
        treeUri: Uri,
        subfolder: String,
        fileName: String,
        mime: String,
        input: InputStream,
        idx: Int
    ): Long {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IOException("无法访问自定义保存目录，请重新授权")
        val targetDir = if (subfolder.isNotEmpty()) {
            root.findFile(subfolder)?.takeIf { it.isDirectory }
                ?: root.createDirectory(subfolder)
                ?: throw IOException("创建子文件夹失败: $subfolder")
        } else {
            root
        }
        targetDir.findFile(fileName)?.delete()
        val created = targetDir.createFile(mime, fileName)
            ?: throw IOException("在自定义目录创建文件失败")
        try {
            return context.contentResolver.openOutputStream(created.uri)?.use { out ->
                copyWithProgress(input, out, idx)
            } ?: throw IOException("打开自定义目录输出流失败")
        } catch (e: Exception) {
            created.delete()
            throw e
        }
    }

    private fun copyWithProgress(input: InputStream, output: OutputStream, idx: Int): Long {
        val buf = ByteArray(32 * 1024)
        var written = 0L
        var lastTick = System.currentTimeMillis()
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            output.write(buf, 0, n)
            written += n
            bytesDoneAtomic.addAndGet(n.toLong())
            val now = System.currentTimeMillis()
            if (now - lastTick > 150) {
                val wSnap = written
                updateTask(idx) { it.copy(bytesWritten = wSnap) }
                lastTick = now
            }
        }
        output.flush()
        return written
    }

    private fun buildPicturesRelPath(subfolder: String): String {
        val root = "${Environment.DIRECTORY_PICTURES}/DanbooruGrabber"
        return if (subfolder.isNotEmpty()) "$root/$subfolder/" else "$root/"
    }

    private fun mediaCollectionUri(mime: String): Uri = when {
        mime.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        mime.startsWith("image/") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
        else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }

    private fun selectUrl(post: PostItem, quality: String): String {
        if (quality == "sample" && post.sampleUrl.isNotEmpty()) return post.sampleUrl
        return post.originalUrl.ifEmpty { post.sampleUrl }
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "zip" -> "application/zip"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
    }

    private fun updateTask(idx: Int, transform: (DownloadTaskStatus) -> DownloadTaskStatus) {
        synchronized(lock) {
            val cur = _progress.value
            if (idx !in cur.tasks.indices) return
            val list = cur.tasks.toMutableList()
            list[idx] = transform(list[idx])
            _progress.value = rebuildSummary(cur.copy(tasks = list))
        }
    }

    private fun finalizeBatch() {
        synchronized(lock) {
            val cur = _progress.value
            _progress.value = rebuildSummary(cur.copy(active = false))
        }
    }

    private fun rebuildSummary(base: BatchProgress): BatchProgress {
        var done = 0; var skipped = 0; var failed = 0; var cancelled = 0
        for (t in base.tasks) {
            when (t.status) {
                TaskState.DONE -> done++
                TaskState.SKIPPED -> skipped++
                TaskState.FAILED -> failed++
                TaskState.CANCELLED -> cancelled++
                else -> {}
            }
        }
        val bytesDone = bytesDoneAtomic.get()
        val elapsedSec = (System.currentTimeMillis() - startedAtMs) / 1000.0
        val speed = if (base.active && elapsedSec > 0.25) (bytesDone / elapsedSec).toLong() else 0L
        return base.copy(
            done = done,
            skipped = skipped,
            failed = failed,
            cancelled = cancelled,
            bytesDone = bytesDone,
            speedBps = speed
        )
    }
}
