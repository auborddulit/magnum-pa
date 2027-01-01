package io.github.auborddulit.magnumpa

import io.github.auborddulit.magnumpa.ia.Avis
import io.github.auborddulit.magnumpa.ia.Brouillon
import io.github.auborddulit.magnumpa.ia.Question
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.liens.Liens
import io.github.auborddulit.magnumpa.taches.Remarque
import io.github.auborddulit.magnumpa.taches.Suivi
import io.github.auborddulit.magnumpa.taches.Tache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** À qui c'est de jouer : ce que l'accueil et la carte du haut d'une tâche disent. */
class EtatsTest {
    private val tache = Tache("a", "https://nuage.example/a.ics", "\"1\"", "uid", "Devis toiture", "", null)
    private val relie = Suivi("a", liens = Liens() + Lien.Contact("contact@couverture.example"))
    private val question = Question("q1", "Tu acceptes ?", "", listOf("Oui", "Non"))
    private val brouillon = Brouillon("b1", "", "contact@couverture.example", "Relance", "Bonjour.")
    private fun avis(vararg questions: Question, brouillons: List<Brouillon> = emptyList(), attente: String = "", aFaire: String = "", terminee: Boolean = false) =
        Avis(1, "Un point.", "", terminee, questions.toList(), brouillons, emptyList(), "", attente = attente, aFaire = aFaire)

    private fun decisions(suivi: Suivi?, boite: Boolean = true, enPoint: Boolean = false) = decisionsDe(tache, suivi, boite, enPoint)
    private fun etat(suivi: Suivi?, occupe: Boolean = false, rate: Boolean = false, enPoint: Boolean = false) = etatDe(decisions(suivi, enPoint = enPoint), suivi, occupe, rate)

    @Test fun `une tâche sans lien attend l'utilisateur, sauf s'il n'y a pas de boîte à lire`() {
        assertTrue(decisions(null).single() is Decision.Relier)
        assertTrue(decisions(Suivi("a")).single() is Decision.Relier)
        assertEquals(emptyList<Decision>(), decisions(Suivi("a"), boite = false))
        assertEquals(Etat.A_TOI, etat(null))
    }

    @Test fun `ce qui attend l'utilisateur vient dans l'ordre, et rien pendant que son point se prépare`() {
        val depose = brouillon.copy(id = "b2", regle = true, depose = 5, dossier = "Drafts")
        val s = relie.copy(avis = avis(question, question.copy(id = "q2", reponse = "Oui"), brouillons = listOf(brouillon, depose), aFaire = "Signer le devis"))
        assertEquals(listOf("q:a:q1", "b:a:b1", "e:a:b2", "f:a"), decisions(s).map { it.cle })
        assertEquals(emptyList<Decision>(), decisions(s, enPoint = true))
        assertEquals(Etat.JE_M_EN_OCCUPE, etat(s, occupe = true, enPoint = true))
        // Une décision reste à portée de main pendant que l'assistant travaille ailleurs, même après un raté.
        assertEquals(Etat.A_TOI, etat(s, occupe = true)); assertEquals(Etat.A_TOI, etat(s, rate = true))
    }

    @Test fun `sans rien à décider, l'état dit qui l'on attend`() {
        assertEquals(Etat.PAS_A_JOUR, etat(relie))
        assertEquals(Etat.JE_M_EN_OCCUPE, etat(relie, occupe = true))
        assertEquals(Etat.ON_ATTEND, etat(relie.copy(avis = avis(attente = "Réponse du couvreur"))))
        assertEquals(Etat.PAS_A_JOUR, etat(relie.copy(avis = avis(attente = "Réponse du couvreur")), rate = true))
        assertEquals(Etat.A_SUIVRE, etat(relie.copy(avis = avis())))
        assertEquals(Etat.SEMBLE_TERMINEE, etat(relie.copy(avis = avis(terminee = true))))
    }

    @Test fun `une remarque pas encore prise en compte se voit`() {
        val s = relie.copy(avis = avis(attente = "Réponse du couvreur"), remarques = listOf(Remarque("r", "J'ai déjà payé.", 2)))
        assertEquals(Etat.PAS_A_JOUR, etat(s))
        assertEquals(Etat.ON_ATTEND, etat(s.copy(remarques = s.remarques.map { it.copy(prise = true) })))
    }
}
