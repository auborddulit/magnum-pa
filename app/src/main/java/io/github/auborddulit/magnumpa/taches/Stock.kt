package io.github.auborddulit.magnumpa.taches

import android.content.Context
import android.util.Base64
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Transaction
import io.github.auborddulit.magnumpa.coffre.Chiffre
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import org.json.JSONException
import org.json.JSONObject

/** Une ligne de la base : la clé ne dit rien de la tâche, et tout le reste est chiffré. */
@Entity(tableName = "tache")
data class LigneTache(@PrimaryKey val cle: String, val contenu: String)

@Dao
interface AccesTaches {
    @Query("SELECT * FROM tache") fun lignes(): List<LigneTache>
    @Query("SELECT COUNT(*) FROM tache") fun combien(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun ecrire(lignes: List<LigneTache>)
    @Query("DELETE FROM tache") fun vider()

    /** La nouvelle lecture remplace l'ancienne d'un seul coup, même si le téléphone s'éteint. */
    @Transaction
    fun remplacer(lignes: List<LigneTache>) { vider(); ecrire(lignes) }
}

/** Ce que l'app sait d'une tâche (liens, mails liés, fichiers) : même principe, clé muette et contenu chiffré. */
@Entity(tableName = "suivi")
data class LigneSuivi(@PrimaryKey val cle: String, val contenu: String)

/** Un mail lié à une tâche, tel qu'il a été lu : même principe. */
@Entity(tableName = "mail")
data class LigneMail(@PrimaryKey val cle: String, val contenu: String)

@Dao
interface AccesSuivis {
    @Query("SELECT * FROM suivi") fun suivis(): List<LigneSuivi>
    @Query("SELECT * FROM suivi WHERE cle = :cle") fun suivi(cle: String): LigneSuivi?
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun ecrire(ligne: LigneSuivi)

    @Query("SELECT * FROM mail WHERE cle IN (:cles)") fun mails(cles: List<String>): List<LigneMail>
    @Query("SELECT cle FROM mail") fun clesDesMails(): List<String>
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun garder(lignes: List<LigneMail>)
    @Query("DELETE FROM mail WHERE cle IN (:cles)") fun oublier(cles: List<String>)
    @Query("DELETE FROM mail") fun oublierLesMails()
}

/** À chaque nouvelle version de la base : écrire la migration et son essai (voir SUIVI.md). */
@Database(entities = [LigneTache::class, LigneSuivi::class, LigneMail::class], version = 2, exportSchema = false)
abstract class Base : RoomDatabase() {
    abstract fun taches(): AccesTaches
    abstract fun suivis(): AccesSuivis

    companion object {
        @Volatile private var unique: Base? = null

        /** Version 2 (étape 2) : les liens et les mails liés arrivent. Les tâches gardées ne changent pas. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `suivi` (`cle` TEXT NOT NULL, `contenu` TEXT NOT NULL, PRIMARY KEY(`cle`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `mail` (`cle` TEXT NOT NULL, `contenu` TEXT NOT NULL, PRIMARY KEY(`cle`))")
            }
        }

        fun ouvrir(contexte: Context): Base = unique ?: synchronized(this) {
            unique ?: Room.databaseBuilder(contexte.applicationContext, Base::class.java, "magnum").addMigrations(MIGRATION_1_2).build().also { unique = it }
        }
    }
}

/**
 * La clé qui chiffre les contenus gardés sur le téléphone. Elle est elle-même rangée dans le
 * [CoffreFort] : le coffre d'Android serait trop lent pour chaque ligne.
 */
class CleDesContenus(private val coffre: CoffreFort) {
    @Volatile private var cle: SecretKey? = null

    fun lire(): SecretKey = cle ?: synchronized(verrou) {
        cle ?: run {
            val gardee = coffre.lire(CoffreFort.CLE_DES_CONTENUS)
            val octets = gardee?.let { Base64.decode(it, Base64.NO_WRAP) } ?: ByteArray(32).also {
                SecureRandom().nextBytes(it)
                // Une clé qu'on ne peut pas garder rendrait les contenus illisibles au prochain lancement.
                if (!coffre.ecrire(CoffreFort.CLE_DES_CONTENUS, Base64.encodeToString(it, Base64.NO_WRAP))) {
                    throw GeneralSecurityException("coffre indisponible")
                }
            }
            SecretKeySpec(octets, "AES").also { cle = it }
        }
    }

    private companion object {
        /** Le même pour tous : deux lectures simultanées ne doivent pas créer deux clés. */
        val verrou = Any()
    }
}

/**
 * Les tâches gardées sur le téléphone, pour les montrer sans réseau. Leur contenu est chiffré avec
 * la [CleDesContenus].
 */
class Stock(private val base: AccesTaches, private val coffre: CoffreFort) {

    fun taches(): List<Tache> = base.lignes().mapNotNull(::ouvrir).sortedWith(Tache.ORDRE)

    /** Faux si le téléphone n'a pas pu chiffrer : rien n'est alors changé. */
    fun remplacer(taches: List<Tache>): Boolean = synchronized(verrou) {
        val lignes = taches.mapNotNull(::fermer)
        (lignes.size == taches.size).also { if (it) base.remplacer(lignes) }
    }

    /** Vrai si des tâches gardées ne se déchiffrent plus (coffre d'Android remis à zéro). */
    fun illisible(): Boolean = base.lignes().let { lignes -> lignes.size != lignes.mapNotNull(::ouvrir).size }

    fun vider() = synchronized(verrou) { base.vider() }

    private val cleDesContenus = CleDesContenus(coffre)

    companion object {
        /** Le même pour l'écran et les passages, qui écrivent chacun de leur côté. */
        private val verrou = Any()

        @Volatile private var unique: Stock? = null

        /** Le stock de l'app, ouvert une seule fois. */
        fun duTelephone(contexte: Context): Stock = unique ?: synchronized(verrou) {
            unique ?: Stock(Base.ouvrir(contexte).taches(), CoffreFort(contexte.applicationContext)).also { unique = it }
        }
    }

    private fun cle(): SecretKey = cleDesContenus.lire()

    private fun fermer(t: Tache): LigneTache? =
        Chiffre.fermer(::cle, "tache-${t.cle}", t.versJson().toString())?.let { LigneTache(t.cle, it) }

    private fun ouvrir(ligne: LigneTache): Tache? = try {
        Chiffre.ouvrir(::cle, "tache-${ligne.cle}", ligne.contenu)?.let { Tache.depuisJson(ligne.cle, JSONObject(it)) }
    } catch (_: JSONException) {
        null
    }
}
