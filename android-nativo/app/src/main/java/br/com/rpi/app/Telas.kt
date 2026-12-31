package br.com.rpi.app

import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FILTROS = listOf("Todos", "Vencendo", "Vencidos", "Favoritos", "PDF", "Imagens")
private const val LIMITE = 20 * 1024 * 1024

private fun iniciais(n: String) = n.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }

private fun reduzir(b: ByteArray, max: Int): Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(b, 0, b.size, o)
    var s = 1
    while (maxOf(o.outWidth, o.outHeight) / s > max) s *= 2
    return BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s })
}

private fun paginas(ctx: MainActivity, b: ByteArray): List<Bitmap> {
    val tmp = File.createTempFile("ver", ".pdf", ctx.cacheDir)
    try {
        tmp.writeBytes(b)
        ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                return (0 until minOf(r.pageCount, 10)).map { i ->
                    r.openPage(i).use { p ->
                        val bmp = Bitmap.createBitmap(1000, maxOf(1, 1000 * p.height / p.width), Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        }
    } finally {
        tmp.delete()
    }
}

private fun aviso(ctx: MainActivity, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()

private fun lerArquivo(ctx: MainActivity, uri: Uri): ByteArray? = runCatching {
    ctx.contentResolver.openInputStream(uri)!!.use { e ->
        val s = ByteArrayOutputStream()
        val buf = ByteArray(65536)
        while (true) {
            val n = e.read(buf)
            if (n < 0) break
            s.write(buf, 0, n)
            if (s.size() > LIMITE) return null
        }
        s.toByteArray()
    }
}.getOrNull()

private fun nomeDe(ctx: MainActivity, uri: Uri): String = runCatching {
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
}.getOrNull() ?: "Documento"

private data class Escolhido(val bytes: ByteArray, val nome: String, val pdf: Boolean)

@Composable
private fun Selo(d: Documento) {
    val s = d.situacao()
    val forma = RoundedCornerShape(50)
    val cheio = s == "Vencido"
    T(s, 11, 600, if (cheio) Fundo else Texto,
        Modifier.clip(forma).background(if (cheio) Prata4 else Color.Transparent)
            .border(if (s == "Vencendo") 2.dp else 1.dp, Prata1.copy(alpha = .6f), forma).padding(horizontal = 9.dp, vertical = 3.dp))
}

@Composable
private fun Item(d: Documento, abrir: (Documento) -> Unit) = Cartao(aoTocar = { abrir(d) }) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(d.nome, 14, 800)
            T(CATEGORIAS[d.cat] + " · " + d.validade.ifEmpty { "Sem validade" }, 12, cor = Texto2)
        }
        Selo(d)
    }
}

@Composable
private fun Lista(l: List<Documento>, abrir: (Documento) -> Unit) {
    if (l.isEmpty()) T("Nada por aqui.", 12, cor = Texto2)
    l.forEach { Item(it, abrir) }
}

@Composable
private fun Numeros(vararg v: Pair<String, String>) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    v.forEach { (n, t) ->
        Cartao(Modifier.weight(1f)) {
            T(n, 20, 800, m = Modifier.fillMaxWidth(), centro = true)
            T(t, 10, cor = Texto2, m = Modifier.fillMaxWidth(), centro = true)
        }
    }
}

@Composable
private fun Filtros(opcoes: List<String>, atual: String, contar: ((String) -> Int)? = null, escolher: (String) -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opcoes.forEach { o ->
            Botao(if (contar == null) o else "$o ${contar(o)}", Modifier.width(IntrinsicSize.Max), principal = o == atual) { escolher(o) }
        }
    }

@Composable
fun App(loja: Loja, ctx: MainActivity, sair: () -> Unit) {
    var tela by remember { mutableStateOf("Início") }
    var aberto by remember { mutableStateOf<String?>(null) }
    var expandido by remember { mutableStateOf<String?>(null) }
    var filtroCarteira by remember { mutableStateOf("Todos") }
    var porNome by remember { mutableStateOf(true) }
    var filtro by remember { mutableStateOf("Todos") }
    var busca by remember { mutableStateOf("") }
    var sugestao by remember { mutableStateOf("") }
    var versaoFoto by remember { mutableIntStateOf(0) }
    val dados = loja.dados
    val docs = dados.docs
    val foto = remember(versaoFoto) {
        if (loja.temFoto()) runCatching { reduzir(loja.conteudo("foto"), 800)?.asImageBitmap() }.getOrNull() else null
    }
    val trocarFoto = {
        ctx.escolher(arrayOf("image/jpeg", "image/png")) { uri ->
            val b = lerArquivo(ctx, uri)
            if (b == null || reduzir(b, 800) == null) aviso(ctx, "Não foi possível usar essa imagem (máximo de 20 MB).")
            else { loja.gravar("foto", b); versaoFoto++ }
        }
    }
    val abrir = { d: Documento -> aberto = d.id }
    val ir = { t: String -> aberto = null; tela = t }
    BackHandler(aberto != null || tela != "Início") { if (aberto != null) aberto = null else tela = "Início" }
    val rolagem = remember(tela, aberto) { ScrollState(0) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rolagem).padding(horizontal = 18.dp, vertical = 14.dp).padding(bottom = 90.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Topo()
            val d = docs.find { it.id == aberto }
            if (d != null) Detalhe(loja, ctx, d) { aberto = null }
            else when (tela) {
                "Início" -> {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        FotoGrande(foto, iniciais(dados.nome), trocarFoto)
                        T(dados.nome, 24, 800, pincel = Metal)
                        val h = LocalTime.now().hour
                        T(if (h < 12) "Bom dia" else if (h < 18) "Boa tarde" else "Boa noite")
                        T(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", Locale("pt", "BR"))), 12, cor = Texto2)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Importar" to "Documentos", "Carteira" to "Carteira", "Buscar" to "Buscar", "Enviar" to "Documentos").forEach { (n, destino) ->
                            Botao(n, Modifier.weight(1f), icone = n) { ir(destino) }
                        }
                    }
                    Sub("Resumo")
                    Numeros("${docs.size}" to "documentos", "${docs.count { it.favorito }}" to "favoritos",
                        "${CAMPOS.count { !dados.campos[it].isNullOrBlank() }}/8" to "meus dados")
                    Sub("Progresso")
                    Box(Modifier.fillMaxWidth(), Alignment.Center) { Anel(docs.map { it.cat }.distinct().size * 25) }
                    Sub("Alertas de 30 dias")
                    Lista(docs.filter { (it.dias() ?: 99) <= 30 }, abrir)
                    Sub("Categorias")
                    Numeros(*CATEGORIAS.mapIndexed { i, c -> "${docs.count { it.cat == i }}" to c }.toTypedArray())
                    Sub("Favoritos")
                    Lista(docs.filter { it.favorito }, abrir)
                    Sub("Próximos vencimentos")
                    Lista(docs.filter { (it.dias() ?: -1) >= 0 }.sortedBy { it.dias() }.take(4), abrir)
                    Sub("Últimos adicionados")
                    Lista(docs.takeLast(3).reversed(), abrir)
                    Sub("Essenciais")
                    listOf("RG", "CPF", "CNH", "Cartão do SUS").chunked(2).forEach { par ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            par.forEach { n ->
                                Cartao(Modifier.weight(1f)) {
                                    T(n, 13, 800)
                                    T(if (docs.any { it.nome.equals(n, true) }) "Guardado" else "Falta", 12, cor = Texto2)
                                }
                            }
                        }
                    }
                }
                "Carteira" -> {
                    Titulo("Carteira")
                    Cartao {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Retrato(foto, iniciais(dados.nome), 56.dp, 18)
                            Column(Modifier.padding(start = 12.dp)) {
                                T(dados.nome, 15, 800)
                                listOf("Sangue" to "Tipo sanguíneo", "SUS" to "Cartão do SUS", "Emergência" to "Contato de emergência").forEach { (r, c) ->
                                    T("$r: ${dados.campos[c]?.ifBlank { null } ?: "não informado"}", 12, cor = Texto2)
                                }
                            }
                        }
                    }
                    Numeros("${docs.size}" to "guardados", "${docs.count { it.situacao() == "Vencendo" }}" to "vencendo",
                        "${docs.count { it.situacao() == "Vencido" }}" to "vencidos")
                    Filtros(listOf("Todos") + CATEGORIAS, filtroCarteira,
                        { c -> if (c == "Todos") docs.size else docs.count { CATEGORIAS[it.cat] == c } }) { filtroCarteira = it }
                    Filtros(listOf("Por nome", "Por validade"), if (porNome) "Por nome" else "Por validade") { porNome = it == "Por nome" }
                    val l = docs.filter { filtroCarteira == "Todos" || CATEGORIAS[it.cat] == filtroCarteira }
                    val ordenada = if (porNome) l.sortedBy { it.nome.lowercase() } else l.sortedBy { lerData(it.validade) ?: LocalDate.MAX }
                    Column(Modifier.fillMaxWidth()) {
                        ordenada.forEachIndexed { i, doc ->
                            val inteiro = expandido == doc.id || i == ordenada.lastIndex
                            Box(Modifier.fillMaxWidth().height(if (inteiro) 212.dp else 76.dp)
                                .wrapContentHeight(Alignment.Top, unbounded = true)) {
                                Cartao(Modifier.fillMaxWidth().height(200.dp).background(Superficie, RoundedCornerShape(26.dp)),
                                    aoTocar = { if (inteiro && expandido == doc.id) abrir(doc) else expandido = doc.id }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Retrato(foto, iniciais(dados.nome), 36.dp, 12)
                                        T(doc.nome, 14, 800, m = Modifier.weight(1f).padding(horizontal = 8.dp))
                                        Selo(doc)
                                    }
                                    Box(Modifier.padding(vertical = 10.dp).size(36.dp, 26.dp).clip(RoundedCornerShape(8.dp)).background(PrataBotao))
                                    T("${CATEGORIAS[doc.cat]} · Validade: ${doc.validade.ifEmpty { "Sem validade" }}", 12, cor = Texto2)
                                    T("Nº ${doc.numero.ifEmpty { "não informado" }} · Emissão: ${doc.emissao.ifEmpty { "não informada" }}", 12, cor = Texto2)
                                    T("Arquivo: ${if (doc.pdf) "PDF" else "Imagem"} · Não verificado", 12, 800, Texto2)
                                }
                            }
                        }
                    }
                    Sub("Espaços para preencher")
                    SUGESTOES.filter { s -> docs.none { it.nome.equals(s.first, true) } }.forEach { s ->
                        Cartao(tracejado = true, aoTocar = { sugestao = s.first; ir("Documentos") }) {
                            Row { T(s.first, m = Modifier.weight(1f)); T("Adicionar", 12, cor = Texto2) }
                        }
                    }
                }
                "Buscar" -> {
                    Titulo("Buscar")
                    Campo(busca, "Nome ou categoria") { busca = it }
                    Filtros(FILTROS, filtro) { filtro = it }
                    Numeros(*CATEGORIAS.mapIndexed { i, c -> "${docs.count { it.cat == i }}" to c }.toTypedArray())
                    Sub("Resultados")
                    Lista(docs.filter {
                        (it.nome + " " + CATEGORIAS[it.cat]).contains(busca.trim(), true) && when (filtro) {
                            "Vencendo" -> it.situacao() == "Vencendo"
                            "Vencidos" -> it.situacao() == "Vencido"
                            "Favoritos" -> it.favorito
                            "PDF" -> it.pdf
                            "Imagens" -> !it.pdf
                            else -> true
                        }
                    }, abrir)
                }
                "Documentos" -> Documentos(loja, ctx, sugestao, { sugestao = "" }, abrir)
                "Perfil" -> Perfil(loja, ctx, foto, trocarFoto, sair)
            }
            Rodape()
            T("Seus dados ficam somente neste aparelho, criptografados. Desinstalar o app apaga tudo.", 11, cor = Texto2,
                m = Modifier.fillMaxWidth(), centro = true)
        }
        val forma = RoundedCornerShape(50)
        Row(Modifier.align(Alignment.BottomCenter).padding(12.dp).clip(forma).background(Superficie)
            .border(1.dp, Texto.copy(alpha = .16f), forma).padding(6.dp)) {
            listOf("Início", "Carteira", "Buscar", "Documentos", "Perfil").forEach { n ->
                val ativo = n == tela
                Column(Modifier.weight(1f).clip(forma).then(if (ativo) Modifier.background(PrataBotao) else Modifier)
                    .clickable { ir(n) }.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icone(n, if (ativo) Fundo else Texto2)
                    T(n, 9, if (ativo) 800 else 400, if (ativo) Fundo else Texto2)
                }
            }
        }
    }
}

@Composable
private fun Documentos(loja: Loja, ctx: MainActivity, sugestao: String, usada: () -> Unit, abrir: (Documento) -> Unit) {
    val docs = loja.dados.docs
    var escolhido by remember { mutableStateOf<Escolhido?>(null) }
    var nome by remember { mutableStateOf(sugestao) }
    var cat by remember { mutableIntStateOf(SUGESTOES.find { it.first == sugestao }?.second ?: 0) }
    var validade by remember { mutableStateOf("") }
    var numero by remember { mutableStateOf("") }
    var emissao by remember { mutableStateOf("") }
    Titulo("Documentos")
    Numeros("${docs.count { !it.pdf }}" to "imagens", "${docs.count { it.pdf }}" to "PDFs",
        String.format(Locale("pt", "BR"), "%.1f", docs.sumOf { it.bytes } / 1048576.0) to "MB")
    Sub("Importar PDF, JPG ou PNG")
    Cartao {
        Botao(escolhido?.nome ?: "Escolher arquivo", Modifier.fillMaxWidth()) {
            ctx.escolher(arrayOf("application/pdf", "image/jpeg", "image/png")) { uri ->
                val b = lerArquivo(ctx, uri)
                if (b == null) aviso(ctx, "Não foi possível ler o arquivo (máximo de 20 MB).")
                else {
                    val n = nomeDe(ctx, uri)
                    escolhido = Escolhido(b, n, String(b.copyOf(minOf(4, b.size))) == "%PDF")
                    if (nome.isBlank()) nome = n.substringBeforeLast('.')
                }
            }
        }
        Campo(nome, "Nome do documento") { nome = it }
        T("Sugestões", 11, 600, Texto2)
        Filtros(SUGESTOES.map { it.first }, nome) { s -> nome = s; cat = SUGESTOES.first { it.first == s }.second }
        T("Categoria", 11, 600, Texto2)
        Filtros(CATEGORIAS, CATEGORIAS[cat]) { cat = CATEGORIAS.indexOf(it) }
        Campo(validade, "Validade, opcional (DD/MM/AAAA)") { validade = it }
        Campo(numero, "Número, opcional") { numero = it }
        Campo(emissao, "Emissão, opcional (DD/MM/AAAA)") { emissao = it }
        Botao("Importar", Modifier.fillMaxWidth(), principal = true) {
            val e = escolhido
            if (e == null || nome.isBlank()) aviso(ctx, "Escolha o arquivo e informe o nome.")
            else if (listOf(validade, emissao).any { it.isNotBlank() && lerData(it) == null }) aviso(ctx, "Data inválida. Use DD/MM/AAAA.")
            else if (!e.pdf && reduzir(e.bytes, 100) == null) aviso(ctx, "Arquivo não é PDF nem imagem válida.")
            else {
                loja.importar(e.bytes, nome.trim(), cat, validade, numero.trim(), emissao, e.pdf)
                escolhido = null; nome = ""; validade = ""; numero = ""; emissao = ""; usada()
                aviso(ctx, "Documento guardado.")
            }
        }
    }
    Sub("Seus documentos")
    Lista(docs, abrir)
    Sub("Enviar")
    Cartao { T("Seleção de vários, Enviar PDF e Enviar imagem chegam na próxima etapa.", 12, cor = Texto2) }
}

@Composable
private fun Detalhe(loja: Loja, ctx: MainActivity, d: Documento, voltar: () -> Unit) {
    val imagens = remember(d.id) {
        runCatching {
            val b = loja.conteudo(d.id)
            (if (d.pdf) paginas(ctx, b) else listOfNotNull(reduzir(b, 2000))).map { it.asImageBitmap() }
        }.getOrDefault(emptyList())
    }
    Botao("Voltar", Modifier.width(120.dp), aoTocar = voltar)
    Titulo(d.nome)
    Cartao {
        if (imagens.isEmpty()) T("Não foi possível mostrar este arquivo.")
        imagens.forEach {
            Image(it, d.nome, Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.FillWidth)
        }
    }
    Cartao {
        T("Categoria: ${CATEGORIAS[d.cat]}\nValidade: ${d.validade.ifEmpty { "Sem validade" }}\nNúmero: ${d.numero.ifEmpty { "não informado" }}\nEmissão: ${d.emissao.ifEmpty { "não informada" }}")
        T("Não verificado", 12, 800, Texto2, Modifier.padding(vertical = 6.dp))
        Selo(d)
    }
    Botao(if (d.favorito) "Desfavoritar" else "Favoritar", Modifier.fillMaxWidth(), principal = true) { loja.favoritar(d.id) }
    Botao("Compartilhar (próxima etapa)", Modifier.fillMaxWidth()) { aviso(ctx, "Disponível na próxima etapa.") }
    Botao("Excluir", Modifier.fillMaxWidth()) {
        AlertDialog.Builder(ctx).setTitle("Excluir este documento?").setMessage("Não há como desfazer.")
            .setPositiveButton("Excluir") { _, _ -> voltar(); loja.excluir(d.id) }
            .setNegativeButton("Cancelar", null).show()
    }
}

@Composable
private fun Perfil(loja: Loja, ctx: MainActivity, foto: ImageBitmap?, trocarFoto: () -> Unit, sair: () -> Unit) {
    val d = loja.dados
    var nome by remember { mutableStateOf(d.nome) }
    val campos = remember { mutableStateMapOf<String, String>().apply { putAll(d.campos) } }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        FotoGrande(foto, iniciais(d.nome), trocarFoto)
        T(d.nome, 24, 800, pincel = Metal)
    }
    Sub("Meus dados")
    Cartao {
        Campo(nome, "Nome") { nome = it }
        CAMPOS.forEach { c -> Campo(campos[c] ?: "", c) { campos[c] = it } }
        Botao("Salvar dados", Modifier.fillMaxWidth(), principal = true) {
            loja.salvar(loja.dados.copy(nome = nome.trim().ifEmpty { d.nome }, campos = campos.toMap()), "Meus dados atualizados")
            aviso(ctx, "Dados salvos.")
        }
    }
    Sub("Bloqueio automático")
    Filtros(listOf("1 min", "5 min", "15 min"), "${d.minutos} min") { loja.salvar(loja.dados.copy(minutos = it.substringBefore(' ').toInt())) }
    Botao("Bloquear agora", Modifier.fillMaxWidth(), aoTocar = sair)
    Sub("Atividades")
    Cartao { T(d.atividades.takeLast(5).reversed().joinToString("\n"), 12, cor = Texto2) }
    Sub("Ficha de emergência")
    Cartao {
        T(d.nome, 15, 800)
        listOf("Tipo sanguíneo", "Alergias", "Contato de emergência", "Cartão do SUS").forEach {
            T("$it: ${d.campos[it]?.ifBlank { null } ?: "não informado"}", 12, cor = Texto2)
        }
    }
    Sub("Segurança")
    Cartao { T("Arquivos e dados criptografados neste aparelho. Senha guardada só como hash com sal. Capturas de tela bloqueadas. Ainda sem biometria e sem backup.", 12, cor = Texto2) }
    Sub("Sobre")
    Cartao { T("RPI, Registro Pessoal Individual. App privado, não é órgão público. Versão 0.1 de teste.", 12, cor = Texto2) }
}
