package io.github.auborddulit.magnumpa

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Selecteur
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.mail.Securite

/** La boîte mail : à ajouter, ou déjà connectée. Maquettes : maquettes/06-etape-2-a-*.png, écran 3 ; maquettes/09-clarte-b-*.png, écran 8. */
@Composable
fun EcranBoite(modele: BoiteViewModel, bandeau: SnackbarHostState, onRetour: () -> Unit) {
    if (modele.adresse != null) BoiteConnectee(modele, bandeau, onRetour) else AjouterLaBoite(modele, bandeau, onRetour)
}

/** L'encadré d'un souci : un champ à corriger, ou une panne de la boîte. [garde] : ce qui reste intact. */
@Composable
private fun EncadreSouci(souci: SouciBoite, garde: String, connectee: Boolean = false) {
    val (titre, texte) = when (souci) {
        is SouciBoite.Saisie -> when (souci.champ) {
            SouciBoite.Champ.ADRESSE -> R.string.pb_champ to R.string.pbm_adresse
            SouciBoite.Champ.MOT_DE_PASSE -> R.string.pb_champ to R.string.pbm_mot_de_passe
            SouciBoite.Champ.SERVEUR -> R.string.pb_champ to R.string.pbm_serveur
            SouciBoite.Champ.PORT -> R.string.pb_champ to R.string.pbm_port
            SouciBoite.Champ.ENREGISTREMENT -> R.string.pb_enregistrement to R.string.pb_enregistrement_texte
        }
        // Le mot de passe enregistré ne marche plus : il n'y a rien à retaper ici, il faut ajouter la boîte de nouveau.
        is SouciBoite.Serveur -> if (connectee && souci.panne == PanneMail.IDENTIFIANTS_REFUSES) R.string.pbm_refusee to R.string.pbm_refusee_connectee else textes(souci.panne)
    }
    Encadre(stringResource(titre), stringResource(texte), garde, Modifier.padding(top = 20.dp))
}

/** Trois champs suffisent ; le reste se devine et se corrige dans « Réglages avancés ». */
@Composable
private fun AjouterLaBoite(modele: BoiteViewModel, bandeau: SnackbarHostState, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val f = modele.formulaire
    val focus = LocalFocusManager.current
    var visible by remember { mutableStateOf(false) }
    var avances by rememberSaveable { mutableStateOf(false) }
    val souci = modele.souci
    val actif = !modele.enCours
    // Un souci de port se corrige dans les réglages avancés : ils s'ouvrent pour le montrer.
    LaunchedEffect(souci) { if (souci == SouciBoite.Saisie(SouciBoite.Champ.PORT)) avances = true }
    fun valider() { focus.clearFocus(); visible = false; modele.enregistrerEtTester() }

    Cadre(stringResource(R.string.boite_titre), bandeau, onRetour, souci) {
        Champ(
            stringResource(R.string.boite_adresse), f.adresse, { modele.modifier(f.copy(adresse = it)) },
            clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            remplissage = ContentType.EmailAddress, exemple = stringResource(R.string.boite_adresse_exemple), actif = actif,
        )
        Champ(
            stringResource(R.string.boite_mot_de_passe), f.motDePasse, { modele.modifier(f.copy(motDePasse = it)) },
            clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
            transformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            remplissage = ContentType.Password, actif = actif,
            fin = {
                if (f.motDePasse.isNotEmpty()) {
                    TextButton(onClick = { visible = !visible }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(if (visible) R.string.compte_masquer else R.string.compte_afficher), color = c.accent)
                    }
                }
            },
        )
        Champ(
            stringResource(R.string.boite_serveur), f.serveur, { modele.modifier(f.copy(serveur = it)) },
            clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { valider() }),
            exemple = stringResource(R.string.boite_serveur_exemple), actif = actif,
            aide = stringResource(R.string.boite_serveur_aide),
        )
        Carte(Modifier.padding(top = 16.dp), interieur = PaddingValues(0.dp), espacement = 0.dp) {
            LigneReglage(
                stringResource(R.string.boite_avances), sousTitre = stringResource(R.string.boite_avances_aide),
                valeur = stringResource(R.string.boite_securite_et_port, f.securite.libelle, f.port.trim()),
                onClick = { avances = !avances }, chevron = !avances,
            )
        }
        if (avances) {
            Champ(
                stringResource(R.string.compte_identifiant), f.identifiant, { modele.modifier(f.copy(identifiant = it)) },
                clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                remplissage = ContentType.Username, actif = actif, aide = stringResource(R.string.boite_identifiant_aide),
            )
            TitreSection(stringResource(R.string.boite_securite))
            Carte { Selecteur(Securite.entries.map { it to it.libelle }, f.securite, onChoix = { if (actif) modele.choisirSecurite(it) }) }
            Aide(stringResource(R.string.boite_securite_aide), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
            Champ(
                stringResource(R.string.boite_port), f.port, { modele.modifier(f.copy(port = it.filter(Char::isDigit).take(5))) },
                clavier = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                actions = KeyboardActions(onDone = { valider() }), actif = actif,
            )
        }
        if (souci != null) EncadreSouci(souci, stringResource(R.string.compte_rien_enregistre))
        BoutonPrincipal(
            stringResource(if (modele.enCours) R.string.compte_en_cours else R.string.compte_tester),
            onClick = ::valider, actif = actif, modifier = Modifier.padding(top = 20.dp),
        )
        Text(
            stringResource(R.string.compte_chiffre), style = MaterialTheme.typography.bodySmall,
            color = c.texteSecondaire, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        Text(
            stringResource(R.string.boite_lecture_seule), style = MaterialTheme.typography.bodySmall,
            color = c.texteSecondaire, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp),
        )
    }
}

@Composable
private fun BoiteConnectee(modele: BoiteViewModel, bandeau: SnackbarHostState, onRetour: () -> Unit) {
    val c = Kit.couleurs
    var confirmer by rememberSaveable { mutableStateOf(false) }
    var choisir by rememberSaveable { mutableStateOf(false) }
    var choisirBrouillons by rememberSaveable { mutableStateOf(false) }
    var voirDossiers by rememberSaveable { mutableStateOf(false) }
    val contexte = LocalContext.current
    val vue = modele.vue
    LaunchedEffect(Unit) { modele.regarder() }
    val souci = modele.souci
    val envoyes = modele.envoyes
    val brouillons = modele.brouillons
    val dossiers = modele.dossiers
    Cadre(stringResource(R.string.boite_titre), bandeau, onRetour, souci) {
        when {
            modele.enCours -> CarteEtat(Ton.DOUX, null, stringResource(R.string.boite_je_regarde), stringResource(R.string.boite_je_regarde_texte))
            souci != null -> EncadreSouci(souci, stringResource(R.string.boite_garde), connectee = true)
            vue != null -> CarteEtat(Ton.DOUX, KitIcones.Fait, stringResource(R.string.boite_tout_marche), stringResource(R.string.boite_essayee, quandLu(contexte, vue.quand)))
        }
        if (vue != null) {
            TitreSection(stringResource(R.string.boite_ce_que_je_vois))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneValeur(stringResource(R.string.boite_mails_de, nomDeLaPeriode(vue.jours)), vue.mails.toString())
                Separateur()
                LigneValeur(stringResource(R.string.boite_dossiers_regardes), vue.dossiers.size.toString(), onClick = { voirDossiers = true })
                Separateur()
                LigneValeur(stringResource(R.string.boite_dernier_mail), if (vue.dernier == 0L) stringResource(R.string.boite_aucun) else jourEtHeure(contexte, vue.dernier))
            }
            Aide(stringResource(R.string.boite_jamais), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
        }

        TitreSection(stringResource(R.string.compte))
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            LigneValeur(stringResource(R.string.compte_ligne_adresse), modele.adresse.orEmpty())
            Separateur()
            LigneValeur(stringResource(R.string.boite_ligne_serveur), modele.serveur.orEmpty())
            Separateur()
            LigneValeur(
                stringResource(R.string.boite_envoyes), envoyes.nom ?: stringResource(R.string.a_choisir),
                // Les dossiers de la boîte sont lus au premier besoin ; le panneau s'ouvre dès qu'ils sont là.
                onClick = { choisir = true; modele.chercherLesDossiers() },
            )
            Separateur()
            LigneValeur(
                stringResource(R.string.boite_brouillons), brouillons.nom ?: stringResource(R.string.a_choisir),
                onClick = { choisirBrouillons = true; modele.chercherLesDossiers() },
            )
        }
        Aide(
            stringResource(
                when {
                    envoyes.nom == null -> R.string.boite_envoyes_manque
                    envoyes.choisi == null -> R.string.boite_envoyes_trouve
                    else -> R.string.boite_envoyes_choisi
                },
            ),
            Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
        )
        Aide(
            stringResource(if (brouillons.nom == null) R.string.boite_brouillons_manque else R.string.boite_brouillons_aide),
            Modifier.padding(start = 10.dp, end = 10.dp, top = 6.dp),
        )
        Aide(stringResource(R.string.boite_chiffre), Modifier.padding(start = 10.dp, end = 10.dp, top = 6.dp))
        BoutonSecondaire(
            stringResource(if (modele.enCours) R.string.compte_en_cours else R.string.boite_tester_de_nouveau),
            onClick = { if (!modele.enCours) { choisir = false; choisirBrouillons = false; modele.tester() } }, modifier = Modifier.padding(top = 20.dp),
        )
        TextButton(
            onClick = { confirmer = true }, enabled = !modele.enCours,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp).heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.boite_oublier), color = c.erreur) }
    }

    // La lecture des dossiers a raté : l'encadré le dit, le panneau ne s'ouvre pas.
    LaunchedEffect(souci) { if (souci != null) { choisir = false; choisirBrouillons = false } }
    if (voirDossiers && vue != null) {
        Feuille(stringResource(R.string.boite_dossiers_regardes), stringResource(R.string.boite_dossiers_regardes_texte), { voirDossiers = false }) {
            Column {
                vue.dossiers.forEachIndexed { i, nom -> if (i > 0) Separateur(); LigneReglage(if (nom.equals("INBOX", true)) stringResource(R.string.boite_reception) else nom) }
            }
        }
    }
    if (choisirBrouillons && dossiers != null) {
        Panneau(
            stringResource(R.string.ou_ranger), stringResource(R.string.boite_brouillons_question),
            dossiers.map { nom -> Choix(nom, choisi = nom == brouillons.nom) { modele.choisirBrouillons(nom) } },
            note = stringResource(if (dossiers.isEmpty()) R.string.boite_envoyes_aucun else R.string.ou_ranger_note),
            onFermer = { choisirBrouillons = false },
        )
    }
    if (choisir && dossiers != null) {
        Panneau(
            stringResource(R.string.boite_envoyes), stringResource(R.string.boite_envoyes_question),
            dossiers.map { nom -> Choix(nom, choisi = nom == envoyes.nom) { modele.choisirEnvoyes(nom) } },
            note = stringResource(if (dossiers.isEmpty()) R.string.boite_envoyes_aucun else R.string.boite_envoyes_note),
            onFermer = { choisir = false },
        )
    }

    if (confirmer) {
        AlertDialog(
            onDismissRequest = { confirmer = false },
            title = { Text(stringResource(R.string.boite_oublier_question)) },
            text = { Text(stringResource(R.string.boite_oublier_effet)) },
            confirmButton = {
                TextButton(onClick = { confirmer = false; modele.oublier() }) {
                    Text(stringResource(R.string.compte_oublier_oui), color = c.erreur)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmer = false }) { Text(stringResource(R.string.compte_oublier_non)) }
            },
        )
    }
}
