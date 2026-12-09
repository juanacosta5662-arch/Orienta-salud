package co.orientasalud.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Prepara los documentos para guardarlos dentro de Firestore (plan gratuito de Firebase, sin Storage):
 * las fotos se reducen y comprimen a JPEG; los PDF se aceptan si pesan menos del límite.
 */
object Archivos {
    /** Firestore admite hasta 1 MB por documento; dejamos margen. */
    const val LIMITE_BYTES = 700_000
    private const val LADO_MAXIMO = 1600

    class ArchivoPreparado(val bytes: ByteArray, val mime: String, val nombre: String)

    class ArchivoNoValido(mensaje: String) : Exception(mensaje)

    fun preparar(context: Context, uri: Uri): ArchivoPreparado {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: ""
        val nombre = nombreDe(context, uri)
        val crudo = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw ArchivoNoValido("No se pudo abrir el archivo.")
        val esPdf = mime == "application/pdf" || nombre.lowercase().endsWith(".pdf")
        if (esPdf) {
            if (crudo.size > LIMITE_BYTES) {
                throw ArchivoNoValido(
                    "El PDF pesa " + (crudo.size / 1024) + " KB y el límite es " + (LIMITE_BYTES / 1024) +
                        " KB. Sube una foto del documento o un PDF más liviano.",
                )
            }
            return ArchivoPreparado(crudo, "application/pdf", nombre)
        }
        val foto = decodificarFoto(crudo) ?: throw ArchivoNoValido("Ese archivo no es una foto ni un PDF.")
        return ArchivoPreparado(comprimir(foto), "image/jpeg", nombre.substringBeforeLast('.') + ".jpg")
    }

    private fun nombreDe(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.let { return it }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "documento"
    }

    private fun decodificarFoto(bytes: ByteArray): Bitmap? {
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, limites)
        if (limites.outWidth <= 0) return null
        var muestra = 1
        while (maxOf(limites.outWidth, limites.outHeight) / (muestra * 2) >= LADO_MAXIMO) muestra *= 2
        val bmp = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = muestra },
        ) ?: return null
        // Las fotos de la cámara guardan el giro aparte: se aplica para que no queden de lado.
        val giro = try {
            when (ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } catch (_: Exception) {
            0f
        }
        val girada = if (giro == 0f) bmp else
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(giro) }, true)
        return escalar(girada, LADO_MAXIMO)
    }

    private fun escalar(bmp: Bitmap, lado: Int): Bitmap {
        val mayor = maxOf(bmp.width, bmp.height)
        if (mayor <= lado) return bmp
        val f = lado.toFloat() / mayor
        return Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt(), (bmp.height * f).toInt(), true)
    }

    private fun comprimir(original: Bitmap): ByteArray {
        var bmp = original
        while (true) {
            for (calidad in listOf(85, 75, 65, 55, 45)) {
                val salida = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, calidad, salida)
                if (salida.size() <= LIMITE_BYTES) return salida.toByteArray()
            }
            bmp = escalar(bmp, (maxOf(bmp.width, bmp.height) * 0.75f).toInt())
        }
    }

    /** Convierte un documento guardado en imágenes para verlo en pantalla (un PDF da una imagen por página). */
    fun aImagenes(context: Context, bytes: ByteArray, mime: String, maxPaginas: Int = 6): List<Bitmap> {
        if (mime != "application/pdf") {
            return listOfNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
        }
        val archivo = File(context.cacheDir, "vista-" + System.nanoTime() + ".pdf")
        archivo.writeBytes(bytes)
        try {
            ParcelFileDescriptor.open(archivo, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { pdf ->
                    return (0 until minOf(pdf.pageCount, maxPaginas)).map { i ->
                        pdf.openPage(i).use { pagina ->
                            val ancho = 1200
                            val alto = (ancho.toFloat() * pagina.height / pagina.width).toInt()
                            val bmp = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            pagina.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp
                        }
                    }
                }
            }
        } finally {
            archivo.delete()
        }
    }

    /** Archivo temporal donde la cámara guarda la foto. */
    fun archivoParaFoto(context: Context): File {
        val carpeta = File(context.cacheDir, "fotos").apply { mkdirs() }
        return File(carpeta, "foto-" + System.currentTimeMillis() + ".jpg")
    }
}
