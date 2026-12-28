package com.example.lanfilebox

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

object ThumbnailManager {

  private const val THUMB_DIR_NAME = "thumbnails"
  private const val TARGET_MAX_PX = 220
  private const val JPEG_QUALITY = 80
  private const val MAX_CACHE_FILES = 500
  private const val MAX_CACHE_BYTES = 32L * 1024L * 1024L
  private const val MAX_DECODE_SOURCE_BYTES = 48L * 1024L * 1024L

  private val cacheWriteCounter = AtomicInteger(0)
  private val cacheLock = Any()

  enum class MediaThumbType {
    IMAGE,
    VIDEO,
    AUDIO,
    NONE,
  }

  data class CacheStats(val fileCount: Int, val totalBytes: Long)

  fun classifyMediaType(fileName: String): MediaThumbType {
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
    return when (ext) {
      "jpg", "jpeg", "png", "gif", "bmp", "webp", "heic", "heif", "avif" -> MediaThumbType.IMAGE
      "mp4", "m4v", "mov", "mkv", "webm", "3gp", "avi" -> MediaThumbType.VIDEO
      "mp3", "m4a", "aac", "flac", "ogg", "wav", "opus" -> MediaThumbType.AUDIO
      else -> MediaThumbType.NONE
    }
  }

  fun getThumbnailBytes(file: File, cacheBaseDir: File): ByteArray? {
    if (!file.exists() || !file.isFile) return null
    val mediaType = classifyMediaType(file.name)
    if (mediaType == MediaThumbType.NONE) return null

    val thumbDir = File(cacheBaseDir, THUMB_DIR_NAME).apply { mkdirs() }
    val key = buildCacheKey(file)
    val cachedJpg = File(thumbDir, "$key.jpg")
    val emptyMarker = File(thumbDir, "$key.none")

    synchronized(cacheLock) {
      if (cachedJpg.exists() && cachedJpg.length() > 0L) {
        runCatching { cachedJpg.setLastModified(System.currentTimeMillis()) }
        return runCatching { cachedJpg.readBytes() }.getOrNull()
      }
      if (emptyMarker.exists()) {
        return null
      }
    }

    val generated =
      when (mediaType) {
        MediaThumbType.IMAGE -> extractImageThumbnail(file)
        MediaThumbType.VIDEO -> extractVideoThumbnail(file)
        MediaThumbType.AUDIO -> extractAudioArtwork(file)
        MediaThumbType.NONE -> null
      }

    synchronized(cacheLock) {
      if (generated != null && generated.isNotEmpty()) {
        runCatching {
          val tmp = File(thumbDir, "$key.tmp")
          tmp.writeBytes(generated)
          if (!tmp.renameTo(cachedJpg)) {
            cachedJpg.writeBytes(generated)
            tmp.delete()
          }
          if (emptyMarker.exists()) emptyMarker.delete()
        }
      } else {
        runCatching {
          if (!emptyMarker.exists()) emptyMarker.createNewFile()
        }
      }
      if (cacheWriteCounter.incrementAndGet() % 20 == 0) {
        pruneCacheLocked(thumbDir)
      }
    }

    return generated
  }

  fun getCacheStats(cacheBaseDir: File): CacheStats {
    val thumbDir = File(cacheBaseDir, THUMB_DIR_NAME)
    if (!thumbDir.exists() || !thumbDir.isDirectory) return CacheStats(0, 0L)
    val files = thumbDir.listFiles() ?: return CacheStats(0, 0L)
    var count = 0
    var bytes = 0L
    for (f in files) {
      if (f.isFile && f.name.endsWith(".jpg")) {
        count++
        bytes += f.length()
      }
    }
    return CacheStats(count, bytes)
  }

  fun clearCache(cacheBaseDir: File) {
    val thumbDir = File(cacheBaseDir, THUMB_DIR_NAME)
    synchronized(cacheLock) {
      if (thumbDir.exists()) {
        thumbDir.listFiles()?.forEach { runCatching { it.delete() } }
      }
    }
  }

  /**
   * Trims cached thumbnails and negative markers under low-memory pressure down to 50% capacity.
   */
  fun trimForMemoryPressure(cacheBaseDir: File) {
    val thumbDir = File(cacheBaseDir, THUMB_DIR_NAME)
    if (!thumbDir.exists() || !thumbDir.isDirectory) return
    synchronized(cacheLock) {
      val files = thumbDir.listFiles() ?: return
      val remaining = ArrayList<File>(files.size)
      for (f in files) {
        if (f.name.endsWith(".none") || f.name.endsWith(".tmp")) {
          runCatching { f.delete() }
        } else {
          remaining.add(f)
        }
      }
      val targetFiles = MAX_CACHE_FILES / 2
      val targetBytes = MAX_CACHE_BYTES / 2L
      var count = remaining.size
      var totalBytes = remaining.sumOf { it.length() }
      if (count <= targetFiles && totalBytes <= targetBytes) return
      val sorted = remaining.sortedBy { it.lastModified() }
      for (f in sorted) {
        if (count <= targetFiles && totalBytes <= targetBytes) break
        val len = f.length()
        if (runCatching { f.delete() }.getOrDefault(false)) {
          count--
          totalBytes = (totalBytes - len).coerceAtLeast(0L)
        }
      }
    }
  }

  private fun extractImageThumbnail(file: File): ByteArray? {
    if (file.length() <= 0L || file.length() > MAX_DECODE_SOURCE_BYTES) return null
    var rawBitmap: Bitmap? = null
    var rotatedBitmap: Bitmap? = null
    var scaledBitmap: Bitmap? = null
    return try {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(file.absolutePath, bounds)
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

      val sample = calculateInSampleSize(bounds.outWidth, bounds.outHeight, TARGET_MAX_PX, TARGET_MAX_PX)
      val mime = bounds.outMimeType?.lowercase(Locale.US).orEmpty()
      val needsAlpha = mime == "image/png" || mime == "image/webp" || mime == "image/gif"
      val decodeOpts =
        BitmapFactory.Options().apply {
          inSampleSize = sample
          inPreferredConfig = if (needsAlpha) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
        }
      rawBitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null

      val oriented = applyExifOrientation(file, rawBitmap)
      if (oriented !== rawBitmap) {
        rotatedBitmap = oriented
      }
      scaledBitmap = scaleToMaxDimension(oriented, TARGET_MAX_PX)
      encodeJpeg(scaledBitmap)
    } catch (_: Throwable) {
      null
    } finally {
      if (scaledBitmap != null && scaledBitmap !== rotatedBitmap && scaledBitmap !== rawBitmap) {
        scaledBitmap.recycle()
      }
      if (rotatedBitmap != null && rotatedBitmap !== rawBitmap) {
        rotatedBitmap.recycle()
      }
      rawBitmap?.recycle()
    }
  }

  private fun extractVideoThumbnail(file: File): ByteArray? {
    if (file.length() <= 0L) return null
    val retriever = MediaMetadataRetriever()
    var frame: Bitmap? = null
    var scaled: Bitmap? = null
    return try {
      retriever.setDataSource(file.absolutePath)
      frame =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
          retriever.getScaledFrameAtTime(
            1_000_000L,
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            TARGET_MAX_PX,
            TARGET_MAX_PX,
          )
            ?: retriever.getScaledFrameAtTime(
              0L,
              MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
              TARGET_MAX_PX,
              TARGET_MAX_PX,
            )
        } else {
          retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }

      if (frame == null) {
        val art = retriever.embeddedPicture
        if (art != null && art.isNotEmpty()) {
          return decodeCompressedByteArray(art)
        }
        return null
      }

      scaled = scaleToMaxDimension(frame, TARGET_MAX_PX)
      encodeJpeg(scaled)
    } catch (_: Throwable) {
      null
    } finally {
      if (scaled != null && scaled !== frame) scaled.recycle()
      frame?.recycle()
      runCatching { retriever.release() }
    }
  }

  private fun extractAudioArtwork(file: File): ByteArray? {
    if (file.length() <= 0L) return null
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(file.absolutePath)
      val art = retriever.embeddedPicture ?: return null
      if (art.isEmpty()) return null
      decodeCompressedByteArray(art)
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun decodeCompressedByteArray(data: ByteArray): ByteArray? {
    var decoded: Bitmap? = null
    var scaled: Bitmap? = null
    return try {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

      val mime = bounds.outMimeType?.lowercase(Locale.US).orEmpty()
      val needsAlpha = mime == "image/png" || mime == "image/webp" || mime == "image/gif"
      val opts =
        BitmapFactory.Options().apply {
          inSampleSize =
            calculateInSampleSize(bounds.outWidth, bounds.outHeight, TARGET_MAX_PX, TARGET_MAX_PX)
          inPreferredConfig = if (needsAlpha) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
        }
      decoded = BitmapFactory.decodeByteArray(data, 0, data.size, opts) ?: return null
      scaled = scaleToMaxDimension(decoded, TARGET_MAX_PX)
      encodeJpeg(scaled)
    } catch (_: Throwable) {
      null
    } finally {
      if (scaled != null && scaled !== decoded) scaled.recycle()
      decoded?.recycle()
    }
  }

  private fun applyExifOrientation(file: File, bitmap: Bitmap): Bitmap {
    val ext = file.name.substringAfterLast('.', "").lowercase(Locale.US)
    if (ext != "jpg" && ext != "jpeg") return bitmap
    val orientation =
      runCatching {
        ExifInterface(file.absolutePath)
          .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
      }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.postRotate(90f)
        matrix.preScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.postRotate(270f)
        matrix.preScale(-1f, 1f)
      }
      else -> return bitmap
    }

    return runCatching {
      Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }.getOrDefault(bitmap)
  }

  private fun scaleToMaxDimension(bitmap: Bitmap, maxDim: Int): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= maxDim && h <= maxDim) return bitmap
    val scale =
      if (w >= h) maxDim.toFloat() / w.toFloat()
      else maxDim.toFloat() / h.toFloat()
    val targetW = (w * scale).toInt().coerceAtLeast(1)
    val targetH = (h * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
  }

  private fun encodeJpeg(bitmap: Bitmap): ByteArray {
    val baos = ByteArrayOutputStream(8 * 1024)
    bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
    return baos.toByteArray()
  }

  private fun calculateInSampleSize(
    rawWidth: Int,
    rawHeight: Int,
    reqWidth: Int,
    reqHeight: Int,
  ): Int {
    var inSampleSize = 1
    if (rawHeight > reqHeight || rawWidth > reqWidth) {
      val halfHeight = rawHeight / 2
      val halfWidth = rawWidth / 2
      while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
        inSampleSize *= 2
      }
    }
    return inSampleSize.coerceAtLeast(1)
  }

  private fun buildCacheKey(file: File): String {
    val raw = "${file.canonicalPath}|${file.length()}|${file.lastModified()}|v1"
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    val sb = StringBuilder(digest.size * 2)
    for (b in digest) {
      sb.append(String.format(Locale.US, "%02x", b.toInt() and 0xFF))
    }
    return sb.toString()
  }

  private fun pruneCacheLocked(thumbDir: File) {
    val files = thumbDir.listFiles() ?: return
    if (files.size <= MAX_CACHE_FILES) {
      val total = files.sumOf { it.length() }
      if (total <= MAX_CACHE_BYTES) return
    }
    val sorted = files.sortedBy { it.lastModified() }
    var count = sorted.size
    var totalBytes = sorted.sumOf { it.length() }
    for (f in sorted) {
      if (count <= (MAX_CACHE_FILES * 3 / 4) && totalBytes <= (MAX_CACHE_BYTES * 3L / 4L)) {
        break
      }
      val len = f.length()
      if (f.delete()) {
        count--
        totalBytes = (totalBytes - len).coerceAtLeast(0L)
      }
    }
  }
}
