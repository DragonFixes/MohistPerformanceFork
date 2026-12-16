package com.mohistmc.forge;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import com.google.common.collect.ImmutableMap;
import com.mohistmc.MohistMC;
import com.mohistmc.api.ServerAPI;
import com.mohistmc.bukkit.entity.MohistModsEntity;
import com.mohistmc.dynamicenum.MohistDynamEnum;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.stats.StatType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.HangingSignBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.registries.ForgeRegistries;
import org.bukkit.Art;
import org.bukkit.Fluid;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.WorldType;
import org.bukkit.block.Biome;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockStates;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftChest;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftDecoratedPot;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftHangingSign;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftSign;
import org.bukkit.craftbukkit.v1_20_R1.enchantments.CraftEnchantment;
import org.bukkit.craftbukkit.v1_20_R1.potion.CraftPotionEffectType;
import org.bukkit.craftbukkit.v1_20_R1.potion.CraftPotionUtil;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftMagicNumbers;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftSpawnCategory;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.SpawnCategory;
import org.bukkit.entity.Villager;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

public class ForgeInjectBukkit {

    public static BiMap<ResourceKey<LevelStem>, World.Environment> environment =
            HashBiMap.create(ImmutableMap.<ResourceKey<LevelStem>, World.Environment>builder()
                    .put(LevelStem.OVERWORLD, World.Environment.NORMAL)
                    .put(LevelStem.NETHER, World.Environment.NETHER)
                    .put(LevelStem.END, World.Environment.THE_END)
                    .build());

    public static BiMap<World.Environment, ResourceKey<LevelStem>> environment0 =
            HashBiMap.create(ImmutableMap.<World.Environment, ResourceKey<LevelStem>>builder()
                    .put(World.Environment.NORMAL, LevelStem.OVERWORLD)
                    .put(World.Environment.NETHER, LevelStem.NETHER)
                    .put(World.Environment.THE_END, LevelStem.END)
                    .build());

    public static Map<Villager.Profession, ResourceLocation> profession = new HashMap<>();
    public static Map<ResourceLocation, org.bukkit.attribute.Attribute> attributemap = new HashMap<>();
    public static Map<StatType<?>, Statistic> statisticMap = new HashMap<>();
    public static Map<net.minecraft.world.level.biome.Biome, Biome> biomeBiomeMap = new HashMap<>();
    public static Map<MobCategory, SpawnCategory> spawnCategoryMap = new HashMap<>();


    public static void init() {
        addEnumMaterialInItems();
        addEnumMaterialsInBlocks();
        addEnumBiome();
        addEnumEnchantment();
        addEnumEffectAndPotion();
        addFluid();
        //addEnumPattern();
        addEnumEntity();
        addEnumVillagerProfession();
        addEnumArt();
        addEnumParticle();
        addStatistic();
        addEnumEnvironment();
        loadSpawnCategory();
        addPose();
        addEnumAttribute();
        addModSound();
        reloadBukkitRegistries();
    }


    public static void addEnumMaterialInItems() {
        var registry = ForgeRegistries.ITEMS;
        for (Item item : registry) {
            ResourceLocation resourceLocation = registry.getKey(item);
            if (isMods(resourceLocation) || CraftMagicNumbers.ITEM_MATERIAL.get(item) == null) {
                // inject item materials into Bukkit for FML
                String materialName = constantName(resourceLocation);
                int id = Item.getId(item);
                Material material = Material.addMaterial(materialName, id, item.getMaxStackSize(item.getDefaultInstance()), false, true, resourceLocation);

                CraftMagicNumbers.ITEM_MATERIAL.put(item, material);
                CraftMagicNumbers.MATERIAL_ITEM.put(material, item);
                MohistMC.LOGGER.debug("Save-ITEM: " + material.name() + " - " + material.key);
            }
        }
    }


    public static void addEnumMaterialsInBlocks() {
        var registry = ForgeRegistries.BLOCKS;
        for (Block block : registry) {
            ResourceLocation resourceLocation = registry.getKey(block);
            if (isMods(resourceLocation) || CraftMagicNumbers.BLOCK_MATERIAL.get(block) == null) {
                // inject block materials into Bukkit for FML
                String materialName = constantName(resourceLocation);
                int id = Item.getId(block.asItem());
                Item item = Item.byId(id);
                Material material = Material.addMaterial(materialName, id, item.getMaxStackSize(item.getDefaultInstance()), true, false, resourceLocation);

                if (material != null) {
                    CraftMagicNumbers.BLOCK_MATERIAL.put(block, material);
                    CraftMagicNumbers.MATERIAL_BLOCK.put(material, block);
                    if (block.defaultBlockState().is(BlockTags.SIGNS)) {
                        CraftBlockStates.register(material, CraftSign.class, CraftSign::new, SignBlockEntity::new);
                    } else if (block.defaultBlockState().is(BlockTags.ALL_HANGING_SIGNS)) {
                        CraftBlockStates.register(material, CraftHangingSign.class, CraftHangingSign::new, HangingSignBlockEntity::new);
                    } else if (block instanceof SignBlock signBlock) {
                        BlockEntity blockEntity = signBlock.newBlockEntity(BlockPos.ZERO, block.defaultBlockState());
                        if (blockEntity instanceof HangingSignBlockEntity) {
                            CraftBlockStates.register(material, CraftHangingSign.class, CraftHangingSign::new, HangingSignBlockEntity::new);
                        } else if (blockEntity instanceof SignBlockEntity) {
                            CraftBlockStates.register(material, CraftSign.class, CraftSign::new, SignBlockEntity::new);
                        }
                    } else if (block instanceof ChestBlock chestBlock) {
                        BlockEntity blockEntity = chestBlock.newBlockEntity(BlockPos.ZERO, block.defaultBlockState());
                        if (blockEntity instanceof TrappedChestBlockEntity) {
                            CraftBlockStates.register(material, CraftChest.class, CraftChest::new, TrappedChestBlockEntity::new);
                        } else if (blockEntity instanceof ChestBlockEntity) {
                            CraftBlockStates.register(material, CraftChest.class, CraftChest::new, ChestBlockEntity::new);
                        }
                    } else if (block instanceof DecoratedPotBlock) {
                        CraftBlockStates.register(material, CraftDecoratedPot.class, CraftDecoratedPot::new, DecoratedPotBlockEntity::new);
                    }
                    MohistMC.LOGGER.debug("Save-BLOCK:{} - {}", material.name(), material.key);
                }
            }
        }
    }


    public static void addEnumEnchantment() {
        // Enchantment
        for (Enchantment enchantment : ForgeRegistries.ENCHANTMENTS) {
            org.bukkit.enchantments.Enchantment.registerEnchantment(new CraftEnchantment(enchantment));
        }
        org.bukkit.enchantments.Enchantment.stopAcceptingRegistrations();
    }

    public static void addEnumEffectAndPotion() {
        // Points
        var registry_effect = ForgeRegistries.MOB_EFFECTS;
        for (MobEffect effect : registry_effect) {
            String name = normalizeName(registry_effect.getKey(effect).toString());
            CraftPotionEffectType pet = new CraftPotionEffectType(effect, name);
            PotionEffectType.registerPotionEffectType(pet);
        }
        PotionEffectType.stopAcceptingRegistrations();
        var registry = ForgeRegistries.POTIONS;
        for (Potion potion : ForgeRegistries.POTIONS) {
            ResourceLocation resourceLocation = registry.getKey(potion);
            if (isMods(resourceLocation) && CraftPotionUtil.toBukkit(resourceLocation.toString()).getType() == PotionType.UNCRAFTABLE && potion != Potions.EMPTY) {
                String name = normalizeName(resourceLocation.toString());
                MobEffectInstance effectInstance = potion.getEffects().isEmpty() ? null : potion.getEffects().get(0);
                PotionType potionType = MohistDynamEnum.addEnum(PotionType.class, name, Arrays.asList(PotionEffectType.class, Boolean.TYPE, Boolean.TYPE), Arrays.asList(effectInstance == null ? null : PotionEffectType.getById(MobEffect.getId(effectInstance.getEffect())), false, false));
                if (potionType != null) {
                    CraftPotionUtil.mods.put(potionType, resourceLocation.toString());
                    MohistMC.LOGGER.debug("Save-PotionType:" + name + " - " + potionType.name());
                }
            }
        }
    }

    public static void addEnumParticle() {
        var registry = ForgeRegistries.PARTICLE_TYPES;
        for (ParticleType<?> particleType : ForgeRegistries.PARTICLE_TYPES) {
            ResourceLocation resourceLocation = registry.getKey(particleType);
            if (isMods(resourceLocation) || org.bukkit.craftbukkit.v1_20_R1.CraftParticle.toBukkit(particleType) == null) {
                String name = constantName(resourceLocation);
                Particle particle = MohistDynamEnum.addEnum(Particle.class, name);
                if (particle != null) {
                    org.bukkit.craftbukkit.v1_20_R1.CraftParticle.putParticles(particle, resourceLocation);
                    MohistMC.LOGGER.debug("Save-ParticleType:" + name + " - " + particle.name());
                }
            }
        }
    }

    public static void addEnumBiome() {
        // Biomes are data driven: the server's registry holds the loaded ones, ForgeRegistries.BIOMES does not.
        var registry = ServerAPI.getNMSServer().registryAccess().registryOrThrow(Registries.BIOME);
        for (net.minecraft.world.level.biome.Biome biome : registry) {
            ResourceLocation resourceLocation = registry.getKey(biome);
            if (needsConstant(org.bukkit.Registry.BIOME, resourceLocation)) {
                String biomeName = constantName(resourceLocation.withPath(path -> path.replace('/', '_')));
                Biome biomeCB = MohistDynamEnum.addEnum(Biome.class, biomeName, List.of(NamespacedKey.class), List.of(CraftNamespacedKey.fromMinecraft(resourceLocation)));
                if (biomeCB != null) {
                    biomeBiomeMap.put(biome, biomeCB);
                    MohistMC.LOGGER.debug("Save-BIOME:{} - {}", biomeCB.name(), resourceLocation);
                }
            }
        }
    }


    public static void addEnumEnvironment() {
        int i = World.Environment.values().length;
        var registry = ServerAPI.getNMSServer().registryAccess().registryOrThrow(Registries.LEVEL_STEM);
        for (Entry<ResourceKey<LevelStem>, LevelStem> entry : registry.entrySet()) {
            ResourceKey<LevelStem> key = entry.getKey();
            World.Environment environment1 = environment.get(key);
            if (environment1 == null) {
                String name = normalizeName(key.location().toString());
                int id = i - 1;
                environment1 = MohistDynamEnum.addEnum(World.Environment.class, name, List.of(Integer.TYPE), List.of(id));
                environment.put(key, environment1);
                environment0.put(environment1, key);
                MohistMC.LOGGER.debug("Registered forge DimensionType as environment {}", environment1);
                i++;
            }
        }
    }


    // TODO Get mods type?
    public static WorldType addEnumWorldType(String name) {
        WorldType worldType = MohistDynamEnum.addEnum(WorldType.class, name, List.of(String.class), List.of(name));
        Map<String, WorldType> BY_NAME = ObfuscationReflectionHelper.getPrivateValue(WorldType.class, null, "BY_NAME");
        BY_NAME.put(name.toUpperCase(), worldType);
        return worldType;
    }

    public static void addEnumEntity() {
        var registry = ForgeRegistries.ENTITY_TYPES;
        for (net.minecraft.world.entity.EntityType<?> entity : registry) {
            ResourceLocation resourceLocation = registry.getKey(entity);
            if (resourceLocation != null) {
                if (needsConstant(org.bukkit.Registry.ENTITY_TYPE, resourceLocation)) {
                    String entityType = constantName(resourceLocation);
                    int typeId = entityType.hashCode();
                    EntityType bukkitType = MohistDynamEnum.addEnum(EntityType.class, entityType, List.of(String.class, Class.class, Integer.TYPE, Boolean.TYPE), List.of(entityType.toLowerCase(), MohistModsEntity.class, typeId, false));
                    if (bukkitType != null) {
                        bukkitType.hookForgeEntity(resourceLocation, entity);
                    }
                } else {
                    ServerAPI.entityTypeMap.put(entity, normalizeName(resourceLocation.getPath()));
                }
            }

        }
    }

    public static void addEnumVillagerProfession() {
        var registry = ForgeRegistries.VILLAGER_PROFESSIONS;
        for (VillagerProfession villagerProfession : registry) {
            ResourceLocation resourceLocation = registry.getKey(villagerProfession);
            if (isMods(resourceLocation)) {
                String name = normalizeName(resourceLocation.toString());
                Villager.Profession vp = MohistDynamEnum.addEnum(Villager.Profession.class, name);
                profession.put(vp, resourceLocation);
                MohistMC.LOGGER.debug("Registered forge VillagerProfession as Profession {}", vp.name());
            }
        }
    }

    public static void addEnumAttribute() {
        var registry = ForgeRegistries.ATTRIBUTES;
        for (Attribute attribute : registry) {
            ResourceLocation resourceLocation = registry.getKey(attribute);
            if (needsConstant(org.bukkit.Registry.ATTRIBUTE, resourceLocation)) {
                String name = normalizeName(resourceLocation.getPath());
                org.bukkit.attribute.Attribute ab = MohistDynamEnum.addEnum(org.bukkit.attribute.Attribute.class, name, List.of(String.class), List.of(resourceLocation.toString()));
                if (ab != null) {
                    attributemap.put(resourceLocation, ab);
                    MohistMC.LOGGER.debug("Registered forge Attribute as Attribute(Bukkit) {}", ab.name());
                }
            }
        }
    }

    public static void addFluid() {
        var registry = ForgeRegistries.FLUIDS;
        for (net.minecraft.world.level.material.Fluid fluidType : registry) {
            ResourceLocation resourceLocation = registry.getKey(fluidType);
            if (isMods(resourceLocation)) {
                String name = uniqueEnumName(Fluid.class, resourceLocation);
                Fluid fluid = MohistDynamEnum.addEnum(Fluid.class, name, List.of(NamespacedKey.class), List.of(CraftNamespacedKey.fromMinecraft(resourceLocation)));
                if (fluid != null) {
                    CraftMagicNumbers.FLUIDTYPE_FLUID.put(fluidType, fluid);
                    MohistMC.LOGGER.debug("Registered forge Fluid as Fluid(Bukkit) {}", fluid.name());
                }
            }
        }
    }

    public static void addStatistic() {
        var registry = ForgeRegistries.STAT_TYPES;
        for (StatType<?> statType : registry) {
            ResourceLocation resourceLocation = registry.getKey(statType);
            if (isMods(resourceLocation)) {
                String name = uniqueEnumName(Statistic.class, resourceLocation);
                Statistic statistic = MohistDynamEnum.addEnum(Statistic.class, name);
                statisticMap.put(statType, statistic);
                MohistMC.LOGGER.debug("Registered forge StatType as Statistic(Bukkit) {}", statistic.name());
            }
        }
    }

    private static void loadSpawnCategory() {
        for (MobCategory category : MobCategory.values()) {
            try {
                CraftSpawnCategory.toBukkit(category);
            } catch (Exception e) {
                String name = category.name();
                SpawnCategory spawnCategory = MohistDynamEnum.addEnum(SpawnCategory.class, name);
                spawnCategoryMap.put(category, spawnCategory);
                spawnCategory.isMods = true;
                MohistMC.LOGGER.debug("Registered forge MobCategory as SpawnCategory(Bukkit) {}", spawnCategory);
            }
        }
    }

    private static void addPose() {
        for (Pose pose : Pose.values()) {
            if (pose.ordinal() > 14) {
                org.bukkit.entity.Pose bukkit = MohistDynamEnum.addEnum(org.bukkit.entity.Pose.class, pose.name());
                MohistMC.LOGGER.debug("Registered forge Pose as Pose(Bukkit) {}", bukkit);
            }
        }
    }

    public static void addEnumArt() {
        int i = Art.values().length;
        for (var entry : ForgeRegistries.PAINTING_VARIANTS) {
            // Painting variants are sized in pixels, Art in blocks
            int width = entry.getWidth() / 16;
            int height = entry.getHeight() / 16;
            ResourceLocation resourceLocation = ForgeRegistries.PAINTING_VARIANTS.getKey(entry);
            if (needsConstant(org.bukkit.Registry.ART, resourceLocation)) {
                String name = constantName(resourceLocation);
                String lookupName = resourceLocation.getPath().toLowerCase(Locale.ROOT);
                int id = i;
                Art art = MohistDynamEnum.addEnum(Art.class, name, List.of(Integer.TYPE, Integer.TYPE, Integer.TYPE), List.of(id, width, height));
                Art.BY_NAME.put(lookupName, art);
                Art.BY_ID.put(id, art);
                MohistMC.LOGGER.debug("Registered forge PaintingType as Art {}", art);
                i++;
            }
        }
    }

    public static void addModSound() {
        var registry = ForgeRegistries.SOUND_EVENTS;
        for (SoundEvent statType : registry) {
            ResourceLocation resourceLocation = registry.getKey(statType);
            if (needsConstant(org.bukkit.Registry.SOUNDS, resourceLocation)) {
                String name = resourceLocation.getPath().replace(".", "_").toUpperCase(Locale.ROOT);
                Sound sound = MohistDynamEnum.addEnum(Sound.class, name, List.of(String.class), List.of(resourceLocation.toString()));
                Sound.MODD_SOUNDS.put(statType, sound);
                MohistMC.LOGGER.debug("Registered mods SoundEvent as Sound(Bukkit) {}", sound.name());
            }
        }
    }

    /**
     * The enum constant name for a mod's registry entry: its path, or its namespace and path when another constant
     * of {@code type} already has that name, since different mods may register entries with the same path.
     */
    private static <T extends Enum<T>> String uniqueEnumName(Class<T> type, ResourceLocation resourceLocation) {
        String name = normalizeName(resourceLocation.getPath());
        for (T constant : type.getEnumConstants()) {
            if (constant.name().equals(name)) {
                return normalizeName(resourceLocation.toString());
            }
        }
        return name;
    }

    /**
     * Whether a registry entry needs a Bukkit constant added for it. The namespace alone does not tell: backport mods
     * register content of later Minecraft versions under the minecraft namespace, which Bukkit has no constant for.
     */
    private static boolean needsConstant(org.bukkit.Registry<?> registry, ResourceLocation resourceLocation) {
        return resourceLocation != null && (isMods(resourceLocation) || registry.get(CraftNamespacedKey.fromMinecraft(resourceLocation)) == null);
    }

    /**
     * The enum constant name for a registry entry: namespace and path for mods, and the path alone in the minecraft
     * namespace, like every vanilla constant, so that lookups such as Material.matchMaterial("minecraft:...") find it.
     */
    private static String constantName(ResourceLocation resourceLocation) {
        return normalizeName(isMods(resourceLocation) ? resourceLocation.toString() : resourceLocation.getPath());
    }

    public static String normalizeName(String name) {
        return name.replace(':', '_')
                .replaceAll("\\s+", "_")
                .replaceAll("\\W", "")
                .toUpperCase(Locale.ENGLISH);
    }

    public static boolean isMods(ResourceLocation resourceLocation) {
        return resourceLocation != null && !resourceLocation.getNamespace().equals(NamespacedKey.MINECRAFT);
    }

    public static boolean isMods(NamespacedKey namespacedkey) {
        return !namespacedkey.getNamespace().equals(NamespacedKey.MINECRAFT);
    }

    public static void reloadBukkitRegistries() {
        for (var field : org.bukkit.Registry.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            // Mohist - isolate each registry, a single failure must not stop the remaining ones from being reloaded
            try {
                if (field.get(null) instanceof org.bukkit.Registry.SimpleRegistry<?> registry) {
                    registry.reload();
                }
            } catch (Throwable throwable) {
                MohistMC.LOGGER.warn("Failed to reload Bukkit registry {}", field.getName(), throwable);
            }
        }
    }
}
