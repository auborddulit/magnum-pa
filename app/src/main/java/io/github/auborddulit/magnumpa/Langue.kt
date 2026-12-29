package io.github.auborddulit.magnumpa

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * La langue de l'app : « » (celle du téléphone), « fr » ou « en ».
 * Android 13 et plus la garde lui-même, et la montre aussi dans ses propres réglages.
 * Avant, l'app la garde dans ses préférences et l'applique à chaque ouverture.
 */
object Langue {
    val CHOIX = listOf("", "fr", "en")

    fun actuelle(contexte: Context): String {
        val code = if (Build.VERSION.SDK_INT >= 33) {
            contexte.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags().substringBefore(',').substringBefore('-')
        } else {
            Preferences(contexte).langue
        }
        return code.takeIf { it in CHOIX } ?: ""
    }

    /** S'applique tout de suite : l'écran se redessine dans la langue choisie. */
    fun choisir(activite: Activity, code: String) {
        if (code == actuelle(activite)) return
        if (Build.VERSION.SDK_INT >= 33) {
            activite.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(code)
        } else {
            Preferences(activite).langue = code
            activite.recreate()
        }
    }

    /** Avant Android 13 : donne à l'écran la langue gardée dans les préférences. */
    fun habiller(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val code = Preferences(base).langue.takeIf { it.isNotEmpty() && it in CHOIX } ?: return base
        val reglage = Configuration(base.resources.configuration).apply { setLocales(LocaleList(Locale.forLanguageTag(code))) }
        return base.createConfigurationContext(reglage)
    }
}
