package com.huidu.musicboxplus.module.edit.io;

import com.huidu.musicboxplus.MusicBox;
import com.huidu.musicboxplus.common.utils.DebugLogger;
import com.huidu.musicboxplus.common.utils.StringUtils;
import com.huidu.musicboxplus.core.nbs.NbsReader;
import com.huidu.musicboxplus.core.engine.SongTiming;
import com.huidu.musicboxplus.core.sound.SongInstruments;
import com.huidu.musicboxplus.core.nbs.RawNbsNote;
import com.huidu.musicboxplus.core.nbs.RawNbsSong;
import com.huidu.musicboxplus.module.edit.MusicNote;
import com.huidu.musicboxplus.module.edit.NotePitchMapper;
import com.huidu.musicboxplus.module.edit.PlayerMusic;
import com.huidu.musicboxplus.module.edit.PlayerMusicManager;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

public class NBSImporter {

    private static final NBSImporter INSTANCE = new NBSImporter();
    private static final int[] SUBDIVISION_CANDIDATES = new int[]{16, 12, 8, 6, 4, 3, 2, 1};
    public static final int MAX_DESCRIPTION_CHARS = 1000;

    public static NBSImporter getInstance() {
        return INSTANCE;
    }

    private NBSImporter() {
    }

    public PlayerMusic importFromFile(File file, Player player) throws IOException {
        return importFromFile(file, player.getName(), player.getUniqueId());
    }

    public PlayerMusic importFromFile(File file, String author, UUID authorUUID) throws IOException {
        return importSong(NbsReader.read(file.toPath()), author, authorUUID, file.getName()).music();
    }

    public PlayerMusic importFromStream(InputStream stream, String fileName, Player player) throws IOException {
        return importFromStream(stream, fileName, player.getName(), player.getUniqueId());
    }

    public PlayerMusic importFromStream(InputStream stream, String fileName, String author, UUID authorUUID) throws IOException {
        return importSong(NbsReader.read(stream), author, authorUUID, fileName).music();
    }

    public PlayerMusic importFromBytes(byte[] data, String fileName, String author, UUID authorUUID) throws IOException {
        return importSong(NbsReader.read(data), author, authorUUID, fileName).music();
    }

    MusicFileImporter.ImportResult importSong(RawNbsSong song, String author, UUID authorUUID, String fileName) throws IOException {
        // The imported file's name, minus its extension, is the fallback for a header title that
        // cannot be carrying the name -- an empty one, one that is all '?', or one that sits inside
        // the single-byte space while the file name does not (see StringUtils.songNameFromHeader).
        String name = StringUtils.songNameFromHeader(song.title(),
                fileName == null ? "" : fileName.replaceAll("\\.[^.]+$", ""));
        if (name.isEmpty()) {
            name = "imported";
        }

        PlayerMusic music = new PlayerMusic(name, author, authorUUID);

        float speed = song.ticksPerSecond();
        TempoMapping tempoMapping = chooseTempoMapping(speed);
        music.setBpm(tempoMapping.bpm());
        music.setBeatSubdivision(tempoMapping.beatSubdivision());

        String description = sanitizeDescription(song.description());
        if (!description.isEmpty()) {
            music.setDescription(description);
        }

        List<String> warnings = importNotes(song, toTicksPerSecond(tempoMapping),
                (pitch, tick, instrument) -> addEditorNote(music, pitch, tick, instrument));

        if (music.getNoteCount() > MusicFileImporter.MAX_IMPORT_NOTES) {
            throw new IOException("Imported file has too many notes ("
                    + music.getNoteCount() + " > " + MusicFileImporter.MAX_IMPORT_NOTES + ")");
        }
        if (!PlayerMusicManager.getInstance().saveMusicSync(music)) {
            // saveMusicSync caches before writing; without this the failed import stays in the
            // player's library as a phantom entry with no database row behind it.
            PlayerMusicManager.getInstance().discardUnsavedMusic(music);
            throw new IllegalStateException("Failed to save imported music");
        }
        DebugLogger.debug("NBS import completed: " + name + ", notes: " + music.getNoteCount()
                + ", BPM: " + tempoMapping.bpm()
                + ", subdivision: " + tempoMapping.beatSubdivision()
                + ", source speed: " + speed);

        return new MusicFileImporter.ImportResult(music, MusicFileImporter.ImportFormat.NBS, warnings);
    }

    @FunctionalInterface
    interface NoteSink {
        /** Returns false when the editor already contains this note and instrument. */
        boolean add(int pitch, int tick, int instrument);
    }

    // The editor uses one BPM. Preserve elapsed time by mapping each note to the nearest
    // editor tick, and report any lossy conversions once per file.
    static List<String> importNotes(RawNbsSong song, double editorRate, NoteSink sink) throws IOException {
        var warnings = new LinkedHashSet<String>();
        var instruments = SongInstruments.of(song);
        var timing = SongTiming.of(song, instruments, NbsReader.MAX_TICKS);
        for (RawNbsNote note : song.notes()) {
            if (instruments.isTempoChanger(note.instrument())) {
                warnings.add("tempo_remapped");
                continue;
            }
            var layer = note.layer() >= 0 && note.layer() < song.layers().size()
                    ? song.layers().get(note.layer()) : null;
            if (note.velocity() == 0 || (layer != null && layer.volume() == 0)
                    || instruments.isSilent(note.instrument())) {
                continue;
            }
            if (note.velocity() != 100 || note.panning() != 100 ||
                    (layer != null && (layer.volume() != 100 || layer.panning() != 100))) {
                warnings.add("dynamics_flattened");
            }
            boolean custom = instruments.isCustom(note.instrument());
            if (custom) warnings.add("custom_to_harp");
            double position = timing.secondsAt(note.tick()) * editorRate;
            if (position > NbsReader.MAX_TICKS) {
                throw new IOException("Imported song exceeds the editor tick limit");
            }
            int tick = (int) Math.round(position);
            if (Math.abs(tick - position) > 0.001 || note.finePitch() % 100 != 0) {
                warnings.add("notes_quantized");
            }
            int pitch = NotePitchMapper.nbsKeyToEditorPitch(note.key(), (short) note.finePitch());
            int originalPitch = Math.round(note.key() + note.finePitch() / 100f) - NotePitchMapper.MINECRAFT_MIN_NBS_KEY;
            if (originalPitch != pitch) warnings.add(originalPitch < pitch ? "pitch_clamped_low" : "pitch_clamped_high");
            if (!sink.add(pitch, tick, custom ? 0 : note.instrument())) {
                warnings.add("notes_quantized");
            }
        }
        return List.copyOf(warnings);
    }

    private static boolean addEditorNote(PlayerMusic music, int pitch, int tick, int instrumentId) {
        var instrument = convertNBSInstrument(instrumentId);
        MusicNote existing = music.getNote(pitch, tick);
        if (existing == null) {
            MusicNote created = new MusicNote(pitch, tick);
            created.addInstrument(instrument);
            music.addNote(created);
        } else if (!existing.getInstruments().contains(instrument)) {
            existing.addInstrument(instrument);
        } else {
            return false;
        }
        return true;
    }

    private TempoMapping chooseTempoMapping(float speed) {
        double targetTicksPerSecond = Math.max(0.1d, speed);
        int minBpm = getMinBpm();
        int maxBpm = getMaxBpm();

        TempoMapping best = new TempoMapping(Math.max(minBpm, Math.min(maxBpm, Math.round((float) (targetTicksPerSecond * 60.0d / 4.0d)))), 4);
        double bestError = Math.abs(toTicksPerSecond(best) - targetTicksPerSecond);

        for (int subdivision : SUBDIVISION_CANDIDATES) {
            int bpm = Math.max(minBpm, Math.min(maxBpm, (int) Math.round(targetTicksPerSecond * 60.0d / subdivision)));
            TempoMapping candidate = new TempoMapping(bpm, subdivision);
            double error = Math.abs(toTicksPerSecond(candidate) - targetTicksPerSecond);
            if (error < bestError || (Math.abs(error - bestError) < 0.000001d && subdivision == 4)) {
                best = candidate;
                bestError = error;
            }
        }

        return best;
    }

    private double toTicksPerSecond(TempoMapping mapping) {
        return mapping.bpm() * mapping.beatSubdivision() / 60.0d;
    }

    private int getMinBpm() {
        try {
            MusicBox musicBox = MusicBox.getInstance();
            return musicBox != null && musicBox.getConfigObject() != null && musicBox.getConfigObject().getEditor() != null
                    ? musicBox.getConfigObject().getEditor().getMinBpm()
                    : 20;
        } catch (RuntimeException ignored) {
            return 20;
        }
    }

    private int getMaxBpm() {
        try {
            MusicBox musicBox = MusicBox.getInstance();
            return musicBox != null && musicBox.getConfigObject() != null && musicBox.getConfigObject().getEditor() != null
                    ? musicBox.getConfigObject().getEditor().getMaxBpm()
                    : 300;
        } catch (RuntimeException ignored) {
            return 300;
        }
    }

    private static MusicNote.NoteInstrument convertNBSInstrument(int nbsInstrument) {
        switch (nbsInstrument) {
            case 1:
                return MusicNote.NoteInstrument.BASS;
            case 2:
                return MusicNote.NoteInstrument.BASS_DRUM;
            case 3:
                return MusicNote.NoteInstrument.SNARE_DRUM;
            case 4:
                return MusicNote.NoteInstrument.CLICKS;
            case 5:
                return MusicNote.NoteInstrument.GUITAR;
            case 6:
                return MusicNote.NoteInstrument.FLUTE;
            case 7:
                return MusicNote.NoteInstrument.BELL;
            case 8:
                return MusicNote.NoteInstrument.CHIME;
            case 9:
                return MusicNote.NoteInstrument.XYLOPHONE;
            case 10:
                return MusicNote.NoteInstrument.IRON_XYLOPHONE;
            case 11:
                return MusicNote.NoteInstrument.COW_BELL;
            case 12:
                return MusicNote.NoteInstrument.DIDGERIDOO;
            case 13:
                return MusicNote.NoteInstrument.BIT;
            case 14:
                return MusicNote.NoteInstrument.BANJO;
            case 15:
                return MusicNote.NoteInstrument.PLING;
            case 16:
                return MusicNote.NoteInstrument.normalizeForCurrentConfig(MusicNote.NoteInstrument.TRUMPET);
            case 17:
                return MusicNote.NoteInstrument.normalizeForCurrentConfig(MusicNote.NoteInstrument.TRUMPET_EXPOSED);
            case 18:
                return MusicNote.NoteInstrument.normalizeForCurrentConfig(MusicNote.NoteInstrument.TRUMPET_WEATHERED);
            case 19:
                return MusicNote.NoteInstrument.normalizeForCurrentConfig(MusicNote.NoteInstrument.TRUMPET_OXIDIZED);
            default:
                return MusicNote.NoteInstrument.HARP;
        }
    }

    // Descriptions read out of an .nbs file reach other players' screens: publishing a song
    // renders its description as disc lore for everyone browsing the shop. Sanitising here rather
    // than in the web handler covers the in-game /edit import path too, which shares this importer
    // and previously had no sanitiser at all.
    //
    // Strips the MiniMessage/legacy-colour injection vectors (< > & U+00A7) plus control chars,
    // and bounds the length so a multi-megabyte string cannot be used as a component-cache key.
    // Newlines/tabs survive for multi-line lore.
    public static String sanitizeDescription(String description) {
        if (description == null) {
            return "";
        }
        String trimmed = description.length() > MAX_DESCRIPTION_CHARS
                ? description.substring(0, MAX_DESCRIPTION_CHARS)
                : description;
        return trimmed.replaceAll("[<>&\\u00a7\\x00-\\x08\\x0b\\x0c\\x0e-\\x1f\\x7f-\\x9f]", "");
    }

    private record TempoMapping(int bpm, int beatSubdivision) {
    }
}
