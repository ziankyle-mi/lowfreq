package dev.ziankyle.lowfreq

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import dev.ziankyle.lowfreq.core.data.db.LowfreqDatabase
import dev.ziankyle.lowfreq.core.data.lyrics.LrcLibClient
import dev.ziankyle.lowfreq.core.data.stream.HybridStreamResolver
import dev.ziankyle.lowfreq.core.data.stream.InnerTubeClient
import dev.ziankyle.lowfreq.core.data.stream.NewPipeFallback
import dev.ziankyle.lowfreq.core.data.stream.StreamResolver
import dev.ziankyle.lowfreq.core.playback.OfflineDownloadManager
import dev.ziankyle.lowfreq.core.playback.PlayerController
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class LowfreqApp : Application(), SingletonImageLoader.Factory {

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val database: LowfreqDatabase by lazy {
        LowfreqDatabase(this)
    }

    private val innerTubeClient: InnerTubeClient by lazy {
        InnerTubeClient(httpClient)
    }

    private val newPipeFallback: NewPipeFallback by lazy {
        NewPipeFallback(httpClient)
    }

    val streamResolver: StreamResolver by lazy {
        HybridStreamResolver(
            primary = innerTubeClient,
            fallback = newPipeFallback,
        )
    }

    val lrcLibClient: LrcLibClient by lazy {
        LrcLibClient(httpClient, database)
    }

    val downloadManager: OfflineDownloadManager by lazy {
        OfflineDownloadManager(
            context = this,
            httpClient = httpClient,
            streamResolver = streamResolver,
            lrcLibClient = lrcLibClient,
            database = database,
        )
    }

    val playerController: PlayerController by lazy {
        PlayerController(this, database)
    }

    override fun newImageLoader(context: android.content.Context): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { httpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "artwork_cache"))
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .build()
    }
}
