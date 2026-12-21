package dev.by1337.baf.component.impl;

import dev.by1337.baf.Airdrop;
import dev.by1337.edsl.context.EventContext;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GatherComponentTest {
    private final List<String> events = new ArrayList<>();
    private Airdrop drop;
    private Player player;
    private GatherComponent gather;
    private EventContext ctx;

    @BeforeEach
    void setup() {
        var server = MockBukkit.mock();
        drop = new Airdrop(null, null, new Location(server.addSimpleWorld("world"), 0, 64, 0));
        player = server.addPlayer();
        player.teleport(drop.location());
        ctx = new EventContext(false, null, Airdrop.PLACEHOLDERS.bindCtx(drop));
        gather = (GatherComponent) new GatherComponent.Config(12, 2, 5, List.of("npc"),
                c -> events.add("create"), c -> events.add("arrive"), c -> events.add("tick"),
                c -> events.add("empty"), c -> events.add("ready"), c -> events.add("timeout"),
                c -> events.add("remove")).create(drop, "gather");
        drop.components().add(gather, ctx);
    }

    @AfterEach
    void cleanup() {
        if (ctx != null) ctx.close();
        MockBukkit.unmock();
    }

    private void tick(int count) {
        while (count-- > 0) {
            drop.tick(32 * 32);
            gather.onSyncTick(ctx);
        }
    }

    @Test
    void firstArrivalStartsOneFullCountdown() {
        player.teleport(drop.location().add(13, 0, 0));
        tick(60);
        player.teleport(drop.location().add(12, 0, 0));
        tick(40);
        assertEquals(List.of("create", "arrive", "tick"), events);
        assertEquals(1, gather.getPlaceholder("timer"));
        tick(1);
        assertTrue(gather.isRemoved());
        tick(100);
        assertEquals(List.of("create", "arrive", "tick", "ready", "remove"), events);
    }

    @Test
    void returningAfterCountdownDoesNotRestartIt() {
        tick(1);
        player.teleport(drop.location().add(20, 0, 0));
        tick(60);
        assertEquals(List.of("create", "arrive", "tick", "empty"), events);
        player.teleport(drop.location());
        tick(1);
        assertEquals(List.of("create", "arrive", "tick", "empty", "ready", "remove"), events);
    }

    @Test
    void spectatorDoesNotPreventTimeout() {
        player.setGameMode(GameMode.SPECTATOR);
        tick(99);
        assertFalse(gather.isRemoved());
        tick(1);
        assertEquals(List.of("create", "timeout", "remove"), events);
    }

    @Test
    void taggedPlayerNeitherStartsNorUnlocksGathering() {
        var owner = MockBukkit.createMockPlugin();
        player.setMetadata("npc", new FixedMetadataValue(owner, true));
        tick(60);
        assertEquals(List.of("create"), events);
        player.removeMetadata("npc", owner);
        tick(1);
        player.setMetadata("npc", new FixedMetadataValue(owner, true));
        tick(140);
        assertEquals(List.of("create", "arrive", "tick", "empty", "timeout", "remove"), events);
    }

    @Test
    void cancellationStopsCountdown() {
        tick(1);
        gather.markRemoved(ctx);
        tick(200);
        assertEquals(List.of("create", "arrive", "remove"), events);
    }
}
