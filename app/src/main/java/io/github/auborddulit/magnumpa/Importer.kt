package io.github.auborddulit.magnumpa

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.taches.Enquete
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Ce que l'on sait d'un fichier choisi ou partagé, avant de le lire : son nom, son genre et sa taille si elle est connue. */
data class Apercu(val nom: String, val type: String, val taille: Long?) {
    val photo: Boolean get() = type.startsWith("image/")
}

/** Ce qu'a donné la lecture d'un fichier choisi ou partagé. */
sealed interface Lu {
    class Pret(val document: Document) : Lu
    /** Au-delà de la taille permise : rien n'est rangé, plutôt qu'un fichier tronqué. */
    data object TropGros : Lu
    /** Ni un PDF ni une photo, ou un fichier que l'autre app ne laisse pas lire. */
    data object Illisible : Lu
}

/**
 * Les fichiers qui entrent dans l'app (choisis, photographiés ou partagés) et ceux qu'elle confie
 * au lecteur du téléphone. Seuls les PDF et les images sont acceptés.
 */
object Importer {
    /** Ce que le sélecteur de fichiers d'Android doit proposer. */
    val GENRES = arrayOf("application/pdf", "image/*")

    private fun autorite(contexte: Context) = contexte.packageName + ".fichiers"

    private fun accepte(type: String) = type == "application/pdf" || type.startsWith("image/")

    /** Le nom, le genre et la taille d'un fichier, sans le lire. Null si ce n'est ni un PDF ni une image. */
    fun apercu(contexte: Context, uri: Uri): Apercu? = try {
        var nom = ""
        var taille: Long? = null
        contexte.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { ligne ->
            if (ligne.moveToFirst()) {
                ligne.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 && !ligne.isNull(it) }?.let { nom = ligne.getString(it).orEmpty() }
                ligne.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !ligne.isNull(it) }?.let { taille = ligne.getLong(it).takeIf { t -> t > 0 } }
            }
        }
        if (nom.isBlank()) nom = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        val type = Fichiers.type(nom, contexte.contentResolver.getType(uri).orEmpty())
        if (type == null || !accepte(type)) null else Apercu(nom.ifBlank { contexte.getString(if (type.startsWith("image/")) R.string.nom_photo_seul else R.string.nom_document_seul) }, type, taille)
    } catch (_: RuntimeException) {
        // L'autre app a retiré son autorisation, ou ne répond pas.
        null
    }

    /** Lit un fichier choisi ou partagé, en entier ou pas du tout. */
    fun lire(contexte: Context, uri: Uri, max: Int = Enquete.TAILLE_MAX): Lu {
        val apercu = apercu(contexte, uri) ?: return Lu.Illisible
        if ((apercu.taille ?: 0) > max) return Lu.TropGros
        return try {
            val octets = contexte.contentResolver.openInputStream(uri)?.use { flux ->
                val sortie = ByteArrayOutputStream()
                val tampon = ByteArray(64 * 1024)
                while (true) {
                    val lus = flux.read(tampon)
                    if (lus < 0) break
                    sortie.write(tampon, 0, lus)
                    if (sortie.size() > max) return Lu.TropGros
                }
                sortie.toByteArray()
            }
            if (octets == null || octets.isEmpty()) Lu.Illisible else Lu.Pret(Document(apercu.nom, apercu.type, octets))
        } catch (_: IOException) {
            Lu.Illisible
        } catch (_: RuntimeException) {
            Lu.Illisible
        }
    }

    /** Un fichier vide où l'appareil photo du téléphone écrira, et l'adresse à lui donner. Les photos d'avant sont retirées. */
    fun nouvellePhoto(contexte: Context, quand: LocalDateTime = LocalDateTime.now()): Pair<File, Uri>? = try {
        val dossier = File(contexte.cacheDir, DOSSIER_PHOTOS)
        dossier.deleteRecursively()
        dossier.mkdirs()
        val fichier = File(dossier, contexte.getString(R.string.nom_photo, DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm").format(quand)) + ".jpg")
        fichier.createNewFile()
        fichier to FileProvider.getUriForFile(contexte, autorite(contexte), fichier)
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** La photo qui vient d'être prise, ou null si l'appareil photo n'a rien écrit. */
    fun photoPrise(fichier: File): Document? = try {
        fichier.takeIf { it.length() > 0 }?.let { Document(it.name, "image/jpeg", it.readBytes()) }
    } catch (_: IOException) {
        null
    } finally {
        fichier.delete()
    }

    /** Confie un fichier au lecteur du téléphone, en lecture seule. Faux si aucune app ne sait l'ouvrir. */
    fun ouvrir(contexte: Context, ouvrable: Ouvrable): Boolean = try {
        val adresse = FileProvider.getUriForFile(contexte, autorite(contexte), ouvrable.fichier)
        val demande = Intent(Intent.ACTION_VIEW).setDataAndType(adresse, ouvrable.type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Depuis un écran, le lecteur s'ouvre par-dessus l'app : le retour y ramène.
        if (contexte !is Activity) demande.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        contexte.startActivity(demande)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

    /** Dans le cache de l'app : la photo que l'appareil photo est en train de prendre. */
    const val DOSSIER_PHOTOS = "photos"
}
