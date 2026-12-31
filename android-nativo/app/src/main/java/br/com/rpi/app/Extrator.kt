package br.com.rpi.app

import java.text.Normalizer

/** Tira do texto lido as informações que aparecem na aba Documentos. Só o que tem rótulo ou formato claro. */
object Extrator {
    private fun limpar(s: String) =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").uppercase()

    private const val DATA = "\\b\\d{2}/\\d{2}/\\d{4}\\b"
    private val rotulos = Regex("NOME|FILIACAO|DATA|NASC|CPF|REGISTRO|DOC|VALIDADE|EMISSAO|NATURAL|ASSINATURA|CATEGORIA|ORGAO")

    fun ler(texto: String, tipo: String?): Map<String, String> {
        val linhas = texto.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val limpas = linhas.map { limpar(it) }
        val t = limpas.joinToString("\n")
        val info = linkedMapOf<String, String>()

        /** Valor na mesma linha do rótulo (depois de ":") ou na linha de baixo. */
        fun valor(rotulo: String, aceita: (String) -> Boolean): String? {
            val r = Regex(rotulo)
            for (i in limpas.indices) {
                if (!r.containsMatchIn(limpas[i])) continue
                val mesma = linhas[i].substringAfter(':', "").trim()
                if (mesma.isNotEmpty() && aceita(mesma)) return mesma
                val baixo = linhas.getOrNull(i + 1) ?: continue
                if (aceita(baixo)) return baixo
            }
            return null
        }
        val pessoa = { s: String -> s.length in 6..70 && s.contains(' ') && s.none { it.isDigit() } && !rotulos.containsMatchIn(limpar(s)) }

        valor("^(\\d\\s*)?(E\\s*)?(NOME( E SOBRENOME| CIVIL| COMPLETO)?|TITULAR)\\b", pessoa)?.let { info["Nome no documento"] = it }
        valor("NASCIMENTO|DATA NASC") { Regex(DATA).containsMatchIn(it) }?.let { v ->
            info["Nascimento"] = Regex(DATA).find(v)!!.value
        }
        Regex("\\b\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}\\b").find(t)?.let { info["CPF"] = it.value }
        if (tipo != "Comprovante de residência") {
            valor("FILIACAO", pessoa)?.let { info["Filiação"] = it }
            valor("NATURALIDADE") { it.length in 3..50 && it.none { c -> c.isDigit() } }?.let { info["Naturalidade"] = it }
        }
        if (tipo == "CNH") {
            valor("CAT\\.? ?HAB|CATEGORIA") { Regex("^(A|B|C|D|E|AB|AC|AD|AE)$").matches(it) }?.let { info["Categoria da CNH"] = it }
        }
        Regex("\\bCEP\\b\\D{0,4}(\\d{5}-?\\d{3})").find(t)?.let { info["CEP"] = it.groupValues[1] }
        if (tipo == "Comprovante de residência") {
            Regex("(TOTAL A PAGAR|VALOR A PAGAR|VALOR TOTAL)\\D{0,20}?(\\d{1,3}(\\.\\d{3})*,\\d{2})").find(t)
                ?.let { info["Valor"] = "R$ " + it.groupValues[2] }
            Regex("VENCIMENTO\\D{0,20}?($DATA)").find(t)?.let { info["Vencimento da conta"] = it.groupValues[1] }
        }
        return info
    }
}
