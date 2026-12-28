package com.silvershadow.ezscreenshot

import android.app.Activity
import android.app.Application
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.util.Locale

/** Native per-app locales on Android 13+, with a persisted Android 12 context fallback. */
object AppLanguage {
    val languages = linkedMapOf("en" to "English", "he" to "עברית", "ru" to "Русский")
    fun selected(context: Context): String {
        if (Build.VERSION.SDK_INT >= 33) return context.getSystemService(LocaleManager::class.java)
            .applicationLocales[0]?.language?.let { if (it == "iw") "he" else it } ?: ""
        return context.getSharedPreferences("settings", 0).getString("app_language", "") ?: ""
    }
    fun wrap(context: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return context
        val code = selected(context)
        if (code !in languages) return context
        return context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(code)); setLayoutDirection(Locale.forLanguageTag(code))
        })
    }
    fun select(context: Context, code: String) {
        require(code.isEmpty() || code in languages)
        if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(code)
        } else {
            context.getSharedPreferences("settings", 0).edit().putString("app_language", code).apply()
            val locale = if(code.isEmpty()) android.content.res.Resources.getSystem().configuration.locales[0] else Locale.forLanguageTag(code)
            @Suppress("DEPRECATION")
            context.applicationContext.resources.updateConfiguration(Configuration(context.resources.configuration).apply {
                setLocale(locale);setLayoutDirection(locale)
            },context.resources.displayMetrics)
            (context as? Activity)?.recreate()
        }
    }
}

class EZApplication : Application() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))
}

abstract class LocalizedActivity : androidx.activity.ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))
}
abstract class LocalizedService : android.app.Service() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))
}
abstract class LocalizedTileService : android.service.quicksettings.TileService() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))
}

@Composable
internal fun LanguageSection() {
    val context = LocalContext.current
    val selected = AppLanguage.selected(context)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            SettingsHeading(stringResource(R.string.language_title))
            (linkedMapOf("" to stringResource(R.string.language_system)) + AppLanguage.languages).forEach { (code, label) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected == code, role = Role.RadioButton,
                    onClick = { AppLanguage.select(context, code) }), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected == code, onClick = null)
                    Text(label)
                }
            }
        }
    }
}
