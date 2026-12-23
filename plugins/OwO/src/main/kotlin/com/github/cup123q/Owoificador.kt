package com.github.cup123q

import java.util.Random
import java.util.regex.Pattern

/** Transformação do texto. Não depende do Discord. */
object Owoificador {
    private val FINAIS = arrayOf("uwu", "owo", "^w^", ">w<", "nya~", ":3")

    // Trechos que não podem mudar: código, links, menções, emojis, @nome e #canal
    private val PROTEGIDO = Pattern.compile(
        "```[\\s\\S]*?```|`[^`]*`|https?://\\S+|<[^<>\\s]+>|:\\w+:|[@#][^\\s]+",
    )

    fun transformar(texto: String, chanceFinal: Int, chanceHifen: Int, sorte: Random): String {
        val saida = StringBuilder()
        // Posições de "saida" onde dá para pôr um hífen (entre duas letras)
        val vagas = ArrayList<Int>()
        val achados = PROTEGIDO.matcher(texto)
        var inicio = 0

        while (achados.find()) {
            trocar(texto.substring(inicio, achados.start()), saida, vagas)
            saida.append(achados.group())
            inicio = achados.end()
        }
        trocar(texto.substring(inicio), saida, vagas)

        if (vagas.size > 0 && sorte.nextInt(100) < chanceHifen) {
            saida.insert(vagas[sorte.nextInt(vagas.size)], '-')
        }
        if (sorte.nextInt(100) < chanceFinal) {
            // Depois de um bloco de código, o final vai em outra linha
            saida.append(if (saida.endsWith("```")) "\n" else " ")
            saida.append(FINAIS[sorte.nextInt(FINAIS.size)])
        }
        return saida.toString()
    }

    private fun trocar(trecho: String, saida: StringBuilder, vagas: ArrayList<Int>) {
        for (i in 0 until trecho.length) {
            val letra = trecho[i]
            if (i > 0 && Character.isLetter(letra) && Character.isLetter(trecho[i - 1])) {
                vagas.add(saida.length)
            }
            saida.append(
                when (letra) {
                    'r', 'l' -> 'w'
                    'R', 'L' -> 'W'
                    else -> letra
                },
            )
        }
    }
}
