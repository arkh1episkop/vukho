package app.vukho.tile

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.vukho.service.TranslateService
import app.vukho.session.SessionBus
import app.vukho.settings.SettingsRepository
import app.vukho.ui.ConsentActivity

class TranslateTileService : TileService() {
    override fun onStartListening() {
        val tile = qsTile ?: return
        val running = SessionBus.running.value
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "В ухо"
        tile.subtitle = if (running) SessionBus.status.value.detail else "Выключено"
        tile.updateTile()
    }

    override fun onClick() {
        if (isLocked) {
            unlockAndRun { handleClick() }
        } else {
            handleClick()
        }
    }

    private fun handleClick() {
        if (SessionBus.running.value) {
            startService(Intent(this, TranslateService::class.java).setAction(TranslateService.ACTION_STOP))
            return
        }
        val launch = Intent(this, ConsentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            collapse(launch)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launch)
        }
    }

    private fun collapse(launch: Intent) {
        val mutable = PendingIntent.getActivity(
            this,
            7,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        try {
            startActivityAndCollapse(mutable)
        } catch (_: IllegalArgumentException) {
            val immutable = PendingIntent.getActivity(
                this,
                8,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(immutable)
        }
    }
}

object TileRefresher {
    fun refresh(context: Context) {
        TileService.requestListeningState(
            context,
            ComponentName(context, TranslateTileService::class.java),
        )
    }
}
