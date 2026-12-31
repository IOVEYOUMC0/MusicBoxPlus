// Run with node --test src/test/js/editor-save.test.cjs. The editor and its save logic
// run unchanged. Only browser objects, rendering and HTTP responses are simulated.
const assert = require('node:assert/strict');
const { test } = require('node:test');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const code = fs.readFileSync(path.join(__dirname, '../../main/resources/web/js/app.js'), 'utf8');
const music = { id: 'item', revision: 'initial', title: 'Old', description: 'text', tempo: 120,
    beatSubdivision: 4, timeSignature: '4/4', notes: [{ pitch: 10, tick: 0, instruments: ['HARP'] }] };
const ok = data => Response.json(data);
const conflict = () => Response.json({ error: 'stale_revision' }, { status: 409 });

function storage() {
    return Object.create({
        getItem(key) { return this[key] ?? null; },
        setItem(key, data) { this[key] = data; },
        removeItem(key) { delete this[key]; }
    });
}

function tab(localStorage = storage()) {
    const fields = { 'import-path-input': { value: 'example.nbs' } };
    const context = vm.createContext({
        URLSearchParams, console, localStorage, FormData, window: { location: { search: '?session=test' } },
        setTimeout: () => 1, clearTimeout() {}, setInterval: () => 1, clearInterval() {},
        document: { addEventListener() {}, querySelector() { return null; }, getElementById(id) { return fields[id]; } }
    });
    const editor = vm.runInContext(code + '\neditor', context);
    for (const fn of ['renderEditor', 'updateHeader', 'updateSelectedNoteInfo', 'updateTimelineControls',
        'focusViewportOnContent', 'stopMusic', 'showImportResult']) editor[fn] = () => {};
    editor.showDialog = options => {
        const buttons = {};
        editor.dialog = { ...options, remove() {}, setAttribute() {},
            querySelectorAll() { return Object.values(buttons); },
            querySelector(selector) { return buttons[selector] ??= { focus() {} }; } };
        return editor.dialog;
    };
    editor.acceptServerMusic(music);
    return editor;
}

test('two tabs keep separate drafts, stop on 409 and can reload without losing the local copy', async () => {
    const drafts = storage();
    const a = tab(drafts);
    const b = tab(drafts);
    a.musicData.title = 'Updated';
    b.musicData.tempo = 130;
    for (const editor of [a, b]) {
        editor.markDirty(true, false);
        editor.saveToLocalStorage();
    }
    assert.notEqual(a.getDraftKey(), b.getDraftKey());
    const calls = [];
    a.apiFetch = async (url, options) => {
        calls.push(JSON.parse(options.body));
        return ok({ ...music, title: 'Updated', revision: 'a' });
    };
    await a.saveMusic();
    assert.equal(calls[0].revision, 'initial');
    assert(!('notes' in calls[0]));
    assert.equal(a.serverRevision, 'a');
    assert.equal(drafts.getItem(a.getDraftKey()), null);
    b.startAutoSave();
    b.apiFetch = async (url, options) => {
        calls.push(JSON.parse(options.body));
        return conflict();
    };
    await b.saveMusic(true);
    await b.saveMusic(true);
    assert.equal(calls.length, 2);
    assert.equal(b.saveConflict, true);
    assert.equal(b.autoSaveTimer, null);
    const oldKey = b.getDraftKey();
    const old = JSON.parse(drafts[oldKey]);
    assert.equal(old.tempo, 130);
    assert.equal(old.description, 'text');
    assert.equal(old.revision, 'initial');
    b.apiFetch = async () => ok({ ...music, title: 'Updated', revision: 'a' });
    await b.dialog.buttons.find(button => button.id === 'reload').onClick(b.dialog);
    assert.equal(b.musicData.title, 'Updated');
    assert.equal(b.serverRevision, 'a');
    assert.equal(b.saveConflict, false);
    assert.equal(b.dirty, false);
    assert(drafts[oldKey]);
    assert.notEqual(b.getDraftKey(), oldKey);
});

test('an edit made in flight uses the committed revision and includes only changed notes', async () => {
    const editor = tab();
    editor.musicData.notes = [];
    editor.markDirty(true);
    const calls = [];
    editor.apiFetch = async (url, options) => {
        calls.push(JSON.parse(options.body));
        if (calls.length === 1) {
            editor.musicData.description = 'new';
            editor.markDirty(true, false);
            return ok({ ...music, revision: 'saved-notes' });
        }
        return ok({ ...music, description: 'new', revision: 'saved-meta' });
    };
    await editor.saveMusic();
    await new Promise(resolve => setImmediate(resolve));
    assert.deepEqual(calls[0].notes, []);
    assert.equal(calls[1].revision, 'saved-notes');
    assert.equal(calls[1].description, 'new');
    assert(!('notes' in calls[1]));
    assert.equal(editor.serverRevision, 'saved-meta');
    assert.equal(editor.dirty, false);
});

test('restoring a stale draft never adopts the new revision for automatic saving', async () => {
    const drafts = storage();
    const editor = tab(drafts);
    drafts.setItem(editor.draftPrefix(), JSON.stringify({ ...music, title: 'draft',
        revision: 'older', savedAt: Date.now() }));
    editor.loadFromLocalStorage();
    editor.dialog.querySelector('[data-dialog-action="restore"]').onclick();
    assert.equal(editor.musicData.title, 'draft');
    assert.equal(editor.serverRevision, 'older');
    assert(editor.saveConflict);
    editor.startAutoSave();
    assert.equal(editor.autoSaveTimer, null);
    let requests = 0;
    editor.apiFetch = async () => { requests++; };
    await editor.saveMusic(true);
    assert.equal(requests, 0);
});

test('import passes the revision and a stale import never replaces the local grid', async () => {
    const editor = tab();
    const calls = [];
    editor.apiFetch = async (url, options) => {
        calls.push(options.headers['X-Music-Revision']);
        if (calls.length === 1) return ok({ music: { ...music, revision: 'after-import', title: 'Imported' } });
        return conflict();
    };
    await editor.importMusic();
    assert.equal(editor.serverRevision, 'after-import');
    await editor.importMusic();
    assert.deepEqual(calls, ['initial', 'after-import']);
    assert.equal(editor.musicData.title, 'Imported');
    assert.equal(editor.saveConflict, true);
    assert.equal(editor.importInFlight, false);
});

test('multiple drafts can be browsed without removing another tab’s newer save', () => {
    const drafts = storage();
    const editor = tab(drafts);
    const now = Date.now();
    const first = editor.draftPrefix() + ':1';
    const second = editor.draftPrefix() + ':2';
    drafts.setItem(first, JSON.stringify({ ...music, title: 'one', savedAt: now }));
    drafts.setItem(second, JSON.stringify({ ...music, title: 'two', savedAt: now - 2 }));
    editor.loadFromLocalStorage();
    const newest = editor.dialog;
    assert(newest.lines[0].includes('one'));
    newest.buttons.find(button => button.id === 'next').onClick(newest);
    assert(editor.dialog.lines[0].includes('two'));
    drafts.setItem(second, JSON.stringify({ ...music, title: 'three', savedAt: now + 10 }));
    editor.dialog.querySelector('[data-dialog-action="discard"]').onclick();
    assert.equal(JSON.parse(drafts.getItem(second)).title, 'three');
    assert(drafts.getItem(first));
    assert.equal(editor.musicData.title, 'Old');
});

test('reloading after conflict keeps the local edits if the server is unavailable', async () => {
    const drafts = storage();
    const editor = tab(drafts);
    editor.musicData.title = 'unsaved';
    editor.markDirty(true, false);
    editor.apiFetch = async () => conflict();
    await editor.saveMusic();
    const dialog = editor.dialog;
    editor.apiFetch = async () => new Response('', { status: 503 });
    await dialog.buttons.find(button => button.id === 'reload').onClick(dialog);
    assert.equal(editor.saveConflict, true);
    assert.equal(editor.musicData.title, 'unsaved');
    assert.equal(JSON.parse(drafts[editor.getDraftKey()]).title, 'unsaved');
    assert.equal(editor.autoSaveTimer, null);
});

test('an in-game editor conflict leaves the draft retryable without a web revision reset', async () => {
    const editor = tab();
    editor.musicData.title = 'new';
    editor.markDirty(true, false);
    editor.apiFetch = async () => new Response('This song is being edited in game', { status: 409 });
    await editor.saveMusic(true);
    assert.equal(editor.saveConflict, false);
    assert.equal(editor.dirty, true);
    assert.equal(editor.serverRevision, 'initial');
    editor.apiFetch = async () => ok({ ...music, title: 'new', revision: 'retry' });
    await editor.saveMusic();
    assert.equal(editor.dirty, false);
    assert.equal(editor.serverRevision, 'retry');
});

test('edits during import stay in a local draft instead of being overwritten by the import result', async () => {
    const drafts = storage();
    const editor = tab(drafts);
    editor.apiFetch = async () => {
        editor.musicData.title = 'edited during import';
        editor.markDirty(true, false);
        return ok({ music: { ...music, revision: 'imported', title: 'file' } });
    };
    await editor.importMusic();
    assert(editor.saveConflict);
    assert.equal(editor.musicData.title, 'edited during import');
    assert.equal(JSON.parse(drafts[editor.getDraftKey()]).title, 'edited during import');
    assert.equal(editor.serverRevision, 'initial');
});
