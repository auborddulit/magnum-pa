package io.github.auborddulit.magnumpa.nextcloud

import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.LISTES
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.element
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.plusieurs
import java.net.ServerSocket
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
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

/** La lecture du Nextcloud, face à un faux serveur en https. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class NextcloudTest {
    private val faux = FauxNextcloud()
    private val nextcloud = Nextcloud(Dav(faux.client())) { ZoneId.of("Europe/Paris") }

    @After fun arreter() = faux.close()

    private fun <T> Resultat<T>.valeur(): T = (this as? Resultat.Reussi)?.valeur ?: error("raté : $this")
    private fun Resultat<*>.panne(): Panne = (this as? Resultat.Rate)?.panne ?: error("réussi alors qu'un échec était attendu")

    // ----- Les listes

    @Test
    fun `les listes de taches sont trouvees, vides comprises, sans les agendas de rendez-vous`() {
        faux.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Devis toiture")
        faux.fiches["b.ics"] = fiche("UID:b", "SUMMARY:Assurance du local")
        val listes = nextcloud.listes(faux.compte).valeur()
        assertEquals(listOf("Idées", "maison", "Paperasse"), listes.map { it.nom })
        assertEquals(listOf(0, null, 2), listes.map { it.aFaire }) // « maison » n'a pas pu être comptée : elle reste proposée
        assertEquals(faux.paperasse.adresse, listes.last().adresse)
        // Le contenu des tâches n'est pas demandé pour un simple décompte.
        assertEquals(0, faux.recues("REPORT $LISTES/personnel/"))
    }

    @Test
    fun `sans decompte, aucune liste n'est ouverte`() {
        val listes = nextcloud.listes(faux.compte, compter = false).valeur()
        assertEquals(listOf("Idées", "maison", "Paperasse"), listes.map { it.nom })
        assertTrue(listes.all { it.aFaire == null })
        assertEquals(0, faux.recues("REPORT"))
    }

    @Test
    fun `un mauvais mot de passe est dit comme tel`() {
        assertEquals(Panne.IDENTIFIANTS_REFUSES, nextcloud.listes(faux.compte.copy(motDePasse = "mauvais")).panne())
        assertEquals(Panne.IDENTIFIANTS_REFUSES, nextcloud.listes(faux.compte.copy(identifiant = "quelqu-un-d-autre")).panne())
    }

    @Test
    fun `une adresse qui n'est pas un Nextcloud est dite comme telle`() {
        faux.autrement["/remote.php/dav/"] = MockResponse(code = 200, body = "<html>Bienvenue</html>")
        faux.autrement["/.well-known/caldav"] = MockResponse(code = 404)
        assertEquals(Panne.PAS_UN_NEXTCLOUD, nextcloud.listes(faux.compte).panne())
    }

    @Test
    fun `un serveur CalDAV range ailleurs est trouve par son adresse de decouverte`() {
        faux.autrement["/remote.php/dav/"] = MockResponse(code = 404)
        faux.autrement["/.well-known/caldav"] = MockResponse(code = 301, headers = okhttp3.Headers.headersOf("Location", "/dav/"))
        faux.autrement["/dav/"] =
            plusieurs(element("/dav/", "<d:current-user-principal><d:href>${FauxNextcloud.MOI}</d:href></d:current-user-principal>"))
        assertEquals(3, nextcloud.listes(faux.compte).valeur().size)
    }

    @Test
    fun `un serveur en maintenance, une reponse abimee ou un refus sont distingues`() {
        faux.autrement["/remote.php/dav/"] = MockResponse(code = 503)
        assertEquals(Panne.SERVEUR_OCCUPE, nextcloud.listes(faux.compte).panne())
        faux.autrement["/remote.php/dav/"] = MockResponse(code = 207, body = "<d:multistatus xmlns:d=\"DAV:\"><d:response>")
        assertEquals(Panne.REPONSE_ILLISIBLE, nextcloud.listes(faux.compte).panne())
        faux.autrement["/remote.php/dav/"] = MockResponse(code = 403)
        assertEquals(Panne.ACCES_REFUSE, nextcloud.listes(faux.compte).panne())
    }

    @Test
    fun `une reponse piegee ne fait lire aucun fichier ni aucune autre adresse`() {
        faux.autrement["/remote.php/dav/"] = MockResponse(
            code = 207,
            body = """<?xml version="1.0"?><!DOCTYPE d [<!ENTITY piege SYSTEM "file:///etc/passwd">]>""" +
                """<d:multistatus xmlns:d="DAV:"><d:response><d:href>&piege;</d:href></d:response></d:multistatus>""",
        )
        assertTrue(nextcloud.listes(faux.compte) is Resultat.Rate)
    }

    // ----- La sécurité de la liaison (règle 9)

    @Test
    fun `le mot de passe ne suit pas un renvoi vers un autre serveur`() {
        MockWebServer().use { autre ->
            autre.start()
            faux.autrement["/remote.php/dav/"] =
                MockResponse(code = 301, headers = okhttp3.Headers.headersOf("Location", "https://127.0.0.1:${autre.port}/remote.php/dav/"))
            assertEquals(Panne.RENVOIE_AILLEURS, nextcloud.listes(faux.compte).panne())
            assertEquals(0, autre.requestCount)
        }
    }

    @Test
    fun `le mot de passe ne suit pas un renvoi vers une adresse non chiffree`() {
        faux.autrement["/remote.php/dav/"] =
            MockResponse(code = 302, headers = okhttp3.Headers.headersOf("Location", "http://localhost:${faux.serveur.port}/remote.php/dav/"))
        assertEquals(Panne.RENVOIE_AILLEURS, nextcloud.listes(faux.compte).panne())
        assertEquals(1, faux.recues.size)
    }

    @Test
    fun `des renvois sans fin s'arretent`() {
        faux.autrement["/remote.php/dav/"] = MockResponse(code = 302, headers = okhttp3.Headers.headersOf("Location", "/remote.php/dav/"))
        assertEquals(Panne.PAS_UN_NEXTCLOUD, nextcloud.listes(faux.compte).panne())
        assertTrue(faux.recues.size <= 12)
    }

    @Test
    fun `un certificat inconnu arrete tout avant l'envoi du mot de passe`() {
        // Le client de l'app, sans l'autorité d'essai : pour lui, ce serveur est un inconnu.
        assertEquals(Panne.CERTIFICAT_REFUSE, Nextcloud(Dav()).listes(faux.compte).panne())
        assertEquals(0, faux.recues.size)
    }

    @Test
    fun `un certificat fait pour un autre nom arrete tout avant l'envoi du mot de passe`() {
        FauxNextcloud(nomDuCertificat = "autre.exemple").use { imposteur ->
            assertEquals(Panne.CERTIFICAT_REFUSE, imposteur.nextcloud().listes(imposteur.compte).panne())
            assertEquals(0, imposteur.recues.size)
        }
    }

    @Test
    fun `un certificat refuse est dit comme tel, meme si le serveur a une seconde adresse qui ne repond pas`() {
        for (mueteDAbord in listOf(true, false)) {
            // Certificat d'une autorité inconnue.
            assertEquals(Panne.CERTIFICAT_REFUSE, Nextcloud(Dav(faux.deuxAdresses(Dav.clientSur(), mueteDAbord))).listes(faux.compte).panne())
            // Certificat fait pour un autre nom.
            FauxNextcloud(nomDuCertificat = "autre.exemple").use { imposteur ->
                val client = imposteur.deuxAdresses(imposteur.client(), mueteDAbord)
                assertEquals(Panne.CERTIFICAT_REFUSE, Nextcloud(Dav(client)).listes(imposteur.compte).panne())
                assertEquals(0, imposteur.recues.size)
            }
        }
        assertEquals(0, faux.recues.size)
    }

    @Test
    fun `une seconde adresse qui ne repond pas n'empeche pas de lire le Nextcloud`() {
        for (mueteDAbord in listOf(true, false)) {
            val listes = Nextcloud(Dav(faux.deuxAdresses(faux.client(), mueteDAbord))).listes(faux.compte, compter = false).valeur()
            assertEquals(3, listes.size)
        }
    }

    @Test
    fun `face a un serveur sans chiffrement, ni la demande ni le mot de passe ne partent`() {
        // Un serveur qui écoute en clair et garde tout ce qu'il reçoit.
        val recu = java.io.ByteArrayOutputStream()
        ServerSocket(0).use { enClair ->
            val ecoute = Thread {
                try {
                    enClair.accept().use { prise ->
                        prise.soTimeout = 1_000
                        val tampon = ByteArray(4096)
                        while (true) { val lus = prise.getInputStream().read(tampon); if (lus < 0) break; recu.write(tampon, 0, lus) }
                    }
                } catch (_: java.io.IOException) {
                }
            }.apply { isDaemon = true; start() }
            val compte = faux.compte.copy(adresse = "https://localhost:${enClair.localPort}")
            assertTrue(nextcloud.listes(compte).panne() in setOf(Panne.CHIFFREMENT_IMPOSSIBLE, Panne.SANS_RESEAU, Panne.SERVEUR_MUET))
            ecoute.join(5_000)
        }
        val texte = recu.toString(Charsets.ISO_8859_1)
        assertFalse("PROPFIND" in texte)
        assertFalse("Authorization" in texte)
        assertFalse(okhttp3.Credentials.basic(faux.compte.identifiant, faux.compte.motDePasse, Charsets.UTF_8).removePrefix("Basic ") in texte)
        // Et une adresse de compte en http ne part jamais, même si elle arrivait jusque-là.
        assertEquals(Panne.RENVOIE_AILLEURS, nextcloud.listes(faux.compte.copy(adresse = "http://localhost:${faux.serveur.port}")).panne())
        assertTrue(faux.recues.isEmpty())
    }

    @Test
    fun `un serveur eteint est dit introuvable`() {
        val libre = ServerSocket(0).use { it.localPort }
        assertEquals(Panne.SERVEUR_INTROUVABLE, nextcloud.listes(faux.compte.copy(adresse = "https://localhost:$libre")).panne())
    }

    // ----- Les tâches

    @Test
    fun `les taches a faire sont lues avec titre, note et echeance, les plus pressees d'abord`() {
        faux.fiches["sans-date.ics"] = fiche("UID:u1", "SUMMARY:Assurance du local")
        faux.fiches["janvier.ics"] = fiche(
            "UID:u2", "SUMMARY:Devis toiture de l'atelier", "DESCRIPTION:Demander trois devis\\, zinc ou bac acier.\\nBudget : 12 000 € <au plus> & pas",
            "  un de plus.", "DUE;VALUE=DATE:20270115",
        )
        faux.fiches["decembre.ics"] = fiche("UID:u3", "SUMMARY:Relancer le cabinet comptable", "DUE:20261220T170000Z", "STATUS:NEEDS-ACTION")
        val taches = nextcloud.taches(faux.compte, faux.paperasse).valeur().taches
        assertEquals(listOf("Relancer le cabinet comptable", "Devis toiture de l'atelier", "Assurance du local"), taches.map { it.titre })
        assertEquals(Echeance(LocalDate.of(2026, 12, 20), LocalTime.of(18, 0)), taches[0].echeance)
        assertEquals("Demander trois devis, zinc ou bac acier.\nBudget : 12 000 € <au plus> & pas un de plus.", taches[1].note)
        assertEquals(Echeance(LocalDate.of(2027, 1, 15)), taches[1].echeance)
        assertEquals("u2", taches[1].uid)
        assertEquals("\"etiquette-janvier.ics\"", taches[1].etiquette)
        assertEquals("${faux.adresse}$LISTES/paperasse/janvier.ics", taches[1].adresse)
        assertNull(taches[2].echeance)
        assertEquals("", taches[2].note)
    }

    @Test
    fun `une tache terminee ou annulee n'est pas gardee, meme si le serveur la renvoie`() {
        faux.trie = false
        faux.fiches["faite.ics"] = fiche("UID:f", "SUMMARY:Faite", "STATUS:COMPLETED")
        faux.fiches["cochee.ics"] = fiche("UID:c", "SUMMARY:Cochée", "COMPLETED:20261201T100000Z")
        faux.fiches["annulee.ics"] = fiche("UID:x", "SUMMARY:Annulée", "STATUS:CANCELLED")
        faux.fiches["en-cours.ics"] = fiche("UID:e", "SUMMARY:En cours", "STATUS:IN-PROCESS")
        faux.fiches["vide.ics"] = "BEGIN:VCALENDAR\r\nEND:VCALENDAR"
        assertEquals(listOf("En cours"), nextcloud.taches(faux.compte, faux.paperasse).valeur().taches.map { it.titre })
    }

    @Test
    fun `chaque tache a sa cle, qui ne dit rien d'elle et ne change pas d'une lecture a l'autre`() {
        faux.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Contrat de maintenance")
        faux.fiches["b.ics"] = fiche("UID:b", "SUMMARY:Contrat de maintenance")
        val (a, b) = nextcloud.taches(faux.compte, faux.paperasse).valeur().taches
        assertTrue(a.cle != b.cle)
        assertTrue(Regex("[0-9a-f]{32}").matches(a.cle))
        assertEquals(setOf(a.cle, b.cle), nextcloud.taches(faux.compte, faux.paperasse).valeur().taches.map { it.cle }.toSet())
        assertFalse("Contrat" in a.toString())
    }

    @Test
    fun `le repere de la liste change quand la liste change`() {
        assertEquals("repere-1", nextcloud.repere(faux.compte, faux.paperasse).valeur())
        faux.repere = "repere-2"
        assertEquals("repere-2", nextcloud.repere(faux.compte, faux.paperasse).valeur())
    }

    @Test
    fun `une liste supprimee est dite introuvable`() {
        faux.listeSupprimee = true
        assertEquals(Panne.LISTE_INTROUVABLE, nextcloud.repere(faux.compte, faux.paperasse).panne())
        assertEquals(Panne.LISTE_INTROUVABLE, nextcloud.taches(faux.compte, faux.paperasse).panne())
        assertEquals(Panne.LISTE_INTROUVABLE, nextcloud.taches(faux.compte, ListeDistante("pas une adresse", "Paperasse")).panne())
    }

    @Test
    fun `lire les taches ne touche qu'a la liste suivie`() {
        faux.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Révision du bail")
        nextcloud.repere(faux.compte, faux.paperasse).valeur()
        nextcloud.taches(faux.compte, faux.paperasse).valeur()
        assertEquals(listOf("PROPFIND $LISTES/paperasse/", "REPORT $LISTES/paperasse/"), faux.recues.toList())
    }

    @Test
    fun `rien de ce que fait l'app n'ecrit, ne coche ni ne supprime`() {
        faux.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Révision du bail")
        nextcloud.listes(faux.compte).valeur()
        nextcloud.repere(faux.compte, faux.paperasse).valeur()
        nextcloud.taches(faux.compte, faux.paperasse).valeur()
        // PROPFIND et REPORT ne font que lire.
        assertEquals(setOf("PROPFIND", "REPORT"), faux.methodes)
    }
}
