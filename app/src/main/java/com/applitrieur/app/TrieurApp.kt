package com.applitrieur.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.applitrieur.app.data.AppDatabase
import com.applitrieur.app.data.DeviceMediaSource
import com.applitrieur.app.data.VaultRepository

class TrieurApp : Application(), ImageLoaderFactory {

    lateinit var repository: VaultRepository
        private set
    lateinit var deviceMedia: DeviceMediaSource
        private set

    override fun onCreate() {
        super.onCreate()
        repository = VaultRepository(this, AppDatabase.create(this))
        deviceMedia = DeviceMediaSource(this)
    }

    /** Coil sait aussi produire des vignettes de vidéos. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components { add(VideoFrameDecoder.Factory()) }
        .crossfade(true)
        .build()
}
