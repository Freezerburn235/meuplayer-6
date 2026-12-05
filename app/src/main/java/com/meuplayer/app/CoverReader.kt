package com.meuplayer.app

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream

/**
 * Leitor próprio da capa embutida em arquivos MP3 (tag ID3v2, versões 2.2, 2.3 e 2.4).
 * Serve de reserva quando o Android não consegue achar a capa que o Mp3tag/Puddletag gravou.
 */
object CoverReader {
    private const val MAX_TAG = 40 * 1024 * 1024

    /** Devolve os bytes da imagem (JPEG/PNG...) ou null se o arquivo não tiver capa em ID3. */
    fun readId3Picture(input: InputStream): ByteArray? {
        val ins = DataInputStream(input.buffered())
        val header = ByteArray(10)
        try {
            ins.readFully(header)
        } catch (e: Exception) {
            return null
        }
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
            return null
        }
        val major = header[3].toInt()
        if (major < 2 || major > 4) return null
        val flags = header[5].toInt() and 0xFF
        val size = synchsafe(header, 6)
        if (size <= 0 || size > MAX_TAG) return null

        var tag = ByteArray(size)
        try {
            ins.readFully(tag)
        } catch (e: Exception) {
            return null
        }

        val headerUnsync = (flags and 0x80) != 0
        // Nas versões 2.2 e 2.3 a "dessincronização" vale para a tag inteira.
        if (major <= 3 && headerUnsync) tag = removeUnsync(tag)

        var pos = 0
        if (major >= 3 && (flags and 0x40) != 0) {
            // cabeçalho estendido: pular
            if (tag.size < 4) return null
            val ext = if (major == 4) synchsafe(tag, 0) else be32(tag, 0) + 4
            pos = ext.coerceAtLeast(0)
        }

        val idLen = if (major == 2) 3 else 4
        val hdrLen = if (major == 2) 6 else 10

        var best: ByteArray? = null
        var bestType = -1

        while (pos + hdrLen <= tag.size) {
            if (tag[pos].toInt() == 0) break
            val id = String(tag, pos, idLen, Charsets.ISO_8859_1)
            val fsize = when (major) {
                2 -> ((tag[pos + 3].toInt() and 0xFF) shl 16) or
                    ((tag[pos + 4].toInt() and 0xFF) shl 8) or
                    (tag[pos + 5].toInt() and 0xFF)
                3 -> be32(tag, pos + 4)
                else -> synchsafe(tag, pos + 4)
            }
            val fflags = if (major == 2) {
                0
            } else {
                ((tag[pos + 8].toInt() and 0xFF) shl 8) or (tag[pos + 9].toInt() and 0xFF)
            }
            val start = pos + hdrLen
            if (fsize < 0 || start + fsize > tag.size) break
            pos = start + fsize

            if (id != "APIC" && id != "PIC") continue

            var data = tag.copyOfRange(start, start + fsize)
            var ok = true
            var off = 0
            if (major == 3) {
                if ((fflags and 0x00C0) != 0) ok = false // comprimido ou criptografado
                if ((fflags and 0x0020) != 0) off += 1
            } else if (major == 4) {
                if ((fflags and 0x000C) != 0) ok = false // comprimido ou criptografado
                if (ok && ((fflags and 0x0002) != 0 || headerUnsync)) data = removeUnsync(data)
                if ((fflags and 0x0040) != 0) off += 1
                if ((fflags and 0x0001) != 0) off += 4
            }
            if (!ok || off > data.size) continue
            if (off > 0) data = data.copyOfRange(off, data.size)

            val pic = parsePicture(data, major == 2) ?: continue
            // Prefere a "capa frontal" (tipo 3); senão, fica com a primeira imagem.
            if (best == null || (pic.first == 3 && bestType != 3)) {
                best = pic.second
                bestType = pic.first
            }
        }
        return best
    }

    /**
     * Lê o campo "Ano" direto da tag ID3 (TYER, TDRC ou TYE) e devolve só os dígitos como número.
     * "330", "3:30" e "03:30" viram 330. Serve para quando o Android não entende o valor
     * (ele só aceita anos de verdade). Devolve 0 se não achar.
     */
    fun readId3Year(input: InputStream): Int {
        val ins = DataInputStream(input.buffered(16 * 1024))
        try {
            val header = ByteArray(10)
            ins.readFully(header)
            if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) return 0
            val major = header[3].toInt()
            if (major < 2 || major > 4) return 0
            val flags = header[5].toInt() and 0xFF
            var remaining = synchsafe(header, 6)
            if (remaining <= 0 || remaining > MAX_TAG) return 0

            if (major >= 3 && (flags and 0x40) != 0) {
                val ext = ByteArray(4)
                ins.readFully(ext)
                val extSize = if (major == 4) synchsafe(ext, 0) - 4 else be32(ext, 0)
                if (extSize < 0 || extSize > remaining) return 0
                skipFully(ins, extSize)
                remaining -= 4 + extSize
            }

            val idLen = if (major == 2) 3 else 4
            val hdrLen = if (major == 2) 6 else 10
            val frame = ByteArray(hdrLen)
            while (remaining >= hdrLen) {
                ins.readFully(frame)
                remaining -= hdrLen
                if (frame[0].toInt() == 0) return 0
                val id = String(frame, 0, idLen, Charsets.ISO_8859_1)
                val fsize = when (major) {
                    2 -> ((frame[3].toInt() and 0xFF) shl 16) or
                        ((frame[4].toInt() and 0xFF) shl 8) or
                        (frame[5].toInt() and 0xFF)
                    3 -> be32(frame, 4)
                    else -> synchsafe(frame, 4)
                }
                if (fsize < 0 || fsize > remaining) return 0
                if (id == "TYER" || id == "TDRC" || id == "TYE") {
                    val data = ByteArray(fsize.coerceAtMost(64))
                    ins.readFully(data)
                    val digits = decodeText(data).filter { it.isDigit() }.take(4)
                    return digits.toIntOrNull() ?: 0
                }
                skipFully(ins, fsize)
                remaining -= fsize
            }
        } catch (e: Exception) {
            return 0
        }
        return 0
    }

    private fun decodeText(d: ByteArray): String {
        if (d.isEmpty()) return ""
        val body = d.copyOfRange(1, d.size)
        val charset = when (d[0].toInt()) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        return String(body, charset)
    }

    private fun skipFully(ins: DataInputStream, count: Int) {
        var left = count.toLong()
        while (left > 0) {
            val n = ins.skip(left)
            if (n <= 0) {
                if (ins.read() < 0) throw java.io.EOFException()
                left -= 1
            } else {
                left -= n
            }
        }
    }

    private fun parsePicture(d: ByteArray, v22: Boolean): Pair<Int, ByteArray>? {
        if (d.size < 6) return null
        val enc = d[0].toInt() and 0xFF
        var p = 1
        if (v22) {
            p += 3 // formato de 3 letras (JPG/PNG)
        } else {
            while (p < d.size && d[p].toInt() != 0) p++ // tipo MIME
            p++
        }
        if (p >= d.size) return null
        val type = d[p].toInt() and 0xFF
        p++
        // descrição (termina com 1 ou 2 bytes zero, conforme a codificação)
        if (enc == 1 || enc == 2) {
            while (p + 1 < d.size && !(d[p].toInt() == 0 && d[p + 1].toInt() == 0)) p += 2
            p += 2
        } else {
            while (p < d.size && d[p].toInt() != 0) p++
            p++
        }
        if (p >= d.size) return null
        return Pair(type, d.copyOfRange(p, d.size))
    }

    private fun removeUnsync(b: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(b.size)
        var i = 0
        while (i < b.size) {
            val v = b[i]
            out.write(v.toInt())
            if (v == 0xFF.toByte() && i + 1 < b.size && b[i + 1] == 0.toByte()) i += 2 else i++
        }
        return out.toByteArray()
    }

    private fun synchsafe(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0x7F) shl 21) or
            ((b[o + 1].toInt() and 0x7F) shl 14) or
            ((b[o + 2].toInt() and 0x7F) shl 7) or
            (b[o + 3].toInt() and 0x7F)

    private fun be32(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0xFF) shl 24) or
            ((b[o + 1].toInt() and 0xFF) shl 16) or
            ((b[o + 2].toInt() and 0xFF) shl 8) or
            (b[o + 3].toInt() and 0xFF)
}
