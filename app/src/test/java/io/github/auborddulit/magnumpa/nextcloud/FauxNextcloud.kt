package io.github.auborddulit.magnumpa.nextcloud

import io.github.auborddulit.kit.nextcloud.Http
import io.github.auborddulit.kit.nextcloud.Reponse as ReponseHttp
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate

/**
 * Un faux Nextcloud pour les essais, sur l'ordinateur, en https avec un certificat d'essai.
 * Tout y est inventé : le compte « camille », ses listes et ses tâches.
 */
class FauxNextcloud(nomDuCertificat: String = "localhost") : AutoCloseable {
    private val autorite = HeldCertificate.Builder().certificateAuthority(0).commonName("Autorité d'essai").build()
    private val certificat = HeldCertificate.Builder().signedBy(autorite).addSubjectAlternativeName(nomDuCertificat).build()
    val serveur = MockWebServer()

    /** Ce que le serveur a reçu : « PROPFIND /remote.php/dav/ ». */
    val recues = mutableListOf<String>()
    val methodes: Set<String> get() = synchronized(recues) { recues.map { it.substringBefore(' ') }.toSet() }
    fun recues(debut: String): Int = synchronized(recues) { recues.count { it.startsWith(debut) } }

    /** Les fiches de la liste « paperasse », par nom de fichier. */
    val fiches = linkedMapOf<String, String>()
    var repere = "repere-1"
    /** Une réponse à donner à la place de la vraie, pour une adresse. */
    val autrement = mutableMapOf<String, MockResponse>()
    var listeSupprimee = false
    /** Comme un vrai serveur, ne renvoie pas les tâches qui ont une date de fin. Faux : un serveur qui ignore ce tri. */
    var trie = true

    /** La connexion par le navigateur. Faux : un Nextcloud qui ne la propose pas. */
    var navigateur = true
    /** Vrai dès que « camille » a touché « Autoriser l'accès » dans son navigateur. */
    var accorde = false
    private var remis = false

    /** Le nombre de fois que chaque fiche a été réécrite : son repère de version en dépend. */
    val versions = mutableMapOf<String, Int>()
    /** Ce que « camille » fait à une fiche juste après que l'app l'a lue, une seule fois : de quoi jouer un changement entre la lecture et l'écriture. */
    var entreDeux: ((String) -> Unit)? = null
    /** Les fiches que l'app a réécrites, dans l'ordre. */
    val fichesEcrites = mutableListOf<String>()
    /** Un serveur qui ne donne pas de repère de version à ses fiches. */
    var sansEtiquette = false
    private fun etiquette(nom: String) = versions[nom]?.let { "\"etiquette-$nom-$it\"" } ?: "\"etiquette-$nom\""

    /** Les fichiers de « camille », par chemin : « Assistant-IA/Devis toiture/Devis.pdf ». Un dossier finit par « / ». */
    val fichiers = java.util.TreeMap<String, ByteArray>()
    /** Le serveur n'a plus de place : il refuse les nouveaux fichiers. */
    var plein = false
    /** Ce que le serveur a reçu en écriture dans les fichiers : « PUT Assistant-IA/… ». */
    val ecritures = mutableListOf<String>()

    init {
        serveur.useHttps(HandshakeCertificates.Builder().heldCertificate(certificat).build().sslSocketFactory())
        serveur.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = repondre(request)
        }
        serveur.start()
    }

    val adresse: String get() = "https://localhost:${serveur.port}"
    val compte: Compte get() = Compte(adresse, IDENTIFIANT, MOT_DE_PASSE)
    val paperasse: ListeDistante get() = ListeDistante("$adresse$LISTES/paperasse/", "Paperasse")

    /** Un client qui fait confiance à l'autorité d'essai, et à elle seule ; pour le reste, celui de l'app. */
    fun client(): OkHttpClient {
        val confiance = HandshakeCertificates.Builder().addTrustedCertificate(autorite.certificate).build()
        return Dav.clientSur().newBuilder().sslSocketFactory(confiance.sslSocketFactory(), confiance.trustManager).build()
    }

    /**
     * Fait croire au client que le serveur a deux adresses, comme la plupart des vrais serveurs :
     * la sienne, et une autre où personne ne répond. [mueteDAbord] : l'adresse muette est essayée en premier.
     */
    fun deuxAdresses(client: OkHttpClient, mueteDAbord: Boolean): OkHttpClient {
        val bonne = java.net.InetAddress.getByName("127.0.0.1")
        // 127.0.0.2 est aussi sur l'ordinateur des essais, mais rien n'y écoute : la liaison est refusée.
        val muette = java.net.InetAddress.getByName("127.0.0.2")
        val adresses = if (mueteDAbord) listOf(muette, bonne) else listOf(bonne, muette)
        return client.newBuilder().dns(object : okhttp3.Dns { override fun lookup(hostname: String) = adresses }).build()
    }

    fun nextcloud(): Nextcloud = Nextcloud(Dav(client()))

    /** Ce qui porte les demandes de la connexion du kit jusqu'à ce serveur, avec le certificat d'essai. */
    fun http(): Http {
        val client = client()
        return Http { r ->
            val corps = (r.corps ?: "").toByteArray().toRequestBody(r.typeCorps?.toMediaTypeOrNull()).takeIf { r.methode == "POST" }
            val demande = Request.Builder().url(r.url).method(r.methode, corps)
            r.entetes.forEach { (nom, valeur) -> demande.header(nom, valeur) }
            client.newCall(demande.build()).execute().use { recue ->
                ReponseHttp(recue.code, recue.headers.toMap().mapKeys { it.key.lowercase() }, recue.body.string())
            }
        }
    }

    override fun close() = serveur.close()

    private fun repondre(demande: RecordedRequest): MockResponse {
        val chemin = demande.url.encodedPath
        synchronized(recues) { recues += "${demande.method} $chemin" }
        autrement[chemin]?.let { return it }
        if (chemin.startsWith(CONNEXION)) return connexion(demande, chemin)
        if (demande.headers["Authorization"] != Credentials.basic(IDENTIFIANT, MOT_DE_PASSE, Charsets.UTF_8)) return MockResponse(code = 401)
        if (chemin == CAPACITES) return json("""{"ocs":{"data":{"capabilities":{"dav":{}}}}}""")
        if (demande.method == "DELETE" && chemin == ACCES) return MockResponse(code = 200)
        if (chemin.startsWith("$FICHIERS/")) return fichiers(demande, demande.url.pathSegments.drop(4).joinToString("/"))
        val corps = demande.body?.utf8().orEmpty()
        return when {
            demande.method == "PROPFIND" && chemin == "/remote.php/dav/" ->
                plusieurs(element(chemin, "<d:current-user-principal><d:href>$MOI</d:href></d:current-user-principal>"))
            demande.method == "PROPFIND" && chemin == MOI ->
                plusieurs(element(chemin, "<c:calendar-home-set><d:href>$LISTES/</d:href></c:calendar-home-set>"))
            demande.method == "PROPFIND" && chemin == "$LISTES/" -> plusieurs(
                element(chemin, "<d:resourcetype><d:collection/></d:resourcetype>"),
                liste("paperasse", "Paperasse", "VEVENT", "VTODO"),
                // Un agenda de rendez-vous seulement : il ne doit pas être proposé.
                liste("personnel", "Personnel", "VEVENT"),
                liste("idees", "Idées", "VTODO"),
                liste("maison", "maison", "VTODO"),
                element("$LISTES/inbox/", "<d:resourcetype><d:collection/><c:schedule-inbox/></d:resourcetype>"),
            )
            listeSupprimee && chemin.startsWith("$LISTES/paperasse/") -> MockResponse(code = 404)
            demande.method == "PROPFIND" && chemin == "$LISTES/paperasse/" ->
                plusieurs(element(chemin, "<cs:getctag>$repere</cs:getctag><d:sync-token>jeton-$repere</d:sync-token>"))
            demande.method == "REPORT" && chemin == "$LISTES/paperasse/" -> plusieurs(
                *fiches.filter { (_, fiche) -> !trie || fiche.lines().none { it.startsWith("COMPLETED") } }.map { (nom, fiche) ->
                    val contenu = if ("calendar-data" in corps) "<c:calendar-data>${fiche.replace("&", "&amp;").replace("<", "&lt;")}</c:calendar-data>" else ""
                    element("$LISTES/paperasse/$nom", "<d:getetag>${etiquette(nom)}</d:getetag>$contenu")
                }.toTypedArray(),
            )
            demande.method == "GET" && chemin.startsWith("$LISTES/paperasse/") -> {
                val nom = chemin.removePrefix("$LISTES/paperasse/")
                val fiche = fiches[nom] ?: return MockResponse(code = 404)
                val reponse = MockResponse.Builder().code(200).addHeader("Content-Type", "text/calendar; charset=utf-8").body(fiche)
                if (!sansEtiquette) reponse.addHeader("ETag", etiquette(nom))
                entreDeux?.let { entreDeux = null; it(nom) }
                reponse.build()
            }
            demande.method == "PUT" && chemin.startsWith("$LISTES/paperasse/") -> {
                val nom = chemin.removePrefix("$LISTES/paperasse/")
                when {
                    nom !in fiches -> MockResponse(code = 404)
                    demande.headers["If-Match"] != etiquette(nom) -> MockResponse(code = 412)
                    else -> {
                        fiches[nom] = corps
                        versions[nom] = (versions[nom] ?: 0) + 1
                        repere += "+"
                        synchronized(fichesEcrites) { fichesEcrites += nom }
                        MockResponse(code = 204)
                    }
                }
            }
            demande.method == "REPORT" && chemin == "$LISTES/idees/" -> plusieurs()
            demande.method == "REPORT" && chemin == "$LISTES/maison/" -> MockResponse(code = 500)
            else -> MockResponse(code = 404)
        }
    }

    /** Les fichiers, par WebDAV : lister un dossier, en créer un, y déposer un fichier, le relire. */
    private fun fichiers(demande: RecordedRequest, chemin: String): MockResponse = synchronized(fichiers) {
        val dossier = if (chemin.isEmpty() || chemin.endsWith("/")) chemin else "$chemin/"
        fun existe(d: String) = d.isEmpty() || fichiers.containsKey(d)
        when (demande.method) {
            "PROPFIND" -> if (!existe(dossier)) MockResponse(code = 404) else plusieurs(
                element("$FICHIERS/$dossier", "<d:resourcetype><d:collection/></d:resourcetype>"),
                *fichiers.keys.filter { it != dossier && it.startsWith(dossier) && '/' !in it.removePrefix(dossier).trimEnd('/') }.map { nom ->
                    val adresse = "$FICHIERS/" + nom.split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                    if (nom.endsWith("/")) element(adresse, "<d:resourcetype><d:collection/></d:resourcetype>")
                    else element(adresse, "<d:resourcetype/><d:getcontentlength>${fichiers.getValue(nom).size}</d:getcontentlength>" +
                        "<d:getlastmodified>${dates[nom] ?: "Mon, 04 Jan 2027 10:00:00 GMT"}</d:getlastmodified>" +
                        "<d:getcontenttype>${if (nom.endsWith(".pdf")) "application/pdf" else "application/octet-stream"}</d:getcontenttype>")
                }.toTypedArray(),
            )
            "MKCOL" -> {
                ecritures += "MKCOL $chemin"
                val parent = dossier.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
                when {
                    fichiers.containsKey(dossier) -> MockResponse(code = 405)
                    !existe(parent) -> MockResponse(code = 409)
                    else -> { fichiers[dossier] = ByteArray(0); MockResponse(code = 201) }
                }
            }
            "PUT" -> {
                ecritures += "PUT $chemin"
                val parent = chemin.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
                when {
                    plein -> MockResponse(code = 507)
                    !existe(parent) -> MockResponse(code = 409)
                    fichiers.containsKey(chemin) && demande.headers["If-None-Match"] == "*" -> MockResponse(code = 412)
                    else -> { fichiers[chemin] = demande.body?.toByteArray() ?: ByteArray(0); MockResponse(code = 201) }
                }
            }
            "GET" -> fichiers[chemin]?.takeUnless { chemin.endsWith("/") }?.let { MockResponse.Builder().code(200).body(okio.Buffer().write(it)).build() } ?: MockResponse(code = 404)
            else -> { ecritures += "${demande.method} $chemin"; MockResponse(code = 405) }
        }
    }

    /** La date de dernière modification annoncée pour un fichier, s'il en faut une autre que celle par défaut. */
    val dates = mutableMapOf<String, String>()

    /** Dépose un fichier comme le ferait « camille » depuis son ordinateur, en créant ses dossiers. */
    fun deposer(chemin: String, octets: ByteArray = ByteArray(10)) = synchronized(fichiers) {
        val morceaux = chemin.split('/')
        for (i in 1 until morceaux.size) fichiers.putIfAbsent(morceaux.take(i).joinToString("/") + "/", ByteArray(0))
        fichiers[chemin] = octets
    }

    /** La connexion par le navigateur de Nextcloud : une page à ouvrir, puis un guichet qui remet le compte une seule fois. */
    private fun connexion(demande: RecordedRequest, chemin: String): MockResponse {
        val origine = adresse
        return when {
            !navigateur || demande.method != "POST" -> MockResponse(code = 404)
            chemin == CONNEXION -> json(
                """{"poll":{"token":"$JETON","endpoint":"$origine$CONNEXION/poll"},"login":"$origine$CONNEXION/flow/page-inventee"}""",
            )
            chemin == "$CONNEXION/poll" && demande.body?.utf8() == "token=$JETON" && accorde && !remis -> {
                remis = true
                json("""{"server":"$adresse","loginName":"$IDENTIFIANT","appPassword":"$MOT_DE_PASSE"}""")
            }
            else -> MockResponse(code = 404)
        }
    }

    private fun json(corps: String) = MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body(corps).build()

    private fun liste(dossier: String, nom: String, vararg composants: String) = element(
        "$LISTES/$dossier/",
        "<d:resourcetype><d:collection/><c:calendar/></d:resourcetype><d:displayname>$nom</d:displayname>" +
            "<c:supported-calendar-component-set>${composants.joinToString("") { "<c:comp name=\"$it\"/>" }}</c:supported-calendar-component-set>",
    )

    companion object {
        const val IDENTIFIANT = "camille"
        const val MOT_DE_PASSE = "mot-de-passe-inventé"
        const val MOI = "/remote.php/dav/principals/users/camille/"
        const val LISTES = "/remote.php/dav/calendars/camille"
        const val CONNEXION = "/index.php/login/v2"
        const val CAPACITES = "/ocs/v2.php/cloud/capabilities"
        /** L'accès de l'app, qu'elle demande à retirer en se déconnectant. */
        const val ACCES = "/ocs/v2.php/core/apppassword"
        const val FICHIERS = "/remote.php/dav/files/camille"
        const val JETON = "jeton-invente-0123456789"
        private const val ESPACES = """xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav" xmlns:cs="http://calendarserver.org/ns/""""

        fun element(chemin: String, proprietes: String) =
            "<d:response><d:href>$chemin</d:href><d:propstat><d:prop>$proprietes</d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"

        fun plusieurs(vararg elements: String) = MockResponse(
            code = 207,
            body = """<?xml version="1.0"?><d:multistatus $ESPACES>${elements.joinToString("")}</d:multistatus>""",
        )

        fun fiche(vararg lignes: String) =
            (listOf("BEGIN:VCALENDAR", "VERSION:2.0", "BEGIN:VTODO") + lignes + listOf("END:VTODO", "END:VCALENDAR")).joinToString("\r\n")
    }
}
