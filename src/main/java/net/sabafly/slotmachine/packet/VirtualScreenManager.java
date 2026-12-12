package net.sabafly.slotmachine.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerInput;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class VirtualScreenManager extends PacketListenerAbstract {
    public static final double MAX_VIEW_DIST_SQUARED = 48.0 * 48.0;

    @FunctionalInterface
    public interface ScreenClickHandler {
        void onClick(Player player, VirtualScreen screen, int px, int py, boolean isAttack);
    }

    @FunctionalInterface
    public interface SeatInputHandler {
        void onSeatInput(Player player, UUID machineId, boolean forward, boolean backward, boolean left, boolean right, boolean jump, boolean shift);
    }

    private record ClickKey(UUID playerId, boolean isAttack) {}

    private final Plugin plugin;
    private final ScreenClickHandler clickHandler;
    private final VirtualSeatManager seatManager = new VirtualSeatManager();
    private volatile @Nullable SeatInputHandler seatInputHandler;

    private final Map<UUID, VirtualScreen> byMachineId = new ConcurrentHashMap<>();
    private final Map<Integer, VirtualScreen> byEntityId = new ConcurrentHashMap<>();
    private final Map<ClickKey, Long> lastClickTimeMs = new ConcurrentHashMap<>();

    public VirtualScreenManager(Plugin plugin, ScreenClickHandler clickHandler) {
        super(PacketListenerPriority.NORMAL);
        this.plugin = plugin;
        this.clickHandler = clickHandler;
    }

    public void setSeatInputHandler(@Nullable SeatInputHandler seatInputHandler) {
        this.seatInputHandler = seatInputHandler;
    }

    public VirtualSeatManager getSeatManager() {
        return seatManager;
    }

    public void register() {
        PacketEvents.getAPI().getEventManager().registerListener(this);
    }

    public void unregister() {
        PacketEvents.getAPI().getEventManager().unregisterListener(this);
        seatManager.clearAll();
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
        seatManager.unseatMachine(machineId);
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
        VirtualSeatManager.SeatSession removedSeat = seatManager.unseatPlayer(playerUuid, false);
        if (removedSeat != null && seatInputHandler != null) {
            Player p = Bukkit.getPlayer(playerUuid);
            if (p != null) {
                seatInputHandler.onSeatInput(p, removedSeat.machineId(), false, false, false, false, false, true);
            }
        }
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
                    VirtualSeatManager.SeatSession removedSeat = seatManager.unseatPlayerAtMachine(
                            player.getUniqueId(), screen.getMachineId(), false
                    );
                    if (removedSeat != null && seatInputHandler != null) {
                        seatInputHandler.onSeatInput(player, removedSeat.machineId(), false, false, false, false, false, true);
                    }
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
        if (event.getPacketType() == PacketType.Play.Client.PLAYER_INPUT) {
            handlePlayerInputPacket(event);
            return;
        }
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

        player.getScheduler().run(plugin, task -> {
            if (screen.isDestroyed()) return;
            Location eye = player.getEyeLocation();
            if (eye.getWorld() == null || !eye.getWorld().getName().equals(screen.getWorldName())) {
                return;
            }
            Vector dir = eye.getDirection();
            int[] pixel;
            VirtualSeatManager.SeatSession seatSession = seatManager.getSessionForPlayer(player.getUniqueId());
            if (seatSession != null) {
                VirtualScreen seatScreen = byMachineId.get(seatSession.machineId());
                if (seatScreen != null && !seatScreen.isDestroyed()) {
                    Vector3d seatEye = VirtualSeatManager.computeSeatEyePosition(seatScreen);
                    pixel = screen.raycastPixel(
                            seatEye.x, seatEye.y, seatEye.z,
                            dir.getX(), dir.getY(), dir.getZ()
                    );
                } else {
                    pixel = screen.raycastPixel(eye, dir);
                }
            } else {
                pixel = screen.raycastPixel(eye, dir);
            }
            if (pixel != null) {
                clickHandler.onClick(player, screen, pixel[0], pixel[1], isAttack);
            }
        }, null);
    }

    private void handlePlayerInputPacket(PacketReceiveEvent event) {
        Object playerObj = event.getPlayer();
        if (!(playerObj instanceof Player player)) {
            return;
        }
        VirtualSeatManager.SeatSession session = seatManager.getSessionForPlayer(player.getUniqueId());
        if (session == null) {
            return;
        }
        WrapperPlayClientPlayerInput input = new WrapperPlayClientPlayerInput(event);
        boolean forward = input.isForward();
        boolean backward = input.isBackward();
        boolean left = input.isLeft();
        boolean right = input.isRight();
        boolean jump = input.isJump();
        boolean shift = input.isShift();

        SeatInputHandler handler = this.seatInputHandler;
        player.getScheduler().run(plugin, task -> {
            if (shift) {
                if (!seatManager.unseatIfMatches(session, true)) {
                    return;
                }
                if (handler != null) {
                    handler.onSeatInput(player, session.machineId(), false, false, false, false, false, true);
                }
                return;
            }
            if (!session.equals(seatManager.getSessionForPlayer(player.getUniqueId()))) {
                return;
            }
            if (handler != null) {
                handler.onSeatInput(player, session.machineId(), forward, backward, left, right, jump, false);
            }
        }, null);
    }
}
