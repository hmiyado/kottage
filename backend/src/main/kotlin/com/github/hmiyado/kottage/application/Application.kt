package com.github.hmiyado.kottage.application

import com.github.hmiyado.kottage.application.configuration.DevelopmentConfiguration
import com.github.hmiyado.kottage.application.configuration.MigrationConfiguration
import com.github.hmiyado.kottage.application.plugins.CustomHeaders
import com.github.hmiyado.kottage.application.plugins.authentication.admin
import com.github.hmiyado.kottage.application.plugins.authentication.ensureAdmin
import com.github.hmiyado.kottage.application.plugins.authentication.oidcGoogle
import com.github.hmiyado.kottage.application.plugins.authentication.users
import com.github.hmiyado.kottage.application.plugins.clientsession.clientSession
import com.github.hmiyado.kottage.application.plugins.csrf.csrf
import com.github.hmiyado.kottage.application.plugins.defaultHeaders
import com.github.hmiyado.kottage.application.plugins.hook.requestHook
import com.github.hmiyado.kottage.application.plugins.initializeKoinModules
import com.github.hmiyado.kottage.application.plugins.lambda.scheduledEvents
import com.github.hmiyado.kottage.application.plugins.sessions
import com.github.hmiyado.kottage.application.plugins.statuspages.statusPages
import com.github.hmiyado.kottage.repository.connectDatabaseWithoutMigration
import com.github.hmiyado.kottage.repository.initializeDatabase
import com.github.hmiyado.kottage.route.routing
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.plugins.autohead.AutoHeadResponse
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.cors.routing.CORS
import org.koin.ktor.ext.get
import org.koin.ktor.plugin.Koin

fun Application.main() {
    install(Koin) {
        initializeKoinModules(this@main.environment)
    }
    // On Lambda, these DB writes run once per deploy (see TASK_MIGRATE) instead of on every cold
    // start. connectDatabaseWithoutMigration doesn't open a connection, so the app can start
    // without the DB. Keep DB access out of the rest of this function.
    if (this@main.get<MigrationConfiguration>().runOnStartup) {
        initializeDatabase(get())
        ensureAdmin(get(), get(), get())
    } else {
        connectDatabaseWithoutMigration(get())
    }
    install(CallLogging)
    defaultHeaders()
    install(CORS) {
        allowCredentials = true
        when (this@main.get<DevelopmentConfiguration>()) {
            DevelopmentConfiguration.Development -> allowHost("localhost:3000")
            DevelopmentConfiguration.Production -> {
                allowHost("miyado.dev", schemes = listOf("https"), subDomains = listOf("www"))
            }
        }
        allowMethod(HttpMethod.Options)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Patch)
        allowMethod(HttpMethod.Delete)
        allowMethod(HttpMethod.Post)
        allowHeader(HttpHeaders.ContentType)
        allowHeader(CustomHeaders.X_CSRF_TOKEN)
        exposeHeader(CustomHeaders.X_CSRF_TOKEN)
    }
    install(AutoHeadResponse)
    statusPages()
    contentNegotiation()
    install(Authentication) {
        admin(this@main.get(), this@main.get())
        users(this@main.get())
        oidcGoogle(this@main.get(), this@main.get(), this@main.get(), this@main.get(), this@main.get())
    }
    sessions()
    scheduledEvents()
    clientSession()
    csrf()
    routing()
    requestHook()
}
