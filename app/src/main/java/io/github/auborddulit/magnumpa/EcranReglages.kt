package io.github.auborddulit.magnumpa

import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.kit.Aide
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.kit.PiedDeVersion
import io.github.auborddulit.kit.SectionApparence
import io.github.auborddulit.kit.Selecteur
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.base.R as KitR

/** Les réglages, dans l'ordre du guide du kit (§ 7). Maquette : maquettes/04-etape-1-a-*.png, écran 2. */
@Composable
fun EcranReglages(
    serveur: String?,
    liste: String?,
    /** L'adresse de la boîte mail, et son dossier des envoyés. */
    boite: String?,
    envoyes: String?,
    periode: Int,
    onPeriode: (Int) -> Unit,
    bandeau: SnackbarHostState,
    onCompte: () -> Unit,
    onListe: () -> Unit,
    onBoite: () -> Unit,
    theme: ModeTheme,
    onTheme: (ModeTheme) -> Unit,
    accent: Accent,
    onAccent: (Accent) -> Unit,
    langue: String,
    onLangue: (String) -> Unit,
    onAPropos: () -> Unit,
    onRetour: () -> Unit,
) {
    var choisirPeriode by rememberSaveable { mutableStateOf(false) }
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(KitR.string.kit_reglages), onRetour)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                TitreSection(stringResource(R.string.section_nextcloud))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneValeur(stringResource(R.string.compte), serveur ?: stringResource(R.string.a_ajouter), onClick = onCompte)
                    if (serveur != null) {
                        Separateur()
                        LigneValeur(stringResource(R.string.liste_de_taches), liste ?: stringResource(R.string.a_choisir), onClick = onListe)
                        Separateur()
                        LigneValeur(stringResource(R.string.dossier_des_pdf), Fichiers.DOSSIER)
                    }
                }
                if (serveur != null) Aide(stringResource(R.string.dossier_des_pdf_aide), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))

                TitreSection(stringResource(R.string.section_boite))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneValeur(stringResource(R.string.compte), boite ?: stringResource(R.string.a_ajouter), onClick = onBoite)
                    if (boite != null) {
                        Separateur()
                        LigneValeur(stringResource(R.string.boite_envoyes), envoyes ?: stringResource(R.string.a_choisir), onClick = onBoite)
                    }
                    Separateur()
                    LigneValeur(stringResource(R.string.periode), nomDeLaPeriode(periode), onClick = { choisirPeriode = true })
                }
                Aide(stringResource(R.string.periode_aide), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
                SectionApparence(theme, onTheme, accent, onAccent)
                TitreSection(stringResource(KitR.string.kit_section_langue))
                Carte {
                    Selecteur(
                        listOf(
                            "" to stringResource(KitR.string.kit_langue_systeme),
                            "fr" to stringResource(R.string.langue_fr),
                            "en" to stringResource(R.string.langue_en),
                        ),
                        langue, onLangue,
                    )
                }
                TitreSection(stringResource(KitR.string.kit_section_l_appli))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneReglage(stringResource(KitR.string.kit_a_propos), onClick = onAPropos)
                }
                PiedDeVersion(stringResource(R.string.pied_de_version, BuildConfig.VERSION_NAME))
            }
        }
    }

    if (choisirPeriode) {
        Panneau(
            stringResource(R.string.periode), stringResource(R.string.periode_question),
            Preferences.PERIODES.map { jours -> Choix(nomDeLaPeriode(jours), choisi = jours == periode) { onPeriode(jours) } },
            note = stringResource(R.string.periode_note), onFermer = { choisirPeriode = false },
        )
    }
}
