package id.famos.app

import android.app.Application
import id.famos.app.core.di.AppContainer

class FamosApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
