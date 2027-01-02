package com.github.hmiyado.kottage.route.oauth

import com.auth0.jwt.interfaces.DecodedJWT
import com.github.hmiyado.kottage.application.configuration.OauthGoogle
import com.github.hmiyado.kottage.application.plugins.authentication.OauthStateCodec
import com.github.hmiyado.kottage.application.plugins.authentication.OauthStateNonceManager
import com.github.hmiyado.kottage.application.plugins.authentication.oidcGoogle
import com.github.hmiyado.kottage.model.OidcToken
import com.github.hmiyado.kottage.model.User
import com.github.hmiyado.kottage.model.UserSession
import com.github.hmiyado.kottage.repository.oauth.OauthGoogleRepository
import com.github.hmiyado.kottage.repository.oauth.OpenIdGoogleConfig
import com.github.hmiyado.kottage.service.oauth.OauthGoogleService
import com.github.hmiyado.kottage.service.users.UsersService
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.routing.routing
import io.ktor.server.sessions.Sessions
import io.ktor.server.sessions.cookie
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.time.Instant

class OauthGoogleLocationTest :
    DescribeSpec({
        val default = "https://www.example.com"
        val codec = OauthStateCodec(ByteArray(32))
        val oauthGoogle = OauthGoogle("client-id", "client-secret", "http://localhost/oauth/google/callback", default)

        fun ApplicationTestBuilder.init() {
            val repository = mockk<OauthGoogleRepository>()
            coEvery { repository.getConfig() } returns
                OpenIdGoogleConfig("issuer", "https://idp.example/auth", "https://idp.example/token", "https://idp.example/jwks")
            val jwt = mockk<DecodedJWT>()
            every { jwt.issuer } returns "issuer"
            every { jwt.subject } returns "subject"
            every { jwt.audience } returns listOf("client-id")
            every { jwt.expiresAtAsInstant } returns Instant.now()
            every { jwt.issuedAtAsInstant } returns Instant.now()
            val service = mockk<OauthGoogleService>()
            coEvery { service.verifyIdToken(any(), any(), any(), any()) } returns jwt
            val users = mockk<UsersService>()
            every { users.getUser(any<OidcToken>()) } returns User(id = 1)
            val httpClient =
                HttpClient(
                    MockEngine {
                        respond(
                            """{"access_token":"a","token_type":"Bearer","id_token":"i"}""",
                            HttpStatusCode.OK,
                            headersOf(HttpHeaders.ContentType, "application/json"),
                        )
                    },
                )
            application {
                install(Sessions) { cookie<UserSession>("user_session") }
                install(Authentication) {
                    oidcGoogle(httpClient, oauthGoogle, repository, OauthStateNonceManager(codec), codec)
                }
                routing { OauthGoogleLocation(users, oauthGoogle, repository, service, codec).addRoute(this) }
            }
        }

        listOf(
            "https://evil.example/" to "$default?result=signIn",
            "//evil.example" to "$default?result=signIn",
            "$default/entries/1?a=b#sec" to "$default?result=signIn",
            null to "$default?result=signIn",
        ).forEach { (requested, expected) ->
            listOf("authorize", "callback").forEach { entry ->
                it("$entry $requested -> $expected") {
                    testApplication {
                        init()
                        val client = createClient { followRedirects = false }
                        val authorize =
                            client.get("/oauth/google/$entry") { requested?.let { u -> parameter("redirectUrl", u) } }
                        authorize.status shouldBe HttpStatusCode.Found
                        val state = Url(authorize.headers[HttpHeaders.Location]!!).parameters["state"]!!
                        val callback =
                            client.get("/oauth/google/callback") {
                                parameter("code", "c")
                                parameter("state", state)
                            }
                        callback.headers[HttpHeaders.Location] shouldBe expected
                    }
                }
            }
        }
    })
