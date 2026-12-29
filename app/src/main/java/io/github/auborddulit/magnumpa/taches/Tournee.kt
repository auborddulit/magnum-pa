package io.github.auborddulit.magnumpa.taches

import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.nextcloud.Compte
import io.github.auborddulit.magnumpa.nextcloud.ListeDistante
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.nextcloud.Resultat
import org.json.JSONException
import org.json.JSONObject

/** Ce qu'un passage a donné. */
sealed interface Bilan {
    /** Pas de compte ou pas de liste : rien à lire. */
    data object PasPret : Bilan
    data class Lu(val taches: List<Tache>, val quand: Long) : Bilan
    /** Rien n'a été écrit : les tâches gardent leur dernier état connu (règle 10). */
    data class Rate(val panne: Panne) : Bilan
}

/**
 * Le passage : la tournée de la liste suivie. À cette étape, il relit seulement les tâches,
 * et seulement si la liste a changé sur le serveur depuis la dernière fois.
 */
class Tournee(
    private val coffre: CoffreFort,
    private val stock: Stock,
    private val nextcloud: Nextcloud = Nextcloud(),
    private val horloge: () -> Long = System::currentTimeMillis,
) {
    fun compte(): Compte? = coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte)

    fun liste(): ListeDistante? = coffre.lire(CoffreFort.LISTE)?.let(ListeDistante::depuisTexte)

    /** Quand la liste suivie a été lue pour la dernière fois, ou 0. */
    fun derniereLecture(): Long = repere(liste())?.second ?: 0

    /** Un seul passage à la fois, que le bouton ou un passage automatique le lance. */
    fun relire(): Bilan = synchronized(verrou) {
        val compte = compte() ?: return Bilan.PasPret
        val liste = liste() ?: return Bilan.PasPret
        val ancien = repere(liste)?.first
        // Le repère est lu avant les tâches : un changement fait entre les deux sera vu au passage suivant.
        val actuel = when (val r = nextcloud.repere(compte, liste)) {
            is Resultat.Reussi -> r.valeur
            is Resultat.Rate -> return Bilan.Rate(r.panne)
        }
        val maintenant = horloge()
        if (actuel != null && actuel == ancien && !stock.illisible()) {
            if (!noter(liste, actuel, maintenant)) return Bilan.Rate(Panne.STOCKAGE)
            return Bilan.Lu(stock.taches(), maintenant)
        }
        val lues = when (val r = nextcloud.taches(compte, liste)) {
            is Resultat.Reussi -> r.valeur.taches
            is Resultat.Rate -> return Bilan.Rate(r.panne)
        }
        if (!stock.remplacer(lues) || !noter(liste, actuel, maintenant)) return Bilan.Rate(Panne.STOCKAGE)
        Bilan.Lu(lues, maintenant)
    }

    private fun noter(liste: ListeDistante, repere: String?, quand: Long): Boolean =
        coffre.ecrire(CoffreFort.REPERE, JSONObject().put("liste", liste.adresse).putOpt("repere", repere).put("lu", quand).toString())

    /** Le repère et la date de lecture gardés pour [liste], s'ils sont bien les siens. */
    private fun repere(liste: ListeDistante?): Pair<String?, Long>? = try {
        coffre.lire(CoffreFort.REPERE)?.let(::JSONObject)
            ?.takeIf { liste != null && it.optString("liste") == liste.adresse }
            ?.let { it.optString("repere").takeIf(String::isNotEmpty) to it.optLong("lu") }
    } catch (_: JSONException) {
        null
    }

    private companion object {
        val verrou = Any()
    }
}
