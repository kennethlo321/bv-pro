package dev.frost819.newbv.biliapi.repositories

import dev.frost819.newbv.biliapi.util.BiliText
import dev.frost819.newbv.biliapi.entity.ApiType
import dev.frost819.newbv.biliapi.entity.user.ToViewData
import dev.frost819.newbv.biliapi.http.BiliHttpApi

class ToViewRepository(
    private val authRepository: AuthRepository,
) {
    private fun requireCsrf(): String =
        authRepository.biliJct?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("bili_jct is empty")

    private fun requireAccessToken(): String =
        authRepository.accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("access_token is empty")

    suspend fun getToView(
        cursor: Long,
        preferApiType: ApiType,
    ): ToViewData =
        when (preferApiType) {
            ApiType.Web -> {
                val data =
                    BiliHttpApi
                        .getToView(
                            // viewAt = cursor,
                        ).getResponseData()
                ToViewData.fromToViewResponse(data)
            }

            ApiType.App -> {
                val data =
                    BiliHttpApi
                        .getToView(
                            accessKey = requireAccessToken(),
                        ).getResponseData()
                ToViewData.fromToViewResponse(data)
            }
        }

    suspend fun addToView(
        aid: Long,
        bvid: String? = null,
        preferApiType: ApiType,
    ) {
        val (success, message) =
            when (preferApiType) {
                ApiType.Web ->
                    BiliHttpApi.addToView(avid = aid, bvid = bvid, csrf = requireCsrf())
                ApiType.App ->
                    BiliHttpApi.addToViewWithAccessKey(
                        avid = aid,
                        bvid = bvid,
                        accessKey = requireAccessToken(),
                    )
            }
        if (!success) throw Exception(BiliText.format(BiliText.Key.AddToViewFailed, message))
    }

    suspend fun delToView(
        aid: Long,
        viewed: Boolean = false,
        preferApiType: ApiType,
    ) {
        val (success, message) =
            when (preferApiType) {
                ApiType.Web ->
                    BiliHttpApi.delToView(viewed = viewed, avid = aid, csrf = requireCsrf())
                ApiType.App ->
                    BiliHttpApi.delToViewWithAccessKey(
                        viewed = viewed,
                        avid = aid,
                        accessKey = requireAccessToken(),
                    )
            }
        if (!success) throw Exception(BiliText.format(BiliText.Key.DeleteToViewFailed, message))
    }
}
