package io.github.auborddulit.magnumpa.mail

import jakarta.mail.Flags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le brouillon tel qu'il est écrit dans la boîte. Aucun texte lu ailleurs ne peut y glisser un en-tête. */
class LettreTest {
    private fun lettre(objet: String = "Relance", texte: String = "Bonjour.", reponseA: String = "", references: List<String> = emptyList()) =
        Lettre("camille@exemple.fr", "contact@cabinet.example", objet, texte, reponseA, references, quand = 1_799_751_600_000).message()

    @Test fun `un brouillon neuf n'a ni conversation ni copie, et porte la marque brouillon`() {
        val message = lettre(objet = "Demande de devis — réfection", texte = "Bonjour,\nÀ bientôt.")
        assertEquals("camille@exemple.fr", message.getHeader("From").single())
        assertEquals("contact@cabinet.example", message.getHeader("To").single())
        assertEquals("Demande de devis — réfection", message.subject)
        assertEquals("Bonjour,\r\nÀ bientôt.", message.content)
        assertTrue(message.contentType.contains("UTF-8", ignoreCase = true))
        assertTrue(message.flags.contains(Flags.Flag.DRAFT))
        for (absent in listOf("In-Reply-To", "References", "Cc", "Bcc", "Reply-To", "Sender")) assertNull(absent, message.getHeader(absent))
        // L'identifiant ne dit rien du téléphone.
        assertTrue(Regex("<[0-9a-f-]{36}@exemple\\.fr>").matches(message.messageID))
    }

    @Test fun `un objet ne peut pas ajouter de ligne d'en-tête`() {
        val message = lettre(objet = "Re: Devis\r\nBcc: pirate@ailleurs.example\nX-Autre: 1")
        assertEquals("Re: Devis Bcc: pirate@ailleurs.example X-Autre: 1", message.subject)
        assertNull(message.getHeader("Bcc")); assertNull(message.getHeader("X-Autre"))
    }

    @Test fun `seuls des identifiants de mail bien formés rattachent à la conversation`() {
        val message = lettre(reponseA = "<b@serveur.example>", references = listOf("<a@serveur.example>", "n'importe quoi\r\nBcc: pirate@ailleurs.example", "<b@serveur.example>"))
        assertEquals("<b@serveur.example>", message.getHeader("In-Reply-To").single())
        assertEquals("<a@serveur.example> <b@serveur.example>", message.getHeader("References").single())
        assertNull(message.getHeader("Bcc"))
        // Sans identifiant lisible du mail d'origine, le brouillon part sans rattachement plutôt qu'avec un en-tête douteux.
        val seul = lettre(reponseA = "pas un identifiant", references = listOf("<a@serveur.example>"))
        assertNull(seul.getHeader("In-Reply-To")); assertNull(seul.getHeader("References"))
    }

    @Test fun `un destinataire mal formé est refusé`() {
        assertFalse(runCatching { Lettre("camille@exemple.fr", "contact@cabinet.example, pirate@ailleurs.example", "Objet", "Texte").message() }.isSuccess)
        assertFalse(runCatching { Lettre("camille@exemple.fr", "pas une adresse", "Objet", "Texte").message() }.isSuccess)
    }

    @Test fun `le dossier des brouillons vient du choix de l'utilisateur, sinon de son rôle, jamais de son nom`() {
        val dossiers = listOf("Sent" to listOf("\\Sent"), "Drafts" to emptyList(), "INBOX.Brouillons" to listOf("\\HasNoChildren", "\\drafts"), "Projets" to emptyList())
        assertEquals("INBOX.Brouillons", Lettre.dossier(dossiers, null))
        assertEquals("Projets", Lettre.dossier(dossiers, "Projets"))
        // Le dossier choisi n'existe plus : retour au rôle.
        assertEquals("INBOX.Brouillons", Lettre.dossier(dossiers, "Disparu"))
        // Un dossier qui s'appelle « Drafts » sans le rôle n'est pas pris d'office.
        assertNull(Lettre.dossier(listOf("Drafts" to emptyList(), "Brouillons" to listOf("\\HasNoChildren")), null))
    }

    @Test fun `les pièces jointes suivent le texte, avec leur nom et leurs octets, sans en-tête glissé dans un nom`() {
        val photo = ByteArray(300) { it.toByte() }
        val message = Lettre(
            "camille@exemple.fr", "contact@cabinet.example", "Dossier", "Bonjour,\nCi-joint.", quand = 1_799_751_600_000,
            attaches = listOf(Attache("Devis signé.pdf", "application/pdf", FauxServeurMail.pdf(700)), Attache("../a\r\nBcc: pirate@ailleurs.example", "image/png\r\nX-Autre: 1", photo)),
        ).message()
        // Relu comme le fera l'app de mail : depuis les octets écrits.
        val relu = jakarta.mail.internet.MimeMessage(jakarta.mail.Session.getInstance(java.util.Properties()), java.io.ByteArrayOutputStream().also { message.writeTo(it) }.toByteArray().inputStream())
        assertNull(relu.getHeader("Bcc")); assertNull(relu.getHeader("X-Autre"))
        val parties = relu.content as jakarta.mail.Multipart
        assertEquals(3, parties.count)
        assertEquals("Bonjour,\r\nCi-joint.", parties.getBodyPart(0).content)
        val (pdf, autre) = listOf(parties.getBodyPart(1), parties.getBodyPart(2))
        assertEquals("Devis signé.pdf", jakarta.mail.internet.MimeUtility.decodeText(pdf.fileName))
        assertTrue(pdf.isMimeType("application/pdf")); assertEquals("attachment", pdf.disposition)
        assertEquals(FauxServeurMail.pdf(700).toList(), pdf.inputStream.readBytes().toList())
        assertEquals(photo.toList(), autre.inputStream.readBytes().toList())
        for (partie in listOf(pdf, autre)) {
            assertNull(partie.getHeader("Bcc")); assertNull(partie.getHeader("X-Autre"))
            assertFalse(partie.fileName.contains('/')); assertFalse(partie.fileName.contains('\n'))
        }
    }
}
