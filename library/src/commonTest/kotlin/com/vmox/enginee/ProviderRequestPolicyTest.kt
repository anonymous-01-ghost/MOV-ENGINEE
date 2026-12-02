package com.vmox.enginee

import com.vmox.enginee.network.ProviderRequestPolicy
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ProviderRequestPolicyTest {
    private val policy = ProviderRequestPolicy(setOf("catalog.example.org"))

    @Test
    fun acceptsConfiguredHttpsHost() {
        policy.validate("https://catalog.example.org/api/search?q=sample")
    }

    @Test
    fun rejectsHttp() {
        assertFailsWith<IllegalArgumentException> {
            policy.validate("http://catalog.example.org/api")
        }
    }

    @Test
    fun rejectsUnlistedHost() {
        assertFailsWith<IllegalArgumentException> {
            policy.validate("https://other.example.org/api")
        }
    }

    @Test
    fun rejectsLookalikeHost() {
        assertFailsWith<IllegalArgumentException> {
            policy.validate("https://catalog.example.org.attacker.test/api")
        }
    }
}
