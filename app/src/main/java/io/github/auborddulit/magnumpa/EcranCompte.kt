package io.github.auborddulit.magnumpa

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit

/** Le compte Nextcloud. Maquettes : maquettes/04-etape-1-a-*.png, écrans 3 et 4. */
@Composable
fun EcranCompte(modele: CompteViewModel, bandeau: SnackbarHostState, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val f = modele.formulaire
    val focus = LocalFocusManager.current
    var visible by remember { mutableStateOf(false) }
    var confirmer by rememberSaveable { mutableStateOf(false) }
    val defilement = rememberScrollState()
    val souci = modele.souci
    // L'encadré arrive sous les champs : on descend jusqu'à lui, sinon le clavier le cacherait.
    LaunchedEffect(souci) { if (souci != null) defilement.animateScrollTo(defilement.maxValue) }

    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(R.string.compte_titre), onRetour)
            Column(Modifier.weight(1f).verticalScroll(defilement).padding(horizontal = 16.dp)) {
                Champ(
                    stringResource(R.string.compte_adresse), f.adresse, { modele.modifier(f.copy(adresse = it)) },
                    clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    exemple = stringResource(R.string.compte_adresse_exemple), actif = !modele.enCours,
                )
                Champ(
                    stringResource(R.string.compte_identifiant), f.identifiant, { modele.modifier(f.copy(identifiant = it)) },
                    clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    remplissage = ContentType.Username, actif = !modele.enCours,
                )
                Champ(
                    stringResource(R.string.compte_mot_de_passe), f.motDePasse, { modele.modifier(f.copy(motDePasse = it)) },
                    clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    transformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    remplissage = ContentType.Password, actif = !modele.enCours,
                    exemple = if (modele.serveur != null) stringResource(R.string.compte_mot_de_passe_garde) else null,
                    aide = stringResource(R.string.compte_mot_de_passe_aide),
                    fin = {
                        if (f.motDePasse.isNotEmpty()) {
                            TextButton(onClick = { visible = !visible }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(stringResource(if (visible) R.string.compte_masquer else R.string.compte_afficher), color = c.accent)
                            }
                        }
                    },
                )
                if (souci != null) {
                    val (titre, texte) = when (souci) {
                        is Souci.Saisie -> textes(souci.champ)
                        is Souci.Serveur -> textes(souci.panne)
                    }
                    Encadre(
                        stringResource(titre), stringResource(texte, f.adresse.trim()), stringResource(R.string.compte_rien_enregistre),
                        Modifier.padding(top = 20.dp),
                    )
                }
                BoutonPrincipal(
                    stringResource(if (modele.enCours) R.string.compte_en_cours else R.string.compte_tester),
                    onClick = { focus.clearFocus(); visible = false; modele.enregistrerEtTester() },
                    actif = !modele.enCours, modifier = Modifier.padding(top = 20.dp),
                )
                Text(
                    stringResource(R.string.compte_chiffre), style = MaterialTheme.typography.bodySmall,
                    color = c.texteSecondaire, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                if (modele.serveur != null) {
                    TextButton(
                        onClick = { confirmer = true }, enabled = !modele.enCours,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.compte_oublier), color = c.erreur) }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (confirmer) {
        AlertDialog(
            onDismissRequest = { confirmer = false },
            title = { Text(stringResource(R.string.compte_oublier_question)) },
            text = { Text(stringResource(R.string.compte_oublier_effet)) },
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
