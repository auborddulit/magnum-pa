package io.github.auborddulit.magnumpa.coffre

import android.content.Context
import io.github.auborddulit.magnumpa.Essais
import io.github.auborddulit.magnumpa.nextcloud.Compte
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Le chiffrement, avec une clé d'essai : la vraie n'existe que sur un téléphone (Android Keystore). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CoffreFortTest {
    private val contexte: Context = Essais.app
    private val fichier get() = contexte.getSharedPreferences("coffre", Context.MODE_PRIVATE)
    private val compte = Compte("https://cloud.exemple.fr", "camille", "mot « secret » é€")

    @Test
    fun `un compte range se relit et n'apparait jamais en clair`() {
        val coffre = CoffreFort(contexte, Essais.cle(1))
        assertTrue(coffre.ecrire(CoffreFort.COMPTE, compte.versTexte()))
        assertEquals(compte, Compte.depuisTexte(coffre.lire(CoffreFort.COMPTE)!!))
        val brut = String(android.util.Base64.decode(fichier.getString(CoffreFort.COMPTE, ""), 0), Charsets.ISO_8859_1)
        assertFalse("secret" in brut)
        assertFalse("exemple" in brut)
        assertFalse("camille" in brut)
    }

    @Test
    fun `le meme secret donne deux textes differents`() {
        val coffre = CoffreFort(contexte, Essais.cle(1))
        coffre.ecrire("compte", "x"); val un = fichier.getString("compte", null)
        coffre.ecrire("compte", "x")
        assertNotEquals(un, fichier.getString("compte", null))
    }

    @Test
    fun `une autre cle, un fichier abime ou un secret deplace donnent absent, sans planter`() {
        val coffre = CoffreFort(contexte, Essais.cle(1))
        coffre.ecrire("compte", "x")
        assertNull(CoffreFort(contexte, Essais.cle(2)).lire("compte"))
        fichier.edit().putString("autre", fichier.getString("compte", null)).putString("abime", "AAAA").commit()
        assertNull(coffre.lire("autre"))
        assertNull(coffre.lire("abime"))
        assertNull(coffre.lire("inconnu"))
    }

    @Test
    fun `sans coffre d'Android, rien n'est ecrit et rien ne plante`() {
        // Sur l'ordinateur des essais, le coffre d'Android n'existe pas : c'est le cas d'un coffre en panne.
        val coffre = CoffreFort(contexte)
        assertFalse(coffre.ecrire("compte", "x"))
        assertFalse(fichier.contains("compte"))
        assertNull(coffre.lire("compte"))
    }

    @Test
    fun `effacer efface`() {
        val coffre = CoffreFort(contexte, Essais.cle(1))
        coffre.ecrire("compte", "x")
        coffre.effacer("compte")
        assertFalse(fichier.contains("compte"))
    }
}
