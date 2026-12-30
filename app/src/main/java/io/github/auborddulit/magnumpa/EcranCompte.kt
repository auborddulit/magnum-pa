package io.github.auborddulit.magnumpa

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.nextcloud.Adresse
import io.github.auborddulit.magnumpa.nextcloud.Compte
import io.github.auborddulit.magnumpa.nextcloud.Panne

/**
 * Le compte Nextcloud. Maquettes : maquettes/05-connexion-*.png.
 * - Sans compte : l'adresse, puis « Se connecter » dans le navigateur (écrans 3, 4 et 4B).
 * - Pendant que l'utilisateur est dans le navigateur : l'attente (écran 3B).
 * - Avec un compte : ce qui est enregistré, « Tester la connexion » et « Oublier ce compte » (écran 3D).
 */
@Composable
fun EcranCompte(modele: CompteViewModel, bandeau: SnackbarHostState, onManuel: () -> Unit, onRetour: () -> Unit) {
    when {
        modele.attente != null -> Attente(modele, bandeau)
        modele.serveur != null -> Connecte(modele, bandeau, onRetour)
        else -> AdresseDuNextcloud(modele, bandeau, onManuel, onRetour)
    }
}

/** Le cadre commun : l'en-tête, puis le contenu qui défile. Un encadré qui arrive est amené à l'écran. */
@Composable
private fun Cadre(titre: String, bandeau: SnackbarHostState, onRetour: () -> Unit, souci: Souci?, contenu: @Composable ColumnScope.() -> Unit) {
    val defilement = rememberScrollState()
    // L'encadré arrive sous les champs : on descend jusqu'à lui, sinon le clavier le cacherait.
    LaunchedEffect(souci) { if (souci != null) defilement.animateScrollTo(defilement.maxValue) }
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(titre, onRetour)
            Column(Modifier.weight(1f).verticalScroll(defilement).padding(horizontal = 16.dp)) {
                contenu()
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** L'encadré d'un souci : un champ à corriger ou une panne du Nextcloud. [garde] : ce qui reste intact. */
@Composable
private fun EncadreSouci(souci: Souci, adresse: String, garde: String, connecte: Boolean = false) {
    val (titre, texte) = when (souci) {
        is Souci.Saisie -> textes(souci.champ)
        // L'accès enregistré ne marche plus : il n'y a rien à retaper ici, il faut se reconnecter.
        is Souci.Serveur -> if (connecte && souci.panne == Panne.IDENTIFIANTS_REFUSES) R.string.pb_refusee to R.string.pb_refusee_connecte else textes(souci.panne)
    }
    Encadre(stringResource(titre), stringResource(texte, adresse), garde, Modifier.padding(top = 20.dp))
}

@Composable
private fun AdresseDuNextcloud(modele: CompteViewModel, bandeau: SnackbarHostState, onManuel: () -> Unit, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val f = modele.formulaire
    val focus = LocalFocusManager.current
    val souci = modele.souci
    Cadre(stringResource(R.string.compte_titre), bandeau, onRetour, souci) {
        Champ(
            stringResource(R.string.compte_adresse), f.adresse, { modele.modifier(f.copy(adresse = it)) },
            clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            actions = KeyboardActions(onGo = { focus.clearFocus(); modele.connecter() }),
            exemple = stringResource(R.string.compte_adresse_exemple), actif = !modele.enCours,
            aide = stringResource(R.string.compte_adresse_aide),
        )
        if (souci != null) EncadreSouci(souci, f.adresse.trim(), stringResource(R.string.compte_rien_enregistre))
        BoutonPrincipal(
            stringResource(if (modele.enCours) R.string.compte_en_cours else R.string.compte_connecter),
            onClick = { focus.clearFocus(); modele.connecter() },
            actif = !modele.enCours, modifier = Modifier.padding(top = 20.dp),
        )
        if (souci == null) {
            Text(
                stringResource(R.string.compte_connecter_aide), style = MaterialTheme.typography.bodySmall,
                color = c.texteSecondaire, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 12.dp),
            )
        }
        TextButton(
            onClick = { focus.clearFocus(); if (modele.adresseBonne()) onManuel() }, enabled = !modele.enCours,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp).heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.compte_manuel_lien), color = c.accent, textAlign = TextAlign.Center) }
    }
}

/** Pendant que l'utilisateur se connecte dans le navigateur. La flèche de retour abandonne. */
@Composable
private fun Attente(modele: CompteViewModel, bandeau: SnackbarHostState) {
    val c = Kit.couleurs
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(R.string.attente_ecran), onRetour = modele::abandonner)
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(88.dp).clip(CircleShape).background(c.carte), contentAlignment = Alignment.Center) {
                    Icon(IconeNavigateur, contentDescription = null, tint = c.accent, modifier = Modifier.size(40.dp))
                }
                Text(
                    stringResource(R.string.attente_titre), style = MaterialTheme.typography.titleLarge, color = c.texte,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 22.dp).semantics { heading() },
                )
                Text(
                    stringResource(R.string.attente_texte), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp),
                )
                LinearProgressIndicator(
                    Modifier.padding(top = 26.dp).width(200.dp), color = c.accent, trackColor = c.separateur,
                )
                PetitBouton(
                    stringResource(R.string.attente_rouvrir), onClick = modele::rouvrir, actif = !modele.enCours,
                    modifier = Modifier.padding(top = 28.dp),
                )
                // Un peu plus de vide en bas : le bloc se lit mieux au-dessus du milieu de l'écran.
                Spacer(Modifier.weight(1.6f))
            }
        }
    }
}

@Composable
private fun Connecte(modele: CompteViewModel, bandeau: SnackbarHostState, onRetour: () -> Unit) {
    val c = Kit.couleurs
    var confirmer by rememberSaveable { mutableStateOf(false) }
    val souci = modele.souci
    Cadre(stringResource(R.string.compte_titre), bandeau, onRetour, souci) {
        TitreSection(stringResource(R.string.compte_connecte))
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            LigneValeur(stringResource(R.string.compte_ligne_adresse), modele.serveur.orEmpty())
            Separateur()
            LigneValeur(stringResource(R.string.compte_identifiant), modele.identifiant.orEmpty())
        }
        Aide(stringResource(R.string.compte_chiffre), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
        if (souci != null) EncadreSouci(souci, modele.serveur.orEmpty(), stringResource(R.string.compte_garde), connecte = true)
        PetitBouton(
            stringResource(if (modele.enCours) R.string.compte_en_cours else R.string.compte_tester_connexion),
            onClick = modele::tester, actif = !modele.enCours,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp),
        )
        TextButton(
            onClick = { confirmer = true }, enabled = !modele.enCours,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp).heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.compte_oublier), color = c.erreur) }
        Text(
            stringResource(R.string.compte_retirer), style = MaterialTheme.typography.bodySmall,
            color = c.texteSecondaire, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 6.dp),
        )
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

/**
 * La connexion manuelle, en secours : un identifiant et un mot de passe d'application créé à la main
 * dans Nextcloud, jamais le mot de passe du compte (règle 8). Maquette : écran 3C.
 */
@Composable
fun EcranManuel(modele: CompteViewModel, bandeau: SnackbarHostState, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val f = modele.formulaire
    val focus = LocalFocusManager.current
    var visible by remember { mutableStateOf(false) }
    val souci = modele.souci
    val serveur = (Compte.adresseNette(f.adresse) as? Adresse.Bonne)?.valeur?.removePrefix("https://") ?: f.adresse.trim()
    Cadre(stringResource(R.string.manuel_titre), bandeau, onRetour, souci) {
        Text(
            stringResource(R.string.manuel_pour, serveur), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire,
            modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp),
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
            aide = stringResource(R.string.compte_mot_de_passe_aide),
            fin = {
                if (f.motDePasse.isNotEmpty()) {
                    TextButton(onClick = { visible = !visible }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(if (visible) R.string.compte_masquer else R.string.compte_afficher), color = c.accent)
                    }
                }
            },
        )
        if (souci != null) EncadreSouci(souci, serveur, stringResource(R.string.compte_rien_enregistre))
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
    }
}
