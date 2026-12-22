// Greenhouse Tool: exports MagicAddons' greenhouse crop stages (what every crop looks like at each growth stage)
// to a JSON table that Greenhouse Tool reads. Copied into a MagicAddons checkout by .github/workflows/stage-data.yml
// and run there. MagicAddons (https://github.com/MagicHappened/MagicAddons) is GPL-3.0, like Greenhouse Tool.
package org.magic.magicaddons.data.greenhouse.crops

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.SharedConstants
import net.minecraft.commands.arguments.blocks.BlockStateParser
import net.minecraft.core.Rotations
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.server.Bootstrap
import net.minecraft.world.phys.Vec3
import java.nio.file.Files
import java.nio.file.Path

object StageTableExport {

    @JvmStatic
    fun main(args: Array<String>) {
        SharedConstants.tryDetectVersion()
        Bootstrap.bootStrap()

        val output = Path.of(args.firstOrNull() ?: "stages.json")
        val table = JsonObject().apply {
            addProperty("version", 1)
            addProperty("source", args.getOrNull(1) ?: "MagicAddons")
            add("crops", JsonArray().apply { CropRegistry.allCrops.forEach { add(cropOf(it)) } })
        }
        Files.createDirectories(output.toAbsolutePath().parent)
        Files.writeString(output, GsonBuilder().disableHtmlEscaping().create().toJson(table) + "\n")
        println("Wrote stages of ${CropRegistry.allCrops.size} crops to ${output.toAbsolutePath()}")
    }

    private fun vec(v: Vec3) = JsonArray().apply { add(v.x); add(v.y); add(v.z) }
    private fun rot(r: Rotations) = JsonArray().apply { add(r.x()); add(r.y()); add(r.z()) }

    private fun cropOf(crop: CropDefinition) = JsonObject().apply {
        addProperty("name", crop.name)
        addProperty("id", crop.elementId)
        addProperty("maxStage", crop.maxStage)
        addProperty("mutation", crop.isMutation)
        addProperty("w", crop.footprint.width)
        addProperty("h", crop.footprint.height)
        addProperty("rotates", crop.rotatesWithPlot)
        addProperty("stemAgeVaries", crop.stemAgeVaries)
        addProperty("placedAt", crop.stagePlacedAt)
        addProperty("needsWater", crop.needsWater)
        addProperty("drainsNeighbours", crop.drainsNeighbours)
        addProperty("teleports", crop.teleportsWhileGrowing)
        addProperty("resets", crop.resetsToFirstStage)
        addProperty("decayMs", crop.decayTimeMs)
        addProperty("hunger", crop.hasHungerBar)
        add("sleepStages", JsonArray().apply { crop.sleepStages.sorted().forEach { add(it) } })
        add("resetPercent", JsonObject().apply { crop.resetPercentByStage.forEach { (stage, percent) -> addProperty(stage.toString(), percent) } })
        crop.chargeRule?.let { rule -> add("charge", JsonObject().apply { addProperty("perStage", rule.perStage); addProperty("limit", rule.limit) }) }
        add("effects", JsonArray().apply {
            crop.effects.forEach { e ->
                add(JsonObject().apply {
                    addProperty("name", e.name)
                    addProperty("kind", e.kind.name)
                    addProperty("percent", e.percent)
                })
            }
        })
        add("soils", JsonArray().apply { crop.requiredSoil.forEach { add(BuiltInRegistries.BLOCK.getKey(it).toString()) } })
        add("poses", JsonObject().apply {
            crop.standPoses.forEach { (hash, pose) ->
                add(hash, JsonObject().apply {
                    when (pose) {
                        is StandPose.Fixed -> add("fixed", rot(pose.headRotation))
                        is StandPose.Cycle -> add("cycle", JsonArray().apply { pose.poses.forEach { add(rot(it)) } })
                    }
                })
            }
        })
        add("growing", JsonArray().apply {
            crop.growingStages.forEach { s -> add(stageOf(s).apply { addProperty("from", s.stageRange.first); addProperty("to", s.stageRange.last) }) }
        })
        add("placed", JsonArray().apply {
            crop.placedStages.forEach { s -> add(stageOf(s).apply { addProperty("shown", s.shownWhile.name) }) }
        })
    }

    private fun stageOf(stage: CropStage) = JsonObject().apply {
        add("blocks", JsonArray().apply {
            stage.blocks.orEmpty().forEach { b ->
                add(JsonObject().apply {
                    add("o", JsonArray().apply { add(b.offset.x); add(b.offset.y); add(b.offset.z) })
                    addProperty("state", BlockStateParser.serialize(b.blockState))
                    if (!b.required) addProperty("optional", true)
                })
            }
        })
        add("stands", JsonArray().apply {
            stage.armorStands.orEmpty().forEach { s ->
                add(JsonObject().apply {
                    add("o", vec(s.offset))
                    if (s.isSmall) addProperty("small", true)
                    s.hashString?.let { addProperty("hash", it) }
                    s.nameContains?.let { addProperty("name", it) }
                    s.heldItemId?.let { addProperty("item", it); addProperty("slot", s.itemSlot.name) }
                    s.headRotation?.let { add("head", rot(it)) }
                })
            }
        })
    }
}
