package io.github.profetgit.buildbuddy.blueprint;

import java.util.Optional;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/** Reading tags that may miss a key or hold something else under it; the game's own calls for this differ between versions. */
public final class Nbt {
    private Nbt() {
    }

    //? if >=1.21.9 {
    public static int getIntOr(CompoundTag t, String k, int d) {
        return t.getIntOr(k, d);
    }

    public static int getIntOr(ListTag t, int i, int d) {
        return t.getIntOr(i, d);
    }

    public static long getLongOr(CompoundTag t, String k, long d) {
        return t.getLongOr(k, d);
    }

    public static String getStringOr(CompoundTag t, String k, String d) {
        return t.getStringOr(k, d);
    }

    public static CompoundTag getCompoundOrEmpty(CompoundTag t, String k) {
        return t.getCompoundOrEmpty(k);
    }

    public static CompoundTag getCompoundOrEmpty(ListTag t, int i) {
        return t.getCompoundOrEmpty(i);
    }

    public static ListTag getListOrEmpty(CompoundTag t, String k) {
        return t.getListOrEmpty(k);
    }

    public static Optional<CompoundTag> getCompound(CompoundTag t, String k) {
        return t.getCompound(k);
    }

    public static Optional<String> getString(CompoundTag t, String k) {
        return t.getString(k);
    }

    public static Optional<byte[]> getByteArray(CompoundTag t, String k) {
        return t.getByteArray(k);
    }

    public static Optional<int[]> getIntArray(CompoundTag t, String k) {
        return t.getIntArray(k);
    }

    public static Optional<long[]> getLongArray(CompoundTag t, String k) {
        return t.getLongArray(k);
    }

    public static Set<String> keys(CompoundTag t) {
        return t.keySet();
    }
    //?} else {
    /*public static int getIntOr(CompoundTag t, String k, int d) {
        return t.get(k) instanceof net.minecraft.nbt.NumericTag n ? n.getAsInt() : d;
    }

    public static int getIntOr(ListTag t, int i, int d) {
        return i >= 0 && i < t.size() && t.get(i) instanceof net.minecraft.nbt.NumericTag n ? n.getAsInt() : d;
    }

    public static long getLongOr(CompoundTag t, String k, long d) {
        return t.get(k) instanceof net.minecraft.nbt.NumericTag n ? n.getAsLong() : d;
    }

    public static String getStringOr(CompoundTag t, String k, String d) {
        return t.get(k) instanceof net.minecraft.nbt.StringTag s ? s.getAsString() : d;
    }

    public static CompoundTag getCompoundOrEmpty(CompoundTag t, String k) {
        return t.get(k) instanceof CompoundTag c ? c : new CompoundTag();
    }

    public static CompoundTag getCompoundOrEmpty(ListTag t, int i) {
        return i >= 0 && i < t.size() && t.get(i) instanceof CompoundTag c ? c : new CompoundTag();
    }

    public static ListTag getListOrEmpty(CompoundTag t, String k) {
        return t.get(k) instanceof ListTag l ? l : new ListTag();
    }

    public static Optional<CompoundTag> getCompound(CompoundTag t, String k) {
        return t.get(k) instanceof CompoundTag c ? Optional.of(c) : Optional.empty();
    }

    public static Optional<String> getString(CompoundTag t, String k) {
        return t.get(k) instanceof net.minecraft.nbt.StringTag s ? Optional.of(s.getAsString()) : Optional.empty();
    }

    public static Optional<byte[]> getByteArray(CompoundTag t, String k) {
        return t.get(k) instanceof net.minecraft.nbt.ByteArrayTag a ? Optional.of(a.getAsByteArray()) : Optional.empty();
    }

    public static Optional<int[]> getIntArray(CompoundTag t, String k) {
        return t.get(k) instanceof net.minecraft.nbt.IntArrayTag a ? Optional.of(a.getAsIntArray()) : Optional.empty();
    }

    public static Optional<long[]> getLongArray(CompoundTag t, String k) {
        return t.get(k) instanceof net.minecraft.nbt.LongArrayTag a ? Optional.of(a.getAsLongArray()) : Optional.empty();
    }

    public static Set<String> keys(CompoundTag t) {
        return t.getAllKeys();
    }
    *///?}
}
