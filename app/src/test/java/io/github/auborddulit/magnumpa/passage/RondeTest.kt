package io.github.auborddulit.magnumpa.passage

import io.github.auborddulit.magnumpa.Essais
import io.github.auborddulit.magnumpa.Preferences
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.ia.Assistant
import io.github.auborddulit.magnumpa.ia.FauxClaude
import io.github.auborddulit.magnumpa.ia.Image
import io.github.auborddulit.magnumpa.ia.TextesDeLAssistant
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.mail.FauxServeurMail
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.taches.Tournee
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.taches.Pannes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/**
 * Un passage sans écran, face à un faux Claude, une fausse boîte et un faux Nextcloud. Il ne fait
 * jamais plus que « Faire le point » : rien n'est déposé dans la boîte, et le mode test garde les
 * notes intactes. Toutes les données sont fictives.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class RondeTest {
    private val claude = FauxClaude()
    private val nuage = FauxNextcloud()
    private val boite = FauxServeurMail()
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val stock = Essais.stock(base, coffre)
    private val suivis = Essais.suivis(base, coffre)
    private val preferences = Preferences(Essais.app)
    private val nextcloud = Nextcloud(Dav(nuage.client()))
    private val assistant = Assistant(
        coffre, suivis, preferences, { TextesDeLAssistant("Consignes d'origine.", "À qui dois-je écrire ?", "Relie le contact.") },
        client = claude.claude(), imap = boite.connexion(), fichiers = Fichiers(Dav(nuage.client())), nextcloud = nextcloud,
        pagesDe = { 2 }, alleger = { octets, type -> Image(octets, type) },
    )
    private val enquete = Enquete(coffre, suivis, boite.connexion(), Fichiers(Dav(nuage.client())), { 90 })
    private val ronde = Ronde(
        Tournee(coffre, stock, nextcloud), enquete, suivis, assistant, preferences,
    )

    @After fun arreter() { claude.close(); nuage.close(); boite.close(); base.close() }

    /** Un Nextcloud, une boîte et une clé, la tâche du devis reliée à son couvreur, et l'accord du premier point déjà donné ou non. */
    private fun brancher(accord: Boolean = true) {
        coffre.ecrire(CoffreFort.COMPTE, nuage.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, nuage.paperasse.versTexte())
        coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        coffre.ecrire(CoffreFort.CLE_IA, FauxClaude.CLE)
        nuage.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Devis toiture de l'atelier", "DESCRIPTION:Budget : 9 000 € au plus.")
        nuage.fiches["b.ics"] = fiche("UID:b", "SUMMARY:Assurance du local")
        val demande = boite.envoye("contact@couverture.example", "Demande de devis toiture", "Bonjour, pouvez-vous chiffrer la toiture ?", jours = 5)
        boite.recu("contact@couverture.example", "Re: Demande de devis toiture", "Voici le devis.", jours = 2, nom = "Martin Couverture", reponseA = demande)
        Tournee(coffre, stock, nextcloud).relire()
        suivis.changer(stock.taches().first { it.titre.startsWith("Devis") }.cle) { it.copy(liens = it.liens + Lien.Contact("contact@couverture.example"), touche = true) }
        preferences.annonceFaite = accord
    }

    private fun unPoint() = FauxClaude.message(
        FauxClaude.point(
            questions = listOf(FauxClaude.question("Tu acceptes le devis ?", "", "Oui", "Non"), FauxClaude.question("Pour quand veux-tu les travaux ?")),
            brouillons = listOf(FauxClaude.brouillon("m2", "contact@couverture.example", "Re: Demande de devis toiture")),
        ),
    )

    private fun ecritures() = boite.commandes() intersect setOf("APPEND", "SELECT", "STORE", "UID STORE", "COPY", "UID COPY", "MOVE", "UID MOVE", "EXPUNGE", "UID EXPUNGE", "DELETE", "CREATE")

    @Test fun `sans Nextcloud, il n'y a rien à faire`() {
        assertEquals(Fin.PasPret, ronde.passer())
        assertEquals(0, claude.demandes.size)
    }

    @Test fun `tant que l'utilisateur n'a pas dit oui au premier point, le passage relit sans appeler Claude`() {
        brancher(accord = false)
        claude.habituelle = unPoint()
        assertEquals(Fin.Fait(0, 0), ronde.passer())
        assertEquals(0, claude.demandes.size)
        // Les mails liés sont bien relus : l'app les montrera à l'ouverture.
        assertEquals(2, suivis.tous().values.single { it.liens.contacts.isNotEmpty() }.mails.size)
        assertEquals(emptySet<String>(), ecritures())
    }

    @Test fun `après l'accord, il fait le point des tâches qui ont bougé et compte ce qui attend`() {
        brancher()
        claude.file += unPoint()
        assertTrue(preferences.modeTest)
        assertEquals(Fin.Fait(questions = 2, brouillons = 1), ronde.passer())
        assertEquals(1, claude.demandes.size) // la tâche sans lien ne part pas
        // Mode test : aucune note écrite. Et jamais de brouillon déposé d'office, ni de recherche sur le Web.
        assertEquals(emptyList<String>(), nuage.fichesEcrites)
        assertEquals(emptySet<String>(), ecritures())
        assertFalse(boite.marques())
        assertFalse(claude.demandes.single().has("tools"))
        assertNull(preferences.blocage)

        // Rien n'a changé depuis : le passage suivant n'appelle pas Claude, et ce qui attend reste compté.
        assertEquals(Fin.Fait(2, 1), ronde.passer())
        assertEquals(1, claude.demandes.size)
    }

    @Test fun `hors du mode test, le bloc de la tâche est écrit dans sa note, et nulle part ailleurs`() {
        brancher()
        preferences.modeTest = false
        claude.file += unPoint()
        assertEquals(Fin.Fait(2, 1), ronde.passer())
        assertEquals(listOf("a.ics"), nuage.fichesEcrites.distinct())
        assertEquals(emptySet<String>(), ecritures())
    }

    @Test fun `une clé refusée bloque le passage, et l'accueil saura quoi dire`() {
        brancher()
        claude.habituelle = FauxClaude.erreur(401, "authentication_error", "clé refusée")
        assertEquals(Fin.Bloque, ronde.passer())
        assertEquals("CLE_REFUSEE", preferences.blocage)
        assertEquals(emptyList<String>(), nuage.fichesEcrites)
        // La clé est corrigée : le passage suivant efface le blocage.
        claude.habituelle = unPoint()
        assertEquals(Fin.Fait(2, 1), ronde.passer())
        assertNull(preferences.blocage)
    }

    @Test fun `Claude débordé, c'est à retenter plus tard, sans rien écrire`() {
        brancher()
        claude.habituelle = FauxClaude.erreur(529, "overloaded_error", "débordé")
        assertEquals(Fin.PlusTard, ronde.passer())
        assertNull(preferences.blocage)
        assertNull(suivis.tous().values.single { it.liens.contacts.isNotEmpty() }.avis)
    }

    @Test fun `une boîte qui refuse le mot de passe bloque, une boîte muette se retente, et aucun point n'est fait`() {
        brancher()
        claude.habituelle = unPoint()
        coffre.ecrire(CoffreFort.BOITE, boite.compte(motDePasse = "autre").versTexte())
        assertEquals(Fin.Bloque, ronde.passer())
        // L'app ne relit rien à l'ouverture : c'est ce qui est gardé ici que l'accueil dira.
        assertEquals(Pannes(boite = PanneMail.IDENTIFIANTS_REFUSES), enquete.pannes())
        coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        boite.coupure = "LOGIN"
        assertEquals(Fin.PlusTard, ronde.passer())
        assertEquals(0, claude.demandes.size)
        boite.coupure = null
        assertEquals(Fin.Fait(2, 1), ronde.passer())
        assertEquals(Pannes(), enquete.pannes())
    }

    @Test fun `un Nextcloud injoignable se retente, un mot de passe refusé bloque`() {
        brancher()
        claude.habituelle = unPoint()
        coffre.ecrire(CoffreFort.COMPTE, nuage.compte.copy(motDePasse = "autre").versTexte())
        assertEquals(Fin.Bloque, ronde.passer())
        assertEquals(Panne.IDENTIFIANTS_REFUSES, enquete.pannes().taches)
        coffre.ecrire(CoffreFort.COMPTE, nuage.compte.versTexte())
        nuage.close()
        assertEquals(Fin.PlusTard, ronde.passer())
        assertEquals(0, claude.demandes.size)
    }
}
