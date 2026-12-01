package fr.netstat.locationindicatorwhitelist

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import android.widget.Toast
import de.robv.android.xposed.XSharedPreferences

class Preferences {
    companion object {
        private val TAG = Preferences::class.qualifiedName
        private const val PREF_KEY_WHITELIST = "whitelist"

        private const val WHITELIST_DELIMITER = ";"

        // This is only allowed because LSPosed patches SharedPreferences for modules when running inside the application context.
        @SuppressLint("WorldReadableFiles")
        // Hook side (SystemUI): create the XSharedPreferences once and only
        //  re-read the file when it actually changed. Creating a new instance
        //  per call does a binder call to lspd, parses the module APK
        //  manifest, spawns a loader thread and parses the XML every time.
        private val xPrefs: XSharedPreferences by lazy {
            XSharedPreferences(BuildConfig.APPLICATION_ID, PREF_KEY_WHITELIST)
        }

        @Volatile
        private var cachedWhitelist: Set<String>? = null

        private fun getXposedWhitelist(): Set<String> {
            synchronized(xPrefs) {
                val cached = cachedWhitelist
                if (cached != null && !xPrefs.hasFileChanged()) return cached
                if (cached != null) xPrefs.reload()
                return parseWhitelist(xPrefs.getString(PREF_KEY_WHITELIST, null))
                    .also { cachedWhitelist = it }
            }
        }

        private fun parseWhitelist(whitelistStr: String?): MutableSet<String> {
            whitelistStr ?: return mutableSetOf()
            return whitelistStr.split(WHITELIST_DELIMITER).filterNot { it.isEmpty() }.toMutableSet()
        }

        private fun getPref(context: Context): SharedPreferences {

            try {
                @Suppress("DEPRECATION")
                return context.getSharedPreferences(PREF_KEY_WHITELIST, Context.MODE_WORLD_READABLE)
            } catch (exc: SecurityException) {
                // FIXME should handle errors gracefully here, not with a toast and crash.
                Toast.makeText(context, "Error: please make sure the LSPosed module is installed.", Toast.LENGTH_LONG).show()
                throw exc
            }
        }

        /** Whitelist as seen from the hook (no context, read via XSharedPreferences). */
        fun getWhitelist(): Set<String> = getXposedWhitelist()

        fun getWhitelist(context: Context): MutableSet<String> =
            parseWhitelist(getPref(context).getString(PREF_KEY_WHITELIST, null))

        @Synchronized
        fun addToWhitelist(context: Context, packageName: String) {
            Log.d(TAG, "adding $packageName to whitelist.")

            val whitelist = getWhitelist(context)
            whitelist.add(packageName)

            val prefsEditor = getPref(context).edit()
            prefsEditor.putString(PREF_KEY_WHITELIST, whitelist.joinToString(WHITELIST_DELIMITER))
            prefsEditor.apply()
        }

        @Synchronized
        fun removeFromWhitelist(context: Context, packageName: String) {
            Log.d(TAG, "removing $packageName to whitelist.")

            val whitelist = getWhitelist(context)
            whitelist.remove(packageName)

            val prefsEditor = getPref(context).edit()
            prefsEditor.putString(PREF_KEY_WHITELIST, whitelist.joinToString(WHITELIST_DELIMITER))
            prefsEditor.apply()
        }
    }
}
