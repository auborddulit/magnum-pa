package io.github.auborddulit.magnumpa

import io.github.auborddulit.magnumpa.Essais.tache
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.nextcloud.Compte
import io.github.auborddulit.magnumpa.nextcloud.ListeDistante
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.nextcloud.Resultat
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** L'écran Compte et le choix de la liste, sans réseau. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CompteViewModelTest {
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val stock = Essais.stock(base, coffre)
    private val essayes = mutableListOf<Pair<Compte, Boolean>>()
    private val paperasse = ListeDistante("https://cloud.exemple.fr/remote.php/dav/calendars/camille/paperasse/", "Paperasse", 6)
    private val idees = ListeDistante("https://cloud.exemple.fr/remote.php/dav/calendars/camille/idees/", "Idées", 0)
    private var reponse: Resultat<List<ListeDistante>> = Resultat.Reussi(listOf(idees, paperasse))
    private var changements = 0
    private fun modele() = CompteViewModel(Essais.app, coffre, { stock }, { compte, compter -> essayes += compte to compter; reponse }, Dispatchers.Unconfined)
        .also { it.surChangement = { changements++ } }

    @After fun fermer() = base.close()

    private fun CompteViewModel.remplir(adresse: String = "cloud.exemple.fr", identifiant: String = "camille", mdp: String = "mot-de-passe-inventé") {
        modifier(formulaire.copy(adresse = adresse))
        modifier(formulaire.copy(identifiant = identifiant))
        modifier(formulaire.copy(motDePasse = mdp))
    }

    private fun range() = coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte)

    @Test
    fun `un essai reussi enregistre le compte, qui revient au prochain lancement sans son mot de passe a l'ecran`() {
        val m = modele().apply { remplir(adresse = " https://cloud.exemple.fr/index.php/apps/files ", mdp = "mot-de-passe-inventé  "); enregistrerEtTester() }
        assertTrue(m.reussite)
        assertNull(m.souci)
        assertEquals("cloud.exemple.fr", m.serveur)
        assertEquals(Formulaire("cloud.exemple.fr", "camille", ""), m.formulaire)
        assertEquals(Compte("https://cloud.exemple.fr", "camille", "mot-de-passe-inventé"), range())
        assertEquals(listOf(idees, paperasse), m.listes)
        assertEquals(1, changements)
        val relance = modele()
        assertEquals("cloud.exemple.fr", relance.serveur)
        assertEquals("", relance.formulaire.motDePasse)
    }

    @Test
    fun `un essai rate n'enregistre rien et garde l'ancien compte`() {
        reponse = Resultat.Rate(Panne.IDENTIFIANTS_REFUSES)
        val m = modele().apply { remplir(); enregistrerEtTester() }
        assertEquals(Souci.Serveur(Panne.IDENTIFIANTS_REFUSES), m.souci)
        assertFalse(m.reussite)
        assertNull(range())
        assertNull(modele().serveur)

        reponse = Resultat.Reussi(listOf(paperasse))
        m.enregistrerEtTester()
        reponse = Resultat.Rate(Panne.SERVEUR_MUET)
        m.remplir(mdp = "autre"); m.enregistrerEtTester()
        assertEquals("mot-de-passe-inventé", range()!!.motDePasse)
        assertEquals(1, changements)
    }

    @Test
    fun `un champ vide ou une adresse en http arretent tout avant le moindre envoi`() {
        val m = modele()
        m.remplir(adresse = ""); m.enregistrerEtTester()
        assertEquals(Souci.Saisie(Champs.ADRESSE), m.souci)
        m.remplir(adresse = "http://cloud.exemple.fr"); m.enregistrerEtTester()
        assertEquals(Souci.Saisie(Champs.ADRESSE_NON_CHIFFREE), m.souci)
        m.remplir(identifiant = "  "); m.enregistrerEtTester()
        assertEquals(Souci.Saisie(Champs.IDENTIFIANT), m.souci)
        m.remplir(mdp = " "); m.enregistrerEtTester()
        assertEquals(Souci.Saisie(Champs.MOT_DE_PASSE), m.souci)
        assertTrue(essayes.isEmpty())
        m.modifier(m.formulaire.copy(motDePasse = "x"))
        assertNull(m.souci)
    }

    @Test
    fun `le mot de passe garde ne sert que pour le meme serveur et le meme identifiant`() {
        val m = modele().apply { remplir(); enregistrerEtTester() }
        // Champ vide, même compte : le mot de passe gardé resservira.
        m.enregistrerEtTester()
        assertEquals("mot-de-passe-inventé", essayes.last().first.motDePasse)
        // Une autre adresse : il ne part pas vers elle.
        m.modifier(m.formulaire.copy(adresse = "ailleurs.exemple.org")); m.enregistrerEtTester()
        assertEquals(Souci.Saisie(Champs.MOT_DE_PASSE_A_RETAPER), m.souci)
        m.modifier(m.formulaire.copy(adresse = "cloud.exemple.fr", identifiant = "sacha")); m.enregistrerEtTester()
        assertEquals(Souci.Saisie(Champs.MOT_DE_PASSE_A_RETAPER), m.souci)
        assertEquals(2, essayes.size)
        assertTrue(essayes.none { it.first.adresse.contains("ailleurs") })
    }

    @Test
    fun `choisir une liste la garde, et elle revient au prochain lancement`() {
        val m = modele().apply { remplir(); enregistrerEtTester() }
        m.choisir(paperasse)
        assertEquals("Paperasse", m.liste?.nom)
        assertEquals(paperasse, m.choisie)
        assertEquals(2, changements)
        m.choixDit()
        assertNull(m.choisie)
        assertEquals(paperasse.adresse, modele().liste?.adresse)
    }

    @Test
    fun `changer de liste oublie les taches et le repere de l'ancienne`() {
        val m = modele().apply { remplir(); enregistrerEtTester(); choisir(paperasse) }
        stock.remplacer(listOf(tache("aa", "Devis toiture")))
        coffre.ecrire(CoffreFort.REPERE, "{}")
        m.choisir(paperasse) // la même : rien ne bouge
        assertEquals(1, stock.taches().size)
        m.choisir(idees)
        assertTrue(stock.taches().isEmpty())
        assertNull(coffre.lire(CoffreFort.REPERE))
        assertEquals("Idées", m.liste?.nom)
    }

    @Test
    fun `une fois la liste choisie, retester le meme compte n'ouvre aucune autre liste`() {
        val m = modele().apply { remplir(); enregistrerEtTester(); choisir(paperasse) }
        assertEquals(true, essayes.last().second)
        m.remplir(mdp = "nouveau-mot-de-passe"); m.enregistrerEtTester()
        assertEquals(false, essayes.last().second)
        assertEquals("Paperasse", m.liste?.nom)
        assertEquals("nouveau-mot-de-passe", range()!!.motDePasse)
    }

    @Test
    fun `changer de compte oublie la liste et les taches de l'ancien`() {
        val m = modele().apply { remplir(); enregistrerEtTester(); choisir(paperasse) }
        stock.remplacer(listOf(tache("aa", "Devis toiture")))
        m.remplir(identifiant = "sacha", mdp = "autre-mot-de-passe"); m.enregistrerEtTester()
        assertTrue(m.reussite)
        assertEquals(true, essayes.last().second)
        assertNull(m.liste)
        assertNull(coffre.lire(CoffreFort.LISTE))
        assertTrue(stock.taches().isEmpty())
    }

    @Test
    fun `les listes se cherchent une fois, puis seulement a la demande`() {
        val m = modele().apply { remplir(); enregistrerEtTester() }
        val relance = modele()
        assertNull(relance.listes)
        relance.chercherLesListes()
        relance.chercherLesListes()
        assertEquals(2, essayes.size)
        reponse = Resultat.Rate(Panne.SANS_RESEAU)
        relance.chercherLesListes(encore = true)
        assertEquals(Panne.SANS_RESEAU, relance.panneListes)
        assertEquals(listOf(idees, paperasse), relance.listes) // les listes déjà trouvées restent
        assertEquals(listOf(idees, paperasse), m.listes)
    }

    @Test
    fun `oublier le compte efface tout du telephone`() {
        val m = modele().apply { remplir(); enregistrerEtTester(); choisir(paperasse) }
        stock.remplacer(listOf(tache("aa", "Devis toiture")))
        coffre.ecrire(CoffreFort.REPERE, "{}")
        m.oublier()
        assertNull(m.serveur)
        assertNull(m.liste)
        assertEquals(Formulaire(), m.formulaire)
        listOf(CoffreFort.COMPTE, CoffreFort.LISTE, CoffreFort.REPERE).forEach { assertNull(coffre.empreinte(it)) }
        assertTrue(stock.taches().isEmpty())
        assertNull(modele().serveur)
    }

    @Test
    fun `si le telephone ne peut pas garder le compte, c'est dit et rien ne change`() {
        val enPanne = CompteViewModel(
            Essais.app, Essais.coffre { throw java.security.KeyStoreException("coffre en panne") }, { stock },
            { _, _ -> reponse }, Dispatchers.Unconfined,
        )
        enPanne.remplir(); enPanne.enregistrerEtTester()
        assertEquals(Souci.Saisie(Champs.ENREGISTREMENT), enPanne.souci)
        assertNull(enPanne.serveur)
        assertFalse(enPanne.reussite)
    }
}
