package io.github.auborddulit.magnumpa.passage

import io.github.auborddulit.magnumpa.Preferences
import io.github.auborddulit.magnumpa.ia.Assistant
import io.github.auborddulit.magnumpa.ia.Issue
import io.github.auborddulit.magnumpa.ia.PanneIa
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.taches.Bilan
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.taches.Pannes
import io.github.auborddulit.magnumpa.taches.Suivi
import io.github.auborddulit.magnumpa.taches.Suivis
import io.github.auborddulit.magnumpa.taches.Tournee
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow

/** Un seul passage à la fois, que l'app soit ouverte ou non. */
class Verrou {
    private val pris = AtomicBoolean(false)

    /** Le nombre de passages faits sans écran : une app ouverte s'en sert pour se remettre à jour. */
    val faits = MutableStateFlow(0)

    /** Faux si un passage est déjà en cours : il ne faut alors rien lancer. */
    fun prendre(): Boolean = pris.compareAndSet(false, true)

    fun rendre() { pris.set(false) }

    companion object {
        /** Celui de l'app sur le téléphone. */
        val commun = Verrou()
    }
}

/** Comment un passage sans écran a fini. */
sealed interface Fin {
    /** Tout a été regardé. [questions] et [brouillons] : ce qui attend l'utilisateur, toutes tâches confondues. */
    data class Fait(val questions: Int, val brouillons: Int) : Fin
    /** Une panne qui passera toute seule (réseau, serveur muet) : à retenter plus tard. */
    data object PlusTard : Fin
    /** L'utilisateur doit faire quelque chose (clé refusée, mot de passe changé…) : l'accueil lui dira quoi. */
    data object Bloque : Fin
    /** Pas de Nextcloud ou pas de liste : rien à faire. */
    data object PasPret : Fin
}

/**
 * Un passage sans écran : ce que fait « Faire le point », quand Android le lance tout seul. Il relit
 * les tâches, la boîte et les fichiers, puis fait le point des tâches dont quelque chose a changé.
 *
 * Il ne fait jamais plus que l'utilisateur à la main : aucun brouillon n'est déposé, aucune recherche
 * sur le Web n'est lancée, et le mode test garde les notes intactes (règle 5). Claude n'est appelé
 * que si l'utilisateur a déjà donné son accord au premier « Faire le point ».
 */
class Ronde(
    private val tournee: Tournee, private val enquete: Enquete, private val suivis: Suivis,
    private val assistant: Assistant, private val preferences: Preferences,
) {
    fun passer(): Fin {
        val taches = when (val bilan = tournee.relire()) {
            Bilan.PasPret -> return Fin.PasPret
            is Bilan.Rate -> {
                enquete.retenir(enquete.pannes().copy(taches = bilan.panne))
                return if (bilan.panne in NEXTCLOUD_BLOQUANTES) Fin.Bloque else Fin.PlusTard
            }
            is Bilan.Lu -> bilan.taches
        }
        val constat = enquete.passer(taches)
        // L'app ne relit rien à l'ouverture : ce qui a raté ici est gardé, pour que l'accueil le dise.
        enquete.retenir(Pannes(null, constat.mail, constat.fichiers, constat.ratees))
        // Comme à la main : si la boîte ou les fichiers n'ont pas pu être lus, aucun point n'est fait (règle 10).
        // Si seules quelques tâches n'ont pas pu être lues, les autres ont leur point.
        val lisibles = taches.filterNot { it.cle in constat.ratees }
        constat.mail?.takeIf { constat.bloque || lisibles.isEmpty() }?.let { return if (it in BOITE_BLOQUANTES) Fin.Bloque else Fin.PlusTard }
        constat.fichiers?.let { return if (it in NEXTCLOUD_BLOQUANTES) Fin.Bloque else Fin.PlusTard }

        var panne: PanneIa? = null
        if (assistant.cle() != null && preferences.annonceFaite) {
            val partantes = assistant.partantes(lisibles)
            for (tache in partantes) {
                val issue = assistant.point(tache)
                // Une panne propre à une tâche ne retient pas les autres ; une panne de clé ou de service arrête la série.
                if (issue is Issue.Rate && issue.panne !in Assistant.PAR_TACHE) { panne = issue.panne; break }
            }
            if (panne == null && !preferences.modeTest) {
                val connus = suivis.tous()
                (lisibles - partantes.toSet()).filterNot { assistant.aJour(it, connus[it.cle] ?: Suivi(it.cle)) }.forEach { assistant.ecrireLeBloc(it) }
            }
            // L'accueil dira quoi faire, à la prochaine ouverture.
            preferences.blocage = panne?.takeIf { it in IA_BLOQUANTES }?.name
        }
        return when (panne) {
            null, PanneIa.LIMITE_DU_JOUR -> {
                val connus = suivis.tous()
                val avis = taches.mapNotNull { connus[it.cle]?.avis }
                Fin.Fait(avis.sumOf { it.ouvertes.size }, avis.sumOf { it.prets.size })
            }
            in IA_BLOQUANTES -> Fin.Bloque
            else -> Fin.PlusTard
        }
    }

    companion object {
        // Les pannes que seul l'utilisateur peut lever. Toutes les autres (réseau, serveur muet, réponse
        // illisible…) peuvent passer toutes seules : elles se retentent.
        val NEXTCLOUD_BLOQUANTES = setOf(
            Panne.IDENTIFIANTS_REFUSES, Panne.ACCES_REFUSE, Panne.CERTIFICAT_REFUSE, Panne.CHIFFREMENT_IMPOSSIBLE,
            Panne.PAS_UN_NEXTCLOUD, Panne.RENVOIE_AILLEURS, Panne.LISTE_INTROUVABLE, Panne.STOCKAGE,
        )
        val BOITE_BLOQUANTES = setOf(PanneMail.IDENTIFIANTS_REFUSES, PanneMail.CERTIFICAT_REFUSE, PanneMail.CHIFFREMENT_IMPOSSIBLE, PanneMail.STOCKAGE)
        val IA_BLOQUANTES = setOf(PanneIa.CLE_REFUSEE, PanneIa.CREDIT_EPUISE, PanneIa.PLAFOND_CLAUDE, PanneIa.MODELE_INDISPONIBLE, PanneIa.STOCKAGE)
    }
}
