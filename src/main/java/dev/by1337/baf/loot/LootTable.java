package dev.by1337.baf.loot;

import dev.by1337.bmenu.random.WeightedItem;
import dev.by1337.bmenu.random.WeightedItemSelector;
import dev.by1337.yaml.codec.RecordYamlCodecBuilder;
import dev.by1337.yaml.codec.YamlCodec;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class LootTable {
    public static final YamlCodec<LootTable> CODEC = RecordYamlCodecBuilder.mapOf(
            LootTable::new,
            LootEntry.CODEC.listOf().fieldOf("items", LootTable::items, List.of()),
            YamlCodec.INT.fieldOf("budget_per_roll", t -> t.budgetPerRoll, 0)
    );
    private final int budgetPerRoll;
    private List<LootEntry> items;
    private WeightedItemSelector<LootEntry> selector;
    private boolean selectorReady;

    public LootTable(List<LootEntry> items) {
        this(items, 0);
    }

    public LootTable(List<LootEntry> items, int budgetPerRoll) {
        if (budgetPerRoll < 0) throw new IllegalArgumentException("Negative budget per roll");
        this.budgetPerRoll = budgetPerRoll;
        setItems(items);
    }

    public List<LootEntry> items() {
        return items;
    }

    public void setItems(List<LootEntry> items) {
        this.items = List.copyOf(items);
        selector = null;
        selectorReady = false;
    }

    public LootEntry selectItem() {
        if (!selectorReady) {
            double max = items.stream().mapToDouble(LootEntry::weight).max().orElse(0);
            if (max > 0) {
                // Normalize before summing so large finite weights cannot overflow.
                var weighted = items.stream().filter(v -> v.weight() > 0)
                        .map(v -> WeightedItem.of(v.weight() / max, v)).toList();
                selector = new WeightedItemSelector<>(weighted);
            }
            selectorReady = true;
        }
        return selector == null ? null : selector.getRandomItem();
    }

    public List<ItemStack> generate(int rolls) {
        if (rolls < 0) throw new IllegalArgumentException("Количество прокруток не может быть отрицательным");
        if (budgetPerRoll > 0) return generateBudgeted(rolls);
        List<ItemStack> result = new ArrayList<>();
        for (int i = 0; i < rolls; i++) {
            LootEntry entry = selectItem();
            if (entry == null) break;
            result.add(entry.generate());
        }
        return result;
    }

    // Rolls bound both the number of slots and the total cost. Leave at most
    // twice the average for each remaining slot, then spend the balance.
    private List<ItemStack> generateBudgeted(int rolls) {
        var result = new ArrayList<ItemStack>();
        var random = ThreadLocalRandom.current();
        long remaining = (long) rolls * budgetPerRoll;
        var pool = items.stream().filter(e -> e.weight() > 0 && e.unitCost() > 0
                && e.minCount() > 0 && e.maxCount() > 0 && e.itemHolder().available()).toList();
        double scale = pool.stream().mapToDouble(LootEntry::weight).max().orElse(0);
        for (int slots = rolls; slots > 0 && remaining > 0; slots--) {
            long required = Math.max(1, remaining - 2L * budgetPerRoll * (slots - 1));
            var choices = new ArrayList<WeightedItem<LootEntry>>();
            long best = 0;
            for (var entry : pool) {
                int cost = entry.unitCost();
                long count = Math.min(entry.maxCount(), remaining / cost);
                if (count < entry.minCount()) continue;
                long value = count * cost;
                // If no stack can fill the gap, use the closest affordable one.
                long score = Math.min(required, value);
                if (score < best) continue;
                if (score > best) choices.clear();
                best = score;
                choices.add(WeightedItem.of(entry.weight() / scale, entry));
            }
            if (choices.isEmpty()) break;
            var entry = new WeightedItemSelector<>(choices, random).getRandomItem();
            var stack = entry.itemHolder().getItemStack();
            int cost = entry.unitCost();
            int max = (int) Math.min(Math.min(entry.maxCount(), stack.getMaxStackSize()), remaining / cost);
            int min = (int) Math.max(entry.minCount(), Math.min(max, Math.ceilDiv(required, cost)));
            stack.setAmount(random.nextInt(Math.min(min, max), max + 1));
            result.add(stack);
            remaining -= (long) stack.getAmount() * cost;
        }
        return result;
    }
}
