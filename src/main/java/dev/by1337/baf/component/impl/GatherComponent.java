package dev.by1337.baf.component.impl;

import dev.by1337.baf.Airdrop;
import dev.by1337.baf.component.AbstractComponent;
import dev.by1337.baf.component.AirdropComponent;
import dev.by1337.baf.component.ComponentFactory;
import dev.by1337.baf.component.system.TimerSystem;
import dev.by1337.baf.web.NodeSchema;
import dev.by1337.edsl.EventHandler;
import dev.by1337.edsl.context.EventContext;
import dev.by1337.yaml.decoder.RecordYamlDecoder;
import dev.by1337.yaml.decoder.YamlDecoder;
import org.bukkit.GameMode;

import java.util.List;

public final class GatherComponent extends AbstractComponent implements TimerSystem.Tickable {
    private enum Phase {
        WAITING, COUNTDOWN, READY
    }

    private final Airdrop drop;
    private final Config config;
    private Phase phase = Phase.WAITING;
    private int seconds;
    private int ticks;
    private int idleTicks;

    private GatherComponent(Config config, Airdrop drop, String name) {
        super(name, drop.components());
        this.drop = drop;
        this.config = config;
        seconds = config.seconds;
        exportPlaceholder("timer", () -> seconds);
    }

    @Override
    public void onCreate(EventContext ctx) {
        config.create.handle(ctx);
    }

    @Override
    public void onRemove(EventContext ctx) {
        config.remove.handle(ctx);
    }

    private boolean occupied() {
        for (var player : drop.nearbyPlayers()) {
            if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) continue;
            if (config.ignoreMetadata.stream().anyMatch(player::hasMetadata)) continue;
            var at = player.getLocation();
            if (at.getWorld() == drop.world() && at.distanceSquared(drop.location()) <= config.radius * config.radius) return true;
        }
        return false;
    }

    @Override
    public void onSyncTick(EventContext ctx) {
        if (isRemoved() || drop.isRemoved()) return;
        if (phase == Phase.COUNTDOWN) {
            if (++ticks % 20 != 0) return;
            if (--seconds > 0) {
                config.tick.handle(ctx);
                return;
            }
            phase = Phase.READY;
            if (!occupied()) {
                config.empty.handle(ctx);
                return;
            }
        } else if (!occupied()) {
            if (++idleTicks >= config.idleTimeout * 20) finish(ctx, config.timeout);
            return;
        } else if (phase == Phase.WAITING) {
            phase = Phase.COUNTDOWN;
            idleTicks = 0;
            config.arrive.handle(ctx);
            return;
        }
        finish(ctx, config.ready);
    }

    private void finish(EventContext ctx, EventHandler output) {
        try {
            output.handle(ctx);
        } finally {
            if (!isRemoved()) markRemoved(ctx);
        }
    }

    public record Config(int radius, int seconds, int idleTimeout, List<String> ignoreMetadata, EventHandler create, EventHandler arrive,
        EventHandler tick, EventHandler empty, EventHandler ready, EventHandler timeout,
        EventHandler remove) implements ComponentFactory {
        public static final NodeSchema WEB_SCHEMA = NodeSchema.of("Сбор игроков", "Первый игрок запускает отсчёт. Открытие только при наличии игроков.")
                .integer("radius", "Радиус в пределах nearby_radius", 12, 1, false)
                .integer("seconds", "Время сбора, секунд", 120, 1, false)
                .integer("idle_timeout", "Лимит ожидания игрока, секунд", 900, 1, false)
                .strings("ignore_metadata", "Исключить игроков с этими ключами метаданных")
                .placeholder("timer", "Сбор", "Оставшиеся секунды сбора.")
                .events("on_create", "on_arrive", "on_tick", "on_empty", "on_ready", "on_timeout", "on_remove")
                .inputs("create", "remove");

        public static final YamlDecoder<Config> DECODER = RecordYamlDecoder.mapOf(Config::new,
                YamlDecoder.INT.fieldOf("radius", 12),
                YamlDecoder.INT.fieldOf("seconds", 120),
                YamlDecoder.INT.fieldOf("idle_timeout", 900),
                YamlDecoder.STRINGS.fieldOf("ignore_metadata", List.of()),
                HANDLER.fieldOf("on_create", EMPTY_HANDLER),
                HANDLER.fieldOf("on_arrive", EMPTY_HANDLER),
                HANDLER.fieldOf("on_tick", EMPTY_HANDLER),
                HANDLER.fieldOf("on_empty", EMPTY_HANDLER),
                HANDLER.fieldOf("on_ready", EMPTY_HANDLER),
                HANDLER.fieldOf("on_timeout", EMPTY_HANDLER),
                HANDLER.fieldOf("on_remove", EMPTY_HANDLER));

        public Config {
            if (radius < 1 || radius > 46340 || seconds < 1 || seconds > Integer.MAX_VALUE / 20
                    || idleTimeout < 1 || idleTimeout > Integer.MAX_VALUE / 20)
                throw new IllegalArgumentException("Invalid gathering radius or time");
        }

        @Override
        public AirdropComponent create(Airdrop airdrop, String name) {
            return new GatherComponent(this, airdrop, name);
        }

        @Override
        public YamlDecoder<Config> codec() {
            return DECODER;
        }
    }
}
