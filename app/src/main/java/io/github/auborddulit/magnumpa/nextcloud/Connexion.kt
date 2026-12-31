package io.github.auborddulit.magnumpa.nextcloud

import android.content.Context
import io.github.auborddulit.kit.code.Rangement
import io.github.auborddulit.kit.nextcloud.Coffre
import io.github.auborddulit.kit.nextcloud.Http
import io.github.auborddulit.kit.nextcloud.HttpJava
import io.github.auborddulit.kit.nextcloud.Identifiants
import io.github.auborddulit.kit.nextcloud.PiloteConnexion
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.taches.Stock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * La connexion au Nextcloud est celle du kit graphisme : la page du serveur s'ouvre dans le
 * navigateur, et Nextcloud remet à l'app un mot de passe d'application créé pour elle. Ici, seulement
 * ce qui est propre à Magnum P.A. : où le compte est rangé, et ce qu'un autre compte fait oublier.
 */
object Connexion {
    /** Le nom sous lequel l'accès apparaît dans Nextcloud : Paramètres, Sécurité, « Appareils et sessions ». */
    private const val AGENT = "Magnum P.A. (Android)"

    @Volatile private var unique: PiloteConnexion? = null

    /** Le pilote de l'app, créé une seule fois : une connexion commencée survit à la fermeture de l'écran. */
    fun duTelephone(contexte: Context): PiloteConnexion = unique ?: synchronized(this) {
        unique ?: pilote(
            CoffreFort(contexte.applicationContext), { Stock.duTelephone(contexte) }, HttpJava(AGENT),
            // Une erreur imprévue pendant une connexion ne doit jamais fermer l'app.
            CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, _ -> }),
        ).also { unique = it }
    }

    fun pilote(
        coffre: CoffreFort, stock: () -> Stock, http: Http, portee: CoroutineScope,
        io: CoroutineDispatcher = Dispatchers.IO,
    ) = PiloteConnexion(
        Coffre(RangementDuCompte(coffre), DejaChiffre), http, portee, unSeulCompte = true, io = io,
        // Se reconnecter au même compte garde la liste et ses tâches ; un autre compte les fait oublier.
        avantDeGarder = { _, dejaConnu -> if (!dejaConnu) withContext(io) { oublierLaListe(coffre, stock()) } },
    )

    /** Efface du téléphone la liste choisie et les tâches gardées. Le Nextcloud ne change pas. */
    fun oublierLaListe(coffre: CoffreFort, stock: Stock) {
        coffre.effacer(CoffreFort.LISTE)
        coffre.effacer(CoffreFort.REPERE)
        stock.vider()
    }
}

/** Le compte donné par le kit, sous la forme que l'app emploie partout. */
fun Identifiants.versCompte() = Compte(serveur, utilisateur, motDePasse)

/**
 * Range la connexion du kit dans le coffre de l'app, aux noms et au format d'avant : le compte déjà
 * enregistré reste bon, et les passages automatiques le lisent comme toujours.
 */
internal class RangementDuCompte(private val coffre: CoffreFort) : Rangement {
    override fun lire(cle: String): String? = when (cle) {
        COMPTES -> coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte)?.let { compte ->
            JSONArray().put(JSONObject().put("serveur", compte.adresse).put("utilisateur", compte.identifiant).put("motDePasse", compte.motDePasse)).toString()
        }
        DEMANDE -> coffre.lire(CoffreFort.CONNEXION)
        else -> null
    }

    override fun ecrire(cle: String, valeur: String?) {
        when (cle) {
            COMPTES -> ranger(CoffreFort.COMPTE, valeur?.let(::compteDuKit)?.versTexte())
            DEMANDE -> ranger(CoffreFort.CONNEXION, valeur)
        }
    }

    private fun ranger(nom: String, secret: String?) {
        if (secret == null) coffre.effacer(nom) else coffre.ecrire(nom, secret)
    }

    private fun compteDuKit(texte: String): Compte? = try {
        JSONArray(texte).getJSONObject(0).let { Compte(it.getString("serveur"), it.getString("utilisateur"), it.getString("motDePasse")) }
    } catch (_: JSONException) {
        null
    }

    private companion object {
        /** Les noms que le kit donne à ce qu'il range. */
        const val COMPTES = "comptes"
        const val DEMANDE = "demande"
    }
}

/** Le coffre de l'app chiffre déjà tout ce qu'il range : le kit n'a pas à le faire une seconde fois. */
internal object DejaChiffre : io.github.auborddulit.kit.code.Chiffre {
    override fun chiffrer(clair: String, nom: String): String = clair
    override fun dechiffrer(chiffre: String, nom: String): String = chiffre
}
