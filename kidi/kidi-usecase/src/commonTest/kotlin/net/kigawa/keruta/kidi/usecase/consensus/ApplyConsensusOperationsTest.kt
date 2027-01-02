package net.kigawa.keruta.kidi.usecase.consensus

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.consensus.AddVerifierBinding
import net.kigawa.keruta.kidi.domain.consensus.AdvanceEpoch
import net.kigawa.keruta.kidi.domain.consensus.ConsensusLogEntry
import net.kigawa.keruta.kidi.domain.consensus.ConsensusState
import net.kigawa.keruta.kidi.domain.consensus.RegisterOperator
import net.kigawa.keruta.kidi.domain.consensus.RevokeCredential
import net.kigawa.keruta.kidi.domain.consensus.RevokeOperator
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.OperatorNotFoundErr
import net.kigawa.keruta.kidi.domain.err.VerifierBindingConflictErr
import net.kigawa.keruta.kidi.domain.operator.Operator
import net.kigawa.keruta.kidi.domain.operator.OperatorStatus
import net.kigawa.keruta.kidi.domain.verifier.VerifierBinding
import net.kigawa.keruta.kidi.usecase.FakeConsensusStateRepository
import net.kigawa.keruta.kidi.usecase.FakeCredentialRevocationRepository
import net.kigawa.keruta.kidi.usecase.FakeEpochStore
import net.kigawa.keruta.kidi.usecase.FakeOperatorRegistry
import net.kigawa.keruta.kidi.usecase.FakeRevocationAccumulatorRepository
import net.kigawa.keruta.kidi.usecase.FakeRevocationAccumulatorUpdater
import net.kigawa.keruta.kidi.usecase.FakeVerifierBindingRepository
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class ApplyConsensusOperationsTest {

    private val stateRepository = FakeConsensusStateRepository()
    private val operatorRegistry = FakeOperatorRegistry(setOf("op-a", "op-b", "op-c", "op-d"))
    private val verifierBindingRepository = FakeVerifierBindingRepository()
    private val credentialRevocationRepository = FakeCredentialRevocationRepository()
    private val revocationAccumulatorRepository = FakeRevocationAccumulatorRepository()
    private val revocationAccumulatorUpdater = FakeRevocationAccumulatorUpdater()
    private val epochStore = FakeEpochStore(initialEpoch = 1L)
    private val useCase = ApplyConsensusOperationsUseCaseImpl(
        consensusStateRepository = stateRepository,
        operatorRegistry = operatorRegistry,
        verifierBindingRepository = verifierBindingRepository,
        credentialRevocationRepository = credentialRevocationRepository,
        revocationAccumulatorRepository = revocationAccumulatorRepository,
        revocationAccumulatorUpdater = revocationAccumulatorUpdater,
        epochStore = epochStore,
    )

    private fun seed(vararg entries: ConsensusLogEntry) {
        stateRepository.state = ConsensusState(committed = entries.toList())
    }

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `確定ログが順次各レジストリへ適用されウォーターマークが進む`() = runTest {
        val operator = Operator(id = "op-x", publicKey = "pk-x", capabilities = setOf("issuer"))
        val binding = VerifierBinding(
            credentialId = "credential-1",
            kind = net.kigawa.keruta.kidi.domain.credential.CredentialKind.EMAIL,
            operatorId = "op-d",
        )
        seed(
            ConsensusLogEntry(1L, RegisterOperator(operator), 1000000L),
            ConsensusLogEntry(2L, AddVerifierBinding(binding), 1000001L),
            ConsensusLogEntry(3L, RevokeCredential("credential-2", reason = "compromised"), 1000002L),
            ConsensusLogEntry(4L, AdvanceEpoch(5L), 1000003L),
        )

        val state = useCase.execute().valueOrThrow()

        assertEquals(4L, state.appliedThrough)
        assertEquals(operator, operatorRegistry.operators["op-x"])
        assertEquals(binding, verifierBindingRepository.saved["credential-1"])
        val revocation = credentialRevocationRepository.findRevocation("credential-2").valueOrThrow()
        assertEquals(1000002L, revocation?.revokedAtEpochMs, "use committedAtEpochMs for determinism")
        assertEquals("compromised", revocation?.reason)
        val accumulator = revocationAccumulatorRepository.saved[1L]
        assertTrue(accumulator != null, "revocation accumulator must be updated for the epoch")
        assertEquals(1L, accumulator.version)
        assertEquals("credential-2", revocationAccumulatorUpdater.lastAddedCredentialId)
        assertEquals(5L, epochStore.epoch)
    }

    @Test
    fun `適用済みのエントリは再適用されない`() = runTest {
        seed(ConsensusLogEntry(1L, RevokeCredential("credential-1"), 1000000L))
        useCase.execute().valueOrThrow()

        // 2 回目はウォーターマークでスキップされる（再失効ならエラーになるところ）
        val state = useCase.execute().valueOrThrow()

        assertEquals(1L, state.appliedThrough)
        assertTrue(stateRepository.saveCount <= 2)
    }

    @Test
    fun `存在しない事業者の失効はエラーになり後続の適用は止まる`() = runTest {
        seed(
            ConsensusLogEntry(1L, RevokeOperator("ghost"), 1000000L),
            ConsensusLogEntry(2L, RegisterOperator(Operator("op-y", "pk-y")), 1000001L),
        )

        val err = useCase.execute().errOrThrow()

        assertTrue(err is OperatorNotFoundErr, "unexpected err: $err")
        assertEquals(0L, stateRepository.state.appliedThrough, "watermark must not advance")
        assertNull(operatorRegistry.operators["op-y"], "later entry must not be applied")
    }

    @Test
    fun `部分失敗後は失敗したエントリから再開できる`() = runTest {
        val binding = VerifierBinding(
            credentialId = "credential-1",
            kind = net.kigawa.keruta.kidi.domain.credential.CredentialKind.OTP,
            operatorId = "op-d",
        )
        seed(
            ConsensusLogEntry(1L, RegisterOperator(Operator("op-x", "pk-x")), 1000000L),
            ConsensusLogEntry(2L, AddVerifierBinding(binding), 1000001L),
        )
        verifierBindingRepository.failWith = VerifierBindingConflictErr()

        val err = useCase.execute().errOrThrow()
        assertTrue(err is VerifierBindingConflictErr, "unexpected err: $err")
        assertEquals(0L, stateRepository.state.appliedThrough)

        // 失敗要因が解消したら、登録済みエントリは冪等に再適用されて先へ進む
        verifierBindingRepository.failWith = null
        val state = useCase.execute().valueOrThrow()

        assertEquals(2L, state.appliedThrough)
        assertEquals(Operator("op-x", "pk-x"), operatorRegistry.operators["op-x"])
        assertEquals(binding, verifierBindingRepository.saved["credential-1"])
    }

    @Test
    fun `先に失効済みのcredentialの適用は成功する`() = runTest {
        credentialRevocationRepository.revoke(
            net.kigawa.keruta.kidi.domain.revocation.RevocationRecord("credential-1", 900000L),
        ).valueOrThrow()
        seed(ConsensusLogEntry(1L, RevokeCredential("credential-1"), 1000000L))

        val state = useCase.execute().valueOrThrow()

        assertEquals(1L, state.appliedThrough)
    }

    @Test
    fun `適用が終わっているときは何もしない`() = runTest {
        seed(ConsensusLogEntry(1L, RevokeOperator("op-x"), 1000000L))
        stateRepository.state = stateRepository.state.copy(appliedThrough = 1L)
        val savesBefore = stateRepository.saveCount

        val state = useCase.execute().valueOrThrow()

        assertEquals(1L, state.appliedThrough)
        assertEquals(savesBefore, stateRepository.saveCount, "must not rewrite state")
    }

    @Test
    fun `失効した事業者はactive集合から外れる`() = runTest {
        seed(ConsensusLogEntry(1L, RevokeOperator("op-b"), 1000000L))

        useCase.execute().valueOrThrow()

        assertEquals(OperatorStatus.REVOKED, operatorRegistry.operators["op-b"]?.status)
        assertTrue("op-b" !in operatorRegistry.activeOperatorIds().valueOrThrow())
        assertEquals(setOf("op-a", "op-c", "op-d"), operatorRegistry.activeOperatorIds().valueOrThrow())
    }
}
