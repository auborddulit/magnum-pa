package io.github.auborddulit.magnumpa

import android.app.Application
import android.content.Context
import androidx.room.Room
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.nextcloud.Connexion
import io.github.auborddulit.magnumpa.nextcloud.Echeance
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.taches.Base
import io.github.auborddulit.magnumpa.taches.Stock
import io.github.auborddulit.magnumpa.taches.Suivis
import io.github.auborddulit.magnumpa.taches.Tache
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.robolectric.RuntimeEnvironment

/** De quoi monter les essais. La vraie clé n'existe que sur un téléphone (Android Keystore) : ici, une clé d'essai. */
@OptIn(ExperimentalCoroutinesApi::class)
object Essais {
    val app: Application get() = RuntimeEnvironment.getApplication()

    fun cle(n: Int): () -> SecretKey = { SecretKeySpec(ByteArray(32) { n.toByte() }, "AES") }

    fun coffre(cle: () -> SecretKey = Essais.cle(1)): CoffreFort = CoffreFort(app, cle)

    /** Une base en mémoire, neuve à chaque essai. */
    fun base(): Base = Room.inMemoryDatabaseBuilder(app as Context, Base::class.java).allowMainThreadQueries().build()

    fun stock(base: Base = base(), coffre: CoffreFort = coffre()): Stock = Stock(base.taches(), coffre)

    fun suivis(base: Base = base(), coffre: CoffreFort = coffre()): Suivis = Suivis(base.suivis(), coffre)

    /** Le compte et la liste, avec la connexion du kit face à [nuage]. [temps] : celui de l'attente, que l'essai avance lui-même. */
    fun compte(coffre: CoffreFort, stock: Stock, nuage: FauxNextcloud, temps: TestCoroutineScheduler = TestCoroutineScheduler()): CompteViewModel {
        val fil = UnconfinedTestDispatcher(temps)
        val pilote = Connexion.pilote(coffre, { stock }, nuage.http(), CoroutineScope(fil), fil)
        return CompteViewModel(app, coffre, { stock }, nuage.nextcloud()::listes, Dispatchers.Unconfined, pilote)
    }

    /** Voir ImporterTest : sur un téléphone, les dossiers de l'app ne changent jamais, et ceci ne sert à rien. */
    fun oublierLesDossiersPretes() {
        val retenus = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>
        synchronized(retenus) { retenus.clear() }
    }

    fun tache(cle: String, titre: String, note: String = "", echeance: Echeance? = null) =
        Tache(cle, "https://cloud.exemple.fr/remote.php/dav/calendars/camille/paperasse/$cle.ics", "\"e-$cle\"", "uid-$cle", titre, note, echeance)
}
