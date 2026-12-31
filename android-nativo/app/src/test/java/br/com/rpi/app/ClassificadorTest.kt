package br.com.rpi.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ClassificadorTest {
    @Test fun cnh() {
        val r = Classificador.ler("CARTEIRA NACIONAL DE HABILITAÇÃO\nREGISTRO 01234567890\nCPF 111.222.333-44\nEMISSÃO 10/05/2022\nVALIDADE\n01/01/1990 09/05/2032")
        assertEquals("CNH", r.tipo); assertEquals(1, r.cat); assertEquals("09/05/2032", r.validade)
        assertEquals("10/05/2022", r.emissao); assertEquals("01234567890", r.numero)
    }
    @Test fun rg() {
        val r = Classificador.ler("REPÚBLICA\nCARTEIRA DE IDENTIDADE\nREGISTRO GERAL 12.345.678-9\nCPF 111.222.333-44")
        assertEquals("RG", r.tipo); assertEquals("12.345.678-9", r.campos["RG"]); assertEquals("", r.validade)
    }
    @Test fun vacinaAntesDoSus() {
        assertEquals("Vacinação", Classificador.ler("Carteira de Vacinação - Cartão SUS").tipo)
    }
    @Test fun contaDeLuz() {
        val r = Classificador.ler("Energia elétrica\nCEP 01000-000\nVencimento 10/01/2027")
        assertEquals("Comprovante de residência", r.tipo); assertEquals("", r.validade)
    }
    @Test fun desconhecido() {
        val r = Classificador.ler("lista de compras")
        assertEquals(null, r.tipo); assertEquals(3, r.cat)
    }
}

class ExtratorTest {
    @Test fun dadosDeIdentidade() {
        val i = Extrator.ler("CARTEIRA DE IDENTIDADE\nNOME\nMaria da Silva\nDATA DE NASCIMENTO\n02/03/1990\nCPF 111.222.333-44", "RG")
        assertEquals("Maria da Silva", i["Nome no documento"])
        assertEquals("02/03/1990", i["Nascimento"])
        assertEquals("111.222.333-44", i["CPF"])
    }
    @Test fun contaComValor() {
        val i = Extrator.ler("Energia\nCEP: 01000-000\nTOTAL A PAGAR R$ 123,45\nVENCIMENTO 10/01/2027", "Comprovante de residência")
        assertEquals("R$ 123,45", i["Valor"])
        assertEquals("01000-000", i["CEP"])
        assertEquals("10/01/2027", i["Vencimento da conta"])
    }
}
