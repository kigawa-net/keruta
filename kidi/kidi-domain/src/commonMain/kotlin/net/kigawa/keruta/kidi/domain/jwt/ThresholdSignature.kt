package net.kigawa.keruta.kidi.domain.jwt

/**
 * 閾値署名（t-of-n の部分署名を合成した完全署名）。
 *
 * 単一ノードでの不正発行を防ぐため、Verifier Network のノード群が
 * 閾値に達するまで部分署名を合成して完成させる。
 */
data class ThresholdSignature(val value: String)
