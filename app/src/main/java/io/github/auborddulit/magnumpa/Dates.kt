package io.github.auborddulit.magnumpa

import android.content.Context
import android.text.format.DateFormat
import io.github.auborddulit.magnumpa.nextcloud.Echeance
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun langue(contexte: Context): Locale = contexte.resources.configuration.locales[0]

/** « 18 h 40 » ou « 10 h » en français (guide du kit, § 9) ; ailleurs, l'heure comme le téléphone l'écrit. */
fun heureCourte(contexte: Context, heure: LocalTime): String {
    val langue = langue(contexte)
    if (langue.language == "fr") return if (heure.minute == 0) "${heure.hour}\u00A0h" else "${heure.hour}\u00A0h\u00A0%02d".format(heure.minute)
    val modele = DateFormat.getBestDateTimePattern(langue, if (DateFormat.is24HourFormat(contexte)) "Hm" else "hma")
    return DateTimeFormatter.ofPattern(modele, langue).format(heure)
}

/** « 15 janv. » cette année, « 15 janv. 2028 » sinon. */
fun jourCourt(contexte: Context, jour: LocalDate, aujourdhui: LocalDate = LocalDate.now()): String {
    val langue = langue(contexte)
    val modele = DateFormat.getBestDateTimePattern(langue, if (jour.year == aujourdhui.year) "dMMM" else "dMMMy")
    return DateTimeFormatter.ofPattern(modele, langue).format(jour)
}

/** « vendredi 15 janvier », avec l'année si ce n'est pas celle en cours, et l'heure si la tâche en a une. */
fun echeanceLongue(contexte: Context, echeance: Echeance, aujourdhui: LocalDate = LocalDate.now()): String {
    val langue = langue(contexte)
    val modele = DateFormat.getBestDateTimePattern(langue, if (echeance.jour.year == aujourdhui.year) "EEEEdMMMM" else "EEEEdMMMMy")
    val jour = DateTimeFormatter.ofPattern(modele, langue).format(echeance.jour)
    return echeance.heure?.let { contexte.getString(R.string.jour_et_heure, jour, heureCourte(contexte, it)) } ?: jour
}

/** Le texte de la pastille d'une tâche, et s'il s'agit d'un retard. */
fun echeanceCourte(contexte: Context, echeance: Echeance, aujourdhui: LocalDate = LocalDate.now()): Pair<String, Boolean> = when {
    echeance.jour < aujourdhui -> contexte.getString(R.string.echeance_retard, jourCourt(contexte, echeance.jour, aujourdhui)) to true
    echeance.jour == aujourdhui -> contexte.getString(R.string.echeance_aujourdhui) to false
    echeance.jour == aujourdhui.plusDays(1) -> contexte.getString(R.string.echeance_demain) to false
    else -> contexte.getString(R.string.echeance_pour, jourCourt(contexte, echeance.jour, aujourdhui)) to false
}

/** « à 10 h », « hier à 18 h 40 », « le 23 déc. à 9 h » : quand la liste a été lue. */
fun quandLu(contexte: Context, quand: Long, maintenant: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val moment = Instant.ofEpochMilli(quand).atZone(zone)
    val heure = heureCourte(contexte, moment.toLocalTime())
    return when (val jour = moment.toLocalDate()) {
        maintenant -> contexte.getString(R.string.lu_aujourdhui, heure)
        maintenant.minusDays(1) -> contexte.getString(R.string.lu_hier, heure)
        else -> contexte.getString(R.string.lu_jour, jourCourt(contexte, jour, maintenant), heure)
    }
}

/** Le jour d'un mail ou d'un fichier, en court : « aujourd'hui », « hier », « jeudi » dans la semaine, sinon « 4 janv. ». */
fun jourRecent(contexte: Context, quand: Long, aujourdhui: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val jour = Instant.ofEpochMilli(quand).atZone(zone).toLocalDate()
    return when {
        jour == aujourdhui -> contexte.getString(R.string.jour_aujourdhui)
        jour == aujourdhui.minusDays(1) -> contexte.getString(R.string.jour_hier)
        jour < aujourdhui && jour > aujourdhui.minusDays(7) -> DateTimeFormatter.ofPattern("EEEE", langue(contexte)).format(jour)
        else -> jourCourt(contexte, jour, aujourdhui)
    }
}

/** Le jour d'un mail, en entier : « lundi 4 janvier ». */
fun jourLong(contexte: Context, quand: Long, aujourdhui: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val langue = langue(contexte)
    val jour = Instant.ofEpochMilli(quand).atZone(zone).toLocalDate()
    val modele = DateFormat.getBestDateTimePattern(langue, if (jour.year == aujourdhui.year) "EEEEdMMMM" else "EEEEdMMMMy")
    return DateTimeFormatter.ofPattern(modele, langue).format(jour)
}

/** Après un nombre de mails : « aujourd'hui », « hier », « dernier jeudi » ou « dernier le 4 janv. ». */
fun dernierLe(contexte: Context, quand: Long, aujourdhui: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val jour = Instant.ofEpochMilli(quand).atZone(zone).toLocalDate()
    val texte = jourRecent(contexte, quand, aujourdhui, zone)
    return when {
        jour >= aujourdhui.minusDays(1) && jour <= aujourdhui -> texte
        jour < aujourdhui && jour > aujourdhui.minusDays(7) -> contexte.getString(R.string.dernier_jour, texte)
        else -> contexte.getString(R.string.dernier_date, texte)
    }
}
