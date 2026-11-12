package io.papermc.paper.datapack;

import java.util.Collection;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class PaperDatapackManager implements DatapackManager {

    private final PackRepository repository;

    public PaperDatapackManager(final PackRepository repository) {
        this.repository = repository;
    }

    @Override
    public void refreshPacks() {
        this.repository.reload();
    }

    @Override
    public @Nullable Datapack getPack(final @NotNull String name) {
        final Pack pack = this.repository.getPack(name);
        return pack == null ? null : new PaperDatapack(pack);
    }

    @Override
    public @NotNull Collection<Datapack> getPacks() {
        return wrap(this.repository.getAvailablePacks());
    }

    @Override
    public @NotNull Collection<Datapack> getEnabledPacks() {
        return wrap(this.repository.getSelectedPacks());
    }

    private List<Datapack> wrap(final Collection<Pack> packs) {
        return packs.stream().<Datapack>map(PaperDatapack::new).toList();
    }

    private final class PaperDatapack implements Datapack {

        private final Pack pack;

        private PaperDatapack(final Pack pack) {
            this.pack = pack;
        }

        @Override
        public @NotNull String getName() {
            return this.pack.getId();
        }

        @Override
        public @NotNull Component getTitle() {
            return toAdventure(this.pack.getTitle());
        }

        @Override
        public @NotNull Component getDescription() {
            return toAdventure(this.pack.getDescription());
        }

        @Override
        public boolean isRequired() {
            return this.pack.isRequired();
        }

        @Override
        public boolean isEnabled() {
            return PaperDatapackManager.this.repository.getSelectedIds().contains(this.pack.getId());
        }

        @Override
        public @NotNull DatapackSource getSource() {
            final PackSource source = this.pack.getPackSource();
            if (source == PackSource.BUILT_IN) return DatapackSource.BUILT_IN;
            if (source == PackSource.FEATURE) return DatapackSource.FEATURE;
            if (source == PackSource.WORLD) return DatapackSource.WORLD;
            if (source == PackSource.SERVER) return DatapackSource.SERVER;
            return DatapackSource.DEFAULT;
        }

        private static Component toAdventure(final net.minecraft.network.chat.Component component) {
            return LegacyComponentSerializer.legacySection().deserialize(CraftChatMessage.fromComponent(component));
        }
    }
}
