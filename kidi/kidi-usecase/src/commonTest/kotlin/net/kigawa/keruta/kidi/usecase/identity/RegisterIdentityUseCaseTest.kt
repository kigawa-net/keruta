package net.kigawa.keruta.kidi.usecase.identity

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.identity.GlobalId
import net.kigawa.keruta.kidi.domain.identity.GlobalIdGenerator
import net.kigawa.keruta.kidi.domain.identity.IdentityKind
import net.kigawa.keruta.kidi.usecase.FakeIdentityRepository
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class RegisterIdentityUseCaseTest {

    private class FakeGlobalIdGenerator : GlobalIdGenerator {
        private var counter = 0
        override fun generate(): GlobalId = GlobalId("generated-${counter++}")
    }

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    @Test
    fun `GlobalIdとKindを持つIdentityが登録される`() = runTest {
        val repository = FakeIdentityRepository()
        val useCase = RegisterIdentityUseCaseImpl(FakeGlobalIdGenerator(), repository)

        val identity = useCase.execute(RegisterIdentityInput(IdentityKind.USER)).valueOrThrow()

        assertEquals("generated-0", identity.globalId.value)
        assertEquals(IdentityKind.USER, identity.kind)
        assertTrue(identity.credentials.isEmpty())
    }

    @Test
    fun `登録されたIdentityはレポジトリから取得できる`() = runTest {
        val repository = FakeIdentityRepository()
        val useCase = RegisterIdentityUseCaseImpl(FakeGlobalIdGenerator(), repository)

        val identity = useCase.execute(RegisterIdentityInput(IdentityKind.ORGANIZATION)).valueOrThrow()

        val fetched = repository.find(identity.globalId).valueOrThrow()
        assertEquals(identity, fetched)
    }
}
