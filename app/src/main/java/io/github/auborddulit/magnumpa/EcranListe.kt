package io.github.auborddulit.magnumpa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.nextcloud.ListeDistante

/** Le choix de la liste de tâches à suivre. Maquette : maquettes/04-etape-1-b-*.png, écran 5. */
@Composable
fun EcranListe(modele: CompteViewModel, bandeau: SnackbarHostState, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val listes = modele.listes
    val panne = modele.panneListes
    LaunchedEffect(Unit) { modele.chercherLesListes() }

    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(R.string.liste_de_taches), onRetour)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Text(
                    stringResource(R.string.liste_intro), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire,
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp),
                )
                if (panne != null) {
                    val (titre, texte) = textes(panne)
                    Encadre(
                        stringResource(titre), stringResource(texte, modele.serveur.orEmpty()),
                        if (listes == null) null else stringResource(R.string.liste_panne_gardees), Modifier.padding(top = 16.dp),
                    )
                }
                when {
                    listes == null && panne == null -> Column(
                        Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(Modifier.size(40.dp), color = c.accent, trackColor = c.separateur)
                        Text(
                            stringResource(R.string.liste_recherche), style = MaterialTheme.typography.bodyMedium,
                            color = c.texteSecondaire, modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    listes != null && listes.isEmpty() -> {
                        TitreSection(stringResource(R.string.liste_tes_listes))
                        Carte(espacement = 4.dp) {
                            Text(stringResource(R.string.liste_aucune), style = MaterialTheme.typography.bodyLarge, color = c.texte)
                            Aide(stringResource(R.string.liste_aucune_texte))
                        }
                    }
                    listes != null -> {
                        TitreSection(stringResource(R.string.liste_tes_listes))
                        Carte(Modifier.selectableGroup(), interieur = PaddingValues(0.dp), espacement = 0.dp) {
                            listes.forEachIndexed { rang, liste ->
                                if (rang > 0) Separateur()
                                LigneListe(liste, choisie = liste.adresse == modele.liste?.adresse, actif = !modele.enCours) { modele.choisir(liste) }
                            }
                        }
                        Aide(stringResource(R.string.liste_aide), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
                    }
                }
                if (listes != null || panne != null) {
                    PetitBouton(
                        stringResource(if (modele.recherche) R.string.liste_recherche else R.string.liste_relire),
                        onClick = { modele.chercherLesListes(encore = true) }, actif = !modele.recherche,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp),
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** Une liste à choisir : toute la ligne se touche, et le lecteur d'écran l'annonce comme un choix parmi d'autres. */
@Composable
private fun LigneListe(liste: ListeDistante, choisie: Boolean, actif: Boolean, onClick: () -> Unit) {
    val c = Kit.couleurs
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .selectable(selected = choisie, enabled = actif, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = choisie, onClick = null, modifier = Modifier.padding(horizontal = 8.dp),
            colors = RadioButtonDefaults.colors(selectedColor = c.accent, unselectedColor = c.texteSecondaire),
        )
        Column(Modifier.weight(1f).padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(liste.nom, style = MaterialTheme.typography.bodyLarge, color = c.texte)
            val combien = liste.aFaire
            if (combien != null) {
                Text(
                    if (combien == 0) stringResource(R.string.liste_sans_tache) else pluralStringResource(R.plurals.taches_a_faire, combien, combien),
                    style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire,
                )
            }
        }
    }
}
