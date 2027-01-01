package io.github.auborddulit.magnumpa.taches

import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.ia.Bloc
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.liens.Liens
import io.github.auborddulit.magnumpa.liens.Regles
import io.github.auborddulit.magnumpa.mail.BoiteOuverte
import io.github.auborddulit.magnumpa.mail.CompteMail
import io.github.auborddulit.magnumpa.mail.ConnexionImap
import io.github.auborddulit.magnumpa.mail.Domaines
import io.github.auborddulit.magnumpa.mail.Mail
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.mail.Piece
import io.github.auborddulit.magnumpa.mail.RechercheRefusee
import io.github.auborddulit.magnumpa.mail.Releve
import io.github.auborddulit.magnumpa.mail.Trouve
import io.github.auborddulit.magnumpa.nextcloud.Compte
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.nextcloud.Resultat
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Le dossier des envoyés : [choisi] à la main, ou [trouve] tout seul au dernier essai. */
data class Envoyes(val choisi: String? = null, val trouve: String? = null) {
    val nom: String? get() = choisi ?: trouve

    fun versTexte(): String = JSONObject().putOpt("choisi", choisi).putOpt("trouve", trouve).toString()

    companion object {
        fun depuisTexte(texte: String?): Envoyes = try {
            texte?.let(::JSONObject)?.let { Envoyes(it.optString("choisi").takeIf(String::isNotEmpty), it.optString("trouve").takeIf(String::isNotEmpty)) } ?: Envoyes()
        } catch (_: JSONException) {
            Envoyes()
        }
    }
}

/**
 * Ce que la suite du passage a donné, après la lecture des tâches. Une panne laisse chaque tâche dans
 * son dernier état connu (règle 10). [ratees] : les tâches dont les mails n'ont pas pu être lus, quand
 * d'autres l'ont été ; vide si la boîte entière est restée fermée.
 */
data class Constat(val mailsLies: Int = 0, val mail: PanneMail? = null, val fichiers: Panne? = null, val ratees: Set<String> = emptySet()) {
    /** Vrai si rien n'est sûr pour aucune tâche : l'assistant ne doit faire aucun point. */
    val bloque: Boolean get() = fichiers != null || (mail != null && ratees.isEmpty())
}

/** Ce que le dernier passage n'a pas pu lire : les tâches, la boîte, les fichiers, ou les mails de quelques tâches ([nonLues]). */
data class Pannes(val taches: Panne? = null, val boite: PanneMail? = null, val fichiers: Panne? = null, val nonLues: Set<String> = emptySet()) {
    fun versTexte(): String = JSONObject()
        .putOpt("taches", taches?.name).putOpt("boite", boite?.name).putOpt("fichiers", fichiers?.name)
        .put("nonLues", JSONArray(nonLues)).toString()

    companion object {
        fun depuisTexte(texte: String): Pannes? = try {
            val o = JSONObject(texte)
            val cles = o.optJSONArray("nonLues") ?: JSONArray()
            Pannes(
                Panne.entries.firstOrNull { it.name == o.optString("taches") }, PanneMail.entries.firstOrNull { it.name == o.optString("boite") },
                Panne.entries.firstOrNull { it.name == o.optString("fichiers") }, (0 until cles.length()).map(cles::getString).toSet(),
            )
        } catch (_: JSONException) {
            null // gardé par une version d'avant, ou abîmé
        }
    }
}

/** Ce que la boîte propose pour un texte écrit dans « Relier… ». */
data class Propositions(
    val texte: String,
    /** Les personnes dont le nom ou l'adresse contient le texte. */
    val gens: List<Trouve> = emptyList(),
    /** Leurs entreprises, avec le nombre de mails de chacune. Jamais un domaine partagé. */
    val entreprises: List<MotCompte> = emptyList(),
    /** Le nombre de mails qui parlent du texte, ou null s'il n'a pas été cherché comme un mot. */
    val mot: Int? = null,
)

/**
 * La suite du passage : pour chaque tâche, les fichiers de son dossier et les mails que ses liens
 * ramènent. Tout est lecture, dans la boîte comme dans Nextcloud ; la seule écriture de ce fichier
 * est le rangement d'un PDF ou d'une photo que l'utilisateur vient d'importer lui-même ([ranger]).
 */
class Enquete(
    private val coffre: CoffreFort,
    private val suivis: Suivis,
    private val imap: ConnexionImap = ConnexionImap(),
    private val fichiers: Fichiers = Fichiers(),
    /** La période de recherche, en jours. */
    private val periode: () -> Int = { PERIODE },
    private val horloge: () -> Long = System::currentTimeMillis,
) {
    fun boite(): CompteMail? = coffre.lire(CoffreFort.BOITE)?.let(CompteMail::depuisTexte)

    fun envoyes(): Envoyes = Envoyes.depuisTexte(coffre.lire(CoffreFort.ENVOYES))

    /** Ce que le dernier passage n'a pas pu lire. */
    fun pannes(): Pannes = coffre.lire(CoffreFort.PANNES)?.let(Pannes::depuisTexte) ?: Pannes()

    /** Garde ce que ce passage n'a pas pu lire : rien n'étant relu à l'ouverture, l'accueil le dit d'après cela. */
    fun retenir(pannes: Pannes) { if (pannes == Pannes()) coffre.effacer(CoffreFort.PANNES) else coffre.ecrire(CoffreFort.PANNES, pannes.versTexte()) }

    /** Vrai si un Nextcloud est réglé. */
    fun nextcloud(): Boolean = compte() != null

    private fun compte(): Compte? = coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte)

    private fun depuis(): Long = horloge() - periode() * JOUR

    /**
     * Lit les fichiers et les mails de [taches]. [avance] dit où en est la lecture de la boîte :
     * « tâche 2 sur 6 ». Un seul passage à la fois.
     *
     * Une recherche refusée ou une liaison coupée pendant une tâche ne prive pas les suivantes de leurs
     * mails : la lecture reprend à la prochaine, et s'arrête après [COUPURES] coupures de suite.
     */
    fun passer(taches: List<Tache>, avance: (Int, Int) -> Unit = { _, _ -> }): Constat = synchronized(verrou) {
        reprendreLesLiens(taches)
        val panneFichiers = lireLesFichiers(taches)
        val boite = boite() ?: return Constat(fichiers = panneFichiers)
        val depuis = depuis()
        var lies = 0
        var stockage = false
        var panne: PanneMail? = null
        val ratees = mutableSetOf<String>()
        var i = 0
        var coupures = 0
        while (i < taches.size) {
            var enTache = false
            val lecture = imap.ouvrir(boite, envoyes().choisi) { ouverte ->
                noterEnvoyes(ouverte.envoyes)
                enTache = true
                while (i < taches.size) {
                    val tache = taches[i]
                    avance(i + 1, taches.size)
                    try {
                        lies += chercher(ouverte, tache, depuis) ?: run { stockage = true; throw Illisible() }
                        coupures = 0
                    } catch (_: RechercheRefusee) {
                        panne = PanneMail.RECHERCHE_REFUSEE
                        ratees += tache.cle
                    }
                    i++
                }
            }
            // Une liaison qui casse en se refermant, tout étant lu, n'enlève rien.
            if (lecture !is Releve.Rate || i >= taches.size) break
            panne = if (stockage) PanneMail.STOCKAGE else lecture.panne
            if (stockage || (!enTache && i == 0)) { ratees.clear(); break }
            // Coupée au milieu d'une tâche : on la saute. Coupée avant d'en reprendre une, ou trop souvent : on s'arrête là.
            if (enTache && ++coupures < COUPURES) { ratees += taches[i].cle; i++ } else { ratees += taches.drop(i).map { it.cle }; break }
        }
        suivis.nettoyer()
        Constat(lies, mail = panne, fichiers = panneFichiers, ratees = ratees)
    }

    /**
     * Sur un téléphone où une tâche n'a encore jamais eu de lien, reprend ceux que l'app avait
     * recopiés dans son bloc, à la fin de la note : ils survivent ainsi à un changement de téléphone.
     */
    private fun reprendreLesLiens(taches: List<Tache>) {
        for (tache in taches) {
            val avant = suivis.lire(tache.cle)
            if (!avant.liens.vide || avant.touche) continue
            val notes = (Bloc.lire(tache.note) as? Bloc.Note.Avec)?.let { Bloc.liens(it.lignes) } ?: continue
            if (!notes.vide) suivis.changer(tache.cle) { if (it.liens.vide && !it.touche) it.copy(liens = notes) else it }
        }
    }

    /** Le téléphone n'a pas pu garder ce qui a été lu : le passage s'arrête, comme pour une coupure. */
    private class Illisible : RuntimeException()

    /** Cherche les mails d'une tâche et les garde. Rend leur nombre, ou null si le téléphone n'a pas pu les garder. */
    private fun chercher(boite: BoiteOuverte, tache: Tache, depuis: Long): Int? {
        val avant = suivis.lire(tache.cle)
        val liens = avant.liens
        if (liens.vide) {
            // Sans lien, rien n'est lu : la boîte dit seulement combien de mails parlent des mots du titre.
            val mots = Regles.motsDuTitre(tache.titre).map { MotCompte(it, boite.compter(it, depuis)) }.filter { it.mails > 0 }
            return suivis.changer(tache.cle) { if (it.liens == liens) it.sansMails().copy(mots = mots, cherche = horloge()) else it }?.let { 0 }
        }
        val trouves = boite.chercher(liens, depuis, MAILS + minOf(avant.ecartes.size, MAILS)).filterNot { Regles.ecarte(it, avant.ecartes) }.take(MAILS)
        // Avec un contact et un mot, ceux qui écrivent sur le sujet sans être rattachés restent proposés.
        val surLeSujet = if (liens.aQuelquUn && liens.mots.isNotEmpty()) boite.chercher(Liens(mots = liens.mots), depuis, 2 * MAILS).filterNot { Regles.ecarte(it, avant.ecartes) } else emptyList()
        val connus = suivis.mails(trouves.map { it.cle }).filter { it.texte != null }.associateBy { it.cle }
        val complets = trouves.map { connus[it.cle]?.takeIf { connu -> connu.uid == it.uid && connu.validite == it.validite && connu.envoye == it.envoye && connu.dossier == it.dossier } ?: boite.completer(it) }
        if (!suivis.garder(complets)) return null
        val moi = boite()?.adresse.orEmpty()
        return suivis.changer(tache.cle) { actuel ->
            // Les liens ont changé pendant la lecture : ce résultat n'est plus le bon, un autre passage suit.
            if (actuel.liens != liens) actuel else actuel.copy(
                mails = complets.filterNot { Regles.ecarte(it, actuel.ecartes) }.map { it.cle },
                jointes = complets.sumOf { it.pieces.size },
                autres = Regles.aRattacher(complets + surLeSujet, liens, moi).take(AUTRES),
                mots = emptyList(), cherche = horloge(), dernierMail = complets.maxOfOrNull { it.date } ?: 0,
            )
        }?.mails?.size
    }

    private fun noterEnvoyes(trouve: String?) {
        val avant = envoyes()
        if (avant.trouve != trouve) coffre.ecrire(CoffreFort.ENVOYES, avant.copy(trouve = trouve).versTexte())
    }

    /** Les fichiers du dossier de chaque tâche. Sans compte Nextcloud, ou en cas de panne, rien ne change. */
    private fun lireLesFichiers(taches: List<Tache>): Panne? {
        val compte = compte() ?: return null
        val presents = when (val r = fichiers.dossiers(compte)) {
            is Resultat.Reussi -> r.valeur
            is Resultat.Rate -> return r.panne
        }
        for (tache in taches) {
            val dossier = dossierDe(tache)
            if (dossier !in presents) {
                suivis.changer(tache.cle) { if (it.fichiers.isEmpty()) it else it.copy(fichiers = emptyList()) } ?: return Panne.STOCKAGE
                continue
            }
            val lus = when (val r = fichiers.lister(compte, dossier)) {
                is Resultat.Reussi -> r.valeur
                is Resultat.Rate -> return r.panne
            }
            suivis.changer(tache.cle) { it.copy(dossier = dossier, fichiers = lus) } ?: return Panne.STOCKAGE
        }
        return null
    }

    /**
     * Le dossier d'une tâche dans `Assistant-IA/` : celui déjà fixé, sinon son titre nettoyé. Deux
     * tâches du même titre n'ont pas le même dossier : la seconde reçoit un numéro.
     */
    fun dossierDe(tache: Tache): String {
        val tous = suivis.tous()
        tous[tache.cle]?.dossier?.let { return it }
        val pris = tous.values.filter { it.cle != tache.cle }.mapNotNull { it.dossier }.toSet()
        val nom = Fichiers.nomNet(tache.titre, SANS_TITRE)
        return generateSequence(1) { it + 1 }.map { if (it == 1) nom else Fichiers.numerote(nom, it) }.first { it !in pris }
    }

    /**
     * Range dans le dossier de la tâche un PDF ou une photo que l'utilisateur vient d'importer lui-même.
     * Permis en mode test (règle 5). Rend le dossier et le nom sous lequel le fichier est rangé.
     */
    fun ranger(tache: Tache, nom: String, octets: ByteArray, type: String): Resultat<Pair<String, String>> {
        val compte = compte() ?: return Resultat.Rate(Panne.IDENTIFIANTS_REFUSES)
        val dossier = dossierDe(tache)
        val range = when (val r = fichiers.ranger(compte, dossier, nom, octets, type)) {
            is Resultat.Reussi -> r.valeur
            is Resultat.Rate -> return r
        }
        // Le fichier est rangé : s'il ne peut pas être relu tout de suite, le prochain passage le montrera.
        val lus = (fichiers.lister(compte, dossier) as? Resultat.Reussi)?.valeur
        suivis.changer(tache.cle) { it.copy(dossier = dossier, fichiers = lus ?: it.fichiers) }
        return Resultat.Reussi(dossier to range)
    }

    /** Le contenu d'un fichier du dossier de la tâche, pour l'ouvrir. Null s'il a disparu ou s'il est trop gros. */
    fun fichier(tache: Tache, nom: String): Resultat<ByteArray?> {
        val compte = compte() ?: return Resultat.Rate(Panne.IDENTIFIANTS_REFUSES)
        return fichiers.lire(compte, dossierDe(tache), nom, TAILLE_MAX.toLong())
    }

    /** Le contenu d'une pièce jointe, pour l'ouvrir. Null si elle a disparu ou si elle est trop grosse. */
    fun piece(mail: Mail, piece: Piece): Releve<ByteArray?> {
        val boite = boite() ?: return Releve.Rate(PanneMail.IDENTIFIANTS_REFUSES)
        return imap.ouvrir(boite, envoyes().choisi) { it.piece(mail, piece, TAILLE_MAX) }
    }

    /** Ce que la boîte connaît de [texte] : des personnes, leurs entreprises, et les mails qui en parlent. */
    fun proposer(texte: String): Releve<Propositions> {
        val boite = boite() ?: return Releve.Rate(PanneMail.IDENTIFIANTS_REFUSES)
        val depuis = depuis()
        return imap.ouvrir(boite, envoyes().choisi) { ouverte ->
            val gens = ouverte.correspondants(texte, depuis)
            val entreprises = gens.map { it.qui.domaine }.distinct().filter { it.isNotEmpty() && !Domaines.partage(it) }.take(2)
                .map { MotCompte(it, ouverte.compterDe(it, depuis)) }
            val mot = (Lien.lire(texte) as? Lien.Mot)?.let { ouverte.compter(it.texte, depuis) }
            Propositions(texte, gens, entreprises, mot)
        }
    }


    companion object {
        private val verrou = Any()
        const val JOUR = 24 * 3600 * 1000L
        /** La période de recherche par défaut, en jours. */
        const val PERIODE = 90
        /** Le nombre de mails liés gardés par tâche, au plus. */
        const val MAILS = 20
        private const val AUTRES = 8
        /** Le nombre de liaisons coupées de suite qui arrête la lecture de la boîte. */
        private const val COUPURES = 2
        /** Au-delà, un PDF ou une photo n'est ni rangé ni ouvert : l'app le dit, au lieu de le tronquer. */
        const val TAILLE_MAX = 30 * 1024 * 1024
        /** Le dossier d'une tâche sans titre. */
        const val SANS_TITRE = "Tâche sans titre"
    }
}
