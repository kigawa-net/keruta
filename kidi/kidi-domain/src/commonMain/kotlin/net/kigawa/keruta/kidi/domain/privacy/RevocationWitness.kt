package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 失効アキュムレータの非会員 witness（端末のみが保持する）。
 *
 * 提示する資格情報が失効していないことを証明するための材料。credentialId や
 * credential の秘密は含めず、提示の proof 生成にだけ使う（kidi-privacy.md §6）。
 * アキュムレータが更新された場合は現在の版に対応する witness が必要になる。
 *
 * @param epoch 対応するアキュムレータのエポック
 * @param version 対応するアキュムレータの版
 * @param value witness の値（暗号方式は実装側の責務）
 */
@Serializable
data class RevocationWitness(
    val epoch: Long,
    val version: Long,
    val value: String,
)
