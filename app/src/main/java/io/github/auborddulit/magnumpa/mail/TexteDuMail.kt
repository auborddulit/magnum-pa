package io.github.auborddulit.magnumpa.mail

import jakarta.mail.Part
import jakarta.mail.internet.ContentType
import jakarta.mail.internet.MimeMultipart
import jakarta.mail.internet.MimeUtility
import jakarta.mail.internet.ParseException
import java.nio.charset.Charset

/**
 * Sort le texte d'un mail et la liste de ses pièces jointes. Le contenu vient d'inconnus : tout est
 * borné (profondeur, taille), rien n'est exécuté, et aucune pièce jointe n'est téléchargée ici.
 * Repris de John McClean, avec les retours à la ligne gardés pour lire une conversation.
 */
internal object TexteDuMail {
    private const val PROFONDEUR_MAX = 8
    private const val OCTETS_MAX = 256 * 1024
    private const val PIECES_MAX = 20
    /** Sous cette taille, une image sans la mention « pièce jointe » est un logo de signature. */
    private const val IMAGE_MIN = 100 * 1024

    /** Le texte de [part], avec ses paragraphes, en [longueur] caractères au plus. */
    fun texte(part: Part, longueur: Int): String = couper(enLignes(chercher(part, 0)), longueur)

    private fun chercher(part: Part, profondeur: Int): String {
        if (profondeur > PROFONDEUR_MAX || part.disposition.equals(Part.ATTACHMENT, ignoreCase = true)) return ""
        return when {
            part.isMimeType("multipart/*") -> {
                val parties = parties(part)
                // Deux versions du même message : la version sans mise en forme d'abord.
                val ordre = if (part.isMimeType("multipart/alternative")) parties.sortedByDescending { it.isMimeType("text/plain") } else parties
                ordre.firstNotNullOfOrNull { p -> chercher(p, profondeur + 1).takeIf { it.isNotBlank() } }.orEmpty()
            }
            part.isMimeType("text/html") -> sansBalises(lire(part))
            part.isMimeType("text/plain") -> lire(part)
            else -> ""
        }
    }

    private fun parties(part: Part): List<Part> {
        val morceaux = MimeMultipart(part.dataHandler.dataSource)
        return List(minOf(morceaux.count, 50)) { morceaux.getBodyPart(it) }
    }

    /** Les PDF et les photos joints au mail, d'après son plan : rien n'est téléchargé. */
    fun pieces(part: Part): List<Piece> = mutableListOf<Piece>().also { lister(part, "", 0, it) }

    private fun lister(part: Part, chemin: String, profondeur: Int, trouvees: MutableList<Piece>) {
        if (profondeur > PROFONDEUR_MAX || trouvees.size >= PIECES_MAX) return
        if (part.isMimeType("multipart/*")) {
            parties(part).forEachIndexed { i, p -> lister(p, if (chemin.isEmpty()) "$i" else "$chemin.$i", profondeur + 1, trouvees) }
            return
        }
        val nom = couper(EnTetes.texte(part.fileName).replace('/', ' ').replace('\\', ' ').trim(), 150)
        val type = type(part, nom) ?: return
        val jointe = part.disposition.equals(Part.ATTACHMENT, ignoreCase = true)
        val taille = part.size.coerceAtLeast(0)
        if (type.startsWith("image/") && (nom.isEmpty() || (!jointe && taille < IMAGE_MIN))) return
        if (trouvees.size < PIECES_MAX) trouvees += Piece(nom.ifEmpty { "document.pdf" }, type, taille, chemin)
    }

    /** « application/pdf » ou « image/… » ; null pour tout le reste, qui n'intéresse pas l'app. */
    private fun type(part: Part, nom: String): String? {
        val annonce = try { ContentType(part.contentType).baseType.lowercase() } catch (_: ParseException) { "" }
        val fin = nom.substringAfterLast('.', "").lowercase()
        return when {
            annonce == "application/pdf" || fin == "pdf" && annonce in VAGUES -> "application/pdf"
            annonce in IMAGES -> annonce
            annonce in VAGUES -> EXTENSIONS[fin]
            else -> null
        }
    }

    private val VAGUES = setOf("application/octet-stream", "application/x-pdf", "binary/octet-stream", "")
    private val IMAGES = setOf("image/jpeg", "image/png", "image/webp", "image/heic", "image/heif", "image/tiff")
    private val EXTENSIONS = mapOf("jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "webp" to "image/webp", "heic" to "image/heic")

    /** La partie du mail désignée par [chemin], ou null si le mail n'a plus cette forme. */
    fun partie(part: Part, chemin: String): Part? {
        var ici = part
        if (chemin.isEmpty()) return ici.takeUnless { it.isMimeType("multipart/*") }
        for (numero in chemin.split('.').take(PROFONDEUR_MAX + 1)) {
            if (!ici.isMimeType("multipart/*")) return null
            ici = parties(ici).getOrNull(numero.toIntOrNull() ?: return null) ?: return null
        }
        return ici.takeUnless { it.isMimeType("multipart/*") }
    }

    /** Les octets de [part], ou null s'il y en a plus de [max] : une pièce trop grosse n'est jamais tronquée. */
    fun octets(part: Part, max: Int): ByteArray? = part.inputStream.use { entree ->
        val sortie = java.io.ByteArrayOutputStream()
        val tampon = ByteArray(64 * 1024)
        while (true) {
            val n = entree.read(tampon)
            if (n < 0) break
            if (sortie.size() + n > max) return null
            sortie.write(tampon, 0, n)
        }
        sortie.toByteArray()
    }

    private fun lire(part: Part): String {
        val octets = part.inputStream.use { entree ->
            val tampon = ByteArray(OCTETS_MAX)
            var lus = 0
            while (lus < tampon.size) {
                val n = entree.read(tampon, lus, tampon.size - lus)
                if (n < 0) break
                lus += n
            }
            tampon.copyOf(lus)
        }
        alphabet(part)?.let { return String(octets, it) }
        // Alphabet absent ou inconnu : UTF-8, sinon l'ancien alphabet de Windows.
        val utf8 = octets.toString(Charsets.UTF_8)
        return if ('\uFFFD' in utf8.dropLast(1)) String(octets, Charset.forName("windows-1252")) else utf8
    }

    private fun alphabet(part: Part): Charset? = try {
        ContentType(part.contentType).getParameter("charset")
            ?.let { Charset.forName(MimeUtility.javaCharset(it)) }
            ?.takeIf { it != Charsets.US_ASCII }
    } catch (_: ParseException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Enlève les balises, en une seule lecture : un mail piégé ne peut pas la ralentir. Les paragraphes deviennent des lignes. */
    fun sansBalises(html: String): String {
        val texte = StringBuilder()
        var i = 0
        while (i < html.length) {
            when {
                html.startsWith("<!--", i) -> i = apres(html, "-->", i + 4)
                html[i] == '<' -> {
                    val cache = CACHES.firstOrNull { html.startsWith(it, i + 1, ignoreCase = true) }
                    val fin = apres(html, ">", i)
                    texte.append(if (LIGNES.any { html.startsWith(it, i + 1, ignoreCase = true) }) '\n' else ' ')
                    // Le contenu de <style>, <script>, <head>… n'est pas du texte à lire.
                    i = if (cache != null) apres(html, ">", apres(html, "</$cache", fin)) else fin
                }
                html[i] == '&' -> {
                    val fin = html.indexOf(';', i).takeIf { it in i + 2..i + 10 }
                    val signe = fin?.let { signe(html.substring(i + 1, it)) }
                    if (signe != null) { texte.append(signe); i = fin + 1 } else { texte.append('&'); i++ }
                }
                // Dans une page, un retour à la ligne n'est qu'un blanc.
                html[i] == '\n' || html[i] == '\r' -> { texte.append(' '); i++ }
                else -> texte.append(html[i++])
            }
        }
        return texte.toString()
    }

    private val CACHES = listOf("style", "script", "title")
    private val LIGNES = listOf("br", "/p", "/div", "/tr", "/li", "/h1", "/h2", "/h3", "/h4", "/blockquote", "/table")

    private fun apres(html: String, repere: String, debut: Int): Int {
        val i = html.indexOf(repere, debut, ignoreCase = true)
        return if (i < 0) html.length else i + repere.length
    }

    private fun signe(nom: String): String? {
        if (nom[0] != '#') return SIGNES[nom]
        if (nom.length < 2) return null
        val code = if (nom[1] == 'x' || nom[1] == 'X') nom.drop(2).toIntOrNull(16) else nom.drop(1).toIntOrNull()
        return code?.takeIf { it in 1..0x10FFFF && it !in 0xD800..0xDFFF }?.let { String(Character.toChars(it)) }
    }

    private val SIGNES = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "rsquo" to "’", "lsquo" to "‘", "ldquo" to "“", "rdquo" to "”", "laquo" to "«", "raquo" to "»",
        "ndash" to "–", "mdash" to "—", "hellip" to "…", "euro" to "€", "deg" to "°", "middot" to "·", "bull" to "•",
        "eacute" to "é", "egrave" to "è", "ecirc" to "ê", "euml" to "ë", "agrave" to "à", "acirc" to "â",
        "ccedil" to "ç", "icirc" to "î", "iuml" to "ï", "ocirc" to "ô", "ugrave" to "ù", "ucirc" to "û", "oelig" to "œ",
        "Eacute" to "É", "Egrave" to "È", "Agrave" to "À", "Ccedil" to "Ç", "zwnj" to "", "zwj" to "", "shy" to "",
    )

    /**
     * Sur une seule ligne, sans caractère invisible : certains servent à cacher du texte ou à
     * l'afficher à l'envers.
     */
    fun nettoyer(texte: String): String {
        val propre = StringBuilder()
        for (c in texte) {
            when {
                c.isWhitespace() || c == '\u00A0' || Character.getType(c) == Character.CONTROL.toInt() ->
                    if (propre.isNotEmpty() && propre.last() != ' ') propre.append(' ')
                c == '\u034F' || Character.getType(c) == Character.FORMAT.toInt() -> Unit
                else -> propre.append(c)
            }
        }
        return propre.trim().toString()
    }

    /** Comme [nettoyer], mais ligne par ligne : les paragraphes restent, sans plus d'une ligne vide de suite. */
    fun enLignes(texte: String): String {
        val lignes = mutableListOf<String>()
        for (ligne in texte.lineSequence().map(::nettoyer)) {
            if (ligne.isNotEmpty() || lignes.lastOrNull()?.isNotEmpty() == true) lignes += ligne
        }
        return lignes.joinToString("\n").trim()
    }

    fun couper(texte: String, longueur: Int): String {
        if (texte.length <= longueur) return texte
        // Ne pas couper un émoji en deux.
        val fin = if (texte[longueur - 1].isHighSurrogate()) longueur - 1 else longueur
        return texte.substring(0, fin)
    }
}
