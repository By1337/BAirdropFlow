package dev.by1337.baf.loot.item;

import dev.by1337.core.BCore;
import dev.by1337.item.ItemModel;
import dev.by1337.item.registry.GlobalItemRegistry;
import dev.by1337.yaml.codec.DataResult;
import dev.by1337.yaml.codec.YamlCodec;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.Base64;

public class ItemHolder {
    public static final ItemHolder DIRT = new ItemHolder(Material.DIRT);
    public static final YamlCodec<ItemHolder> CODEC = YamlCodec.STRING.flatMap(
            s -> DataResult.accept(() -> new ItemHolder(s), t -> DataResult.error("Failed to decode item")),
            ItemHolder::encoded
    );
    private String reference;
    private byte[] bytes;
    private transient ItemStack itemStack;
    private transient ItemModel model;
    private Material defaultMaterial;

    private ItemHolder(Material material) {
        defaultMaterial = material;
    }

    public ItemHolder(ItemStack itemStack) {
        this.itemStack = itemStack.clone();
    }

    public ItemHolder(byte[] bytes) {
        this.bytes = bytes.clone();
    }

    public ItemHolder(String encoded) {
        if (encoded.contains(":")) {
            if (!encoded.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalArgumentException(encoded);
            reference = encoded;
            if (encoded.startsWith("minecraft:")) {
                defaultMaterial = Material.matchMaterial(encoded);
                if (defaultMaterial == null || !defaultMaterial.isItem() || defaultMaterial.isAir())
                    throw new IllegalArgumentException(encoded);
            }
        } else {
            bytes = Base64.getDecoder().decode(encoded);
        }
    }

    public String reference() {
        return reference;
    }

    public boolean available() {
        if (reference == null || defaultMaterial != null) return true;
        int split = reference.indexOf(':');
        var registry = GlobalItemRegistry.get(reference.substring(0, split));
        return registry != null && registry.byId(reference.substring(split + 1)) != null;
    }

    public String encoded() {
        return reference == null ? asBase64() : reference;
    }


    public String asBase64() {
        if (reference != null) return Base64.getEncoder().encodeToString(BCore.getItemStackSerializer().serialize(getItemStack(), null));
        if (bytes == null) bytes = BCore.getItemStackSerializer().serialize(getItemStack(), null);
        return Base64.getEncoder().encodeToString(bytes);
    }

    public ItemStack getItemStack() {
        if (reference != null && defaultMaterial == null) {
            ItemStack stack = GlobalItemRegistry.resolveItemStack(reference);
            if (stack == null) throw new IllegalStateException("Unknown registry item: " + reference);
            return stack;
        }
        if (itemStack != null) return itemStack.clone();
        itemStack = defaultMaterial == null
                ? BCore.getItemStackSerializer().deserialize(bytes, null)
                : new ItemStack(defaultMaterial);
        return itemStack.clone();
    }

    public ItemModel itemModel() {
        if (reference != null) return ItemModel.fromItemStack(getItemStack());
        if (model != null) return model;
        return model = ItemModel.fromItemStack(getItemStack());
    }
}
