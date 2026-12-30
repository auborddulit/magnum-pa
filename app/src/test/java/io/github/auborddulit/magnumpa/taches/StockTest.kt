package io.github.auborddulit.magnumpa.taches

import io.github.auborddulit.magnumpa.Essais
import io.github.auborddulit.magnumpa.Essais.tache
import io.github.auborddulit.magnumpa.nextcloud.Echeance
import java.time.LocalDate
import java.time.LocalTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Les tâches gardées sur le téléphone. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StockTest {
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val stock = Stock(base.taches(), coffre)

    @After fun fermer() = base.close()

    private val toiture = tache("aa", "Devis toiture de l'atelier", "Budget : 12 000 € au plus.\nZinc ou bac acier.", Echeance(LocalDate.of(2027, 1, 15)))
    private val bail = tache("bb", "Révision du bail", echeance = Echeance(LocalDate.of(2026, 12, 20), LocalTime.of(18, 40)))
    private val assurance = tache("cc", "Assurance du local")

    @Test
    fun `les taches gardees reviennent entieres, dans l'ordre de l'accueil`() {
        assertTrue(stock.remplacer(listOf(assurance, toiture, bail)))
        assertEquals(listOf(bail, toiture, assurance), Stock(base.taches(), Essais.coffre()).taches())
    }

    @Test
    fun `rien d'une tache n'est lisible dans la base`() {
        stock.remplacer(listOf(toiture, bail))
        val lignes = base.taches().lignes()
        assertEquals(setOf("aa", "bb"), lignes.map { it.cle }.toSet())
        for (ligne in lignes) {
            val brut = String(android.util.Base64.decode(ligne.contenu, 0), Charsets.ISO_8859_1)
            listOf("toiture", "Devis", "Budget", "bail", "exemple", "2027", "uid").forEach { assertFalse(it in brut) }
        }
    }

    @Test
    fun `une nouvelle lecture remplace l'ancienne, sans garder les taches disparues`() {
        stock.remplacer(listOf(toiture, bail))
        stock.remplacer(listOf(assurance))
        assertEquals(listOf(assurance), stock.taches())
        stock.vider()
        assertTrue(stock.taches().isEmpty())
    }

    @Test
    fun `une ligne deplacee ou abimee est ecartee et signalee, sans planter`() {
        stock.remplacer(listOf(toiture, bail))
        assertFalse(stock.illisible())
        val lignes = base.taches().lignes().associateBy { it.cle }
        // Le contenu d'une tâche mis sous la clé d'une autre : il ne s'ouvre pas.
        base.taches().ecrire(listOf(LigneTache("bb", lignes.getValue("aa").contenu), LigneTache("dd", "AAAA")))
        assertEquals(listOf(toiture), stock.taches())
        assertTrue(stock.illisible())
    }

    @Test
    fun `avec une autre cle de telephone, les taches gardees sont illisibles`() {
        stock.remplacer(listOf(toiture))
        val autre = Stock(base.taches(), Essais.coffre(Essais.cle(2)))
        assertTrue(autre.taches().isEmpty())
        assertTrue(autre.illisible())
    }

    @Test
    fun `sans coffre, rien n'est ecrit et l'ancienne lecture reste`() {
        stock.remplacer(listOf(toiture))
        val enPanne = Stock(base.taches(), Essais.coffre { throw java.security.KeyStoreException("coffre en panne") })
        assertFalse(enPanne.remplacer(listOf(bail)))
        assertEquals(listOf(toiture), stock.taches())
    }
}
