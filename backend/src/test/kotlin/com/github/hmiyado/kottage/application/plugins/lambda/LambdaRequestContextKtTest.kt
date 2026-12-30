package com.github.hmiyado.kottage.application.plugins.lambda

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.ktor.http.headersOf
import io.ktor.server.request.ApplicationRequest
import io.mockk.every
import io.mockk.mockk

class LambdaRequestContextKtTest : DescribeSpec() {
    private fun request(requestContext: String?): ApplicationRequest =
        mockk {
            every { headers } returns
                (requestContext?.let { headersOf(LAMBDA_REQUEST_CONTEXT_HEADER, it) } ?: headersOf())
            every { local.remoteAddress } returns "127.0.0.1"
        }

    init {
        describe("sourceIpAddress") {
            it("should return the source IP given by API Gateway") {
                request("""{"http":{"sourceIp":"203.0.113.5"}}""").sourceIpAddress() shouldBe "203.0.113.5"
                request("""{"http":{"sourceIp":"2001:db8::1"}}""").sourceIpAddress() shouldBe "2001:db8::1"
            }
            it("should return the remote address outside of Lambda") {
                request(null).sourceIpAddress() shouldBe "127.0.0.1"
            }
            it("should return null when the request context has no usable source IP") {
                listOf(
                    "null",
                    "{}",
                    "not json",
                    """{"http":{"sourceIp":null}}""",
                    """{"http":{"sourceIp":""}}""",
                    """{"http":{"sourceIp":"${"1".repeat(46)}"}}""",
                ).forEach { request(it).sourceIpAddress() shouldBe null }
            }
        }
    }
}
