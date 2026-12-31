package br.com.rpi.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private lateinit var loja: Loja
    private var logado by mutableStateOf(false)
    private var ultimoToque = 0L
    private var escolhendo = false
    private var aoEscolher: ((List<Uri>) -> Unit)? = null
    var organizando by mutableStateOf("")
        private set

    private val seletor = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        escolhendo = false
        val varios = r.data?.clipData
        val uris = if (varios != null) (0 until varios.itemCount).map { varios.getItemAt(it).uri } else listOfNotNull(r.data?.data)
        if (logado && uris.isNotEmpty()) aoEscolher?.invoke(uris)
        aoEscolher = null
    }

    fun escolher(tipos: Array<String>, varios: Boolean = false, depois: (List<Uri>) -> Unit) {
        aoEscolher = depois
        escolhendo = true
        seletor.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, tipos).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, varios))
    }

    /** Importa um ou vários arquivos; a IA dá nome, categoria, datas e número. */
    fun importarSozinho(loja: Loja) = escolher(arrayOf("application/pdf", "image/jpeg", "image/png"), varios = true) { uris ->
        if (organizando.isNotEmpty()) return@escolher
        organizando = "Preparando…"
        lifecycleScope.launch {
            val resumo = mutableListOf<String>()
            try {
                uris.forEachIndexed { i, uri ->
                    organizando = "A IA está organizando ${i + 1} de ${uris.size}…"
                    val item = withContext(Dispatchers.IO) {
                        val b = lerArquivo(this@MainActivity, uri) ?: return@withContext null
                        val pdf = String(b.copyOf(minOf(4, b.size))) == "%PDF"
                        if (!pdf && reduzir(b, 100) == null) return@withContext null
                        val nome = nomeDe(this@MainActivity, uri).substringBeforeLast('.')
                        Triple(b, nome, pdf) to analisar(this@MainActivity, b, pdf)
                    }
                    if (item == null) resumo += "Um arquivo não pôde ser lido (máximo de 20 MB)."
                    else {
                        val (arq, l) = item
                        loja.organizar(arq.first, arq.second, arq.third, l)
                        resumo += if (l.tipo == null) "${arq.second}: não reconheci, guardei em Outros." else "${l.tipo}: guardado em ${CATEGORIAS[l.cat]}."
                    }
                }
            } catch (e: Exception) {
                resumo += "Não foi possível guardar um arquivo."
            } finally {
                organizando = ""
            }
            Toast.makeText(this@MainActivity, resumo.joinToString("\n") + "\nConfira os dados.", Toast.LENGTH_LONG).show()
        }
    }

    fun lerDeNovo(loja: Loja, d: Documento) {
        if (organizando.isNotEmpty()) return
        organizando = "A IA está lendo ${d.nome}…"
        lifecycleScope.launch {
            try {
                val l = withContext(Dispatchers.IO) { analisar(this@MainActivity, loja.conteudo(d.id), d.pdf) }
                loja.dados.docs.find { it.id == d.id }?.let { loja.atualizarLeitura(it, l) }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Não foi possível ler este arquivo.", Toast.LENGTH_LONG).show()
            } finally {
                organizando = ""
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        loja = Loja(applicationContext)
        ultimoToque = SystemClock.elapsedRealtime()
        setContent {
            LaunchedEffect(logado) {
                while (logado) {
                    delay(5000)
                    if (expirou()) logado = false
                }
            }
            Box(Modifier.fillMaxSize()) {
                FundoBandeira()
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    if (logado) App(loja, this@MainActivity) { logado = false }
                    else Acesso(loja) { ultimoToque = SystemClock.elapsedRealtime(); logado = true }
                }
            }
        }
    }

    private fun expirou() = SystemClock.elapsedRealtime() - ultimoToque > loja.dados.minutos * 60_000L

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (logado && expirou()) logado = false
        ultimoToque = SystemClock.elapsedRealtime()
        return super.dispatchTouchEvent(ev)
    }

    override fun onStop() {
        super.onStop()
        if (!escolhendo) logado = false
    }

    override fun onStart() {
        super.onStart()
        if (logado && expirou()) logado = false
    }
}

@Composable
fun Acesso(loja: Loja, entrou: () -> Unit) {
    var nome by remember { mutableStateOf("") }
    var senha by remember { mutableStateOf("") }
    var aviso by remember { mutableStateOf("") }
    val novo = loja.dados.hash.isEmpty()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Topo()
        Spacer(Modifier.height(18.dp))
        if (loja.erro) Cartao { T("Não foi possível abrir o banco criptografado. Nada foi apagado.") }
        else Cartao {
            if (novo) Campo(nome, "Nome") { nome = it } else T(loja.dados.nome, 18, 800)
            Campo(senha, "Senha", senha = true) { senha = it }
            Spacer(Modifier.height(8.dp))
            Botao("Entrar ou cadastrar", Modifier.fillMaxWidth(), principal = true) {
                if (novo) {
                    if (nome.isBlank() || senha.length < 6) aviso = "Informe o nome e uma senha de 6 ou mais caracteres."
                    else { loja.cadastrar(nome.trim(), senha); entrou() }
                } else if (loja.confere(senha)) entrou() else { aviso = "Senha incorreta."; senha = "" }
            }
            if (aviso.isNotEmpty()) T(aviso, 12, 600)
            if (novo) T("Guarde a senha: não há como recuperá-la.", 12, cor = Texto2)
        }
        Sub("Proteção")
        Cartao { T("Bloqueio: ao sair do app e por inatividade\nCriptografia: AES-256, chave no Android Keystore\nBiometria: ainda não disponível\nConsultas oficiais: nenhuma", 12, cor = Texto2) }
        Rodape()
    }
}
