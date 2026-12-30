package io.github.auborddulit.magnumpa

import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.ia.Consignes
import io.github.auborddulit.magnumpa.ia.PanneIa

/**
 * Avant d'ajouter la clé : ce qui sortira du téléphone, ce qui n'en sort pas et ce que ça coûte.
 * Rien n'est enregistré sans « J'ai compris, continuer ».
 * Maquette : maquettes/07-etape-3-a-*.png, écran 2.
 */
@Composable
fun EcranAccord(appels: Int, onContinuer: () -> Unit, onRetour: () -> Unit) {
    val c = Kit.couleurs
    Scaffold { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(R.string.accord_titre), onRetour)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                TitreSection(stringResource(R.string.accord_sort), Modifier.padding(top = 0.dp))
                Carte(espacement = 6.dp) {
                    Text(stringResource(R.string.accord_sort_texte), style = MaterialTheme.typography.bodyLarge, color = c.texte)
                    listOf(R.string.accord_sort_1, R.string.accord_sort_2, R.string.accord_sort_3).forEach {
                        Text(stringResource(R.string.puce_de_liste, stringResource(it)), style = MaterialTheme.typography.bodyLarge, color = c.texte)
                    }
                    Text(stringResource(R.string.accord_tiers), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire, modifier = Modifier.padding(top = 4.dp))
                }
                TitreSection(stringResource(R.string.accord_reste))
                Carte(espacement = 6.dp) {
                    Text(stringResource(R.string.accord_reste_1), style = MaterialTheme.typography.bodyLarge, color = c.texte)
                    Text(stringResource(R.string.accord_reste_2), style = MaterialTheme.typography.bodyLarge, color = c.texte)
                }
                TitreSection(stringResource(R.string.accord_cout))
                Carte(espacement = 6.dp) {
                    Text(stringResource(R.string.accord_cout_1), style = MaterialTheme.typography.bodyLarge, color = c.texte)
                    Text(stringResource(R.string.accord_cout_2, appels), style = MaterialTheme.typography.bodyLarge, color = c.texte)
                }
                BoutonPrincipal(stringResource(R.string.accord_continuer), onContinuer, Modifier.padding(top = 24.dp))
                Text(
                    stringResource(R.string.accord_sans_cle), style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp),
                )
            }
        }
    }
}

/**
 * La clé Claude : collée ici, testée sans rien dépenser, puis gardée chiffrée sur le téléphone.
 * Une clé enregistrée ne revient jamais à l'écran : on peut seulement la remplacer ou l'effacer.
 * Maquette : maquettes/07-etape-3-a-*.png, écran 3.
 */
@Composable
fun EcranCle(modele: IaViewModel, bandeau: SnackbarHostState, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    var effacer by rememberSaveable { mutableStateOf(false) }
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(R.string.cle_titre), onRetour)
            if (modele.enCours) {
                val dit = stringResource(R.string.cle_test_en_cours)
                LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = dit }, color = c.accent, trackColor = c.separateur)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                if (modele.enregistree) {
                    Carte(Modifier.padding(top = 8.dp), espacement = 4.dp) {
                        Text(stringResource(R.string.cle_enregistree_titre), style = MaterialTheme.typography.titleMedium, color = c.texte)
                        Aide(stringResource(R.string.cle_enregistree_texte))
                    }
                }
                Champ(
                    stringResource(if (modele.enregistree) R.string.cle_nouvelle else R.string.cle_champ), modele.saisie, modele::ecrire,
                    clavier = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
                    actions = KeyboardActions(onDone = { modele.enregistrerEtTester() }),
                    // La clé ne s'affiche pas en clair : elle peut être lue par-dessus l'épaule.
                    transformation = PasswordVisualTransformation(), exemple = "sk-ant-…", actif = !modele.enCours,
                    fin = {
                        val dit = stringResource(R.string.cle_coller_dit)
                        TextButton(
                            onClick = {
                                // Le presse-papiers n'est lu qu'à ce geste, jamais d'office.
                                val colle = contexte.getSystemService(ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
                                if (colle != null) modele.ecrire(colle.toString())
                            },
                            enabled = !modele.enCours, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = dit },
                        ) { Text(stringResource(R.string.cle_coller), color = c.accent, style = MaterialTheme.typography.labelLarge) }
                    },
                )
                Aide(stringResource(R.string.cle_ou), Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp))
                Aide(stringResource(R.string.cle_reste), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))

                when (val souci = modele.souci) {
                    null -> Unit
                    SouciCle.Vide -> Encadre(stringResource(R.string.pb_champ), stringResource(R.string.cle_vide), null, Modifier.padding(top = 16.dp))
                    SouciCle.Enregistrement -> Encadre(stringResource(R.string.pb_enregistrement), stringResource(R.string.cle_pas_gardee), null, Modifier.padding(top = 16.dp))
                    is SouciCle.Refus -> {
                        val (titre, texte) = if (souci.panne == PanneIa.CLE_REFUSEE) R.string.ia_cle_refusee to R.string.cle_refusee_texte else textes(souci.panne)
                        Encadre(stringResource(titre), stringResource(texte), stringResource(R.string.cle_rien_enregistre), Modifier.padding(top = 16.dp))
                    }
                }

                BoutonPrincipal(
                    stringResource(if (modele.enCours) R.string.cle_test_en_cours else R.string.compte_tester),
                    modele::enregistrerEtTester, Modifier.padding(top = 24.dp), actif = !modele.enCours,
                )
                Text(
                    stringResource(R.string.cle_test_gratuit), style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp),
                )
                if (modele.enregistree) BoutonSecondaire(stringResource(R.string.cle_effacer), { effacer = true }, Modifier.padding(top = 24.dp))
            }
        }
    }

    if (effacer) {
        AlertDialog(
            onDismissRequest = { effacer = false },
            title = { Text(stringResource(R.string.cle_effacer_question)) },
            text = { Text(stringResource(R.string.cle_effacer_effet)) },
            confirmButton = { TextButton(onClick = { effacer = false; modele.effacer() }) { Text(stringResource(R.string.cle_effacer_oui), color = c.erreur) } },
            dismissButton = { TextButton(onClick = { effacer = false }) { Text(stringResource(R.string.cle_effacer_non)) } },
            containerColor = c.fondFenetre, titleContentColor = c.texte, textContentColor = c.texte,
        )
    }
}

/**
 * Les consignes de l'utilisateur : son métier, son ton, sa signature. Elles s'ajoutent aux règles
 * fixes de l'app, sans pouvoir les changer.
 * Maquette : maquettes/07-etape-3-d-*.png, écran 13.
 */
@Composable
fun EcranConsignes(modele: IaViewModel, bandeau: SnackbarHostState, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val origine = stringResource(R.string.consignes_origine)
    var texte by rememberSaveable { mutableStateOf(modele.consignes ?: origine) }
    val champ = stringResource(R.string.consignes)
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(champ, onRetour)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Text(
                    stringResource(R.string.consignes_intro), style = MaterialTheme.typography.bodyLarge, color = c.texte,
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 12.dp),
                )
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.carte).border(2.dp, Color.Transparent, RoundedCornerShape(16.dp))) {
                    BasicTextField(
                        value = texte, onValueChange = { texte = it.take(Consignes.MAX) },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.texte, lineHeight = 24.sp), cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp).padding(16.dp).semantics { contentDescription = champ },
                    )
                }
                Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Aide(stringResource(R.string.consignes_compteur, texte.length, Consignes.MAX))
                    Aide(stringResource(R.string.consignes_restent))
                }
                BoutonPrincipal(stringResource(R.string.enregistrer), { modele.garderLesConsignes(texte, origine) }, Modifier.padding(top = 24.dp))
                // Remet le texte dans le champ, sans rien enregistrer : un geste de trop ne fait rien perdre.
                BoutonSecondaire(stringResource(R.string.consignes_remettre), { texte = origine }, Modifier.padding(top = 12.dp))
                Text(
                    stringResource(R.string.consignes_limites), style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp),
                )
            }
        }
    }
}
