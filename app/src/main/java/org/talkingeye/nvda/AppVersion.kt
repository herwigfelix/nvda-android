package org.talkingeye.nvda

/** A version such as 1.0beta1, ordered the way NVDA numbers its releases. */
internal data class AppVersion(val numbers: List<Int>, val stage: Int, val stageNumber: Int) : Comparable<AppVersion> {

    /** Alpha, beta and release candidate versions are only offered to those who already run one. */
    val isTest: Boolean get() = stage != FINAL

    override fun compareTo(other: AppVersion): Int {
        for (index in 0 until maxOf(numbers.size, other.numbers.size)) {
            val difference = numbers.getOrElse(index) { 0 }.compareTo(other.numbers.getOrElse(index) { 0 })
            if (difference != 0) return difference
        }
        return compareValuesBy(this, other, { it.stage }, { it.stageNumber })
    }

    companion object {
        private val PATTERN = Regex("""v?(\d{1,6}(?:\.\d{1,6})*)(?:(alpha|beta|rc)(\d{1,6}))?""")
        private val STAGES = listOf("alpha", "beta", "rc")
        private const val FINAL = 3

        fun parse(text: String): AppVersion? {
            val match = PATTERN.matchEntire(text.trim()) ?: return null
            val (numbers, stage, stageNumber) = match.destructured
            return AppVersion(
                numbers.split(".").map { it.toInt() },
                if (stage.isEmpty()) FINAL else STAGES.indexOf(stage),
                stageNumber.toIntOrNull() ?: 0,
            )
        }
    }
}

/** One published version with the file to download. */
internal data class AppRelease(
    val version: String,
    val prerelease: Boolean,
    val url: String,
    val size: Long,
    val sha256: String,
) {
    companion object {
        /** The newest of [releases] that [current] should be offered, or null when it is up to date. */
        fun newest(releases: List<AppRelease>, current: String): AppRelease? {
            val own = AppVersion.parse(current) ?: return null
            return releases
                .mapNotNull { release -> AppVersion.parse(release.version)?.let { it to release } }
                .filter { (version, release) -> version > own && (own.isTest || !(version.isTest || release.prerelease)) }
                .maxByOrNull { it.first }
                ?.second
        }
    }
}
