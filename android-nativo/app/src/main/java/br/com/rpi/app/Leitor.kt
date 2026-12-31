package br.com.rpi.app

import android.graphics.Bitmap
import android.graphics.Matrix
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Lê o texto no próprio aparelho (ML Kit) e classifica. Chamar fora da thread principal. */
fun analisar(ctx: MainActivity, bytes: ByteArray, pdf: Boolean): Leitura {
    val imagens: List<Bitmap> = runCatching {
        if (pdf) paginas(ctx, bytes).take(3) else listOfNotNull(reduzir(bytes, 2200))
    }.getOrDefault(emptyList())
    val motor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    try {
        fun texto(b: Bitmap, giro: Int): String = runCatching {
            Tasks.await(motor.process(InputImage.fromBitmap(b, giro))).text
        }.getOrDefault("")
        var melhor = Classificador.ler(imagens.joinToString("\n") { texto(it, 0) })
        // Foto deitada ou de ponta-cabeça: tenta outros ângulos.
        for (giro in listOf(90, 270, 180)) {
            if (melhor.tipo != null) break
            val outra = Classificador.ler(imagens.joinToString("\n") { texto(it, giro) })
            if (outra.tipo != null) melhor = outra
        }
        return melhor
    } finally {
        motor.close()
    }
}
