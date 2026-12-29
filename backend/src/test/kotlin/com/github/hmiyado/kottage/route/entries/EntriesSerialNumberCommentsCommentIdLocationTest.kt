package com.github.hmiyado.kottage.route.entries

import com.github.hmiyado.kottage.application.contentNegotiation
import com.github.hmiyado.kottage.application.plugins.statuspages.ErrorFactory
import com.github.hmiyado.kottage.application.plugins.statuspages.OpenApiStatusPageRouter
import com.github.hmiyado.kottage.helper.AuthorizationHelper
import com.github.hmiyado.kottage.helper.authorizeAsUserAndAdmin
import com.github.hmiyado.kottage.helper.shouldHaveStatus
import com.github.hmiyado.kottage.helper.shouldMatchAsJson
import com.github.hmiyado.kottage.model.Comment
import com.github.hmiyado.kottage.model.User
import com.github.hmiyado.kottage.openapi.Paths
import com.github.hmiyado.kottage.route.assignPathParams
import com.github.hmiyado.kottage.service.entries.EntriesCommentsService
import com.github.hmiyado.kottage.service.users.UsersService
import com.github.hmiyado.kottage.service.users.admins.AdminsService
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.core.test.TestCase
import io.kotest.matchers.shouldBe
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.install
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.routing.routing
import io.ktor.server.sessions.SessionStorage
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.mockk.MockKAnnotations
import io.mockk.Runs
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.just
import io.mockk.verify
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class EntriesSerialNumberCommentsCommentIdLocationTest : DescribeSpec() {
    @MockK
    lateinit var entriesCommentsService: EntriesCommentsService

    @MockK
    lateinit var usersService: UsersService

    @MockK
    lateinit var sessionStorage: SessionStorage

    @MockK
    lateinit var adminsService: AdminsService

    lateinit var authorizationHelper: AuthorizationHelper

    override suspend fun beforeTest(testCase: TestCase) {
        super.beforeTest(testCase)
        MockKAnnotations.init(this@EntriesSerialNumberCommentsCommentIdLocationTest)
        authorizationHelper = AuthorizationHelper(usersService, sessionStorage, adminsService)
    }

    private fun ApplicationTestBuilder.init() {
        application {
            contentNegotiation()
            authorizationHelper.installSessionAuthentication(this)
            routing {
                EntriesSerialNumberCommentsCommentIdLocation(entriesCommentsService).addRoute(this)
            }
            install(StatusPages) {
                OpenApiStatusPageRouter.addStatusPage(this)
                EntriesSerialNumberCommentsCommentIdLocation.addStatusPage(this)
            }
        }
    }

    init {
        describe("PATCH ${Paths.entriesSerialNumberCommentsCommentIdPatch}") {
            val path = Paths.entriesSerialNumberCommentsCommentIdPatch.assignPathParams(1, 10)

            fun HttpRequestBuilder.hide() {
                header("Content-Type", ContentType.Application.Json)
                setBody(buildJsonObject { put("hidden", true) }.toString())
            }

            it("should hide a comment") {
                testApplication {
                    init()
                    val comment = Comment(id = 10, entrySerialNumber = 1, hidden = true)
                    every { entriesCommentsService.setCommentHidden(1, 10, true) } returns comment

                    val response =
                        client.patch(path) {
                            hide()
                            authorizeAsUserAndAdmin(authorizationHelper, User())
                        }
                    response.status shouldBe HttpStatusCode.OK
                    response shouldMatchAsJson comment.toOpenApiComment()
                }
            }
            it("should be Unauthorized when the user is not an admin") {
                testApplication {
                    init()
                    clearMocks(entriesCommentsService)
                    val user = User()
                    val response =
                        client.patch(path) {
                            hide()
                            authorizeAsUserAndAdmin(authorizationHelper, user)
                            every { adminsService.isAdmin(user.id) } returns false
                        }
                    response.status shouldBe HttpStatusCode.Unauthorized
                    verify(exactly = 0) { entriesCommentsService.setCommentHidden(any(), any(), any()) }
                }
            }
            it("should be Unauthorized when not signed in") {
                testApplication {
                    init()
                    client.patch(path) { hide() }.status shouldBe HttpStatusCode.Unauthorized
                }
            }
            it("should be BadRequest when request body is invalid") {
                testApplication {
                    init()
                    val response = client.patch(path) { authorizeAsUserAndAdmin(authorizationHelper, User()) }
                    response.status shouldBe HttpStatusCode.BadRequest
                }
            }
            it("should be NotFound when no such comment") {
                testApplication {
                    init()
                    every { entriesCommentsService.setCommentHidden(1, 10, true) } throws
                        EntriesCommentsService.NoSuchCommentException(10)
                    val response =
                        client.patch(path) {
                            hide()
                            authorizeAsUserAndAdmin(authorizationHelper, User())
                        }
                    response.status shouldBe HttpStatusCode.NotFound
                }
            }
        }

        describe("DELETE ${Paths.entriesSerialNumberCommentsCommentIdDelete}") {
            it("should delete a comment") {
                testApplication {
                    init()
                    val user = User()
                    every { entriesCommentsService.removeComment(1, 10, user) } just Runs

                    val response =
                        client.delete(Paths.entriesSerialNumberCommentsCommentIdDelete.assignPathParams(1, 10)) {
                            authorizeAsUserAndAdmin(authorizationHelper, user)
                        }
                    response shouldHaveStatus HttpStatusCode.OK
                    verify { entriesCommentsService.removeComment(1, 10, user) }
                }
            }
            it("should be BadRequest when serial number is invalid") {
                testApplication {
                    init()
                    val user = User()
                    every {
                        entriesCommentsService.removeComment(
                            any(),
                            any(),
                            user,
                        )
                    } throws IllegalStateException()

                    val response =
                        client.delete(Paths.entriesSerialNumberCommentsCommentIdDelete.assignPathParams("text", 10)) {
                            authorizeAsUserAndAdmin(authorizationHelper, user)
                        }
                    response shouldHaveStatus HttpStatusCode.BadRequest
                    response shouldMatchAsJson ErrorFactory.create400("path parameter is not valid")
                }
            }
            it("should be BadRequest when comment id is invalid") {
                testApplication {
                    init()
                    val user = User()
                    every {
                        entriesCommentsService.removeComment(
                            any(),
                            any(),
                            user,
                        )
                    } throws IllegalStateException()

                    val response =
                        client.delete(Paths.entriesSerialNumberCommentsCommentIdDelete.assignPathParams(1, "text")) {
                            authorizeAsUserAndAdmin(authorizationHelper, user)
                        }
                    response shouldHaveStatus HttpStatusCode.BadRequest
                    response shouldMatchAsJson ErrorFactory.create400("path parameter is not valid")
                }
            }
            it("should be Unauthorized") {
                testApplication {
                    init()
                    val response =
                        client.delete(Paths.entriesSerialNumberCommentsCommentIdDelete.assignPathParams(1, 10))
                    response shouldHaveStatus HttpStatusCode.Unauthorized
                }
            }
            it("should be Forbidden") {
                testApplication {
                    init()
                    val user = User()
                    every {
                        entriesCommentsService.removeComment(
                            1,
                            10,
                            user,
                        )
                    } throws EntriesCommentsService.ForbiddenOperationException(1, 10, user.id)

                    val response =
                        client.delete(Paths.entriesSerialNumberCommentsCommentIdDelete.assignPathParams(1, 10)) {
                            authorizeAsUserAndAdmin(authorizationHelper, user)
                        }
                    response shouldHaveStatus HttpStatusCode.Forbidden
                }
            }
            it("should be NotFound") {
                testApplication {
                    init()
                    val user = User()
                    every {
                        entriesCommentsService.removeComment(
                            1,
                            10,
                            user,
                        )
                    } throws EntriesCommentsService.NoSuchCommentException(10)

                    val response =
                        client.delete(Paths.entriesSerialNumberCommentsCommentIdDelete.assignPathParams(1, 10)) {
                            authorizeAsUserAndAdmin(authorizationHelper, user)
                        }
                    response shouldHaveStatus HttpStatusCode.NotFound
                }
            }
        }
    }
}
