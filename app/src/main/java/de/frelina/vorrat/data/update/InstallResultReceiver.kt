package de.frelina.vorrat.data.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Rückmeldung der PackageInstaller-Session. Braucht die Installation eine Bestätigung, reicht der Receiver den
 * Systemdialog an [UpdateManager] weiter; gestartet wird er von der sichtbaren App (UpdateDialog), weil Android
 * Aktivitätsstarts aus einem Receiver im Hintergrund still blockieren kann.
 */
class InstallResultReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun updateManager(): UpdateManager
    }

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val confirm = if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            null
        }
        EntryPointAccessors.fromApplication(context, Deps::class.java)
            .updateManager()
            .onInstallResult(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE), confirm)
    }
}
