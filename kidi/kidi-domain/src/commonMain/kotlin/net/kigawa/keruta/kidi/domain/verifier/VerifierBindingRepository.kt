package net.kigawa.keruta.kidi.domain.verifier

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.VerifierBindingConflictErr
import net.kigawa.kodel.api.err.Res

/**
 * VerifierBinding の保存ポート（kidi-design.md §8）。
 *
 * 追加・変更・削除はユーザーが行い、確定したオペレーションとして
 * 分散合意経由で記録される（kidi-identity-lifecycle.md §3-1）。
 * 保持するのは識別子のみ（kidi-design.md §12）。
 */
interface VerifierBindingRepository {

    /**
     * Binding を保存する。
     * 同一内容の再保存は冪等。同一 credentialId で異なる内容の場合は
     * [VerifierBindingConflictErr] を返す。
     */
    fun save(binding: VerifierBinding): Res<Unit, KidiErr>

    /** credentialId の Binding を参照する。無ければ null。 */
    fun find(credentialId: String): Res<VerifierBinding?, KidiErr>
}
