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

    /** Sur combien de jours je cherche les mails d'une tâche. Une valeur absente ou inconnue donne 90 jours. */
    var periode: Int
        get() = fichier.getInt("periode", PERIODE).takeIf { it in PERIODES } ?: PERIODE
        set(valeur) = fichier.edit().putInt("periode", valeur).apply()

    /** Avant Android 13 seulement (voir Langue) : « », « fr » ou « en ». */
    var langue: String
        get() = fichier.getString("langue", null).orEmpty()
        set(valeur) { fichier.edit().putString("langue", valeur).commit() }

    companion object {
        const val PERIODE = 90
        /** Les périodes proposées, en jours. */
        val PERIODES = listOf(30, 90, 180, 365)
    }
}
