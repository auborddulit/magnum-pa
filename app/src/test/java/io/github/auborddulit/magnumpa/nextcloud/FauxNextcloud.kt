package io.github.auborddulit.magnumpa.nextcloud

import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Credentials
import okhttp3.OkHttpClient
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

    override fun close() = serveur.close()

    private fun repondre(demande: RecordedRequest): MockResponse {
        val chemin = demande.url.encodedPath
        synchronized(recues) { recues += "${demande.method} $chemin" }
        autrement[chemin]?.let { return it }
        if (demande.headers["Authorization"] != Credentials.basic(IDENTIFIANT, MOT_DE_PASSE, Charsets.UTF_8)) return MockResponse(code = 401)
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
                    element("$LISTES/paperasse/$nom", "<d:getetag>\"etiquette-$nom\"</d:getetag>$contenu")
                }.toTypedArray(),
            )
            demande.method == "REPORT" && chemin == "$LISTES/idees/" -> plusieurs()
            demande.method == "REPORT" && chemin == "$LISTES/maison/" -> MockResponse(code = 500)
            else -> MockResponse(code = 404)
        }
    }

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
