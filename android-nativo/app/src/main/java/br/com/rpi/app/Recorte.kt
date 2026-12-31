package br.com.rpi.app

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Ajuste da foto de perfil: arrastar para posicionar, dois dedos ou a barra para o zoom. */
@Composable
fun Recorte(bmp: Bitmap, cancelar: () -> Unit, salvar: (ByteArray) -> Unit) {
    var lado by remember { mutableFloatStateOf(0f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pos by remember { mutableStateOf(Offset.Zero) }
    val imagem = remember(bmp) { bmp.asImageBitmap() }
    fun escala(z: Float) = lado / minOf(bmp.width, bmp.height) * z
    fun limitar(p: Offset, z: Float): Offset {
        val x = maxOf(0f, (bmp.width * escala(z) - lado) / 2)
        val y = maxOf(0f, (bmp.height * escala(z) - lado) / 2)
        return Offset(p.x.coerceIn(-x, x), p.y.coerceIn(-y, y))
    }
    BackHandler(onBack = cancelar)
    Column(Modifier.fillMaxSize().padding(22.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Titulo("Ajustar foto")
        T("Arraste para posicionar. Use dois dedos ou a barra para aumentar.", 12, cor = Texto2, centro = true)
        Canvas(Modifier.padding(vertical = 16.dp).fillMaxWidth().aspectRatio(1f).clipToBounds()
            .onSizeChanged { lado = it.width.toFloat() }
            .pointerInput(bmp) {
                detectTransformGestures { _, arrasto, z, _ ->
                    zoom = (zoom * z).coerceIn(1f, 5f)
                    pos = limitar(pos + arrasto, zoom)
                }
            }) {
            if (lado > 0f) {
                val w = bmp.width * escala(zoom); val h = bmp.height * escala(zoom)
                drawImage(imagem, dstOffset = IntOffset(((lado - w) / 2 + pos.x).roundToInt(), ((lado - h) / 2 + pos.y).roundToInt()),
                    dstSize = IntSize(w.roundToInt(), h.roundToInt()))
                val fora = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, lado, lado)); addOval(Rect(0f, 0f, lado, lado))
                }
                drawPath(fora, Fundo.copy(alpha = .75f))
                drawCircle(Prata2, lado / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            }
        }
        Slider(zoom, { zoom = it; pos = limitar(pos, it) }, valueRange = 1f..5f,
            colors = SliderDefaults.colors(thumbColor = Prata4, activeTrackColor = Prata1, inactiveTrackColor = Superficie))
        Botao("Usar esta foto", Modifier.fillMaxWidth(), principal = true) {
            if (lado > 0f) {
                val s = escala(zoom)
                val tam = (lado / s).roundToInt().coerceIn(1, minOf(bmp.width, bmp.height))
                val x = (((bmp.width * s - lado) / 2 - pos.x) / s).roundToInt().coerceIn(0, bmp.width - tam)
                val y = (((bmp.height * s - lado) / 2 - pos.y) / s).roundToInt().coerceIn(0, bmp.height - tam)
                val corte = Bitmap.createBitmap(bmp, x, y, tam, tam)
                val saida = Bitmap.createScaledBitmap(corte, 800, 800, true)
                val b = ByteArrayOutputStream()
                saida.compress(Bitmap.CompressFormat.JPEG, 92, b)
                salvar(b.toByteArray())
            }
        }
        Botao("Cancelar", Modifier.fillMaxWidth(), aoTocar = cancelar)
    }
}
