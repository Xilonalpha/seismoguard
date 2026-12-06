package com.seismoguard.app

import java.security.MessageDigest

/** Human annotations are not independently verified ground truth. */
object TrainingRecord {
    enum class Label { HUMAN_ACTIVITY, CONTROLLED_STATIONARY, SUSPECTED_SEISMIC, UNKNOWN }
    fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
    fun annotation(hash: String, label: Label, utc: Long, note: String): String? {
        if (!hash.matches(Regex("[0-9a-f]{64}")) || utc <= 0 || note.isBlank() || note.length > 500 || note.any { it.isISOControl() }) return null
        return "schema=1\nsha256=$hash\nlabel=${label.name}\nannotation_utc_ms=$utc\nprovenance=human_self_report_unverified\nnote=$note\n"
    }
}
