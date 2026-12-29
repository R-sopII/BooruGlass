package com.danbooru.grabber

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.danbooru.grabber.data.ConfigStore
import com.danbooru.grabber.data.DanbooruClient
import com.danbooru.grabber.data.DownloadManager
import com.danbooru.grabber.data.HttpClientFactory
import com.danbooru.grabber.data.TagDict
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class DanbooruApp : Application(), ImageLoaderFactory {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var configStore: ConfigStore
        private set
    lateinit var httpFactory: HttpClientFactory
        private set
    lateinit var tagDict: TagDict
        private set
    lateinit var danbooruClient: DanbooruClient
        private set
    lateinit var downloadManager: DownloadManager
        private set

    override fun onCreate() {
        super.onCreate()
        configStore = ConfigStore(this)
        httpFactory = HttpClientFactory(configStore)
        tagDict = TagDict().also { it.warmup(this, appScope) }
        danbooruClient = DanbooruClient(configStore, httpFactory, tagDict)
        downloadManager = DownloadManager(this, configStore, httpFactory)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { httpFactory.client() }
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(120L * 1024 * 1024)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
