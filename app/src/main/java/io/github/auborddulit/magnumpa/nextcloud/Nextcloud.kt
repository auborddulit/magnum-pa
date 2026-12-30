package io.github.auborddulit.magnumpa.nextcloud

import io.github.auborddulit.magnumpa.taches.Tache
import java.security.MessageDigest
import java.time.ZoneId
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONException
import org.json.JSONObject

/** Une liste de tâches du Nextcloud. [aFaire] : le nombre de tâches non terminées, ou null s'il n'a pas pu être compté. */
data class ListeDistante(val adresse: String, val nom: String, val aFaire: Int? = null) {
    fun versTexte(): String = JSONObject().put("adresse", adresse).put("nom", nom).toString()

    companion object {
        fun depuisTexte(texte: String): ListeDistante? = try {
            JSONObject(texte).let { ListeDistante(it.getString("adresse"), it.getString("nom")) }
        } catch (_: JSONException) {
            null
        }
    }
}

/** Les tâches non terminées d'une liste. */
class Lecture(val taches: List<Tache>)

/**
 * Ce que l'app lit dans Nextcloud, par CalDAV. Une seule demande de ce fichier écrit : [ecrireNote],
 * qui change la note d'une tâche de la liste suivie (règle 3). Rien ici ne crée, ne coche, ne
 * renomme ni ne supprime une tâche.
 */
class Nextcloud(
    private val dav: Dav = Dav(),
    private val horloge: () -> java.time.Instant = java.time.Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {

    /**
     * Trouve les listes de tâches du compte par la découverte CalDAV : qui est connecté, où sont
     * ses agendas, lesquels acceptent des tâches. Les agendas de rendez-vous seuls sont écartés.
     * [compter] : compte aussi les tâches à faire de chaque liste, pour aider à choisir. Sans lui,
     * aucune liste n'est ouverte : c'est ce qui sert à essayer un compte dont la liste est déjà choisie (règle 3).
     */
    fun listes(compte: Compte, compter: Boolean = true): Resultat<List<ListeDistante>> = tenter {
        val moi = principal(compte)
        val maison = dav.demander(compte, "PROPFIND", moi, 0, DEMANDE_MAISON).elements().firstNotNullOfOrNull { e ->
            e.propriete(CALDAV, "calendar-home-set")?.enfant(DAV, "href")?.texte?.trim()?.let { moi.resolve(it) }
        } ?: throw EchecDav(Panne.PAS_UN_NEXTCLOUD)
        dav.demander(compte, "PROPFIND", maison, 1, DEMANDE_LISTES).elements()
            .filter { e ->
                val composants = e.propriete(CALDAV, "supported-calendar-component-set")?.enfants(CALDAV, "comp")?.mapNotNull { it.attributs["name"] }
                e.propriete(DAV, "resourcetype")?.enfant(CALDAV, "calendar") != null &&
                    // Sans cette précision, le serveur accepte tout, tâches comprises.
                    (composants == null || composants.any { it.equals("VTODO", ignoreCase = true) })
            }
            .map { e ->
                val nom = e.propriete(DAV, "displayname")?.texte?.trim().orEmpty().ifEmpty { e.adresse.pathSegments.lastOrNull { it.isNotEmpty() }.orEmpty() }
                ListeDistante(e.adresse.toString(), nom, if (compter) compter(compte, e.adresse) else null)
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.nom })
    }

    /** Le repère de version de la liste : il change dès qu'une tâche y change. Null si le serveur n'en donne pas. */
    fun repere(compte: Compte, liste: ListeDistante): Resultat<String?> = tenter {
        val adresse = adresseDe(liste)
        val element = dansLaListe { dav.demander(compte, "PROPFIND", adresse, 0, DEMANDE_REPERE) }.elements().firstOrNull()
        (element?.propriete(CALENDARSERVER, "getctag") ?: element?.propriete(DAV, "sync-token"))?.texte?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** Les tâches non terminées de la liste, dans l'ordre de l'accueil. */
    fun taches(compte: Compte, liste: ListeDistante): Resultat<Lecture> = tenter {
        val adresse = adresseDe(liste)
        val ici = zone()
        val taches = dansLaListe { dav.demander(compte, "REPORT", adresse, 1, demandeTaches(avecContenu = true)) }.elements().mapNotNull { e ->
            val fichier = e.propriete(CALDAV, "calendar-data")?.texte ?: return@mapNotNull null
            tache(e.adresse, e.propriete(DAV, "getetag")?.texte?.trim().orEmpty(), fichier, ici)
        }
        Lecture(taches.sortedWith(Tache.ORDRE))
    }

    /**
     * Change la note d'une tâche de la liste suivie. [changer] reçoit la note telle qu'elle est sur
     * le serveur à l'instant, et rend la nouvelle, ou null s'il n'y a rien à écrire.
     * - La tâche est relue juste avant, et l'écriture ne passe que si elle n'a pas changé entre
     *   les deux : sinon l'app relit et réessaie, sans jamais écraser (règle 4).
     * - Seule la note change : titre, échéance, état et champs inconnus sont rendus tels quels.
     * Rend vrai si la note a été écrite, faux s'il n'y avait rien à écrire ou si la tâche n'est plus à faire.
     */
    fun ecrireNote(compte: Compte, liste: ListeDistante, tache: Tache, changer: (String) -> String?): Resultat<Boolean> = tenter {
        val adresse = tache.adresse.toHttpUrlOrNull() ?: throw EchecDav(Panne.AUTRE)
        val dossier = adresseDe(liste)
        // Règle 3 : jamais ailleurs que dans la liste suivie, sur le serveur du compte.
        val dedans = adresse.host == dossier.host && adresse.port == dossier.port && adresse.encodedPath.startsWith(dossier.encodedPath.trimEnd('/') + "/") &&
            ".." !in adresse.pathSegments && adresse.encodedPath.removePrefix(dossier.encodedPath.trimEnd('/') + "/").let { it.isNotEmpty() && '/' !in it }
        if (!dedans) throw EchecDav(Panne.AUTRE)
        repeat(ESSAIS) {
            val lue = dav.envoyer(compte, "GET", adresse, max = FICHE_MAX)
            if (lue.code == 404) return@tenter false
            val fichier = lue.octets?.takeIf { lue.code == 200 }?.toString(Charsets.UTF_8) ?: throw EchecDav(Panne.REPONSE_ILLISIBLE)
            // Sans repère de version, impossible de garantir que rien n'est écrasé : on n'écrit pas.
            val etiquette = lue.etiquette?.takeIf { it.isNotBlank() } ?: throw EchecDav(Panne.REPONSE_ILLISIBLE)
            val actuelle = ICalendrier.note(fichier) ?: return@tenter false
            val nouvelle = changer(actuelle) ?: return@tenter false
            if (nouvelle == actuelle) return@tenter false
            val fiche = ICalendrier.avecNote(fichier, nouvelle, horloge()) ?: throw EchecDav(Panne.REPONSE_ILLISIBLE)
            val ecrit = dav.envoyer(compte, "PUT", adresse, mapOf("If-Match" to etiquette), fiche.toByteArray(), "text/calendar; charset=utf-8")
            when (ecrit.code) {
                200, 201, 204 -> return@tenter true
                // La tâche a changé entre la lecture et l'écriture : on relit, puis on réessaie.
                412 -> Unit
                404 -> return@tenter false
                else -> throw EchecDav(Panne.AUTRE)
            }
        }
        throw EchecDav(Panne.SERVEUR_OCCUPE)
    }

    private fun principal(compte: Compte): HttpUrl {
        val base = compte.adresse.toHttpUrl()
        // L'adresse habituelle d'un Nextcloud, puis l'adresse de découverte commune à tous les serveurs CalDAV.
        val essais = listOf(base.newBuilder().addPathSegments("remote.php/dav/").build(), base.newBuilder().addPathSegments(".well-known/caldav").build())
        for ((i, essai) in essais.withIndex()) {
            val reponse = try {
                dav.demander(compte, "PROPFIND", essai, 0, DEMANDE_PRINCIPAL)
            } catch (e: EchecDav) {
                val ailleurs = e.introuvable || e.panne == Panne.PAS_UN_NEXTCLOUD
                if (ailleurs && i < essais.lastIndex) continue
                throw if (ailleurs) EchecDav(Panne.PAS_UN_NEXTCLOUD) else e
            }
            reponse.elements().firstNotNullOfOrNull { e ->
                e.propriete(DAV, "current-user-principal")?.enfant(DAV, "href")?.texte?.trim()?.let { reponse.adresse.resolve(it) }
            }?.let { return it }
        }
        throw EchecDav(Panne.PAS_UN_NEXTCLOUD)
    }

    /** Le nombre de tâches non terminées, pour aider à choisir. Un échec ne cache pas la liste. */
    private fun compter(compte: Compte, liste: HttpUrl): Int? = try {
        dav.demander(compte, "REPORT", liste, 1, demandeTaches(avecContenu = false)).elements().size
    } catch (_: EchecDav) {
        null
    }

    private fun tache(adresse: HttpUrl, etiquette: String, fichier: String, zone: ZoneId): Tache? {
        val lignes = ICalendrier.principale(ICalendrier.taches(fichier)) { it } ?: return null
        fun ligne(nom: String) = lignes.firstOrNull { it.nom == nom }
        val etat = ligne("STATUS")?.valeur?.trim()?.uppercase()
        if (etat == "COMPLETED" || etat == "CANCELLED" || ligne("COMPLETED") != null) return null
        return Tache(
            cle = empreinte(adresse.toString()),
            adresse = adresse.toString(), etiquette = etiquette,
            uid = ligne("UID")?.valeur?.trim().orEmpty(),
            titre = ligne("SUMMARY")?.let { ICalendrier.texte(it.valeur) }?.trim().orEmpty(),
            note = ligne("DESCRIPTION")?.let { ICalendrier.texte(it.valeur) }?.trim().orEmpty(),
            echeance = ligne("DUE")?.let { ICalendrier.echeance(it, zone) },
        )
    }

    private fun adresseDe(liste: ListeDistante): HttpUrl = liste.adresse.toHttpUrlOrNull() ?: throw EchecDav(Panne.LISTE_INTROUVABLE)

    /** Une adresse de liste qui n'existe plus : la liste a été supprimée ou renommée. */
    private fun <T> dansLaListe(demande: () -> T): T = try {
        demande()
    } catch (e: EchecDav) {
        throw if (e.introuvable) EchecDav(Panne.LISTE_INTROUVABLE) else e
    }

    private fun <T> tenter(travail: () -> T): Resultat<T> = try {
        Resultat.Reussi(travail())
    } catch (e: EchecDav) {
        Resultat.Rate(e.panne ?: Panne.PAS_UN_NEXTCLOUD)
    }

    /** Une ligne de la réponse : l'adresse dont elle parle, et ce que le serveur en dit. */
    private class Element(val adresse: HttpUrl, val proprietes: List<Noeud>) {
        fun propriete(espace: String, nom: String): Noeud? = proprietes.firstOrNull { it.espace == espace && it.nom == nom }
    }

    private fun Reponse.elements(): List<Element> {
        val racine = lireXml(corps)?.takeIf { it.espace == DAV && it.nom == "multistatus" } ?: throw EchecDav(Panne.REPONSE_ILLISIBLE)
        return racine.enfants(DAV, "response").mapNotNull { r ->
            val lieu = r.enfant(DAV, "href")?.texte?.trim()?.let { adresse.resolve(it) } ?: return@mapNotNull null
            // Seules les propriétés que le serveur a bien trouvées comptent.
            val trouvees = r.enfants(DAV, "propstat")
                .filter { it.enfant(DAV, "status")?.texte.orEmpty().contains(" 200") }
                .flatMap { it.enfant(DAV, "prop")?.enfants.orEmpty() }
            Element(lieu, trouvees)
        }
    }

    private fun empreinte(texte: String): String =
        MessageDigest.getInstance("SHA-256").digest(texte.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)

    private companion object {
        /** Combien de fois relire puis réessayer quand la tâche change pendant l'écriture. */
        const val ESSAIS = 3
        const val FICHE_MAX = 1024L * 1024
        const val ESPACES = """xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav" xmlns:cs="http://calendarserver.org/ns/""""
        const val DEMANDE_PRINCIPAL = """<?xml version="1.0" encoding="utf-8"?><d:propfind $ESPACES><d:prop><d:current-user-principal/></d:prop></d:propfind>"""
        const val DEMANDE_MAISON = """<?xml version="1.0" encoding="utf-8"?><d:propfind $ESPACES><d:prop><c:calendar-home-set/></d:prop></d:propfind>"""
        const val DEMANDE_LISTES =
            """<?xml version="1.0" encoding="utf-8"?><d:propfind $ESPACES><d:prop><d:resourcetype/><d:displayname/><c:supported-calendar-component-set/></d:prop></d:propfind>"""
        const val DEMANDE_REPERE = """<?xml version="1.0" encoding="utf-8"?><d:propfind $ESPACES><d:prop><cs:getctag/><d:sync-token/></d:prop></d:propfind>"""

        /** Les tâches sans date de fin : le serveur ne renvoie pas l'historique des tâches terminées. */
        fun demandeTaches(avecContenu: Boolean) =
            """<?xml version="1.0" encoding="utf-8"?><c:calendar-query $ESPACES><d:prop><d:getetag/>${if (avecContenu) "<c:calendar-data/>" else ""}</d:prop>""" +
                """<c:filter><c:comp-filter name="VCALENDAR"><c:comp-filter name="VTODO"><c:prop-filter name="COMPLETED"><c:is-not-defined/></c:prop-filter>""" +
                """</c:comp-filter></c:comp-filter></c:filter></c:calendar-query>"""
    }
}
