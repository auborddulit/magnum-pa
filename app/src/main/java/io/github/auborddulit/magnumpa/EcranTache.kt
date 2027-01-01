package io.github.auborddulit.magnumpa

import android.content.ActivityNotFoundException
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonFlottant
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.kit.BoutonTexte
import io.github.auborddulit.kit.CadreEcran
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Pastille
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.montrer
import io.github.auborddulit.magnumpa.ia.Bloc
import io.github.auborddulit.magnumpa.ia.Brouillon
import io.github.auborddulit.magnumpa.ia.Lecture
import io.github.auborddulit.magnumpa.ia.PasLu
import io.github.auborddulit.magnumpa.ia.Stade
import io.github.auborddulit.magnumpa.ia.Travail
import io.github.auborddulit.magnumpa.liens.Conversation
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.liens.Regles
import io.github.auborddulit.magnumpa.mail.Mail
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.taches.Suivi
import io.github.auborddulit.magnumpa.taches.Tache
import java.io.File

/** Ce qui ne s'ouvre qu'au besoin, depuis « Détails » : les mails de la tâche, ses fichiers, ses liens, et les notes. */
enum class Volet { MAILS, FICHIERS, LIENS, NOTE }

/** Ce que les écrans d'une tâche ouvrent. */
class SortiesTache(
    val onRetour: () -> Unit, val onBoite: () -> Unit, val onConversation: (Conversation) -> Unit,
    val onBrouillon: (Brouillon) -> Unit = {}, val onDevis: (Int) -> Unit = {},
    /** « Chercher sur le Web », et la page d'où vient un contact trouvé, à ouvrir dans le navigateur. */
    val onChercher: () -> Unit = {}, val onSource: (String) -> Unit = {},
    val onVolet: (Volet) -> Unit = {},
)

/**
 * Une tâche. En haut, une carte dit à qui c'est de jouer ; puis ce qui attend l'utilisateur, ses
 * remarques, ce que l'assistant est en train de faire, les étapes, le point. Le reste est dans
 * « Détails ». En bas, toujours là, de quoi corriger l'assistant.
 * Sans clé Claude, il n'y a ni état ni point : la note, les liens, les fichiers et les mails se suivent.
 * Maquettes : maquettes/09-clarte-b-*.png, écrans 5 à 7 ; 09-clarte-c-*.png, écrans 9 à 11 ;
 * maquettes/06-etape-2-b-*.png et 06-etape-2-c-*.png.
 */
@Composable
fun EcranTache(modele: TachesViewModel, tache: Tache, boite: Boolean, periode: Int, bandeau: SnackbarHostState, sorties: SortiesTache, pages: Int = Preferences.PAGES) {
    val contexte = LocalContext.current
    val titre = tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) }
    val suivi = modele.suivi[tache.cle] ?: Suivi(tache.cle)
    val mails = modele.mails.takeIf { modele.ouverte == tache.cle }.orEmpty()
    LaunchedEffect(tache.cle) { modele.ouvrir(tache.cle) }
    var ajouter by rememberSaveable { mutableStateOf(false) }
    var relier by rememberSaveable { mutableStateOf(false) }
    val ajout = rememberAjout(modele, tache.cle)
    val avecIa = modele.cleIa

    CadreEcran(
        bandeau = bandeau,
        boutonFlottant = if (avecIa) null else {
            {
                val dit = stringResource(R.string.ajouter_dit)
                BoutonFlottant(stringResource(R.string.ajouter), onClick = { ajouter = true }, modifier = Modifier.semantics { contentDescription = dit })
            }
        },
        barreDuBas = {
            if (avecIa) BarreDeSaisie(
                stringResource(R.string.corrige_moi),
                stringResource(if (suivi.prete && modele.accord) R.string.corrige_moi_aide else R.string.corrige_moi_plus_tard),
                listOf(stringResource(R.string.amorce_fait), stringResource(R.string.amorce_trompe), stringResource(R.string.amorce_attends)),
                TachesViewModel.REMARQUE_MAX, stringResource(R.string.envoyer_la_remarque), { modele.remarquer(tache.cle, it) },
                ajouter = stringResource(R.string.ajouter_dit) to { ajouter = true },
            )
        },
    ) { marges ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(marges)) {
            val coupe = titreCoupe(titre)
            Column(Modifier.fillMaxSize()) {
                EnTeteSecondaire(titre, sorties.onRetour)
                BarreDeTravail(modele)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = if (avecIa) 24.dp else 96.dp)) {
                    if (avecIa) {
                        // L'en-tête coupe un titre trop long : il est redonné ici en entier.
                        if (coupe) Text(titre, style = MaterialTheme.typography.titleMedium, color = Kit.couleurs.texte, modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp))
                        AvecAssistant(modele, tache, suivi, mails, boite, periode, sorties, onRelier = { relier = true })
                    } else {
                        // La marge du bas laisse passer la dernière ligne au-dessus du bouton flottant.
                        SectionNote(modele, tache, suivi, coupe)
                        SectionLiens(modele, tache, suivi, boite, periode, sorties)
                        SectionFichiers(modele, tache, suivi, mails, pages)
                        SectionMails(modele, tache, suivi, mails, boite, periode, sorties)
                    }
                }
            }
        }
    }
    if (relier) PanneauRelier(modele, tache.cle, suivi, boite, onFermer = { relier = false })
    if (ajouter) PanneauAjouter(tache, suivi, ajout) { ajouter = false }
}

/** Une ligne qui avance en haut de l'écran, le temps de ranger ou d'ouvrir un fichier. */
@Composable
private fun BarreDeTravail(modele: TachesViewModel) {
    if (modele.travail == null) return
    val dit = stringResource(R.string.travail_en_cours)
    LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = dit }, color = Kit.couleurs.accent, trackColor = Kit.couleurs.separateur)
}

/** Vrai si l'en-tête du kit, qui tient sur une ligne, ne peut pas montrer [titre] en entier. */
@Composable
private fun BoxWithConstraintsScope.titreCoupe(titre: String): Boolean {
    val mesure = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleLarge
    // La flèche et ses marges prennent 60 dp.
    val place = with(LocalDensity.current) { (maxWidth - 60.dp).roundToPx() }.coerceAtLeast(0)
    return remember(titre, place, style) { mesure.measure(titre, style, overflow = TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = place)).hasVisualOverflow }
}

/** L'écran d'une tâche, avec l'assistant. */
@Composable
private fun AvecAssistant(modele: TachesViewModel, tache: Tache, suivi: Suivi, mails: List<Mail>, boite: Boolean, periode: Int, sorties: SortiesTache, onRelier: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    val avis = suivi.avis
    val decisions = modele.decisions(tache, boite)
    val etat = modele.etat(tache, boite)
    EtatDeLaTache(modele, tache, suivi, decisions, etat, boite, sorties)
    tache.echeance?.let { echeance ->
        val (texte, retard) = echeanceCourte(contexte, echeance)
        Row(Modifier.padding(start = 10.dp, top = 10.dp)) { if (retard) PastilleRetard(texte) else Pastille(texte) }
    }
    if (decisions.isNotEmpty()) {
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            decisions.forEach { CarteDe(it, null, modele, boite, null, onLire = sorties.onBrouillon, onRelier = onRelier, onVoirLesMails = { sorties.onVolet(Volet.MAILS) }) }
        }
    }
    if (suivi.remarques.isNotEmpty()) {
        TitreSection(stringResource(R.string.tes_remarques, suivi.remarques.size))
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            suivi.remarques.reversed().forEachIndexed { i, remarque ->
                if (i > 0) Separateur()
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(remarque.texte, style = MaterialTheme.typography.bodyLarge, color = c.texte)
                        val quand = if (System.currentTimeMillis() - remarque.quand in 0 until 60_000) stringResource(R.string.a_linstant) else quandLu(contexte, remarque.quand)
                        Aide(if (remarque.prise) stringResource(R.string.remarque_prise, quand) else quand)
                    }
                    val dit = stringResource(R.string.retirer_dit, remarque.texte)
                    BoutonTexte(stringResource(R.string.retirer), { modele.retirer(tache.cle, remarque) }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = dit })
                }
            }
        }
        Aide(stringResource(R.string.remarques_aide), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
    }
    val enPoint = tache.cle in modele.enPoint
    val reprend = enPoint && suivi.aReprendre
    if (enPoint || modele.enAttente.firstOrNull() == tache.cle || tache.cle in modele.enRecherche) {
        TitreSection(stringResource(R.string.ce_que_je_fais))
        Fil(ceQueJeFais(modele, tache, suivi, mails, enPoint, reprend))
    }
    if (avis != null && avis.etapes.isNotEmpty()) {
        TitreSection(stringResource(R.string.ou_on_en_est))
        val revois = stringResource(R.string.je_revois)
        Fil(avis.etapes.map { if (reprend && it.stade == Stade.EN_COURS) Ligne(it.titre, revois, it.stade) else it.enLigne() })
    }
    if (avis != null) {
        TitreSection(stringResource(R.string.point_du, jourLong(contexte, avis.quand)))
        Carte(espacement = 8.dp) {
            SelectionContainer { Text(avis.point, style = MaterialTheme.typography.bodyLarge, lineHeight = 24.sp, color = c.texte) }
            if (avis.prochaine.isNotBlank()) Aide(stringResource(R.string.prochaine_action, avis.prochaine))
        }
    }
    SectionRecherche(modele, tache, suivi, mails, boite, periode, sorties)
    if (avis != null && avis.devis.isNotEmpty()) {
        TitreSection(stringResource(R.string.devis))
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            avis.devis.forEachIndexed { i, devis ->
                if (i > 0) Separateur()
                LigneReglage(
                    devis.fournisseur.ifBlank { devis.fichier },
                    sousTitre = listOf(devis.totalTtc, devis.validite.takeIf { it.isNotBlank() }?.let { stringResource(R.string.devis_valable, it) }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
                    onClick = { sorties.onDevis(i) },
                )
            }
        }
        if (avis.comparaison.isNotBlank()) {
            Carte(Modifier.padding(top = 10.dp)) { Text(avis.comparaison, style = MaterialTheme.typography.bodyMedium, lineHeight = 22.sp, color = c.texte) }
        }
        Aide(stringResource(R.string.devis_a_verifier_sur_pdf), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
    }
    if (avis != null && avis.brouillons.isNotEmpty()) {
        TitreSection(stringResource(R.string.brouillons))
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            avis.brouillons.forEachIndexed { i, brouillon ->
                if (i > 0) Separateur()
                LigneReglage(
                    brouillon.objet.ifBlank { titreDe(brouillon) },
                    sousTitre = stringResource(
                        when {
                            brouillon.depose > 0 -> R.string.brouillon_depose_pour
                            brouillon.regle -> R.string.brouillon_copie_pour
                            else -> R.string.brouillon_pour
                        },
                        brouillon.destinataire,
                    ),
                    onClick = { sorties.onBrouillon(brouillon) },
                )
            }
        }
    }
    if (Bloc.lire(tache.note) is Bloc.Note.Abimee) BlocAbime()

    TitreSection(stringResource(R.string.details))
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        LigneReglage(stringResource(R.string.details_fichiers), valeur = (suivi.jointes + suivi.fichiers.size).toString(), onClick = { sorties.onVolet(Volet.FICHIERS) })
        Separateur()
        LigneReglage(stringResource(R.string.liens), valeur = suivi.liens.tous.size.toString(), onClick = { sorties.onVolet(Volet.LIENS) })
        Separateur()
        LigneReglage(stringResource(R.string.details_note), onClick = { sorties.onVolet(Volet.NOTE) })
    }
}

/** La carte du haut d'une tâche : à qui c'est de jouer, et ce qui manque. */
@Composable
private fun EtatDeLaTache(modele: TachesViewModel, tache: Tache, suivi: Suivi, decisions: List<Decision>, etat: Etat, boite: Boolean, sorties: SortiesTache) {
    val avis = suivi.avis
    val rienAFaire = stringResource(R.string.tu_nas_rien_a_faire)
    val rate = modele.rates[tache.cle]
    when {
        !boite -> CarteEtat(Ton.PLEIN, Traits.Personne, stringResource(R.string.cest_a_toi), stringResource(R.string.liens_sans_boite)) {
            PetitBouton(stringResource(R.string.boite_ajouter), sorties.onBoite, Modifier.padding(top = 8.dp), sur = Kit.couleurs.surAccent)
        }
        etat == Etat.A_TOI -> CarteEtat(
            Ton.PLEIN, Traits.Personne, stringResource(R.string.cest_a_toi),
            stringResource(
                when (val d = decisions.first()) {
                    is Decision.Repondre -> if (d.question.choix.isEmpty()) R.string.manque_reponse else R.string.manque_choix
                    is Decision.Lire -> R.string.manque_depot
                    is Decision.Confirmer -> R.string.manque_accord
                    is Decision.Relier -> R.string.manque_lien
                    is Decision.Faire -> R.string.manque_geste
                    is Decision.Envoyer -> R.string.manque_envoi
                },
            ),
        )
        etat == Etat.JE_M_EN_OCCUPE && tache.cle in modele.enPoint && suivi.aReprendre -> CarteEtat(Ton.DOUX, null, stringResource(R.string.je_reprends_titre), stringResource(R.string.je_reprends_texte))
        etat == Etat.JE_M_EN_OCCUPE -> CarteEtat(Ton.DOUX, null, stringResource(R.string.je_men_occupe), stringResource(R.string.tu_nas_rien_a_faire_instant))
        etat == Etat.PAS_A_JOUR && tache.cle !in modele.nonLues && rate == null -> CarteEtat(
            // Rien n'a raté : le point n'a pas encore été fait, ou pas avec la dernière remarque ou les derniers mails.
            Ton.DOUX, KitIcones.Chercher, stringResource(if (avis == null) R.string.point_a_faire_titre else if (suivi.aReprendre) R.string.remarque_attend else R.string.a_bouge), stringResource(R.string.point_a_faire_texte),
        ) { PetitBouton(stringResource(R.string.faire_le_point), modele::fairePoint, Modifier.padding(top = 8.dp), actif = !modele.enCours) }
        etat == Etat.PAS_A_JOUR -> {
            val quoi = if (rate != null) stringResource(textes(rate).first) + ". " + stringResource(textes(rate).second) else stringResource(R.string.mails_pas_lus)
            CarteEtat(Ton.ALERTE, Traits.Alerte, stringResource(R.string.pas_a_jour), quoi) {
                PetitBouton(stringResource(R.string.reessayer), modele::fairePoint, Modifier.padding(top = 8.dp), actif = !modele.enCours)
            }
        }
        etat == Etat.ON_ATTEND -> CarteEtat(Ton.DOUX, Traits.Horloge, stringResource(R.string.on_attend), avis?.attente.orEmpty().trimEnd('.', ' ') + ". " + rienAFaire)
        etat == Etat.SEMBLE_TERMINEE -> CarteEtat(Ton.DOUX, KitIcones.Fait, stringResource(R.string.semble_terminee), stringResource(R.string.semble_terminee_texte))
        else -> CarteEtat(Ton.DOUX, KitIcones.Fait, stringResource(R.string.rien_a_faire), stringResource(R.string.je_surveille))
    }
}

/** Ce que l'assistant fait pour cette tâche, étape par étape, avec ce qu'il a déjà lu. */
@Composable
private fun ceQueJeFais(modele: TachesViewModel, tache: Tache, suivi: Suivi, mails: List<Mail>, enPoint: Boolean, reprend: Boolean): List<Ligne> {
    val enCours = stringResource(R.string.en_cours)
    if (reprend) return listOf(Ligne(stringResource(R.string.fais_remarque), "", Stade.FAITE), Ligne(stringResource(R.string.fais_refaire), enCours, Stade.EN_COURS, tourne = true))
    val travail = if (!enPoint) Travail.MAILS else modele.etapes[tache.cle] ?: Travail.FICHIERS
    val nouveaux = suivi.avis?.let { avis -> mails.count { !it.envoye && it.date > avis.quand } } ?: 0
    val fichiers = suivi.jointes + suivi.fichiers.size
    fun ligne(titre: String, lequel: Travail, detail: String) = when {
        lequel < travail -> Ligne(titre, detail, Stade.FAITE)
        lequel == travail -> Ligne(titre, enCours, Stade.EN_COURS, tourne = true)
        else -> Ligne(titre, "", Stade.A_VENIR)
    }
    return listOf(
        ligne(
            stringResource(R.string.fais_mails), Travail.MAILS,
            pluralStringResource(R.plurals.mails, suivi.mails.size, suivi.mails.size) + if (nouveaux > 0) " · " + pluralStringResource(R.plurals.nouveaux, nouveaux, nouveaux) else "",
        ),
        ligne(stringResource(R.string.fais_fichiers), Travail.FICHIERS, pluralStringResource(R.plurals.fichiers, fichiers, fichiers)),
        ligne(stringResource(R.string.fais_reflexion), Travail.REFLEXION, ""),
    )
}

/** Un des quatre détails d'une tâche, sur son propre écran. */
@Composable
fun EcranVolet(volet: Volet, modele: TachesViewModel, tache: Tache, boite: Boolean, periode: Int, bandeau: SnackbarHostState, sorties: SortiesTache, pages: Int) {
    val suivi = modele.suivi[tache.cle] ?: Suivi(tache.cle)
    val mails = modele.mails.takeIf { modele.ouverte == tache.cle }.orEmpty()
    LaunchedEffect(tache.cle) { modele.ouvrir(tache.cle) }
    var ajouter by rememberSaveable { mutableStateOf(false) }
    val ajout = rememberAjout(modele, tache.cle)
    CadreEcran(
        bandeau = bandeau,
        boutonFlottant = if (volet != Volet.FICHIERS) null else {
            {
                val dit = stringResource(R.string.ajouter_dit)
                BoutonFlottant(stringResource(R.string.ajouter), onClick = { ajouter = true }, modifier = Modifier.semantics { contentDescription = dit })
            }
        },
    ) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(
                stringResource(
                    when (volet) {
                        Volet.MAILS -> R.string.details_mails
                        Volet.FICHIERS -> R.string.details_fichiers
                        Volet.LIENS -> R.string.liens
                        Volet.NOTE -> R.string.details_note
                    },
                ),
                sorties.onRetour,
            )
            BarreDeTravail(modele)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = if (volet == Volet.FICHIERS) 96.dp else 24.dp)) {
                // Le nom de la tâche, en petit : l'en-tête dit seulement ce que l'on regarde.
                Aide(tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) }, Modifier.padding(start = 10.dp, end = 10.dp))
                when (volet) {
                    Volet.MAILS -> {
                        if (suivi.aConfirmer) Aide(stringResource(R.string.a_confirmer_aide), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
                        SectionMails(modele, tache, suivi, mails, boite, periode, sorties)
                    }
                    Volet.FICHIERS -> SectionFichiers(modele, tache, suivi, mails, pages)
                    Volet.LIENS -> SectionLiens(modele, tache, suivi, boite, periode, sorties)
                    Volet.NOTE -> SectionNote(modele, tache, suivi, coupe = true)
                }
            }
        }
    }
    if (ajouter) PanneauAjouter(tache, suivi, ajout) { ajouter = false }
}

/** De quoi faire entrer un fichier : le sélecteur d'Android, ou l'appareil photo. */
class Ajout(val choisir: () -> Unit, val photographier: () -> Unit)

/** Prépare l'ajout d'un fichier à une tâche et, avec un [brouillon], à ce mail aussi. */
@Composable
fun rememberAjout(modele: TachesViewModel, tache: String, brouillon: String? = null): Ajout {
    val contexte = LocalContext.current
    val choisir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) modele.importer(tache, uri, brouillon) }
    var enPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    val photographier = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { prise ->
        val fichier = enPhoto?.let(::File)
        enPhoto = null
        if (fichier != null) { if (prise) modele.rangerLaPhoto(tache, fichier, brouillon) else fichier.delete() }
    }
    return Ajout(
        choisir = { try { choisir.launch(Importer.GENRES) } catch (_: ActivityNotFoundException) { modele.dire(Raison.SANS_LECTEUR) } },
        photographier = {
            val prete = Importer.nouvellePhoto(contexte)
            if (prete == null) modele.dire(Raison.TELEPHONE) else {
                enPhoto = prete.first.path
                try { photographier.launch(prete.second) } catch (_: ActivityNotFoundException) { enPhoto = null; modele.dire(Raison.SANS_APPAREIL_PHOTO) }
            }
        },
    )
}

@Composable
private fun PanneauAjouter(tache: Tache, suivi: Suivi, ajout: Ajout, onFermer: () -> Unit) = Panneau(
    stringResource(R.string.ajouter_titre), null,
    listOf(
        Choix(stringResource(R.string.ajouter_photo), stringResource(R.string.ajouter_photo_aide), onClick = ajout.photographier),
        Choix(stringResource(R.string.ajouter_fichier), stringResource(R.string.ajouter_fichier_aide), onClick = ajout.choisir),
    ),
    note = stringResource(R.string.ajouter_note, Fichiers.DOSSIER, suivi.dossier ?: Fichiers.nomNet(tache.titre, stringResource(R.string.tache_sans_titre))),
    onFermer = onFermer,
)

@Composable
private fun BlocAbime() = Encadre(stringResource(R.string.bloc_abime), stringResource(R.string.bloc_abime_texte, Bloc.DEBUT, Bloc.FIN), stringResource(R.string.bloc_abime_intact), Modifier.padding(top = 10.dp))

/** Ce que l'utilisateur a écrit dans sa tâche, et ce que j'écris, ou écrirais, à la fin de sa note. */
@Composable
private fun SectionNote(modele: TachesViewModel, tache: Tache, suivi: Suivi, coupe: Boolean) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    TitreSection(stringResource(R.string.tache))
    Carte(espacement = 8.dp) {
        // L'en-tête coupe un titre trop long : il est alors redonné ici en entier.
        if (coupe) Text(tache.titre, style = MaterialTheme.typography.titleMedium, color = c.texte)
        // Mon bloc, à la fin de la note, est montré plus bas : ici, seulement ce que l'utilisateur a écrit.
        val note = Bloc.lire(tache.note)
        if (note.deLUtilisateur.isBlank()) {
            Text(stringResource(R.string.pas_de_note), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
        } else {
            // La note se copie : pratique pour reprendre un numéro de dossier.
            SelectionContainer {
                Text(note.deLUtilisateur, style = MaterialTheme.typography.bodyMedium, lineHeight = 22.sp, color = c.texte)
            }
        }
        tache.echeance?.let { echeance ->
            val (texte, retard) = echeanceCourte(contexte, echeance)
            Row { if (retard) PastilleRetard(texte) else Pastille(texte) }
        }
    }

    // Ce que j'écris, ou écrirais, à la fin de la note : mes liens, mon point, mes questions et tes réponses.
    val prevu = remember(suivi) { Bloc.composer(suivi.liens, suivi.avis) }
    val abime = Bloc.lire(tache.note) is Bloc.Note.Abimee
    if (abime) {
        BlocAbime()
    } else if (modele.cleIa && prevu.isNotEmpty()) {
        TitreSection(stringResource(R.string.note_de_la_tache))
        Carte(espacement = 8.dp) {
            Aide(stringResource(if (modele.modeTest) R.string.bloc_mode_test else R.string.bloc_ecrit))
            Text(
                (listOf(Bloc.DEBUT) + prevu + Bloc.FIN).joinToString("\n"),
                style = MaterialTheme.typography.bodySmall, lineHeight = 20.sp, color = c.texte,
            )
        }
    }
}

/**
 * Les mails d'une tâche, sans quitter son écran : ce que je cherche, de quoi l'ajuster, et les
 * dernières conversations trouvées. Le reste s'ouvre avec « Voir les 6 mails ».
 */
@Composable
private fun SectionRecherche(modele: TachesViewModel, tache: Tache, suivi: Suivi, mails: List<Mail>, boite: Boolean, periode: Int, sorties: SortiesTache) {
    val c = Kit.couleurs
    val conversations = remember(mails) { Regles.conversations(mails) }
    val combien = suivi.mails.size
    TitreSection(if (combien == 0) stringResource(R.string.details_mails) else pluralStringResource(R.plurals.mails_section, combien, combien))
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (suivi.aRelier) Aide(stringResource(R.string.sans_lien)) else Text(stringResource(R.string.je_cherche_avec), style = MaterialTheme.typography.titleMedium, color = c.texte)
            // Sans lien, la carte « À toi » propose déjà les mots du titre.
            PucesDesLiens(modele, tache, suivi, proposer = false, boite)
            // Des mails affichés se passent de phrase, sauf pendant que j'en cherche d'autres.
            if (!suivi.aRelier && (conversations.isEmpty() || tache.cle in modele.enRecherche)) Aide(ouEnEstLaRecherche(modele, tache, suivi, boite, periode))
        }
        conversations.take(CONVERSATIONS_MONTREES).forEach { conversation ->
            Separateur()
            LigneConversation(conversation, sorties)
        }
        if (conversations.size > CONVERSATIONS_MONTREES) {
            Separateur()
            LigneReglage(pluralStringResource(R.plurals.voir_les_mails, combien, combien), onClick = { sorties.onVolet(Volet.MAILS) })
        }
    }
}

/** Les conversations montrées sur l'écran de la tâche ; les autres sont derrière « Voir les 6 mails ». */
private const val CONVERSATIONS_MONTREES = 2

@Composable
private fun LigneConversation(conversation: Conversation, sorties: SortiesTache) = LigneReglage(
    conversation.objet.ifBlank { stringResource(R.string.mail_sans_objet) },
    sousTitre = resumeDe(conversation), onClick = { sorties.onConversation(conversation) },
)

/** Ce que la recherche a donné pour une tâche reliée, ou pourquoi elle n'a rien donné. */
@Composable
private fun ouEnEstLaRecherche(modele: TachesViewModel, tache: Tache, suivi: Suivi, boite: Boolean, periode: Int): String = when {
    !boite -> stringResource(R.string.liens_sans_boite)
    tache.cle in modele.enRecherche -> stringResource(R.string.je_cherche)
    suivi.cherche == 0L -> stringResource(R.string.liens_pas_cherche)
    suivi.mails.isEmpty() -> stringResource(R.string.mails_aucun_sur, nomDeLaPeriode(periode))
    else -> pluralStringResource(R.plurals.mails_trouves_sur, suivi.mails.size, suivi.mails.size, nomDeLaPeriode(periode))
}

/**
 * Les contacts, domaines et mots d'une tâche : toucher pour retirer, « + Ajouter » pour en mettre
 * d'autres. [proposer] : montrer aussi les mots du titre qui ramènent des mails.
 */
@Composable
private fun PucesDesLiens(modele: TachesViewModel, tache: Tache, suivi: Suivi, proposer: Boolean, boite: Boolean) {
    var relier by rememberSaveable { mutableStateOf(false) }
    var retirer by remember { mutableStateOf<Lien?>(null) }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        suivi.liens.tous.forEach { lien ->
            val dit = stringResource(R.string.lien_dit, nomDuLien(lien))
            Puce(
                when (lien) {
                    is Lien.Contact -> lien.texte
                    is Lien.Domaine -> stringResource(R.string.puce_domaine, lien.texte)
                    is Lien.Mot -> stringResource(R.string.puce_mot, lien.texte)
                },
                Modifier.semantics { contentDescription = dit },
            ) { retirer = lien }
        }
        if (proposer) {
            suivi.mots.filter { it.mails > 0 }.forEach { mot ->
                val combien = pluralStringResource(R.plurals.mails, mot.mails, mot.mails)
                val dit = stringResource(R.string.ajouter_le_mot_dit, mot.mot, combien)
                Puce(stringResource(R.string.ajouter_le_mot, mot.mot, combien), Modifier.semantics { contentDescription = dit }) {
                    modele.relier(tache.cle, Lien.Mot(mot.mot))
                }
            }
        }
        val dit = stringResource(R.string.lien_ajouter_dit)
        PetitBouton(stringResource(R.string.lien_ajouter), { relier = true }, Modifier.semantics { contentDescription = dit })
    }
    if (relier) PanneauRelier(modele, tache.cle, suivi, boite, onFermer = { relier = false })
    retirer?.let { lien -> PanneauLien(lien, onRetirer = { modele.delier(tache.cle, lien) }, onFermer = { retirer = null }) }
}

/** Où je cherche, qui a écrit là-dessus, et les contacts trouvés sur le Web. */
@Composable
private fun SectionLiens(modele: TachesViewModel, tache: Tache, suivi: Suivi, boite: Boolean, periode: Int, sorties: SortiesTache) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    TitreSection(stringResource(R.string.liens))
    Carte(espacement = 6.dp) {
        if (suivi.aRelier) {
            Text(stringResource(R.string.ou_chercher), style = MaterialTheme.typography.titleMedium, color = c.texte)
            Text(stringResource(R.string.sans_lien), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
        }
        PucesDesLiens(modele, tache, suivi, proposer = suivi.aRelier && boite, boite)
        if (!suivi.aRelier) Aide(ouEnEstLaRecherche(modele, tache, suivi, boite, periode))
    }
    if (!boite) PetitBouton(stringResource(R.string.boite_ajouter), sorties.onBoite, Modifier.padding(top = 10.dp))
    if (boite && !suivi.aRelier && suivi.autres.isNotEmpty()) {
        TitreSection(stringResource(R.string.ils_ont_ecrit))
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            suivi.autres.forEachIndexed { i, trouve ->
                if (i > 0) Separateur()
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(trouve.nom(), style = MaterialTheme.typography.bodyLarge, color = c.texte)
                        Aide(pluralStringResource(R.plurals.mails, trouve.mails, trouve.mails) + " · " + dernierLe(contexte, trouve.dernier))
                    }
                    val dit = stringResource(R.string.rattacher_dit, trouve.nom())
                    PetitBouton(stringResource(R.string.rattacher), { modele.relier(tache.cle, Lien.Contact(trouve.qui.adresse)) }, Modifier.semantics { contentDescription = dit })
                }
            }
        }
        if (!suivi.liens.aQuelquUn) Aide(stringResource(R.string.rattacher_aide), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
    }
    // La recherche de contacts demande une clé Claude ; ce qu'elle a déjà trouvé reste affiché.
    if (modele.cleIa || suivi.recherche != null) {
        SectionWeb(suivi.recherche, suivi.liens, sorties.onChercher, onRattacher = { modele.rattacher(tache.cle, it) }, onSource = sorties.onSource)
    }
}

/** Les pièces jointes des mails et les fichiers rangés dans la tâche, avec ce que l'IA en a lu. */
@Composable
private fun SectionFichiers(modele: TachesViewModel, tache: Tache, suivi: Suivi, mails: List<Mail>, pages: Int) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    TitreSection(stringResource(R.string.pdf_et_photos))
    val pieces = mails.flatMap { mail -> mail.pieces.map { mail to it } }
    if (pieces.isEmpty() && suivi.fichiers.isEmpty()) {
        Carte(espacement = 4.dp) {
            Text(stringResource(R.string.fichiers_aucun), style = MaterialTheme.typography.bodyLarge, color = c.texte)
            Aide(stringResource(R.string.fichiers_aucun_aide))
        }
    } else {
        val lectures = suivi.avis?.lectures.orEmpty().associateBy { it.ref }
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            var premier = true
            pieces.sortedByDescending { it.first.date }.forEach { (mail, piece) ->
                if (!premier) Separateur()
                premier = false
                val quand = jourRecent(contexte, mail.date)
                val origine = if (mail.envoye) stringResource(R.string.fichier_envoye, quand) else stringResource(R.string.fichier_recu, mail.de.nom.ifBlank { mail.de.adresse }, quand)
                LigneReglage(
                    piece.nom, sousTitre = listOfNotNull(origine, lectures[Lecture.duMail(mail.cle, piece.chemin)]?.let { lecture(it, pages) }).joinToString(" · "),
                    onClick = { modele.montrer(mail, piece) }, chevron = false,
                )
            }
            suivi.fichiers.forEach { fichier ->
                if (!premier) Separateur()
                premier = false
                LigneReglage(
                    fichier.nom,
                    sousTitre = listOfNotNull(stringResource(R.string.fichier_ajoute, jourRecent(contexte, fichier.modifie)), lectures[Lecture.duDossier(fichier.nom)]?.let { lecture(it, pages) }).joinToString(" · "),
                    onClick = { modele.montrer(tache.cle, fichier) }, chevron = false,
                )
            }
        }
        suivi.dossier?.let { Aide(stringResource(R.string.fichiers_dossier, Fichiers.DOSSIER, it), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp)) }
    }
}

@Composable
private fun SectionMails(modele: TachesViewModel, tache: Tache, suivi: Suivi, mails: List<Mail>, boite: Boolean, periode: Int, sorties: SortiesTache) {
    val c = Kit.couleurs
    val conversations = remember(mails) { Regles.conversations(mails) }
    TitreSection(stringResource(R.string.mails_lies))
    if (conversations.isEmpty()) {
        Carte {
            Text(
                if (suivi.aRelier) stringResource(R.string.mails_relie_dabord) else ouEnEstLaRecherche(modele, tache, suivi, boite, periode),
                style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire,
            )
        }
    } else {
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            conversations.forEachIndexed { i, conversation ->
                if (i > 0) Separateur()
                LigneConversation(conversation, sorties)
            }
        }
    }
}

/** « Lu · 2 pages », ou pourquoi le fichier n'est pas parti vers l'IA : rien n'est tronqué en silence. */
@Composable
fun lecture(lecture: Lecture, limite: Int): String = when (lecture.raison) {
    null -> if (lecture.pages > 1) pluralStringResource(R.plurals.lu_pages, lecture.pages, lecture.pages) else stringResource(R.string.lu)
    PasLu.TROP_DE_PAGES -> stringResource(R.string.pas_lu_pages, lecture.pages, limite)
    PasLu.PLUS_DE_PLACE -> stringResource(R.string.pas_lu_place, limite)
    PasLu.TROP_LOURD -> stringResource(R.string.pas_lu_lourd)
    PasLu.ILLISIBLE -> stringResource(R.string.pas_lu_illisible)
    PasLu.INTROUVABLE -> stringResource(R.string.pas_lu_introuvable)
}

/** « 90 jours », « 6 mois », « 1 an ». */
@Composable
fun nomDeLaPeriode(jours: Int): String = when (jours) {
    180 -> stringResource(R.string.periode_6_mois)
    365 -> stringResource(R.string.periode_1_an)
    else -> pluralStringResource(R.plurals.periode_jours, jours, jours)
}

/** « Martin Couverture · 2 mails · dernier jeudi », ou « Martin Couverture · jeudi » pour un seul mail. */
@Composable
fun resumeDe(conversation: Conversation): String {
    val contexte = LocalContext.current
    val qui = conversation.mails.flatMap { it.autres }.distinctBy { it.adresse }.firstOrNull()?.let { it.nom.ifBlank { it.adresse } }
    val quand = jourRecent(contexte, conversation.dernier.date)
    return listOfNotNull(
        qui,
        if (conversation.mails.size > 1) pluralStringResource(R.plurals.mails, conversation.mails.size, conversation.mails.size) + " · " + dernierLe(contexte, conversation.dernier.date) else quand,
    ).joinToString(" · ")
}

/**
 * Une conversation, du plus ancien mail au plus récent, en texte. Rien n'y est marqué comme lu.
 * Maquette : maquettes/06-etape-2-c-*.png, écran 9.
 */
@Composable
fun EcranConversation(modele: TachesViewModel, conversation: Conversation, bandeau: SnackbarHostState, onRetour: () -> Unit, onEcarter: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(conversation.objet.ifBlank { stringResource(R.string.mail_sans_objet) }, onRetour)
            if (modele.travail != null) {
                val dit = stringResource(R.string.travail_en_cours)
                LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = dit }, color = c.accent, trackColor = c.separateur)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // L'en-tête coupe un objet trop long : il est redonné ici en entier.
                Text(
                    conversation.objet.ifBlank { stringResource(R.string.mail_sans_objet) }, style = MaterialTheme.typography.titleMedium,
                    color = c.texte, modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp),
                )
                conversation.mails.forEach { mail ->
                    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(
                                    R.string.mail_de_quand,
                                    if (mail.envoye) stringResource(R.string.toi) else mail.de.nom.ifBlank { mail.de.adresse },
                                    jourLong(contexte, mail.date),
                                ),
                                style = MaterialTheme.typography.labelLarge, color = c.texteSecondaire,
                            )
                            val texte = mail.texte
                            when {
                                texte == null -> Text(stringResource(R.string.mail_pas_lu), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
                                texte.isBlank() -> Text(stringResource(R.string.mail_sans_texte), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
                                else -> SelectionContainer { Text(texte.trim(), style = MaterialTheme.typography.bodyMedium, lineHeight = 22.sp, color = c.texte) }
                            }
                        }
                        mail.pieces.forEach { piece ->
                            Separateur()
                            LigneReglage(
                                piece.nom, sousTitre = Formatter.formatShortFileSize(contexte, piece.taille.toLong()),
                                onClick = { modele.montrer(mail, piece) }, chevron = false,
                            )
                        }
                    }
                }
                BoutonSecondaire(stringResource(R.string.ecarter), onEcarter, Modifier.padding(top = 10.dp))
                Text(
                    stringResource(R.string.ecarter_aide), style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 24.dp),
                )
            }
        }
    }
}
