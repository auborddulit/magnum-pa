package io.github.auborddulit.magnumpa.mail

import com.icegreen.greenmail.store.MailFolder
import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.ServerSetup
import jakarta.activation.DataHandler
import jakarta.mail.Flags
import jakarta.mail.Message
import jakarta.mail.Session
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeBodyPart
import jakarta.mail.internet.MimeMessage
import jakarta.mail.internet.MimeMultipart
import jakarta.mail.util.ByteArrayDataSource
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.Date
import javax.net.ssl.SSLSocketFactory
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate

/** Un fichier joint à un faux mail. [joint] : annoncé comme pièce jointe, et non glissé dans le texte. */
class Jointe(val nom: String, val type: String, val octets: ByteArray, val joint: Boolean = true)

/**
 * Une fausse boîte mail pour les essais, sur l'ordinateur, derrière un tunnel chiffré dont le
 * certificat est au nom de [nom]. Tout y est inventé : la boîte de Camille et ses correspondants.
 */
class FauxServeurMail(nom: String = "localhost", private val nomEnvoyes: String = "Sent") : AutoCloseable {
    private val autorite = HeldCertificate.Builder().certificateAuthority(0).commonName("Autorité d'essai").build()
    /** Fait confiance à l'autorité d'essai, et à elle seule. */
    val confiance: SSLSocketFactory = HandshakeCertificates.Builder().addTrustedCertificate(autorite.certificate).build().sslSocketFactory()
    private val mail = GreenMail(ServerSetup(0, "localhost", ServerSetup.PROTOCOL_IMAP))
    private val tunnel: ServerSocket
    private val session = Session.getInstance(java.util.Properties())
    private val camille by lazy { mail.setUser(ADRESSE, ADRESSE, MOT_DE_PASSE) }
    private var numero = 0

    /** Ce que l'app a demandé au serveur, ligne par ligne. */
    val demandes: MutableList<String> = Collections.synchronizedList(mutableListOf())
    /** Coupe la liaison quand l'app demande [coupure]. */
    @Volatile var coupure: String? = null
    /** Le serveur répond « non » à toute recherche qui contient ce texte, sans couper la liaison. */
    @Volatile var refus: String? = null

    /** Le nombre de liaisons ouvertes par l'app depuis le début. */
    @Volatile var connexions = 0
        private set

    init {
        mail.start()
        camille
        val certificat = HeldCertificate.Builder().signedBy(autorite).addSubjectAlternativeName(nom).build()
        tunnel = HandshakeCertificates.Builder().heldCertificate(certificat).build().sslContext()
            .serverSocketFactory.createServerSocket(0, 5, InetAddress.getByName("localhost"))
        enFond {
            while (true) {
                val client = tunnel.accept()
                connexions++
                val dedans = Socket("localhost", mail.imap.port)
                enFond { client.use { ecouter(it, dedans) } }
                enFond { dedans.use { it.getInputStream().copyTo(client.getOutputStream().let(::Vidant)) } }
            }
        }
    }

    val port: Int get() = tunnel.localPort

    fun compte(motDePasse: String = MOT_DE_PASSE, serveur: String = "localhost") = CompteMail(ADRESSE, ADRESSE, serveur, port, motDePasse)

    fun connexion() = ConnexionImap(confiance, NOM_DU_CERTIFICAT)

    /** Les commandes que l'app a envoyées : « EXAMINE », « SEARCH », « FETCH »… */
    fun commandes(): Set<String> = synchronized(demandes) {
        demandes.flatMap { it.lines() }.mapNotNull { ligne ->
            val mots = ligne.trim().split(' ')
            // « A3 UID FETCH … » : la commande est le mot d'après.
            mots.getOrNull(1)?.takeIf { COMMANDE.matches(mots[0]) }?.let { if (it == "UID") "UID ${mots.getOrNull(2)}" else it }
        }.toSet()
    }

    /** Un mail reçu il y a [jours] jours. Rend son identifiant. */
    fun recu(
        de: String, objet: String, texte: String = "Bonjour.", jours: Int = 0, nom: String? = null, reponseA: String? = null,
        html: String? = null, pieces: List<Jointe> = emptyList(), copie: String? = null,
        /** Le dossier où il est rangé : la réception, ou un autre s'il a été classé ou archivé. */
        dossier: String = "INBOX",
    ): String = deposer(boite(dossier), de, nom, ADRESSE, objet, texte, jours, reponseA, html, pieces, copie)

    /** Un mail envoyé par Camille il y a [jours] jours, rangé dans son dossier des envoyés. */
    fun envoye(a: String, objet: String, texte: String = "Bonjour.", jours: Int = 0, reponseA: String? = null, copie: String? = null): String =
        deposer(boite(nomEnvoyes), ADRESSE, "Camille Martin", a, objet, texte, jours, reponseA, null, emptyList(), copie)

    /** Crée un dossier de plus dans la boîte. */
    fun dossier(nom: String) { boite(nom) }

    /** Vrai si un mail de la boîte porte la marque « lu », « supprimé » ou une autre : l'app ne doit en poser aucune. */
    fun marques(): Boolean = listOf("INBOX", nomEnvoyes).any { nom ->
        boiteOuNull(nom)?.messages.orEmpty().any { it.flags.systemFlags.any { marque -> marque != Flags.Flag.RECENT } }
    }

    /** Ce qu'un dossier contient : chaque message, et s'il porte la marque « brouillon ». */
    fun contenu(dossier: String): List<Pair<MimeMessage, Boolean>> =
        boiteOuNull(dossier)?.messages.orEmpty().map { it.mimeMessage to it.flags.contains(Flags.Flag.DRAFT) }

    fun combien(dossier: String = "INBOX"): Int = boiteOuNull(dossier)?.messageCount ?: 0

    private fun boiteOuNull(nom: String): MailFolder? = try { mail.managers.imapHostManager.getFolder(camille, nom) } catch (_: Exception) { null }

    private fun boite(nom: String): MailFolder =
        if (nom == "INBOX") mail.managers.imapHostManager.getInbox(camille) else boiteOuNull(nom) ?: mail.managers.imapHostManager.createMailbox(camille, nom)

    private fun deposer(
        ou: MailFolder, de: String, nom: String?, a: String, objet: String, texte: String, jours: Int, reponseA: String?,
        html: String?, pieces: List<Jointe>, copie: String?,
    ): String {
        val identifiant = "<essai-${++numero}@exemple.fr>"
        val message = object : MimeMessage(session) {
            override fun updateMessageID() = setHeader("Message-ID", identifiant)
        }
        val quand = Date(System.currentTimeMillis() - jours * JOUR - numero * 1000L)
        message.setFrom(InternetAddress(de, nom, "UTF-8"))
        message.setRecipients(Message.RecipientType.TO, a)
        if (copie != null) message.setRecipients(Message.RecipientType.CC, copie)
        message.setSubject(objet, "UTF-8")
        message.sentDate = quand
        if (reponseA != null) { message.setHeader("In-Reply-To", reponseA); message.setHeader("References", reponseA) }
        if (pieces.isEmpty() && html == null) {
            message.setText(texte, "UTF-8")
        } else {
            val tout = MimeMultipart("mixed")
            tout.addBodyPart(MimeBodyPart().apply { if (html != null) setContent(html, "text/html; charset=UTF-8") else setText(texte, "UTF-8") })
            for (piece in pieces) {
                tout.addBodyPart(MimeBodyPart().apply {
                    dataHandler = DataHandler(ByteArrayDataSource(piece.octets, piece.type))
                    fileName = piece.nom
                    disposition = if (piece.joint) "attachment" else "inline"
                })
            }
            message.setContent(tout)
        }
        message.saveChanges()
        ou.appendMessage(message, Flags(), quand)
        return identifiant
    }

    private fun ecouter(client: Socket, dedans: Socket) {
        val tampon = ByteArray(8192)
        while (true) {
            val n = client.getInputStream().read(tampon).takeIf { it >= 0 } ?: return
            val texte = String(tampon, 0, n, Charsets.ISO_8859_1)
            demandes += texte
            if (coupure?.let { it in texte } == true) return dedans.close()
            if (" SEARCH " in texte && refus?.let { it in texte } == true) {
                client.getOutputStream().run { write("${texte.substringBefore(' ')} NO recherche refusee\r\n".toByteArray()); flush() }
                continue
            }
            dedans.getOutputStream().write(tampon, 0, n)
        }
    }

    /** Envoie chaque morceau tout de suite : le tunnel ne doit rien retenir. */
    private class Vidant(private val sortie: java.io.OutputStream) : java.io.OutputStream() {
        override fun write(b: Int) { sortie.write(b); sortie.flush() }
        override fun write(b: ByteArray, off: Int, len: Int) { sortie.write(b, off, len); sortie.flush() }
    }

    private fun enFond(travail: () -> Unit) {
        Thread { try { travail() } catch (_: IOException) { } }.apply { isDaemon = true }.start()
    }

    override fun close() {
        tunnel.close()
        mail.stop()
    }

    companion object {
        const val ADRESSE = "camille@exemple.fr"
        const val MOT_DE_PASSE = "mot-de-passe-inventé"
        const val JOUR = 24 * 3600 * 1000L
        /** L'étiquette d'une commande : « A3 », puis « AB3 » à la connexion suivante. */
        private val COMMANDE = Regex("""[A-Z]+\d+""")

        /** Ce que fait la vérification d'Android : le nom demandé doit être dans le certificat. */
        val NOM_DU_CERTIFICAT = javax.net.ssl.HostnameVerifier { nom, session ->
            (session.peerCertificates.first() as java.security.cert.X509Certificate).subjectAlternativeNames.any { it[1] == nom }
        }

        /** Le début d'un vrai PDF, suivi de remplissage : de quoi faire une pièce jointe de [taille] octets. */
        fun pdf(taille: Int = 2000): ByteArray = "%PDF-1.4\n".toByteArray() + ByteArray(taille - 9) { (it * 31 % 256).toByte() }
    }
}
