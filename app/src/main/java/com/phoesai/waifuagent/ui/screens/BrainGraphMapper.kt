package com.phoesai.waifuagent.ui.screens

import com.phoesai.waifuagent.data.db.DecisionLogEntity
import com.phoesai.waifuagent.data.db.KnowledgeObjectEntity
import com.phoesai.waifuagent.data.db.MemoryRecordEntity
import com.phoesai.waifuagent.data.db.TaskEntity
import kotlin.math.cos
import kotlin.math.sin

/**
 * Maps real Room DB entities into positioned [BrainGraphNode] items for [BrainGraphScreen].
 * Positions are laid out deterministically on concentric orbits so nodes never stack on top of each other.
 */
fun mapBrainGraphNodes(
    memories: List<MemoryRecordEntity>,
    knowledge: List<KnowledgeObjectEntity>,
    decisions: List<DecisionLogEntity>,
    tasks: List<TaskEntity>,
): List<BrainGraphNode> {
    val raw = buildList {
        memories.forEach { m ->
            val category = if (m.tags.contains("idea", ignoreCase = true)) {
                BrainNodeCategory.IDEAS
            } else {
                BrainNodeCategory.NOTES
            }
            add(
                Triple(
                    "mem:${m.id}",
                    m.title.ifBlank { m.content.take(40) },
                    Pair(category, m.content),
                ),
            )
        }
        knowledge.forEach { k ->
            add(
                Triple(
                    "doc:${k.id}",
                    k.title,
                    Pair(BrainNodeCategory.DOCS, k.content),
                ),
            )
        }
        decisions.forEach { d ->
            add(
                Triple(
                    "dec:${d.id}",
                    d.title,
                    Pair(BrainNodeCategory.DECISIONS, d.decision),
                ),
            )
        }
        tasks.forEach { t ->
            add(
                Triple(
                    "task:${t.id}",
                    t.title,
                    Pair(BrainNodeCategory.PROJECTS, "${t.status} · ${t.priority}"),
                ),
            )
        }
    }

    if (raw.isEmpty()) return emptyList()

    val ringRadii = listOf(0.22f, 0.34f, 0.44f)
    return raw.mapIndexed { index, (id, title, catAndSummary) ->
        val (category, summary) = catAndSummary
        val ringIndex = when (category) {
            BrainNodeCategory.PROJECTS -> 0
            BrainNodeCategory.DECISIONS -> 1
            else -> 2
        }
        val radius = ringRadii[ringIndex]
        val angle = (2.0 * Math.PI * index) / raw.size.coerceAtLeast(1)
        val x = (0.5f + radius * cos(angle).toFloat()).coerceIn(0.08f, 0.92f)
        val y = (0.5f + radius * sin(angle).toFloat()).coerceIn(0.08f, 0.92f)
        BrainGraphNode(
            id = id,
            title = title,
            category = category,
            summary = summary,
            xFraction = x,
            yFraction = y,
            linkedIds = emptyList(),
        )
    }
}
