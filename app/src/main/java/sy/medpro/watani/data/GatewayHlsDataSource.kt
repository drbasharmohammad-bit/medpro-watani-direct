package sy.medpro.watani.data

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InputStream

/**
 * Phase-3 hardening (Nov 2026) — gateway streaming source for the video
 * library (design §6 step ب/د).
 *
 * Every HTTP(S) request the player makes while STREAMING a library item
 * (master playlist, variant playlists, segments, subtitle side-car) is
 * rebuilt through the single switch point
 * [WorkerActivationApi.contentRequestForUrl]: a Pages URL under a
 * restricted prefix (`library/` included since phase 3) becomes a
 * gateway request carrying the activation token, exactly like a
 * download. Relative references inside the streamed master playlist
 * resolve against the original Pages URL, so each subsequent request
 * arrives here with its own absolute Pages URL and is switched
 * individually — no direct fetch from the public origin remains.
 *
 * This is the design's accepted first-version shape (§6.ب.5): full
 * token verification per request. If the gateway later ships signed
 * HLS sessions, only this class changes.
 *
 * Non-HTTP URIs are delegated to the fallback factory (file:// temps
 * and the like), mirroring [EncryptedHlsDataSource].
 */
@UnstableApi
// Catch convention: T12 documented keep — every catch immediately rethrows as IOException(…, e) per the ExoPlayer contract.
@Suppress("TooGenericExceptionCaught")
class GatewayHlsDataSource(
    private val context: Context,
    private val fallbackFactory: DataSource.Factory? = null
) : BaseDataSource(/* isNetwork = */ true) {

    private var fallback: DataSource? = null
    private var dataSpec: DataSpec? = null
    private var response: Response? = null
    private var inputStream: InputStream? = null
    private var bytesRemaining: Long = 0L
    private var bytesRead: Long = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        if (uri.scheme != "http" && uri.scheme != "https") {
            return openFallback(dataSpec)
        }
        transferInitializing(dataSpec)
        this.dataSpec = dataSpec
        val resp = executeGatewayRequest(dataSpec, uri)
        val body = resp.body ?: run {
            resp.close()
            throw IOException("Empty gateway response")
        }
        response = resp
        val stream: InputStream = body.byteStream()
        val contentLength = skipToPosition(stream, body.contentLength(), dataSpec, resp.code)
        inputStream = stream
        bytesRemaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            contentLength >= 0 -> contentLength
            else -> C.LENGTH_UNSET.toLong()
        }
        bytesRead = 0L
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    /** Non-HTTP URIs delegate to the fallback factory, exactly as
     * [open] did inline before the extraction. */
    private fun openFallback(dataSpec: DataSpec): Long {
        val fb = fallbackFactory?.createDataSource()
            ?: throw IOException("Unsupported URI scheme: ${dataSpec.uri.scheme}")
        fallback = fb
        transferInitializing(dataSpec)
        val len = fb.open(dataSpec)
        transferStarted(dataSpec)
        return len
    }

    /** Builds the gateway request for [dataSpec] (Range header when
     * resuming), executes it and applies the revocation / failure
     * handling; the caller owns the successful response. */
    private fun executeGatewayRequest(dataSpec: DataSpec, uri: Uri): Response {
        val builder = gatewayBaseRequest(context, uri).newBuilder()
        if (dataSpec.position > 0) {
            builder.header("Range", "bytes=${dataSpec.position}-")
        }
        val resp = executeGatewayCall(builder)
        checkGatewayResponse(context, resp)
        return resp
    }

    /** Executes the built gateway call; any transport failure
     * surfaces as [IOException]. */
    private fun executeGatewayCall(builder: Request.Builder): Response {
        return try {
            client.newCall(builder.build()).execute()
        } catch (e: Exception) {
            throw IOException("Gateway request failed", e)
        }
    }

    /** When the server ignored the Range header (HTTP 200 on a
     * resumed open), skip the stream to the requested position and
     * return the adjusted content length. */
    private fun skipToPosition(
        stream: InputStream,
        contentLength: Long,
        dataSpec: DataSpec,
        responseCode: Int
    ): Long {
        var adjusted = contentLength
        if (dataSpec.position > 0 && responseCode == HTTP_OK) {
            // Server ignored the Range header: skip to the position.
            var toSkip = dataSpec.position
            while (toSkip > 0) {
                val skipped = stream.skip(toSkip)
                if (skipped <= 0) break
                toSkip -= skipped
            }
            if (adjusted >= 0) adjusted -= dataSpec.position
        }
        return adjusted
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val fb = fallback
        return if (fb != null) {
            fb.read(buffer, offset, length)
        } else {
            readGateway(buffer, offset, length)
        }
    }

    /** The gateway-stream half of [read]; fallback delegation stays
     * in [read] itself. */
    private fun readGateway(buffer: ByteArray, offset: Int, length: Int): Int {
        val guard = when {
            length == 0 -> 0
            bytesRemaining == 0L -> C.RESULT_END_OF_INPUT
            else -> null
        }
        val stream = inputStream
        val read = if (guard != null) {
            guard
        } else if (stream == null) {
            throw IOException("DataSource not opened")
        } else {
            val toRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) length
                else minOf(length.toLong(), bytesRemaining).toInt()
            try {
                stream.read(buffer, offset, toRead)
            } catch (e: Exception) {
                throw IOException("Gateway read failed", e)
            }
        }
        if (read != -1 && guard == null) {
            bytesRead += read
            if (bytesRemaining != C.LENGTH_UNSET.toLong()) bytesRemaining -= read
            bytesTransferred(read)
        }
        return if (read == -1) C.RESULT_END_OF_INPUT else read
    }

    override fun getUri(): Uri? = fallback?.getUri() ?: dataSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        fallback?.responseHeaders
            ?: response?.headers?.toMultimap()
            ?: emptyMap()

    override fun close() {
        fallback?.let {
            it.close()
            fallback = null
            return
        }
        try {
            inputStream?.close()
        } catch (_: Exception) {
        }
        inputStream = null
        response?.close()
        response = null
        dataSpec = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    // Annotated directly (media3's own style — cf. DefaultDataSource
    // .Factory): with the marker only on the outer class, lint's
    // UnsafeOptInUsageError did not resolve the opt-in for usages of
    // this nested class (the 4 lintRelease errors on the merged
    // 1.2.8 tree); on the class itself it behaves like media3's.
    @UnstableApi
    class Factory(
        private val context: Context,
        private val fallbackFactory: DataSource.Factory? = null
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            GatewayHlsDataSource(context, fallbackFactory)
    }

    companion object {
        // Wave5-C4: named constants (values byte-identical).
        // The three response codes are internal (not private) so
        // the top-level checkGatewayResponse in this file can name
        // them through the companion.
        private const val HTTP_OK = 200
        internal const val HTTP_PARTIAL_CONTENT = 206
        internal const val HTTP_UNAUTHORIZED = 401
        internal const val HTTP_FORBIDDEN = 403

        // Same pinning + generous timeouts shape as the repository's
        // client: segment fetches on weak networks must not be cut by
        // a short read timeout.
        // D12/C7: the factory DOWNLOAD profile (same 30/60 shape).
        private val client: OkHttpClient =
            sy.medpro.watani.security.NetworkFactory.client(
                sy.medpro.watani.security.NetworkFactory.Profile.DOWNLOAD
            )
    }
}

/** The activation-gated base request for [uri]: an invalid
 * URL and a missing activation both fail as [IOException]
 * here, exactly as [GatewayHlsDataSource.executeGatewayRequest]
 * failed inline. Top-level (the class is at its function-count
 * gate): the context arrives as a parameter. */
private fun gatewayBaseRequest(context: Context, uri: Uri): Request {
    val baseRequest = try {
        WorkerActivationApi.contentRequestForUrl(context, uri.toString())
    } catch (e: IllegalArgumentException) {
        throw IOException("Invalid content URL", e)
    }
    return baseRequest
        ?: throw IOException("المكتبة تحتاج كود تفعيل — فعّل حسابك أولاً.")
}

/** The revocation / failure handling of a gateway response,
 * in [GatewayHlsDataSource.executeGatewayRequest]'s original
 * evaluation order. Top-level for the same reason as
 * [gatewayBaseRequest]. */
private fun checkGatewayResponse(context: Context, resp: Response) {
    if (
        resp.code == GatewayHlsDataSource.HTTP_UNAUTHORIZED ||
        resp.code == GatewayHlsDataSource.HTTP_FORBIDDEN
    ) {
        // M3, same as the download paths: proven revocation clears
        // the activation, wipes restricted downloads and prompts.
        resp.close()
        WorkerActivationApi.notifyActivationLost(context)
        throw IOException("انتهى التفعيل على هذا الجهاز — أعد إدخال كود التفعيل.")
    }
    if (!resp.isSuccessful && resp.code != GatewayHlsDataSource.HTTP_PARTIAL_CONTENT) {
        val code = resp.code
        resp.close()
        throw IOException("Gateway answered HTTP $code")
    }
}
