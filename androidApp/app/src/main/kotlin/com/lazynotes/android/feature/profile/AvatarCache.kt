package com.lazynotes.android.feature.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.File

// 兼顾高密度屏幕和头像裁切，避免首页和个人主页分别解码相册原图。
private const val MAX_EDGE = 512

/** 在 IO 线程生成应用私有缩略图，读写失败返回空值。 */
internal fun cacheAvatarThumbnail(context: Context, uri: Uri): String? {
    val resolver = context.contentResolver
    val dir = File(context.cacheDir, "avatars")
    var output: File? = null
    return try {
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(
                ImageDecoder.createSource(
                    resolver,
                    uri
                )
            ) { decoder, info, _ ->
                val size = info.size
                val scale = MAX_EDGE.toFloat() / maxOf(size.width, size.height)
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (size.width * scale).toInt().coerceAtLeast(1),
                        (size.height * scale).toInt().coerceAtLeast(1),
                    )
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            // Android 8 没有 ImageDecoder，先读尺寸，再按二次幂采样。
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            options.inJustDecodeBounds = false
            while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > MAX_EDGE) {
                options.inSampleSize *= 2
            }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return null
        }
        dir.mkdirs()
        output = File.createTempFile("avatar_", ".jpg", dir)
        output.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
        output.absolutePath
    } catch (_: Exception) {
        output?.delete()
        null
    }
}
