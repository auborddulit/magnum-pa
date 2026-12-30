package io.github.auborddulit.magnumpa.nextcloud

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Une ligne d'un fichier iCalendar : « DUE;VALUE=DATE:20270115 ». */
internal class Propriete(val nom: String, val reglages: Map<String, String>, val valeur: String)

/** L'échéance d'une tâche, à l'heure du téléphone. [heure] est null pour une échéance au jour près. */
data class Echeance(val jour: LocalDate, val heure: LocalTime? = null)

/**
 * Lecture à la main des quelques champs utiles d'une tâche (VTODO) : pas de bibliothèque à ajouter.
 * Les champs inconnus sont ignorés à la lecture, et gardés tels quels à la réécriture de la note.
 */
internal object ICalendrier {

    /** Les tâches du fichier, chacune avec ses propres lignes (pas celles de ses rappels). */
    fun taches(fichier: String): List<List<Propriete>> {
        val taches = mutableListOf<List<Propriete>>()
        val pile = ArrayDeque<String>()
        var courante: MutableList<Propriete>? = null
        // Une longue ligne est coupée par le serveur : la suite commence par un blanc.
        for (ligne in fichier.replace(Regex("\r?\n[ \t]"), "").lineSequence()) {
            val p = propriete(ligne) ?: continue
            when (p.nom) {
                "BEGIN" -> {
                    pile.addLast(p.valeur.uppercase())
                    if (pile.last() == "VTODO" && pile.size == 2) courante = mutableListOf()
                }
                "END" -> {
                    if (pile.lastOrNull() == "VTODO" && pile.size == 2) courante?.let { taches += it }.also { courante = null }
                    pile.removeLastOrNull()
                }
                else -> if (pile.lastOrNull() == "VTODO" && pile.size == 2) courante?.add(p)
            }
        }
        return taches
    }

    /** Une tâche qui se répète a plusieurs fiches : la première sans date de répétition est la principale. */
    fun <T> principale(toutes: List<T>, lignes: (T) -> List<Propriete>): T? =
        toutes.firstOrNull { fiche -> lignes(fiche).none { it.nom == "RECURRENCE-ID" } } ?: toutes.firstOrNull()

    /** La note de la tâche du fichier, telle qu'elle est écrite. Null s'il n'y a pas de tâche à faire dans ce fichier. */
    fun note(fichier: String): String? {
        val lignes = principale(taches(fichier)) { it } ?: return null
        val etat = lignes.firstOrNull { it.nom == "STATUS" }?.valeur?.trim()?.uppercase()
        if (etat == "COMPLETED" || etat == "CANCELLED" || lignes.any { it.nom == "COMPLETED" }) return null
        return lignes.firstOrNull { it.nom == "DESCRIPTION" }?.let { texte(it.valeur) }.orEmpty()
    }

    /**
     * Le fichier avec une nouvelle note pour sa tâche principale. Seule la ligne de la note change
     * (et la date de dernière modification, si le fichier en a une) : tout le reste, champs inconnus
     * compris, est rendu tel quel. Null si le fichier n'a pas de tâche.
     */
    fun avecNote(fichier: String, note: String, maintenant: java.time.Instant): String? {
        val retour = if ("\r\n" in fichier) "\r\n" else "\n"
        val physiques = fichier.split("\n").map { it.trimEnd('\r') }
        // Les lignes logiques : chacune avec ses lignes physiques, une longue ligne étant coupée par le serveur.
        class Logique(val debut: Int, var fin: Int, val texte: StringBuilder)
        val logiques = mutableListOf<Logique>()
        physiques.forEachIndexed { i, ligne ->
            val suite = ligne.startsWith(" ") || ligne.startsWith("\t")
            if (suite && logiques.isNotEmpty()) logiques.last().apply { fin = i + 1; texte.append(ligne.drop(1)) }
            else logiques += Logique(i, i + 1, StringBuilder(ligne))
        }
        // Chaque tâche du fichier : où elle commence et finit, parmi les lignes logiques.
        val fiches = mutableListOf<IntRange>()
        val pile = ArrayDeque<String>()
        var debut = -1
        logiques.forEachIndexed { i, logique ->
            val p = propriete(logique.texte.toString()) ?: return@forEachIndexed
            if (p.nom == "BEGIN") {
                pile.addLast(p.valeur.uppercase())
                if (pile.last() == "VTODO" && pile.size == 2) debut = i
            } else if (p.nom == "END") {
                if (pile.lastOrNull() == "VTODO" && pile.size == 2 && debut >= 0) fiches += debut..i
                pile.removeLastOrNull()
            }
        }
        fun directes(fiche: IntRange): List<Pair<Int, Propriete>> {
            val trouvees = mutableListOf<Pair<Int, Propriete>>()
            var profondeur = 0
            for (i in fiche.first + 1 until fiche.last) {
                val p = propriete(logiques[i].texte.toString()) ?: continue
                when {
                    p.nom == "BEGIN" -> profondeur++
                    p.nom == "END" -> profondeur--
                    profondeur == 0 -> trouvees += i to p
                }
            }
            return trouvees
        }
        val fiche = principale(fiches) { f -> directes(f).map { it.second } } ?: return null
        val lignes = directes(fiche)
        val anciennes = lignes.filter { it.second.nom == "DESCRIPTION" }.map { it.first }
        val modifiee = lignes.firstOrNull { it.second.nom == "LAST-MODIFIED" }?.first
        // Le nom de la ligne et ses réglages sont gardés ; seul le texte change.
        val entete = anciennes.firstOrNull()?.let { logiques[it].texte.toString() }?.let { ancienne -> ancienne.substring(0, finDuNom(ancienne)) } ?: "DESCRIPTION"
        val nouvelle = plier("$entete:" + echapper(note))
        val sortie = mutableListOf<String>()
        logiques.forEachIndexed { i, logique ->
            when {
                i == anciennes.firstOrNull() -> sortie += nouvelle
                i in anciennes -> Unit
                i == modifiee -> sortie += "LAST-MODIFIED:" + INSTANT.format(maintenant.atOffset(ZoneOffset.UTC)) + "Z"
                else -> {
                    // Sans note jusqu'ici : elle se pose juste avant la fin de la tâche.
                    if (anciennes.isEmpty() && i == fiche.last) sortie += nouvelle
                    sortie += physiques.subList(logique.debut, logique.fin)
                }
            }
        }
        return sortie.joinToString(retour)
    }

    /** Où finit le nom d'une ligne (réglages compris) : au premier « : » qui n'est pas entre guillemets. */
    private fun finDuNom(ligne: String): Int {
        var guillemets = false
        for ((i, c) in ligne.withIndex()) {
            if (c == '"') guillemets = !guillemets
            if (c == ':' && !guillemets) return i
        }
        return ligne.length
    }

    /** L'inverse de [texte] : un texte libre, écrit comme le veut le format. */
    fun echapper(texte: String): String = buildString {
        for (c in texte.replace("\r\n", "\n").replace("\r", "\n")) {
            when (c) {
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                ',' -> append("\\,")
                ';' -> append("\\;")
                else -> append(c)
            }
        }
    }

    /** Coupe une longue ligne comme le veut le format : 75 octets au plus, et la suite commence par un blanc. */
    fun plier(ligne: String): List<String> {
        val morceaux = mutableListOf<String>()
        val courant = StringBuilder()
        var octets = 0
        var i = 0
        while (i < ligne.length) {
            val point = ligne.codePointAt(i)
            val lettre = String(Character.toChars(point))
            val poids = lettre.toByteArray().size
            if (octets + poids > 75) {
                morceaux += courant.toString()
                courant.clear().append(' ')
                octets = 1
            }
            courant.append(lettre)
            octets += poids
            i += Character.charCount(point)
        }
        return morceaux + courant.toString()
    }

    private fun propriete(ligne: String): Propriete? {
        // Le nom s'arrête au premier « ; » ou « : ». Un « : » entre guillemets fait partie d'un réglage.
        var guillemets = false
        var fin = -1
        for ((i, c) in ligne.withIndex()) {
            if (c == '"') guillemets = !guillemets
            if (c == ':' && !guillemets) { fin = i; break }
        }
        if (fin <= 0) return null
        val morceaux = decouper(ligne.substring(0, fin))
        val reglages = morceaux.drop(1).mapNotNull { m ->
            val egal = m.indexOf('=')
            if (egal <= 0) null else m.substring(0, egal).uppercase() to m.substring(egal + 1).trim('"')
        }.toMap()
        return Propriete(morceaux.first().uppercase(), reglages, ligne.substring(fin + 1))
    }

    /** Coupe aux « ; » qui ne sont pas entre guillemets. */
    private fun decouper(texte: String): List<String> {
        val morceaux = mutableListOf<String>()
        val courant = StringBuilder()
        var guillemets = false
        for (c in texte) {
            if (c == '"') guillemets = !guillemets
            if (c == ';' && !guillemets) { morceaux += courant.toString(); courant.clear() } else courant.append(c)
        }
        return morceaux + courant.toString()
    }

    /** Le texte tel qu'il a été écrit : « \n » redevient un retour à la ligne, « \, » une virgule. */
    fun texte(valeur: String): String {
        val lu = StringBuilder()
        var i = 0
        while (i < valeur.length) {
            val c = valeur[i]
            if (c == '\\' && i + 1 < valeur.length) {
                lu.append(if (valeur[i + 1] == 'n' || valeur[i + 1] == 'N') '\n' else valeur[i + 1])
                i += 2
            } else {
                lu.append(c)
                i++
            }
        }
        return lu.toString()
    }

    private val JOUR = DateTimeFormatter.BASIC_ISO_DATE
    private val INSTANT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    /** L'échéance, ramenée à l'heure du téléphone ([zone]). Null si elle est illisible. */
    fun echeance(p: Propriete, zone: ZoneId): Echeance? = try {
        val valeur = p.valeur.trim()
        when {
            'T' !in valeur -> Echeance(LocalDate.parse(valeur, JOUR))
            valeur.endsWith("Z") -> LocalDateTime.parse(valeur.dropLast(1), INSTANT).atOffset(ZoneOffset.UTC).atZoneSameInstant(zone)
                .let { Echeance(it.toLocalDate(), it.toLocalTime()) }
            else -> {
                val locale = LocalDateTime.parse(valeur, INSTANT)
                // Un fuseau inconnu du téléphone : l'heure est gardée telle qu'elle est écrite.
                val origine = p.reglages["TZID"]?.let { try { ZoneId.of(it) } catch (_: DateTimeException) { null } }
                val ici = if (origine == null) locale else locale.atZone(origine).withZoneSameInstant(zone).toLocalDateTime()
                Echeance(ici.toLocalDate(), ici.toLocalTime())
            }
        }
    } catch (_: DateTimeParseException) {
        null
    }
}
