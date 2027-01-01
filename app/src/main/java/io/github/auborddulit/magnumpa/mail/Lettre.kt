package io.github.auborddulit.magnumpa.mail

import jakarta.activation.DataHandler
import jakarta.mail.Flags
import jakarta.mail.Message
import jakarta.mail.Part
import jakarta.mail.Session
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeBodyPart
import jakarta.mail.internet.MimeMessage
import jakarta.mail.internet.MimeMultipart
import jakarta.mail.util.ByteArrayDataSource
import java.util.Date
import java.util.UUID

/** Ce que le dépôt d'un brouillon a donné : le dossier où il est, ou les dossiers parmi lesquels choisir. */
sealed interface Depose {
    data class Fait(val dossier: String) : Depose
    data class AChoisir(val dossiers: List<DossierVu>) : Depose
}

/** Un dossier de la boîte parmi lesquels choisir, avec son nombre de messages s'il a pu être lu : ça aide à le reconnaître. */
data class DossierVu(val nom: String, val messages: Int? = null)

/** Un fichier à joindre à un brouillon, avec son contenu. */
class Attache(val nom: String, val type: String, val octets: ByteArray)

/**
 * Un brouillon prêt à être déposé dans la boîte. Ce n'est jamais un envoi : l'app n'a aucun code
 * d'envoi de mail (règle 1). [reponseA] et [references] le rattachent à sa conversation.
 */
class Lettre(
    private val de: String, private val a: String, private val objet: String, private val texte: String,
    private val reponseA: String = "", private val references: List<String> = emptyList(), private val quand: Long = System.currentTimeMillis(),
    private val attaches: List<Attache> = emptyList(),
) {
    override fun toString() = "Lettre(…)"

    /** Le message, avec le marqueur « brouillon ». Aucune ligne d'en-tête ne peut être glissée par un texte lu ailleurs. */
    internal fun message(): MimeMessage {
        val domaine = de.substringAfter('@', "").ifEmpty { "localhost" }
        // L'identifiant est fixé ici : celui que la bibliothèque fabriquerait dirait le nom du téléphone.
        val message = object : MimeMessage(null as Session?) {
            override fun updateMessageID() = setHeader("Message-ID", "<${UUID.randomUUID()}@$domaine>")
        }
        message.setFrom(InternetAddress(de))
        message.setRecipient(Message.RecipientType.TO, InternetAddress(a, true))
        message.setSubject(uneLigne(objet), "UTF-8")
        message.sentDate = Date(quand)
        val cite = identifiants(listOf(reponseA)).firstOrNull()
        if (cite != null) {
            message.setHeader("In-Reply-To", cite)
            message.setHeader("References", (identifiants(references) + cite).distinct().takeLast(REFERENCES_MAX).joinToString(" "))
        }
        val corps = texte.replace("\r\n", "\n").replace("\r", "\n").replace("\n", "\r\n")
        if (attaches.isEmpty()) message.setText(corps, "UTF-8") else message.setContent(
            MimeMultipart(MimeBodyPart().apply { setText(corps, "UTF-8") }).apply { attaches.forEach { addBodyPart(partie(it)) } },
        )
        message.setFlags(Flags(Flags.Flag.DRAFT).apply { add(Flags.Flag.SEEN) }, true)
        message.saveChanges()
        return message
    }

    companion object {
        private const val REFERENCES_MAX = 20
        private val IDENTIFIANT = Regex("<[^<>\\s]{1,250}>")

        /** Une pièce jointe. Son nom et son genre viennent d'un fichier : ils ne peuvent glisser aucune ligne d'en-tête. */
        private fun partie(attache: Attache) = MimeBodyPart().apply {
            val type = attache.type.takeIf { GENRE.matches(it) } ?: "application/octet-stream"
            dataHandler = DataHandler(ByteArrayDataSource(attache.octets, type))
            fileName = uneLigne(attache.nom).replace(Regex("[/\\\\]"), "-").ifEmpty { "document" }
            disposition = Part.ATTACHMENT
        }

        private val GENRE = Regex("[a-z]+/[a-z0-9.+-]+")

        private fun uneLigne(texte: String) = texte.replace(Regex("[\\r\\n\\t]+"), " ").trim().take(250)

        /** Seulement des identifiants de mail bien formés : un en-tête lu dans un mail reste une donnée. */
        internal fun identifiants(lus: List<String>): List<String> = lus.flatMap { IDENTIFIANT.findAll(it).map { m -> m.value }.toList() }

        /**
         * Le dossier des brouillons : celui choisi à la main s'il existe encore, sinon celui que le
         * serveur déclare par son rôle. Jamais deviné d'après un nom. [dossiers] : nom et rôles.
         */
        fun dossier(dossiers: List<Pair<String, List<String>>>, choisi: String?): String? =
            dossiers.firstOrNull { it.first == choisi }?.first
                ?: dossiers.firstOrNull { (_, roles) -> roles.any { it.equals("\\Drafts", ignoreCase = true) } }?.first
    }
}
