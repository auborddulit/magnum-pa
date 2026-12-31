package io.github.auborddulit.magnumpa

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneInterrupteur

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.kit.PiedDeVersion
import io.github.auborddulit.kit.BoiteDeconnexion
import io.github.auborddulit.kit.SectionApparence
import io.github.auborddulit.kit.SectionCompte
import io.github.auborddulit.kit.Selecteur
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.base.R as KitR

/** Les réglages, dans l'ordre du guide du kit (§ 7). Maquette : maquettes/04-etape-1-a-*.png, écran 2. */
@Composable
fun EcranReglages(
    serveur: String?,
    identifiant: String?,
    onDeconnecter: () -> Unit,
    liste: String?,
    /** L'adresse de la boîte mail, et son dossier des envoyés. */
    boite: String?,
    brouillons: String?,
    periode: Int,
    onPeriode: (Int) -> Unit,
    bandeau: SnackbarHostState,
    /** Ajouter le Nextcloud, tant qu'il n'y en a pas. */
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
    /** La recherche de contacts sur le Web : coupée au départ. */
    web: ReglagesWeb = ReglagesWeb(),
    /** Quand je passe tout seul, et si je préviens. */
    passages: ReglagesPassages = ReglagesPassages(),
    /** L'assistant : sa clé, son modèle, ses consignes, et ce qui borne ses passages. */
    ia: ReglagesIa = ReglagesIa(),
) {
    var choisirPeriode by rememberSaveable { mutableStateOf(false) }
    var choisirModele by rememberSaveable { mutableStateOf(false) }
    var choisirAppels by rememberSaveable { mutableStateOf(false) }
    var choisirRythme by rememberSaveable { mutableStateOf(false) }
    val contexte = LocalContext.current
    var choisirPages by rememberSaveable { mutableStateOf(false) }
    var choisirRecherches by rememberSaveable { mutableStateOf(false) }
    var choisirRequetes by rememberSaveable { mutableStateOf(false) }
    var quitterLeModeTest by rememberSaveable { mutableStateOf(false) }
    var seDeconnecter by rememberSaveable { mutableStateOf(false) }
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(KitR.string.kit_reglages), onRetour)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                if (serveur != null) SectionCompte(serveur, identifiant.orEmpty(), onDeconnecter = { seDeconnecter = true })
                TitreSection(stringResource(R.string.section_nextcloud))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    if (serveur == null) {
                        LigneValeur(stringResource(R.string.compte), stringResource(R.string.a_ajouter), onClick = onCompte)
                    } else {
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
                        LigneValeur(stringResource(R.string.boite_brouillons), brouillons ?: stringResource(R.string.a_choisir), onClick = onBoite)
                    }
                    Separateur()
                    LigneValeur(stringResource(R.string.periode), nomDeLaPeriode(periode), onClick = { choisirPeriode = true })
                }
                Aide(stringResource(R.string.periode_aide), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))

                TitreSection(stringResource(R.string.section_ia))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneValeur(stringResource(R.string.cle_titre), stringResource(if (ia.cle) R.string.cle_enregistree else R.string.a_ajouter), onClick = ia.onCle)
                    Separateur()
                    LigneValeur(stringResource(R.string.modele), nomDuModele(ia.modele), onClick = { choisirModele = true })
                    Separateur()
                    LigneValeur(stringResource(R.string.consignes), stringResource(if (ia.consignesPerso) R.string.consignes_perso else R.string.consignes_dorigine), onClick = ia.onConsignes)
                }

                TitreSection(stringResource(R.string.section_passages))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneInterrupteur(
                        stringResource(R.string.mode_test), ia.modeTest, { if (it) ia.onModeTest(true) else quitterLeModeTest = true },
                        sousTitre = stringResource(if (ia.modeTest) R.string.mode_test_oui else R.string.mode_test_non),
                    )
                    Separateur()
                    LigneValeur(stringResource(R.string.quand_je_passe), quandJePasse(contexte, passages.rythme, passages.jour, passages.heure), onClick = { choisirRythme = true })
                    Separateur()
                    LigneInterrupteur(stringResource(R.string.me_prevenir), passages.prevenir, passages.onPrevenir, sousTitre = stringResource(R.string.me_prevenir_texte))
                    Separateur()
                    LigneValeur(stringResource(R.string.appels_par_jour), stringResource(R.string.au_plus, ia.appelsParJour), onClick = { choisirAppels = true })
                    Separateur()
                    LigneValeur(stringResource(R.string.pages_par_tache), stringResource(R.string.au_plus, ia.pagesParTache), onClick = { choisirPages = true })
                }
                // Maquette : maquettes/08-etape-4-b-*.png, écran 7.
                val pied = listOfNotNull(
                    prochainPassage(contexte, passages.rythme, passages.jour, passages.heure),
                    if (ia.cle) pluralStringResource(R.plurals.appels_aujourdhui, ia.appels, ia.appels, ia.appelsParJour) else null,
                )
                if (pied.isNotEmpty()) Aide(pied.joinToString(" "), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
                // La recherche sur le Web passe par Claude : sans clé, elle n'a pas lieu d'être proposée.
                // Maquette : maquettes/08-etape-4-b-*.png, écran 7.
                if (ia.cle) {
                    TitreSection(stringResource(R.string.reglages_web))
                    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                        LigneInterrupteur(stringResource(R.string.web_interrupteur), web.actif, web.onActif, sousTitre = stringResource(R.string.web_interrupteur_texte))
                        if (web.actif) {
                            Separateur()
                            LigneValeur(stringResource(R.string.web_par_jour), stringResource(R.string.au_plus, web.parJour), onClick = { choisirRecherches = true })
                            Separateur()
                            LigneValeur(stringResource(R.string.web_requetes), stringResource(R.string.au_plus, web.requetes), onClick = { choisirRequetes = true })
                        }
                    }
                    if (web.actif) Aide(pluralStringResource(R.plurals.web_compte, web.faites, web.faites, web.parJour), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
                }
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

    if (seDeconnecter) {
        BoiteDeconnexion(
            stringResource(R.string.deconnexion_effet), onDeconnecter = { seDeconnecter = false; onDeconnecter() }, onAnnuler = { seDeconnecter = false },
        )
    }
    if (choisirRythme) PanneauRythme(passages) { choisirRythme = false }
    if (choisirModele) {
        Panneau(
            stringResource(R.string.modele), null,
            Modele.entries.map { modele -> Choix(nomDuModele(modele), aideDuModele(modele), choisi = modele == ia.modele) { ia.onModele(modele) } },
            note = stringResource(R.string.modele_note), onFermer = { choisirModele = false },
        )
    }
    if (choisirAppels) {
        Panneau(
            stringResource(R.string.appels_par_jour), stringResource(R.string.appels_question),
            Preferences.APPELS_CHOIX.map { n -> Choix(stringResource(R.string.appels_choix, n), choisi = n == ia.appelsParJour) { ia.onAppels(n) } },
            note = stringResource(R.string.appels_note), onFermer = { choisirAppels = false },
        )
    }
    if (choisirRecherches) {
        Panneau(
            stringResource(R.string.web_par_jour), stringResource(R.string.web_par_jour_question),
            Preferences.RECHERCHES_CHOIX.map { n -> Choix(pluralStringResource(R.plurals.web_n_recherches, n, n), choisi = n == web.parJour) { web.onParJour(n) } },
            note = stringResource(R.string.web_par_jour_note), onFermer = { choisirRecherches = false },
        )
    }
    if (choisirRequetes) {
        Panneau(
            stringResource(R.string.web_requetes), stringResource(R.string.web_requetes_question),
            Preferences.REQUETES_CHOIX.map { n -> Choix(pluralStringResource(R.plurals.notif_questions, n, n), choisi = n == web.requetes) { web.onRequetes(n) } },
            note = stringResource(R.string.web_requetes_note), onFermer = { choisirRequetes = false },
        )
    }
    if (choisirPages) {
        Panneau(
            stringResource(R.string.pages_par_tache), stringResource(R.string.pages_question),
            Preferences.PAGES_CHOIX.map { n -> Choix(stringResource(R.string.pages_choix, n), choisi = n == ia.pagesParTache) { ia.onPages(n) } },
            note = stringResource(R.string.pages_note), onFermer = { choisirPages = false },
        )
    }
    if (quitterLeModeTest) {
        val c = Kit.couleurs
        AlertDialog(
            onDismissRequest = { quitterLeModeTest = false },
            title = { Text(stringResource(R.string.quitter_mode_test)) },
            text = { Text(stringResource(R.string.quitter_mode_test_effet)) },
            confirmButton = { TextButton(onClick = { quitterLeModeTest = false; ia.onModeTest(false) }) { Text(stringResource(R.string.quitter_mode_test_oui), color = c.accent) } },
            dismissButton = { TextButton(onClick = { quitterLeModeTest = false }) { Text(stringResource(R.string.quitter_mode_test_non), color = c.texte) } },
            containerColor = c.fondFenetre, titleContentColor = c.texte, textContentColor = c.texte,
        )
    }
    if (choisirPeriode) {
        Panneau(
            stringResource(R.string.periode), stringResource(R.string.periode_question),
            Preferences.PERIODES.map { jours -> Choix(nomDeLaPeriode(jours), choisi = jours == periode) { onPeriode(jours) } },
            note = stringResource(R.string.periode_note), onFermer = { choisirPeriode = false },
        )
    }
}

/** Ce que les réglages montrent de l'assistant, et les gestes qui le changent. */
class ReglagesIa(
    val cle: Boolean = false, val modele: Modele = Modele.SONNET, val consignesPerso: Boolean = false,
    val modeTest: Boolean = true, val appelsParJour: Int = Preferences.APPELS, val pagesParTache: Int = Preferences.PAGES, val appels: Int = 0,
    val onCle: () -> Unit = {}, val onModele: (Modele) -> Unit = {}, val onConsignes: () -> Unit = {},
    val onModeTest: (Boolean) -> Unit = {}, val onAppels: (Int) -> Unit = {}, val onPages: (Int) -> Unit = {},
)

@Composable
fun nomDuModele(modele: Modele): String = stringResource(
    when (modele) {
        Modele.SONNET -> R.string.modele_sonnet
        Modele.HAIKU -> R.string.modele_haiku
        Modele.OPUS -> R.string.modele_opus
    },
)

@Composable
private fun aideDuModele(modele: Modele): String = stringResource(
    when (modele) {
        Modele.SONNET -> R.string.modele_sonnet_aide
        Modele.HAIKU -> R.string.modele_haiku_aide
        Modele.OPUS -> R.string.modele_opus_aide
    },
)

/** La recherche sur le Web, telle que les réglages la montrent : allumée ou non, ses limites, et combien ont été faites aujourd'hui. */
class ReglagesWeb(
    val actif: Boolean = false, val parJour: Int = Preferences.RECHERCHES, val requetes: Int = Preferences.REQUETES, val faites: Int = 0,
    val onActif: (Boolean) -> Unit = {}, val onParJour: (Int) -> Unit = {}, val onRequetes: (Int) -> Unit = {},
)
