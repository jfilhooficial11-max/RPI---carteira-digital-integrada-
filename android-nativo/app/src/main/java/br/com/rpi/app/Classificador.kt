package br.com.rpi.app

import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/** Resultado da leitura: campos vazios quando não há certeza. */
data class Leitura(
    val tipo: String?, val cat: Int, val validade: String, val numero: String,
    val emissao: String, val campos: Map<String, String>,
    val info: Map<String, String> = emptyMap()
)

object Classificador {
    private val formato = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
    private val data = Regex("\\b\\d{2}/\\d{2}/\\d{4}\\b")
    private val cpf = Regex("\\b\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}\\b")

    // A ordem importa: os tipos mais específicos vêm antes.
    private val regras = listOf(
        Triple("CNH", 1, "CARTEIRA NACIONAL DE HABILITACAO|DRIVER LICENSE|PERMISSAO PARA DIRIGIR"),
        Triple("Documento do veículo", 1, "LICENCIAMENTO DE VEICULO|REGISTRO E LICENCIAMENTO|\\bCRLV|\\bRENAVAM"),
        Triple("Passaporte", 0, "PASSAPORTE|\\bPASSPORT\\b"),
        Triple("Título de eleitor", 0, "TITULO ELEITORAL|TITULO DE ELEITOR"),
        Triple("Certidão de nascimento", 0, "CERTIDAO DE NASCIMENTO"),
        Triple("Certidão de antecedentes criminais", 3, "ANTECEDENTES"),
        Triple("Vacinação", 2, "VACINACAO|\\bVACINAS?\\b"),
        Triple("Tipo sanguíneo", 2, "TIPAGEM SANGUINEA"),
        Triple("Cartão do SUS", 2, "CARTAO NACIONAL DE SAUDE|CARTAO SUS|CARTAO DO SUS"),
        Triple("Histórico escolar", 3, "HISTORICO ESCOLAR"),
        Triple("RG", 0, "CARTEIRA DE IDENTIDADE|CEDULA DE IDENTIDADE|REGISTRO GERAL"),
        Triple("CPF", 0, "CADASTRO DE PESSOAS FISICAS|COMPROVANTE DE INSCRICAO NO CPF"),
        Triple("Comprovante de residência", 3, "(?s)(?=.*\\bCEP\\b)(?=.*(ENERGIA|SANEAMENTO|\\bAGUA\\b|INTERNET|TELEFONE|FATURA))")
    )

    private fun limpar(s: String) =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").uppercase()

    private fun dia(s: String): LocalDate? = runCatching { LocalDate.parse(s, formato) }.getOrNull()

    private fun depois(t: String, rotulo: String): String {
        val r = Regex(rotulo).find(t) ?: return ""
        val trecho = t.substring(r.range.last + 1).take(60)
        return data.findAll(trecho).map { it.value }.firstOrNull { dia(it) != null } ?: ""
    }

    fun ler(texto: String): Leitura {
        val t = limpar(texto)
        val regra = regras.firstOrNull { Regex(it.third).containsMatchIn(t) }
        val tipo = regra?.first
        val emissao = depois(t, "EMISSAO|EXPEDICAO")

        var validade = ""
        if (Regex("VALIDADE|VALIDO ATE|VALIDA ATE|VALID UNTIL").containsMatchIn(t)) {
            validade = if (tipo == "CNH" || tipo == "Passaporte") {
                // Em CNH e passaporte as colunas se misturam: a validade é a data mais distante.
                val maior = data.findAll(t).mapNotNull { dia(it.value) }.maxOrNull()
                if (maior != null && maior.year >= 2015) maior.format(formato) else ""
            } else depois(t, "VALIDADE|VALIDO ATE|VALIDA ATE|VALID UNTIL")
        }
        if (validade == emissao) validade = ""

        fun acha(r: String) = Regex(r).find(t)?.value ?: ""
        val numero = when (tipo) {
            "CPF" -> cpf.find(t)?.value ?: ""
            "RG" -> acha("\\b\\d{1,2}\\.\\d{3}\\.\\d{3}-[0-9X]\\b")
            "CNH" -> Regex("REGISTRO\\D{0,40}?(\\d{11})\\b").find(t)?.groupValues?.get(1) ?: ""
            "Cartão do SUS" -> acha("\\b\\d{3} ?\\d{4} ?\\d{4} ?\\d{4}\\b")
            "Passaporte" -> acha("\\b[A-Z]{2}\\d{6}\\b")
            "Título de eleitor" -> acha("\\b\\d{4} ?\\d{4} ?\\d{4}\\b")
            else -> ""
        }

        val campos = mutableMapOf<String, String>()
        if (tipo == "CPF" || tipo == "RG" || tipo == "CNH") cpf.find(t)?.let { campos["CPF"] = it.value }
        if (tipo == "RG" && numero.isNotEmpty()) campos["RG"] = numero
        if (tipo == "Cartão do SUS" && numero.isNotEmpty()) campos["Cartão do SUS"] = numero

        return Leitura(tipo, regra?.second ?: 3, validade, numero, emissao, campos, Extrator.ler(texto, tipo))
    }
}
