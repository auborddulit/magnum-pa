package io.github.auborddulit.magnumpa.ia

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** Une photo prête à partir : ses octets et son format. */
class Image(val octets: ByteArray, val type: String)

/** Ce que l'app regarde d'un PDF ou d'une photo avant de l'envoyer à l'IA, avec les outils d'Android seulement. */
object Documents {
    /** Les formats de photo que l'IA accepte tels quels. */
    private val ACCEPTES = setOf("image/jpeg", "image/png", "image/webp", "image/gif")
    /** Le grand côté d'une photo envoyée, au plus : assez pour lire un devis photographié. */
    private const val COTE = 2000
    private const val POIDS = 3_500_000

    /**
     * Le nombre de pages d'un PDF. Null s'il ne s'ouvre pas : abîmé, ou protégé par un mot de
     * passe (l'IA ne sait pas les lire non plus).
     */
    fun pages(octets: ByteArray): Int? {
        var copie: File? = null
        return try {
            copie = File.createTempFile("pages", ".pdf").also { it.writeBytes(octets) }
            ParcelFileDescriptor.open(copie, ParcelFileDescriptor.MODE_READ_ONLY).use { fichier ->
                PdfRenderer(fichier).use { it.pageCount }.takeIf { it > 0 }
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null // protégé par un mot de passe
        } catch (_: RuntimeException) {
            null
        } finally {
            copie?.delete()
        }
    }

    /**
     * Une photo telle que l'IA l'accepte : inchangée si elle est déjà dans un format et une taille
     * convenables, sinon une copie réduite, remise à l'endroit. L'original, lui, n'est jamais touché.
     * Null si la photo est illisible.
     */
    fun alleger(octets: ByteArray, type: String): Image? = try {
        val mesure = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(octets, 0, octets.size, mesure)
        val cote = maxOf(mesure.outWidth, mesure.outHeight)
        when {
            cote <= 0 -> null
            type in ACCEPTES && cote <= COTE && octets.size <= POIDS -> Image(octets, type)
            else -> {
                // Une première réduction à la lecture épargne la mémoire du téléphone.
                var pas = 1
                while (cote / (pas * 2) >= COTE) pas *= 2
                val lue = BitmapFactory.decodeByteArray(octets, 0, octets.size, BitmapFactory.Options().apply { inSampleSize = pas })
                if (lue == null) null else {
                    val echelle = minOf(1f, COTE.toFloat() / maxOf(lue.width, lue.height))
                    val sens = Matrix().apply { postScale(echelle, echelle); postRotate(rotation(octets)) }
                    val droite = Bitmap.createBitmap(lue, 0, 0, lue.width, lue.height, sens, true)
                    val sortie = ByteArrayOutputStream()
                    droite.compress(Bitmap.CompressFormat.JPEG, 85, sortie)
                    Image(sortie.toByteArray(), "image/jpeg")
                }
            }
        }
    } catch (_: RuntimeException) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    /** De combien tourner la photo pour la remettre à l'endroit, d'après ce que l'appareil y a noté. */
    private fun rotation(octets: ByteArray): Float = try {
        when (ExifInterface(ByteArrayInputStream(octets)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } catch (_: IOException) {
        0f
    }
}
