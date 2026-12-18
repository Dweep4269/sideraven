/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context

/** The most panes a tablet split group can hold in Stage E. */
const val SPLIT_MAX_PANES = 3

/** Which way a split group lays out its panes. */
enum class SplitOrientation {
    /** Panes side by side: first is the left pane. */
    Horizontal,

    /** Panes stacked: first is the top pane. */
    Vertical,
}

/**
 * Equal cumulative boundary ratios for [paneCount] panes: for two panes `[0.5]`, for three
 * `[1/3, 2/3]`. Each boundary is the fraction of the usable main axis before it.
 */
fun equalSplitRatios(paneCount: Int): List<Float> =
    if (paneCount < 2) {
        emptyList()
    } else {
        List(paneCount - 1) { index -> (index + 1f) / paneCount }
    }

/**
 * Sanitises [ratios] for [paneCount]: exactly one boundary per gap, all finite, strictly
 * increasing and inside `(0, 1)`. Anything else falls back to equal splits.
 */
fun normalizeSplitRatios(
    ratios: List<Float>,
    paneCount: Int,
): List<Float> {
    if (paneCount < 2) return emptyList()
    val expected = paneCount - 1
    if (ratios.size != expected || ratios.any { !it.isFinite() }) return equalSplitRatios(paneCount)
    var previous = 0f
    for (ratio in ratios) {
        if (ratio <= previous || ratio >= 1f) return equalSplitRatios(paneCount)
        previous = ratio
    }
    return ratios
}

/**
 * Removes the pane at [removeIndex] from a group of [paneCount] panes and normalises the
 * remaining pane shares back into cumulative boundary ratios.
 */
fun splitRatiosAfterRemoving(
    ratios: List<Float>,
    paneCount: Int,
    removeIndex: Int,
): List<Float> {
    val remainingCount = paneCount - 1
    if (remainingCount < 2) return emptyList()
    val normalized = normalizeSplitRatios(ratios, paneCount)
    val bounds = listOf(0f) + normalized + listOf(1f)
    val shares = List(paneCount) { index -> bounds[index + 1] - bounds[index] }
    val remaining = shares.filterIndexed { index, _ -> index != removeIndex }
    val total = remaining.sum()
    if (!total.isFinite() || total <= 0f) return equalSplitRatios(remainingCount)
    var cumulative = 0f
    return remaining.dropLast(1).map { share ->
        cumulative += share
        cumulative / total
    }
}

/**
 * A split tab group (Stage A, generalised to a recursive tree in ticket 13): its pane tabs in
 * reading order, the recursive row/column layout with per-branch weights, and the legacy linear
 * views (`orientation`, cumulative `ratios`) kept as compatibility projections.
 */
class SplitGroup(
    val tree: SplitNode,
) {
    init {
        require(validateSplitTree(tree)) { "a split group needs two or three distinct panes with valid weights" }
    }

    constructor(
        paneIds: List<String>,
        orientation: SplitOrientation = SplitOrientation.Horizontal,
        ratios: List<Float> = equalSplitRatios(paneIds.size),
    ) : this(linearSplitTreeValidated(paneIds, orientation, ratios))

    /** Kept for the Stage A-D two-pane callers: [ratio] becomes the first boundary. */
    constructor(
        paneIds: List<String>,
        orientation: SplitOrientation = SplitOrientation.Horizontal,
        ratio: Float,
    ) : this(
        paneIds,
        orientation,
        if (paneIds.size == 2) listOf(ratio) else equalSplitRatios(paneIds.size),
    )

    /** The pane tabs in reading order (in-order leaves of [tree]). */
    val paneIds: List<String> get() = tree.leafIds()

    /** The root split orientation. */
    val orientation: SplitOrientation get() = tree.rootOrientation()

    /** Legacy cumulative boundary projection from the tree's requested weights (flat for one-orientation trees); [SplitLayout.ratios] holds effective laid-out shares. */
    val ratios: List<Float> get() = tree.linearRatios()

    /** The first boundary ratio; the two-pane shorthand kept for existing callers. */
    val ratio: Float get() = ratios.firstOrNull() ?: 0.5f

    /** Each pane's share of the split area: the product of its ancestor branch weights. */
    fun areaFractions(): Map<String, Float> = tree.areaFractions()

    /**
     * Compatibility copy for the linear callers: keeps [tree]'s shape and weights while remapping
     * its leaves in reading order when pane order changes with the same orientation/ratios;
     * explicit orientation or ratio changes rebuild a flat tree from the linear projection.
     * Tree-aware callers use [SplitGroup] with a new tree.
     */
    fun copy(
        paneIds: List<String> = this.paneIds,
        orientation: SplitOrientation = this.orientation,
        ratios: List<Float> = this.ratios,
    ): SplitGroup {
        val remapLeaves =
            orientation == this.orientation &&
                ratios == this.ratios &&
                paneIds.size == this.paneIds.size
        return if (remapLeaves) SplitGroup(tree.replacePaneIds(paneIds)) else SplitGroup(paneIds, orientation, ratios)
    }

    override fun equals(other: Any?): Boolean = other is SplitGroup && tree == other.tree

    override fun hashCode(): Int = tree.hashCode()

    override fun toString(): String = "SplitGroup(paneIds=$paneIds, orientation=$orientation, ratios=$ratios, tree=$tree)"
}

private fun linearSplitTreeValidated(
    paneIds: List<String>,
    orientation: SplitOrientation,
    ratios: List<Float>,
): SplitNode {
    require(paneIds.size in 2..SPLIT_MAX_PANES) { "a split group needs two or three panes" }
    require(paneIds.distinct().size == paneIds.size) { "pane tabs must be distinct" }
    require(paneIds.all { it.isNotBlank() }) { "pane tabs must not be blank" }
    require(ratios.size == paneIds.size - 1) { "a split group needs one ratio per boundary" }
    require(ratios.all { it.isFinite() && it > 0f && it < 1f }) { "split ratios must be inside (0, 1)" }
    require(ratios.zipWithNext().all { (left, right) -> left < right }) { "split ratios must increase" }
    return linearSplitTree(paneIds, orientation, ratios)
}

/**
 * The split group kept on this device, persisted across process death and restart, following
 * SidebarMode's SharedPreferences + StateFlow pattern. One group at a time for 1.4.
 */
class SplitGroupStore(
    backend: SettingsBackend,
) {
    /** The saved group, or null for no group; [Setting.set] saves and updates its flow. */
    val group: Setting<SplitGroup?> =
        Setting(
            initial = decode(backend.getString(KEY_GROUP)),
            save = { group -> backend.putString(KEY_GROUP, encode(group)) },
        )

    private companion object {
        const val KEY_GROUP = "split_group"
        const val TREE_PREFIX = "S2:"

        fun encode(group: SplitGroup?): String =
            if (group == null) {
                ""
            } else {
                TREE_PREFIX + encodeTree(group.tree)
            }

        /** Compact self-delimiting tree text: `P<len>:<id>` or `B<H|V>:<weight>:<first><second>`. */
        fun encodeTree(node: SplitNode): String =
            when (node) {
                is SplitNode.Pane -> "P${node.tabId.length}:${node.tabId}"
                is SplitNode.Branch ->
                    "B:${if (node.orientation == SplitOrientation.Horizontal) "H" else "V"}:${node.weight}:${encodeTree(node.first)}${encodeTree(node.second)}"
            }

        fun decodeTree(raw: String): SplitNode? {
            val (tree, end) = decodeTreeNode(raw, 0)
            return tree?.takeIf { end == raw.length }
        }

        fun decodeTreeNode(
            raw: String,
            start: Int,
        ): Pair<SplitNode?, Int> {
            if (start >= raw.length) return null to start
            return when (raw[start]) {
                'P' -> {
                    val colon = raw.indexOf(':', start)
                    if (colon <= start + 1) return null to start
                    val length = raw.substring(start + 1, colon).toIntOrNull() ?: return null to start
                    if (length <= 0 || colon + 1 + length > raw.length) return null to start
                    val id = raw.substring(colon + 1, colon + 1 + length)
                    if (id.isBlank() || "$length" != id.length.toString()) return null to start
                    SplitNode.Pane(id) to (colon + 1 + length)
                }
                'B' -> {
                    if (start + 3 >= raw.length || raw[start + 1] != ':' || raw[start + 3] != ':') return null to start
                    val orientation =
                        when (raw[start + 2]) {
                            'H' -> SplitOrientation.Horizontal
                            'V' -> SplitOrientation.Vertical
                            else -> return null to start
                        }
                    val weightEnd = raw.indexOf(':', start + 4)
                    if (weightEnd <= start + 4) return null to start
                    val weight = raw.substring(start + 4, weightEnd).toFloatOrNull() ?: return null to start
                    if (!weight.isFinite() || weight <= 0f || weight >= 1f) return null to start
                    val (first, afterFirst) = decodeTreeNode(raw, weightEnd + 1)
                    if (first == null) return null to start
                    val (second, afterSecond) = decodeTreeNode(raw, afterFirst)
                    if (second == null) return null to start
                    SplitNode.Branch(orientation, first, second, weight) to afterSecond
                }
                else -> null to start
            }
        }

        fun findArrayBody(
            raw: String,
            key: String,
        ): String? {
            val keyIndex = raw.indexOf("\"$key\"")
            if (keyIndex < 0) return null
            val open = raw.indexOf('[', keyIndex + key.length + 2)
            if (open < 0) return null
            val close = raw.indexOf(']', open + 1)
            if (close < 0) return null
            return raw.substring(open + 1, close)
        }

        fun parseJsonStringTokens(body: String): List<String>? {
            val result = mutableListOf<String>()
            val leftover = StringBuilder()
            var index = 0
            while (index < body.length) {
                val char = body[index]
                if (char == '"') {
                    index++
                    val value = StringBuilder()
                    var closed = false
                    while (index < body.length) {
                        val current = body[index++]
                        when (current) {
                            '\\' -> {
                                if (index >= body.length) return null
                                val escape = body[index++]
                                when (escape) {
                                    'n' -> value.append('\n')
                                    'r' -> value.append('\r')
                                    't' -> value.append('\t')
                                    '"', '\\', '/' -> value.append(escape)
                                    'u' -> {
                                        if (index + 4 > body.length) return null
                                        val code = body.substring(index, index + 4).toIntOrNull(16) ?: return null
                                        value.append(code.toChar())
                                        index += 4
                                    }
                                    else -> value.append(escape)
                                }
                            }
                            '"' -> {
                                result += value.toString()
                                closed = true
                                break
                            }
                            else -> value.append(current)
                        }
                    }
                    if (!closed) return null
                } else {
                    leftover.append(char)
                    index++
                }
            }
            if (leftover.any { it != ',' && !it.isWhitespace() }) return null
            return result
        }

        fun parseJsonStringField(
            raw: String,
            key: String,
        ): String? {
            val keyIndex = raw.indexOf("\"$key\"")
            if (keyIndex < 0) return null
            val colon = raw.indexOf(':', keyIndex + key.length + 2)
            if (colon < 0) return null
            val quote = raw.indexOf('"', colon + 1)
            if (quote < 0) return null
            var index = quote + 1
            val value = StringBuilder()
            while (index < raw.length) {
                val current = raw[index++]
                when (current) {
                    '"' -> return value.toString()
                    '\\' -> {
                        if (index >= raw.length) return null
                        val escape = raw[index++]
                        when (escape) {
                            'n' -> value.append('\n')
                            'r' -> value.append('\r')
                            't' -> value.append('\t')
                            '"', '\\', '/' -> value.append(escape)
                            else -> value.append(escape)
                        }
                    }
                    else -> value.append(current)
                }
            }
            return null
        }

        fun parseJsonNumberField(
            raw: String,
            key: String,
            default: Float,
        ): Float {
            val keyIndex = raw.indexOf("\"$key\"")
            if (keyIndex < 0) return default
            val colon = raw.indexOf(':', keyIndex + key.length + 2)
            if (colon < 0) return default
            var index = colon + 1
            while (index < raw.length && raw[index].isWhitespace()) index++
            val start = index
            while (index < raw.length && raw[index] !in ",}\r\n\t ") index++
            val token = raw.substring(start, index).trim('"')
            if (token.isEmpty()) return default
            return token.toFloatOrNull() ?: Float.NaN
        }

        fun decodeLegacy(raw: String): SplitGroup? {
            val idsBody = findArrayBody(raw, "paneIds") ?: return null
            val paneIds =
                parseJsonStringTokens(idsBody)?.map { it.trim() } ?: return null
            if (paneIds.any { it.isEmpty() }) return null
            if (paneIds.size !in 2..SPLIT_MAX_PANES || paneIds.distinct().size != paneIds.size) return null
            val orientationName = parseJsonStringField(raw, "orientation")
            val orientation =
                SplitOrientation.entries.firstOrNull { it.name == orientationName } ?: SplitOrientation.Horizontal
            val ratios =
                if (raw.contains("\"ratios\"")) {
                    val body = findArrayBody(raw, "ratios") ?: return null
                    body.split(',').map { token ->
                        token.trim().trim('"').toFloatOrNull() ?: Float.NaN
                    }
                } else {
                    if (paneIds.size == 2) {
                        listOf(parseJsonNumberField(raw, "ratio", 0.5f))
                    } else {
                        equalSplitRatios(paneIds.size)
                    }
                }
            return SplitGroup(paneIds, orientation, normalizeSplitRatios(ratios, paneIds.size))
        }

        fun decode(raw: String?): SplitGroup? {
            if (raw.isNullOrEmpty()) return null
            if (raw.startsWith(TREE_PREFIX)) {
                return runCatching {
                    val tree = decodeTree(raw.removePrefix(TREE_PREFIX)) ?: return null
                    if (validateSplitTree(tree)) SplitGroup(tree) else null
                }.getOrNull()
            }
            return runCatching { decodeLegacy(raw) }.getOrNull()
        }
    }
}

/** The app's SharedPreferences-backed split group store, one per process. */
object PreferencesSplitGroupStore {
    private const val PREFS = "sideraven_split"

    @Volatile private var instance: SplitGroupStore? = null

    fun get(context: Context): SplitGroupStore =
        instance ?: synchronized(this) {
            instance ?: allowDiskReads {
                SplitGroupStore(
                    PreferencesSettingsBackend(
                        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE),
                    ),
                )
            }.also { instance = it }
        }
}
