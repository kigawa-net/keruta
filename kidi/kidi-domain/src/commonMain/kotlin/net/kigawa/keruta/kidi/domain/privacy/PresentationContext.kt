package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable
import net.kigawa.keruta.kidi.domain.application.ApplicationId

/**
 * 匿名提示を束縛するリクエストの文脈。
 *
 * 提示の別リクエストへの転用を防ぐため、対象アプリケーションと
 * 正規化した unsigned JWT 要求のダイジェストに結び付ける（kidi-privacy.md §2-3）。
 *
 * @param audience 対象アプリケーション（JWT の aud に対応）
 * @param requestDigest 発行要求（unsigned JWT 等）の正規化ダイジェスト
 */
@Serializable
data class PresentationContext(
    val audience: ApplicationId,
    val requestDigest: String,
)
