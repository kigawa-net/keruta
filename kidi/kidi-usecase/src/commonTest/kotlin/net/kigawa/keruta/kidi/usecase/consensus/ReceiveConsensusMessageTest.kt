package net.kigawa.keruta.kidi.usecase.consensus

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.consensus.Commit
import net.kigawa.keruta.kidi.domain.consensus.ConsensusLogEntry
import net.kigawa.keruta.kidi.domain.consensus.ConsensusMessage
import net.kigawa.keruta.kidi.domain.consensus.ConsensusState
import net.kigawa.keruta.kidi.domain.consensus.PendingProposal
import net.kigawa.keruta.kidi.domain.consensus.PrePrepare
import net.kigawa.keruta.kidi.domain.consensus.Prepare
import net.kigawa.keruta.kidi.domain.consensus.RegisterOperator
import net.kigawa.keruta.kidi.domain.consensus.RevokeOperator
import net.kigawa.keruta.kidi.domain.consensus.ViewChange
import net.kigawa.keruta.kidi.domain.err.ConsensusNotLeaderErr
import net.kigawa.keruta.kidi.domain.err.ConsensusOperationPendingErr
import net.kigawa.keruta.kidi.domain.err.ConsensusSenderNotActiveErr
import net.kigawa.keruta.kidi.domain.err.ConsensusSequenceInvalidErr
import net.kigawa.keruta.kidi.domain.err.ConsensusViewInvalidErr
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

class ReceiveConsensusMessageTest {

    private val active = setOf("op-a", "op-b", "op-c", "op-d")
    private val operation = RegisterOperator(Operator(id = "op-e", publicKey = "pk-op-e"))

    private val stateRepository = FakeConsensusStateRepository()
    private val transport = FakeConsensusTransport()
    private val useCase = ReceiveConsensusMessageUseCaseImpl(
        consensusStateRepository = stateRepository,
        consensusTransport = transport,
        operatorRegistry = FakeOperatorRegistry(active),
    )

    private fun seedPending(
        prepares: Set<String> = emptySet(),
        commits: Set<String> = emptySet(),
        operation: net.kigawa.keruta.kidi.domain.consensus.ConsensusOperation = this.operation,
    ) {
        stateRepository.state = ConsensusState(
            pending = mapOf(
                1L to PendingProposal(1L, operation, prepares, commits),
            ),
        )
    }

    private suspend fun receive(
        ownOperatorId: String,
        message: net.kigawa.keruta.kidi.domain.consensus.ConsensusMessage,
        currentTimeMs: Long = 1000000L,
    ) = useCase.execute(ReceiveConsensusMessageInput(ownOperatorId, message, currentTimeMs))

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `PrePrepareを受理するとPrepareが広送られ自分の投票とleaderの投票が記録される`() = runTest {
        val state = receive("op-b", PrePrepare(1L, operation, "op-a")).valueOrThrow()

        // leader の受理投票（PrePrepare 由来）と自分の投票が含まれる
        assertEquals(setOf("op-a", "op-b"), state.pending.getValue(1L).prepares)
        assertEquals(listOf<ConsensusMessage>(Prepare(1L, "op-b")), transport.broadcasted)
    }

    @Test
    fun `leaderでないsenderのPrePrepareはエラーになる`() = runTest {
        val err = receive("op-b", PrePrepare(1L, operation, "op-b")).errOrThrow()

        assertTrue(err is ConsensusNotLeaderErr, "unexpected err: $err")
        assertTrue(stateRepository.state.pending.isEmpty())
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `activeでないsenderのメッセージはエラーになる`() = runTest {
        val prePrepare = receive("op-b", PrePrepare(1L, operation, "intruder")).errOrThrow()
        assertTrue(prePrepare is ConsensusSenderNotActiveErr, "unexpected err: $prePrepare")

        seedPending()
        val prepare = receive("intruder", Prepare(1L, "intruder")).errOrThrow()
        assertTrue(prepare is ConsensusSenderNotActiveErr, "unexpected err: $prepare")
    }

    @Test
    fun `次シーケンスより先のメッセージはエラーになる`() = runTest {
        stateRepository.state = ConsensusState(
            committed = listOf(ConsensusLogEntry(1L, operation, 900000L)),
        )

        // nextSequence は 2。leader（op-c）からの sequence 3 は先取りできない
        val err = receive("op-b", PrePrepare(3L, operation, "op-c")).errOrThrow()

        assertTrue(err is ConsensusSequenceInvalidErr, "unexpected err: $err")
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `確定済みシーケンスの古いメッセージは無視される`() = runTest {
        stateRepository.state = ConsensusState(
            committed = listOf(ConsensusLogEntry(1L, operation, 900000L)),
        )

        // 確定済み sequence 1 の再配信（確定後の自他 Commit など）はエラーにしない
        val state = receive("op-b", Prepare(1L, "op-c")).valueOrThrow()

        assertTrue(state.committed.isNotEmpty())
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `同一シーケンスで異なるオペレーションはエラーになる`() = runTest {
        seedPending(operation = operation)

        val err = receive("op-b", PrePrepare(1L, RevokeOperator("op-x"), "op-a")).errOrThrow()

        assertTrue(err is ConsensusOperationPendingErr, "unexpected err: $err")
    }

    @Test
    fun `重複したPrePrepareは冪等に処理される`() = runTest {
        seedPending(prepares = setOf("op-a", "op-b"))

        val state = receive("op-b", PrePrepare(1L, operation, "op-a")).valueOrThrow()

        assertEquals(setOf("op-a", "op-b"), state.pending.getValue(1L).prepares)
        assertTrue(transport.broadcasted.isEmpty(), "must not rebroadcast")
    }

    @Test
    fun `Prepareがquorumに達するとCommitが広送される`() = runTest {
        seedPending(prepares = setOf("op-a", "op-b"))

        val state = receive("op-c", Prepare(1L, "op-c")).valueOrThrow()

        val pending = state.pending.getValue(1L)
        assertEquals(setOf("op-a", "op-b", "op-c"), pending.prepares)
        assertEquals(setOf("op-c"), pending.commits, "own commit vote")
        assertEquals(listOf<ConsensusMessage>(Commit(1L, "op-c")), transport.broadcasted)
    }

    @Test
    fun `Prepareがquorum未満ならCommitは広送られない`() = runTest {
        seedPending(prepares = setOf("op-a"))

        val state = receive("op-b", Prepare(1L, "op-b")).valueOrThrow()

        val pending = state.pending.getValue(1L)
        assertEquals(setOf("op-a", "op-b"), pending.prepares)
        assertTrue(pending.commits.isEmpty())
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `Commitがquorumに達すると確定ログに追加される`() = runTest {
        seedPending(prepares = setOf("op-a", "op-b", "op-c"), commits = setOf("op-a", "op-b"))

        val state = receive("op-c", Commit(1L, "op-c"), currentTimeMs = 1500000L).valueOrThrow()

        val entry = state.committed.single()
        assertEquals(1L, entry.sequence)
        assertEquals(operation, entry.operation)
        assertEquals(1500000L, entry.committedAtEpochMs)
        assertTrue(state.pending.isEmpty(), "pending must be cleared")
    }

    @Test
    fun `Commitがquorum未満では確定しない`() = runTest {
        seedPending(prepares = setOf("op-a", "op-b", "op-c"), commits = setOf("op-a"))

        val state = receive("op-b", Commit(1L, "op-b")).valueOrThrow()

        assertTrue(state.committed.isEmpty(), "must not commit below quorum")
        assertEquals(setOf("op-a", "op-b"), state.pending.getValue(1L).commits)
    }

    @Test
    fun `重複したCommitは冪等に処理される`() = runTest {
        seedPending(prepares = setOf("op-a", "op-b", "op-c"), commits = setOf("op-a"))

        val state = receive("op-a", Commit(1L, "op-a")).valueOrThrow()

        assertEquals(setOf("op-a"), state.pending.getValue(1L).commits)
        assertTrue(state.committed.isEmpty())
        assertEquals(0, stateRepository.saveCount, "state must not be rewritten")
    }

    @Test
    fun `確定したあとは次のシーケンスの提案を受け付ける`() = runTest {
        stateRepository.state = ConsensusState(
            committed = listOf(
                ConsensusLogEntry(1L, operation, 900000L),
                ConsensusLogEntry(2L, operation, 900001L),
            ),
        )

        // nextSequence は 3、leader は op-c
        val state = receive("op-b", PrePrepare(3L, RevokeOperator("op-x"), "op-c")).valueOrThrow()

        assertEquals(3L, state.pending.keys.single())
        assertEquals(listOf<ConsensusMessage>(Prepare(3L, "op-b")), transport.broadcasted)
    }

    @Test
    fun `ViewChangeのquorumでviewが進み保留提案が破棄される`() = runTest {
        stateRepository.state = ConsensusState(
            pending = mapOf(1L to PendingProposal(1L, operation)),
            viewChangeVotes = mapOf(1L to setOf("op-a", "op-b")),
        )

        val state = receive("op-c", ViewChange(1L, 1L, "op-c"), currentTimeMs = 2000000L).valueOrThrow()

        assertEquals(1L, state.view)
        assertTrue(state.pending.isEmpty(), "pending must be cleared")
        assertTrue(state.viewChangeVotes.isEmpty(), "votes must be cleared")
        assertEquals(2000000L, state.lastProgressAtEpochMs)
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `ViewChangeがquorum未満なら投票だけ記録される`() = runTest {
        stateRepository.state = ConsensusState(
            viewChangeVotes = mapOf(1L to setOf("op-a")),
        )

        val state = receive("op-b", ViewChange(1L, 1L, "op-b")).valueOrThrow()

        assertEquals(0L, state.view)
        assertEquals(setOf("op-a", "op-b"), state.votesFor(1L))
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `重複したViewChangeは冪等に処理される`() = runTest {
        stateRepository.state = ConsensusState(
            viewChangeVotes = mapOf(1L to setOf("op-a")),
        )

        val state = receive("op-a", ViewChange(1L, 1L, "op-a")).valueOrThrow()

        assertEquals(setOf("op-a"), state.votesFor(1L))
        assertEquals(0, stateRepository.saveCount, "state must not be rewritten")
    }

    @Test
    fun `古い対象viewのViewChangeは無視される`() = runTest {
        stateRepository.state = ConsensusState(view = 1L)

        val state = receive("op-b", ViewChange(1L, 1L, "op-b")).valueOrThrow()

        assertEquals(1L, state.view)
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `飛び越える対象viewのViewChangeはエラーになる`() = runTest {
        val err = receive("op-b", ViewChange(2L, 1L, "op-b")).errOrThrow()

        assertTrue(err is ConsensusViewInvalidErr, "unexpected err: $err")
    }

    @Test
    fun `未来のviewのPrePrepareはエラーになる`() = runTest {
        val err = receive("op-b", PrePrepare(1L, operation, "op-b", view = 1L)).errOrThrow()

        assertTrue(err is ConsensusViewInvalidErr, "unexpected err: $err")
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `古いviewのメッセージは無視される`() = runTest {
        stateRepository.state = ConsensusState(view = 1L)

        val state = receive("op-b", PrePrepare(1L, operation, "op-a", view = 0L)).valueOrThrow()

        assertTrue(state.pending.isEmpty())
        assertTrue(transport.broadcasted.isEmpty())
    }

    @Test
    fun `view1では新しいleaderのPrePrepareを受け付ける`() = runTest {
        stateRepository.state = ConsensusState(view = 1L)

        val state = receive("op-c", PrePrepare(1L, operation, "op-b", view = 1L)).valueOrThrow()

        assertEquals(setOf("op-b", "op-c"), state.pending.getValue(1L).prepares)
        assertEquals(listOf<ConsensusMessage>(Prepare(1L, "op-c", view = 1L)), transport.broadcasted)
    }

    @Test
    fun `view1では旧leaderのPrePrepareは拒否される`() = runTest {
        stateRepository.state = ConsensusState(view = 1L)

        val err = receive("op-c", PrePrepare(1L, operation, "op-a", view = 1L)).errOrThrow()

        assertTrue(err is ConsensusNotLeaderErr, "unexpected err: $err")
    }

    @Test
    fun `状態が進むとlastProgressAtが更新される`() = runTest {
        val state = receive("op-b", PrePrepare(1L, operation, "op-a"), currentTimeMs = 1234567L).valueOrThrow()

        assertEquals(1234567L, state.lastProgressAtEpochMs)
    }
}
