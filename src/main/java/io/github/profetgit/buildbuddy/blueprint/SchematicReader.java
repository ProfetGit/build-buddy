package io.github.profetgit.buildbuddy.blueprint;

import io.github.profetgit.buildbuddy.BuildBuddy;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.fixes.BlockEntityIdFix;
import net.minecraft.util.datafix.fixes.BlockStateData;

/**
 * Reads a schematic file of any kind this mod opens, by its name and then by what is inside: Litematica's {@code .litematic}
 * ({@link LitematicReader}), the Sponge schematic that WorldEdit, FAWE and most websites make ({@code .schem}, versions 1 to 3)
 * and the old MCEdit {@code .schematic} (numeric block ids, from before 1.13). Blocks of an older game go through the game's own
 * data fixer, so renamed blocks update; blocks the game does not know become placeholders. All of them become the same
 * {@link Blueprint}, so nothing after this cares where it came from. A file that cannot be read throws
 * {@link LitematicException} with a message meant for the player.
 */
public final class SchematicReader {
    /** The data version a pre-flattening schematic is treated as: the block names {@link BlockStateData} gives are those of Minecraft 1.13. */
    static final int LEGACY_AS_VERSION = 1519;
    /** The data version assumed for a Sponge file that does not say. */
    private static final int SPONGE_DEFAULT_VERSION = 1519;

    private SchematicReader() {
    }

    /** Whether a file name is one this reader opens. */
    public static boolean opens(String fileName) {
        String n = fileName.toLowerCase(Locale.ROOT);
        return n.endsWith(".litematic") || n.endsWith(".schem") || n.endsWith(".schematic") || n.endsWith(".nbt");
    }

    public static Blueprint read(Path file) throws IOException {
        return read(file, true);
    }

    /** @param fixShapes whether blocks that read their neighbours get the shape they have in place; false is enough to judge a file */
    public static Blueprint read(Path file, boolean fixShapes) throws IOException {
        String name = file.getFileName().toString();
        if (name.toLowerCase(Locale.ROOT).endsWith(".litematic")) {
            try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
                return LitematicReader.read(in, name.substring(0, name.length() - ".litematic".length()), fixShapes);
            }
        }
        String stem = name.replaceFirst("(?i)\\.(schem|schematic|nbt)$", "");
        CompoundTag root;
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
            root = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        } catch (IOException e) {
            throw new LitematicException("This is not a schematic file (" + e.getMessage() + ")", e);
        }
        return fromTag(root, stem, fixShapes);
    }

    /** Reads an already parsed schematic of the Sponge or MCEdit kind (the root may hold everything, or one "Schematic" tag that does). */
    public static Blueprint fromTag(CompoundTag root, String fallbackName, boolean fixShapes) {
        CompoundTag s = Nbt.getCompound(root, "Schematic").orElse(root);
        Blueprint bp;
        if (Nbt.getCompound(s, "Blocks").isPresent()) bp = sponge3(s, fallbackName);
        else if (Nbt.getByteArray(s, "BlockData").isPresent() && Nbt.getCompound(s, "Palette").isPresent()) bp = sponge12(s, fallbackName);
        else if (Nbt.getByteArray(s, "Blocks").isPresent()) bp = mcedit(s, fallbackName);
        else if (s.contains("size") && s.contains("blocks")) bp = structure(s, fallbackName);
        else throw new LitematicException("This file is not a schematic this mod knows (it is not Sponge .schem, MCEdit .schematic, a structure .nbt or .litematic).");
        return fixShapes ? ShapeFixer.fix(bp) : bp;
    }

    // ---- Sponge .schem

    private static Blueprint sponge3(CompoundTag s, String fallbackName) {
        CompoundTag blocks = Nbt.getCompoundOrEmpty(s, "Blocks");
        List<CompoundTag> entities = new ArrayList<>();
        ListTag be = Nbt.getListOrEmpty(blocks, "BlockEntities");
        for (int i = 0; i < be.size(); i++) entities.add(spongeEntity(Nbt.getCompoundOrEmpty(be, i), true));
        return sponge(s, fallbackName, Nbt.getCompoundOrEmpty(blocks, "Palette"), Nbt.getByteArray(blocks, "Data").orElseThrow(() -> new LitematicException("This .schem has no block data.")), entities);
    }

    private static Blueprint sponge12(CompoundTag s, String fallbackName) {
        List<CompoundTag> entities = new ArrayList<>();
        ListTag be = s.contains("BlockEntities") ? Nbt.getListOrEmpty(s, "BlockEntities") : Nbt.getListOrEmpty(s, "TileEntities");
        for (int i = 0; i < be.size(); i++) entities.add(spongeEntity(Nbt.getCompoundOrEmpty(be, i), false));
        return sponge(s, fallbackName, Nbt.getCompoundOrEmpty(s, "Palette"), Nbt.getByteArray(s, "BlockData").orElseThrow(), entities);
    }

    /** One block entity as the litematic spelling the rest of the mod uses: the data, plus id and local x, y, z. */
    private static CompoundTag spongeEntity(CompoundTag e, boolean nested) {
        CompoundTag out = nested && Nbt.getCompound(e, "Data").isPresent() ? Nbt.getCompoundOrEmpty(e, "Data").copy() : e.copy();
        out.remove("Pos");
        out.remove("Id");
        out.remove("Data");
        int[] pos = Nbt.getIntArray(e, "Pos").orElse(new int[]{-1, -1, -1});
        out.putString("id", Nbt.getStringOr(e, "Id", ""));
        out.putInt("x", pos.length > 0 ? pos[0] : -1);
        out.putInt("y", pos.length > 1 ? pos[1] : -1);
        out.putInt("z", pos.length > 2 ? pos[2] : -1);
        return out;
    }

    private static Blueprint sponge(CompoundTag s, String fallbackName, CompoundTag paletteTag, byte[] data, List<CompoundTag> entities) {
        int version = Nbt.getIntOr(s, "Version", 0);
        if (version > 3) BuildBuddy.LOG.warn("Sponge schematic version {} is newer than the newest this mod knows (3); reading it anyway", version);
        int sx = Nbt.getIntOr(s, "Width", 0) & 0xFFFF, sy = Nbt.getIntOr(s, "Height", 0) & 0xFFFF, sz = Nbt.getIntOr(s, "Length", 0) & 0xFFFF;
        long volume = (long) sx * sy * sz;
        if (volume <= 0) throw new LitematicException("This .schem is empty (its size is " + sx + " x " + sy + " x " + sz + ").");
        if (volume > Integer.MAX_VALUE - 8) throw new LitematicException("This .schem is too big to load (" + sx + " x " + sy + " x " + sz + ").");
        // the palette maps a block state string to its number; the numbers need not be in order
        int max = -1;
        for (String key : Nbt.keys(paletteTag)) max = Math.max(max, Nbt.getIntOr(paletteTag, key, -1));
        if (max < 0) throw new LitematicException("This .schem has no block palette.");
        if (max >= 65536) throw new LitematicException("This .schem has " + (max + 1) + " different blocks; the most this mod reads is 65536.");
        CompoundTag[] slots = new CompoundTag[max + 1];
        for (String key : Nbt.keys(paletteTag)) {
            int i = Nbt.getIntOr(paletteTag, key, -1);
            if (i >= 0) slots[i] = stateTag(key);
        }
        ListTag palette = new ListTag();
        for (CompoundTag t : slots) palette.add(t != null ? t : stateTag("minecraft:air"));
        short[] blocks = new short[(int) volume];
        int at = 0, pos = 0;
        while (pos < data.length) {
            int value = 0, shift = 0;
            byte b;
            do {
                if (pos >= data.length) throw new LitematicException("This .schem is damaged: its block data ends in the middle of a number.");
                b = data[pos++];
                value |= (b & 0x7F) << shift;
                shift += 7;
                if (shift > 35) throw new LitematicException("This .schem is damaged: a block number is too long.");
            } while ((b & 0x80) != 0);
            if (at >= blocks.length) throw new LitematicException("This .schem is damaged: it has more blocks than its size says.");
            if (value > max) throw new LitematicException("This .schem is damaged: a block points past the end of its palette.");
            blocks[at++] = (short) value;
        }
        if (at != blocks.length) throw new LitematicException("This .schem is damaged: it has " + at + " blocks but its size says " + blocks.length + ".");
        int fileData = Nbt.getIntOr(s, "DataVersion", SPONGE_DEFAULT_VERSION);
        int current = SharedConstants.getCurrentVersion().dataVersion().version();
        if (fileData > current) BuildBuddy.LOG.warn("Schematic was saved by a newer game (data version {} > {}); blocks added since may show as unknown", fileData, current);
        CompoundTag meta = Nbt.getCompoundOrEmpty(s, "Metadata");
        long date = Nbt.getLongOr(meta, "Date", 0L);
        Blueprint.Metadata metadata = new Blueprint.Metadata(Nbt.getStringOr(meta, "Name", fallbackName), Nbt.getStringOr(meta, "Author", ""), "", date, date, fileData);
        Region region = LitematicReader.finishRegion("Main", 0, 0, 0, sx, sy, sz, palette, blocks, entities, fileData, current);
        return new Blueprint(metadata, List.of(region));
    }

    /** "minecraft:oak_stairs[facing=east,half=bottom]" as a palette entry {Name, Properties}. */
    public static CompoundTag stateTag(String state) {
        CompoundTag tag = new CompoundTag();
        int bracket = state.indexOf('[');
        String name = (bracket < 0 ? state : state.substring(0, bracket)).trim();
        tag.putString("Name", name);
        if (bracket >= 0) {
            int end = state.lastIndexOf(']');
            String props = state.substring(bracket + 1, end > bracket ? end : state.length());
            CompoundTag p = new CompoundTag();
            for (String pair : props.split(",")) {
                int eq = pair.indexOf('=');
                if (eq > 0) p.putString(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
            }
            if (!p.isEmpty()) tag.put("Properties", p);
        }
        return tag;
    }

    // ---- vanilla structure .nbt (structure blocks, the game's own buildings)

    private static Blueprint structure(CompoundTag s, String fallbackName) {
        ListTag size = Nbt.getListOrEmpty(s, "size");
        int sx = Nbt.getIntOr(size, 0, 0), sy = Nbt.getIntOr(size, 1, 0), sz = Nbt.getIntOr(size, 2, 0);
        if (sx <= 0 || sy <= 0 || sz <= 0) throw new LitematicException("This structure is empty (its size is " + sx + " x " + sy + " x " + sz + ").");
        long volume = (long) sx * sy * sz;
        if (sx > 4096 || sy > 4096 || sz > 4096 || volume > 64_000_000L) throw new LitematicException("This structure is too big to load (" + sx + " x " + sy + " x " + sz + ").");
        // some have several palettes to choose from at random (shipwrecks): the first is as good as any
        ListTag given = s.contains("palettes") ? (ListTag) Nbt.getListOrEmpty(s, "palettes").get(0) : Nbt.getListOrEmpty(s, "palette");
        ListTag palette = new ListTag();
        palette.add(stateTag("minecraft:air"));
        for (int i = 0; i < given.size(); i++) {
            CompoundTag entry = Nbt.getCompoundOrEmpty(given, i);
            boolean nothing = Nbt.getStringOr(entry, "Name", Nbt.getStringOr(entry, "id", "")).equals("minecraft:structure_void");
            palette.add(nothing ? stateTag("minecraft:air") : entry.copy());
        }
        short[] blocks = new short[(int) volume];
        List<CompoundTag> entities = new ArrayList<>();
        ListTag list = Nbt.getListOrEmpty(s, "blocks");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag b = Nbt.getCompoundOrEmpty(list, i);
            ListTag pos = Nbt.getListOrEmpty(b, "pos");
            int x = Nbt.getIntOr(pos, 0, -1), y = Nbt.getIntOr(pos, 1, -1), z = Nbt.getIntOr(pos, 2, -1), state = Nbt.getIntOr(b, "state", -1);
            if (x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz || state < 0 || state >= given.size() || state >= 65535) {
                throw new LitematicException("This structure is damaged: a block is outside its size or its palette.");
            }
            blocks[(y * sz + z) * sx + x] = (short) (state + 1);
            if (Nbt.getCompound(b, "nbt").isPresent()) {
                CompoundTag e = Nbt.getCompoundOrEmpty(b, "nbt").copy();
                e.putInt("x", x);
                e.putInt("y", y);
                e.putInt("z", z);
                entities.add(e);
            }
        }
        int fileData = Nbt.getIntOr(s, "DataVersion", SPONGE_DEFAULT_VERSION);
        int current = SharedConstants.getCurrentVersion().dataVersion().version();
        Blueprint.Metadata metadata = new Blueprint.Metadata(fallbackName, Nbt.getStringOr(s, "author", ""), "", 0, 0, fileData);
        Region region = LitematicReader.finishRegion("Main", 0, 0, 0, sx, sy, sz, palette, blocks, entities, fileData, current);
        return new Blueprint(metadata, List.of(region));
    }

    // ---- MCEdit .schematic

    private static Blueprint mcedit(CompoundTag s, String fallbackName) {
        int sx = Nbt.getIntOr(s, "Width", 0) & 0xFFFF, sy = Nbt.getIntOr(s, "Height", 0) & 0xFFFF, sz = Nbt.getIntOr(s, "Length", 0) & 0xFFFF;
        long volume = (long) sx * sy * sz;
        if (volume <= 0) throw new LitematicException("This .schematic is empty (its size is " + sx + " x " + sy + " x " + sz + ").");
        if (volume > Integer.MAX_VALUE - 8) throw new LitematicException("This .schematic is too big to load (" + sx + " x " + sy + " x " + sz + ").");
        byte[] ids = Nbt.getByteArray(s, "Blocks").orElseThrow(), meta = Nbt.getByteArray(s, "Data").orElse(new byte[ids.length]);
        byte[] add = Nbt.getByteArray(s, "AddBlocks").orElse(null);
        if (ids.length < volume || meta.length < volume) throw new LitematicException("This .schematic is damaged: it has " + Math.min(ids.length, meta.length) + " blocks but its size says " + volume + ".");
        short[] blocks = new short[(int) volume];
        it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap slotOf = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();
        slotOf.defaultReturnValue(-1);
        ListTag palette = new ListTag();
        for (int i = 0; i < blocks.length; i++) {
            int id = ids[i] & 0xFF;
            // ids above 255 keep their high four bits in a second array, two blocks to a byte
            if (add != null && (i >> 1) < add.length) id |= ((i & 1) == 0 ? add[i >> 1] & 0x0F : (add[i >> 1] & 0xF0) >> 4) << 8;
            int key = id << 4 | (meta[i] & 0x0F);
            int slot = slotOf.get(key);
            if (slot < 0) {
                slot = palette.size();
                slotOf.put(key, slot);
                palette.add(legacyState(key));
            }
            blocks[i] = (short) slot;
        }
        List<CompoundTag> entities = new ArrayList<>();
        ListTag te = Nbt.getListOrEmpty(s, "TileEntities");
        for (int i = 0; i < te.size(); i++) {
            CompoundTag e = Nbt.getCompoundOrEmpty(te, i).copy();
            String old = Nbt.getStringOr(e, "id", "");
            e.putString("id", oldIds().getOrDefault(old, old));
            entities.add(e);
        }
        int current = SharedConstants.getCurrentVersion().dataVersion().version();
        long now = 0;
        Blueprint.Metadata metadata = new Blueprint.Metadata(fallbackName, "", "", now, now, LEGACY_AS_VERSION);
        Region region = LitematicReader.finishRegion("Main", 0, 0, 0, sx, sy, sz, palette, blocks, entities, LEGACY_AS_VERSION, current);
        return new Blueprint(metadata, List.of(region));
    }

    /** The block a pre-1.13 id and data value stand for, with the names and properties of 1.13 (the data fixer then brings them up to date). */
    private static CompoundTag legacyState(int idAndData) {
        Tag tag = BlockStateData.getTag(idAndData).convert(NbtOps.INSTANCE).getValue();
        return tag instanceof CompoundTag c ? c.copy() : stateTag("minecraft:air");
    }

    /** The names block entities had before 1.11, as the game's own fixer knows them. */
    private static java.util.Map<String, String> oldIds() {
        //? if >=1.21.9 {
        return BlockEntityIdFix.ID_MAP;
        //?} else {
        /*// the game keeps its table to itself here
        return java.util.Map.ofEntries(
            java.util.Map.entry("Airportal", "minecraft:end_portal"),
            java.util.Map.entry("Banner", "minecraft:banner"),
            java.util.Map.entry("Beacon", "minecraft:beacon"),
            java.util.Map.entry("Cauldron", "minecraft:brewing_stand"),
            java.util.Map.entry("Chest", "minecraft:chest"),
            java.util.Map.entry("Comparator", "minecraft:comparator"),
            java.util.Map.entry("Control", "minecraft:command_block"),
            java.util.Map.entry("DLDetector", "minecraft:daylight_detector"),
            java.util.Map.entry("Dropper", "minecraft:dropper"),
            java.util.Map.entry("EnchantTable", "minecraft:enchanting_table"),
            java.util.Map.entry("EndGateway", "minecraft:end_gateway"),
            java.util.Map.entry("EnderChest", "minecraft:ender_chest"),
            java.util.Map.entry("FlowerPot", "minecraft:flower_pot"),
            java.util.Map.entry("Furnace", "minecraft:furnace"),
            java.util.Map.entry("Hopper", "minecraft:hopper"),
            java.util.Map.entry("MobSpawner", "minecraft:mob_spawner"),
            java.util.Map.entry("Music", "minecraft:noteblock"),
            java.util.Map.entry("Piston", "minecraft:piston"),
            java.util.Map.entry("RecordPlayer", "minecraft:jukebox"),
            java.util.Map.entry("Sign", "minecraft:sign"),
            java.util.Map.entry("Skull", "minecraft:skull"),
            java.util.Map.entry("Structure", "minecraft:structure_block"),
            java.util.Map.entry("Trap", "minecraft:dispenser"));
        *///?}
    }
}
