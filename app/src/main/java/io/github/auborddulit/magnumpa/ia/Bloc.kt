package io.github.auborddulit.magnumpa.ia

import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.liens.Liens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Le bloc de l'app à la fin de la note d'une tâche, entre deux repères. L'app n'écrit que là
 * (règle 4) : le texte de l'utilisateur, avant comme après, n'est jamais modifié.
 *
 *     --- Magnum P.A. ---
 *     Liens : contact@exemple.fr ; exemple.fr ; devis toiture
 *     Point du 12/01 : deux devis reçus, en attente de ton choix.
 *     Questions :
 *     1. Tu retiens l'offre A ou l'offre B ?
 *        > B
 *     --- fin Magnum P.A. ---
 */
object Bloc {
    const val DEBUT = "--- Magnum P.A. ---"
    const val FIN = "--- fin Magnum P.A. ---"
    private const val LIENS = "Liens :"
    private const val QUESTIONS = "Questions :"
    private const val POINT_MAX = 300

    /** Une note, découpée autour du bloc. */
    sealed interface Note {
        /** Ce que l'utilisateur a écrit, sans le bloc : c'est ce que l'IA lit. */
        val deLUtilisateur: String

        data class Sans(val texte: String) : Note { override val deLUtilisateur get() = texte.trim() }
        data class Avec(val avant: String, val lignes: List<String>, val apres: String) : Note {
            override val deLUtilisateur get() = listOf(avant.trim(), apres.trim()).filter { it.isNotEmpty() }.joinToString("\n\n")
        }
        /** Un repère sans l'autre, dans le désordre ou en double : l'app n'écrit plus dans cette note, et le signale. */
        data class Abimee(val texte: String) : Note { override val deLUtilisateur get() = texte.trim() }
    }

    /**
     * Découpe la note autour du bloc. [Note.Avec.avant] et [Note.Avec.apres] sont le texte de
     * l'utilisateur, au caractère près : remis bout à bout autour d'un bloc, ils redonnent la note.
     */
    fun lire(note: String): Note {
        // Chaque ligne avec l'endroit où elle commence et où elle finit, retour à la ligne exclu.
        val lignes = mutableListOf<Triple<Int, Int, String>>()
        var debut = 0
        while (true) {
            val fin = note.indexOf('\n', debut).let { if (it < 0) note.length else it }
            lignes += Triple(debut, fin, note.substring(debut, fin))
            if (fin == note.length) break
            debut = fin + 1
        }
        val debuts = lignes.filter { it.third.trim() == DEBUT }
        val fins = lignes.filter { it.third.trim() == FIN }
        if (debuts.isEmpty() && fins.isEmpty()) return Note.Sans(note)
        if (debuts.size != 1 || fins.size != 1 || fins[0].first < debuts[0].first) return Note.Abimee(note)
        return Note.Avec(
            avant = note.substring(0, debuts[0].first),
            lignes = lignes.filter { it.first > debuts[0].first && it.first < fins[0].first }.map { it.third.trimEnd('\r') },
            apres = note.substring(fins[0].second),
        )
    }

    /**
     * La note avec le bloc [contenu] à sa place : à la fin si elle n'en avait pas, sinon là où il
     * était. Tout le reste est rendu tel quel, au caractère près. Null si le bloc est abîmé, ou si
     * la note est déjà la bonne : il n'y a alors rien à écrire.
     */
    fun poser(note: String, contenu: List<String>): String? {
        val bloc = (listOf(DEBUT) + contenu + FIN).joinToString("\n")
        val nouvelle = when (val lue = lire(note)) {
            is Note.Abimee -> return null
            // Une ligne vide sépare le texte de l'utilisateur du bloc, sans rien retirer à ce texte.
            is Note.Sans -> note + (if (note.isEmpty() || note.endsWith("\n\n")) "" else if (note.endsWith("\n")) "\n" else "\n\n") + bloc
            is Note.Avec -> lue.avant + bloc + lue.apres
        }
        return nouvelle.takeIf { it != note }
    }

    /** Ce que l'app écrit dans son bloc : les liens, le dernier point, les questions du moment et leurs réponses. */
    fun composer(liens: Liens, avis: Avis?, zone: ZoneId = ZoneId.systemDefault()): List<String> = buildList {
        if (!liens.vide) add("$LIENS " + liens.tous.joinToString(" ; ") { it.texte })
        if (avis != null) {
            val jour = DateTimeFormatter.ofPattern("dd/MM").format(Instant.ofEpochMilli(avis.quand).atZone(zone))
            add("Point du $jour : " + uneLigne(avis.point).let { if (it.length > POINT_MAX) it.take(POINT_MAX - 1).trimEnd() + "…" else it })
            if (avis.questions.isNotEmpty()) {
                add(QUESTIONS)
                avis.questions.forEachIndexed { i, q ->
                    add("${i + 1}. " + uneLigne(q.question))
                    if (q.reponse != null) add("   > " + uneLigne(q.reponse))
                }
            }
        }
    }

    /** Un texte de l'IA ou de l'utilisateur, sur une seule ligne, et qui ne peut pas passer pour un repère. */
    private fun uneLigne(texte: String): String = texte.replace(Regex("\\s+"), " ").trim().replace("---", "—")

    /** Les liens recopiés dans le bloc : ils survivent ainsi à un changement de téléphone. */
    fun liens(lignes: List<String>): Liens {
        val ligne = lignes.firstOrNull { it.trim().startsWith(LIENS) } ?: return Liens()
        return ligne.trim().removePrefix(LIENS).split(';').mapNotNull { Lien.lire(it) }.fold(Liens()) { tous, lien -> tous + lien }
    }

    private val NUMERO = Regex("""^\s*(\d+)\.\s+(.+)$""")
    private val REPONSE = Regex("""^\s*>\s*(.+)$""")

    /**
     * Les réponses écrites dans le bloc, depuis Nextcloud ou une autre app : pour chaque question
     * (son texte, tel qu'il est dans le bloc), la réponse sur la ligne « > » qui la suit.
     */
    fun reponses(lignes: List<String>): Map<String, String> {
        val lues = LinkedHashMap<String, String>()
        var question: String? = null
        var dedans = false
        for (ligne in lignes) {
            if (ligne.trim() == QUESTIONS) { dedans = true; continue }
            if (!dedans) continue
            val numero = NUMERO.find(ligne)
            val reponse = REPONSE.find(ligne)
            when {
                numero != null -> question = numero.groupValues[2].trim()
                // Un « > » laissé vide n'est pas une réponse : la question attend toujours.
                reponse != null && question != null -> {
                    reponse.groupValues[1].trim().takeIf { it.isNotEmpty() }?.let { lues.putIfAbsent(question, it) }
                    question = null
                }
            }
        }
        return lues
    }

    /** Le texte d'une question tel qu'il est écrit dans le bloc : sert à reconnaître la réponse qui la suit. */
    fun telQuEcrit(question: String): String = uneLigne(question)
}
