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
 * Les champs inconnus sont ignorés ici ; rien n'est réécrit à cette étape.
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
