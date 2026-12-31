package br.com.rpi.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Linha "rótulo: valor" usada nos cartões e no detalhe. */
@Composable
fun Dado(rotulo: String, valor: String) = Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
    T(rotulo, 11, 600, Texto2, Modifier.weight(.42f))
    T(valor, 12, 600, m = Modifier.weight(.58f))
}

fun dadosDe(d: Documento): List<Pair<String, String>> = buildList {
    d.info.forEach { add(it.key to it.value) }
    if (d.numero.isNotEmpty() && d.numero != d.info["CPF"]) add("Número" to d.numero)
    if (d.emissao.isNotEmpty()) add("Emissão" to d.emissao)
    if (d.validade.isNotEmpty()) add("Validade" to d.validade)
}

@Composable
private fun Miniatura(loja: Loja, ctx: MainActivity, d: Documento) {
    val img by produceState<ImageBitmap?>(null, d.id) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val b = loja.conteudo(d.id)
                (if (d.pdf) paginas(ctx, b, 1).firstOrNull() else reduzir(b, 300))?.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(Modifier.size(62.dp, 78.dp).clip(RoundedCornerShape(12.dp)).background(Superficie), Alignment.Center) {
        val i = img
        if (i != null) Image(i, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else T(if (d.pdf) "PDF" else "IMG", 11, 800, Texto2)
    }
}

@Composable
fun AbaDocumentos(loja: Loja, ctx: MainActivity, abrir: (Documento) -> Unit) {
    val docs = loja.dados.docs
    Titulo("Documentos")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("${docs.count { !it.pdf }}" to "imagens", "${docs.count { it.pdf }}" to "PDFs",
            String.format(Locale("pt", "BR"), "%.1f", docs.sumOf { it.bytes } / 1048576.0) to "MB").forEach { (n, r) ->
            Cartao(Modifier.weight(1f)) {
                T(n, 20, 800, m = Modifier.fillMaxWidth(), centro = true)
                T(r, 10, cor = Texto2, m = Modifier.fillMaxWidth(), centro = true)
            }
        }
    }
    Cartao {
        T("Envie PDF, JPG ou PNG. A IA do aparelho lê e organiza.", 12, cor = Texto2)
        Spacer(Modifier.height(8.dp))
        Botao("Importar e organizar", Modifier.fillMaxWidth(), principal = true) { ctx.importarSozinho(loja) }
    }
    if (docs.isEmpty()) T("Nenhum documento ainda.", 12, cor = Texto2)
    CATEGORIAS.forEachIndexed { c, nomeCat ->
        val grupo = docs.filter { it.cat == c }.sortedBy { it.nome.lowercase() }
        if (grupo.isNotEmpty()) {
            Sub("$nomeCat (${grupo.size})")
            grupo.forEach { d ->
                key(d.id) {
                    Cartao(aoTocar = { abrir(d) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Miniatura(loja, ctx, d)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                T(d.nome, 15, 800)
                                T("${d.situacao()} · ${if (d.pdf) "PDF" else "Imagem"} · Não verificado", 11, cor = Texto2)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        val linhas = dadosDe(d)
                        if (linhas.isEmpty()) T("Sem informações lidas. Toque para corrigir ou ler de novo.", 11, cor = Texto2)
                        linhas.forEach { Dado(it.first, it.second) }
                    }
                }
            }
        }
    }
    Sub("Enviar")
    Cartao { T("Seleção de vários, Enviar PDF e Enviar imagem chegam na próxima etapa.", 12, cor = Texto2) }
}
