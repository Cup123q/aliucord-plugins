package com.github.cup123q

import android.content.Context
import com.aliucord.Utils
import com.aliucord.annotations.AliucordPlugin
import com.aliucord.api.CommandsAPI
import com.aliucord.entities.Plugin
import com.aliucord.patcher.*
import com.discord.api.commands.ApplicationCommandType
import com.discord.widgets.chat.MessageContent
import com.discord.widgets.chat.MessageManager
import com.discord.widgets.chat.input.ChatInputViewModel
import java.util.Random

@AliucordPlugin(requiresRestart = false)
@Suppress("unused")
class OwO : Plugin() {
    private val sorte = Random()

    override fun start(context: Context) {
        // Altera o texto logo antes de a mensagem ser enviada
        patcher.before<ChatInputViewModel>(
            "sendMessage",
            Context::class.java,
            MessageManager::class.java,
            MessageContent::class.java,
            List::class.java,
            Boolean::class.javaPrimitiveType!!,
            Function1::class.java,
        ) { param ->
            if (!settings.getBool("ligado", true)) return@before

            val conteudo = param.args[2] as MessageContent
            val texto = conteudo.textContent
            if (texto.length == 0) return@before

            val novo = Owoificador.transformar(
                texto,
                settings.getInt("final", 30),
                settings.getInt("hifen", 20),
                sorte,
            )
            // Não estoura o limite de 2000 caracteres
            if (novo.length > 2000) return@before

            param.args[2] = MessageContent(novo, conteudo.mentionedUsers)
        }

        registrarComando()
    }

    // /owo ligado:False  |  /owo final:50 hifen:10
    private fun registrarComando() {
        commands.registerCommand(
            "owo",
            "Liga, desliga e ajusta o OwO",
            listOf(
                Utils.createCommandOption(
                    ApplicationCommandType.BOOLEAN,
                    "ligado",
                    "Ligar ou desligar",
                ),
                Utils.createCommandOption(
                    ApplicationCommandType.INTEGER,
                    "final",
                    "Chance do uwu/:3 no final (0 a 100)",
                ),
                Utils.createCommandOption(
                    ApplicationCommandType.INTEGER,
                    "hifen",
                    "Chance do hífen (0 a 100)",
                ),
            ),
        ) { ctx ->
            val ligado = ctx.getBoolOrDefault("ligado", settings.getBool("ligado", true))
            val final = ctx.getIntOrDefault("final", settings.getInt("final", 30))
            val hifen = ctx.getIntOrDefault("hifen", settings.getInt("hifen", 20))
            settings.setBool("ligado", ligado)
            settings.setInt("final", final)
            settings.setInt("hifen", hifen)

            val estado = if (ligado) "ligado" else "desligado"
            CommandsAPI.CommandResult("OwO $estado. Final: $final%, hífen: $hifen%", null, false)
        }
    }

    override fun stop(context: Context) {
        patcher.unpatchAll()
        commands.unregisterAll()
    }
}
