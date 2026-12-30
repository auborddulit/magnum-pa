package io.github.auborddulit.magnumpa.taches

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import io.github.auborddulit.magnumpa.Essais
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.liens.Liens
import io.github.auborddulit.magnumpa.mail.Correspondant
import io.github.auborddulit.magnumpa.mail.Mail
import io.github.auborddulit.magnumpa.mail.Piece
import io.github.auborddulit.magnumpa.mail.Trouve
import io.github.auborddulit.magnumpa.nextcloud.Fichier
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Ce que le téléphone garde pour chaque tâche. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
class SuivisTest {
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val suivis = Essais.suivis(base, coffre)

    @After fun fermer() = base.close()

    private fun mail(uid: Long, objet: String, texte: String? = "Bonjour.") = Mail(
        false, uid, 7, "<m$uid@exemple.fr>", listOf("<m0@exemple.fr>"), Correspondant("Martin Couverture", "contact@couverture.example"),
        listOf(Correspondant("Camille", "camille@exemple.fr")), objet, 1000 * uid, texte, listOf(Piece("Devis.pdf", "application/pdf", 4000, "1")),
    )

    @Test fun `un suivi se garde et se relit en entier`() {
        val complet = Suivi(
            "t1", Liens(setOf("contact@couverture.example"), setOf("assur-pro.example"), setOf("toiture")), setOf("<a>", "<b>"), "Devis toiture",
            listOf("c1", "c2"), 3, listOf(Trouve(Correspondant("Toits du Sud", "toits@sud.example"), 2, 5000)),
            listOf(MotCompte("toiture", 4)), listOf(Fichier("Scan.pdf", 900, 7000, "application/pdf")), 9000,
        )
        suivis.changer("t1") { complet }
        assertEquals(complet, Essais.suivis(base, coffre).lire("t1"))
        assertEquals(mapOf("t1" to complet), suivis.tous())
        assertEquals(Suivi("inconnue"), suivis.lire("inconnue"))
    }

    @Test fun `un changement part toujours du dernier état gardé`() {
        suivis.changer("t1") { it.copy(liens = it.liens + Lien.Mot("toiture")) }
        suivis.changer("t1") { it.copy(mails = listOf("c1")) }
        suivis.changer("t1") { it.copy(liens = it.liens + Lien.Contact("contact@couverture.example")) }
        assertEquals(Suivi("t1", Liens(setOf("contact@couverture.example"), mots = setOf("toiture")), mails = listOf("c1")), suivis.lire("t1"))
    }

    @Test fun `rien de lisible n'est écrit dans la base`() {
        suivis.changer("t1") { it.copy(liens = Liens(mots = setOf("toiture")), dossier = "Devis toiture") }
        suivis.garder(listOf(mail(1, "Votre devis de toiture", "Voici le devis demandé.")))
        val brut = base.suivis().suivis().joinToString { it.cle + it.contenu } + base.suivis().mails(base.suivis().clesDesMails()).joinToString { it.cle + it.contenu }
        listOf("toiture", "Devis", "devis", "couverture", "Martin", "exemple").forEach { assertFalse(it, it in brut) }
    }

    @Test fun `avec une autre clé, plus rien ne se lit, et rien ne plante`() {
        suivis.changer("t1") { it.copy(liens = Liens(mots = setOf("toiture"))) }
        suivis.garder(listOf(mail(1, "Devis")))
        val autre = Essais.suivis(base, Essais.coffre(Essais.cle(2)))
        assertEquals(Suivi("t1"), autre.lire("t1"))
        assertEquals(emptyList<Mail>(), autre.mails(listOf(mail(1, "Devis").cle)))
    }

    @Test fun `les mails gardés se relisent dans l'ordre demandé`() {
        val (a, b, c) = listOf(mail(1, "Premier"), mail(2, "Deuxième", texte = null), mail(3, "Troisième"))
        assertTrue(suivis.garder(listOf(a, b, c)))
        assertEquals(listOf(c, a), suivis.mails(listOf(c.cle, "inconnue", a.cle)))
        assertNull(suivis.mails(listOf(b.cle)).single().texte)
    }

    @Test fun `les mails qu'aucune tâche ne cite plus quittent le téléphone`() {
        val (a, b) = listOf(mail(1, "Gardé"), mail(2, "Plus cité"))
        suivis.garder(listOf(a, b))
        suivis.changer("t1") { it.copy(mails = listOf(a.cle)) }
        suivis.nettoyer()
        assertEquals(listOf(a.cle), base.suivis().clesDesMails())
    }

    @Test fun `oublier la boîte garde les liens, et rien de ce qui venait d'elle`() {
        suivis.garder(listOf(mail(1, "Devis")))
        suivis.changer("t1") { Suivi("t1", Liens(mots = setOf("toiture")), setOf("<a>"), "Devis toiture", listOf(mail(1, "Devis").cle), 1, listOf(Trouve(Correspondant("X", "x@y.example"), 1, 1)), fichiers = listOf(Fichier("Scan.pdf", 1, 1, "application/pdf")), cherche = 5) }
        suivis.oublierLaBoite()
        assertEquals(Suivi("t1", Liens(mots = setOf("toiture")), setOf("<a>"), "Devis toiture", fichiers = listOf(Fichier("Scan.pdf", 1, 1, "application/pdf"))), suivis.lire("t1"))
        assertEquals(emptyList<String>(), base.suivis().clesDesMails())
        suivis.oublierLesFichiers()
        assertEquals(Suivi("t1", Liens(mots = setOf("toiture")), setOf("<a>")), suivis.lire("t1"))
    }

    @Test fun `la base de l'étape 1 passe à la version 2 sans perdre les tâches`() {
        val nom = "magnum-migration"
        val fichier = Essais.app.getDatabasePath(nom).also { it.parentFile?.mkdirs(); it.delete() }
        // La base telle que l'étape 1 l'a créée : une seule table, en version 1.
        SQLiteDatabase.openOrCreateDatabase(fichier, null).use { ancienne ->
            ancienne.execSQL("CREATE TABLE IF NOT EXISTS `tache` (`cle` TEXT NOT NULL, `contenu` TEXT NOT NULL, PRIMARY KEY(`cle`))")
            ancienne.execSQL("INSERT INTO tache (cle, contenu) VALUES ('ancienne', 'contenu-chiffré')")
            ancienne.version = 1
        }
        val nouvelle = Room.databaseBuilder(Essais.app, Base::class.java, nom).addMigrations(Base.MIGRATION_1_2).allowMainThreadQueries().build()
        try {
            assertEquals(listOf(LigneTache("ancienne", "contenu-chiffré")), nouvelle.taches().lignes())
            val apres = Suivis(nouvelle.suivis(), coffre)
            apres.changer("ancienne") { it.copy(liens = Liens(mots = setOf("toiture"))) }
            apres.garder(listOf(mail(1, "Devis")))
            assertEquals(Liens(mots = setOf("toiture")), apres.lire("ancienne").liens)
            assertEquals(1, nouvelle.suivis().clesDesMails().size)
            assertEquals(2, nouvelle.openHelper.readableDatabase.version)
        } finally {
            nouvelle.close()
            fichier.delete()
        }
    }
}
