package io.github.auborddulit.magnumpa

import android.content.Context
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.ModeTheme

/**
 * Les choix d'apparence, enregistrés sur le téléphone. Une valeur absente ou inconnue donne « Système ».
 * Aucun secret ici : le mot de passe a son propre stockage chiffré (CoffreFort).
 */
class Preferences(contexte: Context) {
    private val fichier = contexte.getSharedPreferences("apparence", Context.MODE_PRIVATE)

    var theme: ModeTheme
        get() = ModeTheme.depuisCle(fichier.getString("theme", null))
        set(valeur) = fichier.edit().putString("theme", valeur.cle).apply()

    var accent: Accent
        get() = Accent.depuisCle(fichier.getString("accent", null))
        set(valeur) = fichier.edit().putString("accent", valeur.cle).apply()

    /** Avant Android 13 seulement (voir Langue) : « », « fr » ou « en ». */
    var langue: String
        get() = fichier.getString("langue", null).orEmpty()
        set(valeur) { fichier.edit().putString("langue", valeur).commit() }
}
