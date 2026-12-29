package com.example.textanimation

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.datastore.preferences.preferencesDataStore
import com.example.textanimation.ads.AdManager
import com.example.textanimation.ads.AdMobInterstitial
import com.example.textanimation.ai.HttpAiClient
import com.example.textanimation.analysis.SuggestionService
import com.example.textanimation.editor.BackgroundImages
import com.example.textanimation.editor.Library
import com.example.textanimation.export.ClipExporter
import com.example.textanimation.export.FolderSaver
import com.example.textanimation.export.GifWriter
import com.example.textanimation.export.Mp4Writer
import com.example.textanimation.settings.ExportFormat
import com.example.textanimation.settings.KeystoreKeyVault
import com.example.textanimation.settings.SettingsRepository
import okhttp3.OkHttpClient
import java.io.File
import java.lang.ref.WeakReference

private val Context.settingsStore by preferencesDataStore("settings") // Excluded from backup.
private val Context.libraryStore by preferencesDataStore("library")

/** Builds the app's long-lived objects once. */
class TextAnimationApp : Application() {

    var activity = WeakReference<Activity>(null)

    val settings by lazy { SettingsRepository(settingsStore, KeystoreKeyVault(settingsStore)) }
    val library by lazy { Library(libraryStore) }
    val backgrounds by lazy {
        BackgroundImages(File(filesDir, "backgrounds")) { contentResolver.openInputStream(it) }
    }
    val ai by lazy { HttpAiClient(OkHttpClient(), BuildConfig.DEBUG) }
    val suggestions by lazy { SuggestionService(ai) }
    val saver by lazy { FolderSaver(this) }

    val exporter by lazy {
        ClipExporter(File(cacheDir, "clips")) { format, spec, size, file ->
            if (format == ExportFormat.GIF) GifWriter(spec, size, file) else Mp4Writer(spec, size, file)
        }
    }

    val adManager by lazy { AdManager(AdMobInterstitial { activity.get() }, { !hasNetwork() }) }

    fun hasNetwork(): Boolean {
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
