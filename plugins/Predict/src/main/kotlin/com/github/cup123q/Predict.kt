package com.github.cup123q

import android.content.Context
import com.aliucord.Http
import com.aliucord.Utils
import com.aliucord.annotations.AliucordPlugin
import com.aliucord.api.CommandsAPI
import com.aliucord.entities.Plugin
import com.aliucord.patcher.*
import com.discord.api.commands.ApplicationCommandType
import com.discord.stores.StoreStream
import org.json.JSONArray
import org.json.JSONObject
import com.discord.api.message.Message as ApiMessage
import com.discord.models.message.Message as ModelMessage

private const val VALIDADE = 5L * 60 * 1000

private class Alvo(val canal: Long, val usuario: Long, val expira: Long)

@AliucordPlugin(requiresRestart = false)
@Suppress("unused")
class Predict : Plugin() {
    @Volatile
    private var alvo: Alvo? = null

    override fun start(context: Context) {
        // Chamado quando chega uma mensagem nova
        patcher.after<StoreStream>(
            "handleMessageCreate",
            ApiMessage::class.java,
        ) { param ->
            val atual = alvo ?: return@after
            if (System.currentTimeMillis() > atual.expira) {
                alvo = null
                return@after
            }

            val msg = ModelMessage(param.args[0] as ApiMessage)
            if (msg.channelId != atual.canal || msg.author.id != atual.usuario) return@after
            val texto = msg.content ?: return@after
            // Figurinha ou imagem sem texto: continua esperando
            if (texto.length == 0) return@after

            // Vale uma vez só
            alvo = null
            Utils.threadPool.execute { enviar(atual.canal, texto) }
        }

        registrarComando()
    }

    // /predict alvo:@pessoa  |  /predict (sem alvo) cancela
    private fun registrarComando() {
        commands.registerCommand(
            "predict",
            "Copia a próxima mensagem da pessoa. Sem alvo, cancela",
            listOf(
                Utils.createCommandOption(
                    ApplicationCommandType.USER,
                    "alvo",
                    "Quem você vai \"prever\"",
                ),
            ),
        ) { ctx ->
            val pessoa = ctx.getUser("alvo")
            val resposta = if (pessoa == null) {
                alvo = null
                "Predict cancelado."
            } else if (pessoa.id == StoreStream.getUsers().me.id) {
                "Escolha outra pessoa."
            } else {
                alvo = Alvo(ctx.channelId, pessoa.id, System.currentTimeMillis() + VALIDADE)
                "Esperando a próxima mensagem de ${pessoa.username} (5 minutos)."
            }
            // Só você vê esta resposta
            CommandsAPI.CommandResult(resposta, null, false)
        }
    }

    private fun enviar(canal: Long, texto: String) {
        try {
            val corpo = JSONObject()
                .put("content", texto)
                // A cópia nunca marca ninguém
                .put("allowed_mentions", JSONObject().put("parse", JSONArray()))

            val resposta = Http.Request.newDiscordRNRequest("/channels/$canal/messages", "POST")
                .setHeader("Content-Type", "application/json")
                .executeWithBody(corpo.toString())

            if (!resposta.ok()) Utils.showToast("Predict falhou (erro ${resposta.statusCode})")
        } catch (e: Throwable) {
            logger.error("Falha no predict", e)
            Utils.showToast("Predict falhou")
        }
    }

    override fun stop(context: Context) {
        alvo = null
        patcher.unpatchAll()
        commands.unregisterAll()
    }
}
