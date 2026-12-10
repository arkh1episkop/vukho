package app.vukho

import android.app.Application
import app.vukho.audio.MusicVolumeGuard
import app.vukho.diag.CrashLog
import app.vukho.settings.SettingsRepository

class VukhoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        SettingsRepository.init(this)
        MusicVolumeGuard.restoreIfIdle(this)
    }
}
