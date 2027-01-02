package net.kigawa.keruta.kidi.usecase.privacy

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.RevocationAccumulatorInvalidErr
import net.kigawa.keruta.kidi.domain.err.RevocationAccumulatorUpdateErr
import net.kigawa.keruta.kidi.domain.privacy.RevocationAccumulator
import net.kigawa.keruta.kidi.usecase.FakeRevocationAccumulatorRepository
import net.kigawa.keruta.kidi.usecase.FakeRevocationAccumulatorUpdater
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

class UpdateRevocationAccumulatorUseCaseTest {

    private val repository = FakeRevocationAccumulatorRepository()
    private val updater = FakeRevocationAccumulatorUpdater()
    private val useCase = UpdateRevocationAccumulatorUseCaseImpl(
        accumulatorRepository = repository,
        accumulatorUpdater = updater,
    )

    private fun input(epoch: Long = 3L, credentialId: String = "credential-1") = UpdateRevocationAccumulatorInput(epoch, credentialId)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `初回は初期アキュムレータを作って失効を追加し保存する`() = runTest {
        val updated = useCase.execute(input()).valueOrThrow()

        assertEquals(3L, updated.epoch)
        assertEquals(1L, updated.version)
        assertTrue(updated.value.isNotBlank())
        assertEquals(updated, repository.saved[3L])
        assertEquals("credential-1", updater.lastAddedCredentialId)
    }

    @Test
    fun `既存アキュムレータに追加すると版が1つ上がる`() = runTest {
        val existing = RevocationAccumulator(epoch = 3L, version = 1L, value = "acc-3-v1")
        repository.save(existing).valueOrThrow()

        val updated = useCase.execute(input(credentialId = "credential-2")).valueOrThrow()

        assertEquals(2L, updated.version)
        assertEquals("credential-2", updater.lastAddedCredentialId)
        assertEquals(updated, repository.saved[3L])
    }

    @Test
    fun `同じcredentialの再追加は冪等で状態が変わらない`() = runTest {
        val first = useCase.execute(input()).valueOrThrow()
        val firstValue = updater.addCount
        val savedAfterFirst = repository.saved[3L]

        val second = useCase.execute(input()).valueOrThrow()

        assertEquals(first, second)
        assertEquals(savedAfterFirst, repository.saved[3L])
        assertEquals(firstValue + 1, updater.addCount)
    }

    @Test
    fun `空のcredentialIdや負のエポックはエラーになり更新しない`() = runTest {
        val blankIdErr = useCase.execute(input(credentialId = " ")).errOrThrow()
        val negativeEpochErr = useCase.execute(input(epoch = -1L)).errOrThrow()

        assertTrue(blankIdErr is RevocationAccumulatorInvalidErr, "unexpected err: $blankIdErr")
        assertTrue(negativeEpochErr is RevocationAccumulatorInvalidErr, "unexpected err: $negativeEpochErr")
        assertEquals(0, updater.addCount)
    }

    @Test
    fun `保存済みアキュムレータが不整合ならエラーになる`() = runTest {
        repository.save(RevocationAccumulator(epoch = 3L, version = 1L, value = " ")).valueOrThrow()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is RevocationAccumulatorInvalidErr, "unexpected err: $err")
        assertEquals(0, updater.addCount)
    }

    @Test
    fun `初期アキュムレータの生成失敗はRevocationAccumulatorUpdateErrになる`() = runTest {
        updater.initialFailWith = RevocationAccumulatorUpdateErr("initial failed")

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is RevocationAccumulatorUpdateErr, "unexpected err: $err")
        assertEquals("initial failed", err.message)
    }

    @Test
    fun `更新失敗はRevocationAccumulatorUpdateErrになる`() = runTest {
        updater.addFailWith = RevocationAccumulatorUpdateErr("add failed")

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is RevocationAccumulatorUpdateErr, "unexpected err: $err")
        assertEquals("add failed", err.message)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun `アップデータが不整合な結果を返すとエラーになる`() = runTest {
        val inconsistentInitials = listOf(
            RevocationAccumulator(epoch = 2L, version = 0L, value = "v0"),
            RevocationAccumulator(epoch = 3L, version = -1L, value = "v0"),
            RevocationAccumulator(epoch = 3L, version = 0L, value = " "),
        )
        for (invalid in inconsistentInitials) {
            updater.initialResultOverride = invalid

            val err = useCase.execute(input()).errOrThrow()

            assertTrue(err is RevocationAccumulatorUpdateErr, "unexpected err: $err")
        }
        updater.initialResultOverride = null

        val inconsistentAdds = listOf(
            // epoch 不一致
            UpdaterScenario(
                existing = RevocationAccumulator(epoch = 3L, version = 0L, value = "v0"),
                updated = RevocationAccumulator(epoch = 2L, version = 1L, value = "v1"),
            ),
            // 値が空
            UpdaterScenario(
                existing = RevocationAccumulator(epoch = 3L, version = 0L, value = "v0"),
                updated = RevocationAccumulator(epoch = 3L, version = 1L, value = " "),
            ),
            // 版が下がる
            UpdaterScenario(
                existing = RevocationAccumulator(epoch = 3L, version = 1L, value = "v1"),
                updated = RevocationAccumulator(epoch = 3L, version = 0L, value = "v2"),
            ),
            // 版が2つ進む
            UpdaterScenario(
                existing = RevocationAccumulator(epoch = 3L, version = 0L, value = "v0"),
                updated = RevocationAccumulator(epoch = 3L, version = 2L, value = "v2"),
            ),
        )
        for (scenario in inconsistentAdds) {
            repository.saved.clear()
            repository.save(scenario.existing).valueOrThrow()
            updater.addResultOverride = scenario.updated

            val err = useCase.execute(input()).errOrThrow()

            assertTrue(err is RevocationAccumulatorUpdateErr, "unexpected err: $err")
            assertNotNull(repository.saved[3L])
        }
    }

    private data class UpdaterScenario(
        val existing: RevocationAccumulator,
        val updated: RevocationAccumulator,
    )
}
