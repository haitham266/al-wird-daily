package org.alwird.daily

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.alwird.daily.counter.Alerts
import org.alwird.daily.counter.Reminders
import org.alwird.daily.counter.SessionController
import org.alwird.daily.counter.SpeechModel
import org.alwird.daily.data.Content
import org.alwird.daily.recitation.Downloads
import org.alwird.daily.recitation.Recitation
import org.alwird.daily.data.Settings
import org.alwird.daily.data.SettingsStore
import org.alwird.daily.data.WirdDb
import org.alwird.daily.library.Shelf
import org.alwird.daily.recitation.Timings
import org.alwird.daily.library.Tafsir
import org.alwird.daily.speech.Speaker

class WirdApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val db by lazy { WirdDb.open(this) }
    val dao get() = db.dao()
    val store by lazy { SettingsStore(this) }
    val settings: StateFlow<Settings> by lazy { store.flow.stateIn(scope, SharingStarted.Eagerly, Settings()) }
    val content by lazy { Content(this) }
    val alerts by lazy { Alerts(this) }
    val model by lazy { SpeechModel(this) }
    val recitation by lazy { Recitation(this) }
    val downloads by lazy { Downloads(this) }
    val timings by lazy { Timings(this) }
    val shelf by lazy { Shelf(this) }
    val tafsir by lazy { Tafsir(this) }
    val speaker by lazy { Speaker(this) }
    val session by lazy { SessionController(this) }

    override fun onCreate() {
        super.onCreate()
        Alerts.createChannels(this)
        settings
        scope.launch { Reminders.scheduleAll(this@WirdApp) }
    }

    fun edit(change: (Settings) -> Settings) { scope.launch { store.update(change) } }
}

val Context.wird: WirdApp get() = applicationContext as WirdApp
