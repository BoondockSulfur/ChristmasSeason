package de.boondocksulfur.christmas.manager;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import de.boondocksulfur.christmas.ChristmasSeason;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Custom looks for event mobs, without changing what they are underneath.
 *
 * <ul>
 *   <li>{@code head}: a player head with a texture (Base64 value, texture URL or hash). Works for
 *       every client, no resource pack needed.</li>
 *   <li>{@code model}: an item with an {@code item_model} from the server's resource pack.</li>
 * </ul>
 *
 * Wichtel wear the look on their head; in {@code model} mode the zombie itself is invisible.
 * Independent of the mode, Wichtel can wear dyed leather clothes ({@code outfit}).
 */
public class AppearanceManager {

    public enum Kind {
        WICHTEL("wichtel.appearance", true);

        final String path;
        final boolean mobConfig;

        Kind(String path, boolean mobConfig) {
            this.path = path;
            this.mobConfig = mobConfig;
        }
    }

    public enum Mode { VANILLA, HEAD, MODEL }

    /** A configured look; {@code item} is a template, always cloned before use. */
    public record Look(Mode mode, ItemStack item) {
        public boolean custom() { return mode != Mode.VANILLA; }
    }

    private static final Look VANILLA = new Look(Mode.VANILLA, null);

    /** Dyed leather clothes; a {@code null} piece is not worn. Templates, cloned before use. */
    public record Outfit(ItemStack chestplate, ItemStack leggings, ItemStack boots) { }

    private static final Outfit NO_OUTFIT = new Outfit(null, null, null);

    private final ChristmasSeason plugin;
    private volatile Map<Kind, Look> looks = Map.of();
    private volatile Outfit wichtelOutfit = NO_OUTFIT;

    public AppearanceManager(ChristmasSeason plugin) {
        this.plugin = plugin;
        reload();
    }

    // ------------------------------------------------------------ config

    /** Reads all looks from config.yml and mobs.yml; invalid entries fall back to the normal look. */
    public void reload() {
        Map<Kind, Look> next = new java.util.EnumMap<>(Kind.class);
        for (Kind kind : Kind.values()) next.put(kind, read(kind));
        looks = next;
        wichtelOutfit = readOutfit(plugin.getMobConfig().getConfigurationSection("wichtel.appearance.outfit"),
                "wichtel.appearance.outfit");
        validateDecorationModels();
    }

    private Outfit readOutfit(ConfigurationSection sec, String path) {
        if (sec == null) return NO_OUTFIT;
        return new Outfit(
                outfitPiece(sec, path, "chestplate", Material.LEATHER_CHESTPLATE, EquipmentSlotGroup.CHEST),
                outfitPiece(sec, path, "leggings", Material.LEATHER_LEGGINGS, EquipmentSlotGroup.LEGS),
                outfitPiece(sec, path, "boots", Material.LEATHER_BOOTS, EquipmentSlotGroup.FEET));
    }

    private ItemStack outfitPiece(ConfigurationSection sec, String path, String key, Material material, EquipmentSlotGroup slot) {
        String value = sec.getString(key, "");
        if (value == null || value.isBlank()) return null;
        Color color = parseColor(value);
        if (color == null) {
            plugin.getLanguageManager().logWarning("log.config.invalid-outfit-color", "mobs.yml", path + "." + key, value);
            return null;
        }
        ItemStack item = new ItemStack(material);
        if (!(item.getItemMeta() instanceof LeatherArmorMeta meta)) return null;
        meta.setColor(color);
        // Clothes, not armor: a modifier replaces the default armor points of the piece
        meta.addAttributeModifier(Attribute.ARMOR, new AttributeModifier(
                new NamespacedKey(plugin, "outfit_" + key), 0, AttributeModifier.Operation.ADD_NUMBER, slot));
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

        ItemStack item = mode == Mode.HEAD
                ? headItem(sec.getString("headTexture", ""))
                : modelItem(sec.getString("model", ""));
        if (item == null) {
            plugin.getLanguageManager().logWarning(mode == Mode.HEAD ? "log.config.invalid-head-texture" : "log.config.invalid-model",
                    file, kind.path);
            return VANILLA;
        }
        return new Look(mode, item);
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

    // ------------------------------------------------------------ Wichtel

    /**
     * Puts the Wichtel look on the head and the outfit on the body (or takes them off for the
     * normal look). In {@code model} mode the zombie itself is invisible and wears no outfit.
     * Must run on the entity's thread.
     */
    public void applyWichtel(Zombie z) {
        Look look = look(Kind.WICHTEL);
        boolean model = look.mode() == Mode.MODEL;
        Outfit outfit = model ? NO_OUTFIT : wichtelOutfit;
        EntityEquipment eq = z.getEquipment();
        eq.setHelmetDropChance(0f);
        eq.setChestplateDropChance(0f);
        eq.setLeggingsDropChance(0f);
        eq.setBootsDropChance(0f);
        eq.setHelmet(look.custom() ? look.item().clone() : null);
        eq.setChestplate(copy(outfit.chestplate()));
        eq.setLeggings(copy(outfit.leggings()));
        eq.setBoots(copy(outfit.boots()));
        z.setInvisible(model);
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
}
