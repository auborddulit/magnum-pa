package io.github.auborddulit.magnumpa

import android.content.ActivityNotFoundException
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Pastille
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.ia.Bloc
import io.github.auborddulit.magnumpa.ia.Brouillon
import io.github.auborddulit.magnumpa.ia.Lecture
import io.github.auborddulit.magnumpa.ia.PasLu
import io.github.auborddulit.magnumpa.liens.Conversation
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.liens.Regles
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.taches.Suivi
import io.github.auborddulit.magnumpa.taches.Tache
import java.io.File
import io.github.auborddulit.kit.CadreEcran
import io.github.auborddulit.kit.montrer

/**
 * Une tâche : ce qu'elle dit, où je cherche, qui a écrit dessus, ses PDF et photos, ses mails liés.
 * Avec l'assistant, son point vient d'abord, puis ce qui attend l'utilisateur, les devis et les brouillons.
 * Maquettes : maquettes/06-etape-2-b-*.png, écrans 6 et 8 ; maquettes/06-etape-2-c-*.png, écrans 10 et 12 ;
 * maquettes/07-etape-3-c-*.png, écran 8 ; maquettes/07-etape-3-d-*.png, écran 12.
 */
@Composable
fun EcranTache(
    modele: TachesViewModel, tache: Tache, boite: Boolean, periode: Int, bandeau: SnackbarHostState,
    onRetour: () -> Unit, onBoite: () -> Unit, onConversation: (Conversation) -> Unit,
    onBrouillon: (Brouillon) -> Unit = {}, onDevis: (Int) -> Unit = {}, pages: Int = Preferences.PAGES,
    /** « Chercher sur le Web », et la page d'où vient un contact trouvé, à ouvrir dans le navigateur. */
    onChercher: () -> Unit = {}, onSource: (String) -> Unit = {},
) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    val titre = tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) }
    val suivi = modele.suivi[tache.cle] ?: Suivi(tache.cle)
    val mails = modele.mails.takeIf { modele.ouverte == tache.cle }.orEmpty()
    val conversations = remember(mails) { Regles.conversations(mails) }
    val cherche = tache.cle in modele.enRecherche
    val sur = nomDeLaPeriode(periode)
    LaunchedEffect(tache.cle) { modele.ouvrir(tache.cle) }

    var relier by rememberSaveable { mutableStateOf(false) }
    var ajouter by rememberSaveable { mutableStateOf(false) }
    var retirer by remember { mutableStateOf<Lien?>(null) }

    // « Ajouter » : un fichier déjà sur le téléphone, ou une photo prise tout de suite.
    val choisir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) modele.importer(tache.cle, uri) }
    var enPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    val photographier = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { prise ->
        val fichier = enPhoto?.let(::File)
        enPhoto = null
        if (fichier != null) { if (prise) modele.rangerLaPhoto(tache.cle, fichier) else fichier.delete() }
    }
    fun choisirUnFichier() {
        try { choisir.launch(Importer.GENRES) } catch (_: ActivityNotFoundException) { modele.dire(Raison.SANS_LECTEUR) }
    }
    fun prendreUnePhoto() {
        val (fichier, adresse) = Importer.nouvellePhoto(contexte) ?: return modele.dire(Raison.TELEPHONE)
        enPhoto = fichier.path
        try { photographier.launch(adresse) } catch (_: ActivityNotFoundException) { enPhoto = null; modele.dire(Raison.SANS_APPAREIL_PHOTO) }
    }

    val mesure = rememberTextMeasurer()
    val styleTitre = MaterialTheme.typography.titleLarge
    CadreEcran(
        bandeau = bandeau,
        boutonFlottant = {
            val dit = stringResource(R.string.ajouter_dit)
            BoutonFlottant(stringResource(R.string.ajouter), onClick = { ajouter = true }, modifier = Modifier.semantics { contentDescription = dit })
        },
    ) { marges ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(marges)) {
            // L'en-tête du kit tient sur une ligne : la flèche et ses marges prennent 60 dp.
            val place = with(LocalDensity.current) { (maxWidth - 60.dp).roundToPx() }.coerceAtLeast(0)
            val coupe = remember(titre, place, styleTitre) {
                mesure.measure(titre, styleTitre, overflow = TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = place)).hasVisualOverflow
            }
            Column(Modifier.fillMaxSize()) {
                EnTeteSecondaire(titre, onRetour)
                if (modele.travail != null) {
                    val dit = stringResource(R.string.travail_en_cours)
                    LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = dit }, color = c.accent, trackColor = c.separateur)
                }
                // La marge du bas laisse passer la dernière ligne au-dessus du bouton flottant.
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 96.dp)) {
                    val avis = suivi.avis
                    val prepare = tache.cle in modele.enPoint
                    modele.rates[tache.cle]?.let { panne ->
                        val (quoi, faire) = textes(panne)
                        Encadre(stringResource(quoi), stringResource(R.string.ia_rien_change, stringResource(faire)), null, Modifier.padding(top = 8.dp))
                    }
                    if (avis != null) {
                        TitreSection(stringResource(R.string.point_du, jourLong(contexte, avis.quand)))
                        Carte(espacement = 8.dp) {
                            SelectionContainer { Text(avis.point, style = MaterialTheme.typography.bodyLarge, lineHeight = 24.sp, color = c.texte) }
                            if (avis.prochaine.isNotBlank()) Aide(stringResource(R.string.prochaine_action, avis.prochaine))
                            if (avis.terminee) Aide(stringResource(R.string.semble_terminee_texte))
                            if (prepare) Aide(stringResource(R.string.je_prepare_la_suite))
                        }
                    } else if (prepare) {
                        Carte(Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.je_prepare_la_suite), style = MaterialTheme.typography.bodyLarge, color = c.texte) }
                    }
                    if (suivi.aConfirmer) {
                        TitreSection(stringResource(R.string.a_toi))
                        CarteAConfirmer(null, suivi, onOuvrir = null) { modele.lireTout(tache.cle) }
                        Aide(stringResource(R.string.a_confirmer_aide), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
                    } else if (avis != null && !prepare && (avis.ouvertes.isNotEmpty() || avis.prets.isNotEmpty())) {
                        TitreSection(stringResource(R.string.a_toi))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            avis.ouvertes.forEach { question -> CarteQuestion(null, question, null) { modele.repondre(tache.cle, question.id, it) } }
                            avis.prets.forEach { brouillon ->
                                CarteBrouillon(
                                    null, brouillon, null, onLire = { onBrouillon(brouillon) },
                                    onCopier = { if (copier(contexte, brouillon)) modele.copie(tache.cle, brouillon.id) else modele.dire(Raison.TELEPHONE) },
                                    onDeposer = if (boite) { { modele.deposer(tache.cle, brouillon.id) } } else null, occupe = modele.enDepot != null,
                                )
                            }
                        }
                    }
                    if (avis != null && avis.devis.isNotEmpty()) {
                        TitreSection(stringResource(R.string.devis))
                        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                            avis.devis.forEachIndexed { i, devis ->
                                if (i > 0) Separateur()
                                LigneReglage(
                                    devis.fournisseur.ifBlank { devis.fichier },
                                    sousTitre = listOf(devis.totalTtc, devis.validite.takeIf { it.isNotBlank() }?.let { stringResource(R.string.devis_valable, it) }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
                                    onClick = { onDevis(i) },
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
                                    onClick = { onBrouillon(brouillon) },
                                )
                            }
                        }
                    }

                    TitreSection(stringResource(R.string.tache))
                    Carte(espacement = 8.dp) {
                        // L'en-tête coupe un titre trop long : il est alors redonné ici en entier.
                        if (coupe) Text(titre, style = MaterialTheme.typography.titleMedium, color = c.texte)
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
                    val prevu = remember(suivi) { Bloc.composer(suivi.liens, suivi.avis, java.time.ZoneId.systemDefault()) }
                    val abime = Bloc.lire(tache.note) is Bloc.Note.Abimee
                    if (abime) {
                        Encadre(stringResource(R.string.bloc_abime), stringResource(R.string.bloc_abime_texte, Bloc.DEBUT, Bloc.FIN), stringResource(R.string.bloc_abime_intact), Modifier.padding(top = 10.dp))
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

                    TitreSection(stringResource(R.string.liens))
                    Carte(espacement = 6.dp) {
                        if (suivi.aRelier) {
                            Text(stringResource(R.string.ou_chercher), style = MaterialTheme.typography.titleMedium, color = c.texte)
                            Text(stringResource(R.string.sans_lien), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
                        }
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
                            if (suivi.aRelier && boite) {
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
                        when {
                            suivi.aRelier -> Unit
                            !boite -> Aide(stringResource(R.string.liens_sans_boite))
                            cherche -> Aide(stringResource(R.string.je_cherche))
                            suivi.cherche == 0L -> Aide(stringResource(R.string.liens_pas_cherche))
                            suivi.mails.isEmpty() -> Aide(stringResource(R.string.mails_aucun_sur, sur))
                            else -> Aide(pluralStringResource(R.plurals.mails_trouves_sur, suivi.mails.size, suivi.mails.size, sur))
                        }
                    }
                    if (!boite) PetitBouton(stringResource(R.string.boite_ajouter), onBoite, Modifier.padding(top = 10.dp))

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
                        SectionWeb(suivi.recherche, suivi.liens, onChercher, onRattacher = { modele.rattacher(tache.cle, it) }, onSource = onSource)
                    }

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

                    TitreSection(stringResource(R.string.mails_lies))
                    if (conversations.isEmpty()) {
                        Carte {
                            Text(
                                when {
                                    suivi.aRelier -> stringResource(R.string.mails_relie_dabord)
                                    !boite -> stringResource(R.string.liens_sans_boite)
                                    cherche -> stringResource(R.string.je_cherche)
                                    suivi.cherche == 0L -> stringResource(R.string.liens_pas_cherche)
                                    else -> stringResource(R.string.mails_aucun_sur, sur)
                                },
                                style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire,
                            )
                        }
                    } else {
                        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                            conversations.forEachIndexed { i, conversation ->
                                if (i > 0) Separateur()
                                LigneReglage(
                                    conversation.objet.ifBlank { stringResource(R.string.mail_sans_objet) },
                                    sousTitre = resumeDe(conversation), onClick = { onConversation(conversation) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (relier) PanneauRelier(modele, tache.cle, suivi, boite, onFermer = { relier = false })
    retirer?.let { lien -> PanneauLien(lien, onRetirer = { modele.delier(tache.cle, lien) }, onFermer = { retirer = null }) }
    if (ajouter) {
        Panneau(
            stringResource(R.string.ajouter_titre), null,
            listOf(
                Choix(stringResource(R.string.ajouter_photo), stringResource(R.string.ajouter_photo_aide), onClick = ::prendreUnePhoto),
                Choix(stringResource(R.string.ajouter_fichier), stringResource(R.string.ajouter_fichier_aide), onClick = ::choisirUnFichier),
            ),
            note = stringResource(R.string.ajouter_note, Fichiers.DOSSIER, suivi.dossier ?: Fichiers.nomNet(tache.titre, stringResource(R.string.tache_sans_titre))),
            onFermer = { ajouter = false },
        )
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
