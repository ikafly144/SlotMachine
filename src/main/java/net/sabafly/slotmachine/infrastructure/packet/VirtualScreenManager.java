package net.sabafly.slotmachine.infrastructure.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class VirtualScreenManager extends PacketListenerAbstract {
    public static final double MAX_VIEW_DIST_SQUARED = 48.0 * 48.0;

    @FunctionalInterface
    public interface ScreenClickHandler {
        void onClick(Player player, VirtualScreen screen, int px, int py, boolean isAttack);
    }

    private record ClickKey(UUID playerId, boolean isAttack) {}

    private final Plugin plugin;
    private final ScreenClickHandler clickHandler;
    private final Map<UUID, VirtualScreen> byMachineId = new ConcurrentHashMap<>();
    private final Map<Integer, VirtualScreen> byEntityId = new ConcurrentHashMap<>();
    private final Map<ClickKey, Long> lastClickTimeMs = new ConcurrentHashMap<>();

    public VirtualScreenManager(Plugin plugin, ScreenClickHandler clickHandler) {
        super(PacketListenerPriority.NORMAL);
        this.plugin = plugin;
        this.clickHandler = clickHandler;
    }

    public void register() {
        PacketEvents.getAPI().getEventManager().registerListener(this);
    }

    public void unregister() {
        PacketEvents.getAPI().getEventManager().unregisterListener(this);
        for (VirtualScreen screen : byMachineId.values()) {
            screen.destroyForAll();
        }
        byMachineId.clear();
        byEntityId.clear();
        lastClickTimeMs.clear();
    }

    public void addScreen(VirtualScreen screen) {
        byMachineId.put(screen.getMachineId(), screen);
        byEntityId.put(screen.getEntityId(), screen);
    }

    public void removeScreen(UUID machineId) {
        VirtualScreen removed = byMachineId.remove(machineId);
        if (removed != null) {
            byEntityId.remove(removed.getEntityId());
            removed.destroyForAll();
        }
    }

    public VirtualScreen getScreen(UUID machineId) {
        return byMachineId.get(machineId);
    }

    public void handlePlayerQuit(UUID playerUuid) {
        lastClickTimeMs.remove(new ClickKey(playerUuid, true));
        lastClickTimeMs.remove(new ClickKey(playerUuid, false));
        for (VirtualScreen screen : byMachineId.values()) {
            screen.removeViewerSilently(playerUuid);
        }
    }

    public void updateViewersForScreen(VirtualScreen screen) {
        if (screen.isDestroyed()) return;
        Location screenLoc = screen.getBukkitLocation();
        if (screenLoc == null || screenLoc.getWorld() == null) return;

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (screen.isDestroyed()) return;
            player.getScheduler().run(plugin, task -> {
                if (screen.isDestroyed() || !player.isOnline()) return;
                if (!player.getWorld().equals(screenLoc.getWorld())) {
                    screen.destroyFor(player);
                    return;
                }
                double distSq = player.getLocation().distanceSquared(screenLoc);
                if (distSq <= MAX_VIEW_DIST_SQUARED) {
                    screen.spawnFor(player);
                } else {
                    screen.destroyFor(player);
                }
            }, () -> screen.removeViewerSilently(player.getUniqueId()));
        }

        for (UUID viewerId : screen.getViewers()) {
            Player p = Bukkit.getPlayer(viewerId);
            if (p == null || !p.isOnline()) {
                screen.removeViewerSilently(viewerId);
            }
        }
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.INTERACT_ENTITY) {
            return;
        }
        WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);
        VirtualScreen screen = byEntityId.get(packet.getEntityId());
        if (screen == null || screen.isDestroyed()) {
            return;
        }

        event.setCancelled(true);

        var action = packet.getAction();
        boolean isAttack = action == WrapperPlayClientInteractEntity.InteractAction.ATTACK;
        if (!isAttack && packet.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        Object playerObj = event.getPlayer();
        if (!(playerObj instanceof Player player)) {
            return;
        }

        long now = System.currentTimeMillis();
        ClickKey clickKey = new ClickKey(player.getUniqueId(), isAttack);
        Long prev = lastClickTimeMs.get(clickKey);
        if (prev != null && (now - prev) < 150L) {
            return;
        }
        lastClickTimeMs.put(clickKey, now);

        // Execute raycast and click handling on the player's Folia entity scheduler
        player.getScheduler().run(plugin, task -> {
            if (screen.isDestroyed()) return;
            Location eye = player.getEyeLocation();
            if (eye.getWorld() == null || !eye.getWorld().getName().equals(screen.getWorldName())) {
                return;
            }
            int[] pixel = screen.raycastPixel(eye, eye.getDirection());
            if (pixel != null) {
                clickHandler.onClick(player, screen, pixel[0], pixel[1], isAttack);
            }
        }, null);
    }
}
