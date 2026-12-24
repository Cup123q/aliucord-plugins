version = "1.0.1"
description = "Mostra a tradução embaixo de mensagens em código Morse."

aliucord {
    changelog.set(
        """
        # 1.0.1
        * Traduz mensagens só com pontos ou traços e tolera símbolos errados
        # 1.0.0
        * Primeira versão
        """.trimIndent(),
    )
    deploy.set(true)
}
