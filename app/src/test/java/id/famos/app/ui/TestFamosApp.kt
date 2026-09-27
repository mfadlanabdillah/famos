package id.famos.app.ui

import androidx.work.testing.WorkManagerTestInitHelper
import id.famos.app.FamosApp

class TestFamosApp : FamosApp() {
    override fun onCreate() {
        WorkManagerTestInitHelper.initializeTestWorkManager(this)
        super.onCreate()
    }
}
