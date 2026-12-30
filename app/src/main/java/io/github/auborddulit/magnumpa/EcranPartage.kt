package io.github.auborddulit.magnumpa

import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.taches.Tache

/**
 * « Pour quelle tâche ? » : un PDF ou une photo arrive d'une autre app. Toucher une tâche le range
 * dans son dossier. Maquette : maquettes/06-etape-2-c-*.png, écran 11.
 */
@Composable
fun EcranPartage(
    modele: TachesViewModel,
    /** Ce qui est partagé, ou null si ce n'est ni un PDF ni une photo. */
    apercu: Apercu?,
    /** Le nom de l'app qui partage, s'il est connu. */
    source: String?,
    /** Vrai si un Nextcloud et une liste sont réglés. */
    pret: Boolean,
    bandeau: SnackbarHostState,
    onTache: (Tache) -> Unit,
    onFermer: () -> Unit,
) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    val taches = modele.taches
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(R.string.partage_titre), onFermer)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                if (apercu == null) {
                    Encadre(stringResource(R.string.partage_illisible), stringResource(R.string.partage_illisible_texte), null, Modifier.padding(top = 8.dp)) {
                        PetitBouton(stringResource(R.string.fermer), onFermer, Modifier.padding(top = 8.dp))
                    }
                    return@Column
                }
                Carte(Modifier.padding(top = 8.dp), espacement = 2.dp) {
                    Text(apercu.nom, style = MaterialTheme.typography.titleMedium, color = c.texte)
                    Aide(
                        listOfNotNull(
                            stringResource(if (apercu.photo) R.string.partage_photo else R.string.partage_pdf),
                            apercu.taille?.let { Formatter.formatShortFileSize(contexte, it) },
                            source?.let { stringResource(R.string.partage_depuis, it) },
                        ).joinToString(" · "),
                    )
                }
                when {
                    !pret -> Encadre(stringResource(R.string.partage_pas_pret), stringResource(R.string.partage_pas_pret_texte), null, Modifier.padding(top = 20.dp)) {
                        PetitBouton(stringResource(R.string.fermer), onFermer, Modifier.padding(top = 8.dp))
                    }
                    taches == null -> Text(
                        stringResource(if (modele.panne != null) R.string.panne_rien_lu else R.string.lecture_en_cours),
                        style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
                    )
                    taches.isEmpty() -> Text(
                        stringResource(R.string.partage_aucune_tache), style = MaterialTheme.typography.bodyMedium,
                        color = c.texteSecondaire, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
                    )
                    else -> {
                        // D'abord celles où il vient de se passer quelque chose : c'est sans doute pour l'une d'elles.
                        val recentes = taches.filter { (modele.suivi[it.cle]?.activite ?: 0) > 0 }
                            .sortedByDescending { modele.suivi[it.cle]?.activite ?: 0 }.take(3)
                        val autres = taches - recentes.toSet()
                        if (recentes.isNotEmpty()) Groupe(stringResource(R.string.partage_recentes), recentes, modele, onTache)
                        if (autres.isNotEmpty()) {
                            Groupe(stringResource(if (recentes.isEmpty()) R.string.partage_taches else R.string.partage_autres), autres, modele, onTache)
                        }
                        Aide(
                            stringResource(if (apercu.photo) R.string.partage_aide_photo else R.string.partage_aide_pdf, Fichiers.DOSSIER),
                            Modifier.padding(start = 10.dp, end = 10.dp, top = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Groupe(titre: String, taches: List<Tache>, modele: TachesViewModel, onTache: (Tache) -> Unit) {
    val contexte = LocalContext.current
    TitreSection(titre)
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        taches.forEachIndexed { i, tache ->
            if (i > 0) Separateur()
            val quand = modele.suivi[tache.cle]?.activite?.takeIf { it > 0 }
            LigneReglage(
                tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) },
                sousTitre = quand?.let { stringResource(R.string.partage_dernier, jourRecent(contexte, it)) },
                // Un seul fichier à la fois : les lignes attendent la fin du rangement en cours.
                onClick = { if (modele.travail == null) onTache(tache) }, chevron = false,
            )
        }
    }
}
