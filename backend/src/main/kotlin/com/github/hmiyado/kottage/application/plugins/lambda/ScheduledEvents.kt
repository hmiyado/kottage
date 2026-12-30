package com.github.hmiyado.kottage.application.plugins.lambda

import com.github.hmiyado.kottage.service.entries.EntriesCommentsService
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.koin.ktor.ext.get
import org.slf4j.LoggerFactory

/** Dockerfile の AWS_LWA_PASS_THROUGH_PATH と一致させる。 */
const val SCHEDULED_EVENTS_PATH = "/events"

/** infra/scheduler.tf の input と一致させる。 */
const val TASK_CLEAR_EXPIRED_COMMENT_IP_ADDRESSES = "clearExpiredCommentIpAddresses"

private val logger = LoggerFactory.getLogger("ScheduledEvents")

/**
 * EventBridge Scheduler による Lambda の直接呼び出しを処理する。
 *
 * 呼び出し元は CSRF トークンを付けられないため、ルートではなく CSRF プラグインより手前で処理する。
 * API Gateway 経由の同じパスへのリクエストはここでは扱わず、通常のリクエストとして拒否させる。
 *
 * レスポンス送出時に CSRF プラグインがセッションを参照するので、sessions() より後、
 * 不要なセッションを作らないように clientSession() より前に置くこと。
 */
fun Application.scheduledEvents() {
    val entriesCommentsService = get<EntriesCommentsService>()

    intercept(ApplicationCallPipeline.Plugins) {
        val request = call.request
        if (request.httpMethod != HttpMethod.Post ||
            request.path() != SCHEDULED_EVENTS_PATH ||
            !request.isLambdaDirectInvocation()
        ) {
            return@intercept
        }

        when (val task = taskOf(call.receiveText())) {
            TASK_CLEAR_EXPIRED_COMMENT_IP_ADDRESSES -> {
                val count = entriesCommentsService.clearExpiredIpAddresses()
                logger.info("cleared {} expired comment IP address(es)", count)
                call.respond(HttpStatusCode.NoContent)
            }
            else -> {
                logger.warn("unknown scheduled task: {}", task)
                call.respond(HttpStatusCode.BadRequest)
            }
        }
        finish()
    }
}

private fun taskOf(body: String): String? =
    try {
        ((Json.parseToJsonElement(body) as? JsonObject)?.get("task") as? JsonPrimitive)?.content
    } catch (_: SerializationException) {
        null
    }
