package com.github.hmiyado.kottage.application

import com.github.hmiyado.kottage.application.configuration.DatabaseConfiguration
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.datatest.withData
import io.kotest.engine.names.WithDataTestName
import io.kotest.matchers.shouldBe
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.MapApplicationConfig

class DatabaseConfigurationTest : DescribeSpec() {
    init {
        describe("detectConfiguration") {
            it("should return MySql when there are all properties") {
                val expected = DatabaseConfigurationParameter("name", "host", "user", "password")
                val config = createApplicationConfig("mysql", expected)
                val actual = DatabaseConfiguration.detectConfiguration(config)
                actual shouldBe DatabaseConfiguration.MySql("name", "host", 3306, "user", "password", "DISABLED")
            }

            describe("should return Memory when there are null or empty mysql properties") {
                withData(
                    DatabaseConfigurationParameter(null, "host", "user", "password"),
                    DatabaseConfigurationParameter("name", null, "user", "password"),
                    DatabaseConfigurationParameter("name", "host", null, "password"),
                    DatabaseConfigurationParameter("name", "host", "user", null),
                    DatabaseConfigurationParameter("", "host", "user", "password"),
                    DatabaseConfigurationParameter("name", "", "user", "password"),
                    DatabaseConfigurationParameter("name", "host", "", "password"),
                    DatabaseConfigurationParameter("name", "host", "user", ""),
                ) { parameter: DatabaseConfigurationParameter ->
                    val applicationConfig = createApplicationConfig("mysql", parameter)
                    val actual = DatabaseConfiguration.detectConfiguration(applicationConfig)
                    actual shouldBe DatabaseConfiguration.Memory
                }
            }
        }
    }

    private data class DatabaseConfigurationParameter(
        val name: String?,
        val host: String?,
        val user: String?,
        val password: String?,
    ) : WithDataTestName {
        override fun dataTestName(): String = "(name, host, user, password)=($name, $host, $user, $password)"
    }

    private fun createApplicationConfig(
        path: String,
        parameter: DatabaseConfigurationParameter,
    ): ApplicationConfig {
        val keyValues =
            listOfNotNull(
                parameter.name?.let { "name" to it },
                parameter.host?.let { "host" to it },
                parameter.user?.let { "user" to it },
                parameter.password?.let { "password" to it },
            ).map { (k, v) ->
                "$path.$k" to v
            }

        return MapApplicationConfig(*(keyValues.toTypedArray()))
    }
}
