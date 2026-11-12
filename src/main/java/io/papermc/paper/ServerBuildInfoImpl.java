package io.papermc.paper;

import com.mohistmc.MohistMC;
import org.bukkit.Bukkit;
import org.jetbrains.annotations.NotNull;

final class ServerBuildInfoImpl implements ServerBuildInfo {

    static final ServerBuildInfo INSTANCE = new ServerBuildInfoImpl();

    private ServerBuildInfoImpl() {
    }

    @Override
    public @NotNull String brandName() {
        return Bukkit.getServer() != null ? Bukkit.getName() : "Mohist";
    }

    @Override
    public @NotNull String minecraftVersionId() {
        return MohistMC.version;
    }

    @Override
    public @NotNull String minecraftVersionName() {
        return MohistMC.version;
    }

    @Override
    public @NotNull String asString(@NotNull StringRepresentation representation) {
        String brandVersion = MohistMC.versionInfo != null ? MohistMC.versionInfo.mohist() : "unknown";
        return switch (representation) {
            case VERSION_SIMPLE -> minecraftVersionId() + "-" + brandVersion;
            case VERSION_FULL -> brandName() + " " + minecraftVersionId() + "-" + brandVersion + " (MC: " + minecraftVersionName() + ")";
        };
    }
}
