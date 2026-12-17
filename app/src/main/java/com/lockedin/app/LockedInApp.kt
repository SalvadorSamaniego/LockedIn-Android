package com.lockedin.app

import android.app.Application
import com.lockedin.app.auth.Session
import com.lockedin.app.db.Db
import com.lockedin.app.reminders.MorningQuote

/** Arranque: abre los datos, escucha la sesión y programa la frase de la mañana (como main.go en Avante). */
class LockedInApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Db.connect(this)) Session.start()
        MorningQuote.sync(this)
        com.lockedin.app.reminders.FocusTimer.load(this)
    }
}
