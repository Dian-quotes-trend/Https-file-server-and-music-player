package com.example

import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin QR Code generator (Byte mode, Error Correction Level L, Versions 1..4)
 * supporting payloads up to 78 UTF-8 bytes (ideal for local LAN URLs like http://192.168.1.50:8080).
 */
object QrCodeGenerator {

  data class QrMatrix(val size: Int, val modules: Array<BooleanArray>)

  private data class VersionSpec(
    val version: Int,
    val size: Int,
    val dataCodewords: Int,
    val ecCodewords: Int,
    val alignmentPos: IntArray,
  )

  private val SPECS =
    listOf(
      VersionSpec(1, 21, 19, 7, intArrayOf()),
      VersionSpec(2, 25, 34, 10, intArrayOf(6, 18)),
      VersionSpec(3, 29, 55, 15, intArrayOf(6, 22)),
      VersionSpec(4, 33, 80, 20, intArrayOf(6, 26)),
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

  fun generate(text: String): QrMatrix {
    val payload = text.toByteArray(StandardCharsets.UTF_8)
    val spec =
      SPECS.firstOrNull { payload.size <= it.dataCodewords - 2 } ?: SPECS.last()
    val maxBytes = spec.dataCodewords - 2
    val bytes = if (payload.size <= maxBytes) payload else payload.copyOf(maxBytes)

    // Encode Byte mode bit stream
    val bits = ArrayList<Int>(spec.dataCodewords * 8)
    appendBits(bits, 0b0100, 4) // Byte mode indicator
    appendBits(bits, bytes.size, 8) // Char count (8 bits for V1..V9)
    for (b in bytes) {
      appendBits(bits, b.toInt() and 0xFF, 8)
    }

    val totalDataBits = spec.dataCodewords * 8
    val terminatorLen = minOf(4, totalDataBits - bits.size)
    repeat(terminatorLen) { bits.add(0) }
    while (bits.size % 8 != 0) {
      bits.add(0)
    }

    val dataCodewords = IntArray(spec.dataCodewords)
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

    val ecCodewords = computeReedSolomon(dataCodewords, spec.ecCodewords)
    val finalBits = ArrayList<Int>((dataCodewords.size + ecCodewords.size) * 8 + 7)
    for (cw in dataCodewords) appendBits(finalBits, cw, 8)
    for (cw in ecCodewords) appendBits(finalBits, cw, 8)
    // Remainder bits (V2-V4 need 7 remainder bits)
    if (spec.version in 2..4) {
      repeat(7) { finalBits.add(0) }
    }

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
    var bestMask = 0
    var bestPenalty = Int.MAX_VALUE
    var bestGrid: Array<BooleanArray>? = null

    for (mask in 0 until 8) {
      val candidate = Array(size) { r -> modules[r].clone() }
      applyMask(candidate, reserved, size, mask)
      placeFormatInfo(candidate, size, mask)
      val penalty = computePenalty(candidate, size)
      if (penalty < bestPenalty) {
        bestPenalty = penalty
        bestMask = mask
        bestGrid = candidate
      }
    }

    return QrMatrix(size, bestGrid ?: modules)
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
            val dark = kotlin.math.max(kotlin.math.abs(dr), kotlin.math.abs(dc)) != 1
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
    // Rule 1: 5+ consecutive same-color modules in row/col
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
    // Rule 2: 2x2 blocks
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
