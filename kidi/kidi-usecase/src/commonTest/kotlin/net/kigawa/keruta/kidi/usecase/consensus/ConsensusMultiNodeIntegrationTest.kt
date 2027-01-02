package net.kigawa.keruta.kidi.usecase.consensus

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.consensus.ConsensusRules
import net.kigawa.keruta.kidi.domain.consensus.RegisterOperator
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.operator.Operator
import net.kigawa.keruta.kidi.infra.consensus.InMemoryConsensusTransport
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
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * 4 事業者ノードによる分散合意の統合テスト（Phase 8-3）。
 *
 * 各ノードが独自の合意状態・レジストリを持ち、共有する
 * [InMemoryConsensusTransport]（プロセス内ネットワーク）で
 * PrePrepare / Prepare / Commit を交換する。
 */
class ConsensusMultiNodeIntegrationTest {

    private val active = setOf("op-a", "op-b", "op-c", "op-d")
    private val now = 1000000L

    private class Node(
        val id: String,
        transport: InMemoryConsensusTransport,
        active: Set<String>,
        now: Long,
        online: Boolean = true,
    ) {
        val stateRepository = FakeConsensusStateRepository()
        val operatorRegistry = FakeOperatorRegistry(active)
        val bindingRepository = FakeVerifierBindingRepository()
        val revocationRepository = FakeCredentialRevocationRepository()
        val revocationAccumulatorRepository = FakeRevocationAccumulatorRepository()
        val revocationAccumulatorUpdater = FakeRevocationAccumulatorUpdater()
        val epochStore = FakeEpochStore(initialEpoch = 1L)

        val propose = ProposeConsensusOperationUseCaseImpl(stateRepository, transport, operatorRegistry)
        val startViewChange = StartViewChangeUseCaseImpl(stateRepository, transport, operatorRegistry)
        val receive = ReceiveConsensusMessageUseCaseImpl(stateRepository, transport, operatorRegistry)
        val apply = ApplyConsensusOperationsUseCaseImpl(
            consensusStateRepository = stateRepository,
            operatorRegistry = operatorRegistry,
            verifierBindingRepository = bindingRepository,
            credentialRevocationRepository = revocationRepository,
            revocationAccumulatorRepository = revocationAccumulatorRepository,
            revocationAccumulatorUpdater = revocationAccumulatorUpdater,
            epochStore = epochStore,
        )

        init {
            if (online) {
                transport.subscribe { message ->
                    receive.execute(ReceiveConsensusMessageInput(id, message, now)).valueOrThrow()
                }
            }
        }
    }

    private fun nodes(transport: InMemoryConsensusTransport, offline: Set<String> = emptySet()): List<Node> = active.sorted().map { Node(it, transport, active, now, online = it !in offline) }

    @Test
    fun `4ノードが提案から確定適用まで揃う`() = runTest {
        val transport = InMemoryConsensusTransport()
        val nodes = nodes(transport)
        val operator = Operator(id = "op-x", publicKey = "pk-x", capabilities = setOf("issuer"))
        val operation = RegisterOperator(operator)

        // leader（op-a、sequence 1）が提案
        nodes[0].propose.execute(ProposeConsensusOperationInput("op-a", operation, now)).valueOrThrow()
        val delivered = transport.drain()
        assertTrue(delivered > 0, "messages must be exchanged")

        for (node in nodes) {
            val state = node.stateRepository.state
            assertEquals(1, state.committed.size, "node ${node.id} must commit")
            assertEquals(operation, state.committed[0].operation, "node ${node.id}")
            assertTrue(state.pending.isEmpty(), "node ${node.id} must clear pending")
        }

        for (node in nodes) {
            node.apply.execute().valueOrThrow()
            assertEquals(operator, node.operatorRegistry.operators["op-x"], "node ${node.id}")
            assertEquals(1L, node.stateRepository.state.appliedThrough, "node ${node.id}")
        }
    }

    @Test
    fun `1ノードが停止してもquorumで確定できる`() = runTest {
        val transport = InMemoryConsensusTransport()
        val nodes = nodes(transport, offline = setOf("op-d"))
        val operation = RegisterOperator(Operator(id = "op-x", publicKey = "pk-x"))

        nodes[0].propose.execute(ProposeConsensusOperationInput("op-a", operation, now)).valueOrThrow()
        transport.drain()

        for (node in nodes.filter { it.id != "op-d" }) {
            assertEquals(1, node.stateRepository.state.committed.size, "node ${node.id} must commit")
            node.apply.execute().valueOrThrow()
            assertEquals(operation.operator, node.operatorRegistry.operators["op-x"], "node ${node.id}")
        }

        // 停止ノードは状態を持たない（復帰・同期は後続フェーズ）
        val offline = nodes.first { it.id == "op-d" }
        assertTrue(offline.stateRepository.state.committed.isEmpty())
        assertEquals(0L, offline.stateRepository.state.appliedThrough)
    }

    @Test
    fun `leaderが交代して次のシーケンスも確定する`() = runTest {
        val transport = InMemoryConsensusTransport()
        val nodes = nodes(transport)
        val first = RegisterOperator(Operator(id = "op-x", publicKey = "pk-x"))
        val second = RegisterOperator(Operator(id = "op-y", publicKey = "pk-y"))

        nodes[0].propose.execute(ProposeConsensusOperationInput("op-a", first, now)).valueOrThrow()
        transport.drain()
        // sequence 2 の leader は op-b（ラウンドロービン）
        nodes[1].propose.execute(ProposeConsensusOperationInput("op-b", second, now + 1)).valueOrThrow()
        transport.drain()

        for (node in nodes) {
            val state = node.stateRepository.state
            assertEquals(listOf(1L, 2L), state.committed.map { it.sequence }, "node ${node.id}")
            assertEquals(first, state.committed[0].operation, "node ${node.id}")
            assertEquals(second, state.committed[1].operation, "node ${node.id}")

            node.apply.execute().valueOrThrow()
            assertEquals(2L, node.stateRepository.state.appliedThrough, "node ${node.id}")
            assertEquals(first.operator, node.operatorRegistry.operators["op-x"], "node ${node.id}")
            assertEquals(second.operator, node.operatorRegistry.operators["op-y"], "node ${node.id}")
        }
    }

    @Test
    fun `leaderが停止してもview changeで新しいleaderが確定できる`() = runTest {
        val transport = InMemoryConsensusTransport()
        val nodes = nodes(transport, offline = setOf("op-a"))
        val operation = RegisterOperator(Operator(id = "op-x", publicKey = "pk-x"))
        val online = nodes.filter { it.id != "op-a" }

        // op-a（view0 の leader）はオフライン。timeout 後に残り 3 事業者が view change を開始
        val changeTime = now + ConsensusRules.VIEW_CHANGE_TIMEOUT_MS
        for (node in online) {
            node.startViewChange.execute(StartViewChangeInput(node.id, changeTime)).valueOrThrow()
        }
        transport.drain()

        for (node in online) {
            val state = node.stateRepository.state
            assertEquals(1L, state.view, "node ${node.id} must move to view 1")
            assertTrue(state.viewChangeVotes.isEmpty(), "node ${node.id}")
        }

        // view1 の leader は op-b
        val newLeader = online.first { it.id == "op-b" }
        newLeader.propose.execute(ProposeConsensusOperationInput("op-b", operation, changeTime + 1)).valueOrThrow()
        transport.drain()

        for (node in online) {
            val state = node.stateRepository.state
            assertEquals(1, state.committed.size, "node ${node.id} must commit in view 1")
            assertEquals(operation, state.committed[0].operation, "node ${node.id}")
            node.apply.execute().valueOrThrow()
            assertEquals(operation.operator, node.operatorRegistry.operators["op-x"], "node ${node.id}")
        }

        // 停止していた op-a は旧 view のまま（復帰・同期は後続フェーズ）
        val offline = nodes.first { it.id == "op-a" }
        assertEquals(0L, offline.stateRepository.state.view)
        assertTrue(offline.stateRepository.state.committed.isEmpty())
    }
}

private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
    is Res.Ok -> value
    is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
}
