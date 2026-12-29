package com.github.hmiyado.kottage.route.comments

import com.github.hmiyado.kottage.application.contentNegotiation
import com.github.hmiyado.kottage.helper.AuthorizationHelper
import com.github.hmiyado.kottage.helper.authorizeAsUserAndAdmin
import com.github.hmiyado.kottage.helper.shouldMatchAsJson
import com.github.hmiyado.kottage.model.Comment
import com.github.hmiyado.kottage.model.Page
import com.github.hmiyado.kottage.model.User
import com.github.hmiyado.kottage.openapi.Paths
import com.github.hmiyado.kottage.route.entries.toOpenApiComments
import com.github.hmiyado.kottage.service.entries.EntriesCommentsService
import com.github.hmiyado.kottage.service.users.UsersService
import com.github.hmiyado.kottage.service.users.admins.AdminsService
import io.kotest.core.spec.style.DescribeSpec
import io.ktor.client.request.get
import io.ktor.server.routing.routing
import io.ktor.server.sessions.SessionStorage
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.mockk.MockKAnnotations
import io.mockk.every
import io.mockk.impl.annotations.MockK

class CommentsLocationTest : DescribeSpec() {
    @MockK
    lateinit var entriesCommentsService: EntriesCommentsService

    @MockK
    lateinit var usersService: UsersService

    @MockK
    lateinit var sessionStorage: SessionStorage

    @MockK
    lateinit var adminsService: AdminsService

    init {
        MockKAnnotations.init(this)
        val init: ApplicationTestBuilder.() -> Unit = {
            application {
                contentNegotiation()
                AuthorizationHelper(usersService, sessionStorage, adminsService).installSessionAuthentication(this)
                routing {
                    CommentsLocation(entriesCommentsService, adminsService).addRoute(this)
                }
            }
        }
        describe("GET ${Paths.commentsGet}") {
            it("should return comments") {
                testApplication {
                    init()
                    val expected = Page(0, emptyList<Comment>())
                    every { entriesCommentsService.getComments(null, any(), any(), false) } returns expected
                    val response = client.get(Paths.commentsGet)
                    response shouldMatchAsJson expected.toOpenApiComments()
                }
            }
            it("should include hidden comments for an admin") {
                testApplication {
                    init()
                    val expected = Page(1, listOf(Comment(1, hidden = true)))
                    every { entriesCommentsService.getComments(null, any(), any(), true) } returns expected
                    val response =
                        client.get(Paths.commentsGet) {
                            authorizeAsUserAndAdmin(
                                AuthorizationHelper(usersService, sessionStorage, adminsService),
                                User(id = 1),
                            )
                        }
                    response shouldMatchAsJson expected.toOpenApiComments()
                }
            }
        }
    }
}
