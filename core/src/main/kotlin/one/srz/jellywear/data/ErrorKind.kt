package one.srz.jellywear.data

import java.io.IOException
import org.jellyfin.sdk.api.client.exception.InvalidContentException
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.exception.SecureConnectionException
import org.jellyfin.sdk.api.client.exception.TimeoutException

// The SDK wraps transport failures (e.g. OkHttp's IOException) in an
// ApiClientException whose own type says nothing useful, so classification
// walks the cause chain; bounded in case something builds a cyclic chain.
private const val MAX_CAUSE_DEPTH = 10

/**
 * What went wrong in a Jellyfin call, in terms a user can act on. Each app
 * maps these to its own localized strings.
 */
enum class ErrorKind {
    NOT_JELLYFIN,
    NETWORK,
    AUTH,
    SERVER,
    GENERIC,
    ;

    companion object {
        /**
         * Timeouts and I/O failures are a network problem, 401/403 an auth
         * problem, 5xx a server problem, everything else generic (see #25).
         */
        fun of(error: Throwable): ErrorKind {
            var current: Throwable? = error
            var depth = 0
            while (current != null && depth < MAX_CAUSE_DEPTH) {
                when (current) {
                    // The server answered 200 but with something that isn't
                    // the Jellyfin API's JSON -- typically a web page, because
                    // the URL points at a site's root instead of the Jellyfin
                    // base path (e.g. demo.jellyfin.org instead of
                    // demo.jellyfin.org/stable).
                    is InvalidContentException -> return NOT_JELLYFIN
                    is TimeoutException, is SecureConnectionException, is IOException -> return NETWORK
                    is InvalidStatusException -> return when (current.status) {
                        401, 403 -> AUTH
                        in 500..599 -> SERVER
                        else -> GENERIC
                    }
                }
                current = current.cause
                depth++
            }
            return GENERIC
        }
    }
}
