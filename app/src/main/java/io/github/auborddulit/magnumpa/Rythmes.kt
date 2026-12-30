package io.github.auborddulit.magnumpa

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.passage.Passages
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.TextStyle

private fun langueDe(contexte: Context) = contexte.resources.configuration.locales[0]

/** « lundi ». */
fun nomDuJour(contexte: Context, jour: DayOfWeek): String = jour.getDisplayName(TextStyle.FULL, langueDe(contexte))

/** « Le lundi vers 12 h », « Chaque jour vers 12 h », « Seulement à la main » : le rythme, tel que les réglages le disent. */
fun quandJePasse(contexte: Context, rythme: Rythme, jour: DayOfWeek, heure: Int): String {
    val vers = heureCourte(contexte, LocalTime.of(heure, 0))
    return when (rythme) {
        Rythme.SEMAINE -> contexte.getString(R.string.passe_semaine, nomDuJour(contexte, jour), vers)
        Rythme.JOUR -> contexte.getString(R.string.passe_jour, vers)
        Rythme.MAIN -> contexte.getString(R.string.passe_main)
    }
}

/** « Prochain passage lundi vers 12 h. », ou « … demain vers 9 h. ». Null quand aucun passage n'est prévu. */
fun prochainPassage(contexte: Context, rythme: Rythme, jour: DayOfWeek, heure: Int, maintenant: ZonedDateTime = ZonedDateTime.now()): String? {
    val prochain = Passages.prochain(rythme, jour, heure, maintenant) ?: return null
    val quand = when (prochain.toLocalDate()) {
        maintenant.toLocalDate() -> contexte.getString(R.string.jour_aujourdhui)
        maintenant.toLocalDate().plusDays(1) -> contexte.getString(R.string.jour_demain)
        else -> nomDuJour(contexte, prochain.dayOfWeek)
    }
    return contexte.getString(R.string.prochain_passage, quand, heureCourte(contexte, LocalTime.of(heure, 0)))
}

/** Le rythme des passages et la notification, tels que les réglages les montrent, et les gestes qui les changent. */
class ReglagesPassages(
    val rythme: Rythme = Rythme.SEMAINE, val jour: DayOfWeek = DayOfWeek.MONDAY, val heure: Int = Preferences.HEURE, val prevenir: Boolean = false,
    val onRythme: (Rythme) -> Unit = {}, val onJour: (DayOfWeek) -> Unit = {}, val onHeure: (Int) -> Unit = {}, val onPrevenir: (Boolean) -> Unit = {},
)

/**
 * « Quand dois-je passer ? » : le rythme, puis le jour et l'heure à toucher. Chaque geste s'applique
 * tout de suite ; le panneau se referme en le tirant vers le bas.
 * Maquette : maquettes/08-etape-4-b-*.png, écran 8.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PanneauRythme(reglages: ReglagesPassages, onFermer: () -> Unit) {
    val contexte = LocalContext.current
    var autreHeure by rememberSaveable { mutableStateOf(false) }
    if (autreHeure) {
        Panneau(
            stringResource(R.string.vers_quelle_heure), null,
            (0..23).map { h -> Choix(heureCourte(contexte, LocalTime.of(h, 0)), choisi = h == reglages.heure) { reglages.onHeure(h) } },
            note = stringResource(R.string.heure_approx), onFermer = { autreHeure = false },
        )
        return
    }
    Feuille(stringResource(R.string.quand_passer), null, onFermer) {
        Column(Modifier.padding(top = 8.dp)) {
            listOf(Rythme.SEMAINE to R.string.chaque_semaine, Rythme.JOUR to R.string.chaque_jour, Rythme.MAIN to R.string.seulement_main).forEachIndexed { i, (rythme, nom) ->
                if (i > 0) Separateur()
                LigneDeChoix(Choix(stringResource(nom), choisi = rythme == reglages.rythme) {}) { reglages.onRythme(rythme) }
            }
        }
        if (reglages.rythme == Rythme.SEMAINE) {
            TitreSection(stringResource(R.string.le_jour), Modifier.padding(horizontal = 8.dp))
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DayOfWeek.entries.forEach { jour ->
                    val court = jour.getDisplayName(TextStyle.SHORT, langueDe(contexte)).trimEnd('.').replaceFirstChar { it.titlecase(langueDe(contexte)) }
                    Jeton(court, nomDuJour(contexte, jour), jour == reglages.jour) { reglages.onJour(jour) }
                }
            }
        }
        if (reglages.rythme != Rythme.MAIN) {
            TitreSection(stringResource(R.string.vers_quelle_heure), Modifier.padding(horizontal = 8.dp))
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // L'heure choisie avec « Autre… » s'ajoute aux heures proposées, à sa place.
                (Preferences.HEURES + reglages.heure).distinct().sorted().forEach { h ->
                    val texte = heureCourte(contexte, LocalTime.of(h, 0))
                    Jeton(texte, texte, h == reglages.heure) { reglages.onHeure(h) }
                }
                PetitBouton(stringResource(R.string.autre), { autreHeure = true })
            }
            Aide(stringResource(R.string.heure_approx), Modifier.padding(horizontal = 16.dp).padding(top = 12.dp))
        }
    }
}

/** Un choix parmi quelques-uns, à toucher : plein quand il est retenu. Il dit son nom entier et son état au lecteur d'écran. */
@Composable
private fun Jeton(texte: String, dit: String, choisi: Boolean, onClick: () -> Unit) {
    val etat = Modifier.semantics { contentDescription = dit; selected = choisi }
    if (choisi) PetitBoutonPlein(texte, onClick, etat) else PetitBouton(texte, onClick, etat)
}
