package io.github.auborddulit.magnumpa

import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.ia.Consignes
import io.github.auborddulit.magnumpa.ia.FauxClaude
import io.github.auborddulit.magnumpa.ia.PanneIa
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** La clé Claude et les consignes, face à un faux service. Aucune vraie clé. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class IaViewModelTest {
    private val claude = FauxClaude()
    private val coffre = Essais.coffre()
    private var changements = 0
    private fun modele() = IaViewModel(Essais.app, coffre, claude.claude()::tester, Dispatchers.Unconfined).apply { surChangement = { changements++ } }

    @After fun arreter() = claude.close()

    @Test fun `une clé qui marche est testée sans rien dépenser, puis gardée chiffrée`() {
        val m = modele()
        assertFalse(m.enregistree)
        m.ecrire("  ${FauxClaude.CLE}\n")
        m.enregistrerEtTester()
        assertTrue(m.enregistree)
        assertTrue(m.reussite)
        assertNull(m.souci)
        // Le champ est vidé : la clé ne revient jamais à l'écran.
        assertEquals("", m.saisie)
        assertEquals(1, changements)
        assertEquals(listOf("GET /v1/models"), claude.chemins)
        assertEquals(FauxClaude.CLE, coffre.lire(CoffreFort.CLE_IA))
        // Sur le téléphone, elle n'est écrite nulle part en clair.
        val garde = Essais.app.getSharedPreferences("coffre", 0).all.values.joinToString()
        assertFalse(FauxClaude.CLE in garde)
        // Une nouvelle ouverture de l'app la retrouve.
        assertTrue(modele().enregistree)
    }

    @Test fun `une clé refusée n'est pas gardée, et l'écran dit pourquoi`() {
        val m = modele()
        m.enregistrerEtTester()
        assertEquals(SouciCle.Vide, m.souci)
        m.ecrire("sk-ant-une-mauvaise-cle-inventee")
        assertNull(m.souci)
        m.enregistrerEtTester()
        assertEquals(SouciCle.Refus(PanneIa.CLE_REFUSEE), m.souci)
        assertFalse(m.enregistree)
        assertFalse(m.reussite)
        assertNull(coffre.lire(CoffreFort.CLE_IA))
        assertEquals(0, changements)
        // Le texte reste dans le champ, pour le corriger.
        assertEquals("sk-ant-une-mauvaise-cle-inventee", m.saisie)

        claude.close()
        m.enregistrerEtTester()
        assertEquals(SouciCle.Refus(PanneIa.SANS_RESEAU), m.souci)
        assertNull(coffre.lire(CoffreFort.CLE_IA))
    }

    @Test fun `remplacer une clé par une mauvaise garde l'ancienne, et effacer la retire`() {
        coffre.ecrire(CoffreFort.CLE_IA, FauxClaude.CLE)
        val m = modele()
        assertTrue(m.enregistree)
        m.ecrire("sk-ant-une-mauvaise-cle-inventee")
        m.enregistrerEtTester()
        assertEquals(FauxClaude.CLE, coffre.lire(CoffreFort.CLE_IA))
        assertTrue(m.enregistree)

        m.effacer()
        assertFalse(m.enregistree)
        assertTrue(m.effacee)
        assertNull(coffre.lire(CoffreFort.CLE_IA))
        assertEquals(1, changements)
    }

    @Test fun `les consignes de l'utilisateur sont gardées dans le coffre, et le texte d'origine les retire`() {
        val origine = "Texte d'origine."
        val m = modele()
        assertNull(m.consignes)
        m.garderLesConsignes("  Je suis menuisier.\nSignature : L'atelier.  ", origine)
        assertEquals("Je suis menuisier.\nSignature : L'atelier.", m.consignes)
        assertTrue(m.consignesDites)
        assertEquals("Je suis menuisier.\nSignature : L'atelier.", coffre.lire(CoffreFort.CONSIGNES))
        assertFalse("menuisier" in Essais.app.getSharedPreferences("coffre", 0).all.values.joinToString())
        assertEquals("Je suis menuisier.\nSignature : L'atelier.", modele().consignes)

        // Pas plus de 4 000 caractères.
        m.garderLesConsignes("x".repeat(5000), origine)
        assertEquals(Consignes.MAX, m.consignes!!.length)

        m.garderLesConsignes(origine, origine)
        assertNull(m.consignes)
        assertNull(coffre.lire(CoffreFort.CONSIGNES))
        m.garderLesConsignes("Autre.", origine)
        m.garderLesConsignes("   ", origine)
        assertNull(m.consignes)
    }
}
