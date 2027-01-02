package net.kigawa.keruta.kidi.usecase.privacy

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.RevocationAccumulatorInvalidErr
import net.kigawa.keruta.kidi.domain.err.RevocationAccumulatorNotFoundErr
import net.kigawa.keruta.kidi.domain.err.RevocationWitnessGenerationErr
import net.kigawa.keruta.kidi.domain.err.RevocationWitnessInvalidErr
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredential
import net.kigawa.keruta.kidi.domain.privacy.RevocationAccumulator
import net.kigawa.keruta.kidi.domain.privacy.RevocationWitness
import net.kigawa.keruta.kidi.usecase.FakeRevocationAccumulatorRepository
import net.kigawa.keruta.kidi.usecase.FakeRevocationWitnessProvider
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class CreateRevocationWitnessUseCaseTest {

    private val accumulator = RevocationAccumulator(epoch = 3L, version = 1L, value = "acc-3-value")
    private val repository = FakeRevocationAccumulatorRepository(listOf(accumulator))
    private val provider = FakeRevocationWitnessProvider()
    private val useCase = CreateRevocationWitnessUseCaseImpl(
        accumulatorRepository = repository,
        witnessProvider = provider,
    )

    private val credential = AnonymousCredential(
        credentialSecret = "top-secret",
        epoch = 3L,
        claims = emptyList(),
    )

    private fun input(credential: AnonymousCredential = this.credential, epoch: Long = 3L) = CreateRevocationWitnessInput(credential, epoch)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `現アキュムレータからwitnessを生成し秘密を含まない`() = runTest {
        val witness = useCase.execute(input()).valueOrThrow()

        assertEquals(3L, witness.epoch)
        assertEquals(1L, witness.version)
        assertEquals("witness-acc-3-value", witness.value)
        assertEquals(accumulator, provider.lastAccumulator)
        assertEquals(credential, provider.lastCredential)

        val json = Json.encodeToString(witness)
        assertTrue(json.contains("\"epoch\":3"), json)
        assertTrue(json.contains("\"version\":1"), json)
        assertFalse(json.contains("top-secret"), json)
        assertFalse(json.contains("credentialId"), json)
    }

    @Test
    fun `空の秘密やエポック不一致の資格情報はエラーになる`() = runTest {
        val blankSecretErr = useCase.execute(
            input(credential = credential.copy(credentialSecret = " ")),
        ).errOrThrow()
        val wrongEpochErr = useCase.execute(input(epoch = 2L)).errOrThrow()

        assertTrue(blankSecretErr is RevocationWitnessInvalidErr, "unexpected err: $blankSecretErr")
        assertTrue(wrongEpochErr is RevocationWitnessInvalidErr, "unexpected err: $wrongEpochErr")
        assertNull(provider.lastAccumulator)
    }

    @Test
    fun `現エポックのアキュムレータがないとエラーになる`() = runTest {
        repository.saved.clear()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is RevocationAccumulatorNotFoundErr, "unexpected err: $err")
        assertNull(provider.lastAccumulator)
    }

    @Test
    fun `アキュムレータが不整合ならエラーになる`() = runTest {
        repository.save(accumulator.copy(value = " ")).valueOrThrow()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is RevocationAccumulatorInvalidErr, "unexpected err: $err")
        assertNull(provider.lastAccumulator)
    }

    @Test
    fun `witness生成の失敗はRevocationWitnessGenerationErrになる`() = runTest {
        provider.failWith = RevocationWitnessGenerationErr("witness failed")

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is RevocationWitnessGenerationErr, "unexpected err: $err")
        assertEquals("witness failed", err.message)
    }

    @Test
    fun `生成されたwitnessがアキュムレータと不整合ならエラーになる`() = runTest {
        val inconsistent = listOf(
            RevocationWitness(epoch = 2L, version = 1L, value = "w"),
            RevocationWitness(epoch = 3L, version = 2L, value = "w"),
            RevocationWitness(epoch = 3L, version = 1L, value = " "),
        )

        for (witness in inconsistent) {
            provider.resultOverride = witness

            val err = useCase.execute(input()).errOrThrow()

            assertTrue(err is RevocationWitnessGenerationErr, "unexpected err: $err")
        }
    }
}
