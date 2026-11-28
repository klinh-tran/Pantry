package app.mypantry.fridge.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.plugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.takeFrom
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.takeFrom

/** Sent with every request (Open Food Facts lookups and product images). No personal details. */
const val PANTRY_USER_AGENT = "PantryApp/1.0"

/** At most this many redirects per request, and only within Open Food Facts. */
const val MAX_REDIRECTS = 3

/**
 * Where a redirect may go: https on openfoodfacts.org or one of its subdomains, default port, no
 * user info. Anything else (another site, plain http, a odd port) is not followed. Null = stop.
 */
fun followableRedirect(from: Url, location: String?): Url? {
    if (location.isNullOrBlank()) return null
    val next = runCatching { URLBuilder(from).takeFrom(location).build() }.getOrNull() ?: return null
    val host = next.host.lowercase()
    val ours = host == "openfoodfacts.org" || host.endsWith(".openfoodfacts.org")
    val plain = next.protocol == URLProtocol.HTTPS && next.port == 443 && next.user == null && next.password == null
    return next.takeIf { ours && plain }
}

/**
 * The app's only HTTP client setup: https Open Food Facts lookups and their images. No retries
 * (one request per lookup), short timeouts so a bad connection fails fast instead of hanging.
 * Ktor's own redirect following is off (the OkHttp engine never follows them itself); redirects
 * are followed only by [followableRedirect]'s rule.
 */
fun pantryHttpClient(engine: HttpClientEngine? = null): HttpClient {
    val client = if (engine != null) HttpClient(engine) { configure() } else HttpClient { configure() }
    client.plugin(HttpSend).intercept { request ->
        var call = execute(request)
        var hops = 0
        while (call.response.status.value in 300..399 && hops < MAX_REDIRECTS) {
            val next = followableRedirect(call.request.url, call.response.headers[HttpHeaders.Location]) ?: break
            call = execute(HttpRequestBuilder().takeFrom(request).apply { url.takeFrom(next) })
            hops++
        }
        call
    }
    return client
}

private fun io.ktor.client.HttpClientConfig<*>.configure() {
    expectSuccess = false
    followRedirects = false
    install(UserAgent) { agent = PANTRY_USER_AGENT }
    install(HttpTimeout) {
        connectTimeoutMillis = 6_000
        socketTimeoutMillis = 10_000
        requestTimeoutMillis = 15_000
    }
}
