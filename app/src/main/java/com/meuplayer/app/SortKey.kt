package com.meuplayer.app

import java.text.Normalizer
import java.util.Locale

/**
 * Regras de ordenação alfabética:
 *  - símbolos no começo são ignorados ("Hello" fica no H)
 *  - números vêm antes das letras, na ordem do texto (100, 2085, 24, 2MUCH2BEAR, 4GET)
 *  - artigos no começo são ignorados (The, A, O, Die...), EXCETO "um" e "uma"
 *  - o artigo só é ignorado se sobrar mais alguma palavra no nome
 *  - no fim da lista (depois do Z) ficam os nomes sem nenhuma letra A–Z nem número
 *    (só símbolos, outros alfabetos etc.)
 */
object SortKey {
    private val articles = setOf(
        // inglês
        "the", "a", "an",
        // português (um e uma NÃO entram)
        "o", "os", "as",
        // espanhol
        "el", "la", "los", "las", "un", "una",
        // francês
        "le", "les",
        // alemão
        "der", "die", "das",
        // italiano
        "il", "lo", "gli",
    )

    private val accents = Regex("\\p{M}+")
    private val spaces = Regex("\\s+")

    /** Texto normalizado para COMPARAR nomes: minúsculas, sem acento, sem espaço sobrando. */
    fun norm(text: String): String {
        val s = Normalizer.normalize(text.trim(), Normalizer.Form.NFD).replace(accents, "")
        return s.lowercase(Locale.ROOT).replace(spaces, " ")
    }

    fun of(text: String): String {
        var s = text.replace('’', '\'').trim()
        s = s.dropWhile { !it.isLetterOrDigit() }
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replace(accents, "")
        s = s.lowercase(Locale.ROOT)

        if (s.startsWith("l'") && s.length > 2) {
            s = s.substring(2)
        } else {
            val idx = s.indexOf(' ')
            if (idx > 0) {
                val first = s.substring(0, idx)
                val rest = s.substring(idx).trimStart()
                if (first in articles && rest.isNotEmpty()) s = rest
            }
        }
        return s.dropWhile { !it.isLetterOrDigit() }
    }

    /** Chave para ordenar: 0 = número, 1 = letra A–Z, 2 = o resto (vai para o fim). */
    fun sortable(text: String): String {
        val k = of(text)
        val c = k.firstOrNull()
        val group = when {
            c == null -> '2'
            c.isDigit() -> '0'
            c in 'a'..'z' -> '1'
            else -> '2'
        }
        return group + k
    }

    /** Letra mostrada na barra de rolagem rápida (números = "#", o resto = "•"). */
    fun letter(text: String): String {
        val c = of(text).firstOrNull() ?: return "•"
        return when {
            c.isDigit() -> "#"
            c in 'a'..'z' -> c.uppercaseChar().toString()
            else -> "•"
        }
    }
}
