package moe.n4tsu.dextop

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * ADB/automation hook for the headless desktop.
 *
 * The session renders into a public virtual display and is never drawn on the
 * phone, so it can be captured from another device with
 * `scrcpy --display-id=<id>`. The display id is logged under the [TAG] logcat
 * tag.
 *
 * Start a new display:
 * ```
 * adb shell am broadcast -n moe.n4tsu.dextop/.HeadlessSessionReceiver \
 *   -a moe.n4tsu.dextop.action.START_HEADLESS \
 *   --ei width 1920 --ei height 1080 --ei density 240
 * ```
 *
 * Attach the desktop to an existing display instead:
 * ```
 * adb shell am broadcast -n moe.n4tsu.dextop/.HeadlessSessionReceiver \
 *   -a moe.n4tsu.dextop.action.START_HEADLESS --ei displayId 12
 * ```
 *
 * Stop the running session:
 * ```
 * adb shell am broadcast -n moe.n4tsu.dextop/.HeadlessSessionReceiver \
 *   -a moe.n4tsu.dextop.action.STOP_HEADLESS
 * ```
 *
 * A running session is stopped first, so a start broadcast always replaces the
 * current desktop. Only GitHub-distribution builds expose this hook.
 */
class HeadlessSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (BuildConfig.DISTRIBUTION_CHANNEL != "github") {
            Log.w(TAG, "headless broadcasts are disabled on ${BuildConfig.DISTRIBUTION_CHANNEL}")
            return
        }
        when (intent.action) {
            ACTION_START -> start(context.applicationContext, intent)
            ACTION_STOP -> {
                Log.i(TAG, "stopping the running Dextop session")
                MirrorService.stopActive()
            }
            else -> Log.w(TAG, "unknown action ${intent.action}")
        }
    }

    private fun start(context: Context, intent: Intent) {
        val width = intent.getIntExtra(EXTRA_WIDTH, 1920).coerceIn(480, 7680)
        val height = intent.getIntExtra(EXTRA_HEIGHT, 1080).coerceIn(480, 7680)
        val density = intent.getIntExtra(EXTRA_DENSITY, 240).coerceIn(80, 640)
        val secure = intent.getBooleanExtra(EXTRA_SECURE, false)
        val decorations = intent.getBooleanExtra(EXTRA_DECORATIONS, false)
        val displayId = intent.getIntExtra(EXTRA_DISPLAY_ID, -1)
        startWhenIdle(context, displayId, width, height, density, secure, decorations)
    }

    /**
     * The accessibility service refuses to start while it is still tearing the
     * previous session down, so stop the running desktop and wait for the
     * cleanup to finish before asking for the new one.
     */
    private fun startWhenIdle(
        context: Context,
        displayId: Int,
        width: Int,
        height: Int,
        density: Int,
        secure: Boolean,
        decorations: Boolean,
        attempt: Int = 0,
    ) {
        if (MirrorService.isSessionBusy()) {
            if (attempt == 0) MirrorService.stopActive()
            if (attempt < MAX_WAIT_ATTEMPTS) {
                Handler(Looper.getMainLooper()).postDelayed({
                    startWhenIdle(
                        context, displayId, width, height, density, secure, decorations, attempt + 1
                    )
                }, WAIT_INTERVAL_MS)
            } else {
                Log.e(TAG, "previous session did not stop; headless start abandoned")
            }
            return
        }
        Log.i(TAG, "start requested display=$displayId ${width}x$height/$density")
        MirrorService.startHeadless(
            context = context,
            width = width,
            height = height,
            density = density,
            secure = secure,
            decorations = decorations,
            existingDisplayId = displayId,
        ) { result ->
            result.onSuccess { session ->
                Log.i(
                    TAG,
                    "desktop ready display=${session["displayId"]} " +
                        "${session["width"]}x${session["height"]}/${session["density"]}"
                )
            }.onFailure { error ->
                Log.e(TAG, "headless start failed: ${error.message}", error)
            }
        }
    }

    companion object {
        private const val TAG = "DextopHeadless"
        private const val WAIT_INTERVAL_MS = 150L
        private const val MAX_WAIT_ATTEMPTS = 200
        const val ACTION_START = "moe.n4tsu.dextop.action.START_HEADLESS"
        const val ACTION_STOP = "moe.n4tsu.dextop.action.STOP_HEADLESS"
        const val EXTRA_WIDTH = "width"
        const val EXTRA_HEIGHT = "height"
        const val EXTRA_DENSITY = "density"
        const val EXTRA_SECURE = "secure"
        const val EXTRA_DECORATIONS = "decorations"
        const val EXTRA_DISPLAY_ID = "displayId"
    }
}
