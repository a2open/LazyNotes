package com.lazynotes.android.feature.profile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AvatarCacheTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    // 使用应用私有测试图片，验证缩略图尺寸、比例与损坏图片的失败路径。
    @Test
    fun thumbnailPreservesAspectRatioAndRejectsInvalidData() {
        val source = File.createTempFile("photo_", ".png", context.cacheDir)
        try {
            val image = Bitmap.createBitmap(2048, 1024, Bitmap.Config.ARGB_8888)
            source.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = Uri.fromFile(source)
            val output = File(checkNotNull(cacheAvatarThumbnail(context, uri)))
            try {
                val thumbnail = BitmapFactory.decodeFile(output.path)
                assertEquals(512, thumbnail.width)
                assertEquals(256, thumbnail.height)
            } finally {
                output.delete()
            }
            source.writeText("invalid")
            assertNull(cacheAvatarThumbnail(context, uri))
        } finally {
            source.delete()
        }
    }
}
