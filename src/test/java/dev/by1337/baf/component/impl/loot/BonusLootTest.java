package dev.by1337.baf.component.impl.loot;

import dev.by1337.yaml.YamlValue;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BonusLootTest {
    @Test
    void thresholdsAndCap() {
        var config = SpreadingComponent.Config.DECODER.decode(YamlValue.wrap(Map.of("loot_table", "events",
                "bonus", Map.of("table", "rare", "chance", 1.0, "extra_every", 50, "max_attempts", 3)))).getOrThrow();
        var r = new Random(1);
        var b = config.bonus();
        assertEquals(0, b.roll(0, r));
        assertEquals(1, b.roll(49, r));
        assertEquals(2, b.roll(50, r));
        assertEquals(3, b.roll(500, r));
        assertEquals(0, new BonusLoot("rare", 0, 50, 3).roll(100, r));
        assertThrows(IllegalArgumentException.class, () -> new BonusLoot("rare", 1.1, 50, 3));
    }
}
