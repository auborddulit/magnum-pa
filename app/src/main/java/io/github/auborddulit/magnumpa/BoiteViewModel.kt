package io.github.auborddulit.magnumpa

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.mail.CompteMail
import io.github.auborddulit.magnumpa.mail.ConnexionImap
import io.github.auborddulit.magnumpa.mail.Dossiers
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.mail.Releve
import io.github.auborddulit.magnumpa.mail.Securite
import io.github.auborddulit.magnumpa.mail.Vue
import io.github.auborddulit.magnumpa.taches.Envoyes
import io.github.auborddulit.magnumpa.taches.Suivis
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ce qui est écrit dans l'écran « Boîte mail ». Le mot de passe enregistré n'y revient jamais. */
data class FormulaireBoite(
    val adresse: String = "",
    val motDePasse: String = "",
    val serveur: String = "",
    /** Faux tant que le serveur suit l'adresse ; vrai dès que l'utilisateur l'a corrigé. */
    val serveurChoisi: Boolean = false,
    val identifiant: String = "",
    val securite: Securite = Securite.TLS,
    val port: String = Securite.TLS.port.toString(),
)

/** Ce que l'écran « Boîte mail » doit dire sous les champs : un champ à corriger, ou une panne de la boîte. */
sealed interface SouciBoite {
    enum class Champ { ADRESSE, MOT_DE_PASSE, SERVEUR, PORT, ENREGISTREMENT }
    data class Saisie(val champ: Champ) : SouciBoite
    data class Serveur(val panne: PanneMail) : SouciBoite
}

/** La boîte mail lue par l'app, et son dossier des envoyés. Repris de John McClean. */
class BoiteViewModel(
    application: Application,
    private val coffre: CoffreFort,
    private val suivis: () -> Suivis,
    /** Essaie une boîte ; le second réglage est le dossier des envoyés choisi à la main, s'il y en a un. */
    private val essayer: (CompteMail, String?) -> Releve<Dossiers>,
    private val fond: CoroutineDispatcher,
) : AndroidViewModel(application) {

    /** Celui qu'Android utilise ; l'autre sert aux essais. */
    constructor(application: Application) :
        this(
            application, CoffreFort(application), { Suivis.duTelephone(application) },
            { compte, envoyes -> ConnexionImap().tester(compte, envoyes, Preferences(application).periode) }, Dispatchers.IO,
        )

    private var enregistre: CompteMail? by mutableStateOf(coffre.lire(CoffreFort.BOITE)?.let(CompteMail::depuisTexte))

    /** Prévient que la boîte ou son dossier des envoyés a changé : les mails liés ne sont plus les bons. */
    var surChangement: () -> Unit = {}

    /** L'adresse de la boîte enregistrée, ou null s'il n'y en a pas. */
    val adresse: String? get() = enregistre?.adresse
    val serveur: String? get() = enregistre?.serveur

    var envoyes by mutableStateOf(Envoyes.depuisTexte(coffre.lire(CoffreFort.ENVOYES)))
        private set
    /** Le dossier où déposer les brouillons : trouvé par son rôle, ou montré par l'utilisateur. */
    var brouillons by mutableStateOf(Envoyes.depuisTexte(coffre.lire(CoffreFort.BROUILLONS)))
        private set
    /** Les dossiers de la boîte parmi lesquels choisir celui des envoyés, ou null tant qu'ils n'ont pas été lus. */
    var dossiers: List<String>? by mutableStateOf(null)
        private set

    /** Ce que le dernier essai a vu dans la boîte, ou null si elle n'a pas encore été regardée ainsi. */
    var vue: Vue? by mutableStateOf(Vue.depuisTexte(coffre.lire(CoffreFort.VUE)))
        private set

    var formulaire by mutableStateOf(FormulaireBoite())
        private set
    var enCours by mutableStateOf(false)
        private set
    var souci: SouciBoite? by mutableStateOf(null)
        private set
    /** Vrai juste après un enregistrement réussi, jusqu'à ce que le bandeau l'ait dit. */
    var reussite by mutableStateOf(false)
        private set
    /** Vrai juste après « Tester la connexion » réussi, jusqu'à ce que le bandeau l'ait dit. */
    var testReussi by mutableStateOf(false)
        private set

    /** À l'ouverture de l'écran : les champs repartent de zéro. */
    fun ouvrir() {
        if (enCours) return
        formulaire = FormulaireBoite()
        souci = null
        reussite = false
    }

    fun modifier(nouveau: FormulaireBoite) {
        if (enCours) return
        // Tant que le serveur n'est pas corrigé à la main, il suit l'adresse.
        formulaire = when {
            nouveau.serveur != formulaire.serveur -> nouveau.copy(serveurChoisi = nouveau.serveur.isNotBlank())
            nouveau.serveurChoisi -> nouveau
            else -> nouveau.copy(serveur = CompteMail.serveurPropose(nouveau.adresse))
        }
        souci = null
    }

    /** Le port suit la sécurité, sauf s'il a été choisi à la main. */
    fun choisirSecurite(securite: Securite) {
        val habituel = Securite.entries.any { it.port.toString() == formulaire.port.trim() }
        modifier(formulaire.copy(securite = securite, port = if (habituel) securite.port.toString() else formulaire.port))
    }

    /** Un passage vient de finir : il a pu trouver le dossier des envoyés, que les réglages affichent. */
    fun rafraichir() {
        if (enregistre != null && !enCours) {
            envoyes = Envoyes.depuisTexte(coffre.lire(CoffreFort.ENVOYES))
            brouillons = Envoyes.depuisTexte(coffre.lire(CoffreFort.BROUILLONS))
        }
    }

    fun reussiteDite() { reussite = false }

    fun testDit() { testReussi = false }

    fun enregistrerEtTester() {
        if (enCours || enregistre != null) return
        val compte = verifier() ?: return
        enCours = true
        souci = null
        viewModelScope.launch {
            when (val resultat = withContext(fond) { essayer(compte, null) }) {
                is Releve.Rate -> souci = SouciBoite.Serveur(resultat.panne)
                is Releve.Reussi -> {
                    val trouves = Envoyes(trouve = resultat.valeur.envoyes)
                    val pourBrouillons = Envoyes(trouve = resultat.valeur.brouillons)
                    val garde = withContext(fond) {
                        // Rien d'une boîte précédente ne doit se mêler à celle-ci.
                        suivis().oublierLaBoite()
                        coffre.ecrire(CoffreFort.ENVOYES, trouves.versTexte()) && coffre.ecrire(CoffreFort.BROUILLONS, pourBrouillons.versTexte()) &&
                            coffre.ecrire(CoffreFort.BOITE, compte.versTexte())
                    }
                    if (garde) {
                        enregistre = compte
                        envoyes = trouves
                        brouillons = pourBrouillons
                        dossiers = resultat.valeur.autres
                        noterVue(resultat.valeur.vue)
                        formulaire = FormulaireBoite()
                        reussite = true
                        surChangement()
                    } else {
                        souci = SouciBoite.Saisie(SouciBoite.Champ.ENREGISTREMENT)
                    }
                }
            }
            enCours = false
        }
    }

    /** « Tester la connexion » : relit la boîte enregistrée et ses dossiers. Rien n'y est modifié. */
    fun tester() = relire(dire = true)

    /** L'écran de la boîte s'ouvre : ce qu'il montre est rafraîchi s'il date. */
    fun regarder() {
        if (System.currentTimeMillis() - (vue?.quand ?: 0) !in 0 until FRAIS) relire(dire = false)
    }

    private suspend fun noterVue(nouvelle: Vue?) {
        if (nouvelle == null) return
        withContext(fond) { coffre.ecrire(CoffreFort.VUE, nouvelle.versTexte()) }
        vue = nouvelle
    }

    /** Lit les dossiers de la boîte, pour choisir celui des envoyés. */
    fun chercherLesDossiers() {
        if (dossiers == null) relire(dire = false)
    }

    private fun relire(dire: Boolean) {
        val compte = enregistre ?: return
        if (enCours) return
        enCours = true
        souci = null
        viewModelScope.launch {
            when (val resultat = withContext(fond) { essayer(compte, envoyes.choisi) }) {
                is Releve.Rate -> souci = SouciBoite.Serveur(resultat.panne)
                is Releve.Reussi -> {
                    dossiers = resultat.valeur.autres
                    noter(envoyes.copy(trouve = resultat.valeur.envoyes))
                    noterBrouillons(brouillons.copy(trouve = resultat.valeur.brouillons, choisi = brouillons.choisi?.takeIf { it in resultat.valeur.autres }))
                    noterVue(resultat.valeur.vue)
                    testReussi = dire
                }
            }
            enCours = false
        }
    }

    /** Montre à la main le dossier des envoyés. */
    fun choisirEnvoyes(nom: String) {
        if (enCours || nom == envoyes.nom) return
        viewModelScope.launch {
            noter(envoyes.copy(choisi = nom))
            surChangement()
        }
    }

    /** Montre à la main le dossier où déposer les brouillons. Les mails liés n'en dépendent pas. */
    fun choisirBrouillons(nom: String) {
        if (enCours || nom == brouillons.nom) return
        viewModelScope.launch { noterBrouillons(brouillons.copy(choisi = nom)) }
    }

    private suspend fun noterBrouillons(nouveaux: Envoyes) {
        if (nouveaux == brouillons) return
        if (withContext(fond) { coffre.ecrire(CoffreFort.BROUILLONS, nouveaux.versTexte()) }) brouillons = nouveaux
    }

    private suspend fun noter(nouveaux: Envoyes) {
        if (nouveaux == envoyes) return
        if (withContext(fond) { coffre.ecrire(CoffreFort.ENVOYES, nouveaux.versTexte()) }) envoyes = nouveaux
    }

    /** Efface du téléphone la boîte et ce qui venait d'elle. Les liens des tâches restent ; la boîte ne change pas. */
    fun oublier() {
        if (enCours) return
        enCours = true
        viewModelScope.launch {
            withContext(fond) {
                coffre.effacer(CoffreFort.BOITE)
                coffre.effacer(CoffreFort.ENVOYES)
                coffre.effacer(CoffreFort.BROUILLONS)
                coffre.effacer(CoffreFort.VUE)
                suivis().oublierLaBoite()
            }
            enregistre = null
            envoyes = Envoyes()
            brouillons = Envoyes()
            dossiers = null
            vue = null
            formulaire = FormulaireBoite()
            souci = null
            enCours = false
            surChangement()
        }
    }

    /** Le compte à essayer, ou null (et [souci] rempli) si un champ ne va pas. */
    private fun verifier(): CompteMail? {
        val f = formulaire
        val adresse = f.adresse.trim()
        val serveur = f.serveur.trim()
        val port = f.port.trim().toIntOrNull()?.takeIf { it in 1..65535 }
        val champ = when {
            !ADRESSE.matches(adresse) -> SouciBoite.Champ.ADRESSE
            f.motDePasse.isEmpty() -> SouciBoite.Champ.MOT_DE_PASSE
            !SERVEUR.matches(serveur) -> SouciBoite.Champ.SERVEUR
            port == null -> SouciBoite.Champ.PORT
            else -> return CompteMail(adresse.lowercase(), f.identifiant.trim().ifEmpty { adresse }, serveur, port, f.motDePasse, f.securite)
        }
        souci = SouciBoite.Saisie(champ)
        return null
    }

    private companion object {
        /** Ce que l'écran de la boîte montre reste bon pendant ce temps. */
        const val FRAIS = 15 * 60 * 1000L
        val ADRESSE = Regex("""[^\s@]+@[^\s@]+\.[^\s@.]+""")
        val SERVEUR = Regex("""[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?""")
    }
}
