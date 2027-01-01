package io.github.auborddulit.magnumpa

import io.github.auborddulit.magnumpa.ia.Brouillon
import io.github.auborddulit.magnumpa.ia.Question
import io.github.auborddulit.magnumpa.taches.Suivi
import io.github.auborddulit.magnumpa.taches.Tache

/** Où en est une tâche, du point de vue de l'utilisateur : d'abord ce qui l'attend, lui. L'accueil suit cet ordre. */
enum class Etat { A_TOI, JE_M_EN_OCCUPE, PAS_A_JOUR, ON_ATTEND, A_SUIVRE, SEMBLE_TERMINEE }

/** Ce qui attend l'utilisateur, une carte par décision. */
sealed interface Decision {
    val tache: Tache
    val cle: String

    class Repondre(override val tache: Tache, val question: Question) : Decision { override val cle get() = "q:${tache.cle}:${question.id}" }
    class Lire(override val tache: Tache, val brouillon: Brouillon) : Decision { override val cle get() = "b:${tache.cle}:${brouillon.id}" }
    class Confirmer(override val tache: Tache, val suivi: Suivi) : Decision { override val cle get() = "c:${tache.cle}" }
    class Relier(override val tache: Tache) : Decision { override val cle get() = "r:${tache.cle}" }
    /** Une chose à faire hors de l'app : appeler, payer, signer. */
    class Faire(override val tache: Tache, val quoi: String) : Decision { override val cle get() = "f:${tache.cle}" }
    /** Un brouillon déposé, que seul l'utilisateur peut envoyer. */
    class Envoyer(override val tache: Tache, val brouillon: Brouillon) : Decision { override val cle get() = "e:${tache.cle}:${brouillon.id}" }
}

/** Les décisions d'une tâche, dans l'ordre où elles débloquent l'assistant. Aucune tant que son point se prépare. */
fun decisionsDe(tache: Tache, suivi: Suivi?, boite: Boolean, enPoint: Boolean): List<Decision> = when {
    !boite -> emptyList()
    suivi == null || suivi.aRelier -> listOf(Decision.Relier(tache))
    enPoint -> emptyList()
    suivi.aConfirmer -> listOf(Decision.Confirmer(tache, suivi))
    else -> suivi.avis?.let { avis ->
        avis.ouvertes.map { Decision.Repondre(tache, it) } + avis.prets.map { Decision.Lire(tache, it) } +
            avis.brouillons.filter { it.depose > 0 }.map { Decision.Envoyer(tache, it) } +
            listOfNotNull(avis.aFaire.takeIf { it.isNotBlank() }?.let { Decision.Faire(tache, it) })
    }.orEmpty()
}

/**
 * L'état d'une tâche. [occupe] : l'assistant y travaille, ou va le faire dans ce passage. [rate] : ses
 * mails n'ont pas pu être lus, ou son point n'a pas pu se faire. [bouge] : quelque chose a changé depuis
 * son point, et rien ne repart tout seul : l'utilisateur doit le savoir. Une décision passe avant tout : elle
 * reste à portée de main pendant que l'assistant travaille ailleurs.
 */
fun etatDe(decisions: List<Decision>, suivi: Suivi?, occupe: Boolean, rate: Boolean, bouge: Boolean = false): Etat {
    val avis = suivi?.avis
    return when {
        decisions.isNotEmpty() -> Etat.A_TOI
        occupe -> Etat.JE_M_EN_OCCUPE
        rate || bouge || avis == null || suivi.aReprendre -> Etat.PAS_A_JOUR
        avis.terminee -> Etat.SEMBLE_TERMINEE
        avis.attente.isNotBlank() -> Etat.ON_ATTEND
        else -> Etat.A_SUIVRE
    }
}
