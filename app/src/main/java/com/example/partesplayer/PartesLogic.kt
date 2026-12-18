package com.example.partesplayer

import org.json.JSONArray
import org.json.JSONObject

/**
 * Um grupo de partes: lista ordenada de IDs de músicas.
 * Ex.: [parte1, parte2, parte3]
 */
data class ParteGroup(
    val id: String,
    val nome: String,
    val faixas: MutableList<String>
)

/**
 * Gerencia os grupos de partes e monta as filas de reprodução.
 * Um grupo sempre entra na fila inteiro e na ordem definida.
 */
class PartesManager {

    private val grupos = mutableListOf<ParteGroup>()

    fun adicionarGrupo(nome: String, faixasEmOrdem: List<String>): ParteGroup {
        require(faixasEmOrdem.size >= 2) { "Um grupo precisa de pelo menos 2 faixas" }
        val grupo = ParteGroup(
            id = System.currentTimeMillis().toString(),
            nome = nome,
            faixas = faixasEmOrdem.toMutableList()
        )
        grupos.add(grupo)
        return grupo
    }

    fun removerGrupo(id: String) {
        grupos.removeAll { it.id == id }
    }

    fun listarGrupos(): List<ParteGroup> = grupos.toList()

    /** Retorna o grupo que contém a faixa, ou null se ela estiver avulsa. */
    fun grupoDaFaixa(faixaId: String): ParteGroup? =
        grupos.firstOrNull { faixaId in it.faixas }

    /**
     * Fila aleatória. Cada grupo presente na lista entra como bloco
     * (sempre na ordem das partes); as faixas avulsas entram sozinhas.
     */
    fun montarFilaAleatoria(todasAsFaixas: List<String>, random: java.util.Random = java.util.Random()): List<String> {
        val blocos = mutableListOf<List<String>>()
        val jaUsadas = mutableSetOf<String>()
        val presentes = todasAsFaixas.toHashSet()

        for (grupo in grupos) {
            val partesPresentes = grupo.faixas.filter { it in presentes }
            if (partesPresentes.size >= 2) {
                blocos.add(partesPresentes)
                jaUsadas.addAll(partesPresentes)
            }
        }

        for (faixa in todasAsFaixas) {
            if (faixa !in jaUsadas) blocos.add(listOf(faixa))
        }

        blocos.shuffle(random)
        return blocos.flatten()
    }

    /**
     * Ordem normal, sem sortear. Segue a lista como está, mas quando aparece
     * uma parte de grupo, puxa o grupo inteiro na ordem das partes.
     */
    fun ordenarEmBlocos(idsEmOrdem: List<String>): List<String> {
        val presentes = idsEmOrdem.toHashSet()
        val resultado = mutableListOf<String>()
        val jaEmitidas = HashSet<String>()
        for (id in idsEmOrdem) {
            val grupo = grupoDaFaixa(id)
            val bloco = if (grupo == null) listOf(id) else grupo.faixas.filter { it in presentes }
            for (faixa in bloco) {
                if (jaEmitidas.add(faixa)) resultado.add(faixa)
            }
        }
        return resultado
    }

    fun salvarEm(json: JSONArray = JSONArray()): String {
        grupos.forEach { g ->
            val obj = JSONObject()
            obj.put("id", g.id)
            obj.put("nome", g.nome)
            obj.put("faixas", JSONArray(g.faixas))
            json.put(obj)
        }
        return json.toString()
    }

    fun carregarDe(texto: String) {
        grupos.clear()
        if (texto.isBlank()) return
        val arr = JSONArray(texto)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val faixasArr = obj.getJSONArray("faixas")
            val faixas = MutableList(faixasArr.length()) { faixasArr.getString(it) }
            grupos.add(ParteGroup(obj.getString("id"), obj.getString("nome"), faixas))
        }
    }
}
