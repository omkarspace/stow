package com.cleansaver.app

import android.app.Application
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.cleansaver.app.di.AppContainer
import com.cleansaver.app.util.ExtractionLogger
import com.cleansaver.app.util.MediaStoreVideoThumbnailFetcher
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class CleanSaverApplication : Application(), Configuration.Provider, ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    companion object {
        val engineReady = CompletableDeferred<Boolean>()
        val isAria2cReady = AtomicBoolean(false)
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // Initialize universal client-side yt-dlp + FFmpeg + Aria2c engine in parallel.
        // Catch Throwable (including UnsatisfiedLinkError / NoClassDefFoundError) so init can never crash launch.
        container.applicationScope.launch(Dispatchers.IO) {
            val ytJob = async {
                try {
                    YoutubeDL.getInstance().init(this@CleanSaverApplication)
                    ExtractionLogger.log("YT-DLP", "YoutubeDL initialized")
                    true
                } catch (t: Throwable) {
                    ExtractionLogger.log("YT-DLP", "YoutubeDL init error: ${t.javaClass.simpleName}: ${t.message}")
                    false
                }
            }
            val ffmpegJob = async {
                try {
                    FFmpeg.getInstance().init(this@CleanSaverApplication)
                    ExtractionLogger.log("YT-DLP", "FFmpeg initialized")
                    true
                } catch (t: Throwable) {
                    ExtractionLogger.log("YT-DLP", "FFmpeg init error: ${t.javaClass.simpleName}: ${t.message}")
                    false
                }
            }
            val ariaJob = async {
                try {
                    Aria2c.getInstance().init(this@CleanSaverApplication)
                    isAria2cReady.set(true)
                    ExtractionLogger.log("YT-DLP", "Aria2c initialized")
                } catch (t: Throwable) {
                    ExtractionLogger.log("YT-DLP", "Aria2c init error: ${t.javaClass.simpleName}: ${t.message}")
                }
            }

            val results = awaitAll(ytJob, ffmpegJob)
            engineReady.complete(results[0])
            ariaJob.await()
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(container.workerFactory)
            .build()

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(MediaStoreVideoThumbnailFetcher.Factory(this@CleanSaverApplication))
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }
}
