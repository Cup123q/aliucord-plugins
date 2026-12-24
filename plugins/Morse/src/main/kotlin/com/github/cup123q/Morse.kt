package com.github.cup123q

import android.content.Context
import com.aliucord.annotations.AliucordPlugin
import com.aliucord.entities.Plugin
import com.aliucord.patcher.*
import com.discord.utilities.view.text.SimpleDraweeSpanTextView
import com.discord.widgets.chat.list.adapter.WidgetChatListAdapterItemMessage
import com.discord.widgets.chat.list.entries.MessageEntry

@AliucordPlugin(requiresRestart = false)
@Suppress("unused")
class Morse : Plugin() {
    override fun start(context: Context) {
        // Chamado toda vez que o texto de uma mensagem é desenhado na tela
        patcher.after<WidgetChatListAdapterItemMessage>(
            "processMessageText",
            SimpleDraweeSpanTextView::class.java,
            MessageEntry::class.java,
        ) { param ->
            val campo = param.args[0] as SimpleDraweeSpanTextView
            val mensagem = (param.args[1] as MessageEntry).message
            val texto = mensagem.content ?: return@after
            val traducao = Decodificador.decifrar(texto) ?: return@after

            // Só muda o que você vê; a mensagem continua igual
            campo.append("\n↳ $traducao")
        }
    }

    override fun stop(context: Context) {
        patcher.unpatchAll()
    }
}
