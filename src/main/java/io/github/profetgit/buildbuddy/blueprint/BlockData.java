package io.github.profetgit.buildbuddy.blueprint;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A block entity's saved data (a chest's items, a sign's text) as a tag, and back. */
public final class BlockData {
    private BlockData() {
    }

    public static CompoundTag save(BlockEntity be, RegistryAccess registries) {
        //? if >=1.21.9 {
        var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, registries);
        be.saveWithId(out);
        return out.buildResult();
        //?} elif >=1.21 {
        /*return be.saveWithId(registries);
        *///?} else {
        /*return be.saveWithId();
        *///?}
    }

    public static void load(BlockEntity be, RegistryAccess registries, CompoundTag data) {
        //? if >=1.21.9 {
        be.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, registries, data));
        //?} elif >=1.21 {
        /*be.loadWithComponents(readable(data), registries);
        *///?} else {
        /*be.load(readable(data));
        *///?}
    }

    /**
     * Sign text as this version writes it. Since 1.21.5 a line is saved as it is; before, every line was a piece of JSON, so
     * a sign from a build saved on a newer version would come out blank.
     */
    public static CompoundTag readable(CompoundTag data) {
        //? if <1.21.9 {
        /*if (!data.contains("front_text") && !data.contains("back_text")) return data;
        CompoundTag out = data.copy();
        for (String side : new String[]{"front_text", "back_text"}) {
            if (!(out.get(side) instanceof CompoundTag text)) continue;
            for (String key : new String[]{"messages", "filtered_messages"}) {
                if (!(text.get(key) instanceof net.minecraft.nbt.ListTag lines)) continue;
                net.minecraft.nbt.ListTag json = new net.minecraft.nbt.ListTag();
                for (net.minecraft.nbt.Tag line : lines) json.add(net.minecraft.nbt.StringTag.valueOf(json(line)));
                text.put(key, json);
            }
        }
        return out;
        *///?} else {
        return data;
        //?}
    }

    //? if <1.21.9 {
    /*private static String json(net.minecraft.nbt.Tag line) {
        if (line instanceof net.minecraft.nbt.StringTag) {
            String s = line.getAsString();
            if (s.startsWith("\"") || s.startsWith("{") || s.startsWith("[")) {
                try {
                    com.google.gson.JsonParser.parseString(s);
                    return s;
                } catch (com.google.gson.JsonParseException plainText) {
                    // a line that only looks like it
                }
            }
            return new com.google.gson.JsonPrimitive(s).toString();
        }
        // a list with lines of different kinds wraps the plain ones
        if (line instanceof CompoundTag c && c.size() == 1 && c.contains("")) return json(c.get(""));
        return net.minecraft.nbt.NbtOps.INSTANCE.convertTo(com.mojang.serialization.JsonOps.INSTANCE, line).toString();
    }
    *///?}
}
