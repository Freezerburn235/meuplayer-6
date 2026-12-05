package com.meuplayer.app

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Calendar

/** Uma música ouvida (90% ou mais). */
data class Play(val time: Long, val key: String)

/**
 * Histórico de plays. Cada play vira uma linha no arquivo `plays.log` (hora + identificador
 * da música), gravada NA HORA em que a música termina. Assim, mesmo se o Android fechar o app,
 * nada se perde.
 */
object PlayLog {
    private const val FILE_NAME = "plays.log"

    private val lock = Any()
    private val plays = ArrayList<Play>()
    private var loaded = false

    /** Sobe a cada novo play, para as telas se atualizarem. */
    val revision = MutableStateFlow(0)

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE_NAME)

    private fun ensureLoaded(context: Context) {
        if (loaded) return
        val f = file(context)
        if (f.exists()) {
            f.forEachLine { line -> parse(line)?.let { plays.add(it) } }
        }
        loaded = true
    }

    private fun parse(line: String): Play? {
        val i = line.indexOf('\t')
        if (i <= 0) return null
        val time = line.substring(0, i).toLongOrNull() ?: return null
        val key = line.substring(i + 1)
        if (key.isBlank()) return null
        return Play(time, key)
    }

    fun append(context: Context, key: String) {
        synchronized(lock) {
            ensureLoaded(context)
            val play = Play(System.currentTimeMillis(), key)
            plays.add(play)
            file(context).appendText("${play.time}\t${play.key}\n")
        }
        revision.value = revision.value + 1
    }

    private const val RECENT_FILE = "recent.txt"
    private const val RECENT_MAX = 60
    private val recent = ArrayList<String>()
    private var recentLoaded = false

    private fun ensureRecent(context: Context) {
        if (recentLoaded) return
        val f = File(context.applicationContext.filesDir, RECENT_FILE)
        if (f.exists()) f.forEachLine { if (it.isNotBlank()) recent.add(it) }
        recentLoaded = true
    }

    /** Anota que a música começou a tocar agora: ela vai para o começo da lista de recentes. */
    fun recordRecent(context: Context, key: String) {
        synchronized(lock) {
            ensureRecent(context)
            recent.remove(key)
            recent.add(0, key)
            while (recent.size > RECENT_MAX) recent.removeAt(recent.size - 1)
            File(context.applicationContext.filesDir, RECENT_FILE)
                .writeText(recent.joinToString("\n") + "\n")
        }
        revision.value = revision.value + 1
    }

    /** Identificadores das últimas músicas ouvidas; a mais nova primeiro. */
    fun recentKeys(context: Context): List<String> = synchronized(lock) {
        ensureRecent(context)
        ArrayList(recent)
    }

    fun snapshot(context: Context): List<Play> = synchronized(lock) {
        ensureLoaded(context)
        ArrayList(plays)
    }

    /** Apaga TODO o histórico de plays. */
    fun clear(context: Context) {
        synchronized(lock) {
            plays.clear()
            recent.clear()
            recentLoaded = true
            File(context.applicationContext.filesDir, RECENT_FILE).delete()
            val f = file(context)
            if (f.exists()) f.delete()
            loaded = true
        }
        revision.value = revision.value + 1
    }

    /**
     * Salva todo o histórico num arquivo de texto (backup).
     * [extraLines] são linhas extras (favoritos, coroadas) que começam com "#".
     */
    fun exportTo(context: Context, out: OutputStream, extraLines: List<String> = emptyList()) {
        synchronized(lock) {
            ensureLoaded(context)
            out.bufferedWriter().use { w ->
                plays.forEach { w.write("${it.time}\t${it.key}\n") }
                extraLines.forEach { w.write(it + "\n") }
            }
        }
    }

    /**
     * Junta um backup com o histórico atual, sem repetir linhas. Devolve quantos plays entraram.
     * Linhas que começam com "#" (favoritos, coroadas) são entregues em [onExtra].
     */
    fun importFrom(context: Context, input: InputStream, onExtra: (String) -> Unit = {}): Int {
        var added = 0
        synchronized(lock) {
            ensureLoaded(context)
            val existing = HashSet<String>()
            plays.forEach { existing.add("${it.time}\t${it.key}") }
            val newLines = StringBuilder()
            input.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    if (line.startsWith("#")) {
                        onExtra(line)
                        return@forEach
                    }
                    val play = parse(line) ?: return@forEach
                    val text = "${play.time}\t${play.key}"
                    if (existing.add(text)) {
                        plays.add(play)
                        newLines.append(text).append('\n')
                        added++
                    }
                }
            }
            if (newLines.isNotEmpty()) file(context).appendText(newLines.toString())
        }
        revision.value = revision.value + 1
        return added
    }
}

/** Plays por música: neste mês, neste ano e desde sempre. */
class Counts(
    val month: Map<String, Int>,
    val year: Map<String, Int>,
    val total: Map<String, Int>,
) {
    companion object {
        val Empty = Counts(emptyMap(), emptyMap(), emptyMap())
    }
}

fun computeCounts(plays: List<Play>): Counts {
    val now = Calendar.getInstance()
    val nowYear = now.get(Calendar.YEAR)
    val nowMonth = now.get(Calendar.MONTH)

    val month = HashMap<String, Int>()
    val year = HashMap<String, Int>()
    val total = HashMap<String, Int>()
    val cal = Calendar.getInstance()
    for (p in plays) {
        total[p.key] = (total[p.key] ?: 0) + 1
        cal.timeInMillis = p.time
        if (cal.get(Calendar.YEAR) == nowYear) {
            year[p.key] = (year[p.key] ?: 0) + 1
            if (cal.get(Calendar.MONTH) == nowMonth) {
                month[p.key] = (month[p.key] ?: 0) + 1
            }
        }
    }
    return Counts(month, year, total)
}
