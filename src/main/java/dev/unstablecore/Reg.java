package dev.unstablecore;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

import java.util.Locale;
import java.util.Optional;

/** Looks things up in the game's registries by id, e.g. "netherite_sword" or "minecraft:sharpness". */
public final class Reg {
    private Reg() {}

    public static <T> Optional<Holder.Reference<T>> find(ResourceKey<? extends Registry<T>> registry, String id) {
        if (id == null || id.isBlank()) return Optional.empty();
        String clean = id.trim().toLowerCase(Locale.ROOT);
        Identifier ident = clean.contains(":") ? Identifier.tryParse(clean) : Identifier.withDefaultNamespace(clean);
        if (ident == null) return Optional.empty();
        HolderGetter<T> getter = UnstableCore.server().registryAccess().lookupOrThrow(registry);
        return getter.get(ResourceKey.create(registry, ident));
    }
}
