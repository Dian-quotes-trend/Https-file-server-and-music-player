package com.example

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import kotlin.math.abs
import kotlin.math.max

/**
 * Pure-Kotlin QR Code generator (ISO/IEC 18004 Byte mode, Error Correction Level L,
 * Versions 1..15) supporting payloads up to 520 UTF-8 bytes — covering both short LAN URLs
 * and full WhatsApp Web linking payloads without truncation or external dependencies.
 */
object QrCodeGenerator {

  const val DEFAULT_QUIET_ZONE_MODULES = 4
  const val MAX_PAYLOAD_BYTES = 520

  data class QrMatrix(val size: Int, val modules: Array<BooleanArray>)

  private data class VersionSpec(
    val version: Int,
    val size: Int,
    val ecPerBlock: Int,
    val g1Blocks: Int,
    val g1Data: Int,
    val g2Blocks: Int,
    val g2Data: Int,
    val remainderBits: Int,
    val alignmentPos: IntArray,
  ) {
    val totalDataCodewords: Int get() = g1Blocks * g1Data + g2Blocks * g2Data
    val headerBytes: Int get() = if (version <= 9) 2 else 3
    val maxBytes: Int get() = totalDataCodewords - headerBytes
  }

  // ISO/IEC 18004 Table 9 — Error Correction Level L (Versions 1..15)
  private val SPECS =
    listOf(
      VersionSpec(1, 21, 7, 1, 19, 0, 0, 0, intArrayOf()),
      VersionSpec(2, 25, 10, 1, 34, 0, 0, 7, intArrayOf(6, 18)),
      VersionSpec(3, 29, 15, 1, 55, 0, 0, 7, intArrayOf(6, 22)),
      VersionSpec(4, 33, 20, 1, 80, 0, 0, 7, intArrayOf(6, 26)),
      VersionSpec(5, 37, 26, 1, 108, 0, 0, 7, intArrayOf(6, 30)),
      VersionSpec(6, 41, 18, 2, 68, 0, 0, 7, intArrayOf(6, 34)),
      VersionSpec(7, 45, 20, 2, 78, 0, 0, 0, intArrayOf(6, 22, 38)),
      VersionSpec(8, 49, 24, 2, 97, 0, 0, 0, intArrayOf(6, 24, 42)),
      VersionSpec(9, 53, 30, 2, 116, 0, 0, 0, intArrayOf(6, 26, 46)),
      VersionSpec(10, 57, 18, 2, 68, 2, 69, 0, intArrayOf(6, 28, 50)),
      VersionSpec(11, 61, 20, 4, 81, 0, 0, 0, intArrayOf(6, 30, 54)),
      VersionSpec(12, 65, 24, 2, 92, 2, 93, 0, intArrayOf(6, 32, 58)),
      VersionSpec(13, 69, 26, 4, 107, 0, 0, 0, intArrayOf(6, 34, 62)),
      VersionSpec(14, 73, 30, 3, 115, 1, 116, 3, intArrayOf(6, 26, 46, 66)),
      VersionSpec(15, 77, 22, 5, 87, 1, 88, 3, intArrayOf(6, 26, 48, 70)),
    )

  private val GF_EXP = IntArray(512)
  private val GF_LOG = IntArray(256)

  init {
    var x = 1
    for (i in 0 until 255) {
      GF_EXP[i] = x
      GF_LOG[x] = i
      x = x shl 1
      if (x and 0x100 != 0) {
        x = x xor 0x11D
      }
    }
    for (i in 255 until 512) {
      GF_EXP[i] = GF_EXP[i - 255]
    }
  }

  fun versionForPayload(text: String): Int {
    val payloadLen = text.toByteArray(StandardCharsets.UTF_8).size
    val spec = SPECS.firstOrNull { payloadLen <= it.maxBytes }
      ?: throw IllegalArgumentException("QR payload exceeds maximum capacity ($payloadLen > $MAX_PAYLOAD_BYTES bytes).")
    return spec.version
  }

  fun generate(text: String): QrMatrix {
    val payload = text.toByteArray(StandardCharsets.UTF_8)
    val spec =
      SPECS.firstOrNull { payload.size <= it.maxBytes }
        ?: throw IllegalArgumentException("QR payload exceeds maximum capacity (${payload.size} > $MAX_PAYLOAD_BYTES bytes).")

    // Encode Byte mode bit stream
    val bits = ArrayList<Int>(spec.totalDataCodewords * 8)
    appendBits(bits, 0b0100, 4) // Byte mode indicator
    appendBits(bits, payload.size, if (spec.version <= 9) 8 else 16)
    for (b in payload) {
      appendBits(bits, b.toInt() and 0xFF, 8)
    }

    val totalDataBits = spec.totalDataCodewords * 8
    val terminatorLen = minOf(4, totalDataBits - bits.size)
    repeat(terminatorLen) { bits.add(0) }
    while (bits.size % 8 != 0) {
      bits.add(0)
    }

    val dataCodewords = IntArray(spec.totalDataCodewords)
    var byteIdx = 0
    var bitIdx = 0
    while (bitIdx < bits.size && byteIdx < dataCodewords.size) {
      var v = 0
      for (k in 0 until 8) {
        v = (v shl 1) or bits[bitIdx + k]
      }
      dataCodewords[byteIdx++] = v
      bitIdx += 8
    }

    var padToggle = true
    while (byteIdx < dataCodewords.size) {
      dataCodewords[byteIdx++] = if (padToggle) 0xEC else 0x11
      padToggle = !padToggle
    }

    // Split into RS blocks, compute EC per block, and interleave per ISO/IEC 18004 §8.6
    val totalBlocks = spec.g1Blocks + spec.g2Blocks
    val blockData = ArrayList<IntArray>(totalBlocks)
    val blockEc = ArrayList<IntArray>(totalBlocks)
    var offset = 0
    repeat(spec.g1Blocks) {
      val slice = dataCodewords.copyOfRange(offset, offset + spec.g1Data)
      offset += spec.g1Data
      blockData.add(slice)
      blockEc.add(computeReedSolomon(slice, spec.ecPerBlock))
    }
    repeat(spec.g2Blocks) {
      val slice = dataCodewords.copyOfRange(offset, offset + spec.g2Data)
      offset += spec.g2Data
      blockData.add(slice)
      blockEc.add(computeReedSolomon(slice, spec.ecPerBlock))
    }

    val finalBits = ArrayList<Int>((spec.totalDataCodewords + totalBlocks * spec.ecPerBlock) * 8 + spec.remainderBits)
    val maxBlockDataLen = max(spec.g1Data, spec.g2Data)
    for (i in 0 until maxBlockDataLen) {
      for (b in 0 until totalBlocks) {
        if (i < blockData[b].size) {
          appendBits(finalBits, blockData[b][i], 8)
        }
      }
    }
    for (i in 0 until spec.ecPerBlock) {
      for (b in 0 until totalBlocks) {
        appendBits(finalBits, blockEc[b][i], 8)
      }
    }
    repeat(spec.remainderBits) { finalBits.add(0) }

    val size = spec.size
    val modules = Array(size) { BooleanArray(size) }
    val reserved = Array(size) { BooleanArray(size) }

    placeFinder(modules, reserved, 0, 0)
    placeFinder(modules, reserved, size - 7, 0)
    placeFinder(modules, reserved, 0, size - 7)
    placeTimingPatterns(modules, reserved, size)
    if (spec.alignmentPos.isNotEmpty()) {
      placeAlignment(modules, reserved, spec.alignmentPos)
    }
    // Dark module
    modules[size - 8][8] = true
    reserved[size - 8][8] = true
    // Reserve format info strips
    reserveFormatInfo(reserved, size)
    // Place version info strips for Versions 7+
    if (spec.version >= 7) {
      placeVersionInfo(modules, reserved, size, spec.version)
    }

    // Place data bits in zig-zag order
    var dataBitPos = 0
    var col = size - 1
    var upward = true
    while (col > 0) {
      if (col == 6) col-- // Skip vertical timing column
      for (step in 0 until size) {
        val row = if (upward) size - 1 - step else step
        for (cOffset in 0..1) {
          val c = col - cOffset
          if (!reserved[row][c]) {
            val bit = if (dataBitPos < finalBits.size) finalBits[dataBitPos++] == 1 else false
            modules[row][c] = bit
          }
        }
      }
      col -= 2
      upward = !upward
    }

    // Choose best mask (0..7)
    var bestPenalty = Int.MAX_VALUE
    var bestGrid: Array<BooleanArray>? = null

    for (mask in 0 until 8) {
      val candidate = Array(size) { r -> modules[r].clone() }
      applyMask(candidate, reserved, size, mask)
      placeFormatInfo(candidate, size, mask)
      val penalty = computePenalty(candidate, size)
      if (penalty < bestPenalty) {
        bestPenalty = penalty
        bestGrid = candidate
      }
    }

    return QrMatrix(size, bestGrid ?: modules)
  }

  /**
   * Renders a crisp, integer-scaled Android [Bitmap] with pure white background,
   * pure black modules, and at least a 4-module quiet zone for reliable scanning.
   */
  fun renderBitmap(
    text: String,
    targetPixelSize: Int = 720,
    quietZoneModules: Int = DEFAULT_QUIET_ZONE_MODULES,
  ): Bitmap {
    require(text.isNotBlank()) { "QR payload is empty." }
    val matrix = generate(text)
    val qz = quietZoneModules.coerceAtLeast(DEFAULT_QUIET_ZONE_MODULES)
    val totalModules = matrix.size + qz * 2
    val scale = (targetPixelSize / totalModules).coerceAtLeast(1)
    val dim = totalModules * scale
    val pixels = IntArray(dim * dim) { Color.WHITE }

    for (r in 0 until matrix.size) {
      val pyStart = (r + qz) * scale
      for (c in 0 until matrix.size) {
        if (!matrix.modules[r][c]) continue
        val pxStart = (c + qz) * scale
        for (dy in 0 until scale) {
          val rowOffset = (pyStart + dy) * dim
          for (dx in 0 until scale) {
            pixels[rowOffset + pxStart + dx] = Color.BLACK
          }
        }
      }
    }
    return Bitmap.createBitmap(pixels, dim, dim, Bitmap.Config.ARGB_8888)
  }

  /**
   * Encodes a scannable QR code as a `data:image/png;base64,...` URI suitable
   * for rendering on any browser (including legacy iPad 2 Safari).
   */
  fun renderPngDataUrl(
    text: String,
    targetPixelSize: Int = 512,
    quietZoneModules: Int = DEFAULT_QUIET_ZONE_MODULES,
  ): String {
    val bmp = renderBitmap(text, targetPixelSize, quietZoneModules)
    return try {
      val out = ByteArrayOutputStream()
      check(bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) { "PNG compression failed." }
      val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
      "data:image/png;base64,$b64"
    } finally {
      bmp.recycle()
    }
  }

  private fun appendBits(out: MutableList<Int>, value: Int, bitCount: Int) {
    for (i in (bitCount - 1) downTo 0) {
      out.add((value ushr i) and 1)
    }
  }

  private fun gfMul(a: Int, b: Int): Int {
    if (a == 0 || b == 0) return 0
    return GF_EXP[GF_LOG[a] + GF_LOG[b]]
  }

  private fun computeReedSolomon(data: IntArray, ecCount: Int): IntArray {
    var gen = intArrayOf(1)
    for (i in 0 until ecCount) {
      val next = IntArray(gen.size + 1)
      val factor = GF_EXP[i]
      for (j in gen.indices) {
        next[j] = next[j] xor gen[j]
        next[j + 1] = next[j + 1] xor gfMul(gen[j], factor)
      }
      gen = next
    }

    val rem = IntArray(ecCount)
    for (b in data) {
      val lead = b xor rem[0]
      System.arraycopy(rem, 1, rem, 0, ecCount - 1)
      rem[ecCount - 1] = 0
      for (j in 0 until ecCount) {
        rem[j] = rem[j] xor gfMul(gen[j + 1], lead)
      }
    }
    return rem
  }

  private fun placeFinder(
    modules: Array<BooleanArray>,
    reserved: Array<BooleanArray>,
    topRow: Int,
    leftCol: Int,
  ) {
    val size = modules.size
    for (dr in -1..7) {
      for (dc in -1..7) {
        val r = topRow + dr
        val c = leftCol + dc
        if (r !in 0 until size || c !in 0 until size) continue
        val isDark =
          dr in 0..6 &&
            dc in 0..6 &&
            (dr == 0 || dr == 6 || dc == 0 || dc == 6 || (dr in 2..4 && dc in 2..4))
        modules[r][c] = isDark
        reserved[r][c] = true
      }
    }
  }

  private fun placeTimingPatterns(
    modules: Array<BooleanArray>,
    reserved: Array<BooleanArray>,
    size: Int,
  ) {
    for (i in 8 until size - 8) {
      val dark = (i % 2 == 0)
      if (!reserved[6][i]) {
        modules[6][i] = dark
        reserved[6][i] = true
      }
      if (!reserved[i][6]) {
        modules[i][6] = dark
        reserved[i][6] = true
      }
    }
  }

  private fun placeAlignment(
    modules: Array<BooleanArray>,
    reserved: Array<BooleanArray>,
    positions: IntArray,
  ) {
    for (rCenter in positions) {
      for (cCenter in positions) {
        if (reserved[rCenter][cCenter]) continue
        for (dr in -2..2) {
          for (dc in -2..2) {
            val r = rCenter + dr
            val c = cCenter + dc
            val dark = max(abs(dr), abs(dc)) != 1
            modules[r][c] = dark
            reserved[r][c] = true
          }
        }
      }
    }
  }

  private fun reserveFormatInfo(reserved: Array<BooleanArray>, size: Int) {
    for (i in 0..8) {
      if (i != 6) {
        reserved[8][i] = true
        reserved[i][8] = true
      }
    }
    for (i in 0..7) {
      reserved[8][size - 1 - i] = true
      reserved[size - 1 - i][8] = true
    }
  }

  private fun placeVersionInfo(
    modules: Array<BooleanArray>,
    reserved: Array<BooleanArray>,
    size: Int,
    version: Int,
  ) {
    // 18-bit BCH(18,6) version info using generator polynomial 0x1F25
    var rem = version shl 12
    val poly = 0x1F25
    for (i in 17 downTo 12) {
      if ((rem and (1 shl i)) != 0) {
        rem = rem xor (poly shl (i - 12))
      }
    }
    val bits = (version shl 12) or rem
    for (i in 0 until 18) {
      val dark = ((bits ushr i) and 1) == 1
      val a = size - 11 + (i % 3)
      val b = i / 3
      modules[a][b] = dark
      reserved[a][b] = true
      modules[b][a] = dark
      reserved[b][a] = true
    }
  }

  private fun applyMask(
    modules: Array<BooleanArray>,
    reserved: Array<BooleanArray>,
    size: Int,
    mask: Int,
  ) {
    for (r in 0 until size) {
      for (c in 0 until size) {
        if (reserved[r][c]) continue
        val invert =
          when (mask) {
            0 -> (r + c) % 2 == 0
            1 -> r % 2 == 0
            2 -> c % 3 == 0
            3 -> (r + c) % 3 == 0
            4 -> ((r / 2) + (c / 3)) % 2 == 0
            5 -> ((r * c) % 2) + ((r * c) % 3) == 0
            6 -> (((r * c) % 2) + ((r * c) % 3)) % 2 == 0
            7 -> (((r + c) % 2) + ((r * c) % 3)) % 2 == 0
            else -> false
          }
        if (invert) modules[r][c] = !modules[r][c]
      }
    }
  }

  private fun placeFormatInfo(modules: Array<BooleanArray>, size: Int, mask: Int) {
    // EC Level L = 01
    val data = (0b01 shl 3) or (mask and 0x7)
    var rem = data shl 10
    val poly = 0b10100110111
    for (i in 14 downTo 10) {
      if ((rem and (1 shl i)) != 0) {
        rem = rem xor (poly shl (i - 10))
      }
    }
    val bits = ((data shl 10) or rem) xor 0b101010000010010

    for (i in 0..5) {
      val bit = ((bits ushr i) and 1) == 1
      modules[8][i] = bit
      modules[size - 1 - i][8] = bit
    }
    modules[8][7] = ((bits ushr 6) and 1) == 1
    modules[size - 7][8] = ((bits ushr 6) and 1) == 1
    modules[8][8] = ((bits ushr 7) and 1) == 1
    modules[8][size - 8] = ((bits ushr 7) and 1) == 1
    modules[7][8] = ((bits ushr 8) and 1) == 1
    modules[8][size - 7] = ((bits ushr 8) and 1) == 1
    for (i in 9..14) {
      val bit = ((bits ushr i) and 1) == 1
      modules[14 - i][8] = bit
      modules[8][size - 15 + i] = bit
    }
  }

  private fun computePenalty(modules: Array<BooleanArray>, size: Int): Int {
    var penalty = 0
    for (r in 0 until size) {
      var run = 1
      for (c in 1 until size) {
        if (modules[r][c] == modules[r][c - 1]) {
          run++
        } else {
          if (run >= 5) penalty += 3 + (run - 5)
          run = 1
        }
      }
      if (run >= 5) penalty += 3 + (run - 5)
    }
    for (c in 0 until size) {
      var run = 1
      for (r in 1 until size) {
        if (modules[r][c] == modules[r - 1][c]) {
          run++
        } else {
          if (run >= 5) penalty += 3 + (run - 5)
          run = 1
        }
      }
      if (run >= 5) penalty += 3 + (run - 5)
    }
    for (r in 0 until size - 1) {
      for (c in 0 until size - 1) {
        val v = modules[r][c]
        if (modules[r][c + 1] == v && modules[r + 1][c] == v && modules[r + 1][c + 1] == v) {
          penalty += 3
        }
      }
    }
    return penalty
  }
}
