package net.sabafly.slotmachine.domain.slot;

public enum SlotStatus {
    IDLE(false),
    WAITING(false),
    PLAYING(true),
    MAINTENANCE(false);

    private final boolean playing;

    SlotStatus(boolean playing) {
        this.playing = playing;
    }

    public boolean isPlaying() {
        return playing;
    }
}
