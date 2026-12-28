package one.srz.jellywear.presentation.library

import androidx.annotation.StringRes
import one.srz.jellywear.R
import one.srz.jellywear.data.ErrorKind

/**
 * Maps an exception from a Jellyfin call to a short, localized,
 * watch-sized error string instead of surfacing the SDK's raw English
 * `message` (see #25). The classification itself lives in [ErrorKind].
 */
@StringRes
fun errorMessageRes(error: Throwable): Int = when (ErrorKind.of(error)) {
    ErrorKind.NOT_JELLYFIN -> R.string.error_not_jellyfin
    ErrorKind.NETWORK -> R.string.error_network
    ErrorKind.AUTH -> R.string.error_auth
    ErrorKind.SERVER -> R.string.error_server
    ErrorKind.GENERIC -> R.string.error_generic
}
