package io.github.auborddulit.magnumpa

import io.github.auborddulit.magnumpa.Essais.tache
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.nextcloud.Accord
import io.github.auborddulit.magnumpa.nextcloud.Attente
import io.github.auborddulit.magnumpa.nextcloud.Compte
import io.github.auborddulit.magnumpa.nextcloud.ListeDistante
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.nextcloud.Resultat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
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
    // La connexion par le navigateur : ce que répond le Nextcloud, l'heure qu'il est, et ce qui lui a été demandé.
    private var heure = 1_000_000L
    private val attendue = Attente(
        "https://cloud.exemple.fr", "https://cloud.exemple.fr/index.php/login/v2/flow/page-inventee",
        "https://cloud.exemple.fr/index.php/login/v2/poll", "jeton-inventé", heure + 20 * 60 * 1000,
    )
    private val accordee = Compte("https://cloud.exemple.fr", "camille", "mot-de-passe-créé-par-nextcloud")
    private var page: Resultat<Attente> = Resultat.Reussi(attendue)
    private var accord: Accord = Accord.EnAttente
    private val pagesDemandees = mutableListOf<String>()
    private val guichet = mutableListOf<Attente>()
    private var retours = 0
    /** Sans rien y envoyer, l'attente ne redemande jamais toute seule : c'est l'essai qui dit quand regarder. */
    private val reveil = Channel<Unit>(Channel.UNLIMITED)
    private fun modele(seule: Boolean = false) = CompteViewModel(
        Essais.app, coffre, { stock }, { compte, compter -> essayes += compte to compter; reponse }, Dispatchers.Unconfined,
        commencer = { pagesDemandees += it; page }, demander = { guichet += it; accord },
        maintenant = { heure }, pause = { if (seule) reveil.receive() else awaitCancellation() },
    ).also { it.surChangement = { changements++ }; it.surAccord = { retours++ } }

    private fun CompteViewModel.ecrireAdresse(adresse: String = "cloud.exemple.fr") = modifier(formulaire.copy(adresse = adresse))
    private fun enAttente() = coffre.lire(CoffreFort.CONNEXION)?.let(Attente::depuisTexte)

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
            { _, _ -> reponse }, Dispatchers.Unconfined, { page }, { accord },
        )
        enPanne.remplir(); enPanne.enregistrerEtTester()
        assertEquals(Souci.Saisie(Champs.ENREGISTREMENT), enPanne.souci)
        assertNull(enPanne.serveur)
        assertFalse(enPanne.reussite)
        // Pareil pour la connexion par le navigateur : sans pouvoir garder la demande, le navigateur ne s'ouvre pas.
        enPanne.connecter()
        assertEquals(Souci.Saisie(Champs.ENREGISTREMENT), enPanne.souci)
        assertNull(enPanne.attente)
        assertNull(enPanne.aOuvrir)
    }

    @Test
    fun `Se connecter demande une page, la garde chiffree et la fait ouvrir dans le navigateur`() {
        val m = modele().apply { ecrireAdresse(" https://cloud.exemple.fr/index.php/login "); connecter() }
        assertEquals(listOf("https://cloud.exemple.fr"), pagesDemandees)
        assertEquals(attendue, m.attente)
        assertEquals(attendue.page, m.aOuvrir)
        assertEquals(attendue, enAttente())
        assertFalse("jeton" in coffre.empreinte(CoffreFort.CONNEXION)!!)
        m.navigateurOuvert()
        assertNull(m.aOuvrir)
        m.rouvrir()
        assertEquals(attendue.page, m.aOuvrir)
        // Rien n'est encore enregistré, et aucun compte n'a été essayé.
        assertNull(range())
        assertTrue(essayes.isEmpty())
        assertNull(m.souci)
        // Pendant l'attente, une seconde demande ne part pas.
        m.connecter()
        assertEquals(1, pagesDemandees.size)
    }

    @Test
    fun `l'accord donne, le compte est essaye, enregistre, et la demande est oubliee`() {
        val m = modele().apply { ecrireAdresse(); connecter() }
        m.regarder()
        assertNull(range())
        accord = Accord.Donne(accordee)
        m.regarder()
        assertTrue(m.reussite)
        assertEquals(accordee, range())
        assertEquals("cloud.exemple.fr", m.serveur)
        assertEquals("camille", m.identifiant)
        assertEquals(listOf(idees, paperasse), m.listes)
        assertNull(m.attente)
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
        assertEquals(1, retours)
        assertEquals(1, changements)
        assertEquals(listOf(attendue, attendue), guichet)
        // Le mot de passe créé par Nextcloud ne revient jamais à l'écran.
        assertEquals("", m.formulaire.motDePasse)
        // Une fois connectée, l'app ne redemande plus rien au guichet.
        m.regarder()
        assertEquals(2, guichet.size)
    }

    @Test
    fun `l'attente redemande toute seule, sans que l'utilisateur revienne dans l'app`() {
        val m = modele(seule = true).apply { ecrireAdresse(); connecter() }
        assertTrue(guichet.isEmpty())
        reveil.trySend(Unit)
        assertEquals(1, guichet.size)
        assertEquals(attendue, m.attente)
        accord = Accord.Donne(accordee)
        reveil.trySend(Unit)
        assertTrue(m.reussite)
        assertEquals(accordee, range())
        // Connectée : même réveillée, l'attente ne demande plus rien.
        reveil.trySend(Unit)
        assertEquals(2, guichet.size)
    }

    @Test
    fun `une coupure passagere n'arrete pas l'attente, une vraie panne l'arrete et le dit`() {
        val m = modele().apply { ecrireAdresse(); connecter() }
        for (panne in listOf(Panne.SANS_RESEAU, Panne.SERVEUR_MUET, Panne.SERVEUR_INTROUVABLE, Panne.SERVEUR_OCCUPE)) {
            accord = Accord.Rate(panne)
            m.regarder()
            assertEquals(attendue, m.attente)
            assertNull(m.souci)
        }
        accord = Accord.Rate(Panne.CERTIFICAT_REFUSE)
        m.regarder()
        assertNull(m.attente)
        assertEquals(Souci.Serveur(Panne.CERTIFICAT_REFUSE), m.souci)
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
        assertNull(range())
    }

    @Test
    fun `apres vingt minutes, l'attente s'arrete, le dit, et plus rien ne part`() {
        val m = modele().apply { ecrireAdresse(); connecter() }
        heure = attendue.fin
        accord = Accord.Donne(accordee)
        m.regarder()
        assertEquals(Souci.Serveur(Panne.ACCORD_TROP_TARD), m.souci)
        assertNull(m.attente)
        assertTrue(guichet.isEmpty())
        assertNull(range())
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
    }

    @Test
    fun `revenir en arriere abandonne, et un accord tardif n'enregistre rien`() {
        val m = modele().apply { ecrireAdresse(); connecter() }
        m.abandonner()
        assertNull(m.attente)
        assertNull(m.aOuvrir)
        assertNull(m.souci)
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
        assertEquals("cloud.exemple.fr", m.formulaire.adresse)
        accord = Accord.Donne(accordee)
        m.regarder()
        assertNull(range())
        assertTrue(guichet.isEmpty())
        assertEquals(0, retours)
    }

    @Test
    fun `si Android ferme l'app pendant l'attente, elle reprend au lancement suivant`() {
        modele().apply { ecrireAdresse(); connecter() }
        val relance = modele()
        assertEquals(attendue, relance.attente)
        assertEquals("cloud.exemple.fr", relance.formulaire.adresse)
        // Le navigateur n'est pas rouvert d'office.
        assertNull(relance.aOuvrir)
        accord = Accord.Donne(accordee)
        relance.regarder()
        assertTrue(relance.reussite)
        assertEquals(accordee, range())
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
    }

    @Test
    fun `une attente trop vieille n'est pas reprise et s'efface`() {
        modele().apply { ecrireAdresse(); connecter() }
        heure = attendue.fin
        val relance = modele()
        assertNull(relance.attente)
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
    }

    @Test
    fun `sans navigateur sur le telephone, c'est dit et rien n'est garde`() {
        val m = modele().apply { ecrireAdresse(); connecter() }
        m.sansNavigateur()
        assertEquals(Souci.Saisie(Champs.SANS_NAVIGATEUR), m.souci)
        assertNull(m.attente)
        assertNull(m.aOuvrir)
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
    }

    @Test
    fun `un Nextcloud qui ne propose pas le navigateur le dit, sans rien garder`() {
        page = Resultat.Rate(Panne.NAVIGATEUR_IMPOSSIBLE)
        val m = modele().apply { ecrireAdresse(); connecter() }
        assertEquals(Souci.Serveur(Panne.NAVIGATEUR_IMPOSSIBLE), m.souci)
        assertNull(m.attente)
        assertNull(m.aOuvrir)
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
        assertFalse(m.enCours)
    }

    @Test
    fun `un compte accorde qui ne marche pas n'est pas enregistre, et l'app revient le dire`() {
        val m = modele().apply { ecrireAdresse(); connecter() }
        reponse = Resultat.Rate(Panne.PAS_UN_NEXTCLOUD)
        accord = Accord.Donne(accordee)
        m.regarder()
        assertEquals(Souci.Serveur(Panne.PAS_UN_NEXTCLOUD), m.souci)
        assertFalse(m.reussite)
        assertNull(range())
        assertNull(m.attente)
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
        assertEquals(1, retours)
        assertFalse(m.enCours)
    }

    @Test
    fun `une adresse vide, illisible ou en http n'envoie rien`() {
        val m = modele()
        m.connecter()
        assertEquals(Souci.Saisie(Champs.ADRESSE), m.souci)
        m.ecrireAdresse("http://cloud.exemple.fr"); m.connecter()
        assertEquals(Souci.Saisie(Champs.ADRESSE_NON_CHIFFREE), m.souci)
        assertFalse(m.adresseBonne())
        assertEquals(Souci.Saisie(Champs.ADRESSE_NON_CHIFFREE), m.souci)
        m.ecrireAdresse("cloud exemple"); m.connecter()
        assertEquals(Souci.Saisie(Champs.ADRESSE), m.souci)
        assertTrue(pagesDemandees.isEmpty())
        assertNull(m.attente)
        m.ecrireAdresse()
        assertTrue(m.adresseBonne())
        assertNull(m.souci)
    }

    @Test
    fun `Tester la connexion ne change rien et n'ouvre aucune liste`() {
        val m = modele().apply { remplir(); enregistrerEtTester(); reussiteDite() }
        essayes.clear()
        m.tester()
        assertTrue(m.testReussi)
        assertFalse(m.reussite)
        assertEquals(listOf(range()!! to false), essayes)
        m.testDit()
        reponse = Resultat.Rate(Panne.IDENTIFIANTS_REFUSES)
        m.tester()
        assertEquals(Souci.Serveur(Panne.IDENTIFIANTS_REFUSES), m.souci)
        assertFalse(m.testReussi)
        // Le compte reste enregistré : c'est à l'utilisateur de l'oublier.
        assertEquals("cloud.exemple.fr", m.serveur)
        assertEquals("mot-de-passe-inventé", range()!!.motDePasse)
        assertEquals(1, changements)
    }
}
