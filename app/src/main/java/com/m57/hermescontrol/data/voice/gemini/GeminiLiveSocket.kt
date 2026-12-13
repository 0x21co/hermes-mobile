package com.m57.hermescontrol.data.voice.gemini

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

/** The Gemini WebSocket as the session sees it, so the state machine runs without a network. */
interface LiveSocket {
    fun send(text: String): Boolean

    fun close(
        code: Int,
        reason: String,
    )
}

interface LiveSocketListener {
    fun onOpen()

    fun onText(text: String)

    fun onClosed(
        code: Int,
        reason: String,
    )

    fun onFailure(error: Throwable)
}

fun interface LiveSocketFactory {
    fun open(
        url: String,
        listener: LiveSocketListener,
    ): LiveSocket
}

/**
 * Opens Gemini Live sockets on a client of its OWN. It is deliberately not derived from
 * `OkHttpProvider`: that client carries the gateway's auth/cookie/profile interceptors and
 * client certificates, and the Hermes token must never reach Google. The only credential on
 * this socket is the single-use ephemeral token in the URL.
 */
class OkHttpLiveSocketFactory(
    private val client: OkHttpClient = defaultClient,
) : LiveSocketFactory {
    override fun open(
        url: String,
        listener: LiveSocketListener,
    ): LiveSocket {
        val request = Request.Builder().url(url).build()
        val socket =
            client.newWebSocket(
                request,
                object : WebSocketListener() {
                    override fun onOpen(
                        webSocket: WebSocket,
                        response: Response,
                    ) = listener.onOpen()

                    override fun onMessage(
                        webSocket: WebSocket,
                        text: String,
                    ) = listener.onText(text)

                    override fun onMessage(
                        webSocket: WebSocket,
                        bytes: ByteString,
                    ) = listener.onText(bytes.utf8())

                    override fun onClosing(
                        webSocket: WebSocket,
                        code: Int,
                        reason: String,
                    ) {
                        webSocket.close(code, null)
                        listener.onClosed(code, reason)
                    }

                    override fun onFailure(
                        webSocket: WebSocket,
                        t: Throwable,
                        response: Response?,
                    ) = listener.onFailure(t)
                },
            )
        return object : LiveSocket {
            override fun send(text: String): Boolean = socket.send(text)

            override fun close(
                code: Int,
                reason: String,
            ) {
                if (!socket.close(code, reason)) socket.cancel()
            }
        }
    }

    companion object {
        val defaultClient: OkHttpClient by lazy {
            OkHttpClient
                .Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .pingInterval(20, TimeUnit.SECONDS)
                .followRedirects(false)
                .build()
        }

        /** `<ws_url>?access_token=<token>`; null when the server handed back a non-WebSocket URL. */
        fun socketUrl(
            wsUrl: String,
            token: String,
        ): String? {
            // HttpUrl only parses http(s); map the scheme for parsing, then back.
            val secure = wsUrl.startsWith("wss://", ignoreCase = true)
            if (!secure && !wsUrl.startsWith("ws://", ignoreCase = true)) return null
            val asHttp = (if (secure) "https://" else "http://") + wsUrl.substringAfter("://")
            val parsed = asHttp.toHttpUrlOrNull() ?: return null
            val withToken =
                parsed
                    .newBuilder()
                    .removeAllQueryParameters("access_token")
                    .addQueryParameter("access_token", token)
                    .build()
                    .toString()
            return (if (secure) "wss://" else "ws://") + withToken.substringAfter("://")
        }
    }
}
