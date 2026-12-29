package net.kigawa.keruta.kidi.usecase.consensus

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.consensus.ConsensusState
import net.kigawa.keruta.kidi.domain.consensus.PendingProposal
import net.kigawa.keruta.kidi.domain.consensus.RegisterOperator
import net.kigawa.keruta.kidi.domain.consensus.ViewChange
import net.kigawa.keruta.kidi.domain.err.ConsensusSenderNotActiveErr
import net.kigawa.keruta.kidi.domain.err.ConsensusTransportErr
import net.kigawa.keruta.kidi.domain.err.ConsensusViewChangeTooEarlyErr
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

class StartViewChangeUseCaseTest {

    private val active = setOf("op-a", "op-b", "op-c", "op-d")
    private val stateRepository = FakeConsensusStateRepository()
    private val transport = FakeConsensusTransport()
    private val useCase = StartViewChangeUseCaseImpl(
        consensusStateRepository = stateRepository,
        consensusTransport = transport,
        operatorRegistry = FakeOperatorRegistry(active),
    )

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `timeout経過後にview changeを広送し自分の投票を記録する`() = runTest {
        stateRepository.state = ConsensusState(lastProgressAtEpochMs = 0L)

        val state = useCase.execute(StartViewChangeInput("op-b", 30000L)).valueOrThrow()

        assertEquals(ViewChange(1L, 1L, "op-b"), transport.broadcasted.single())
        assertEquals(setOf("op-b"), state.votesFor(1L))
        assertEquals(0L, state.view)
        assertEquals(30000L, state.lastProgressAtEpochMs)
    }

    @Test
    fun `timeout前はエラーになる`() = runTest {
        stateRepository.state = ConsensusState(lastProgressAtEpochMs = 0L)

        val err = useCase.execute(StartViewChangeInput("op-b", 29999L)).errOrThrow()

        assertTrue(err is ConsensusViewChangeTooEarlyErr, "unexpected err: $err")
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `quorumに達するとviewが進み保留提案と投票が破棄される`() = runTest {
        val operation = RegisterOperator(Operator("op-x", "pk-x"))
        stateRepository.state = ConsensusState(
            pending = mapOf(1L to PendingProposal(1L, operation)),
            lastProgressAtEpochMs = 0L,
            viewChangeVotes = mapOf(1L to setOf("op-a", "op-b")),
        )

        val state = useCase.execute(StartViewChangeInput("op-c", 100000L)).valueOrThrow()

        assertEquals(1L, state.view)
        assertTrue(state.pending.isEmpty(), "pending must be cleared")
        assertTrue(state.viewChangeVotes.isEmpty(), "votes must be cleared")
        assertEquals(100000L, state.lastProgressAtEpochMs)
        assertEquals(ViewChange(1L, 1L, "op-c"), transport.broadcasted.single())
    }

    @Test
    fun `activeでない事業者は開始できない`() = runTest {
        stateRepository.state = ConsensusState()

        val err = useCase.execute(StartViewChangeInput("intruder", 100000L)).errOrThrow()

        assertTrue(err is ConsensusSenderNotActiveErr, "unexpected err: $err")
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `広送失敗時は状態を保存しない`() = runTest {
        stateRepository.state = ConsensusState()
        transport.failWith = ConsensusTransportErr("network down")

        val err = useCase.execute(StartViewChangeInput("op-b", 100000L)).errOrThrow()

        assertTrue(err is ConsensusTransportErr, "unexpected err: $err")
        assertEquals(ConsensusState(), stateRepository.state, "state must not be saved")
    }
}
