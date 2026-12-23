package dev.frost819.newbv.biliapi.entity.video

import dev.frost819.newbv.biliapi.http.BiliHttpApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.DataInputStream

/**
 * 拖动进度时的缩略图。
 *
 * @property times 每张缩略图对应的时间（秒）
 * @property images 各张大图的地址；一张大图含 [imageCountX] × [imageCountY] 个缩略图，用到时才下载
 */
data class VideoShot(
    val times: List<UShort>,
    val images: List<String>,
    val imageCountX: Int,
    val imageCountY: Int,
    val imageWidth: Int,
    val imageHeight: Int,
) {
    companion object {
        suspend fun fromVideoShot(videoShot: dev.frost819.newbv.biliapi.http.entity.video.VideoShot): VideoShot? =
            withContext(Dispatchers.IO) {
                val timeBinary =
                    runCatching {
                        BiliHttpApi.download(
                            videoShot.pvData ?: throw IllegalStateException("pvData is null"),
                        )
                    }.onFailure {
                        println("download video shot times binary failed: ${it.stackTraceToString()}")
                        return@withContext null
                    }.getOrNull()

                val times = mutableListOf<UShort>()
                runCatching {
                    DataInputStream(ByteArrayInputStream(timeBinary)).use {
                        // if has next
                        while (it.available() > 0) {
                            times.add(it.readUnsignedShort().toUShort())
                        }
                    }
                }.onFailure {
                    println("parse video shot times binary failed: ${it.stackTraceToString()}")
                    return@withContext null
                }

                return@withContext VideoShot(
                    times = times.drop(1),
                    images = videoShot.image,
                    imageCountX = videoShot.imgXLen,
                    imageCountY = videoShot.imgYLen,
                    imageWidth = videoShot.imgXSize,
                    imageHeight = videoShot.imgYSize,
                )
            }
    }
}
