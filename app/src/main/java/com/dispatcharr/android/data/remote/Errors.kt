
package com.dispatcharr.android.data.remote

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * User-facing description of a connection failure. Never surfaces a bare
 * "null" — every branch names the problem, including exceptions whose
 * [Throwable.message] is null (e.g. NetworkOnMainThreadException).
 */
fun describeNetworkError(e: Throwable): String = when (e) {
    is UnknownHostException -> "Cannot find server: check the address and that your phone is on the same network (or VPN)."
    is ConnectException -> "Server refused the connection. Is Dispatcharr running and is the port correct?"
    is SocketTimeoutException -> "Server did not respond in time. Check the address, and that Dispatcharr is reachable from this device."
    is IOException -> e.message ?: "Network error while contacting the server."
    else -> e.message?.let { "Network error: $it" } ?: "Network error (${e::class.simpleName})."
}
