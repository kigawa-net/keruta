package net.kigawa.keruta.kidi.usecase.consensus

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.consensus.ConsensusMessage
import net.kigawa.keruta.kidi.domain.consensus.ConsensusState
import net.kigawa.keruta.kidi.domain.consensus.PendingProposal
import net.kigawa.keruta.kidi.domain.consensus.PrePrepare
import net.kigawa.keruta.kidi.domain.consensus.RegisterOperator
import net.kigawa.keruta.kidi.domain.err.ConsensusNotLeaderErr
import net.kigawa.keruta.kidi.domain.err.ConsensusOperationPendingErr
import net.kigawa.keruta.kidi.domain.err.ConsensusSenderNotActiveErr
import net.kigawa.keruta.kidi.domain.err.ConsensusTransportErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.operator.Operator
import net.kigawa.keruta.kidi.usecase.FakeConsensusStateRepository
import net.kigawa.keruta.kidi.usecase.FakeConsensusTransport
import net.kigawa.keruta.kidi.usecase.FakeOperatorRegistry
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class ProposeConsensusOperationTest {

    private val active = setOf("op-a", "op-b", "op-c", "op-d")
    private val stateRepository = FakeConsensusStateRepository()
    private val transport = FakeConsensusTransport()
    private val useCase = ProposeConsensusOperationUseCaseImpl(
        consensusStateRepository = stateRepository,
        consensusTransport = transport,
        operatorRegistry = FakeOperatorRegistry(active),
    )

    private val operation = RegisterOperator(Operator(id = "op-e", publicKey = "pk-op-e"))

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `leaderが提案すると保留提案が作られPrePrepareが広送される`() = runTest {
        val state = useCase
            .execute(ProposeConsensusOperationInput("op-a", operation, 1000000L))
            .valueOrThrow()

        val pending = state.pending.getValue(1L)
        assertEquals(operation, pending.operation)
        assertEquals(setOf("op-a"), pending.prepares, "leader's own prepare vote")
        assertTrue(pending.commits.isEmpty())
        assertEquals(
            listOf<ConsensusMessage>(PrePrepare(1L, operation, "op-a")),
            transport.broadcasted,
        )
        assertEquals(state, stateRepository.state)
    }

    @Test
    fun `非leaderの提案はエラーになる`() = runTest {
        val err = useCase
            .execute(ProposeConsensusOperationInput("op-b", operation, 1000000L))
            .errOrThrow()

        assertTrue(err is ConsensusNotLeaderErr, "unexpected err: $err")
        assertTrue(stateRepository.state.pending.isEmpty())
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `activeでない事業者の提案はエラーになる`() = runTest {
        val err = useCase
            .execute(ProposeConsensusOperationInput("intruder", operation, 1000000L))
            .errOrThrow()

        assertTrue(err is ConsensusSenderNotActiveErr, "unexpected err: $err")
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `同一シーケンスの重複提案はエラーになる`() = runTest {
        useCase.execute(ProposeConsensusOperationInput("op-a", operation, 1000000L)).valueOrThrow()

        val err = useCase
            .execute(ProposeConsensusOperationInput("op-a", operation, 1000001L))
            .errOrThrow()

        assertTrue(err is ConsensusOperationPendingErr, "unexpected err: $err")
    }

    @Test
    fun `広送失敗時は状態を保存せず再提案できる`() = runTest {
        transport.failWith = ConsensusTransportErr("network down")

        val err = useCase
            .execute(ProposeConsensusOperationInput("op-a", operation, 1000000L))
            .errOrThrow()

        assertTrue(err is ConsensusTransportErr, "unexpected err: $err")
        assertEquals(ConsensusState(), stateRepository.state, "state must not be saved")
    }

    @Test
    fun `確定ログがあると次のシーケンスを提案する`() = runTest {
        val committed = ConsensusState(
            committed = listOf(
                net.kigawa.keruta.kidi.domain.consensus.ConsensusLogEntry(1L, operation, 900000L),
            ),
        )
        val repositoryWithHistory = FakeConsensusStateRepository(committed)
        val useCaseWithHistory = ProposeConsensusOperationUseCaseImpl(
            consensusStateRepository = repositoryWithHistory,
            consensusTransport = transport,
            operatorRegistry = FakeOperatorRegistry(active),
        )

        val state = useCaseWithHistory
            .execute(ProposeConsensusOperationInput("op-b", operation, 1000000L))
            .valueOrThrow()

        assertEquals(2L, state.pending.keys.single())
        val pending = state.pending.getValue(2L)
        assertEquals(PendingProposal(2L, operation, setOf("op-b")), pending)
        assertEquals<ConsensusMessage>(PrePrepare(2L, operation, "op-b"), transport.broadcasted.last())
    }
}
