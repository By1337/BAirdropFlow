package dev.by1337.baf.component.impl.loot;

import dev.by1337.yaml.decoder.RecordYamlDecoder;
import dev.by1337.yaml.decoder.YamlDecoder;
import java.util.random.RandomGenerator;

/** Optional independent rolls for a single distribution node, outside the ordinary loot budget. */
public record BonusLoot(String table, double chance, int extraEvery, int maxAttempts) {
    static final YamlDecoder<BonusLoot> DECODER = RecordYamlDecoder.mapOf(BonusLoot::new,
            YamlDecoder.STRING.fieldOf("table"),
            YamlDecoder.DOUBLE.fieldOf("chance"),
            YamlDecoder.INT.fieldOf("extra_every"),
            YamlDecoder.INT.fieldOf("max_attempts"));

    public BonusLoot {
        if (table.isBlank() || !Double.isFinite(chance) || chance < 0 || chance > 1
                || extraEvery < 1 || maxAttempts < 1 || maxAttempts > 64) {
            throw new IllegalArgumentException("Invalid bonus loot settings");
        }
    }

    int roll(int online, RandomGenerator random) {
        if (online <= 0) return 0;
        int attempts = 1 + Math.min(maxAttempts - 1, online / extraEvery);
        int count = 0;
        for (int i = 0; i < attempts; i++) {
            if (random.nextDouble() < chance) count++;
        }
        return count;
    }
}
