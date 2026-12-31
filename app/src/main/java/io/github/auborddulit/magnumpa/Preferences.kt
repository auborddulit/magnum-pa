package io.github.auborddulit.magnumpa

import android.content.Context
import java.time.DayOfWeek
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.kit.LangueAppli
import io.github.auborddulit.kit.Langue
import android.os.Build

/** Les modèles de Claude proposés. Le premier est celui du cahier des charges. */
enum class Modele(val id: String) {
    SONNET("claude-sonnet-5-6"), HAIKU("claude-haiku-5-5"), OPUS("claude-opus-5-6");

    companion object {
        fun depuisId(id: String?): Modele = entries.firstOrNull { it.id == id } ?: SONNET
    }
}

/** Le rythme des passages faits sans que l'utilisateur ouvre l'app. */
enum class Rythme { SEMAINE, JOUR, MAIN }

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

    /** Quand je passe tout seul : chaque semaine, chaque jour, ou seulement quand l'utilisateur touche « Faire le point ». */
    var rythme: Rythme
        get() = Rythme.entries.firstOrNull { it.name == fichier.getString("rythme", null) } ?: Rythme.SEMAINE
        set(valeur) { fichier.edit().putString("rythme", valeur.name).commit() }

    /** Le jour du passage de la semaine. Lundi au départ. */
    var jour: DayOfWeek
        get() = fichier.getInt("jour", 1).takeIf { it in 1..7 }?.let(DayOfWeek::of) ?: DayOfWeek.MONDAY
        set(valeur) { fichier.edit().putInt("jour", valeur.value).commit() }

    /** Vers quelle heure je passe. Midi au départ ; l'heure reste approximative, c'est Android qui choisit le moment. */
    var heure: Int
        get() = fichier.getInt("heure", HEURE).takeIf { it in 0..23 } ?: HEURE
        set(valeur) { fichier.edit().putInt("heure", valeur).commit() }

    /** L'utilisateur veut une notification quand une décision l'attend après un passage. Non tant qu'il ne l'a pas dit. */
    var prevenir: Boolean
        get() = fichier.getBoolean("prevenir", false)
        set(valeur) { fichier.edit().putBoolean("prevenir", valeur).commit() }

    /** Vrai une fois que l'app a proposé de prévenir, après le premier point : elle ne le redemande pas. */
    var prevenirPropose: Boolean
        get() = fichier.getBoolean("prevenir-propose", false)
        set(valeur) { fichier.edit().putBoolean("prevenir-propose", valeur).commit() }

    /** Ce qui a bloqué l'assistant au dernier passage fait sans écran, pour que l'accueil le dise. Null si rien. */
    var blocage: String?
        get() = fichier.getString("blocage", null)
        set(valeur) { fichier.edit().apply { if (valeur == null) remove("blocage") else putString("blocage", valeur) }.commit() }

    /** Le nombre d'appels à l'IA déjà faits le [jour] donné (« 2027-01-04 »). */
    fun appels(jour: String): Int = fichier.getString("appels", null)?.split('|')?.takeIf { it.size == 2 && it[0] == jour }?.get(1)?.toIntOrNull() ?: 0

    /** Compte un appel de plus pour le [jour]. Faux, et rien n'est compté, si la limite du jour est atteinte. */
    fun compterUnAppel(jour: String): Boolean = synchronized(VERROU) {
        val faits = appels(jour)
        if (faits >= appelsParJour) return false
        fichier.edit().putString("appels", "$jour|${faits + 1}").commit()
    }

    /**
     * La recherche de contacts sur le Web. Coupée au départ ; elle ne s'allume qu'après que
     * l'utilisateur a lu ce qui sort du téléphone et dit « J'ai compris, continuer ».
     */
    var rechercheWeb: Boolean
        get() = fichier.getBoolean("recherche-web", false)
        set(valeur) { fichier.edit().putBoolean("recherche-web", valeur).commit() }

    /** Combien de recherches sur le Web par jour, au plus. */
    var recherchesParJour: Int
        get() = fichier.getInt("recherches-par-jour", RECHERCHES).takeIf { it in RECHERCHES_CHOIX } ?: RECHERCHES
        set(valeur) = fichier.edit().putInt("recherches-par-jour", valeur).apply()

    /** Combien de fois Claude peut interroger le moteur pour une seule recherche, au plus. */
    var requetesParRecherche: Int
        get() = fichier.getInt("requetes-par-recherche", REQUETES).takeIf { it in REQUETES_CHOIX } ?: REQUETES
        set(valeur) = fichier.edit().putInt("requetes-par-recherche", valeur).apply()

    /** Le nombre de recherches sur le Web déjà faites le [jour] donné. */
    fun recherches(jour: String): Int = fichier.getString("recherches", null)?.split('|')?.takeIf { it.size == 2 && it[0] == jour }?.get(1)?.toIntOrNull() ?: 0

    /** Compte une recherche de plus pour le [jour]. Faux, et rien n'est compté, si la limite du jour est atteinte. */
    fun compterUneRecherche(jour: String): Boolean = synchronized(VERROU) {
        val faites = recherches(jour)
        if (faites >= recherchesParJour) return false
        fichier.edit().putString("recherches", "$jour|${faites + 1}").commit()
    }

    /** Une recherche comptée n'a pas eu lieu (pas de réseau, clé refusée…) : elle est rendue. */
    fun rendreUneRecherche(jour: String): Unit = synchronized(VERROU) {
        val faites = recherches(jour)
        if (faites > 0) fichier.edit().putString("recherches", "$jour|${faites - 1}").commit()
    }

    /**
     * Avant Android 13, l'app gardait elle-même la langue choisie : elle est confiée au kit, une seule fois.
     * Depuis Android 13, c'est le téléphone qui la garde.
     */
    fun confierLaLangue(contexte: Context) {
        val ancienne = fichier.getString("langue", null) ?: return
        if (Build.VERSION.SDK_INT < 33) LangueAppli.garder(contexte, Langue.depuisCle(ancienne))
        fichier.edit().remove("langue").apply()
    }

    companion object {
        const val HEURE = 12
        /** Les heures proposées d'un geste ; les autres se choisissent avec « Autre… ». */
        val HEURES = listOf(7, 9, 12, 14, 18, 20)
        const val PERIODE = 90
        /** Les périodes proposées, en jours. */
        val PERIODES = listOf(30, 90, 180, 365)
        const val APPELS = 30
        const val RECHERCHES = 5
        val RECHERCHES_CHOIX = listOf(3, 5, 10)
        const val REQUETES = 5
        val REQUETES_CHOIX = listOf(2, 3, 5)
        val APPELS_CHOIX = listOf(10, 30, 60)
        const val PAGES = 60
        val PAGES_CHOIX = listOf(20, 60, 120)
        private val VERROU = Any()
    }
}
