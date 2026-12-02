package sy.medpro.watani

import android.app.Application
import android.os.StrictMode

/**
 * 1.2.70 M10 — the app's Application class, created for ONE job:
 * StrictMode in DEBUG builds only.
 *
 * The hardening audit found zero StrictMode in the project, which
 * is why main-thread disk/network work (the M2/M3 findings) could
 * only ever surface as a user complaint. In DEBUG this installs a
 * Log-only policy — detect disk reads/writes and network on the
 * main thread, log violations, NEVER crash (penaltyLog only) — so
 * regressions show up in logcat during development and CI.
 *
 * Release builds install NOTHING: the whole body is gated on
 * BuildConfig.DEBUG, there is no policy, no penalty and no
 * behaviour change for students.
 */
class WataniApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .detectNetwork()
                    .penaltyLog()
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .penaltyLog()
                    .build()
            )
        }
    }
}
