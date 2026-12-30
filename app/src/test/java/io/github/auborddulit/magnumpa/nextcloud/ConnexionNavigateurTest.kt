package io.github.auborddulit.magnumpa.nextcloud

import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.CONNEXION
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.JETON
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** La connexion par le navigateur, face à un faux Nextcloud en https. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class ConnexionNavigateurTest {
    private val faux = FauxNextcloud()
    private val heure = 1_000_000L
    private val connexion = ConnexionNavigateur(faux.client(), maintenant = { heure })

    @After fun arreter() = faux.close()

    private fun <T> Resultat<T>.valeur(): T = (this as Resultat.Reussi<T>).valeur
    private fun Resultat<*>.panne(): Panne = (this as Resultat.Rate).panne

    @Test
    fun `la demande de page part sans identifiant ni mot de passe, sous le nom de l'app`() {
        val attente = connexion.commencer(faux.adresse).valeur()
        assertEquals(faux.adresse, attente.adresse)
        assertEquals("${faux.adresse}$CONNEXION/flow/page-inventee", attente.page)
        assertEquals("${faux.adresse}$CONNEXION/poll", attente.guichet)
        assertEquals(JETON, attente.jeton)
        // Nextcloud garde la demande 20 minutes.
        assertEquals(heure + 20 * 60 * 1000, attente.fin)
        assertEquals(listOf("POST $CONNEXION"), faux.recues)
        assertEquals(listOf<String?>(null), faux.identifiantsJoints)
        // C'est sous ce nom que l'accès apparaît dans Nextcloud, pour pouvoir le retirer.
        assertEquals(listOf<String?>("Magnum P.A."), faux.noms)
    }

    @Test
    fun `le guichet fait attendre, puis remet le compte une seule fois, et ce compte marche`() {
        val attente = connexion.commencer(faux.adresse).valeur()
        assertEquals(Accord.EnAttente, connexion.demander(attente))
        faux.accorde = true
        val compte = (connexion.demander(attente) as Accord.Donne).compte
        assertEquals(faux.compte, compte)
        assertEquals(Accord.EnAttente, connexion.demander(attente))
        assertTrue(faux.nextcloud().listes(compte, compter = false) is Resultat.Reussi)
        // Aucun identifiant n'a accompagné les demandes de connexion elles-mêmes.
        assertTrue(faux.identifiantsJoints.all { it == null })
    }

    @Test
    fun `un mauvais jeton n'obtient rien`() {
        val attente = connexion.commencer(faux.adresse).valeur()
        faux.accorde = true
        assertEquals(Accord.EnAttente, connexion.demander(attente.copy(jeton = "autre-jeton")))
    }

    @Test
    fun `un Nextcloud qui ne propose pas la connexion par le navigateur le dit`() {
        faux.navigateur = false
        assertEquals(Panne.NAVIGATEUR_IMPOSSIBLE, connexion.commencer(faux.adresse).panne())
        // Un autre logiciel répond par une page Web : ce n'est pas la connexion par le navigateur non plus.
        faux.autrement[CONNEXION] = MockResponse(code = 200, body = "<html><body>Bienvenue</body></html>")
        assertEquals(Panne.NAVIGATEUR_IMPOSSIBLE, connexion.commencer(faux.adresse).panne())
        faux.autrement[CONNEXION] = MockResponse(code = 503)
        assertEquals(Panne.SERVEUR_OCCUPE, connexion.commencer(faux.adresse).panne())
    }

    @Test
    fun `une page ou un guichet annonces sur un autre serveur arretent tout`() {
        faux.origineAnnoncee = "https://ailleurs.exemple"
        assertEquals(Panne.RENVOIE_AILLEURS, connexion.commencer(faux.adresse).panne())
        // Le même nom de serveur, mais un autre port en https : c'est un autre serveur.
        faux.origineAnnoncee = "https://localhost:1"
        assertEquals(Panne.RENVOIE_AILLEURS, connexion.commencer(faux.adresse).panne())
        // Rien d'autre n'a été demandé : aucun jeton n'est parti.
        assertEquals(0, faux.recues("POST $CONNEXION/poll"))
    }

    @Test
    fun `une redirection vers un autre serveur n'est pas suivie`() {
        FauxNextcloud().use { autre ->
            faux.autrement[CONNEXION] = MockResponse.Builder().code(302).addHeader("Location", "${autre.adresse}$CONNEXION").build()
            assertEquals(Panne.RENVOIE_AILLEURS, connexion.commencer(faux.adresse).panne())
            assertTrue(autre.recues.isEmpty())
        }
    }

    @Test
    fun `le jeton ne part jamais vers un autre serveur que celui du compte`() {
        val attente = connexion.commencer(faux.adresse).valeur()
        FauxNextcloud().use { autre ->
            autre.accorde = true
            val detournee = attente.copy(guichet = "${autre.adresse}$CONNEXION/poll")
            assertEquals(Accord.Rate(Panne.RENVOIE_AILLEURS), ConnexionNavigateur(autre.client()).demander(detournee))
            assertTrue(autre.recues.isEmpty())
        }
        assertEquals(Accord.Rate(Panne.RENVOIE_AILLEURS), connexion.demander(attente.copy(guichet = "http://localhost:${faux.serveur.port}$CONNEXION/poll")))
        assertEquals(0, faux.recues("POST $CONNEXION/poll"))
    }

    @Test
    fun `un serveur mal regle qui annonce http est joint en https, chez lui`() {
        for (annonce in listOf("http://localhost", "http://localhost:${faux.serveur.port}")) {
            faux.origineAnnoncee = annonce
            val attente = connexion.commencer(faux.adresse).valeur()
            assertEquals("${faux.adresse}$CONNEXION/flow/page-inventee", attente.page)
            assertEquals("${faux.adresse}$CONNEXION/poll", attente.guichet)
        }
    }

    @Test
    fun `la reponse du guichet ne peut pas changer l'adresse du compte`() {
        val attente = connexion.commencer(faux.adresse).valeur()
        faux.accorde = true
        faux.serveurAnnonce = "https://ailleurs.exemple"
        assertEquals(faux.adresse, (connexion.demander(attente) as Accord.Donne).compte.adresse)
    }

    @Test
    fun `un certificat inconnu arrete tout avant le moindre envoi`() {
        // Le client de l'app ne connaît pas l'autorité d'essai : pour lui, ce serveur n'est pas vérifié.
        val mefiant = ConnexionNavigateur(Dav.clientSur())
        assertEquals(Panne.CERTIFICAT_REFUSE, mefiant.commencer(faux.adresse).panne())
        val attente = connexion.commencer(faux.adresse).valeur()
        faux.accorde = true
        assertEquals(Accord.Rate(Panne.CERTIFICAT_REFUSE), mefiant.demander(attente))
        // Seule la demande du client de confiance est arrivée.
        assertEquals(listOf("POST $CONNEXION"), faux.recues)
    }

    @Test
    fun `un serveur eteint pendant l'attente est une panne qui passe`() {
        val attente = connexion.commencer(faux.adresse).valeur()
        faux.close()
        val panne = (connexion.demander(attente) as Accord.Rate).panne
        assertTrue(panne in setOf(Panne.SERVEUR_INTROUVABLE, Panne.SANS_RESEAU, Panne.SERVEUR_MUET))
    }

    @Test
    fun `une reponse du guichet sans mot de passe n'est pas un accord`() {
        val attente = connexion.commencer(faux.adresse).valeur()
        faux.autrement["$CONNEXION/poll"] = MockResponse(code = 200, body = """{"server":"${faux.adresse}","loginName":"camille","appPassword":""}""")
        assertEquals(Accord.Rate(Panne.REPONSE_ILLISIBLE), connexion.demander(attente))
        faux.autrement["$CONNEXION/poll"] = MockResponse(code = 200, body = "<html>")
        assertEquals(Accord.Rate(Panne.REPONSE_ILLISIBLE), connexion.demander(attente))
    }

    @Test
    fun `l'attente se garde et se relit, sans jamais montrer son jeton`() {
        val attente = connexion.commencer(faux.adresse).valeur()
        assertEquals(attente, Attente.depuisTexte(attente.versTexte()))
        assertFalse(JETON in attente.toString())
        assertFalse("localhost" in attente.toString())
        // Une attente abîmée, ou qui viserait un autre serveur ou une adresse non chiffrée, n'est pas reprise.
        assertNull(Attente.depuisTexte("pas du JSON"))
        assertNull(Attente.depuisTexte(attente.copy(guichet = "https://ailleurs.exemple/poll").versTexte()))
        assertNull(Attente.depuisTexte(attente.copy(page = "http://localhost:${faux.serveur.port}/page").versTexte()))
        assertNull(Attente.depuisTexte(attente.copy(adresse = "http://localhost:${faux.serveur.port}").versTexte()))
    }
}
