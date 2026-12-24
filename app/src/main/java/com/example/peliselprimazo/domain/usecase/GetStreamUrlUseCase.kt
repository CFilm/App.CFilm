package com.cfilm.app.domain.usecase

import com.cfilm.app.data.extractor.StreamExtractorFactory
import com.cfilm.app.domain.repository.MovieRepository
import javax.inject.Inject

data class StreamResult(
    val url: String?,
    val headers: Map<String, String> = emptyMap()
)

class GetStreamUrlUseCase @Inject constructor(
    private val repository: MovieRepository,
    private val extractorFactory: StreamExtractorFactory
) {
    suspend operator fun invoke(serverName: String, fileId: String, serverIndex: Int = 1): StreamResult {
        val extractor = extractorFactory.getExtractor(serverName)
        val url = extractor.extract(fileId, repository, serverIndex)
        val headers = extractor.getHeaders(fileId)
        return StreamResult(url, headers)
    }

    suspend fun getFreshUrl(serverName: String, fileId: String, serverIndex: Int = 1): StreamResult {
        val extractor = extractorFactory.getExtractor(serverName)
        val url = repository.getFreshDownloadUrl(serverIndex, fileId)
        val headers = extractor.getHeaders(fileId)
        return StreamResult(url, headers)
    }
}
