package com.github.hmiyado.kottage.route.comments

import com.github.hmiyado.kottage.openapi.apis.OpenApi
import com.github.hmiyado.kottage.route.Router
import com.github.hmiyado.kottage.route.entries.toOpenApiComments
import com.github.hmiyado.kottage.route.users.isAdmin
import com.github.hmiyado.kottage.service.entries.EntriesCommentsService
import com.github.hmiyado.kottage.service.users.admins.AdminsService
import io.ktor.server.application.call
import io.ktor.server.response.respond
import io.ktor.server.routing.Route

class CommentsLocation(
    private val entriesCommentsService: EntriesCommentsService,
    private val adminsService: AdminsService,
) : Router {
    override fun addRoute(route: Route) {
        with(OpenApi(route)) {
            commentsGet {
                val limit = call.commentsGetLimit()
                val offset = call.commentsGetOffset()
                val page = entriesCommentsService.getComments(null, limit, offset, call.isAdmin(adminsService))
                call.respond(page.toOpenApiComments())
            }
        }
    }
}
