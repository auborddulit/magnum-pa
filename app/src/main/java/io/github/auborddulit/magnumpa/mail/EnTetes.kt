package io.github.auborddulit.magnumpa.mail

import jakarta.mail.internet.AddressException
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeUtility
import java.io.UnsupportedEncodingException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

/** Lit les en-têtes d'un mail, même mal écrits : ce qui ne se décode pas est montré tel quel. Repris de John McClean. */
internal object EnTetes {
    /** Le texte lisible d'un en-tête, sur une ligne. */
    fun texte(brut: String?): String {
        if (brut == null) return ""
        val entier = enUtf8(MimeUtility.unfold(brut))
        val decode = try { MimeUtility.decodeText(entier) } catch (_: UnsupportedEncodingException) { entier }
        return TexteDuMail.nettoyer(decode)
    }

    /** L'expéditeur : son nom affiché (à défaut, son adresse) et son adresse, vide si elle est illisible. */
    fun expediteur(brut: String?): Correspondant {
        if (brut == null) return Correspondant("", "")
        return personnes(listOf(brut), 1).firstOrNull() ?: Correspondant(TexteDuMail.couper(texte(brut), 200), "")
    }

    /** Les personnes nommées dans des en-têtes « À » ou « Copie », [combien] au plus. Les adresses illisibles sont sautées. */
    fun personnes(bruts: List<String>, combien: Int = 30): List<Correspondant> = bruts.asSequence().flatMap { brut ->
        try {
            InternetAddress.parseHeader(enUtf8(MimeUtility.unfold(brut)), false).asSequence()
        } catch (_: AddressException) {
            emptySequence()
        }
    }.mapNotNull { lu ->
        val adresse = TexteDuMail.nettoyer(lu.address.orEmpty()).lowercase()
        if ('@' !in adresse) return@mapNotNull null
        val nom = TexteDuMail.nettoyer(lu.personal.orEmpty()).ifEmpty { adresse }
        Correspondant(TexteDuMail.couper(nom, 200), TexteDuMail.couper(adresse, 320))
    }.distinctBy { it.adresse }.take(combien).toList()

    /** L'identifiant d'un mail (Message-ID), ou vide s'il n'en a pas ou s'il est démesuré. */
    fun identifiant(brut: String?): String = MimeUtility.unfold(brut.orEmpty()).trim().takeIf { it.length <= 500 }.orEmpty()

    /** Les identifiants cités par un mail (In-Reply-To, References) : ceux de la conversation qu'il continue. */
    fun identifiants(bruts: List<String>): List<String> =
        bruts.asSequence().flatMap { IDENTIFIANT.findAll(MimeUtility.unfold(it)).map(MatchResult::value) }
            .filter { it.length <= 500 }.distinct().take(50).toList()

    private val IDENTIFIANT = Regex("""<[^<>\s]+>""")

    /** Certains mails écrivent leurs accents sans les coder : la bibliothèque les lit alors de travers. */
    private fun enUtf8(texte: String): String {
        if (texte.all { it < '\u0080' } || texte.any { it > '\u00FF' }) return texte
        return try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(texte.toByteArray(Charsets.ISO_8859_1))).toString()
        } catch (_: CharacterCodingException) {
            texte
        }
    }
}
