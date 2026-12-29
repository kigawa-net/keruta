package net.kigawa.keruta.kidi.domain.consensus

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ConsensusRulesTest {

    @Test
    fun `quorumは事業者数の3分の2切り上げ`() {
        assertEquals(0, ConsensusRules.quorum(0))
        assertEquals(1, ConsensusRules.quorum(1))
        assertEquals(2, ConsensusRules.quorum(3))
        assertEquals(3, ConsensusRules.quorum(4))
        assertEquals(5, ConsensusRules.quorum(7))
        assertEquals(7, ConsensusRules.quorum(10))
    }

    @Test
    fun `nが3f1のときのquorumはkidi protocolsの2f1と一致する`() {
        // n = 3f + 1 → f = (n - 1) / 3、quorum = 2f + 1
        for (f in 1..5) {
            val n = 3 * f + 1
            assertEquals(2 * f + 1, ConsensusRules.quorum(n), "n=$n")
        }
    }

    @Test
    fun `leaderはactiveを辞書順に並べたラウンドロービン`() {
        val active = setOf("op-c", "op-a", "op-b")

        assertEquals("op-a", ConsensusRules.leader(active, 1))
        assertEquals("op-b", ConsensusRules.leader(active, 2))
        assertEquals("op-c", ConsensusRules.leader(active, 3))
        assertEquals("op-a", ConsensusRules.leader(active, 4))
    }

    @Test
    fun `activeが空ならleaderはnull`() {
        assertNull(ConsensusRules.leader(emptySet(), 1))
    }

    @Test
    fun `viewが進むとleaderが次の事業者になる`() {
        val active = setOf("op-c", "op-a", "op-b", "op-d")

        assertEquals("op-a", ConsensusRules.leader(active, 1, view = 0))
        assertEquals("op-b", ConsensusRules.leader(active, 1, view = 1))
        assertEquals("op-c", ConsensusRules.leader(active, 1, view = 2))
        assertEquals("op-a", ConsensusRules.leader(active, 1, view = 4))
        assertEquals("op-d", ConsensusRules.leader(active, 3, view = 1))
    }
}
