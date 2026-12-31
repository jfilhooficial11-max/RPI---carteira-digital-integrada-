package br.com.rpi.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

val CATEGORIAS = listOf("Identificação", "Veículos", "Saúde", "Outros")
val CAMPOS = listOf("Tipo sanguíneo", "Cartão do SUS", "Telefone", "E-mail", "CPF", "RG", "Contato de emergência", "Alergias")
val SUGESTOES = listOf(
    "RG" to 0, "CPF" to 0, "Passaporte" to 0, "Título de eleitor" to 0, "Certidão de nascimento" to 0,
    "CNH" to 1, "Documento do veículo" to 1, "Cartão do SUS" to 2, "Vacinação" to 2, "Tipo sanguíneo" to 2,
    "Histórico escolar" to 3, "Certidão de antecedentes criminais" to 3, "Comprovante de residência" to 3
)

private val BR: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
fun lerData(s: String): LocalDate? = runCatching { LocalDate.parse(s, BR) }.getOrNull()

data class Documento(
    val id: String, val nome: String, val cat: Int, val validade: String, val numero: String,
    val emissao: String, val pdf: Boolean, val bytes: Long, val favorito: Boolean,
    val info: Map<String, String> = emptyMap()
) {
    fun dias(): Long? = lerData(validade)?.let { ChronoUnit.DAYS.between(LocalDate.now(), it) }
    fun situacao(): String {
        val d = dias() ?: return "Guardado"
        return if (d < 0) "Vencido" else if (d <= 30) "Vencendo" else "Em dia"
    }
}

data class Dados(
    val nome: String = "", val sal: String = "", val hash: String = "",
    val campos: Map<String, String> = emptyMap(), val docs: List<Documento> = emptyList(),
    val minutos: Int = 5, val atividades: List<String> = emptyList()
)

/** Cifra AES-256-GCM com chave que fica no Android Keystore. */
object Cofre {
    private const val ALIAS = "rpi_chave"
    private fun chave(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build()
        )
        return g.generateKey()
    }

    fun cifrar(b: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, chave())
        return c.iv + c.doFinal(b)
    }

    fun abrir(b: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, chave(), GCMParameterSpec(128, b, 0, 12))
        return c.doFinal(b, 12, b.size - 12)
    }
}

class Loja(private val ctx: Context) {
    private val arquivo = AtomicFile(File(ctx.filesDir, "banco.bin"))
    var erro = false
        private set
    var dados by mutableStateOf(carregar())
        private set

    private fun carregar(): Dados {
        if (!arquivo.baseFile.exists()) return Dados()
        return try {
            val j = JSONObject(String(Cofre.abrir(arquivo.readFully())))
            val c = j.getJSONObject("campos")
            val a = j.getJSONArray("docs")
            val t = j.getJSONArray("atividades")
            Dados(
                j.getString("nome"), j.getString("sal"), j.getString("hash"),
                c.keys().asSequence().associateWith { c.getString(it) },
                (0 until a.length()).map { i ->
                    val d = a.getJSONObject(i)
                    Documento(
                        d.getString("id"), d.getString("nome"), d.getInt("cat"), d.getString("validade"),
                        d.getString("numero"), d.getString("emissao"), d.getBoolean("pdf"),
                        d.getLong("bytes"), d.getBoolean("favorito"),
                        d.optJSONObject("info")?.let { o -> o.keys().asSequence().associateWith { k -> o.getString(k) } } ?: emptyMap()
                    )
                },
                j.getInt("minutos"), (0 until t.length()).map { t.getString(it) }
            )
        } catch (e: Exception) {
            erro = true
            Dados()
        }
    }

    fun salvar(n: Dados, atividade: String? = null) {
        check(!erro) { "Banco ilegível" }
        val d = if (atividade == null) n else n.copy(atividades = (n.atividades + "${LocalDate.now().format(BR)}: $atividade").takeLast(30))
        val j = JSONObject()
            .put("nome", d.nome).put("sal", d.sal).put("hash", d.hash).put("minutos", d.minutos)
            .put("campos", JSONObject(d.campos))
            .put("atividades", JSONArray(d.atividades))
            .put("docs", JSONArray(d.docs.map {
                JSONObject().put("id", it.id).put("nome", it.nome).put("cat", it.cat)
                    .put("validade", it.validade).put("numero", it.numero).put("emissao", it.emissao)
                    .put("pdf", it.pdf).put("bytes", it.bytes).put("favorito", it.favorito).put("info", JSONObject(it.info))
            }))
        val saida = arquivo.startWrite()
        try {
            saida.write(Cofre.cifrar(j.toString().toByteArray()))
            arquivo.finishWrite(saida)
        } catch (e: Exception) {
            arquivo.failWrite(saida)
            throw e
        }
        dados = d
    }

    private fun hash(senha: String, sal: ByteArray): String {
        val spec = PBEKeySpec(senha.toCharArray(), sal, 120_000, 256)
        val h = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Base64.encodeToString(h, Base64.NO_WRAP)
    }

    fun cadastrar(nome: String, senha: String) {
        val sal = ByteArray(16).also { SecureRandom().nextBytes(it) }
        salvar(Dados(nome = nome, sal = Base64.encodeToString(sal, Base64.NO_WRAP), hash = hash(senha, sal)), "Cadastro criado")
    }

    fun confere(senha: String) = MessageDigest.isEqual(
        hash(senha, Base64.decode(dados.sal, Base64.NO_WRAP)).toByteArray(), dados.hash.toByteArray()
    )

    private fun caminho(id: String) = File(ctx.filesDir, "$id.bin")
    fun conteudo(id: String): ByteArray = Cofre.abrir(caminho(id).readBytes())
    fun gravar(id: String, b: ByteArray) = caminho(id).writeBytes(Cofre.cifrar(b))
    fun temFoto() = caminho("foto").exists()

    fun importar(b: ByteArray, nome: String, cat: Int, validade: String, numero: String, emissao: String, pdf: Boolean, info: Map<String, String>) {
        val id = UUID.randomUUID().toString()
        gravar(id, b)
        val d = Documento(id, nome, cat, validade, numero, emissao, pdf, b.size.toLong(), false, info)
        salvar(dados.copy(docs = dados.docs + d), "Importado: $nome")
    }

    /** Salva um documento lido pela IA e preenche só os campos ainda vazios em Meus dados. */
    fun organizar(b: ByteArray, nomeArquivo: String, pdf: Boolean, l: Leitura) {
        importar(b, l.tipo ?: nomeArquivo, l.cat, l.validade, l.numero, l.emissao, pdf, l.info)
        val novos = l.campos.filter { dados.campos[it.key].isNullOrBlank() }
        if (novos.isNotEmpty()) salvar(dados.copy(campos = dados.campos + novos), "Preenchido: " + novos.keys.joinToString())
    }

    /** Lê de novo um documento já guardado, sem apagar o que foi preenchido antes. */
    fun atualizarLeitura(d: Documento, l: Leitura) = corrigir(
        d.copy(validade = d.validade.ifEmpty { l.validade }, numero = d.numero.ifEmpty { l.numero },
            emissao = d.emissao.ifEmpty { l.emissao }, info = d.info + l.info)
    )

    fun corrigir(d: Documento) =
        salvar(dados.copy(docs = dados.docs.map { if (it.id == d.id) d else it }), "Corrigido: ${d.nome}")

    fun excluir(id: String) {
        salvar(dados.copy(docs = dados.docs.filter { it.id != id }), "Documento excluído")
        caminho(id).delete()
    }

    fun favoritar(id: String) =
        salvar(dados.copy(docs = dados.docs.map { if (it.id == id) it.copy(favorito = !it.favorito) else it }))
}
