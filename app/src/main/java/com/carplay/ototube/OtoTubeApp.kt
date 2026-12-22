package com.carplay.ototube

import android.app.Application
import com.carplay.ototube.data.OkHttpDownloader
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.Localization

class OtoTubeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NewPipe.init(OkHttpDownloader(), Localization("vi", "VN"))
    }
}
