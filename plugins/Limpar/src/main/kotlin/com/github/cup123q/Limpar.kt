package com.github.cup123q

import android.content.Context
import com.aliucord.Http
import com.aliucord.Utils
import com.aliucord.annotations.AliucordPlugin
import com.aliucord.api.CommandsAPI
import com.aliucord.entities.Plugin
import com.discord.api.commands.ApplicationCommandType
import com.discord.stores.StoreStream
import org.json.JSONArray

private const val MAXIMO = 100
private const val MAXIMO_PAGINAS = 20 // procura em até 2000 mensagens
private const val PAUSA = 1500L

@AliucordPlugin(requiresRestart = false)
@Suppress("unused")
class Limpar : Plugin() {
    @Volatile
    private var rodando: Thread? = null

    override fun start(context: Context) {
        commands.registerCommand(
            "limpar",
            "Apaga suas últimas mensagens neste canal. Sem quantidade, para",
            listOf(
                Utils.createCommandOption(
                    ApplicationCommandType.INTEGER,
                    "quantidade",
                    "Quantas mensagens suas apagar (1 a 100)",
                ),
            ),
        ) { ctx ->
            val quantidade = ctx.getIntOrDefault("quantidade", 0)
            val atual = rodando
            val resposta = if (quantidade == 0) {
                atual?.interrupt()
                if (atual == null) "Nada para parar. Use /limpar quantidade:10" else "Parando..."
            } else if (quantidade < 1 || quantidade > MAXIMO) {
                "Escolha um número de 1 a $MAXIMO."
            } else if (atual != null) {
                "Já estou apagando. Use /limpar sem quantidade para parar."
            } else {
                iniciar(ctx.channelId, quantidade)
                "Apagando até $quantidade mensagens suas. Use /limpar sem quantidade para parar."
            }
            CommandsAPI.CommandResult(resposta, null, false)
        }
    }

    private fun iniciar(canal: Long, quantidade: Int) {
        val eu = StoreStream.getUsers().me.id.toString()
        val tarefa = Thread {
            var apagadas = 0
            try {
                var antes: String? = null
                var pagina = 0
                while (apagadas < quantidade && pagina < MAXIMO_PAGINAS) {
                    pagina++
                    val filtro = if (antes == null) "" else "&before=$antes"
                    val resposta = pedir("/channels/$canal/messages?limit=100$filtro", "GET")
                    if (!resposta.ok()) {
                        Utils.showToast("Não consegui ler o canal (erro ${resposta.statusCode})")
                        break
                    }
                    val lista = JSONArray(resposta.text())
                    if (lista.length() == 0) break

                    var i = 0
                    while (i < lista.length() && apagadas < quantidade) {
                        val msg = lista.getJSONObject(i++)
                        antes = msg.getString("id")
                        if (msg.getJSONObject("author").getString("id") != eu) continue
                        // Só mensagens normais, respostas e comandos (avisos de sistema ficam)
                        val tipo = msg.getInt("type")
                        if (tipo != 0 && tipo != 19 && tipo != 20 && tipo != 23) continue

                        if (apagar(canal, msg.getString("id"))) apagadas++
                        Thread.sleep(PAUSA)
                    }
                }
                Utils.showToast("Pronto: $apagadas mensagens apagadas")
            } catch (e: InterruptedException) {
                Utils.showToast("Parado: $apagadas mensagens apagadas")
            } catch (e: Throwable) {
                logger.error("Falha ao limpar", e)
                Utils.showToast("Erro. Apagadas: $apagadas")
            } finally {
                rodando = null
            }
        }
        rodando = tarefa
        tarefa.start()
    }

    private fun pedir(rota: String, metodo: String) =
        Http.Request.newDiscordRNRequest(rota, metodo).execute()

    /** Se o Discord pedir para ir mais devagar (429), espera e tenta de novo. */
    private fun apagar(canal: Long, id: String): Boolean {
        for (tentativa in 1..4) {
            val status = pedir("/channels/$canal/messages/$id", "DELETE").statusCode
            if (status < 300) return true
            if (status != 429) return false
            Thread.sleep(5000L * tentativa)
        }
        // Continua limitado: melhor parar do que insistir
        throw IllegalStateException("Limite do Discord")
    }

    override fun stop(context: Context) {
        rodando?.interrupt()
        commands.unregisterAll()
    }
}
