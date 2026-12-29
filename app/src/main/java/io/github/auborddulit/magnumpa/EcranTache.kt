package io.github.auborddulit.magnumpa

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.taches.Tache

/** Une tâche, en lecture seule. Maquette : maquettes/04-etape-1-b-*.png, écran 7. */
@Composable
fun EcranTache(tache: Tache, liste: String, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    val titre = tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) }
    val mesure = rememberTextMeasurer()
    val styleTitre = MaterialTheme.typography.titleLarge
    Scaffold { marges ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(marges)) {
            // L'en-tête du kit tient sur une ligne : la flèche et ses marges prennent 60 dp.
            val place = with(LocalDensity.current) { (maxWidth - 60.dp).roundToPx() }.coerceAtLeast(0)
            val coupe = remember(titre, place, styleTitre) {
                mesure.measure(titre, styleTitre, overflow = TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = place)).hasVisualOverflow
            }
            Column(Modifier.fillMaxSize()) {
                EnTeteSecondaire(titre, onRetour)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    TitreSection(stringResource(R.string.tache))
                    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                        // L'en-tête coupe un titre trop long : il est alors redonné ici en entier.
                        if (coupe) {
                            Text(
                                titre, style = MaterialTheme.typography.bodyLarge, color = c.texte,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            )
                            Separateur()
                        }
                        LigneValeur(
                            stringResource(R.string.tache_echeance),
                            tache.echeance?.let { echeanceLongue(contexte, it) } ?: stringResource(R.string.tache_sans_echeance),
                        )
                        Separateur()
                        LigneValeur(stringResource(R.string.tache_liste), liste)
                    }
                    TitreSection(stringResource(R.string.tache_note))
                    Carte {
                        if (tache.note.isBlank()) {
                            Text(stringResource(R.string.pas_de_note), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
                        } else {
                            // La note se copie : pratique pour reprendre un numéro de dossier.
                            SelectionContainer {
                                Text(tache.note.trim(), style = MaterialTheme.typography.bodyMedium, lineHeight = 22.sp, color = c.texte)
                            }
                        }
                    }
                    Text(
                        stringResource(R.string.tache_lecture_seule), style = MaterialTheme.typography.bodySmall,
                        color = c.texteSecondaire, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 24.dp),
                    )
                }
            }
        }
    }
}
