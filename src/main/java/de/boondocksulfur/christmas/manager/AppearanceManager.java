package de.boondocksulfur.christmas.manager;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.tcoded.folialib.wrapper.task.WrappedTask;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import de.boondocksulfur.christmas.ChristmasSeason;
import de.boondocksulfur.christmas.util.FoliaSchedulerHelper;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Custom looks for gifts and event mobs, without changing what they are underneath.
 *
 * <ul>
 *   <li>{@code head}: a player head with a texture (Base64 value, texture URL or hash). Works for
 *       every client, no resource pack needed.</li>
 *   <li>{@code model}: an item with an {@code item_model} from the server's resource pack.</li>
 *   <li>{@code trapped_chest} (gifts only): gifts are trapped chests, so a resource pack can give
 *       them their own chest texture without touching normal chests.</li>
 * </ul>
 *
 * Wichtel wear the look on their head, plus an optional outfit: dyed leather and/or an
 * equipment texture from the resource pack. Elves and snowmen carry the look as an
 * {@link ItemDisplay} passenger while they are invisible themselves. Gifts with a head or model
 * become barrels hidden under an {@link ItemDisplay}: a barrel has no lid that could poke through.
 *
 * <p>Displays are never saved with the world: they are recreated when their gift or mob is
 * adopted, so a crash cannot leave orphans behind.
 */
public class AppearanceManager {

    /** Display carried by an event mob. */
    public static final String TAG_LOOK_MOB = "XMAS_LOOK_MOB";
    /** Display above a gift barrel. */
    public static final String TAG_LOOK_GIFT = "XMAS_LOOK_GIFT";

    public enum Kind {
        GIFT("gifts.appearance", false),
        WICHTEL("wichtel.appearance", true),
        ELF("elves.appearance", true),
        SNOWMAN("snowmen.appearance", true);

        final String path;
        final boolean mobConfig;

        Kind(String path, boolean mobConfig) {
            this.path = path;
            this.mobConfig = mobConfig;
        }
    }

    public enum Mode { VANILLA, HEAD, MODEL, TRAPPED_CHEST }

    /** A configured look; {@code item} is a template, always cloned before use. */
    public record Look(Mode mode, ItemStack item, float scale, float offsetY, Animation animation) {
        /** @return {@code true} if the look shows an item (head or model) */
        public boolean custom() { return item != null; }
    }

    /**
     * Movement of a passenger look, played by interpolated display transformations (the client
     * smooths between the poses the server sends).
     *
     * @param wings     wing model shown twice, hinged at the back; {@code null} = no wings
     * @param wingY     hinge height relative to the look's centre, in blocks at scale 1
     * @param wingBack  hinge distance behind the look's centre, in blocks at scale 1
     * @param flapTicks ticks for one wing stroke (open or close)
     * @param bob       height of the hover movement in blocks, 0 = none
     */
    public record Animation(ItemStack wings, float wingY, float wingBack, int flapTicks, float bob) {
        boolean moves() { return wings != null || bob > 0f; }
    }

    private static final Animation STILL = new Animation(null, 0f, 0f, 4, 0f);

    /** Clothes for the Wichtel; a {@code null} piece is not worn. Templates, cloned before use. */
    public record Outfit(ItemStack helmet, ItemStack chestplate, ItemStack leggings, ItemStack boots) { }

    private static final Look VANILLA = new Look(Mode.VANILLA, null, 1f, 0f, STILL);
    private static final Outfit NO_OUTFIT = new Outfit(null, null, null, null);
    private static final String OUTFIT_PATH = "wichtel.appearance.outfit";
    private static final long ROTATION_PERIOD = 2L;

    private final ChristmasSeason plugin;
    private final FoliaSchedulerHelper scheduler;
    private volatile Map<Kind, Look> looks = Map.of();
    private volatile Outfit wichtelOutfit = NO_OUTFIT;
    /** In {@code model} mode: the model is the whole Wichtel, the zombie is hidden. */
    private volatile boolean wichtelHideZombie = true;
    /** Rotation sync per vehicle (entity scheduler). */
    private final Map<UUID, WrappedTask> rotationTasks = new ConcurrentHashMap<>();

    public AppearanceManager(ChristmasSeason plugin) {
        this.plugin = plugin;
        this.scheduler = plugin.getFoliaScheduler();
        reload();
    }

    // ------------------------------------------------------------ config

    /** Reads all looks from config.yml and mobs.yml; invalid entries fall back to the normal look. */
    public void reload() {
        Map<Kind, Look> next = new java.util.EnumMap<>(Kind.class);
        for (Kind kind : Kind.values()) next.put(kind, read(kind));
        looks = next;
        wichtelOutfit = readOutfit(plugin.getMobConfig().getConfigurationSection(OUTFIT_PATH));
        wichtelHideZombie = plugin.getMobConfig().getBoolean("wichtel.appearance.hideZombie", true);
        validateDecorationModels();
    }

    /**
     * Reads the Wichtel outfit. Colors dye the leather; {@code equipment} names an equipment
     * texture from the resource pack ({@code assets/<namespace>/equipment/<name>.json}), worn on
     * every piece. Without it only colored pieces are worn.
     */
    private Outfit readOutfit(ConfigurationSection sec) {
        if (sec == null) return NO_OUTFIT;
        String eqValue = sec.getString("equipment", "");
        NamespacedKey equipment = null;
        if (eqValue != null && !eqValue.isBlank()) {
            equipment = parseModelKey(eqValue);
            if (equipment == null) {
                plugin.getLanguageManager().logWarning("log.config.invalid-outfit-equipment", "mobs.yml", OUTFIT_PATH + ".equipment", eqValue);
            }
        }
        return new Outfit(
                outfitPiece(sec, "helmet", Material.LEATHER_HELMET, EquipmentSlot.HEAD, EquipmentSlotGroup.HEAD, equipment),
                outfitPiece(sec, "chestplate", Material.LEATHER_CHESTPLATE, EquipmentSlot.CHEST, EquipmentSlotGroup.CHEST, equipment),
                outfitPiece(sec, "leggings", Material.LEATHER_LEGGINGS, EquipmentSlot.LEGS, EquipmentSlotGroup.LEGS, equipment),
                outfitPiece(sec, "boots", Material.LEATHER_BOOTS, EquipmentSlot.FEET, EquipmentSlotGroup.FEET, equipment));
    }

    private ItemStack outfitPiece(ConfigurationSection sec, String key, Material material, EquipmentSlot slot,
                                  EquipmentSlotGroup group, NamespacedKey equipment) {
        String value = sec.getString(key, "");
        Color color = null;
        if (value != null && !value.isBlank()) {
            color = parseColor(value);
            if (color == null) {
                plugin.getLanguageManager().logWarning("log.config.invalid-outfit-color", "mobs.yml", OUTFIT_PATH + "." + key, value);
            }
        }
        if (color == null && equipment == null) return null;
        ItemStack item = new ItemStack(material);
        if (!(item.getItemMeta() instanceof LeatherArmorMeta meta)) return null;
        if (color != null) meta.setColor(color);
        if (equipment != null) {
            EquippableComponent eq = meta.getEquippable();
            eq.setSlot(slot);
            eq.setModel(equipment);
            meta.setEquippable(eq);
        }
        // Clothes, not armor: a modifier replaces the default armor points of the piece
        meta.addAttributeModifier(Attribute.ARMOR, new AttributeModifier(
                new NamespacedKey(plugin, "outfit_" + key), 0, AttributeModifier.Operation.ADD_NUMBER, group));
        item.setItemMeta(meta);
        return item;
    }

    /** @return the color for {@code #RRGGBB} or {@code RRGGBB}, or {@code null} */
    static Color parseColor(String value) {
        String v = value.trim();
        if (v.startsWith("#")) v = v.substring(1);
        if (!v.matches("[0-9a-fA-F]{6}")) return null;
        return Color.fromRGB(Integer.parseInt(v, 16));
    }

    /** Warns about entries of {@code decoration.models} that would be ignored. */
    private void validateDecorationModels() {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("decoration.models");
        if (sec == null) return;
        for (String material : sec.getKeys(false)) {
            String value = sec.getString(material, "");
            if (Material.matchMaterial(material) == null) {
                plugin.getLanguageManager().logWarning("log.config.unknown-material", material, "decoration.models");
            } else if (!value.isBlank() && parseModelKey(value) == null) {
                plugin.getLanguageManager().logWarning("log.config.invalid-decoration-model", value, material);
            }
        }
    }

    private Look read(Kind kind) {
        ConfigurationSection sec = (kind.mobConfig ? plugin.getMobConfig() : plugin.getConfig()).getConfigurationSection(kind.path);
        String file = kind.mobConfig ? "mobs.yml" : "config.yml";
        if (sec == null) return VANILLA;
        String modeName = sec.getString("mode", "vanilla").trim().toUpperCase(Locale.ROOT);
        Mode mode;
        try {
            mode = Mode.valueOf(modeName);
        } catch (IllegalArgumentException e) {
            plugin.getLanguageManager().logWarning("log.config.unknown-appearance-mode", file, sec.getString("mode"), kind.path);
            return VANILLA;
        }
        if (mode == Mode.VANILLA) return VANILLA;
        if (mode == Mode.TRAPPED_CHEST) {
            if (kind == Kind.GIFT) return new Look(Mode.TRAPPED_CHEST, null, 1f, 0f, STILL);
            plugin.getLanguageManager().logWarning("log.config.unknown-appearance-mode", file, sec.getString("mode"), kind.path);
            return VANILLA;
        }

        ItemStack item = mode == Mode.HEAD
                ? headItem(sec.getString("headTexture", ""))
                : modelItem(sec.getString("model", ""));
        if (item == null) {
            plugin.getLanguageManager().logWarning(mode == Mode.HEAD ? "log.config.invalid-head-texture" : "log.config.invalid-model",
                    file, kind.path);
            return VANILLA;
        }
        float scale = (float) Math.max(0.05, Math.min(16.0, sec.getDouble("scale", 1.0)));
        float offsetY = (float) Math.max(-4.0, Math.min(4.0, sec.getDouble("offsetY", 0.0)));
        return new Look(mode, item, scale, offsetY, readAnimation(sec, file, kind.path));
    }

    private Animation readAnimation(ConfigurationSection sec, String file, String path) {
        float bob = (float) Math.max(0.0, Math.min(1.0, sec.getDouble("bob", 0.0)));
        ItemStack wings = null;
        float wingY = 0f, wingBack = 0f;
        int flapTicks = 4;
        ConfigurationSection w = sec.getConfigurationSection("wings");
        if (w != null) {
            String model = w.getString("model", "");
            if (model != null && !model.isBlank()) {
                wings = modelItem(model);
                if (wings == null) plugin.getLanguageManager().logWarning("log.config.invalid-model", file, path + ".wings");
            }
            wingY = (float) Math.max(-2.0, Math.min(2.0, w.getDouble("offsetY", 0.05)));
            wingBack = (float) Math.max(-2.0, Math.min(2.0, w.getDouble("offsetBack", 0.1)));
            // The animation task runs every ROTATION_PERIOD ticks
            int ticks = Math.max(2, Math.min(40, w.getInt("strokeTicks", 4)));
            flapTicks = (int) (Math.ceil(ticks / (double) ROTATION_PERIOD) * ROTATION_PERIOD);
        }
        return new Animation(wings, wingY, wingBack, flapTicks, bob);
    }

    /**
     * @param texture Base64 texture value, a {@code textures.minecraft.net} URL or the bare
     *                texture hash
     * @return a player head with that texture, or {@code null} if the value is not usable
     */
    static ItemStack headItem(String texture) {
        String value = textureValue(texture);
        if (value == null) return null;
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (!(head.getItemMeta() instanceof SkullMeta meta)) return null;
        PlayerProfile profile = Bukkit.createProfile(UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8)));
        profile.setProperty(new ProfileProperty("textures", value));
        meta.setPlayerProfile(profile);
        head.setItemMeta(meta);
        return head;
    }

    /** @return the Base64 {@code textures} property for the given input, or {@code null} */
    static String textureValue(String texture) {
        if (texture == null) return null;
        String t = texture.trim();
        if (t.isEmpty()) return null;
        String url = null;
        if (t.startsWith("http://") || t.startsWith("https://")) {
            url = t;
        } else if (t.matches("[0-9a-fA-F]{32,64}")) {
            // Same form as the URLs Mojang itself puts into head textures
            url = "http://textures.minecraft.net/texture/" + t.toLowerCase(Locale.ROOT);
        }
        if (url != null) {
            if (!url.matches("https?://textures\\.minecraft\\.net/texture/[0-9a-fA-F]+")) return null;
            String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}";
            return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        }
        try {
            String json = new String(Base64.getDecoder().decode(t), StandardCharsets.UTF_8);
            return json.contains("\"textures\"") && json.contains("textures.minecraft.net") ? t : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** @return an item showing the resource pack model {@code key}, or {@code null} for an invalid key */
    static ItemStack modelItem(String key) {
        NamespacedKey k = parseModelKey(key);
        if (k == null) return null;
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(k);
        item.setItemMeta(meta);
        return item;
    }

    /** @return the key for an {@code item_model} value such as {@code christmasseason:gift}, or {@code null} */
    public static NamespacedKey parseModelKey(String key) {
        if (key == null || key.isBlank()) return null;
        try {
            return NamespacedKey.fromString(key.trim().toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public Look look(Kind kind) {
        return looks.getOrDefault(kind, VANILLA);
    }

    /**
     * @return the block new gifts are made of: a trapped chest for {@code trapped_chest}, a
     * barrel under a head or model (a chest lid would poke through), otherwise a chest
     */
    public Material giftMaterial() {
        Look look = look(Kind.GIFT);
        if (look.mode() == Mode.TRAPPED_CHEST) return Material.TRAPPED_CHEST;
        return look.custom() ? Material.BARREL : Material.CHEST;
    }

    /**
     * @return the item a broken gift barrel drops: a barrel that shows the gift look in the
     * inventory and becomes a decoration gift when placed; {@code null} without a head or model look
     */
    public ItemStack giftItem(Component name, NamespacedKey marker) {
        Look look = look(Kind.GIFT);
        if (!look.custom()) return null;
        ItemStack item = new ItemStack(Material.BARREL);
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        item.setData(DataComponentTypes.ITEM_NAME, name);
        if (look.mode() == Mode.HEAD) {
            // The player head item model draws the profile of whatever stack carries it
            item.setData(DataComponentTypes.ITEM_MODEL, Key.key("minecraft", "player_head"));
            ResolvableProfile profile = look.item().getData(DataComponentTypes.PROFILE);
            if (profile != null) item.setData(DataComponentTypes.PROFILE, profile);
        } else {
            Key model = look.item().getData(DataComponentTypes.ITEM_MODEL);
            if (model != null) item.setData(DataComponentTypes.ITEM_MODEL, model);
        }
        return item;
    }

    public static boolean isLookDisplay(Entity e) {
        return e instanceof Display
                && (e.getScoreboardTags().contains(TAG_LOOK_MOB) || e.getScoreboardTags().contains(TAG_LOOK_GIFT));
    }

    /** Cancels the rotation tasks; adoption re-arms them ({@code LoadedObjectSync}). */
    public void stop() {
        for (WrappedTask t : rotationTasks.values()) t.cancel();
        rotationTasks.clear();
    }

    // ------------------------------------------------------------ Wichtel

    /**
     * Puts the Wichtel look on the head and the outfit on the body (or takes them off for the
     * normal look). A head or model look replaces the outfit's helmet. In {@code model} mode the
     * zombie is invisible and wears no outfit, unless {@code hideZombie} is off: then the model
     * is just a head (hat, face) on the visible, dressed zombie. Must run on the entity's thread.
     */
    public void applyWichtel(Zombie z) {
        Look look = look(Kind.WICHTEL);
        boolean hidden = look.mode() == Mode.MODEL && wichtelHideZombie;
        Outfit outfit = hidden ? NO_OUTFIT : wichtelOutfit;
        EntityEquipment eq = z.getEquipment();
        eq.setHelmetDropChance(0f);
        eq.setChestplateDropChance(0f);
        eq.setLeggingsDropChance(0f);
        eq.setBootsDropChance(0f);
        eq.setHelmet(look.custom() ? look.item().clone() : copy(outfit.helmet()));
        eq.setChestplate(copy(outfit.chestplate()));
        eq.setLeggings(copy(outfit.leggings()));
        eq.setBoots(copy(outfit.boots()));
        z.setInvisible(hidden);
    }

    /** Takes off everything {@link #applyWichtel} puts on, e.g. while a Wichtel hides. */
    public static void stripWichtel(Zombie z) {
        EntityEquipment eq = z.getEquipment();
        eq.setHelmet(null);
        eq.setChestplate(null);
        eq.setLeggings(null);
        eq.setBoots(null);
    }

    private static ItemStack copy(ItemStack template) {
        return template == null ? null : template.clone();
    }

    // ------------------------------------------------------------ passengers

    /**
     * Replaces the look displays riding on an elf or snowman: the look itself and, if configured,
     * two wings. With the normal look the mob is visible again and carries nothing. Must run on
     * the entity's thread.
     */
    public void attachPassenger(LivingEntity vehicle, Kind kind) {
        removePassengers(vehicle);
        Look look = look(kind);
        vehicle.setInvisible(look.custom());
        if (!look.custom()) return;

        // The passenger seat is on top of the mob: centre the look on its body
        float baseY = -(float) vehicle.getHeight() / 2f + look.offsetY();
        Animation anim = look.animation();
        java.util.List<Display> displays = new java.util.ArrayList<>(4);
        displays.add(spawnPassenger(vehicle, look.item(), transformation(look, baseY)));
        if (anim.wings() != null) {
            displays.add(spawnPassenger(vehicle, anim.wings(), wingTransformation(look, baseY, false, WING_CLOSED)));
            displays.add(spawnPassenger(vehicle, anim.wings(), wingTransformation(look, baseY, true, WING_CLOSED)));
        }
        // An invisible mob shows no name tag: the name rides along as text
        if (vehicle.isCustomNameVisible() && vehicle.customName() != null) displays.add(spawnName(vehicle));
        startAnimation(vehicle, look, baseY, displays);
    }

    private TextDisplay spawnName(LivingEntity vehicle) {
        TextDisplay display = vehicle.getWorld().spawn(vehicle.getLocation(), TextDisplay.class, d -> {
            d.setPersistent(false);
            d.getScoreboardTags().add(TAG_LOOK_MOB);
            d.text(vehicle.customName());
            d.setBillboard(Display.Billboard.CENTER);
            d.setTeleportDuration((int) ROTATION_PERIOD);
            d.setTransformation(new Transformation(new Vector3f(0f, NAME_HEIGHT, 0f), new AxisAngle4f(),
                    new Vector3f(1f, 1f, 1f), new AxisAngle4f()));
        });
        vehicle.addPassenger(display);
        return display;
    }

    /** Height of the name above the mob's top, like a vanilla name tag. */
    private static final float NAME_HEIGHT = 0.3f;
    private static final float WING_OPEN = 70f;
    private static final float WING_CLOSED = 15f;
    /** Ticks for one hover cycle up and down. */
    private static final int BOB_PERIOD = 40;

    private ItemDisplay spawnPassenger(LivingEntity vehicle, ItemStack item, Transformation transformation) {
        ItemDisplay display = vehicle.getWorld().spawn(vehicle.getLocation(), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.getScoreboardTags().add(TAG_LOOK_MOB);
            d.setItemStack(item.clone());
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setBillboard(Display.Billboard.FIXED);
            d.setTeleportDuration((int) ROTATION_PERIOD);
            d.setTransformation(transformation);
            d.setRotation(vehicle.getBodyYaw(), 0f);
        });
        vehicle.addPassenger(display);
        return display;
    }

    /**
     * A wing hinged behind the look's centre. The display turns its item by 180 degrees, so the
     * wing model, drawn from its centre towards +X, points to the mob's right; the left wing is
     * the same model turned around.
     *
     * @param open angle between the wing and the mob's back, in degrees
     */
    private static Transformation wingTransformation(Look look, float y, boolean left, float open) {
        Animation a = look.animation();
        float angle = (float) Math.toRadians(left ? 180f + open : -open);
        return new Transformation(
                new Vector3f(0f, y + a.wingY() * look.scale(), -a.wingBack() * look.scale()),
                new AxisAngle4f(angle, 0f, 1f, 0f),
                new Vector3f(look.scale(), look.scale(), look.scale()),
                new AxisAngle4f());
    }

    /** Removes look displays riding on the entity. Must run on the entity's thread. */
    public void removePassengers(Entity vehicle) {
        WrappedTask t = rotationTasks.remove(vehicle.getUniqueId());
        if (t != null) t.cancel();
        for (Entity p : vehicle.getPassengers()) {
            if (p.getScoreboardTags().contains(TAG_LOOK_MOB)) p.remove();
        }
    }

    /**
     * Displays do not turn with their vehicle: copies the body rotation every other tick. Wing
     * strokes and hover go out as new transformations once per stroke; the client interpolates
     * between them, so a few small packets per second give a smooth movement.
     */
    private void startAnimation(LivingEntity vehicle, Look look, float baseY, java.util.List<Display> displays) {
        UUID id = vehicle.getUniqueId();
        Animation anim = look.animation();
        int step = anim.flapTicks();
        int[] tick = {0};
        WrappedTask task = scheduler.runForEntityTimer(vehicle, () -> {
            if (!vehicle.isValid() || !displays.stream().allMatch(Entity::isValid)) {
                displays.forEach(d -> { if (d.isValid()) d.remove(); });
                WrappedTask own = rotationTasks.remove(id);
                if (own != null) own.cancel();
                return;
            }
            float yaw = vehicle.getBodyYaw();
            for (Display d : displays) d.setRotation(yaw, 0f);
            if (!anim.moves()) return;

            tick[0] += (int) ROTATION_PERIOD;
            if (tick[0] % step != 0) return;
            int stroke = tick[0] / step;
            float y = baseY + anim.bob() * (float) Math.sin(2 * Math.PI * tick[0] / BOB_PERIOD);
            interpolate(displays.get(0), transformation(look, y), step);
            if (anim.wings() != null) {
                float open = stroke % 2 == 0 ? WING_OPEN : WING_CLOSED;
                interpolate(displays.get(1), wingTransformation(look, y, false, open), step);
                interpolate(displays.get(2), wingTransformation(look, y, true, open), step);
            }
        }, () -> {
            rotationTasks.remove(id);
            displays.forEach(d -> { if (d.isValid()) d.remove(); });
        }, ROTATION_PERIOD, ROTATION_PERIOD);
        if (task != null) {
            WrappedTask old = rotationTasks.put(id, task);
            if (old != null) old.cancel();
        }
    }

    private static void interpolate(Display display, Transformation target, int ticks) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(target);
    }

    // ------------------------------------------------------------ gifts

    /**
     * Replaces the look display above a gift barrel. The display stands in the block above
     * and is moved down onto the barrel: inside the solid barrel it would be lit as pitch black.
     * Must run on the block's thread.
     */
    public void ensureGiftDisplay(Block barrel) {
        removeGiftDisplay(barrel.getLocation());
        Look look = look(Kind.GIFT);
        if (!look.custom()) return;
        Location at = barrel.getLocation().add(0.5, 1.0, 0.5);
        barrel.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.getScoreboardTags().add(TAG_LOOK_GIFT);
            d.setItemStack(look.item().clone());
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setBillboard(Display.Billboard.FIXED);
            d.setTransformation(transformation(look, -0.5f + look.offsetY()));
        });
    }

    /** Removes the look display of the gift at this block position. Must run on its thread. */
    public void removeGiftDisplay(Location block) {
        World w = block.getWorld();
        if (w == null) return;
        Location centre = block.getBlock().getLocation().add(0.5, 1.0, 0.5);
        for (Entity e : w.getNearbyEntities(centre, 0.3, 0.3, 0.3)) {
            if (e.getScoreboardTags().contains(TAG_LOOK_GIFT)) e.remove();
        }
    }

    /** @return the block position of the gift a gift display belongs to */
    public static Location giftBlockOf(Entity display) {
        return display.getLocation().getBlock().getLocation().subtract(0, 1, 0);
    }

    private static Transformation transformation(Look look, float translateY) {
        return new Transformation(
                new Vector3f(0f, translateY, 0f),
                new AxisAngle4f(),
                new Vector3f(look.scale(), look.scale(), look.scale()),
                new AxisAngle4f());
    }
}
