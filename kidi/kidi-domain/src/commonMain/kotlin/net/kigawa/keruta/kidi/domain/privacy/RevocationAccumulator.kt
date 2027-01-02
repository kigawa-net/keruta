package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 失効アキュムレータの公開状態（kidi-privacy.md §6）。
 *
 * 失効した credentialId の集合を 1 つの累積値に圧縮し、提示者が credentialId を
 * 明かさずに「失効していない」ことを証明できるようにする。永続してよいのは
 * 識別子と公開検証材料のみで、個々の credentialId は含めない。
 *
 * @param epoch エポック
 * @param version 更新の版（初期 0、失効の追加ごとに上がる）
 * @param value 累積値（公開検証材料、暗号方式は実装側の責務）
 */
@Serializable
data class RevocationAccumulator(
    val epoch: Long,
    val version: Long,
    val value: String,
)
