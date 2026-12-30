package com.github.hmiyado.kottage.route.entries

import com.github.hmiyado.kottage.application.plugins.lambda.sourceIpAddress
import com.github.hmiyado.kottage.model.Comment
import com.github.hmiyado.kottage.model.Page
import com.github.hmiyado.kottage.openapi.Paths
import com.github.hmiyado.kottage.openapi.apis.OpenApi
import com.github.hmiyado.kottage.openapi.models.Comments
import com.github.hmiyado.kottage.route.Router
import com.github.hmiyado.kottage.route.allowMethods
import com.github.hmiyado.kottage.route.users.UsersLocation
import com.github.hmiyado.kottage.route.users.findUser
import com.github.hmiyado.kottage.route.users.isAdmin
import com.github.hmiyado.kottage.service.entries.EntriesCommentsService
import com.github.hmiyado.kottage.service.users.UsersService
import com.github.hmiyado.kottage.service.users.admins.AdminsService
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.options
import com.github.hmiyado.kottage.openapi.models.Comment as OpenApiComment

class EntriesSerialNumberCommentsLocation(
    private val usersService: UsersService,
    private val entriesCommentsService: EntriesCommentsService,
    private val adminsService: AdminsService,
) : Router {
    override fun addRoute(route: Route) {
        with(OpenApi(route)) {
            entriesSerialNumberCommentsGet {
                val serialNumber = call.entriesSerialNumberCommentsGetSerialNumber()
                val limit = call.entriesSerialNumberCommentsGetLimit()
                val offset = call.entriesSerialNumberCommentsGetOffset()
                val page = entriesCommentsService.getComments(serialNumber, limit, offset, call.isAdmin(adminsService))
                call.respond(page.toOpenApiComments())
            }

            entriesSerialNumberCommentsPost { (name, body) ->
                val user = call.findUser(usersService)
                val serialNumber = call.entriesSerialNumberCommentsGetSerialNumber()
                val comment = entriesCommentsService.addComment(serialNumber, name, body, user, call.request.sourceIpAddress())
                call.respond(HttpStatusCode.Created, comment.toOpenApiComment())
            }
        }

        route.options(Paths.entriesSerialNumberCommentsGet) {
            call.response.allowMethods(HttpMethod.Options, HttpMethod.Get, HttpMethod.Post)
        }
    }
}

fun Comment.toOpenApiComment(): OpenApiComment =
    OpenApiComment(
        id = id,
        entrySerialNumber = entrySerialNumber,
        name = name,
        body = body,
        createdAt = createdAt,
        author = with(UsersLocation) { author?.toResponseUser() },
        hidden = hidden,
    )

fun Page<Comment>.toOpenApiComments() =
    Comments(
        totalCount = totalCount,
        items = items.map { it.toOpenApiComment() },
    )
