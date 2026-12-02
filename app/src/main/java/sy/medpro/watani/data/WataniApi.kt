package sy.medpro.watani.data

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Streaming
import retrofit2.http.Url

interface WataniApi {
    @GET("manifest.json")
    suspend fun getManifest(): Response<ManifestResponse>

    @Streaming
    @GET
    suspend fun downloadFile(@Url fileUrl: String): Response<ResponseBody>

    companion object {
        // 1.2.70 C8: derived from the single host source.
        const val BASE_URL = AppEndpoints.CONTENT_V1_URL
    }
}
