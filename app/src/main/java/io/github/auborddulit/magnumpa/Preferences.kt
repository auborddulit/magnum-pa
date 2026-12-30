package io.github.auborddulit.magnumpa

import android.content.Context
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.ModeTheme

/** Les modèles de Claude proposés. Le premier est celui du cahier des charges. */
enum class Modele(val id: String) {
    SONNET("claude-sonnet-5-6"), HAIKU("claude-haiku-5-5"), OPUS("claude-opus-5-6");

    companion object {
        fun depuisId(id: String?): Modele = entries.firstOrNull { it.id == id } ?: SONNET
    }
}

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

    /**
     * Le mode test (règle 5) : l'app montre ce qu'elle écrirait, sans toucher aux notes. Il est en
     * place au départ, et seul l'utilisateur le quitte, dans les réglages.
     */
    var modeTest: Boolean
        get() = fichier.getBoolean("mode-test", true)
        set(valeur) { fichier.edit().putBoolean("mode-test", valeur).commit() }

    var modele: Modele
        get() = Modele.depuisId(fichier.getString("modele", null))
        set(valeur) = fichier.edit().putString("modele", valeur.id).apply()

    /** Combien d'appels à l'IA par jour, au plus : de quoi borner la dépense. */
    var appelsParJour: Int
        get() = fichier.getInt("appels-par-jour", APPELS).takeIf { it in APPELS_CHOIX } ?: APPELS
        set(valeur) = fichier.edit().putInt("appels-par-jour", valeur).apply()

    /** Combien de pages de PDF et de photos partent pour une tâche à chaque point, au plus. */
    var pagesParTache: Int
        get() = fichier.getInt("pages-par-tache", PAGES).takeIf { it in PAGES_CHOIX } ?: PAGES
        set(valeur) = fichier.edit().putInt("pages-par-tache", valeur).apply()

    /** Vrai une fois que le premier « Faire le point » a dit combien de tâches partent, et que l'utilisateur a dit oui. */
    var annonceFaite: Boolean
        get() = fichier.getBoolean("annonce-faite", false)
        set(valeur) { fichier.edit().putBoolean("annonce-faite", valeur).commit() }

    /** Le nombre d'appels à l'IA déjà faits le [jour] donné (« 2027-01-04 »). */
    fun appels(jour: String): Int = fichier.getString("appels", null)?.split('|')?.takeIf { it.size == 2 && it[0] == jour }?.get(1)?.toIntOrNull() ?: 0

    /** Compte un appel de plus pour le [jour]. Faux, et rien n'est compté, si la limite du jour est atteinte. */
    fun compterUnAppel(jour: String): Boolean = synchronized(VERROU) {
        val faits = appels(jour)
        if (faits >= appelsParJour) return false
        fichier.edit().putString("appels", "$jour|${faits + 1}").commit()
    }

    /** Avant Android 13 seulement (voir Langue) : « », « fr » ou « en ». */
    var langue: String
        get() = fichier.getString("langue", null).orEmpty()
        set(valeur) { fichier.edit().putString("langue", valeur).commit() }

    companion object {
        const val PERIODE = 90
        /** Les périodes proposées, en jours. */
        val PERIODES = listOf(30, 90, 180, 365)
        const val APPELS = 30
        val APPELS_CHOIX = listOf(10, 30, 60)
        const val PAGES = 60
        val PAGES_CHOIX = listOf(20, 60, 120)
        private val VERROU = Any()
    }
}
