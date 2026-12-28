package one.srz.finwatch.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import one.srz.finwatch.mobile.R
import one.srz.jellywear.data.JellyfinSession
import one.srz.jellywear.data.ServerUrl
import org.jellyfin.sdk.api.client.ApiClient

private const val QUICK_CONNECT_POLL_INTERVAL_MS = 3000L
private const val QUICK_CONNECT_MAX_ATTEMPTS = 60 // ~3 minutes

private sealed interface Step {
    data object Server : Step

    /** Consent before anything secret crosses an unencrypted connection. */
    data class HttpWarning(val client: ApiClient) : Step
    data class QuickConnect(val client: ApiClient, val code: String, val secret: String) : Step
    data class Password(val client: ApiClient) : Step
}

/** Server, then Quick Connect if the server offers it, else user and password. */
@Composable
fun LoginScreen(session: JellyfinSession, onSignedIn: () -> Unit) {
    var step by remember { mutableStateOf<Step>(Step.Server) }
    var busy by remember { mutableStateOf(false) }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    var server by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun run(action: suspend () -> Unit) {
        if (busy) return
        errorRes = null
        busy = true
        scope.launch {
            try {
                action()
            } finally {
                busy = false
            }
        }
    }

    suspend fun chooseMethod(client: ApiClient) {
        val quickConnect = if (session.isQuickConnectEnabled(client)) {
            session.initiateQuickConnect(client).getOrNull()
        } else {
            null
        }
        step = if (quickConnect != null) {
            Step.QuickConnect(client, quickConnect.code, quickConnect.secret)
        } else {
            Step.Password(client)
        }
    }

    val connect = {
        if (server.isNotBlank()) {
            run {
                session.buildVerifiedClient(server).fold(
                    onSuccess = { client ->
                        if (client.baseUrl?.startsWith("http://") == true) {
                            step = Step.HttpWarning(client)
                        } else {
                            chooseMethod(client)
                        }
                    },
                    onFailure = { errorRes = errorMessageRes(it) },
                )
            }
        }
    }

    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(24.dp),
        ) {
            Text(stringResource(R.string.login_title), style = MaterialTheme.typography.headlineSmall)
            when (val current = step) {
                Step.Server -> {
                    OutlinedTextField(
                        value = server,
                        onValueChange = { server = it },
                        label = { Text(stringResource(R.string.login_prompt_server)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { connect() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SubmitButton(R.string.login_connect, busy, connect)
                }
                is Step.HttpWarning -> {
                    Text(stringResource(R.string.http_warning_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.http_warning_text), textAlign = TextAlign.Center)
                    Button(onClick = { step = Step.Server }) { Text(stringResource(R.string.http_warning_cancel)) }
                    TextButton(onClick = { run { chooseMethod(current.client) } }, enabled = !busy) {
                        Text(stringResource(R.string.http_warning_continue))
                    }
                }
                is Step.QuickConnect -> {
                    Text(current.code, style = MaterialTheme.typography.displayMedium)
                    Text(stringResource(R.string.login_quick_connect_hint), textAlign = TextAlign.Center)
                    TextButton(onClick = { step = Step.Password(current.client) }) {
                        Text(stringResource(R.string.login_quick_connect_fallback))
                    }
                    LaunchedEffect(current) {
                        repeat(QUICK_CONNECT_MAX_ATTEMPTS) {
                            delay(QUICK_CONNECT_POLL_INTERVAL_MS)
                            session.pollQuickConnect(current.client, current.secret).fold(
                                onSuccess = { done ->
                                    if (done) {
                                        onSignedIn()
                                        return@LaunchedEffect
                                    }
                                },
                                onFailure = {
                                    errorRes = errorMessageRes(it)
                                    step = Step.Server
                                    return@LaunchedEffect
                                },
                            )
                        }
                        errorRes = R.string.login_quick_connect_timeout
                        step = Step.Server
                    }
                }
                is Step.Password -> PasswordForm(busy) { username, password ->
                    run {
                        signIn(session, current.client, server, username, password).fold(
                            onSuccess = { onSignedIn() },
                            onFailure = { errorRes = errorMessageRes(it) },
                        )
                    }
                }
            }
            errorRes?.let {
                Text(stringResource(it), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
        }
    }
}

/**
 * Retries over https if the login POST fails on http, for proxies that
 * redirect http to https and drop the body on the way. Only when the user
 * didn't insist on a scheme, and never from https down to http.
 */
private suspend fun signIn(
    session: JellyfinSession,
    client: ApiClient,
    typedServer: String,
    username: String,
    password: String,
): Result<Unit> {
    val result = session.login(client, username, password)
    if (result.isSuccess || ServerUrl.hasExplicitScheme(typedServer)) return result
    val upgraded = client.baseUrl?.let(session::buildClientWithUpgradedScheme) ?: return result
    return session.login(upgraded, username, password).takeIf { it.isSuccess } ?: result
}

@Composable
private fun PasswordForm(busy: Boolean, onSubmit: (username: String, password: String) -> Unit) {
    var username by rememberSaveable { mutableStateOf("") }
    // Not saveable: that would write the password into the saved state.
    var password by remember { mutableStateOf("") }
    // Jellyfin allows accounts without a password, so an empty one is fine.
    val submit = { if (username.isNotBlank()) onSubmit(username.trim(), password) }
    OutlinedTextField(
        value = username,
        onValueChange = { username = it },
        label = { Text(stringResource(R.string.login_prompt_username)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        label = { Text(stringResource(R.string.login_prompt_password)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { submit() }),
        modifier = Modifier.fillMaxWidth(),
    )
    SubmitButton(R.string.login_sign_in, busy, submit)
}

@Composable
private fun SubmitButton(label: Int, busy: Boolean, onClick: () -> Unit) {
    if (busy) {
        CircularProgressIndicator()
    } else {
        Button(onClick = onClick) { Text(stringResource(label)) }
    }
}
