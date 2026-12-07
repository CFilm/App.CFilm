package com.example.peliselprimazo.shared.network

import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.json.JsonArray

class KtorTranslationApi(
    private val client: HttpClient = KtorClientFactory.createHttpClient()
) {
    private val baseUrl = "https://translate.googleapis.com/"

    suspend fun translateText(
        clientType: String = "gtx",
        sourceLang: String = "auto",
        targetLang: String = "es",
        dataType: String = "t",
        text: String
    ): JsonArray {
        return client.get("${baseUrl}translate_a/single") {
            parameter("client", clientType)
            parameter("sl", sourceLang)
            parameter("tl", targetLang)
            parameter("dt", dataType)
            parameter("q", text)
        }.body()
    }
}
