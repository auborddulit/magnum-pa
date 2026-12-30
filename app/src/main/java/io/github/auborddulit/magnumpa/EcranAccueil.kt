package io.github.auborddulit.magnumpa

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.BoutonFlottant
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteAccueil
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.Pastille
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.taches.Tache

/**
 * L'accueil : sans Nextcloud, il propose d'en ajouter un ; sinon, les tâches de la liste suivie.
 * Maquettes : maquettes/04-etape-1-*.png, écrans 1, 6, 9 et 10.
 */
@Composable
fun EcranAccueil(
    modele: TachesViewModel, connecte: Boolean, liste: String?, bandeau: SnackbarHostState,
    onReglages: () -> Unit, onCompte: () -> Unit, onListe: () -> Unit, onTache: (Tache) -> Unit,
) {
    val taches = modele.taches
    val panne = modele.panne
    val defilement = rememberLazyListState()
    // Une panne s'affiche en haut de la liste : on y remonte, sinon elle passerait inaperçue.
    LaunchedEffect(panne) { if (panne != null) defilement.scrollToItem(0) }
    Scaffold(
        snackbarHost = { Bandeau(bandeau) },
        floatingActionButton = {
            if (connecte && liste != null) {
                val texte = stringResource(if (modele.enCours) R.string.point_en_cours else R.string.faire_le_point)
                BoutonFlottant(
                    texte, onClick = modele::fairePoint,
                    // Le bouton du kit n'a pas de nom pour le lecteur d'écran.
                    modifier = Modifier.semantics { contentDescription = texte },
                    icone = KitIcones.Chercher,
                )
            }
        },
    ) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteAccueil(
                icone = painterResource(R.drawable.ic_trait),
                debutNom = stringResource(R.string.nom_debut),
                finNom = stringResource(R.string.nom_fin),
                onReglages = onReglages,
            )
            when {
                !connecte -> AuCentre {
                    TitreEtTexte(stringResource(R.string.accueil_vide_titre), stringResource(R.string.accueil_vide_texte))
                    BoutonPrincipal(stringResource(R.string.accueil_ajouter), onCompte, Modifier.padding(top = 16.dp))
                }
                liste == null -> AuCentre {
                    TitreEtTexte(stringResource(R.string.accueil_sans_liste_titre), stringResource(R.string.accueil_sans_liste_texte))
                    BoutonPrincipal(stringResource(R.string.accueil_choisir), onListe, Modifier.padding(top = 16.dp))
                }
                taches == null && panne == null -> AuCentre {
                    CircularProgressIndicator(Modifier.size(40.dp), color = Kit.couleurs.accent, trackColor = Kit.couleurs.separateur)
                    Text(
                        stringResource(R.string.lecture_en_cours), style = MaterialTheme.typography.bodyMedium,
                        color = Kit.couleurs.texteSecondaire, modifier = Modifier.padding(top = 12.dp),
                    )
                }
                // La marge du bas laisse passer la dernière carte au-dessus du bouton flottant.
                else -> LazyColumn(
                    Modifier.fillMaxSize(), defilement,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (panne == null) item { ModeTest() }
                    if (panne != null) item { PanneDeLecture(modele, panne, liste, onCompte, onListe) }
                    if (taches == null) return@LazyColumn
                    if (taches.isEmpty()) {
                        item {
                            Column(Modifier.fillParentMaxHeight(0.7f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
                                TitreEtTexte(stringResource(R.string.liste_vide_titre, liste), stringResource(R.string.liste_vide_texte))
                            }
                        }
                        return@LazyColumn
                    }
                    item {
                        val contexte = LocalContext.current
                        TitreSection(
                            pluralStringResource(R.plurals.taches_relues, taches.size, liste, taches.size, quandLu(contexte, modele.luLe)),
                            Modifier.padding(top = 0.dp),
                        )
                    }
                    items(taches, key = { it.cle }) { tache -> CarteTache(tache) { onTache(tache) } }
                }
            }
        }
    }
}

/** La carte d'une tâche : son titre, le début de sa note et son échéance. Toute la carte se touche. */
@Composable
private fun CarteTache(tache: Tache, onClick: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    Carte(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick),
        interieur = PaddingValues(horizontal = 16.dp, vertical = 14.dp), espacement = 2.dp,
    ) {
        Text(tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) }, style = MaterialTheme.typography.titleMedium, color = c.texte)
        Text(
            tache.note.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: stringResource(R.string.pas_de_note),
            style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        tache.echeance?.let { echeance ->
            val (texte, retard) = echeanceCourte(contexte, echeance)
            if (retard) PastilleRetard(texte, Modifier.padding(top = 6.dp)) else Pastille(texte, Modifier.padding(top = 6.dp))
        }
    }
}

/** La pastille d'un retard : au contour, dans la couleur d'alerte du kit. Le mot « En retard » y est écrit. */
@Composable
fun PastilleRetard(texte: String, modifier: Modifier = Modifier) {
    val c = Kit.couleurs
    Text(
        texte, style = MaterialTheme.typography.labelMedium, color = c.erreur,
        modifier = modifier.border(1.dp, c.erreur, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Rappelle que l'app ne touche à rien : à cette étape, elle ne fait que lire. */
@Composable
private fun ModeTest() {
    val c = Kit.couleurs
    Text(
        stringResource(R.string.mode_test_ligne), style = MaterialTheme.typography.labelLarge, color = c.texteAccentDoux,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.accentDoux).padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

/** La dernière lecture a raté : ce qui s'est passé, quoi faire, et ce qui reste affiché. */
@Composable
private fun PanneDeLecture(modele: TachesViewModel, panne: Panne, liste: String, onCompte: () -> Unit, onListe: () -> Unit) {
    val (titre, texte) = textesAccueil(panne)
    val contexte = LocalContext.current
    val reste = if (modele.taches != null && modele.luLe > 0) stringResource(R.string.panne_gardees, quandLu(contexte, modele.luLe)) else stringResource(R.string.panne_rien_lu)
    Encadre(stringResource(titre), stringResource(texte, liste), reste) {
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (panne) {
                Panne.LISTE_INTROUVABLE -> PetitBouton(stringResource(R.string.panne_autre_liste), onListe)
                else -> {
                    PetitBouton(stringResource(if (modele.enCours) R.string.point_en_cours else R.string.reessayer), modele::fairePoint, actif = !modele.enCours)
                    if (panne == Panne.IDENTIFIANTS_REFUSES || panne == Panne.PAS_UN_NEXTCLOUD) PetitBouton(stringResource(R.string.panne_voir_compte), onCompte)
                }
            }
        }
    }
}

@Composable
private fun AuCentre(contenu: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 96.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally, content = contenu,
    )
}

@Composable
private fun TitreEtTexte(titre: String, texte: String) {
    val c = Kit.couleurs
    Text(titre, style = MaterialTheme.typography.titleMedium.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize * 1.125f), color = c.texte, textAlign = TextAlign.Center)
    Text(
        texte, style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire, textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp, start = 16.dp, end = 16.dp),
    )
}
