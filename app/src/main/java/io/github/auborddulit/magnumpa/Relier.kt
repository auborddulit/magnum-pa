package io.github.auborddulit.magnumpa

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.mail.Domaines
import io.github.auborddulit.magnumpa.mail.Trouve
import io.github.auborddulit.magnumpa.taches.Suivi

/** Ce qu'un lien donne à lire : « Toute l'entreprise exemple.fr », « Le mot « devis » », ou l'adresse. */
@Composable
fun nomDuLien(lien: Lien): String = when (lien) {
    is Lien.Contact -> lien.texte
    is Lien.Domaine -> stringResource(R.string.lien_domaine, lien.texte)
    is Lien.Mot -> stringResource(R.string.lien_mot, lien.texte)
}

/** « Nom » s'il est connu, sinon l'adresse. */
fun Trouve.nom(): String = qui.nom.ifBlank { qui.adresse }

/**
 * « Qui s'en occupe ? » : relier une tâche à une personne, à une entreprise ou à un mot, d'un geste.
 * La boîte propose ce qu'elle connaît de ce qui est écrit. Maquette : maquettes/06-etape-2-b-*.png, écran 7.
 */
@Composable
fun PanneauRelier(modele: TachesViewModel, tache: String, suivi: Suivi, boite: Boolean, onFermer: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    var texte by rememberSaveable { mutableStateOf("") }
    val propositions = modele.propositions?.takeIf { it.texte == texte.trim() }
    DisposableEffect(Unit) { onDispose { modele.fermerLesPropositions() } }

    Feuille(stringResource(R.string.relier_titre), stringResource(R.string.relier_aide), onFermer) { refermer ->
        fun relier(lien: Lien) = refermer { modele.relier(tache, lien) }
        val saisi = Lien.lire(texte)?.takeUnless { it in suivi.liens }

        Column(Modifier.padding(horizontal = 8.dp)) {
            Champ(
                stringResource(R.string.relier_champ), texte, { texte = it; modele.proposer(it) },
                clavier = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                actions = KeyboardActions(onDone = { saisi?.let(::relier) }),
                exemple = stringResource(R.string.relier_exemple),
            )
        }

        @Composable
        fun personne(trouve: Trouve) {
            LigneDeChoix(
                Choix(
                    trouve.nom(),
                    listOfNotNull(
                        trouve.qui.adresse.takeIf { trouve.qui.nom.isNotBlank() },
                        pluralStringResource(R.plurals.mails, trouve.mails, trouve.mails),
                        dernierLe(contexte, trouve.dernier),
                    ).joinToString(" · "),
                ) {},
            ) { relier(Lien.Contact(trouve.qui.adresse)) }
        }

        val lignes = mutableListOf<@Composable () -> Unit>()
        if (texte.isBlank()) {
            // Avant d'écrire : ceux qui ont déjà écrit sur le sujet, puis les mots du titre que la boîte connaît.
            suivi.autres.take(4).forEach { trouve -> lignes += { personne(trouve) } }
            suivi.mots.filter { it.mails > 0 && Lien.Mot(it.mot) !in suivi.liens }.forEach { mot ->
                lignes += {
                    LigneDeChoix(Choix(stringResource(R.string.lien_mot, mot.mot), pluralStringResource(R.plurals.mails_en_parlent, mot.mails, mot.mails)) {}) { relier(Lien.Mot(mot.mot)) }
                }
            }
        } else {
            propositions?.gens.orEmpty().filter { Lien.Contact(it.qui.adresse) !in suivi.liens }.forEach { trouve -> lignes += { personne(trouve) } }
            propositions?.entreprises.orEmpty().filter { Lien.Domaine(it.mot) !in suivi.liens }.forEach { entreprise ->
                lignes += {
                    LigneDeChoix(
                        Choix(
                            stringResource(R.string.relier_entreprise),
                            stringResource(R.string.relier_entreprise_mails, entreprise.mot) + " · " + pluralStringResource(R.plurals.mails, entreprise.mails, entreprise.mails),
                        ) {},
                    ) { relier(Lien.Domaine(entreprise.mot)) }
                }
            }
            // Ce qui est écrit peut toujours être ajouté tel quel : une adresse, un nom de domaine ou un mot.
            if (saisi != null && (saisi !is Lien.Contact || propositions?.gens.orEmpty().none { it.qui.adresse == saisi.texte })) {
                lignes += {
                    val sous = when (saisi) {
                        is Lien.Mot -> propositions?.mot?.let { if (it == 0) stringResource(R.string.relier_mot_aucun) else pluralStringResource(R.plurals.mails_en_parlent, it, it) }
                        is Lien.Domaine -> stringResource(R.string.relier_entreprise_mails, saisi.texte)
                        is Lien.Contact -> stringResource(R.string.relier_adresse)
                    }
                    LigneDeChoix(Choix(nomDuLien(saisi), sous) {}) { relier(saisi) }
                }
            }
        }

        if (lignes.isNotEmpty()) {
            TitreSection(stringResource(if (boite) R.string.relier_dans_ta_boite else R.string.relier_a_ajouter), Modifier.padding(start = 6.dp))
            lignes.forEachIndexed { i, ligne ->
                if (i > 0) Separateur()
                ligne()
            }
        }
        when {
            modele.propose -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, trackColor = c.separateur, strokeWidth = 2.dp)
                Text(stringResource(R.string.relier_cherche), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire, modifier = Modifier.padding(start = 12.dp))
            }
            // Un domaine partagé par tout le monde ne dit rien d'une tâche : il n'est jamais proposé.
            texte.isNotBlank() && saisi == null && Domaines.normaliser(texte)?.let(Domaines::partage) == true ->
                Aide(stringResource(R.string.relier_partage), Modifier.padding(horizontal = 16.dp).padding(top = 12.dp))
            texte.isNotBlank() && lignes.isEmpty() -> Aide(stringResource(R.string.relier_trop_court), Modifier.padding(horizontal = 16.dp).padding(top = 12.dp))
            lignes.isEmpty() -> Aide(stringResource(if (boite) R.string.relier_vide else R.string.relier_vide_sans_boite), Modifier.padding(horizontal = 16.dp).padding(top = 12.dp))
        }
    }
}

/** « Retirer ce lien » : le panneau qui s'ouvre quand on touche un lien posé. */
@Composable
fun PanneauLien(lien: Lien, onRetirer: () -> Unit, onFermer: () -> Unit) {
    Panneau(
        nomDuLien(lien), null,
        listOf(Choix(stringResource(R.string.lien_retirer), stringResource(R.string.lien_retirer_aide), onClick = onRetirer)),
        note = null, onFermer = onFermer,
    )
}
