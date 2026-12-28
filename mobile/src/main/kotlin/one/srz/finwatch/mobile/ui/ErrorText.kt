package one.srz.finwatch.mobile.ui

import androidx.annotation.StringRes
import one.srz.finwatch.mobile.R
import one.srz.jellywear.data.ErrorKind

@StringRes
fun errorMessageRes(error: Throwable): Int = when (ErrorKind.of(error)) {
    ErrorKind.NOT_JELLYFIN -> R.string.error_not_jellyfin
    ErrorKind.NETWORK -> R.string.error_network
    ErrorKind.AUTH -> R.string.error_auth
    ErrorKind.SERVER -> R.string.error_server
    ErrorKind.GENERIC -> R.string.error_generic
}
