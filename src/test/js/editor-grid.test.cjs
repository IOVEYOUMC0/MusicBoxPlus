// node --test src/test/js/editor-grid.test.cjs
// Exercise the shipped script with a small DOM boundary and a deterministic animation clock.
const assert = require('node:assert/strict');
const { test } = require('node:test');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const code = fs.readFileSync(path.join(__dirname, '../../main/resources/web/js/app.js'), 'utf8');
const note = (tick, pitch = 12, ...instruments) =>
    ({ pitch, tick, instruments: instruments.length ? instruments : ['HARP'] });
const plain = value => JSON.parse(JSON.stringify(value));

function openEditor(notes = [], options = {}) {
    const fields = {};
    const frames = [];
    const timers = new Map();
    let timer = 0;
    const document = {
        addEventListener() {}, querySelector() { return null; },
        getElementById(id) { return fields[id]; }
    };
    const world = vm.createContext({
        URL, URLSearchParams, console, document, performance: { now: () => 0 },
        window: { location: { search: '?session=test', origin: 'http://localhost' } },
        requestAnimationFrame(fn) { frames.push(fn); },
        setTimeout(fn, delay) { timers.set(++timer, { fn, delay }); return timer; },
        clearTimeout(id) { timers.delete(id); },
        confirm() { return true; }
    });
    const editor = vm.runInContext(code + '\neditor', world);
    editor.renderEditor = editor.renderNoteGrid = editor.renderTimeRuler = () => {};
    editor.acceptServerMusic({
        id: 'example', revision: 'first', title: 'Example', tempo: 120, description: '',
        beatSubdivision: 4, timeSignature: '4/4', maxTicks: 10000, maxPitch: 24, ...options, notes
    });
    const flush = () => { while (frames.length) frames.shift()(); };
    flush();
    return { editor, fields, frames, flush, timers, world };
}

test('server limits survive short snapshots, undo, redo and legacy drafts', () => {
    const { editor } = openEditor([note(1)], { maxTicks: 50000 });
    assert.equal(editor.maxTicks, 129);
    editor.addOrUpdateNote(12, 40000);
    editor.undo();
    assert.equal(editor.maxTickLimit, 50000);
    assert.equal(editor.getMaxNoteTick(), 1);
    editor.redo();
    assert.equal(editor.getMaxNoteTick(), 40000);
    editor.applyMusicData({ ...editor.musicData, maxTicks: 128 }, { dirty: true });
    assert.equal(editor.maxTickLimit, 50000);
    assert(editor.getNote(12, 40000));
    editor.addOrUpdateNote(12, 49999);
    assert.equal(editor.maxTicks, 50000);
    assert.equal(editor.draftData().maxTicks, 50000);
});

test('the server can limit a short song to fewer ticks than a viewport', () => {
    const { editor } = openEditor([note(-1), note(0), note(1), note(2)], { maxTicks: 2 });
    assert.equal(editor.maxTicks, 2);
    assert.equal(editor.maxTickLimit, 2);
    assert.equal(editor.musicData.notes.length, 2);
    editor.addOrUpdateNote(10, 2);
    assert.equal(editor.musicData.notes.length, 2);
    assert.equal(editor.setVisibleTickStart(100), false);
    editor.seekToTick(200);
    assert.equal(editor.currentTick, 1);
});

test('imported tail, extended pitches and currently unavailable layers survive unrelated edits', () => {
    const tail = note(1048576, 119, { id: 'TRUMPET' }, 'HARP', 'TRUMPET');
    const { editor } = openEditor([note(5), tail], { maxTicks: 1048577, maxPitch: 119 });
    editor.instrumentMap.set('HARP', { id: 'HARP' });
    editor.selectSingleNote(12, 5);
    editor.deleteSelectedNotes();
    assert.equal(editor.getMaxNoteTick(), 1048576);
    editor.seekToTick(1048576);
    assert.equal(editor.visibleTickStart + editor.viewTicks, 1048577);
    editor.undo();
    editor.redo();
    assert.deepEqual(plain(editor.getNote(119, 1048576).instruments), ['TRUMPET', 'HARP']);
    editor.selectAllNotes();
    editor.deleteSelectedNotes();
    assert.equal(editor.currentTick, 0);
    assert.equal(editor.lastHighlightedTick, null);
    assert.equal(editor.lastSelectedNote, null);
    assert.equal(editor.getMaxNoteTick(), 0);
    assert.equal(editor.notesByTick.size, 0);
});

test('fast strokes fill skipped cells with one history step and erasing air leaves redo intact', () => {
    const { editor } = openEditor();
    editor.dragAction = 'draw';
    editor.applyDragAt(10, 5);
    editor.applyDragAt(10, 10);
    editor.applyDragAt(10, 5);
    editor.endDrag();
    assert.equal(editor.undoStack.length, 1);
    assert.equal(editor.musicData.notes.length, 6);
    assert.equal(editor.lastNoteTick, 10);
    editor.undo();
    editor.dragAction = 'erase';
    editor.applyDragAt(10, 10);
    editor.endDrag();
    assert.equal(editor.redoStack.length, 1);
    editor.redo();
    editor.dragAction = 'erase';
    editor.applyDragAt(10, 9);
    editor.applyDragAt(10, 10);
    editor.endDrag();
    assert.equal(editor.lastNoteTick, 8);
    assert.equal(editor.musicData.notes.length, 4);
    assert.equal(editor.notesByTick.has(10), false);
});

test('rectangle, multi-select and bulk layer edits keep distinct layers and never silence a note', () => {
    const { editor } = openEditor([note(3), note(4, 13, 'BASS'), note(8)]);
    editor.selectRange({ tick: 5, pitch: 15 }, { tick: 1, pitch: 11 }, false);
    assert.equal(editor.selectedNotes.length, 2);
    editor.toggleNoteSelection(12, 8);
    assert(editor.isSelectedNote(12, 8));
    editor.toggleNoteSelection(12, 8);
    assert(!editor.isSelectedNote(12, 8));
    editor.selectedInstrument = 'BASS';
    editor.changeSelectionInstrument('add');
    editor.changeSelectionInstrument('add');
    assert.equal(editor.undoStack.length, 1);
    assert.deepEqual(plain(editor.getNote(12, 3).instruments), ['HARP', 'BASS']);
    assert.deepEqual(plain(editor.getNote(13, 4).instruments), ['BASS']);
    editor.changeSelectionInstrument('remove');
    assert.deepEqual(plain(editor.getNote(12, 3).instruments), ['HARP']);
    assert.deepEqual(plain(editor.getNote(13, 4).instruments), ['BASS']);
    editor.changeSelectionInstrument('replace');
    assert.deepEqual(plain(editor.getNote(12, 3).instruments), ['BASS']);
    assert.deepEqual(plain(editor.getNote(12, 8).instruments), ['HARP']);
    editor.undo();
    assert.deepEqual(plain(editor.getNote(12, 3).instruments), ['HARP']);
    assert.equal(editor.selectedNotes.length, 2);
    editor.clearSelection();
    assert.equal(editor.lastSelectedNote, null);
});

test('pasting starts at an explicit tick, skips collisions as a group, and respects the end', () => {
    const { editor } = openEditor([note(0), note(3, 13), note(53, 13), note(51)], { maxTicks: 60 });
    editor.selectRange({ pitch: 10, tick: 0 }, { pitch: 15, tick: 3 }, false);
    editor.copyNotes();
    editor.seekToTick(50);
    editor.pasteNotes();
    assert(editor.getNote(12, 52));
    assert(editor.getNote(13, 55));
    assert.equal(editor.selectedNotes.length, 2);
    assert.equal(editor.getMaxNoteTick(), 55);
    assert.equal(editor.notesByTick.get(55)[0], editor.getNote(13, 55));
    editor.seekToTick(57);
    editor.pasteNotes();
    assert.equal(editor.undoStack.length, 1);
    assert.equal(editor.musicData.notes.length, 6);
    editor.undo();
    assert.equal(editor.getMaxNoteTick(), 53);
    assert.equal(editor.musicData.notes.length, 4);
});

test('moving a selection is atomic on collision and supports movement through its own cells', () => {
    const { editor } = openEditor([note(1), note(2), note(4)]);
    editor.selectRange({ pitch: 12, tick: 1 }, { pitch: 12, tick: 2 }, false);
    assert.equal(editor.moveSelectedNotes(0, 2), false);
    assert.equal(editor.moveSelectedNotes(13, 0), false);
    assert.equal(editor.undoStack.length, 0);
    assert.equal(editor.moveSelectedNotes(0, 1), true);
    assert.equal(editor.undoStack.length, 1);
    assert(editor.getNote(12, 3));
    assert.equal(editor.getNote(12, 1), undefined);
    assert.equal(editor.isSelectedNote(12, 1), false);
});

test('text fields, sliders, editable content and IME keep native shortcuts, including Delete', () => {
    const { editor } = openEditor([note(2)]);
    editor.selectAllNotes();
    const fail = () => assert.fail('shortcut was intercepted');
    for (const key of ['Delete', 'ArrowLeft', 'ArrowDown', 'z', 'Z', 'c', 'v', 'a', ' ', 'Home']) {
        for (const target of [{ closest: () => ({}) }, { isContentEditable: true }]) {
            editor.handleKeyDown({ key, ctrlKey: key.length === 1 && key !== ' ', target, preventDefault: fail });
        }
        editor.handleKeyDown({ key, isComposing: true, preventDefault: fail });
    }
    assert.equal(editor.musicData.notes.length, 1);
    assert.equal(editor.clipboard.length, 0);
    const order = [];
    editor.saveMusic = () => order.push('saved');
    editor.handleKeyDown({ key: 's', metaKey: true, preventDefault() {}, target: {
        closest: () => ({}), blur: () => order.push('committed')
    } });
    assert.deepEqual(order, ['committed', 'saved']);
});

test('metadata editing groups input events, redraws beat lines and respects server bounds', () => {
    const { editor, fields, frames } = openEditor();
    for (const id of ['bpm', 'title', 'description', 'subdivision', 'time-signature']) fields[id + '-input'] = {};
    editor.setupPropertyInputs();
    const title = fields['title-input'];
    for (const value of ['甲', '甲乙', '甲乙丙']) {
        title.value = value;
        title.oninput({ type: 'input' });
    }
    title.onblur();
    assert.equal(editor.draftData().title, '甲乙丙');
    assert.equal(editor.undoStack.length, 1);
    const change = (id, value) => {
        const field = fields[id + '-input'];
        field.value = value;
        field.onchange({ type: 'change' });
        return field.value;
    };
    assert.equal(change('title', '   '), '甲乙丙');
    assert.equal(change('bpm', '900'), '300');
    assert.equal(change('subdivision', '20'), '16');
    assert.equal(change('time-signature', '3/4'), '3/4');
    assert.equal(editor.getMeasureTicks(), 48);
    assert.equal(frames.length, 1);
    assert.equal(editor.notesVersion, editor.savedNotesVersion);
});

test('width, scroll, cursor and pointer agree, including a narrow viewport and 120 rows', () => {
    const { editor, fields, flush, frames } = openEditor([note(980, 119)], { maxPitch: 119, maxTicks: 1000 });
    const container = {
        clientHeight: 320, clientWidth: 364, scrollTop: 3200,
        get scrollHeight() { return 26 + 120 * editor.noteRowHeight; },
        getBoundingClientRect: () => ({ left: 0, right: 364, top: 100, bottom: 420 })
    };
    editor.getGridContainer = () => container;
    fields['piano-keys'] = { offsetWidth: 48 };
    fields['note-grid'] = { getBoundingClientRect: () => ({ left: 48, top: 126 - container.scrollTop, width: 316 }) };
    editor.measureViewport();
    editor.measureRows();
    assert.equal(editor.viewTicks, 9);
    assert(editor.firstRow <= 100 && editor.firstRow + editor.rowCount > 109);
    assert(editor.rowCount < 25);
    editor.setVisibleTickStart(120);
    editor.setVisibleTickStart(145);
    assert.equal(frames.length, 1);
    flush();
    const hit = editor.getCellFromPointerCoordinates({ clientX: 361, clientY: 135 });
    assert.equal(hit.tick, 153);
    assert.equal(hit.pitch, 19);
    editor.applyZoom(1.2, { clientX: 361, clientY: 135 });
    const zoomed = editor.getCellFromPointerCoordinates({ clientX: 361, clientY: 135 });
    assert.equal(zoomed.tick, 153);
    assert.equal(zoomed.pitch, 19);
    editor.highlightPlayingTick(999);
    assert.equal(editor.visibleTickStart + editor.viewTicks, 1000);
    container.clientWidth = 210;
    editor.resizeViewport();
    assert.equal(editor.visibleTickStart + editor.viewTicks, 1000);
});

test('playback starts at the seek point, pauses without repeating a note and ends at the final tick', async () => {
    const { editor, timers } = openEditor([note(5), note(6)]);
    const played = [];
    editor.ensureAudio = async () => true;
    editor.playNote = n => played.push(n.tick);
    editor.seekToTick(5);
    await editor.playMusic();
    assert.deepEqual(played, [5]);
    assert.equal(timers.get(editor.playTimer).delay, 125);
    editor.pauseMusic();
    assert.equal(editor.currentTick, 5);
    assert.equal(editor.playTimer, null);
    assert.equal(timers.size, 0);
    await editor.playMusic();
    editor.playbackSpeed = 0.25;
    editor.restartPlaybackAtCurrentTick();
    assert.equal(timers.get(editor.playTimer).delay, 500);
    assert.equal(timers.size, 1);
    assert.deepEqual(played, [5]);
    const step = () => {
        const handle = editor.playTimer;
        const { fn } = timers.get(handle);
        timers.delete(handle);
        fn();
    };
    step();
    assert.deepEqual(played, [5, 6]);
    step();
    assert.equal(editor.isPlaying, false);
    assert.equal(editor.currentTick, 0);
    editor.seekToTick(6);
    await editor.playMusic();
    assert.deepEqual(played, [5, 6, 6]);
    editor.stopMusic();
    assert.equal(timers.size, 0);
});

test('stopping before the audio context resumes cannot start a delayed player', async () => {
    const { editor, timers } = openEditor([note(0)]);
    let ready;
    editor.ensureAudio = () => new Promise(resolve => { ready = resolve; });
    const pending = editor.playMusic();
    editor.stopMusic();
    ready(true);
    await pending;
    assert.equal(editor.isPlaying, false);
    assert.equal(editor.playTimer, null);
    assert.equal(timers.size, 0);
});

test('the first piano-key preview unlocks Web Audio, layered notes mix and zero volume stays silent', async () => {
    const { editor, world } = openEditor();
    const played = [];
    world.window.AudioContext = class {
        state = 'suspended';
        currentTime = 0;
        async resume() { this.state = 'running'; }
        createGain() {
            return { gain: { setValueAtTime() {}, exponentialRampToValueAtTime() {} }, connect() {}, disconnect() {} };
        }
        createOscillator() {
            return { frequency: {}, connect() {}, disconnect() {},
                start() { played.push(this.type); }, stop() {} };
        }
    };
    await editor.previewPitch(10);
    assert.equal(editor.audioContext.state, 'running');
    editor.playNote(note(1, 10, 'BASS', 'HARP'));
    assert.deepEqual(played, ['sine', 'square', 'sine']);
    editor.volume = 0;
    await editor.previewPitch(10);
    assert.equal(played.length, 3);
    editor.stopMusic();
    assert.equal(editor.voices.size, 0);
});

test('successful requests refresh the idle deadline without a heartbeat or rounding down a minute', async () => {
    const { editor, world } = openEditor();
    let calls = 0;
    const now = Math.floor(Date.now() / 1000);
    world.fetch = async () => {
        calls++;
        return Response.json({ expiresAt: now + 1, idleTimeoutSeconds: 600 });
    };
    await editor.validateSession();
    assert(editor.sessionExpireTime >= now + 600);
    editor.sessionExpireTime = now + 20;
    let expired = false;
    editor.showSessionExpiredDialog = () => { expired = true; };
    editor.checkSessionExpiry();
    assert.equal(expired, false);
    assert.equal(calls, 1);
    await editor.apiFetch('/api/music');
    assert(editor.sessionExpireTime >= now + 600);
    assert.equal(calls, 2);
    editor.sessionExpireTime = now - 1;
    editor.saveInFlight = true;
    editor.checkSessionExpiry();
    assert.equal(expired, false);
    editor.saveInFlight = false;
    editor.checkSessionExpiry();
    assert.equal(expired, true);
});

test('large browser drafts round-trip every layer while JSON downloads stay unpacked', () => {
    const notes = Array.from({ length: 2500 }, (_, i) => note(i, i % 25, 'IRON_XYLOPHONE', 'BASS'));
    const { editor, world } = openEditor(notes);
    const storage = new Map();
    world.localStorage = { setItem: (k, v) => storage.set(k, v) };
    assert(editor.saveToLocalStorage(true));
    const text = storage.get(editor.getDraftKey());
    const stored = JSON.parse(text);
    assert.equal(stored.draftFormat, 2);
    assert.equal(stored.layers.length, 1);
    assert(text.length < JSON.stringify(editor.draftData()).length / 2);
    const unpacked = editor.readDraft(text);
    assert.deepEqual(plain(unpacked.notes), notes);
    assert.equal(unpacked.revision, 'first');
    assert(!('layers' in editor.draftData()));
    assert(Array.isArray(editor.draftData().notes));
    stored.rows[0][2] = 10;
    assert.equal(editor.readDraft(JSON.stringify(stored)), null);
});

test('storage quota triggers one compact retry or a visible download warning', () => {
    const { editor, world, fields } = openEditor([note(1)]);
    fields['draft-warning'] = { hidden: true };
    let attempts = 0;
    let raw;
    world.localStorage = { setItem(key, value) {
        attempts++;
        if (attempts < 4) throw Object.assign(new Error('full'), { name: 'QuotaExceededError' });
        raw = value;
    } };
    assert.equal(editor.saveToLocalStorage(true), false);
    assert.equal(attempts, 2);
    assert.equal(fields['draft-warning'].hidden, false);
    assert.equal(editor.saveToLocalStorage(true), true);
    assert.equal(attempts, 4);
    assert.equal(fields['draft-warning'].hidden, true);
    assert.deepEqual(plain(editor.readDraft(raw).notes), [note(1)]);
});

test('piano labels, black keys and audition frequency use the Minecraft MIDI offset', () => {
    const { editor } = openEditor();
    assert.equal(editor.getNoteName(0), 'F#3');
    assert.equal(editor.isSharp(0), true);
    assert.equal(editor.getNoteName(6), 'C4');
    assert.equal(editor.isSharp(6), false);
    assert(Math.abs(editor.getPlaybackFrequency(6) - 261.6256) < 0.001);
    assert.equal(editor.getNoteName(15), 'A4');
    assert.equal(editor.getPlaybackFrequency(15), 440);
    assert.equal(editor.getNoteName(24), 'F#5');
});

test('undo and redo during playback reschedule tempo without replaying the current note', async () => {
    const { editor, timers } = openEditor([note(0), note(5)]);
    let notes = 0;
    editor.ensureAudio = async () => true;
    editor.playNote = () => notes++;
    editor.saveStateForUndo();
    editor.musicData.tempo = 60;
    editor.musicData.beatSubdivision = 2;
    await editor.playMusic();
    assert.equal(timers.get(editor.playTimer).delay, 500);
    editor.undo();
    assert.equal(timers.get(editor.playTimer).delay, 125);
    editor.redo();
    assert.equal(timers.get(editor.playTimer).delay, 500);
    assert.equal(notes, 1);
    assert.equal([...timers.values()].filter(t => t.delay === 500).length, 1);
});

test('eraser strokes reuse the selection index and update the side panel once on release', () => {
    const { editor } = openEditor(Array.from({ length: 5000 }, (_, i) => note(i)));
    editor.selectAllNotes();
    const keys = editor.selectedKeySet();
    let refreshes = 0;
    editor.updateSelectedNoteInfo = () => refreshes++;
    editor.dragAction = 'erase';
    editor.applyDragAt(12, 4980);
    editor.applyDragAt(12, 4999);
    assert.equal(editor.selectedKeySet(), keys);
    assert.equal(editor.isSelectedNote(12, 4987), false);
    editor.endDrag();
    assert.equal(refreshes, 1);
    assert.equal(editor.selectedNotes.length, 4980);
    assert.equal(editor.lastSelectedNote.tick, 4979);
    assert.equal(editor.undoStack.length, 1);
    editor.undo();
    assert.equal(editor.musicData.notes.length, 5000);
});

test('large selection collision checks agree with direct cell checks in both directions', () => {
    const { editor } = openEditor([note(1), note(2), note(4), note(7, 13)], { maxTicks: 9 });
    editor.selectAllNotes();
    const all = editor.prepareMove();
    assert.equal(all.notes, editor.musicData.notes);
    assert.equal(editor.canMove(all, 1, 1), true);
    assert.equal(editor.canMove(all, 0, 2), false);
    editor.toggleNoteSelection(13, 7);
    const group = editor.prepareMove();
    assert.equal(group.stationary.length, 1);
    for (let dp = -14; dp <= 14; dp++) {
        for (let dt = -6; dt <= 6; dt++) {
            const allowed = group.notes.every(({ pitch, tick }) => {
                const p = pitch + dp, t = tick + dt;
                return t >= 0 && t < 9 && p >= 0 && p <= 24 &&
                    (!editor.getNote(p, t) || editor.isSelectedNote(p, t));
            });
            assert.equal(editor.canMove(group, dp, dt), allowed);
        }
    }
});

test('draft recovery preserves an out-of-bounds tail without silently resaving a shorter song', () => {
    for (const revision of ['first', 'older']) {
        const { editor } = openEditor([note(0)]);
        const restore = { focus() {} };
        editor.showDialog = () => ({
            setAttribute() {}, remove() {},
            querySelector: selector => selector.includes('"restore"') ? restore : { focus() {} }
        });
        const data = { ...editor.draftData(), revision, notes: [note(0), note(40000, 71)] };
        editor.showRestoreDraftPrompt([{ key: 'sample', data }]);
        restore.onclick();
        assert.equal(editor.saveConflict, true);
        assert.equal(editor.maxTickLimit, 40001);
        assert.equal(editor.getNote(71, 40000).pitch, 71);
        assert.equal(editor.draftData().notes.length, 2);
    }
});
