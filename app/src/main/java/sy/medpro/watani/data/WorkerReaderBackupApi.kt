package sy.medpro.watani.data

import com.google.firebase.auth.FirebaseUser
import org.json.JSONObject

/**
 * Reader-backup endpoints (1.2.75, P1-1) — PUT /v1/reader/backup +
 * GET /v1/reader/backup, the signed-in user's versioned reader
 * document (one per uid, whole-document LWW by updatedAt).
 *
 * C1 file-length split (1.2.75): these two endpoints lived on
 * [WorkerActivationApi] and pushed it over the 800-line cap enforced
 * by the verifyFileLength gate (which rides the detekt task, so the
 * detekt step could not pass). They move here verbatim;
 * [WorkerActivationApi] keeps one-line delegates so the public surface
 * — and every caller (PdfViewerEffects) — is unchanged. Transport goes
 * direct to [WorkerGatewayTransport]; the result type is still
 * [WorkerActivationApi.WorkerIdResult].
 */
// Catch convention: same T25 keep as WorkerActivationApi — a failed
// upload returns false (the caller keeps its local JSON) and a failed
// fetch returns null (the caller treats it as "nothing to restore");
// never crash on a bad payload.
@Suppress("TooGenericExceptionCaught")
object WorkerReaderBackupApi {

    /** HTTP 200 - the worker's success code for these endpoints. */
    private const val HTTP_OK: Int = 200

    // --- Reader backup endpoints (1.2.75, P1-1) ---
    // PUT /v1/reader/backup + GET /v1/reader/backup — signed-in
    // users only (no activation gate, like /v1/user/me). One
    // versioned document per uid, whole-document LWW by
    // updatedAt; the client uploads only when its local JSON
    // differs from the last uploaded one, and restores
    // ADDITIVELY (a remote book restores only when this device
    // has nothing for that book). Body shape mirrors the
    // logbook: { data: <BackupDoc object>, updatedAt: <ms> }.
    // PUT returns true only on 200 + ok:true.
    suspend fun putReaderBackup(user: FirebaseUser, json: String): Boolean {
        return try {
            val doc = JSONObject(json)
            val body = JSONObject().apply {
                put("data", doc)
                put("updatedAt", System.currentTimeMillis())
            }
            val res = WorkerGatewayTransport.putToWorker(user, "/v1/reader/backup", body)
            if (res.code != HTTP_OK || res.body.isNullOrBlank()) return false
            JSONObject(res.body).optBoolean("ok", false)
        } catch (_: Exception) { false }
    }

    // GET /v1/reader/backup — returns the stored BackupDoc as a
    // JSON string, or null when nothing is stored / the call
    // failed (the caller treats null as "nothing to restore").
    suspend fun getReaderBackup(user: FirebaseUser): String? {
        val res = WorkerGatewayTransport.getFromWorker(user, "/v1/reader/backup")
        if (res.code != HTTP_OK || res.body.isNullOrBlank()) return null
        return try {
            JSONObject(res.body).optJSONObject("data")?.toString()
        } catch (_: Exception) { null }
    }

}
