package io.github.auborddulit.magnumpa.nextcloud

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Un PDF ou une photo rangé dans le dossier d'une tâche, sur le Nextcloud. */
data class Fichier(val nom: String, val taille: Long, val modifie: Long, val type: String) {
    /** Jamais un nom de fichier dans un message technique ou un journal. */
    override fun toString() = "Fichier(…)"
}

/**
 * Les fichiers de l'app dans Nextcloud, par WebDAV. Elle n'y écrit que dans `Assistant-IA/`
 * (règle 3) : toutes les adresses de ce fichier sont construites sous ce dossier, et nulle part
 * ailleurs. Elle n'y supprime, ne déplace et ne remplace jamais rien (règle 2).
 */
class Fichiers(private val dav: Dav = Dav(clientPatient())) {
    private var racine: Pair<Compte, HttpUrl>? = null

    /** Les dossiers de tâche qui existent déjà dans `Assistant-IA/`. Vide si `Assistant-IA/` n'existe pas encore. */
    fun dossiers(compte: Compte): Resultat<Set<String>> = tenter { contenu(compte, null).filter { it.dossier }.map { it.nom }.toSet() }

    /** Les PDF et les photos du dossier d'une tâche, les plus récents d'abord. Vide s'il n'existe pas. */
    fun lister(compte: Compte, dossier: String): Resultat<List<Fichier>> = tenter {
        contenu(compte, dossier).filter { !it.dossier }.mapNotNull { e -> type(e.nom, e.type)?.let { Fichier(e.nom, e.taille, e.modifie, it) } }
            .sortedWith(compareByDescending<Fichier> { it.modifie }.thenBy { it.nom })
    }

    /**
     * Range un fichier dans le dossier d'une tâche, créé au besoin. Un fichier du même nom n'est
     * jamais remplacé : le nouveau reçoit un numéro. Rend le nom sous lequel il est rangé.
     */
    fun ranger(compte: Compte, dossier: String, nom: String, octets: ByteArray, type: String): Resultat<String> = tenter {
        creer(compte, null)
        creer(compte, dossier)
        val net = nomNet(nom, "document")
        for (numero in 1..NUMEROS) {
            val essai = if (numero == 1) net else numerote(net, numero)
            // « If-None-Match: * » : le serveur refuse d'écrire si un fichier porte déjà ce nom.
            val reponse = dav.envoyer(compte, "PUT", adresse(compte, dossier, essai), mapOf("If-None-Match" to "*"), octets, type)
            when (reponse.code) {
                201, 204 -> return@tenter essai
                412 -> continue
                404, 409 -> throw EchecDav(Panne.AUTRE)
                413 -> throw EchecDav(Panne.PLUS_DE_PLACE)
                else -> throw EchecDav(Panne.AUTRE)
            }
        }
        throw EchecDav(Panne.AUTRE)
    }

    /** Le contenu d'un fichier rangé. Null s'il a disparu ou s'il pèse plus de [max] octets. */
    fun lire(compte: Compte, dossier: String, nom: String, max: Long): Resultat<ByteArray?> = tenter {
        val reponse = dav.envoyer(compte, "GET", adresse(compte, dossier, nom), max = max)
        when (reponse.code) {
            200 -> reponse.octets
            404 -> null
            else -> throw EchecDav(Panne.AUTRE)
        }
    }

    private class Entree(val nom: String, val dossier: Boolean, val taille: Long, val modifie: Long, val type: String)

    /** Ce que contient `Assistant-IA/` ([dossier] null) ou le dossier d'une tâche. Un dossier absent est vide. */
    private fun contenu(compte: Compte, dossier: String?): List<Entree> {
        val ici = adresse(compte, dossier, null)
        val reponse = try {
            dav.demander(compte, "PROPFIND", ici, 1, DEMANDE)
        } catch (e: EchecDav) {
            if (e.introuvable) return emptyList() else throw e
        }
        val racine = lireXml(reponse.corps)?.takeIf { it.espace == DAV && it.nom == "multistatus" } ?: throw EchecDav(Panne.REPONSE_ILLISIBLE)
        return racine.enfants(DAV, "response").mapNotNull { r ->
            val lieu = r.enfant(DAV, "href")?.texte?.trim()?.let { reponse.adresse.resolve(it) } ?: return@mapNotNull null
            // Le dossier lui-même figure dans la réponse : seul son contenu compte.
            if (lieu.pathSegments.filter(String::isNotEmpty) == ici.pathSegments.filter(String::isNotEmpty)) return@mapNotNull null
            val proprietes = r.enfants(DAV, "propstat").filter { it.enfant(DAV, "status")?.texte.orEmpty().contains(" 200") }.flatMap { it.enfant(DAV, "prop")?.enfants.orEmpty() }
            fun lue(nom: String) = proprietes.firstOrNull { it.espace == DAV && it.nom == nom }
            Entree(
                nom = lieu.pathSegments.lastOrNull(String::isNotEmpty) ?: return@mapNotNull null,
                dossier = lue("resourcetype")?.enfant(DAV, "collection") != null,
                taille = lue("getcontentlength")?.texte?.trim()?.toLongOrNull() ?: 0,
                modifie = lue("getlastmodified")?.texte?.trim()?.let(::date) ?: 0,
                type = lue("getcontenttype")?.texte?.trim().orEmpty().substringBefore(';').lowercase(),
            )
        }
    }

    private fun creer(compte: Compte, dossier: String?) {
        // 201 : créé. 405 : il existait déjà, ce qui convient aussi.
        when (dav.envoyer(compte, "MKCOL", adresse(compte, dossier, null)).code) {
            201, 405 -> Unit
            else -> throw EchecDav(Panne.AUTRE)
        }
    }

    /** Toujours sous `Assistant-IA/` : c'est le seul endroit des fichiers où l'app a le droit d'aller. */
    private fun adresse(compte: Compte, dossier: String?, fichier: String?): HttpUrl {
        val constructeur = racine(compte).newBuilder().addPathSegment(DOSSIER)
        if (dossier != null) constructeur.addPathSegment(sur(dossier))
        if (fichier != null) constructeur.addPathSegment(sur(fichier)) else constructeur.addPathSegment("")
        return constructeur.build()
    }

    /** Un nom de dossier ou de fichier ne peut pas faire remonter ni descendre dans d'autres dossiers. */
    private fun sur(nom: String): String = nom.takeIf { it.isNotBlank() && it != "." && it != ".." && '/' !in it && '\\' !in it } ?: throw EchecDav(Panne.AUTRE)

    /** L'adresse des fichiers du compte : « …/remote.php/dav/files/<compte>/ ». Demandée une fois au serveur. */
    private fun racine(compte: Compte): HttpUrl {
        racine?.let { (pour, adresse) -> if (pour == compte) return adresse }
        val base = compte.adresse.toHttpUrl().newBuilder().addPathSegments("remote.php/dav/").build()
        val reponse = try {
            dav.demander(compte, "PROPFIND", base, 0, DEMANDE_QUI)
        } catch (e: EchecDav) {
            throw if (e.introuvable) EchecDav(Panne.PAS_UN_NEXTCLOUD) else e
        }
        val qui = lireXml(reponse.corps)?.enfants(DAV, "response").orEmpty().firstNotNullOfOrNull { r ->
            r.enfants(DAV, "propstat").firstNotNullOfOrNull { it.enfant(DAV, "prop")?.enfant(DAV, "current-user-principal")?.enfant(DAV, "href")?.texte?.trim() }
        }?.let { reponse.adresse.resolve(it) }?.pathSegments?.lastOrNull(String::isNotEmpty) ?: throw EchecDav(Panne.PAS_UN_NEXTCLOUD)
        return base.newBuilder().addPathSegment("files").addPathSegment(qui).build().also { racine = compte to it }
    }

    private fun <T> tenter(travail: () -> T): Resultat<T> = try {
        Resultat.Reussi(travail())
    } catch (e: EchecDav) {
        Resultat.Rate(e.panne ?: Panne.AUTRE)
    }

    companion object {
        /** Le dossier de l'app dans les fichiers du Nextcloud. */
        const val DOSSIER = "Assistant-IA"
        private const val NUMEROS = 99
        private const val ESPACES = """xmlns:d="DAV:""""
        private const val DEMANDE =
            """<?xml version="1.0" encoding="utf-8"?><d:propfind $ESPACES><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/><d:getcontenttype/></d:prop></d:propfind>"""
        private const val DEMANDE_QUI = """<?xml version="1.0" encoding="utf-8"?><d:propfind $ESPACES><d:prop><d:current-user-principal/></d:prop></d:propfind>"""

        private val INTERDITS = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
        private val BLANCS = Regex("""\s+""")

        /** Envoyer un gros PDF depuis un réseau lent prend du temps : ce client patiente plus que celui des tâches. */
        fun clientPatient() = Dav.clientSur().newBuilder().writeTimeout(60, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).callTimeout(10, TimeUnit.MINUTES).build()

        /**
         * Fait d'un titre de tâche ou d'un nom de fichier un nom que tous les ordinateurs acceptent :
         * sans barre, deux-points ni autre signe interdit, sans point au début ni à la fin, pas trop long.
         */
        fun nomNet(nom: String, sinon: String): String {
            val propre = nom.replace(INTERDITS, " ").replace(BLANCS, " ").trim()
            val fin = fin(propre)
            val corps = (if (fin != null) propre.dropLast(fin.length + 1) else propre).trim(' ', '.').take(LONGUEUR).trim(' ', '.').ifEmpty { sinon }
            return if (fin != null) "$corps.$fin" else corps
        }

        /** « pdf » pour « Devis.pdf » ; null si le nom ne finit pas par un type de fichier. */
        private fun fin(nom: String): String? = nom.substringAfterLast('.', "").takeIf { '.' in nom && it.length in 1..5 && it.all(Char::isLetterOrDigit) }

        private const val LONGUEUR = 80

        /** « Devis.pdf » → « Devis 2.pdf ». */
        fun numerote(nom: String, numero: Int): String {
            val fin = fin(nom)
            return if (fin != null) "${nom.dropLast(fin.length + 1)} $numero.$fin" else "$nom $numero"
        }

        /** « application/pdf » ou « image/… » ; null pour les autres fichiers, que l'app ne montre pas. */
        fun type(nom: String, annonce: String = ""): String? {
            val fin = nom.substringAfterLast('.', "").lowercase()
            return EXTENSIONS[fin] ?: annonce.takeIf { it == "application/pdf" || it in EXTENSIONS.values }
        }

        private val EXTENSIONS = mapOf(
            "pdf" to "application/pdf", "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png",
            "webp" to "image/webp", "heic" to "image/heic", "heif" to "image/heif",
        )

        private fun date(texte: String): Long? = try {
            ZonedDateTime.parse(texte, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
            null
        }
    }
}
