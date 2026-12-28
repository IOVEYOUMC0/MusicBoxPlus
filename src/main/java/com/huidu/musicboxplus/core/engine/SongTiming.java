package com.huidu.musicboxplus.core.engine;

import com.huidu.musicboxplus.core.nbs.RawNbsSong;
import com.huidu.musicboxplus.core.sound.SongInstruments;

import java.util.Arrays;
import java.util.TreeMap;

/** Immutable tempo segments shared by playback, progress displays and the editor. */
public final class SongTiming {
    private final int length;
    private final int[] starts;
    private final float[] rates;
    private final double[] seconds;

    public static SongTiming constant(int length, float tempo) {
        return new SongTiming(length, new int[]{0}, new float[]{tempo});
    }

    public static SongTiming forCatalog(RawNbsSong metadata) {
        if (metadata.notes().isEmpty()) {
            return constant(metadata.lengthTicks(), metadata.ticksPerSecond());
        }
        return of(metadata, SongInstruments.of(metadata), metadata.lengthTicks());
    }

    public static SongTiming of(RawNbsSong raw, SongInstruments instruments, int length) {
        TreeMap<Integer, Float> changes = new TreeMap<>();
        changes.put(0, raw.ticksPerSecond());
        for (var note : raw.notes()) {
            if (note.tick() >= 0 && note.tick() <= length && instruments.isTempoChanger(note.instrument())
                    && note.finePitch() > 0) {
                changes.put(note.tick(), note.finePitch() / 15.0f);
            }
        }
        int[] starts = new int[changes.size()];
        float[] rates = new float[changes.size()];
        int i = 0;
        for (var change : changes.entrySet()) {
            starts[i] = change.getKey();
            rates[i++] = change.getValue();
        }
        return new SongTiming(length, starts, rates);
    }

    private SongTiming(int length, int[] starts, float[] rates) {
        this.length = length;
        this.starts = starts;
        this.rates = rates;
        seconds = new double[starts.length];
        for (int i = 1; i < starts.length; i++) {
            seconds[i] = seconds[i - 1] + (starts[i] - starts[i - 1]) / rate(i - 1);
        }
    }

    private double rate(int segment) {
        return Math.max(0.01, rates[segment]);
    }

    private int segment(int tick) {
        int index = Arrays.binarySearch(starts, Math.max(0, tick));
        return index < 0 ? -index - 2 : index;
    }

    public float tempoAt(int tick) {
        return rates[segment(tick)];
    }

    int nextChange(int tick) {
        int next = segment(tick) + 1;
        return next < starts.length ? starts[next] : length + 1;
    }

    public double secondsAt(int tick) {
        int i = segment(tick);
        return seconds[i] + (Math.max(0, tick) - starts[i]) / rate(i);
    }

    public double duration() {
        return secondsAt(length);
    }

    public double progressAt(int tick) {
        return length <= 0 ? 0.0 : Math.min(1.0, secondsAt(tick) / duration());
    }

    public int tickAtProgress(double fraction) {
        double time = Math.clamp(fraction, 0.0, 1.0) * duration();
        int index = Arrays.binarySearch(seconds, time);
        int i = index < 0 ? -index - 2 : index;
        return Math.min(length, starts[i] + (int) Math.round((time - seconds[i]) * rate(i)));
    }

    long approximateBytes() {
        return (long) starts.length * (Integer.BYTES + Float.BYTES + Double.BYTES);
    }
}
