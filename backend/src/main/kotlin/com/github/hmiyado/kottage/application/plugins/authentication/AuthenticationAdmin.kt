package com.github.hmiyado.kottage.application.plugins.authentication

import com.github.hmiyado.kottage.application.configuration.AuthenticationConfiguration
import com.github.hmiyado.kottage.model.UserSession
import com.github.hmiyado.kottage.service.users.UsersService
import com.github.hmiyado.kottage.service.users.admins.AdminsService
import io.ktor.server.auth.AuthenticationConfig
import io.ktor.server.auth.session
import io.ktor.server.sessions.get
import io.ktor.server.sessions.sessions

/** Creates the configured admin user if it doesn't exist. Accesses the DB. */
fun ensureAdmin(
    usersService: UsersService,
    adminsService: AdminsService,
    authenticationConfiguration: AuthenticationConfiguration,
) {
    val (adminName, adminPassword) = authenticationConfiguration.adminCredential
    val user =
        usersService.getUserByScreenName(adminName) ?: run {
            try {
                usersService.createUser(adminName, adminPassword)
            } catch (e: UsersService.DuplicateScreenNameException) {
                // If duplicate, retrieve the existing user (race condition scenario)
                usersService.getUserByScreenName(adminName)
                    ?: throw IllegalStateException("Admin user should exist but not found", e)
            }
        }
    if (!adminsService.isAdmin(user.id)) {
        adminsService.addAdmin(user)
    }
}

fun AuthenticationConfig.admin(
    usersService: UsersService,
    adminsService: AdminsService,
) {
    session<UserSession>(name = "admin") {
        validate {
            val session = this.sessions.get<UserSession>() ?: return@validate null
            // See AuthenticationUser.kt: the signature is verified already, but expiresAt is
            // part of the signed payload and must still be checked explicitly.
            if (session.expiresAt < System.currentTimeMillis()) return@validate null
            if (adminsService.isAdmin(session.id)) {
                val user = usersService.getUser(session.id) ?: return@validate null
                UserPrincipal.Admin(user)
            } else {
                null
            }
        }
    }
}
