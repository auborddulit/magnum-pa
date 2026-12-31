package io.github.auborddulit.magnumpa.nextcloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Le compte tel qu'il est rangé. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CompteTest {
    @Test
    fun `le compte revient tel qu'il a ete range, et ne se montre jamais en clair`() {
        val compte = Compte("https://cloud.exemple.fr", "camille", "mot-de-passe-inventé")
        assertEquals(compte, Compte.depuisTexte(compte.versTexte()))
        assertEquals("cloud.exemple.fr", compte.serveur)
        assertFalse("mot-de-passe" in compte.toString())
        assertFalse("exemple" in compte.toString())
    }

    @Test
    fun `un compte range sans https ou abime n'est pas utilise`() {
        assertNull(Compte.depuisTexte(Compte("http://cloud.exemple.fr", "camille", "x").versTexte()))
        assertNull(Compte.depuisTexte("pas du json"))
        assertNull(Compte.depuisTexte("{\"adresse\":\"https://cloud.exemple.fr\"}"))
    }
}
