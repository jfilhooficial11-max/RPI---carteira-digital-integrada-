package br.com.rpi.app

import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlin.math.cos
import kotlin.math.sin

val Fundo = Color(0xFF17181B)
val Luz = Color(0xFF3A3D43)
val Superficie = Color(0xFF24262A)
val Texto = Color(0xFFD8D6D0)
val Texto2 = Color(0xFF9B9A96)
val Prata1 = Color(0xFFB9B6AD)
val Prata2 = Color(0xFFC9C7C0)
val Prata3 = Color(0xFF8E8C86)
val Prata4 = Color(0xFFE4E2DC)
val Metal = Brush.linearGradient(listOf(Prata3, Prata4, Prata1))
val PrataBotao = Brush.linearGradient(listOf(Prata4, Prata1, Prata3))
val UFS = "AC AL AP AM BA CE DF ES GO MA MT MS MG PA PB PR PE PI RJ RN RS RO RR SC SP SE TO".split(" ")

@OptIn(ExperimentalTextApi::class)
val Manrope = FontFamily(
    listOf(400, 600, 800).map {
        Font(R.font.manrope, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    }
)

@Composable
fun T(
    s: String, tam: Int = 14, peso: Int = 400, cor: Color = Texto, m: Modifier = Modifier,
    centro: Boolean = false, pincel: Brush? = null
) {
    val base = TextStyle(fontFamily = Manrope, fontSize = tam.sp, fontWeight = FontWeight(peso),
        textAlign = if (centro) TextAlign.Center else TextAlign.Start)
    Text(s, m, style = if (pincel != null) base.copy(brush = pincel) else base.copy(color = cor))
}

@Composable
fun Titulo(s: String) = T(s, 24, 800, pincel = Metal, m = Modifier.padding(vertical = 6.dp))

@Composable
fun Sub(s: String) = Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Canvas(Modifier.size(9.dp)) {
        val p = Path().apply { moveTo(size.width / 2, 0f); lineTo(size.width, size.height / 2); lineTo(size.width / 2, size.height); lineTo(0f, size.height / 2); close() }
        drawPath(p, Prata1)
    }
    T(s, 14, 800, m = Modifier.padding(horizontal = 9.dp))
    Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(Prata3, Color.Transparent))))
}

/** Cartão translúcido com reflexo diagonal e padrão cobogó. */
@Composable
fun Cartao(m: Modifier = Modifier.fillMaxWidth(), tracejado: Boolean = false, aoTocar: (() -> Unit)? = null, conteudo: @Composable ColumnScope.() -> Unit) {
    val forma = RoundedCornerShape(26.dp)
    var mod = m.clip(forma)
    if (!tracejado) mod = mod.background(Superficie.copy(alpha = .86f)).drawBehind {
        val passo = 20.dp.toPx()
        var x = passo / 2
        while (x < size.width) {
            var y = passo / 2
            while (y < size.height) { drawCircle(Texto.copy(alpha = .03f), 9.dp.toPx(), Offset(x, y), style = Stroke(1.dp.toPx())); y += passo }
            x += passo
        }
        drawRect(Brush.linearGradient(0f to Texto.copy(alpha = .08f), .4f to Color.Transparent))
    }.border(1.dp, Texto.copy(alpha = .13f), forma)
    else mod = mod.drawBehind {
        drawRoundRect(Prata1.copy(alpha = .5f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(26.dp.toPx()),
            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
    }
    if (aoTocar != null) mod = mod.clickable(onClick = aoTocar)
    Column(mod.padding(16.dp), content = conteudo)
}

@Composable
fun Botao(texto: String, m: Modifier = Modifier, principal: Boolean = false, icone: String? = null, aoTocar: () -> Unit) {
    val fonte = remember { MutableInteractionSource() }
    val apertado by fonte.collectIsPressedAsState()
    val forma = RoundedCornerShape(50)
    val desce = if (apertado) 4.dp else 0.dp
    Box(m.padding(bottom = 6.dp)) {
        Box(Modifier.matchParentSize().offset(y = 4.dp).background(Color(0xFF101113), forma))
        Column(
            Modifier.fillMaxWidth().offset(y = desce).clip(forma)
                .background(if (principal) PrataBotao else Brush.verticalGradient(listOf(Color(0xFF34373C), Color(0xFF222428))))
                .border(1.dp, Texto.copy(alpha = .15f), forma)
                .clickable(fonte, null, onClick = aoTocar).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val cor = if (principal) Fundo else Texto
            if (icone != null) Icone(icone, cor)
            T(texto, if (icone != null) 11 else 13, if (principal) 800 else 600, cor)
        }
    }
}

@Composable
fun Campo(valor: String, dica: String, senha: Boolean = false, teclado: KeyboardType = KeyboardType.Text, mudou: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        T(dica, 11, 600, Texto2, Modifier.padding(start = 16.dp, bottom = 2.dp))
        BasicTextField(
            valor, mudou, singleLine = true,
            textStyle = TextStyle(color = Texto, fontFamily = Manrope, fontSize = 15.sp),
            cursorBrush = SolidColor(Prata4),
            keyboardOptions = KeyboardOptions(keyboardType = if (senha) KeyboardType.Password else teclado),
            visualTransformation = if (senha) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color(0xFF1C1D20))
                .border(1.dp, Texto.copy(alpha = .15f), RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 13.dp)
        )
    }
}

val ICONES = mapOf(
    "Início" to "M3 11L12 4L21 11V20H15V14H9V20H3Z",
    "Carteira" to "M3 7H19V20H3ZM3 7L16 4V7M15 13H19",
    "Buscar" to "M11 4a7 7 0 1 0 0.1 0ZM16 16L20 20",
    "Documentos" to "M6 3H14L18 7V21H6ZM14 3V7H18M9 12H15M9 16H15",
    "Perfil" to "M12 4a4 4 0 1 0 0.1 0ZM4 21C5 12 19 12 20 21",
    "Importar" to "M12 3V15M7 10L12 15L17 10M4 20H20",
    "Enviar" to "M21 3L3 10L10 13L13 20ZM21 3L10 13"
)

@Composable
fun Icone(nome: String, cor: Color) {
    val caminho = remember(nome) { PathParser().parsePathString(ICONES.getValue(nome)).toPath() }
    Canvas(Modifier.size(20.dp)) {
        scale(size.width / 24f, Offset.Zero) { drawPath(caminho, cor, style = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

/** Fundo com luz radial e referências à bandeira: losango, círculo, faixa, 27 estrelas com as siglas e calçadão. */
@Composable
fun FundoBandeira() {
    val medidor = rememberTextMeasurer()
    Canvas(Modifier.fillMaxSize().background(Fundo)) {
        val w = size.width; val h = size.height
        drawRect(Brush.radialGradient(listOf(Luz, Color.Transparent), Offset(w / 2, -w * .1f), w))
        val c = Texto.copy(alpha = .18f)
        val traco = Stroke(1.5.dp.toPx())
        val cx = w / 2; val cy = h / 2
        drawPath(Path().apply { moveTo(cx, cy - w * .68f); lineTo(w * .98f, cy); lineTo(cx, cy + w * .68f); lineTo(w * .02f, cy); close() }, c, style = traco)
        val r = w * .28f
        drawCircle(c, r, Offset(cx, cy), style = traco)
        for (d in listOf(0f, w * .045f)) drawPath(Path().apply { moveTo(cx - r * .96f, cy - r * .25f + d); quadraticTo(cx, cy - r * .5f + d, cx + r * .92f, cy + r * .27f + d) }, c, style = traco)
        UFS.forEachIndexed { i, uf ->
            val a = i / 27.0 * 6.283
            val x = cx + (w * .37f * cos(a)).toFloat(); val y = cy + (w * .37f * sin(a)).toFloat()
            drawCircle(c, 2.dp.toPx(), Offset(x, y))
            val t = medidor.measure(uf, TextStyle(fontFamily = Manrope, fontSize = 8.sp, fontWeight = FontWeight(800)))
            drawText(t, c, Offset(cx + (w * .43f * cos(a)).toFloat() - t.size.width / 2, cy + (w * .43f * sin(a)).toFloat() - t.size.height / 2))
        }
        val onda = w / 8
        var y = h * .87f
        while (y < h) {
            val p = Path().apply { moveTo(0f, y); var x = 0f; var sobe = -1; while (x < w) { quadraticTo(x + onda / 2, y + sobe * onda * .35f, x + onda, y); x += onda; sobe = -sobe } }
            drawPath(p, c, style = traco); y += 20.dp.toPx()
        }
    }
}

@Composable
fun Topo() = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    Canvas(Modifier.size(150.dp, 94.dp)) {
        val u = size.width / 150f
        scale(u, Offset.Zero) {
            val s = Stroke(1.5f)
            drawPath(PathParser().parsePathString("M75 3L147 47L75 91L3 47ZM48 40Q76 33 102 55M47 47Q74 41 100 61").toPath(), Prata2, style = s)
            drawCircle(Prata2, 28f, Offset(75f, 47f), style = s)
            listOf(Triple(76f, 27f, 1.8f), Triple(75f, 69f, 2.4f), Triple(63f, 57f, 1.8f), Triple(89f, 36f, 1.5f), Triple(81f, 61f, 1f))
                .forEach { drawCircle(Prata4, it.third, Offset(it.first, it.second)) }
        }
    }
    T("R P I", 34, 800, pincel = Metal)
    T("Registro Pessoal Individual", 12, cor = Texto2)
    Canvas(Modifier.padding(top = 4.dp).size(120.dp, 14.dp)) {
        val u = size.width / 120f
        scale(u, Offset.Zero) { drawPath(PathParser().parsePathString("M0 7q15 -10 30 0t30 0t30 0t30 0").toPath(), Prata3, style = Stroke(1.5f)) }
    }
}

@Composable
fun Rodape() = Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
    UFS.chunked(9).forEach { linha ->
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            linha.forEach { uf ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.size(8.dp)) {
                        val a = size.width / 2; val b = size.width * .15f
                        drawPath(Path().apply { moveTo(a, 0f); lineTo(a + b, a - b); lineTo(size.width, a); lineTo(a + b, a + b); lineTo(a, size.width); lineTo(a - b, a + b); lineTo(0f, a); lineTo(a - b, a - b); close() }, Prata1)
                    }
                    T(uf, 10, 800, Texto2)
                }
            }
        }
    }
}

@Composable
fun Retrato(foto: ImageBitmap?, iniciais: String, tam: Dp, letra: Int) =
    Box(Modifier.size(tam).clip(RoundedCornerShape(50)).background(Color(0xFF2E3035)), Alignment.Center) {
        if (foto != null) Image(foto, "Foto", Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else T(iniciais, letra, 800)
    }

@Composable
fun FotoGrande(foto: ImageBitmap?, iniciais: String, aoTocar: () -> Unit) {
    val ctx = LocalContext.current
    val parado = remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val giro = if (parado) 0f else {
        val t = rememberInfiniteTransition(label = "anel")
        val v by t.animateFloat(0f, 360f, infiniteRepeatable(tween(18000, easing = LinearEasing)), label = "giro")
        v
    }
    Box(Modifier.size(160.dp).clickable(onClickLabel = "Trocar foto", onClick = aoTocar), Alignment.Center) {
        Box(Modifier.size(112.dp).rotate(45f).border(1.dp, Prata1.copy(alpha = .4f), RoundedCornerShape(12.dp)))
        Canvas(Modifier.fillMaxSize().rotate(giro)) {
            drawCircle(Prata1, size.width / 2 - 2.dp.toPx(), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))))
        }
        Retrato(foto, iniciais, 134.dp, 40)
    }
}

@Composable
fun Anel(porcento: Int) = Box(Modifier.size(120.dp), Alignment.Center) {
    Canvas(Modifier.fillMaxSize().padding(8.dp)) {
        val s = Stroke(12.dp.toPx())
        drawArc(Color(0xFF34363B), 0f, 360f, false, style = s, size = Size(size.width, size.height))
        drawArc(Prata2, -90f, porcento * 3.6f, false, style = s, size = Size(size.width, size.height))
    }
    T("$porcento%", 24, 800)
}
