package io.github.auborddulit.magnumpa.nextcloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** L'adresse écrite par l'utilisateur. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CompteTest {
    private fun nette(saisie: String) = Compte.adresseNette(saisie)

    @Test
    fun `une adresse sans rien devant passe en https`() {
        assertEquals(Adresse.Bonne("https://cloud.exemple.fr"), nette("cloud.exemple.fr"))
        assertEquals(Adresse.Bonne("https://cloud.exemple.fr"), nette("  https://cloud.exemple.fr/  "))
        assertEquals(Adresse.Bonne("https://cloud.exemple.fr"), nette("HTTPS://Cloud.Exemple.fr"))
    }

    @Test
    fun `une adresse en http est refusee, jamais corrigee en silence`() {
        assertEquals(Adresse.NonChiffree, nette("http://cloud.exemple.fr"))
        assertEquals(Adresse.NonChiffree, nette("HTTP://cloud.exemple.fr/nextcloud"))
    }

    @Test
    fun `l'adresse recopiee du navigateur est ramenee a celle du Nextcloud`() {
        assertEquals(Adresse.Bonne("https://cloud.exemple.fr"), nette("https://cloud.exemple.fr/index.php/apps/tasks/#/collections/all"))
        assertEquals(Adresse.Bonne("https://cloud.exemple.fr"), nette("cloud.exemple.fr/remote.php/dav/"))
        assertEquals(Adresse.Bonne("https://cloud.exemple.fr"), nette("cloud.exemple.fr/login?redirect_url=/apps/files"))
    }

    @Test
    fun `un Nextcloud range dans un dossier ou sur un autre port garde son adresse`() {
        assertEquals(Adresse.Bonne("https://exemple.fr/nextcloud"), nette("exemple.fr/nextcloud/index.php/apps/files"))
        assertEquals(Adresse.Bonne("https://cloud.exemple.fr:8443"), nette("cloud.exemple.fr:8443"))
    }

    @Test
    fun `ce qui n'est pas une adresse est refuse`() {
        assertEquals(Adresse.Illisible, nette(""))
        assertEquals(Adresse.Illisible, nette("mon cloud"))
        assertEquals(Adresse.Illisible, nette("ftp://cloud.exemple.fr"))
        // Un identifiant ou un mot de passe collés dans l'adresse n'y restent pas.
        assertEquals(Adresse.Illisible, nette("https://camille:secret@cloud.exemple.fr"))
    }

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
