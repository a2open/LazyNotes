package com.lazynotes.android.ui.image

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.platform.app.InstrumentationRegistry
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.lazynotes.android.ui.component.UserAvatar
import com.lazynotes.android.ui.theme.LazyNotesTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AppImageCacheTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    // 验证全局图片配置同时开启内存与磁盘缓存、按目标尺寸降采样，且远程 URL 剥离签名参数生成稳定缓存键。
    @Test
    fun imageLoaderEnablesMemoryAndDiskCacheAndNormalizesSignedUrls() = runBlocking {
        assertEquals(
            "https://cos.example/avatars/u-1/a.jpg",
            AppImageCache.stableCacheKey("https://cos.example/avatars/u-1/a.jpg?sign=AAA&t=100"),
        )
        assertEquals(
            "https://cos.example/avatars/u-1/a.jpg",
            AppImageCache.stableCacheKey("https://cos.example/avatars/u-1/a.jpg?sign=BBB&t=200#frag"),
        )
        assertNull(AppImageCache.stableCacheKey("/cache/avatars/local.jpg"))

        val loader = AppImageCache.createImageLoader(context)
        assertNotNull(loader.diskCache)
        assertNotNull(loader.memoryCache)

        val file = File.createTempFile("avatar_cache_test_", ".png", context.cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

            val request = ImageRequest.Builder(context)
                .data(file)
                .size(96, 96)
                .build()
            val result = loader.execute(request)
            assertTrue(result is SuccessResult)
            val success = result as SuccessResult
            assertTrue(success.image.width <= 96 && success.image.height <= 96)
            assertTrue(checkNotNull(loader.memoryCache).size > 0L)
        } finally {
            loader.shutdown()
            file.delete()
        }
    }

    // 验证 UserAvatar 在空路径、缺失文件与真实本地文件三种场景下均正常渲染并保持无障碍语义。
    @Test
    fun userAvatarHandlesNullMissingAndValidLocalFile() {
        val validFile = File.createTempFile("avatar_ui_test_", ".png", context.cacheDir)
        val missingPath = File(context.cacheDir, "non_existent_avatar.jpg").absolutePath
        try {
            val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
            validFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

            compose.setContent {
                LazyNotesTheme {
                    UserAvatar(avatarPath = null, contentDescription = "空头像")
                    UserAvatar(avatarPath = missingPath, contentDescription = "缺失头像")
                    UserAvatar(avatarPath = validFile.absolutePath, contentDescription = "本地头像")
                }
            }

            compose.onNodeWithContentDescription("空头像").assertIsDisplayed()
            compose.onNodeWithContentDescription("缺失头像").assertIsDisplayed()
            compose.onNodeWithContentDescription("本地头像").assertIsDisplayed()
        } finally {
            validFile.delete()
        }
    }
}
