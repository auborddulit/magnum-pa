package io.github.auborddulit.magnumpa.taches

import io.github.auborddulit.magnumpa.nextcloud.Echeance
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException
import org.json.JSONException
import org.json.JSONObject

/**
 * Une tâche non terminée de la liste suivie, telle qu'elle a été lue. L'app ne la modifie pas.
 * [cle] la désigne dans l'app sans rien dire d'elle ; [etiquette] est son repère de version sur le serveur.
 */
data class Tache(
    val cle: String,
    val adresse: String,
    val etiquette: String,
    val uid: String,
    val titre: String,
    val note: String,
    val echeance: Echeance?,
) {
    /** Jamais le contenu d'une tâche dans un message technique ou un journal. */
    override fun toString() = "Tache(…)"

    internal fun versJson(): JSONObject = JSONObject()
        .put("adresse", adresse).put("etiquette", etiquette).put("uid", uid).put("titre", titre).put("note", note)
        .putOpt("jour", echeance?.jour?.toString()).putOpt("heure", echeance?.heure?.toString())

    internal companion object {
        fun depuisJson(cle: String, o: JSONObject): Tache? = try {
            Tache(
                cle = cle, adresse = o.getString("adresse"), etiquette = o.getString("etiquette"), uid = o.getString("uid"),
                titre = o.getString("titre"), note = o.getString("note"),
                echeance = o.optString("jour").takeIf { it.isNotEmpty() }?.let { jour ->
                    Echeance(LocalDate.parse(jour), o.optString("heure").takeIf { it.isNotEmpty() }?.let(LocalTime::parse))
                },
            )
        } catch (_: JSONException) {
            null
        } catch (_: DateTimeParseException) {
            null
        }

        /** L'ordre de l'accueil : l'échéance la plus proche d'abord, puis les tâches sans échéance, par titre. */
        val ORDRE: Comparator<Tache> = compareBy<Tache, LocalDate?>(nullsLast()) { it.echeance?.jour }
            .thenBy(nullsFirst()) { it.echeance?.heure }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.titre }
            .thenBy { it.cle }
    }
}
