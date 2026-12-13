package com.hp.malumjs;

import com.sammy.malum.common.block.curiosities.ritual_plinth.RitualPlinthBlockEntity;
import com.sammy.malum.common.block.curiosities.spirit_altar.SpiritAltarBlockEntity;
import com.sammy.malum.common.block.curiosities.spirit_crucible.SpiritCrucibleCoreBlockEntity;
import com.sammy.malum.common.block.curiosities.totem.TotemPoleBlockEntity;
import com.sammy.malum.visual_effects.networked.ParticleEffectType;
import com.sammy.malum.visual_effects.networked.data.ColorEffectData;
import com.sammy.malum.visual_effects.networked.data.PositionEffectData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;

import static com.sammy.malum.registry.common.ParticleEffectTypeRegistry.*;

final class MalumEffects {
    static boolean play(Level level, BlockPos pos, String name, ColorEffectData colors) {
        // 原生发包会获取目标区块，不为播放特效强制加载区块。
        if (!level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ()))) return false;
        if (colors.getSpiritType() == null && (name.startsWith("ritual_plinth_") || name.endsWith("_crafts")
                || name.equals("totem_pole_activated"))) {
            throw new IllegalArgumentException("Block effects require Malum.effect with a spirit type");
        }
        ParticleEffectType effect = switch (name) {
            case "minor_hexing_smoke" -> HEXING_SMOKE;
            case "major_hexing_smoke" -> MAJOR_HEXING_SMOKE;
            case "dripping_smoke" -> DRIPPING_SMOKE;
            case "concentrated_rising_sparkles" -> CONCENTRATED_RISING_SPARKLES;
            case "blighting_mist" -> BLIGHTING_MIST;
            case "spirit_mote_sparkles" -> SPIRIT_MOTE_SPARKLES;
            case "spirit_altar_crafts" -> level.getBlockEntity(pos) instanceof SpiritAltarBlockEntity ? SPIRIT_ALTAR_CRAFTS : null;
            case "spirit_crucible_crafts" -> level.getBlockEntity(pos) instanceof SpiritCrucibleCoreBlockEntity ? SPIRIT_CRUCIBLE_CRAFTS : null;
            case "totem_pole_activated" -> level.getBlockEntity(pos) instanceof TotemPoleBlockEntity pole && pole.type != null ? TOTEM_POLE_ACTIVATED : null;
            case "ritual_plinth_begins_charging" -> level.getBlockEntity(pos) instanceof RitualPlinthBlockEntity ? RITUAL_PLINTH_BEGINS_CHARGING : null;
            case "ritual_plinth_failure" -> level.getBlockEntity(pos) instanceof RitualPlinthBlockEntity ? RITUAL_PLINTH_FAILURE : null;
            default -> throw new IllegalArgumentException("Unknown Malum effect: " + name);
        };
        if (effect == null) return false;
        effect.createPositionedEffect(level, new PositionEffectData(pos), colors);
        return true;
    }
}
