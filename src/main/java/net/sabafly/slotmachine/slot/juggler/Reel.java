package net.sabafly.slotmachine.slot.juggler;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class Reel {
    private final List<WheelPattern> wheelPatterns;
    private final ReelPosition pos;
    private boolean running = false;
    private int count;

    public Reel(List<WheelPattern> wheelPatterns, ReelPosition pos) {
        this(wheelPatterns, pos, ThreadLocalRandom.current().nextInt(wheelPatterns.size()));
    }

    public Reel(List<WheelPattern> wheelPatterns, ReelPosition pos, int initialCount) {
        this.wheelPatterns = wheelPatterns;
        this.pos = pos;
        this.count = Math.floorMod(initialCount, wheelPatterns.size());
    }

    public WheelPattern[] getWindowPatterns() {
        WheelPattern[] arr = new WheelPattern[7];
        for (int i = 0; i < 7; i++) {
            arr[i] = getPattern(i);
        }
        return arr;
    }

    public WheelPattern getPattern(int offset) {
        return wheelPatterns.get(Math.floorMod(count + offset, getLength()));
    }

    public int getLength() {
        return wheelPatterns.size();
    }

    public ReelPosition getPos() {
        return pos;
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isStopped() {
        return !running;
    }

    public void step() {
        if (running) {
            count = (count + 1) % getLength();
        }
    }

    public void stop(int shift) {
        running = false;
        count = Math.floorMod(count + shift, getLength());
    }

    public void start() {
        running = true;
    }

    public int getCount() {
        return count;
    }
}
