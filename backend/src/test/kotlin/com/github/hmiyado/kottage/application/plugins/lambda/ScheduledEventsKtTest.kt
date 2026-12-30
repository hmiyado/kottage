package com.github.hmiyado.kottage.application.plugins.lambda

import com.github.hmiyado.kottage.application.contentNegotiation
import com.github.hmiyado.kottage.application.plugins.CustomHeaders
import com.github.hmiyado.kottage.application.plugins.clientsession.ClientSession
import com.github.hmiyado.kottage.application.plugins.clientsession.clientSession
import com.github.hmiyado.kottage.application.plugins.csrf.CsrfTokenSession
import com.github.hmiyado.kottage.application.plugins.csrf.csrf
import com.github.hmiyado.kottage.helper.shouldHaveStatus
import com.github.hmiyado.kottage.service.entries.EntriesCommentsService
import com.github.hmiyado.kottage.service.users.RandomGenerator
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.core.test.TestCase
import io.kotest.engine.test.TestResult
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.install
import io.ktor.server.sessions.SessionStorageMemory
import io.ktor.server.sessions.Sessions
import io.ktor.server.sessions.cookie
import io.ktor.server.sessions.header
import io.ktor.server.testing.testApplication
import io.mockk.MockKAnnotations
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.verify
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

class ScheduledEventsKtTest : DescribeSpec() {
    @MockK
    lateinit var entriesCommentsService: EntriesCommentsService

    @MockK
    lateinit var randomGenerator: RandomGenerator

    override suspend fun beforeTest(testCase: TestCase) {
        super.beforeTest(testCase)
        MockKAnnotations.init(this@ScheduledEventsKtTest)
        every { entriesCommentsService.clearExpiredIpAddresses(any()) } returns 1
        every { randomGenerator.generateString() } returns "random"
        if (GlobalContext.getOrNull() == null) {
            startKoin {
                modules(
                    module {
                        single { entriesCommentsService }
                        single { randomGenerator }
                    },
                )
            }
        }
    }

    override suspend fun afterTest(
        testCase: TestCase,
        result: TestResult,
    ) {
        super.afterTest(testCase, result)
        stopKoin()
        clearAllMocks()
    }

    private fun postEvent(
        requestContext: String?,
        body: String = """{"task":"$TASK_CLEAR_EXPIRED_COMMENT_IP_ADDRESSES"}""",
        block: (HttpResponse) -> Unit,
    ) = testApplication {
        application {
            contentNegotiation()
            // Application.main() と同じ順序
            install(Sessions) {
                cookie<ClientSession>("client_session", storage = SessionStorageMemory())
                header<CsrfTokenSession>(CustomHeaders.X_CSRF_TOKEN, storage = SessionStorageMemory())
            }
            scheduledEvents()
            clientSession()
            csrf()
        }
        block(
            client.post(SCHEDULED_EVENTS_PATH) {
                requestContext?.let { header(LAMBDA_REQUEST_CONTEXT_HEADER, it) }
                setBody(body)
            },
        )
    }

    init {
        describe("POST $SCHEDULED_EVENTS_PATH") {
            it("should clear expired IP addresses when invoked directly") {
                postEvent("null") { it shouldHaveStatus HttpStatusCode.NoContent }
                verify(exactly = 1) { entriesCommentsService.clearExpiredIpAddresses(any()) }
            }
            it("should reject requests via API Gateway") {
                postEvent("""{"http":{"sourceIp":"203.0.113.5"}}""") { it shouldHaveStatus HttpStatusCode.Forbidden }
                verify(exactly = 0) { entriesCommentsService.clearExpiredIpAddresses(any()) }
            }
            it("should reject requests without request context") {
                postEvent(null) { it shouldHaveStatus HttpStatusCode.Forbidden }
                verify(exactly = 0) { entriesCommentsService.clearExpiredIpAddresses(any()) }
            }
            it("should return BadRequest for unknown events") {
                listOf("""{"task":"unknown"}""", """{"task":null}""", "[]", "not json").forEach { body ->
                    postEvent("null", body) { it shouldHaveStatus HttpStatusCode.BadRequest }
                }
                verify(exactly = 0) { entriesCommentsService.clearExpiredIpAddresses(any()) }
            }
        }
    }
}
