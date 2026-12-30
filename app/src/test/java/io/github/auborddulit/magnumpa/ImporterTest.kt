package io.github.auborddulit.magnumpa

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import io.github.auborddulit.magnumpa.mail.FauxServeurMail
import java.io.ByteArrayInputStream
import java.io.File
import java.time.LocalDateTime
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Les fichiers qui entrent dans l'app et ceux qu'elle prête au lecteur du téléphone. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr")
class ImporterTest {
    private val app = Essais.app

    /**
     * Le prêteur de fichiers d'Android retient les dossiers de l'app une fois pour toutes. Ici,
     * chaque essai a les siens : on lui fait oublier ceux de l'essai d'avant.
     */
    @Before fun oublierLesDossiers() = Essais.oublierLesDossiersPretes()

    private fun partage(nom: String, octets: ByteArray): Uri {
        val adresse = Uri.parse("content://autre.app/documents/$nom")
        shadowOf(app.contentResolver).registerInputStream(adresse, ByteArrayInputStream(octets))
        return adresse
    }

    @Test fun `un PDF partagé est lu en entier, avec son nom`() {
        val octets = FauxServeurMail.pdf(4000)
        val adresse = partage("Devis toiture.pdf", octets)
        assertEquals(Apercu("Devis toiture.pdf", "application/pdf", null), Importer.apercu(app, adresse))
        val lu = Importer.lire(app, adresse) as Lu.Pret
        assertEquals("Devis toiture.pdf", lu.document.nom)
        assertEquals("application/pdf", lu.document.type)
        assertArrayEquals(octets, lu.document.octets)
    }

    @Test fun `une photo est acceptée telle quelle`() {
        val octets = ByteArray(1200) { it.toByte() }
        val lu = Importer.lire(app, partage("Courrier.jpg", octets)) as Lu.Pret
        assertEquals("image/jpeg", lu.document.type)
        assertArrayEquals(octets, lu.document.octets)
        assertTrue(Importer.apercu(app, Uri.parse("content://autre.app/documents/Courrier.jpg"))!!.photo)
    }

    @Test fun `un fichier trop gros n'est pas tronqué, il est refusé`() {
        assertEquals(Lu.TropGros, Importer.lire(app, partage("Gros.pdf", FauxServeurMail.pdf(5000)), max = 4999))
        assertTrue(Importer.lire(app, partage("Juste.pdf", FauxServeurMail.pdf(5000)), max = 5000) is Lu.Pret)
    }

    @Test fun `ni un PDF ni une photo, ou un fichier vide, n'entre pas`() {
        assertEquals(Lu.Illisible, Importer.lire(app, partage("Tableau.xlsx", ByteArray(300))))
        assertEquals(Lu.Illisible, Importer.lire(app, partage("Notes.txt", ByteArray(300))))
        assertNull(Importer.apercu(app, Uri.parse("content://autre.app/documents/Tableau.xlsx")))
        assertEquals(Lu.Illisible, Importer.lire(app, partage("Vide.pdf", ByteArray(0))))
    }

    @Test fun `la photo se prend dans un coin de l'app prêté le temps du geste`() {
        val (fichier, adresse) = Importer.nouvellePhoto(app, LocalDateTime.of(2026, 12, 30, 14, 5))!!
        assertEquals("Photo 2026-12-30 14.05.jpg", fichier.name)
        assertEquals(File(app.cacheDir, Importer.DOSSIER_PHOTOS), fichier.parentFile)
        assertEquals("content", adresse.scheme)
        assertEquals(app.packageName + ".fichiers", adresse.authority)
        // L'appareil photo n'a rien écrit : rien n'est rangé.
        assertNull(Importer.photoPrise(fichier))
        val (pleine, _) = Importer.nouvellePhoto(app)!!
        pleine.writeBytes(ByteArray(900) { 7 })
        val photo = Importer.photoPrise(pleine)!!
        assertEquals("image/jpeg", photo.type)
        assertEquals(900, photo.octets.size)
        // La photo ne reste pas sur le téléphone une fois lue.
        assertFalse(pleine.exists())
    }

    @Test fun `un fichier est confié au lecteur du téléphone en lecture seule`() {
        val dossier = File(app.cacheDir, TachesViewModel.DOSSIER_OUVERTS).apply { mkdirs() }
        val fichier = File(dossier, "Devis.pdf").apply { writeBytes(FauxServeurMail.pdf()) }
        assertTrue(Importer.ouvrir(app, Ouvrable(fichier, "application/pdf")))
        val demande = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, demande.action)
        assertEquals("application/pdf", demande.type)
        assertEquals("content", demande.data!!.scheme)
        assertEquals(app.packageName + ".fichiers", demande.data!!.authority)
        assertTrue(demande.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(0, demande.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }

    @Test fun `seuls deux dossiers du cache se prêtent, et le prêteur n'est pas ouvert aux autres apps`() {
        // Un fichier ailleurs dans l'app (la base, les réglages) ne peut pas être prêté.
        val ailleurs = File(app.filesDir, "secret.txt").apply { writeText("x") }
        assertFalse(Importer.ouvrir(app, Ouvrable(ailleurs, "application/pdf")))
        val preteur = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PROVIDERS).providers!!.single { it.authority == app.packageName + ".fichiers" }
        assertFalse(preteur.exported)
        assertTrue(preteur.grantUriPermissions)
    }

    @Test fun `l'app reçoit en partage les PDF et les images, rien d'autre`() {
        fun accepte(type: String) = app.packageManager.queryIntentActivities(Intent(Intent.ACTION_SEND).setType(type).setPackage(app.packageName), 0).isNotEmpty()
        assertTrue(accepte("application/pdf"))
        assertTrue(accepte("image/jpeg"))
        assertTrue(accepte("image/png"))
        assertFalse(accepte("text/plain"))
        assertFalse(accepte("application/zip"))
        assertFalse(accepte("video/mp4"))
    }
}
