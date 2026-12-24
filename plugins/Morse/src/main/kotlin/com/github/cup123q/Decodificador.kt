package com.github.cup123q

import java.util.regex.Pattern

/** Decifra código Morse. Não depende do Discord. */
object Decodificador {
    private val TABELA = HashMap<String, String>()

    init {
        val pares = (
            ".- A -... B -.-. C -.. D . E ..-. F --. G .... H .. I .--- J -.- K .-.. L -- M " +
                "-. N --- O .--. P --.- Q .-. R ... S - T ..- U ...- V .-- W -..- X -.-- Y --.. Z " +
                "----- 0 .---- 1 ..--- 2 ...-- 3 ....- 4 ..... 5 -.... 6 --... 7 ---.. 8 ----. 9 " +
                ".-.-.- . --..-- , ..--.. ? -.-.-- ! -..-. / -.--. ( -.--.- ) .-... & ---... : " +
                "-.-.-. ; -...- = .-.-. + -....- - ..--.- _ .-..-. \" .----. ' .--.-. @ " +
                "..-.. É ---. Ó -.-.. Ç .--.- À ...---... SOS"
            )
        val partes = Pattern.compile(" ").split(pares)
        var i = 0
        while (i < partes.size) {
            TABELA[partes[i]] = partes[i + 1]
            i += 2
        }
    }

    // A mensagem inteira precisa ser feita só de sinais de Morse
    private val SO_MORSE = Pattern.compile("[.\\-_/|\\s]+")
    private val ENTRE_PALAVRAS = Pattern.compile("\\s*[/|\\n]\\s*|\\s{3,}")
    private val ENTRE_LETRAS = Pattern.compile("\\s+")

    /** Devolve a tradução, ou null se o texto não for Morse. */
    fun decifrar(texto: String): String? {
        // Não revela spoiler
        if (texto.contains("||")) return null

        // Teclados trocam alguns sinais por outros parecidos
        val limpo = texto
            .replace("…", "...")
            .replace("—", "--")
            .replace('–', '-')
            .replace('−', '-')
            .replace('•', '.')
            .replace('·', '.')

        if (!SO_MORSE.matcher(limpo).matches()) return null
        // Só pontos ou só traços: exige dois grupos, um deles com 2+ sinais.
        // Assim ".... .." (HI) passa, mas "...", "---" e ". . ." não.
        val misturado = limpo.contains(".") && (limpo.contains("-") || limpo.contains("_"))
        if (!misturado) {
            val grupos = ENTRE_LETRAS.split(limpo.trim())
            if (grupos.size < 2 || grupos.none { it.length >= 2 }) return null
        }

        val saida = StringBuilder()
        var letras = 0
        var certos = 0
        var errados = 0
        for (palavra in ENTRE_PALAVRAS.split(limpo.replace('_', '-'))) {
            var comecou = false
            for (sinal in ENTRE_LETRAS.split(palavra)) {
                if (sinal.length == 0) continue
                val conhecida = TABELA[sinal]
                if (conhecida == null) errados++ else certos++
                val letra = conhecida ?: "?"
                if (!comecou && saida.length > 0) saida.append(' ')
                comecou = true
                saida.append(letra)
                letras += letra.length
            }
        }
        // Aceita um erro de digitação, desde que a maior parte seja válida
        return if (letras >= 2 && certos >= errados * 3) saida.toString() else null
    }
}
