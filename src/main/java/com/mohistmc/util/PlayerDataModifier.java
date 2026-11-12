package com.mohistmc.util;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.minecraft.advancements.critereon.NbtPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.RecipeBook;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.bukkit.craftbukkit.v1_20_R1.persistence.CraftPersistentDataContainer;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Applies {@code /data} edits to an online player.
 *
 * <p>Vanilla refuses to write player NBT because reloading a whole player
 * from a tag desyncs the client and resets state the tag does not describe.
 * Instead, each changed top-level tag is applied through the setter that owns
 * it, and the client is resynced where vanilla would not do so on its own.
 * The approach and tag list follow the ModifyPlayerData mod by
 * eclipseisoffline (LGPL-3.0), adapted to the 1.20.1 save format.
 *
 * <p>An edit is validated as a whole before anything is applied: touching a
 * tag that cannot be written, or giving a tag the wrong type, fails the
 * command and leaves the player unchanged.
 */
public final class PlayerDataModifier {

    private static final DynamicCommandExceptionType ERROR_UNSUPPORTED = new DynamicCommandExceptionType(
            keys -> Component.literal("Unable to modify player data: " + keys + " cannot be changed this way"));
    private static final DynamicCommandExceptionType ERROR_INVALID = new DynamicCommandExceptionType(
            keys -> Component.literal("Unable to modify player data: invalid value for " + keys));

    /**
     * Tags whose serialized value can differ between two reads in the same
     * tick ({@code bukkit.lastPlayed} is the current time), or that mods
     * serialize nondeterministically. They are never written, and a difference
     * in them is not treated as an edit.
     */
    private static final Set<String> IGNORED = Set.of("bukkit", "ForgeCaps");

    private PlayerDataModifier() {
    }

    public static void apply(ServerPlayer player, CompoundTag newTag) throws CommandSyntaxException {
        CompoundTag oldTag = NbtPredicate.getEntityTagToCompare(player);

        Set<String> keys = new HashSet<>(oldTag.getAllKeys());
        keys.addAll(newTag.getAllKeys());

        Map<Key, Tag> changes = new EnumMap<>(Key.class);
        List<String> unsupported = new ArrayList<>();
        List<String> invalid = new ArrayList<>();
        for (String name : keys) {
            if (IGNORED.contains(name)) {
                continue;
            }
            Tag oldValue = oldTag.get(name);
            Tag newValue = newTag.get(name);
            if (Objects.equals(oldValue, newValue)) {
                continue;
            }
            Key key = Key.BY_NAME.get(name);
            if (key == null || (newValue == null && !key.removable)) {
                unsupported.add(name);
            } else if (newValue != null && !key.type.test(newValue)) {
                invalid.add(name);
            } else {
                changes.put(key, newValue);
            }
        }
        if (!unsupported.isEmpty()) {
            throw ERROR_UNSUPPORTED.create(String.join(", ", unsupported));
        }
        if (!invalid.isEmpty()) {
            throw ERROR_INVALID.create(String.join(", ", invalid));
        }

        // Position and rotation go out as one teleport, so the move fires a
        // single PlayerTeleportEvent and the client gets one position packet.
        Tag pos = changes.remove(Key.POS);
        Tag rotation = changes.remove(Key.ROTATION);
        if (pos != null || rotation != null) {
            double x = pos != null ? number(pos, 0) : player.getX();
            double y = pos != null ? number(pos, 1) : player.getY();
            double z = pos != null ? number(pos, 2) : player.getZ();
            float yaw = rotation != null ? (float) number(rotation, 0) : player.getYRot();
            float pitch = rotation != null ? (float) number(rotation, 1) : player.getXRot();
            player.teleportTo(player.serverLevel(), x, y, z, yaw, pitch, PlayerTeleportEvent.TeleportCause.COMMAND);
        }

        for (Map.Entry<Key, Tag> change : changes.entrySet()) {
            change.getKey().action.accept(player, change.getValue());
        }
    }

    private static double number(Tag list, int index) {
        return ((NumericTag) ((ListTag) list).get(index)).getAsDouble();
    }

    private static int intValue(Tag tag) {
        return ((NumericTag) tag).getAsInt();
    }

    private static float floatValue(Tag tag) {
        return ((NumericTag) tag).getAsFloat();
    }

    /** Absent boolean tags mean false, matching how vanilla omits them when unset. */
    private static boolean bool(Tag tag) {
        return tag != null && ((NumericTag) tag).getAsByte() != 0;
    }

    private static final Predicate<Tag> NUMBER = tag -> tag instanceof NumericTag;
    private static final Predicate<Tag> LIST = tag -> tag instanceof ListTag;
    private static final Predicate<Tag> COMPOUND = tag -> tag instanceof CompoundTag;
    private static final Predicate<Tag> STRING_LIST = tag -> tag instanceof ListTag list
            && (list.isEmpty() || list.getElementType() == Tag.TAG_STRING);
    private static final Predicate<Tag> COMPOUND_LIST = tag -> tag instanceof ListTag list
            && (list.isEmpty() || list.getElementType() == Tag.TAG_COMPOUND);

    private static Predicate<Tag> numberList(int size) {
        return tag -> {
            if (!(tag instanceof ListTag list) || list.size() != size) {
                return false;
            }
            for (Tag element : list) {
                if (!(element instanceof NumericTag)) {
                    return false;
                }
            }
            return true;
        };
    }

    /**
     * A writable top-level tag. Declaration order is application order, so
     * {@link #INVENTORY} lands before the selected-slot tags that read it.
     * {@code removable} tags accept {@code /data remove}; the action then gets
     * {@code null} and applies the value vanilla uses when the tag is absent.
     */
    private enum Key {
        POS("Pos", numberList(3), false, (player, value) -> {
            // Applied together with ROTATION in apply().
        }),
        ROTATION("Rotation", numberList(2), false, (player, value) -> {
            // Applied together with POS in apply().
        }),
        MOTION("Motion", numberList(3), false, (player, value) -> {
            player.setDeltaMovement(number(value, 0), number(value, 1), number(value, 2));
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }),
        FALL_DISTANCE("FallDistance", NUMBER, false, (player, value) -> player.fallDistance = floatValue(value)),
        FIRE("Fire", NUMBER, false, (player, value) -> player.setRemainingFireTicks(intValue(value))),
        AIR("Air", NUMBER, false, (player, value) -> player.setAirSupply(intValue(value))),
        INVULNERABLE("Invulnerable", NUMBER, false, (player, value) -> player.setInvulnerable(bool(value))),
        PORTAL_COOLDOWN("PortalCooldown", NUMBER, false, (player, value) -> player.setPortalCooldown(intValue(value))),
        SILENT("Silent", NUMBER, true, (player, value) -> player.setSilent(bool(value))),
        NO_GRAVITY("NoGravity", NUMBER, true, (player, value) -> player.setNoGravity(bool(value))),
        GLOWING("Glowing", NUMBER, true, (player, value) -> player.setGlowingTag(bool(value))),
        TICKS_FROZEN("TicksFrozen", NUMBER, true, (player, value) -> player.setTicksFrozen(value == null ? 0 : intValue(value))),
        HAS_VISUAL_FIRE("HasVisualFire", NUMBER, true, (player, value) -> {
            player.hasVisualFire = bool(value);
            player.setSharedFlagOnFire(player.getRemainingFireTicks() > 0);
        }),
        TAGS("Tags", STRING_LIST, true, (player, value) -> {
            Set<String> wanted = new HashSet<>();
            if (value != null) {
                for (Tag tag : (ListTag) value) {
                    wanted.add(tag.getAsString());
                }
            }
            for (String tag : new HashSet<>(player.getTags())) {
                if (!wanted.contains(tag)) {
                    player.removeTag(tag);
                }
            }
            for (String tag : wanted) {
                player.addTag(tag);
            }
        }),
        FORGE_DATA("ForgeData", COMPOUND, true, (player, value) -> {
            CompoundTag data = player.getPersistentData();
            for (String key : new HashSet<>(data.getAllKeys())) {
                data.remove(key);
            }
            if (value != null) {
                data.merge(((CompoundTag) value).copy());
            }
        }),
        BUKKIT_VALUES("BukkitValues", COMPOUND, true, (player, value) -> {
            CraftPersistentDataContainer pdc = (CraftPersistentDataContainer) player.getBukkitEntity().getPersistentDataContainer();
            pdc.clear();
            if (value != null) {
                pdc.putAll(((CompoundTag) value).copy());
            }
        }),
        HEALTH("Health", NUMBER, false, (player, value) -> player.setHealth(floatValue(value))),
        HURT_TIME("HurtTime", NUMBER, false, (player, value) -> {
            player.hurtTime = intValue(value);
            player.hurtDuration = player.hurtTime;
        }),
        ABSORPTION_AMOUNT("AbsorptionAmount", NUMBER, false, (player, value) -> player.setAbsorptionAmount(floatValue(value))),
        ATTRIBUTES("Attributes", COMPOUND_LIST, false, (player, value) -> {
            // AttributeInstance.load only adds modifiers, so the saved
            // (permanent) ones are dropped first and the new list re-adds
            // what remains. Equipment modifiers are transient, never saved,
            // and stay in place.
            for (Tag entry : player.getAttributes().save()) {
                CompoundTag attributeTag = (CompoundTag) entry;
                AttributeInstance instance = BuiltInRegistries.ATTRIBUTE
                        .getOptional(ResourceLocation.tryParse(attributeTag.getString("Name")))
                        .map(player.getAttributes()::getInstance)
                        .orElse(null);
                if (instance == null) {
                    continue;
                }
                for (Tag modifierTag : attributeTag.getList("Modifiers", Tag.TAG_COMPOUND)) {
                    AttributeModifier modifier = AttributeModifier.load((CompoundTag) modifierTag);
                    if (modifier != null) {
                        instance.removePermanentModifier(modifier.getId());
                    }
                }
            }
            player.getAttributes().load((ListTag) value);
        }),
        ACTIVE_EFFECTS("ActiveEffects", COMPOUND_LIST, true, (player, value) -> {
            player.removeAllEffects(EntityPotionEffectEvent.Cause.COMMAND);
            if (value != null) {
                for (Tag tag : (ListTag) value) {
                    MobEffectInstance effect = MobEffectInstance.load((CompoundTag) tag);
                    if (effect != null) {
                        player.addEffect(effect, EntityPotionEffectEvent.Cause.COMMAND);
                    }
                }
            }
        }),
        FALL_FLYING("FallFlying", NUMBER, false, (player, value) -> {
            if (bool(value)) {
                player.startFallFlying();
            } else {
                player.stopFallFlying();
            }
        }),
        INVENTORY("Inventory", COMPOUND_LIST, true, (player, value) -> {
            if (value == null) {
                player.getInventory().clearContent();
            } else {
                player.getInventory().load((ListTag) value);
            }
        }),
        SELECTED_ITEM_SLOT("SelectedItemSlot", tag -> tag instanceof NumericTag number && Inventory.isHotbarSlot(number.getAsInt()), false, (player, value) -> {
            int slot = intValue(value);
            player.getInventory().selected = slot;
            player.connection.send(new ClientboundSetCarriedItemPacket(slot));
        }),
        // Not saved to disk: NbtPredicate adds it so /data can see the held item.
        SELECTED_ITEM("SelectedItem", COMPOUND, true, (player, value) -> {
            ItemStack item = value == null ? ItemStack.EMPTY : ItemStack.of((CompoundTag) value);
            player.getInventory().setItem(player.getInventory().selected, item);
        }),
        SLEEP_TIMER("SleepTimer", NUMBER, false, (player, value) -> player.sleepCounter = intValue(value)),
        SCORE("Score", NUMBER, false, (player, value) -> player.setScore(intValue(value))),
        FOOD_LEVEL("foodLevel", NUMBER, false, (player, value) -> player.getFoodData().setFoodLevel(intValue(value))),
        FOOD_TICK_TIMER("foodTickTimer", NUMBER, false, (player, value) -> player.getFoodData().tickTimer = intValue(value)),
        FOOD_SATURATION_LEVEL("foodSaturationLevel", NUMBER, false, (player, value) -> player.getFoodData().setSaturation(floatValue(value))),
        FOOD_EXHAUSTION_LEVEL("foodExhaustionLevel", NUMBER, false, (player, value) -> player.getFoodData().setExhaustion(floatValue(value))),
        ABILITIES("abilities", COMPOUND, false, (player, value) -> {
            // loadSaveData reads the "abilities" child of the tag it is given.
            CompoundTag wrapper = new CompoundTag();
            wrapper.put("abilities", value.copy());
            player.getAbilities().loadSaveData(wrapper);
            player.onUpdateAbilities();
        }),
        ENDER_ITEMS("EnderItems", COMPOUND_LIST, true, (player, value) ->
                player.getEnderChestInventory().fromTag(value == null ? new ListTag() : (ListTag) value)),
        RECIPE_BOOK("recipeBook", COMPOUND, false, (player, value) -> {
            // fromNbt only adds recipes, so the book is emptied first; the
            // init packet then replaces the client's copy wholesale.
            player.getRecipeBook().copyOverData(new RecipeBook());
            player.getRecipeBook().fromNbt((CompoundTag) value, player.server.getRecipeManager());
            player.getRecipeBook().sendInitialRecipeBook(player);
        });

        private static final Map<String, Key> BY_NAME = new HashMap<>();

        static {
            for (Key key : values()) {
                BY_NAME.put(key.name, key);
            }
        }

        private final String name;
        private final Predicate<Tag> type;
        private final boolean removable;
        private final BiConsumer<ServerPlayer, Tag> action;

        Key(String name, Predicate<Tag> type, boolean removable, BiConsumer<ServerPlayer, Tag> action) {
            this.name = name;
            this.type = type;
            this.removable = removable;
            this.action = action;
        }
    }
}
