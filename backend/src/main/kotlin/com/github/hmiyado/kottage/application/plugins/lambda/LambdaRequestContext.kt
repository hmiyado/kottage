package com.github.hmiyado.kottage.application.plugins.lambda

import io.ktor.server.request.ApplicationRequest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Lambda Web Adapter がイベントの requestContext を JSON にして入れるヘッダー。
 * Adapter はリクエストのたびに上書きするため、クライアントが同名のヘッダーを送っても届かない。
 */
const val LAMBDA_REQUEST_CONTEXT_HEADER = "x-amzn-request-context"

// Comments.ipAddress の長さ。IPv6 の最長表記（IPv4射影アドレス）に合わせている。
private const val MAX_IP_ADDRESS_LENGTH = 45

/**
 * 接続元の IP アドレス。
 *
 * X-Forwarded-For はクライアントが値を足せるので使わず、API Gateway が付けた値だけを使う。
 * ヘッダーがないのは Lambda の外（ローカル環境）なので、直接の接続元を返す。
 */
fun ApplicationRequest.sourceIpAddress(): String? {
    val header = headers[LAMBDA_REQUEST_CONTEXT_HEADER]
    val ipAddress =
        if (header == null) {
            local.remoteAddress
        } else {
            val http = (parseOrNull(header) as? JsonObject)?.get("http") as? JsonObject
            (http?.get("sourceIp") as? JsonPrimitive)?.contentOrNull
        }
    return ipAddress?.takeIf { it.isNotEmpty() && it.length <= MAX_IP_ADDRESS_LENGTH }
}

/**
 * API Gateway を通らず、Lambda が直接呼び出されたリクエストかどうか。
 * このとき Adapter は requestContext を `null` にする。API Gateway 経由なら必ずオブジェクトになる。
 */
fun ApplicationRequest.isLambdaDirectInvocation(): Boolean = headers[LAMBDA_REQUEST_CONTEXT_HEADER]?.let { parseOrNull(it) } == JsonNull

private fun parseOrNull(json: String): JsonElement? =
    try {
        Json.parseToJsonElement(json)
    } catch (_: SerializationException) {
        null
    }
