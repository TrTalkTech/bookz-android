package app.books

import android.app.Application
import android.os.Build
import android.webkit.WebView
import app.books.asr.BookmarkAsrInbox
import app.books.data.BooksDatabase
import app.books.data.LibraryRepository
import app.books.sync.AppSettings
import app.books.sync.HighlightsSync

class BooksApp : Application() {
    lateinit var settings: AppSettings
        private set
    lateinit var repository: LibraryRepository
        private set
    lateinit var sync: HighlightsSync
        private set

    val isMainProcess: Boolean
        get() = currentProcessName() == packageName

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = AppSettings(this)
        // Isolated :asr process must not open Room / WebView; Whisper needs the RAM.
        if (!isMainProcess) return
        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
        repository = LibraryRepository(this)
        sync = HighlightsSync(BooksDatabase.get(this), settings)
        BookmarkAsrInbox.start(this)
    }

    private fun currentProcessName(): String {
        if (Build.VERSION.SDK_INT >= 28) return Application.getProcessName()
        return try {
            val pid = android.os.Process.myPid()
            val am = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
            am.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName ?: packageName
        } catch (_: Throwable) {
            packageName
        }
    }

    companion object {
        lateinit var instance: BooksApp
            private set
    }
}
