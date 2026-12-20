package com.music.muses.desktop

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/*
 * WAKE W2: the wake model file `wake-model.bin` in the voice data folder.
 * Format (big endian): version byte (1), int templateCount, per template: int frames, int coeffs, frames*coeffs floats,
 * then float baseThreshold, int aliasCount, per alias a UTF string.
 * Features only, never audio. A bad or missing file is null; nothing here throws.
 */
internal object WakeModelStore {

    const val FILE_NAME: String = "wake-model.bin"
    const val VERSION: Int = 1
    private const val MAX_TEMPLATES: Int = 32
    private const val MAX_FRAMES: Int = 600
    private const val MAX_ALIASES: Int = 8
    private const val MAX_ALIAS_CHARS: Int = 64

    fun encode(model: WakeModel): ByteArray {
        val bytes = ByteArrayOutputStream()
        val out = DataOutputStream(bytes)
        out.writeByte(VERSION)
        out.writeInt(model.templates.size)
        for (t in model.templates) {
            out.writeInt(t.frames.size)
            out.writeInt(WakeFeatures.COEFFS)
            for (frame in t.frames) {
                for (c in 0 until WakeFeatures.COEFFS) {
                    out.writeFloat(if (c < frame.size) frame[c] else 0f)
                }
            }
        }
        out.writeFloat(model.baseThreshold)
        val aliases: List<String> = model.aliases.take(MAX_ALIASES).map { a -> a.take(MAX_ALIAS_CHARS) }
        out.writeInt(aliases.size)
        for (a in aliases) out.writeUTF(a)
        out.flush()
        return bytes.toByteArray()
    }

    /** Null for anything that is not a valid version 1 file. */
    fun decode(data: ByteArray): WakeModel? {
        return try {
            val input = DataInputStream(ByteArrayInputStream(data))
            if (input.readUnsignedByte() != VERSION) return null
            val count: Int = input.readInt()
            if (count < 1 || count > MAX_TEMPLATES) return null
            val templates = ArrayList<WakeTemplate>(count)
            for (t in 0 until count) {
                val frameCount: Int = input.readInt()
                val coeffs: Int = input.readInt()
                if (frameCount < 1 || frameCount > MAX_FRAMES || coeffs != WakeFeatures.COEFFS) return null
                val frames: Array<FloatArray> = Array(frameCount) { FloatArray(coeffs) }
                for (f in 0 until frameCount) {
                    for (c in 0 until coeffs) {
                        val v: Float = input.readFloat()
                        if (v.isNaN() || v.isInfinite()) return null
                        frames[f][c] = v
                    }
                }
                templates.add(WakeTemplate(frames))
            }
            val base: Float = input.readFloat()
            if (base.isNaN() || base.isInfinite() || base <= 0f) return null
            val aliasCount: Int = input.readInt()
            if (aliasCount < 0 || aliasCount > MAX_ALIASES) return null
            val aliases = ArrayList<String>(aliasCount)
            for (a in 0 until aliasCount) {
                val s: String = input.readUTF()
                if (s.length > MAX_ALIAS_CHARS) return null
                aliases.add(s)
            }
            WakeModel(templates, base, aliases)
        } catch (e: Exception) {
            null
        }
    }

    fun path(dir: Path = DesktopVoicePaths.dataDir()): Path = dir.resolve(FILE_NAME)

    fun load(dir: Path = DesktopVoicePaths.dataDir()): WakeModel? {
        return try {
            val file: Path = path(dir)
            if (!Files.isRegularFile(file)) null else decode(Files.readAllBytes(file))
        } catch (e: Exception) {
            null
        }
    }

    /** True when the file was written. Writes a temporary file first so a crash never leaves a half file. */
    fun save(model: WakeModel, dir: Path = DesktopVoicePaths.dataDir()): Boolean {
        return try {
            Files.createDirectories(dir)
            val target: Path = path(dir)
            val temp: Path = dir.resolve("$FILE_NAME.tmp")
            Files.write(temp, encode(model))
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun delete(dir: Path = DesktopVoicePaths.dataDir()) {
        runCatching { Files.deleteIfExists(path(dir)) }
        runCatching { Files.deleteIfExists(dir.resolve("$FILE_NAME.tmp")) }
    }
}
