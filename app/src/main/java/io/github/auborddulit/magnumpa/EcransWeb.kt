package io.github.auborddulit.magnumpa

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.Pastille
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.ia.ContactWeb
import io.github.auborddulit.magnumpa.ia.Recherche
import io.github.auborddulit.magnumpa.ia.Trouvaille
import io.github.auborddulit.magnumpa.liens.Liens
import io.github.auborddulit.magnumpa.taches.Suivi
import io.github.auborddulit.magnumpa.taches.Tache

/**
 * Avant la première recherche sur le Web : ce qui sortira du téléphone, ce qui n'en sort pas, ce que
 * ça coûte. Rien ne part tant que l'utilisateur n'a pas touché « J'ai compris, continuer ».
 * Maquette : maquettes/08-etape-4-c-*.png, écran 10.
 */
@Composable
fun EcranAccordWeb(parJour: Int, onContinuer: () -> Unit, onRetour: () -> Unit) {
    val c = Kit.couleurs
    Scaffold { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(R.string.web_accord_titre), onRetour)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                @Composable fun titre(texte: Int) = Text(stringResource(texte), style = MaterialTheme.typography.titleMedium, color = c.texte)
                @Composable fun puce(texte: Int) = Text(stringResource(R.string.puce_de_liste, stringResource(texte)), style = MaterialTheme.typography.bodyLarge, color = c.texte)
                Carte(espacement = 6.dp) {
                    titre(R.string.web_sort)
                    Text(stringResource(R.string.web_sort_texte), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
                    listOf(R.string.web_sort_1, R.string.web_sort_2, R.string.web_sort_3).forEach { puce(it) }
                }
                Carte(espacement = 6.dp) {
                    titre(R.string.web_reste)
                    puce(R.string.web_reste_1)
                    puce(R.string.web_reste_2)
                }
                Carte(espacement = 6.dp) {
                    titre(R.string.web_cout)
                    Text(stringResource(R.string.web_cout_texte, parJour), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
                }
                Carte(espacement = 6.dp) {
                    titre(R.string.web_verifier)
                    Text(stringResource(R.string.web_verifier_texte), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
                }
                BoutonPrincipal(stringResource(R.string.web_continuer), onContinuer, Modifier.padding(top = 6.dp))
            }
        }
    }
}

/**
 * « Chercher sur le Web » : l'utilisateur écrit ce qu'il cherche, voit exactement ce qui partira,
 * puis touche « Chercher ». Avec des résultats, l'écran se referme sur la tâche ; sans, il le dit ici.
 * Maquettes : maquettes/08-etape-4-c-*.png, écran 11, et 08-etape-4-d-*.png, écran 16.
 */
@Composable
fun EcranRecherche(modele: TachesViewModel, tache: Tache, parJour: Int, bandeau: SnackbarHostState, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val suivi = modele.suivi[tache.cle] ?: Suivi(tache.cle)
    var demande by rememberSaveable { mutableStateOf(suivi.recherche?.demande.orEmpty()) }
    val envoi = Recherche.envoi(demande, tache.titre, suivi.liens.mots)
    val enCours = modele.enRechercheWeb != null
    val reste = modele.recherches < parJour
    // En quittant l'écran, ce que la dernière recherche a dit n'a plus à s'afficher.
    DisposableEffect(Unit) { onDispose { modele.oublierLaRecherche() } }
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(R.string.web_titre), onRetour)
            if (enCours) {
                val dit = stringResource(R.string.web_en_cours)
                LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = dit }, color = c.accent, trackColor = c.separateur)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Champ(
                    stringResource(R.string.web_que), demande, { demande = it.take(Recherche.DEMANDE_MAX); modele.oublierLaRecherche() },
                    clavier = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    exemple = stringResource(R.string.web_exemple), aide = stringResource(R.string.web_aide), actif = !enCours, lignes = 2,
                )
                val panne = modele.panneRecherche
                when {
                    modele.rienTrouve -> Invitation(
                        stringResource(R.string.web_rien), stringResource(R.string.web_rien_texte, modele.recherches, parJour),
                        Modifier.padding(top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    panne != null -> {
                        val (titre, texte) = textes(panne)
                        Encadre(stringResource(titre), stringResource(texte), null, Modifier.padding(top = 16.dp))
                    }
                    else -> {
                        // Ce qui part, ligne pour ligne : la demande, le titre de la tâche, ses mots-clés. Rien d'autre.
                        TitreSection(stringResource(R.string.web_partira))
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.accentDoux).padding(16.dp).semantics(mergeDescendants = true) {},
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            @Composable fun ligne(nom: Int, valeur: String) = Row {
                                Text(stringResource(nom), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = c.texteAccentDoux, modifier = Modifier.width(92.dp))
                                Text(valeur, style = MaterialTheme.typography.bodyMedium, color = c.texteAccentDoux, modifier = Modifier.weight(1f))
                            }
                            ligne(R.string.web_demande, envoi.demande.ifEmpty { stringResource(R.string.web_a_ecrire) })
                            ligne(R.string.web_tache, envoi.tache)
                            ligne(R.string.web_mots, envoi.mots.joinToString(", ").ifEmpty { stringResource(R.string.web_aucun_mot) })
                        }
                    }
                }
                BoutonPrincipal(
                    stringResource(if (enCours) R.string.web_en_cours else R.string.web_chercher), { modele.chercherSurLeWeb(tache.cle, demande) },
                    Modifier.padding(top = 16.dp), actif = !enCours && reste && envoi.demande.isNotEmpty(),
                )
                Text(
                    if (reste) pluralStringResource(R.plurals.web_compte, modele.recherches, modele.recherches, parJour) else stringResource(R.string.web_limite, parJour),
                    style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp),
                )
            }
        }
    }
}

/**
 * Sur l'écran de la tâche : l'invitation à chercher, ou ce que la dernière recherche a trouvé. Chaque
 * résultat est « à vérifier », avec le lien vers la page d'où il vient ; l'app n'ouvre aucun lien
 * d'elle-même, et rien n'est rattaché sans le geste de l'utilisateur.
 * Maquettes : maquettes/08-etape-4-c-*.png, écrans 9 et 12, et 08-etape-4-d-*.png, écran 13.
 */
@Composable
fun SectionWeb(trouvaille: Trouvaille?, liens: Liens, onChercher: () -> Unit, onRattacher: (ContactWeb) -> Unit, onSource: (String) -> Unit) {
    val c = Kit.couleurs
    if (trouvaille == null || trouvaille.contacts.isEmpty()) {
        TitreSection(stringResource(R.string.web_titre))
        Carte(espacement = 4.dp) {
            Text(stringResource(R.string.web_manque), style = MaterialTheme.typography.titleMedium, color = c.texte)
            Aide(stringResource(R.string.web_manque_texte))
            PetitBouton(stringResource(R.string.web_titre), onChercher, Modifier.padding(top = 8.dp))
        }
        return
    }
    TitreSection(stringResource(R.string.web_trouve))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        trouvaille.contacts.forEach { contact ->
            val lien = contact.lien
            Carte(espacement = 2.dp) {
                Text(contact.nom, style = MaterialTheme.typography.titleMedium, color = c.texte)
                listOf(contact.activite, contact.lieu).filter(String::isNotEmpty).joinToString(" · ").takeIf(String::isNotEmpty)?.let { Aide(it) }
                if (contact.telephone.isNotEmpty()) Text(contact.telephone, style = MaterialTheme.typography.bodyLarge, color = c.texte, modifier = Modifier.padding(top = 6.dp))
                (contact.mail.ifEmpty { contact.site }).takeIf(String::isNotEmpty)?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = c.texte) }
                if (contact.pourquoi.isNotEmpty()) Aide(contact.pourquoi, Modifier.padding(top = 6.dp))
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val dit = stringResource(R.string.web_source_dit, contact.nom)
                    Text(
                        contact.source.removePrefix("https://").removePrefix("www.").trimEnd('/'),
                        style = MaterialTheme.typography.bodyMedium, color = c.accent, textDecoration = TextDecoration.Underline,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .clickable(role = Role.Button, onClickLabel = dit) { onSource(contact.source) }
                            .semantics { contentDescription = dit }.padding(vertical = 14.dp),
                    )
                    when {
                        lien == null -> Unit
                        lien in liens -> Pastille(stringResource(R.string.web_rattache))
                        else -> {
                            val rattacher = stringResource(R.string.rattacher_dit, contact.nom)
                            PetitBouton(stringResource(R.string.rattacher), { onRattacher(contact) }, Modifier.semantics { contentDescription = rattacher })
                        }
                    }
                }
            }
        }
    }
    Aide(
        listOf(trouvaille.limites, stringResource(R.string.web_aucun_lien)).filter(String::isNotEmpty).joinToString(" "),
        Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp),
    )
    PetitBouton(stringResource(R.string.web_autre), onChercher, Modifier.padding(top = 10.dp))
}
