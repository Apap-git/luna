package com.luna.hifi

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Пересобирает только блок тегов в начале файла. Звук не трогается. */
object TagWriter {
    private val ISO = Charsets.ISO_8859_1

    /** (старый блок, новый блок) или null, если такой файл лучше не трогать. */
    fun headers(input: InputStream, ext: String, title: String, artist: String, cover: ByteArray?): Pair<ByteArray, ByteArray>? {
        val data = DataInputStream(input)
        return runCatching {
            when (ext) {
                "mp3" -> mp3(data, title, artist, cover)
                "flac" -> flac(data, title, artist, cover)
                else -> null
            }
        }.getOrNull()
    }

    private fun DataInputStream.bytes(n: Int) = ByteArray(n).also { readFully(it) }
    private fun number(b: ByteArray, at: Int, bits: Int) = (0 until 4).fold(0) { n, i -> (n shl bits) or (b[at + i].toInt() and 0xFF) }
    private fun size(n: Int, bits: Int) = ByteArray(4) { ((n shr (bits * (3 - it))) and ((1 shl bits) - 1)).toByte() }

    private fun mp3(input: DataInputStream, title: String, artist: String, cover: ByteArray?): Pair<ByteArray, ByteArray>? {
        val head = input.bytes(10)
        val tagged = String(head, 0, 3, ISO) == "ID3"
        var version = 3
        var body = ByteArray(0)
        if (tagged) {
            version = head[3].toInt()
            if (version !in 3..4 || head[5].toInt() != 0) return null
            body = input.bytes(number(head, 6, 7))
        } else if (head[0].toInt() and 0xFF != 0xFF) return null
        val bits = if (version == 4) 7 else 8
        val frames = ByteArrayOutputStream()
        var p = 0
        while (p + 10 <= body.size && body[p].toInt() != 0) {
            val length = number(body, p + 4, bits)
            val end = p + 10 + length
            if (length < 0 || end > body.size) return null
            val id = String(body, p, 4, ISO)
            if (id != "TIT2" && id != "TPE1" && !(id == "APIC" && cover != null)) frames.write(body, p, end - p)
            p = end
        }
        fun frame(id: String, value: ByteArray) {
            frames.write(id.toByteArray(ISO)); frames.write(size(value.size, bits)); frames.write(0); frames.write(0); frames.write(value)
        }
        // Кодировка 1: UTF-16 с BOM, понятна и 2.3, и 2.4.
        frame("TIT2", byteArrayOf(1) + title.toByteArray(Charsets.UTF_16))
        frame("TPE1", byteArrayOf(1) + artist.toByteArray(Charsets.UTF_16))
        if (cover != null) frame("APIC", byteArrayOf(0) + "image/jpeg\u0000".toByteArray(ISO) + byteArrayOf(3, 0) + cover)
        val new = "ID3".toByteArray(ISO) + byteArrayOf(version.toByte(), 0, 0) + size(frames.size(), 7) + frames.toByteArray()
        return (if (tagged) head + body else ByteArray(0)) to new
    }

    private fun flac(input: DataInputStream, title: String, artist: String, cover: ByteArray?): Pair<ByteArray, ByteArray>? {
        val magic = input.bytes(4)
        if (String(magic, ISO) != "fLaC") return null
        val old = ByteArrayOutputStream().apply { write(magic) }
        val blocks = mutableListOf<Pair<Int, ByteArray>>()
        do {
            val head = input.bytes(4)
            val block = input.bytes(number(head, 0, 8) and 0xFFFFFF)
            old.write(head); old.write(block)
            blocks.add((head[0].toInt() and 127) to block)
        } while (head[0] >= 0)
        var vendor = "LUNA".toByteArray()
        val comments = mutableListOf<ByteArray>()
        blocks.firstOrNull { it.first == 4 }?.let { (_, block) ->
            val b = ByteBuffer.wrap(block).order(ByteOrder.LITTLE_ENDIAN)
            fun next() = ByteArray(b.int).also { b.get(it) }
            vendor = next()
            repeat(b.int) { comments.add(next()) }
        }
        comments.removeAll { String(it).substringBefore('=').uppercase() in listOf("TITLE", "ARTIST") }
        comments.add("TITLE=$title".toByteArray())
        comments.add("ARTIST=$artist".toByteArray())
        val tags = ByteArrayOutputStream()
        fun le(n: Int) = tags.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array())
        le(vendor.size); tags.write(vendor); le(comments.size)
        comments.forEach { le(it.size); tags.write(it) }
        // Выкидываем padding, старые комментарии и, если есть новая, старую картинку.
        val result = blocks.filterNot { it.first == 1 || it.first == 4 || (it.first == 6 && cover != null) }.toMutableList()
        result.add(4 to tags.toByteArray())
        if (cover != null) {
            val picture = ByteArrayOutputStream()
            DataOutputStream(picture).run {
                writeInt(3); writeInt(10); writeBytes("image/jpeg"); repeat(5) { writeInt(0) }; writeInt(cover.size); write(cover)
            }
            result.add(6 to picture.toByteArray())
        }
        val new = ByteArrayOutputStream().apply { write(magic) }
        result.forEachIndexed { i, (type, block) ->
            if (block.size > 0xFFFFFF) return null
            new.write(if (i == result.lastIndex) type or 128 else type)
            new.write(size(block.size, 8), 1, 3)
            new.write(block)
        }
        return old.toByteArray() to new.toByteArray()
    }
}
