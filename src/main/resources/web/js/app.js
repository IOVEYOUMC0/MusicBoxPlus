const DEFAULT_MAX_PITCH = 24;
const DEFAULT_VIEW_TICKS = 32;
const GRID_ROW_OVERSCAN = 4;
const MAX_NOTES = 100_000; // MusicFileImporter.MAX_IMPORT_NOTES
const MAX_PREVIEW_VOICES = 96;
const TICK_WIDTH = 32;
const NOTE_ROW_HEIGHT = 32;
const RULER_HEIGHT = 26;
const DRAG_EDGE_SCROLL_ZONE = 48;
const DRAG_EDGE_SCROLL_MAX_TICKS = 4;
const DRAG_EDGE_SCROLL_MAX_ROWS = 3;
const DRAG_EDGE_SCROLL_INTERVAL = 80;
const TIMELINE_PADDING_TICKS = 128;
const MIDI_KEY_FOR_EDITOR_PITCH_ZERO = 54;
const AUTO_SAVE_INTERVAL = 30000;
const DRAFT_SAVE_DELAY = 600;
const COMPACT_DRAFT_NOTES = 2048;
const LOCAL_STORAGE_PREFIX = 'musicbox_editor_draft_';
const SESSION_EXPIRE_WARNING_MINUTES = 2;
const MAX_UNDO_STATES = 80;
// Total size of the retained undo snapshots, in UTF-16 code units (~2 bytes each). A snapshot is
// the whole song, so the count cap alone let an imported 100,000-note song retain hundreds of MB.
const MAX_UNDO_CHARS = 8_000_000;

const NOTE_NAMES = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B'];
const TIME_SIGNATURES = ['1/4', '2/4', '3/4', '4/4', '5/4', '7/4', '3/8', '6/8', '9/8', '12/8'];
const DEFAULT_INSTRUMENT_MATERIALS = {
    HARP: 'note_block',
    BASS: 'oak_planks',
    BASS_DRUM: 'stone',
    SNARE_DRUM: 'sand',
    CLICKS: 'glass',
    GUITAR: 'oak_fence',
    FLUTE: 'clay',
    BELL: 'gold_block',
    CHIME: 'packed_ice',
    XYLOPHONE: 'bone_block',
    IRON_XYLOPHONE: 'iron_block',
    COW_BELL: 'soul_sand',
    DIDGERIDOO: 'pumpkin',
    BIT: 'emerald_block',
    BANJO: 'hay_block',
    PLING: 'glowstone',
    TRUMPET: 'copper_block',
    TRUMPET_EXPOSED: 'exposed_copper',
    TRUMPET_WEATHERED: 'weathered_copper',
    TRUMPET_OXIDIZED: 'oxidized_copper'
};
const INSTRUMENT_COLORS = {
    HARP: '#d65d6d',
    BASS: '#a67848',
    BASS_DRUM: '#7c858e',
    SNARE_DRUM: '#d0b56b',
    CLICKS: '#6db4d8',
    GUITAR: '#c18a55',
    FLUTE: '#72b89f',
    BELL: '#d6b94f',
    CHIME: '#83b9e4',
    XYLOPHONE: '#d99a66',
    IRON_XYLOPHONE: '#aeb9c2',
    COW_BELL: '#96765a',
    DIDGERIDOO: '#d98255',
    BIT: '#6ecf82',
    BANJO: '#cab563',
    PLING: '#d7d86c',
    TRUMPET: '#d39154',
    TRUMPET_EXPOSED: '#bf8b65',
    TRUMPET_WEATHERED: '#62a88d',
    TRUMPET_OXIDIZED: '#4da3a0'
};
const STANDARD_NBS_INSTRUMENTS = [
    { id: 'HARP', label: 'Harp', material: 'note_block', sound: 'minecraft:block.note_block.harp' },
    { id: 'BASS', label: 'Bass', material: 'oak_planks', sound: 'minecraft:block.note_block.bass' },
    { id: 'BASS_DRUM', label: 'Bass Drum', material: 'stone', sound: 'minecraft:block.note_block.basedrum' },
    { id: 'SNARE_DRUM', label: 'Snare', material: 'sand', sound: 'minecraft:block.note_block.snare' },
    { id: 'CLICKS', label: 'Hat', material: 'glass', sound: 'minecraft:block.note_block.hat' },
    { id: 'GUITAR', label: 'Guitar', material: 'oak_fence', sound: 'minecraft:block.note_block.guitar' },
    { id: 'FLUTE', label: 'Flute', material: 'clay', sound: 'minecraft:block.note_block.flute' },
    { id: 'BELL', label: 'Bell', material: 'gold_block', sound: 'minecraft:block.note_block.bell' },
    { id: 'CHIME', label: 'Chime', material: 'packed_ice', sound: 'minecraft:block.note_block.chime' },
    { id: 'XYLOPHONE', label: 'Xylophone', material: 'bone_block', sound: 'minecraft:block.note_block.xylophone' },
    { id: 'IRON_XYLOPHONE', label: 'Iron Xylophone', material: 'iron_block', sound: 'minecraft:block.note_block.iron_xylophone' },
    { id: 'COW_BELL', label: 'Cow Bell', material: 'soul_sand', sound: 'minecraft:block.note_block.cow_bell' },
    { id: 'DIDGERIDOO', label: 'Didgeridoo', material: 'pumpkin', sound: 'minecraft:block.note_block.didgeridoo' },
    { id: 'BIT', label: 'Bit', material: 'emerald_block', sound: 'minecraft:block.note_block.bit' },
    { id: 'BANJO', label: 'Banjo', material: 'hay_block', sound: 'minecraft:block.note_block.banjo' },
    { id: 'PLING', label: 'Pling', material: 'glowstone', sound: 'minecraft:block.note_block.pling' }
];
const NBS_INSTRUMENT_ASSETS = {
    HARP: 'harp',
    PIANO: 'harp',
    BASS: 'bass',
    DOUBLE_BASS: 'bass',
    BASS_DRUM: 'bass-drum',
    BASEDRUM: 'bass-drum',
    SNARE: 'snare-drum',
    SNARE_DRUM: 'snare-drum',
    CLICKS: 'click',
    CLICK: 'click',
    HAT: 'click',
    HI_HAT: 'click',
    GUITAR: 'guitar',
    FLUTE: 'flute',
    BELL: 'bell',
    CHIME: 'chime',
    XYLOPHONE: 'xylophone',
    IRON_XYLOPHONE: 'iron-xylophone',
    IRON_XYLO: 'iron-xylophone',
    COW_BELL: 'cow-bell',
    COWBELL: 'cow-bell',
    DIDGERIDOO: 'didgeridoo',
    BIT: 'bit',
    BANJO: 'banjo',
    PLING: 'pling',
    TRUMPET: 'custom',
    TRUMPET_EXPOSED: 'custom',
    TRUMPET_WEATHERED: 'custom',
    TRUMPET_OXIDIZED: 'custom'
};

class MusicEditor {
    constructor() {
        this.sessionId = MusicEditor.getSessionId();
        this.csrfToken = null;
        this.audioContext = null;
        this.instruments = STANDARD_NBS_INSTRUMENTS;
        this.instrumentMap = new Map();
        this.selectedInstrument = 'HARP';
        this.selectedNotes = [];
        // Cache for selectedKeySet(); see the comment there.
        this.selectedKeyIndex = new Set();
        this.selectedKeyIndexSource = this.selectedNotes;
        // Cache for getMeasureTicks().
        this.measureTicksKey = null;
        this.measureTicksValue = 4;
        this.clipboard = [];
        this.isPlaying = false;
        this.currentTick = 0;
        this.isPaused = false;
        this.playTimer = null;
        this.audioRequest = 0;
        this.masterGain = null;
        this.voices = new Set();
        this.lastHighlightedTick = null;
        this.volume = 0.7;
        this.playbackSpeed = 1.0;
        // Mutable grid metrics, kept in sync with the --tick-width / --note-row-height CSS vars
        // so Ctrl+wheel zoom re-renders without recompiling the layout constants.
        this.tickWidth = TICK_WIDTH;
        this.noteRowHeight = NOTE_ROW_HEIGHT;
        this.zoomAccumulator = null;
        this.zoomAnchor = null;
        this.viewportRenderQueued = false;
        // Cells and ghosts the move preview currently has decorated, so clearing it does not have
        // to search the document for them.
        this.movePreviewCells = [];
        this.movePreviewGhosts = [];
        this.dragAction = null;
        this.dragTouched = new Set();
        this.dragPointerId = null;
        this.dragCaptureTarget = null;
        this.moveDrag = null;
        this.edgeScrollFrame = null;
        this.edgeScrollPointer = null;
        this.edgeScrollDelta = { tick: 0, row: 0 };
        this.edgeScrollLastAt = 0;
        this.tool = 'draw';
        this.selectionDrag = null;
        this.lastDrawCell = null;
        this.activePanel = null;
        this.lastSelectedNote = null;
        this.musicData = null;
        this.undoStack = [];
        this.redoStack = [];
        this.undoChars = 0;
        this.autoSaveTimer = null;
        this.draftSaveTimer = null;
        this.visibleTickStart = 0;
        this.viewTicks = DEFAULT_VIEW_TICKS;
        this.firstRow = 0;
        this.rowCount = DEFAULT_MAX_PITCH + 1;
        this.lastNoteTick = 0;
        this.sessionExpireTime = null;
        this.idleTimeoutSeconds = null;
        this.sessionCheckInterval = null;
        this.sessionExpired = false;
        this.sessionExpiredDialog = null;
        this.noteIndex = new Map();
        this.notesByTick = new Map();
        this.visibleCellIndex = new Map();
        this.dirty = false;
        this.saveInFlight = false;
        this.saveQueued = false;
        this.changeVersion = 0;
        this.notesVersion = 0;
        this.savedNotesVersion = 0;
        this.serverRevision = null;
        this.saveConflict = false;
        this.importInFlight = false;
        // The same song may be open in two tabs. Neither may overwrite or clear the other's draft.
        this.draftId = Date.now().toString(36) + '-' + Math.random().toString(36).slice(2);
        this.lastSavedAt = null;
        this.maxPitch = DEFAULT_MAX_PITCH;
        this.configuredMaxPitch = DEFAULT_MAX_PITCH;
        this.maxTickLimit = 10000;
        this.maxTicks = 10000;
        this.settings = {
            maxTicks: 10000,
            minBpm: 20,
            maxBpm: 300,
            defaultMaxPitch: DEFAULT_MAX_PITCH,
            extendedMaxPitch: 119,
            enable10octave: false,
            defaultBeatSubdivision: 4,
            timeSignatures: TIME_SIGNATURES
        };
    }

    static getSessionId() {
        const params = new URLSearchParams(window.location.search);
        return params.get('session');
    }

    async init() {
        const app = document.getElementById('app');
        app.inert = true;
        if (!this.sessionId) {
            this.showLoadFailure('缺少编辑会话，请在游戏内重新获取编辑链接。');
            return;
        }

        this.musicData = this.createEmptyMusicData();
        this.updateHeader();

        await this.validateSession();
        if (this.sessionExpired) return;
        await Promise.all([
            this.loadSettings(),
            this.loadInstruments()
        ]);
        if (this.sessionExpired) return;
        this.updatePropertyLimits();
        if (!await this.loadMusic() || this.sessionExpired) {
            if (!this.sessionExpired) this.showLoadFailure('无法载入作品，请检查连接或重新获取编辑链接。');
            return;
        }

        app.inert = false;
        this.setupEventListeners();
        this.loadFromLocalStorage();
        this.startAutoSave();
        this.startSessionCheck();
    }

    showLoadFailure(message) {
        this.showStatus(message);
        this.showDialog({
            className: 'load-error-dialog',
            title: '无法打开编辑器',
            lines: [message],
            buttons: [{ id: 'retry', label: '重新加载', primary: true, onClick: () => window.location.reload() }]
        });
    }

    createEmptyMusicData() {
        return {
            id: null,
            title: '加载中…',
            tempo: 120,
            beatSubdivision: this.settings.defaultBeatSubdivision,
            timeSignature: '4/4',
            notes: [],
            maxTicks: this.settings.maxTicks
        };
    }

    async validateSession() {
        if (this.sessionExpired) return;
        try {
            const response = await fetch(`/api/session?session=${encodeURIComponent(this.sessionId)}`);
            if (!response.ok) {
                if (response.status === 401) {
                    this.showSessionExpiredDialog();
                }
                return;
            }

            const data = await response.json();
            if (Number.isFinite(data.idleTimeoutSeconds) && data.idleTimeoutSeconds > 0) {
                this.idleTimeoutSeconds = data.idleTimeoutSeconds;
                this.refreshExpiry();
            } else if (data.expiresAt) {
                this.sessionExpireTime = data.expiresAt;
            }
            if (data.csrfToken) {
                this.csrfToken = data.csrfToken;
            }
        } catch (error) {
            console.error('Session validation failed:', error);
            this.showStatus('会话校验失败');
        }
    }

    refreshExpiry() {
        if (this.idleTimeoutSeconds) {
            this.sessionExpireTime = Math.floor(Date.now() / 1000) + this.idleTimeoutSeconds;
        }
    }

    async apiFetch(url, options = {}) {
        if (this.sessionExpired) {
            throw new Error('编辑会话已过期');
        }
        const target = new URL(url, window.location.origin);
        target.searchParams.set('session', this.sessionId);

        const headers = { ...(options.headers || {}) };
        if (this.csrfToken) {
            headers['X-CSRF-Token'] = this.csrfToken;
        }

        const response = await fetch(target.pathname + target.search, { ...options, headers });
        if (response.ok) this.refreshExpiry();
        return response;
    }

    handleApiUnauthorized(response) {
        if (response?.status !== 401) return false;
        this.showSessionExpiredDialog();
        return true;
    }

    startSessionCheck() {
        if (this.sessionExpired) return;
        this.sessionCheckInterval = setInterval(() => {
            this.checkSessionExpiry();
        }, 60000);
    }

    checkSessionExpiry() {
        if (this.sessionExpired || !this.sessionExpireTime || this.saveInFlight || this.importInFlight) return;

        const now = Math.floor(Date.now() / 1000);
        const remainingMinutes = Math.ceil((this.sessionExpireTime - now) / 60);

        if (remainingMinutes <= SESSION_EXPIRE_WARNING_MINUTES && remainingMinutes > 0) {
            this.showStatus(`会话将在 ${remainingMinutes} 分钟后过期`);
        } else if (remainingMinutes <= 0) {
            this.showSessionExpiredDialog();
        }
    }

    showSessionExpiredDialog() {
        if (this.sessionExpired || this.sessionExpiredDialog) return;
        this.endDrag(null, true);
        document.querySelector('#help-dialog[open]')?.close();
        this.sessionExpired = true;
        this.resizeObserver?.disconnect();
        const stored = this.dirty && this.saveToLocalStorage(true);
        this.stopMusic();
        this.stopAutoSave();
        if (this.sessionCheckInterval) {
            clearInterval(this.sessionCheckInterval);
            this.sessionCheckInterval = null;
        }
        this.closeImportDialog();
        this.disableEditorForExpiredSession();
        this.sessionExpiredDialog = this.showDialog({
            className: 'session-expired-dialog',
            title: '会话已过期',
            lines: [
                ...(this.dirty ? [stored ? '当前草稿已保存到浏览器本地存储。' : '浏览器无法保存草稿，请先下载本地副本。'] : []),
                '请在游戏内重新获取编辑链接。'
            ],
            buttons: [
                ...(this.dirty ? [{ id: 'download', label: '下载草稿 JSON', onClick: () => this.downloadDraft() }] : []),
                { id: 'close', label: '关闭页面', primary: true, onClick: () => {
                    if (this.dirty && !stored && !confirm('本地草稿未保存，确定关闭吗？')) return;
                    this.closeExpiredPage();
                } }
            ]
        });
    }

    disableEditorForExpiredSession() {
        document.body.classList.add('session-expired');
        document.querySelectorAll('button, input, select, textarea').forEach(element => {
            if (element.closest('.session-expired-dialog')) return;
            element.disabled = true;
        });
        this.showStatus('会话已过期，请重新获取编辑链接');
    }

    closeExpiredPage() {
        window.close();
        document.body.classList.add('session-expired-closed');
        if (this.sessionExpiredDialog) {
            this.sessionExpiredDialog.remove();
            this.sessionExpiredDialog = null;
        }
        document.body.innerHTML = '<main class="expired-page"><h1>会话已过期</h1><p>请关闭此标签页，并在游戏内重新获取编辑链接。</p></main>';
    }

    draftPrefix() {
        return LOCAL_STORAGE_PREFIX + this.musicData.id;
    }

    getDraftKey() {
        return this.draftPrefix() + ':' + this.draftId;
    }

    draftData() {
        return {
            ...this.musicData,
            revision: this.serverRevision,
            savedAt: Date.now()
        };
    }

    // Only the browser copy is compact. Downloads, undo and HTTP keep their regular note objects.
    compactDraft({ notes, ...metadata }) {
        const layers = [];
        const layerIndex = new Map();
        const rows = notes.map(({ pitch, tick, instruments }) => {
            const key = JSON.stringify(instruments);
            if (!layerIndex.has(key)) {
                layerIndex.set(key, layers.length);
                layers.push(instruments);
            }
            return [pitch, tick, layerIndex.get(key)];
        });
        return { ...metadata, draftFormat: 2, layers, rows };
    }

    readDraft(value) {
        const data = JSON.parse(value);
        if (data?.id !== this.musicData.id) return null;
        if (Array.isArray(data.notes)) return data;
        const { draftFormat, layers, rows, ...metadata } = data;
        if (draftFormat !== 2 || !Array.isArray(rows) || !Array.isArray(layers)) return null;
        if (layers.some(layer => !Array.isArray(layer) || !layer.length
                || layer.some(id => typeof id !== 'string' || !id))) return null;
        const notes = [];
        for (const row of rows) {
            if (!Array.isArray(row) || row.length !== 3) return null;
            const [pitch, tick, index] = row;
            if (!Number.isInteger(pitch) || pitch < 0 || pitch > 255
                    || !Number.isInteger(tick) || tick < 0 || tick >= 0x7fffffff
                    || !Number.isInteger(index) || !layers[index]) return null;
            notes.push({ pitch, tick, instruments: layers[index] });
        }
        return { ...metadata, notes };
    }

    setDraftWarning(visible) {
        const warning = document.getElementById('draft-warning');
        if (warning) warning.hidden = !visible;
    }

    saveToLocalStorage(force = false) {
        if (!this.musicData?.id || (!force && !this.dirty)) return false;
        try {
            const draft = this.draftData();
            const compact = draft.notes.length >= COMPACT_DRAFT_NOTES;
            const key = this.getDraftKey();
            try {
                localStorage.setItem(key, JSON.stringify(compact ? this.compactDraft(draft) : draft));
            } catch (error) {
                if (compact || error.name !== 'QuotaExceededError') throw error;
                localStorage.setItem(key, JSON.stringify(this.compactDraft(draft)));
            }
            this.setDraftWarning(false);
            return true;
        } catch (error) {
            this.setDraftWarning(true);
            return false;
        }
    }

    clearDraft(key = this.getDraftKey()) {
        try {
            localStorage.removeItem(key);
        } catch (error) {
            console.error('Failed to remove draft:', error);
        }
    }

    queueDraftSave() {
        if (this.draftSaveTimer) {
            clearTimeout(this.draftSaveTimer);
        }
        this.draftSaveTimer = setTimeout(() => {
            this.saveToLocalStorage();
            this.draftSaveTimer = null;
        }, DRAFT_SAVE_DELAY);
    }

    loadFromLocalStorage() {
        if (!this.musicData?.id) return;
        try {
            const prefix = this.draftPrefix();
            const drafts = [];
            for (const key of Object.keys(localStorage)) {
                // Older clients stored a single unversioned draft under the bare prefix.
                if (key !== prefix && !key.startsWith(prefix + ':')) continue;
                try {
                    const data = this.readDraft(localStorage.getItem(key));
                    if (!data) continue;
                    if (Date.now() - data.savedAt < 24 * 60 * 60 * 1000) drafts.push({ key, data });
                    else this.clearDraft(key);
                } catch (error) {
                    console.error('Failed to load draft:', error);
                }
            }
            drafts.sort((a, b) => b.data.savedAt - a.data.savedAt);
            if (drafts.length) this.showRestoreDraftPrompt(drafts);
        } catch (error) {
            console.error('Failed to access drafts:', error);
        }
    }

    showRestoreDraftPrompt(drafts) {
        const { key, data: saveData } = drafts[0];
        const outsideBounds = saveData.notes.some(note =>
            note?.tick >= this.maxTickLimit || note?.pitch > this.maxPitch);
        const stale = outsideBounds || saveData.revision !== this.serverRevision;
        const dialog = this.showDialog({
            className: 'restore-draft-dialog',
            title: drafts.length > 1 ? '发现 ' + drafts.length + ' 份未保存草稿' : '发现未保存草稿',
            lines: [
                `标题: ${saveData.title || 'Untitled'}`,
                `音符: ${Array.isArray(saveData.notes) ? saveData.notes.length : 0}`,
                `保存时间: ${new Date(saveData.savedAt).toLocaleString()}`
            ],
            buttons: [
                { id: 'restore', label: '恢复草稿', primary: true },
                ...(drafts.length > 1 ? [{ id: 'next', label: '下一份草稿', onClick: current => {
                    current.remove();
                    this.showRestoreDraftPrompt([...drafts.slice(1), drafts[0]]);
                } }] : []),
                { id: 'skip', label: '使用服务器版本' },
                { id: 'discard', label: '删除这份草稿' }
            ]
        });

        dialog.querySelector('[data-dialog-action="restore"]').onclick = () => {
            // A stale draft may predate a shorter server import. Keep all of its notes
            // available for download while saves are blocked by the revision conflict.
            if (stale) {
                for (const note of saveData.notes) {
                    if (Number.isInteger(note?.tick) && note.tick < 0x7fffffff) {
                        this.maxTickLimit = Math.max(this.maxTickLimit, note.tick + 1);
                    }
                }
            }
            this.applyMusicData({
                ...this.musicData,
                ...saveData,
                notes: saveData.notes || []
            }, { dirty: true, focusContent: true });
            dialog.remove();
            if (stale) {
                // Never rebase a restored draft onto an unseen server revision.
                this.serverRevision = saveData.revision || null;
                this.handleRevisionConflict(outsideBounds);
            } else {
                this.showStatus('草稿已恢复');
                this.saveToLocalStorage(true);
            }
        };

        dialog.setAttribute('role', 'dialog');
        dialog.setAttribute('aria-label', '恢复本地草稿');
        dialog.querySelector('button').focus();
        dialog.querySelector('[data-dialog-action="discard"]').onclick = () => {
            // Another tab may have kept editing after this prompt appeared.
            try {
                if (JSON.parse(localStorage.getItem(key))?.savedAt === saveData.savedAt) this.clearDraft(key);
            } finally {
                dialog.remove();
                if (drafts.length > 1) this.showRestoreDraftPrompt(drafts.slice(1));
            }
        };
    }

    async loadSettings() {
        try {
            const response = await fetch('/api/settings');
            if (!response.ok) return;

            const settings = await response.json();
            this.settings = {
                ...this.settings,
                ...settings,
                timeSignatures: Array.isArray(settings.timeSignatures) && settings.timeSignatures.length > 0
                    ? settings.timeSignatures
                    : TIME_SIGNATURES
            };
            this.settings.maxTicks = this.normalizeInt(this.settings.maxTicks, 10000, 1, 100_000);
            this.configuredMaxPitch = this.settings.enable10octave
                ? this.normalizeInt(this.settings.extendedMaxPitch, 119, DEFAULT_MAX_PITCH, 255)
                : this.normalizeInt(this.settings.defaultMaxPitch, DEFAULT_MAX_PITCH, 0, 255);
            this.maxPitch = this.configuredMaxPitch;
            this.maxTickLimit = this.settings.maxTicks;
            this.maxTicks = this.createDisplayTimelineLength(this.getMaxNoteTick());
            this.applyEditorCssMetrics();
        } catch (error) {
            console.error('Failed to load settings:', error);
        }
    }

    async loadInstruments() {
        try {
            const response = await fetch('/api/instruments');
            if (response.ok) this.instruments = this.mergeInstrumentCatalog(await response.json());
        } catch (error) {
            console.error('Failed to load instruments:', error);
        }
        this.instrumentMap = new Map(this.instruments.map(inst => [inst.id, inst]));
        this.renderInstrumentList();
    }

    mergeInstrumentCatalog(serverInstruments) {
        const merged = new Map();
        for (const inst of STANDARD_NBS_INSTRUMENTS) {
            merged.set(inst.id, { ...inst, standardNbs: true });
        }
        if (Array.isArray(serverInstruments)) {
            for (const inst of serverInstruments) {
                if (!inst?.id) continue;
                const existing = merged.get(inst.id) || {};
                merged.set(inst.id, {
                    ...existing,
                    ...inst,
                    material: inst.material || existing.material || DEFAULT_INSTRUMENT_MATERIALS[inst.id] || 'note_block',
                    label: inst.label || existing.label || inst.id
                });
            }
        }
        return [...merged.values()];
    }

    async loadMusic() {
        try {
            const response = await this.apiFetch('/api/music');
            if (!response.ok) {
                if (this.handleApiUnauthorized(response)) return;
                this.showStatus(`加载失败 (${response.status})`);
                return;
            }

            const data = await response.json();
            this.acceptServerMusic(data);
            this.showStatus('已加载');
            return true;
        } catch (error) {
            console.error('Failed to load music:', error);
            this.showStatus('加载失败');
        }
    }

    acceptServerMusic(data) {
        if (!data?.revision || !data.id || !Array.isArray(data.notes)) throw new Error('缺少作品版本，请刷新页面');
        this.stopMusic();
        this.serverRevision = data.revision;
        this.saveConflict = false;
        this.saveQueued = false;
        this.undoStack = [];
        this.redoStack = [];
        this.undoChars = 0;
        this.selectedNotes = [];
        this.lastSelectedNote = null;
        // The server expands the editable bounds for existing imports. Undo snapshots and
        // legacy drafts may contain only the old display length, never use that as a limit.
        this.maxTickLimit = this.normalizeInt(data.maxTicks, this.settings.maxTicks, 1, 0x7fffffff);
        this.maxPitch = this.normalizeInt(data.maxPitch, this.configuredMaxPitch, 0, 255);
        this.savedNotesVersion = this.notesVersion;
        this.applyMusicData(data, { dirty: false, focusContent: true });
    }

    normalizeMusicData(data) {
        const rawNotes = Array.isArray(data?.notes) ? data.notes : [];
        const notes = [];
        const seen = new Set();

        for (const raw of rawNotes) {
            const pitch = Number.parseInt(raw?.pitch, 10);
            const tick = Number.parseInt(raw?.tick, 10);
            if (!Number.isInteger(pitch) || pitch < 0 || pitch > 255) continue;
            if (!Number.isInteger(tick) || tick < 0 || tick >= this.maxTickLimit) continue;

            const key = this.noteKey(pitch, tick);
            if (seen.has(key)) continue;
            seen.add(key);

            const instruments = this.normalizeInstruments(raw.instruments);
            notes.push({ pitch, tick, instruments });
        }

        this.maxPitch = notes.reduce((max, note) => Math.max(max, note.pitch), this.maxPitch);
        const maxNoteTick = notes.reduce((max, note) => Math.max(max, note.tick), 0);
        this.maxTicks = this.createDisplayTimelineLength(maxNoteTick);

        const timeSignature = this.settings.timeSignatures.includes(data?.timeSignature)
            ? data.timeSignature
            : '4/4';

        return {
            id: data?.id || this.musicData?.id || null,
            title: typeof data?.title === 'string' && data.title.trim() ? data.title.trim() : 'Untitled',
            tempo: this.normalizeInt(data?.tempo, 120, this.settings.minBpm, this.settings.maxBpm),
            beatSubdivision: this.normalizeInt(data?.beatSubdivision, this.settings.defaultBeatSubdivision || 4, 1, 16),
            timeSignature,
            maxTicks: this.maxTickLimit,
            description: typeof data?.description === 'string' ? data.description : '',
            notes
        };
    }

    normalizeInstruments(rawInstruments) {
        // The picker lists available instruments, not every instrument a stored song can
        // contain. A temporarily unavailable trumpet must survive unrelated note edits.
        const normalized = [];
        for (const raw of Array.isArray(rawInstruments) ? rawInstruments : []) {
            const id = typeof raw === 'string' ? raw : raw?.id;
            if (typeof id === 'string' && id && !normalized.includes(id)) normalized.push(id);
        }
        return normalized.length ? normalized : ['HARP'];
    }

    applyMusicData(data, { dirty, focusContent = false }) {
        const previous = this.musicData;
        this.musicData = this.normalizeMusicData(data);
        this.rebuildIndexes();
        if (this.isPlaying && !this.musicData.notes.length) this.stopMusic();
        if (this.isPlaying && this.playTimer !== null && (previous.tempo !== this.musicData.tempo
                || previous.beatSubdivision !== this.musicData.beatSubdivision)) this.restartPlaybackAtCurrentTick();
        this.selectedNotes = this.selectedNotes.filter(note => this.noteIndex.has(this.noteKey(note.pitch, note.tick)));
        this.lastSelectedNote = this.selectedNotes.at(-1) || null;
        this.clampVisibleTick();
        this.renderEditor();
        this.updateHeader();
        this.updateSelectedNoteInfo();
        this.updateTimelineControls();
        this.markDirty(dirty);
        if (focusContent) {
            this.focusViewportOnContent();
        }
    }

    normalizeInt(value, fallback, min, max) {
        const parsed = Number.parseInt(value, 10);
        if (!Number.isFinite(parsed)) return fallback;
        return Math.max(min, Math.min(max, parsed));
    }

    noteKey(pitch, tick) {
        return `${pitch}-${tick}`;
    }

    rebuildIndexes() {
        this.noteIndex.clear();
        this.notesByTick.clear();
        this.lastNoteTick = 0;

        if (!this.musicData?.notes) return;
        for (const note of this.musicData.notes) {
            this.lastNoteTick = Math.max(this.lastNoteTick, note.tick);
            this.noteIndex.set(this.noteKey(note.pitch, note.tick), note);
            if (!this.notesByTick.has(note.tick)) {
                this.notesByTick.set(note.tick, []);
            }
            this.notesByTick.get(note.tick).push(note);
        }
    }

    getNote(pitch, tick) {
        return this.noteIndex.get(this.noteKey(pitch, tick));
    }

    getMaxNoteTick() {
        return this.lastNoteTick;
    }

    createDisplayTimelineLength(maxNoteTick) {
        return Math.min(this.maxTickLimit, maxNoteTick + TIMELINE_PADDING_TICKS);
    }

    ensureTimelineCapacity(tick) {
        const length = this.createDisplayTimelineLength(Math.max(this.getMaxNoteTick(), tick));
        if (length <= this.maxTicks) return;
        this.maxTicks = length;
        this.updateTimelineControls();
    }

    getGridContainer() {
        return document.querySelector('.grid-container');
    }

    getPitchRowTop(pitch) {
        const clampedPitch = Math.max(0, Math.min(this.maxPitch, pitch));
        return RULER_HEIGHT + (this.maxPitch - clampedPitch) * this.noteRowHeight;
    }

    scrollPitchIntoView(pitch, center = true) {
        const container = this.getGridContainer();
        if (!container) return;

        const rowTop = this.getPitchRowTop(pitch);
        const viewportHeight = Math.max(1, container.clientHeight - RULER_HEIGHT);
        const target = center
            ? rowTop - RULER_HEIGHT - (viewportHeight / 2) + (this.noteRowHeight / 2)
            : rowTop - RULER_HEIGHT;
        container.scrollTop = Math.max(0, target);
        this.updateVerticalScrollControl();
    }

    isPitchVisible(pitch) {
        const container = this.getGridContainer();
        if (!container) return true;

        const rowTop = this.getPitchRowTop(pitch);
        const rowBottom = rowTop + this.noteRowHeight;
        const visibleTop = container.scrollTop + RULER_HEIGHT;
        const visibleBottom = container.scrollTop + container.clientHeight;
        return rowTop >= visibleTop && rowBottom <= visibleBottom;
    }

    ensurePitchVisible(pitch) {
        if (!this.isPitchVisible(pitch)) {
            this.scrollPitchIntoView(pitch, true);
        }
    }

    focusViewportOnContent() {
        const notes = this.musicData?.notes || [];
        const first = notes.reduce((start, note) => !start || note.tick < start.tick
            || (note.tick === start.tick && note.pitch > start.pitch) ? note : start, null);
        this.ensureTickVisible(first?.tick ?? 0, true);
        this.scrollPitchIntoView(first?.pitch ?? Math.min(this.maxPitch, DEFAULT_MAX_PITCH), Boolean(first));
        this.scheduleViewportRender();
    }

    // An eraser stroke updates this set immediately and compacts the selection once on release.
    selectedKeySet() {
        if (this.selectedKeyIndexSource !== this.selectedNotes) {
            this.selectedKeyIndex = new Set(this.selectedNotes.map(note => this.noteKey(note.pitch, note.tick)));
            this.selectedKeyIndexSource = this.selectedNotes;
        }
        return this.selectedKeyIndex;
    }

    refreshCell(pitch, tick) {
        const key = this.noteKey(pitch, tick);
        const cell = this.visibleCellIndex.get(key);
        if (!cell) return;

        const note = this.getNote(pitch, tick);
        this.decorateNoteCell(cell, note, pitch, tick, this.selectedKeySet().has(key));
    }

    // Use the actual grid width, excluding the sticky keys and any native scrollbar.
    measureViewport() {
        const container = this.getGridContainer();
        const keys = document.getElementById('piano-keys');
        if (!container || !keys) return;
        const width = container.clientWidth - keys.offsetWidth;
        if (width <= 0) return;
        this.viewTicks = Math.max(1, Math.floor(width / this.tickWidth));
        this.clampVisibleTick();
        this.applyEditorCssMetrics();
    }

    resizeViewport() {
        const tick = this.lastHighlightedTick;
        const following = tick !== null && tick >= this.visibleTickStart && tick < this.visibleTickStart + this.viewTicks;
        this.measureViewport();
        if (following) this.ensureTickVisible(tick);
        this.scheduleViewportRender();
    }

    // Keep the full height for native scroll and hit testing. A few spare rows above and
    // below the viewport let us reuse the grid between scroll events on 10-octave songs.
    measureRows() {
        const container = this.getGridContainer();
        if (!container) return;
        const visible = Math.ceil((container.clientHeight - RULER_HEIGHT) / this.noteRowHeight) + 1;
        const chunk = GRID_ROW_OVERSCAN;
        this.rowCount = Math.min(this.maxPitch + 1, Math.max(1, visible) + 3 * chunk);
        const top = Math.floor(container.scrollTop / this.noteRowHeight / chunk) * chunk;
        this.firstRow = Math.max(0, Math.min(this.maxPitch + 1 - this.rowCount, top - chunk));
    }

    clampVisibleTick() {
        const maxStart = Math.max(0, this.maxTicks - this.viewTicks);
        this.visibleTickStart = Math.max(0, Math.min(Math.floor(this.visibleTickStart), maxStart));
        if (this.currentTick >= this.maxTicks) this.stopMusic();
    }

    setVisibleTickStart(nextStart) {
        const maxStart = Math.max(0, this.maxTicks - this.viewTicks);
        const clamped = this.normalizeInt(nextStart, this.visibleTickStart, 0, maxStart);
        if (clamped === this.visibleTickStart) return false;

        this.visibleTickStart = clamped;
        this.scheduleViewportRender();
        return true;
    }

    scheduleViewportRender() {
        if (this.viewportRenderQueued) return;
        this.viewportRenderQueued = true;
        requestAnimationFrame(() => {
            this.viewportRenderQueued = false;
            if (this.sessionExpired) return;
            this.renderTimeRuler();
            this.renderNoteGrid();
            this.updateTimelineControls();
            this.updatePlayCursor();
        });
    }

    renderInstrumentList() {
        const container = document.getElementById('instrument-list');
        if (!container) return;
        container.innerHTML = '';

        this.instruments.forEach(inst => {
            const item = document.createElement('button');
            item.type = 'button';
            item.className = 'instrument-item' + (inst.id === this.selectedInstrument ? ' selected' : '');
            item.dataset.id = inst.id;
            item.setAttribute('aria-pressed', String(inst.id === this.selectedInstrument));
            item.style.setProperty('--instrument-color', this.getInstrumentColor(inst.id));
            item.title = inst.customSound || inst.sound || inst.id;
            item.onclick = () => this.selectInstrument(inst.id);

            const block = document.createElement('span');
            block.className = `instrument-block nbs-sprite ${this.getInstrumentBlockClass(inst.id)} ${this.getInstrumentCssClass(inst.id)} ${this.getNbsInstrumentClass(inst.id)}`;
            block.setAttribute('aria-hidden', 'true');

            const label = document.createElement('span');
            label.className = 'instrument-label';
            label.textContent = inst.label || inst.id;

            item.append(block, label);
            container.appendChild(item);
        });
    }

    filterInstruments(query = '') {
        const term = query.trim().toLowerCase();
        let count = 0;
        document.querySelectorAll('.instrument-item').forEach(item => {
            const id = item.dataset.id;
            const search = [id, this.getInstrumentLabel(id), this.getInstrumentMaterial(id)].join(' ').toLowerCase();
            item.hidden = !search.includes(term);
            if (!item.hidden) count++;
        });
        const result = document.getElementById('instrument-count');
        if (result) result.textContent = String(count);
        const empty = document.querySelector('.empty-search');
        if (empty) empty.hidden = count !== 0;
    }

    selectInstrument(name) {
        this.selectedInstrument = name;
        document.querySelectorAll('.instrument-item').forEach(item => {
            item.classList.toggle('selected', item.dataset.id === name);
            item.setAttribute('aria-pressed', String(item.dataset.id === name));
        });
        this.updateLayerControls();
        this.togglePanel(null);
        document.getElementById('note-grid')?.focus({ preventScroll: true });
        this.showStatus('当前乐器为' + this.getInstrumentLabel(name));
    }

    togglePanel(id) {
        const previous = this.activePanel;
        this.activePanel = id === previous ? null : id;
        for (const name of ['instruments', 'properties']) {
            const open = this.activePanel === name;
            document.getElementById(name)?.classList.toggle('open', open);
            document.getElementById('btn-' + name)?.setAttribute('aria-expanded', String(open));
        }
        const shade = document.querySelector('.panel-shade');
        if (shade) shade.hidden = !this.activePanel;
        if (this.activePanel) {
            const panel = document.getElementById(this.activePanel);
            panel?.querySelector('.close-panel')?.focus({ preventScroll: true });
        } else if (previous) {
            document.getElementById('btn-' + previous)?.focus({ preventScroll: true });
        }
    }

    setTool(tool) {
        this.tool = tool;
        document.querySelectorAll('.tools [data-tool]').forEach(button => {
            button.setAttribute('aria-pressed', String(button.dataset.tool === tool));
        });
        const grid = document.getElementById('note-grid');
        grid.dataset.tool = tool;
        grid.focus({ preventScroll: true });
        this.showStatus({
            draw: '点按空白格绘制，拖动音符可移动',
            select: '拖出矩形框选音符，点按空白处取消选择',
            erase: '点按或拖动擦除音符'
        }[tool]);
    }

    renderEditor() {
        this.applyEditorCssMetrics();
        this.renderPianoKeys();
        this.measureViewport();
        this.renderTimeRuler();
        this.renderNoteGrid();
        this.updatePlayCursor();
    }

    applyEditorCssMetrics() {
        const root = document.documentElement;
        if (!root) return;
        root.style.setProperty('--visible-ticks', String(this.viewTicks));
        root.style.setProperty('--visible-pitches', String(this.maxPitch + 1));
        root.style.setProperty('--tick-width', this.tickWidth + 'px');
        root.style.setProperty('--note-row-height', this.noteRowHeight + 'px');
        const zoom = document.getElementById('btn-zoom-reset');
        if (zoom) zoom.textContent = Math.round(this.tickWidth / TICK_WIDTH * 100) + '%';
        const zoomOut = document.getElementById('btn-zoom-out');
        const zoomIn = document.getElementById('btn-zoom-in');
        if (zoomOut) zoomOut.disabled = this.tickWidth <= 16;
        if (zoomIn) zoomIn.disabled = this.tickWidth >= 80;
    }

    renderPianoKeys() {
        const container = document.getElementById('piano-keys');
        if (!container) return;
        container.innerHTML = '';

        for (let pitch = this.maxPitch; pitch >= 0; pitch--) {
            const key = document.createElement('div');
            key.className = 'piano-key ' + (this.isSharp(pitch) ? 'black' : 'white');
            key.textContent = this.getNoteName(pitch);
            key.title = `试听 ${this.getNoteName(pitch)}`;
            key.onclick = () => this.previewPitch(pitch);
            container.appendChild(key);
        }
    }

    isSharp(pitch) {
        return NOTE_NAMES[(MIDI_KEY_FOR_EDITOR_PITCH_ZERO + pitch) % 12].includes('#');
    }

    getNoteName(pitch) {
        const midiKey = MIDI_KEY_FOR_EDITOR_PITCH_ZERO + pitch;
        return NOTE_NAMES[midiKey % 12] + (Math.floor(midiKey / 12) - 1);
    }

    getInstrumentLabel(instrumentId) {
        return this.instrumentMap.get(instrumentId)?.label || instrumentId || 'Unknown';
    }

    getInstrumentMaterial(instrumentId) {
        const rawMaterial = this.instrumentMap.get(instrumentId)?.material
            || DEFAULT_INSTRUMENT_MATERIALS[instrumentId]
            || 'note_block';
        const normalized = String(rawMaterial)
            .trim()
            .toLowerCase()
            .replace(/[^a-z0-9]+/g, '_')
            .replace(/^_+|_+$/g, '');
        return normalized || 'note_block';
    }

    getInstrumentBlockClass(instrumentId) {
        return `block-${this.getInstrumentMaterial(instrumentId).replace(/_/g, '-')}`;
    }

    getInstrumentCssClass(instrumentId) {
        const normalized = String(instrumentId || 'harp')
            .toLowerCase()
            .replace(/[^a-z0-9]+/g, '-')
            .replace(/^-+|-+$/g, '');
        return `instrument-${normalized || 'harp'}`;
    }

    getNbsInstrumentAsset(instrumentId) {
        const normalized = String(instrumentId || '')
            .trim()
            .toUpperCase()
            .replace(/[^A-Z0-9]+/g, '_')
            .replace(/^_+|_+$/g, '');
        return NBS_INSTRUMENT_ASSETS[normalized] || 'custom';
    }

    getNbsInstrumentClass(instrumentId) {
        return `nbs-${this.getNbsInstrumentAsset(instrumentId)}`;
    }

    getNoteCellLabel(note, pitch) {
        if (!note) return '';
        return this.getNoteName(pitch).replace(/\d+$/, '');
    }

    getInstrumentColor(instrumentId) {
        return INSTRUMENT_COLORS[instrumentId] || this.colorFromString(instrumentId || 'note');
    }

    getInstrumentAccentColor(instrumentId) {
        return this.adjustColor(this.getInstrumentColor(instrumentId), -32);
    }

    colorFromString(value) {
        let hash = 0;
        for (let i = 0; i < value.length; i++) {
            hash = ((hash << 5) - hash) + value.charCodeAt(i);
            hash |= 0;
        }
        const hue = Math.abs(hash) % 360;
        return `hsl(${hue}, 58%, 58%)`;
    }

    adjustColor(color, amount) {
        if (!color.startsWith('#') || color.length !== 7) return color;
        const clamp = value => Math.max(0, Math.min(255, value));
        const red = clamp(parseInt(color.slice(1, 3), 16) + amount);
        const green = clamp(parseInt(color.slice(3, 5), 16) + amount);
        const blue = clamp(parseInt(color.slice(5, 7), 16) + amount);
        return `#${red.toString(16).padStart(2, '0')}${green.toString(16).padStart(2, '0')}${blue.toString(16).padStart(2, '0')}`;
    }

    getBeatTicks() {
        return Math.max(1, this.musicData?.beatSubdivision || this.settings.defaultBeatSubdivision || 4);
    }

    getMeasureTicks() {
        const beatTicks = this.getBeatTicks();
        const signature = this.musicData?.timeSignature || '4/4';
        // This value changes only when the time signature or subdivision changes.
        const key = signature + '@' + beatTicks;
        if (this.measureTicksKey !== key) {
            const beats = this.normalizeInt(signature.split('/')[0], 4, 1, 16);
            this.measureTicksValue = Math.max(1, beats * beatTicks);
            this.measureTicksKey = key;
        }
        return this.measureTicksValue;
    }

    async ensureAudio() {
        try {
            if (!this.audioContext || this.audioContext.state === 'closed') {
                this.audioContext = new (window.AudioContext || window.webkitAudioContext)();
                this.masterGain = this.audioContext.createGain();
                this.masterGain.gain.value = this.volume;
                this.masterGain.connect(this.audioContext.destination);
            }
            if (this.audioContext.state === 'suspended') await this.audioContext.resume();
            return true;
        } catch (error) {
            this.showStatus('浏览器无法播放音频，请检查声音权限');
            return false;
        }
    }

    async previewPitch(pitch) {
        const request = this.audioRequest;
        const instrument = this.selectedInstrument;
        if (!await this.ensureAudio() || request !== this.audioRequest || this.sessionExpired) return;
        this.playNote({ pitch, instruments: [instrument] });
        this.showStatus(this.getNoteName(pitch) + ' / ' + this.getInstrumentLabel(instrument));
    }

    renderTimeRuler() {
        const container = document.getElementById('time-ruler');
        if (!container) return;
        container.innerHTML = '';

        const visibleEnd = Math.min(this.maxTicks, this.visibleTickStart + this.viewTicks);
        const beatTicks = this.getBeatTicks();
        const measureTicks = this.getMeasureTicks();
        const labelTicks = Math.ceil((String(visibleEnd - 1).length * 7 + 6) / this.tickWidth);
        let nextLabel = this.visibleTickStart;
        for (let tick = this.visibleTickStart; tick < visibleEnd; tick++) {
            const marker = document.createElement('div');
            marker.className = 'time-marker';
            marker.dataset.tick = tick;
            if (tick === this.lastHighlightedTick) {
                marker.classList.add('playing');
            }
            if (tick % measureTicks === 0) {
                marker.classList.add('measure');
                const start = Math.min(tick, visibleEnd - labelTicks);
                if (start >= nextLabel) {
                    const label = document.createElement('span');
                    label.textContent = String(tick);
                    marker.classList.toggle('align-end', tick > start);
                    marker.appendChild(label);
                    nextLabel = start + labelTicks;
                }
            } else if (tick % beatTicks === 0) {
                marker.classList.add('beat');
                marker.textContent = '·';
            } else {
                marker.textContent = '';
            }
            marker.title = `定位到 Tick ${tick}`;
            container.appendChild(marker);
        }
    }

    renderNoteGrid() {
        const grid = document.getElementById('note-grid');
        if (!grid) return;
        this.measureRows();
        const columns = Math.min(this.viewTicks, this.maxTicks - this.visibleTickStart);
        const selected = this.selectedKeySet();
        const rows = grid.children;
        grid.style.paddingTop = this.firstRow * this.noteRowHeight + 'px';
        this.visibleCellIndex.clear();
        while (rows.length > this.rowCount) grid.lastChild.remove();

        // Keep existing buttons and their delegated handlers on scroll and zoom.
        for (let i = 0; i < this.rowCount; i++) {
            const pitch = this.maxPitch - this.firstRow - i;
            const row = rows[i] || document.createElement('div');
            row.className = this.isSharp(pitch) ? 'note-row sharp' : 'note-row';
            const cells = row.children;
            while (cells.length > columns) row.lastChild.remove();
            for (let col = 0; col < columns; col++) {
                const tick = this.visibleTickStart + col;
                const key = this.noteKey(pitch, tick);
                let cell = cells[col];
                if (!cell) {
                    cell = document.createElement('button');
                    cell.type = 'button';
                    cell.tabIndex = -1;
                    row.appendChild(cell);
                }
                this.visibleCellIndex.set(key, cell);
                this.decorateNoteCell(cell, this.noteIndex.get(key), pitch, tick, selected.has(key));
            }
            if (!rows[i]) grid.appendChild(row);
        }
        if (this.moveDrag?.moved) this.updateMovePreview(this.moveDrag);
        if (this.selectionDrag) this.updateSelectionBox();
    }

    // All cells, including reused ones, share these handlers.
    bindNoteGridEvents() {
        const grid = document.getElementById('note-grid');
        if (!grid || grid.dataset.delegated) return;
        grid.dataset.delegated = 'true';

        grid.addEventListener('pointerdown', event => {
            const cell = this.resolveCellFromEvent(event);
            if (!cell) return;
            this.handleCellPointerDown(event, cell.pitch, cell.tick);
        });
        // Real pointer gestures are fully handled above, including modifier clicks. Pointer
        // capture can retarget the follow-up click to the grid, so never carry a skip flag.
        grid.addEventListener('click', event => {
            if (event.detail !== 0) return;
            const cell = this.resolveCellFromEvent(event);
            if (!cell || this.sessionExpired) return;
            if (this.tool === 'erase') this.removeNote(cell.pitch, cell.tick);
            else if (this.tool === 'select' || this.getNote(cell.pitch, cell.tick) || this.isSelectionGesture(event)) {
                this.handleNoteSelectionClick(event, cell.pitch, cell.tick);
            } else this.addOrUpdateNote(cell.pitch, cell.tick);
        });
        grid.addEventListener('contextmenu', event => event.preventDefault());
        // A fast stroke is an edit, not a fling. Prevent the browser from swallowing the
        // first toolbar tap after it as a request to stop kinetic scrolling.
        grid.addEventListener('touchstart', event => {
            if (event.cancelable) event.preventDefault();
        }, { passive: false });
    }

    resolveCellFromEvent(event) {
        const cell = event.target?.closest?.('.note-cell');
        if (!cell) return null;
        if (this.viewportRenderQueued && event.type === 'pointerdown') {
            return this.getCellFromPointerCoordinates(event);
        }
        return { pitch: Number(cell.dataset.pitch), tick: Number(cell.dataset.tick) };
    }

    isSelectionGesture(event) {
        return this.isToggleSelectionGesture(event) || event.shiftKey;
    }

    isToggleSelectionGesture(event) {
        return event.ctrlKey || event.metaKey || event.altKey;
    }

    getCellFromPointerCoordinates(event) {
        const grid = document.getElementById('note-grid');
        const container = this.getGridContainer();
        if (!grid || !container) return null;

        const visibleEnd = Math.min(this.maxTicks, this.visibleTickStart + this.viewTicks);
        const visibleTicks = Math.max(0, visibleEnd - this.visibleTickStart);
        if (visibleTicks <= 0) return null;

        const containerRect = container.getBoundingClientRect();
        const withinHorizontalReach = event.clientX >= containerRect.left - DRAG_EDGE_SCROLL_ZONE
            && event.clientX <= containerRect.right + DRAG_EDGE_SCROLL_ZONE;
        const withinVerticalReach = event.clientY >= containerRect.top + RULER_HEIGHT - DRAG_EDGE_SCROLL_ZONE
            && event.clientY <= containerRect.bottom + DRAG_EDGE_SCROLL_ZONE;
        if (!withinHorizontalReach || !withinVerticalReach) return null;

        const rect = grid.getBoundingClientRect();
        const column = Math.max(0, Math.min(visibleTicks - 1, Math.floor((event.clientX - rect.left) * this.viewTicks / rect.width)));
        const row = Math.max(0, Math.min(this.maxPitch, Math.floor((event.clientY - rect.top) / this.noteRowHeight)));
        const pitch = this.maxPitch - row;
        const tick = this.visibleTickStart + column;
        return { cell: null, pitch, tick };
    }

    trackDragPointer(event) {
        this.dragPointerId = event.pointerId;
        this.dragCaptureTarget = event.currentTarget;
        if (this.dragCaptureTarget?.setPointerCapture) {
            try {
                this.dragCaptureTarget.setPointerCapture(event.pointerId);
            } catch (ignored) {
                // Some browsers can reject capture after the pointer already ended.
            }
        }
    }

    isActiveDragPointer(event) {
        return this.dragPointerId === null || event.pointerId === this.dragPointerId;
    }

    releaseDragPointer(event) {
        if (this.dragPointerId !== null && this.dragCaptureTarget?.releasePointerCapture) {
            try {
                this.dragCaptureTarget.releasePointerCapture(this.dragPointerId);
            } catch (ignored) {
                // Pointer capture may already be gone after a browser cancel.
            }
        }
        this.dragPointerId = null;
        this.dragCaptureTarget = null;
    }

    refreshSelectionClasses(previousSelection = null) {
        const selected = this.selectedKeySet();
        if (previousSelection && previousSelection.length + this.selectedNotes.length < this.visibleCellIndex.size) {
            for (const { pitch, tick } of previousSelection) {
                const key = this.noteKey(pitch, tick);
                if (!selected.has(key)) this.visibleCellIndex.get(key)?.classList.remove('selected');
            }
            for (const key of selected) this.visibleCellIndex.get(key)?.classList.add('selected');
            return;
        }
        for (const [key, cell] of this.visibleCellIndex) cell.classList.toggle('selected', selected.has(key));
    }

    selectSingleNote(pitch, tick) {
        const previous = this.selectedNotes;
        this.selectedNotes = [{ pitch, tick }];
        this.lastSelectedNote = { pitch, tick };
        this.refreshSelectionClasses(previous);
        this.updateSelectedNoteInfo();
        this.showStatus(this.getNoteName(pitch) + ' / Tick ' + tick);
    }

    decorateNoteCell(cell, note, pitch, tick, selected) {
        cell.className = 'note-cell';
        cell.dataset.pitch = pitch;
        cell.dataset.tick = tick;

        const beatTicks = this.getBeatTicks();
        const measureTicks = this.getMeasureTicks();
        if (tick % measureTicks === 0) {
            cell.classList.add('measure-line');
        } else if (tick % beatTicks === 0) {
            cell.classList.add('beat-line');
        }

        cell.style.removeProperty('--note-color');
        cell.style.removeProperty('--note-accent');
        delete cell.dataset.instrumentCount;
        delete cell.dataset.material;
        cell.textContent = '';

        if (note) {
            const primaryInstrument = note.instruments?.[0] || this.selectedInstrument;
            cell.classList.add('has-note');
            cell.dataset.material = this.getInstrumentMaterial(primaryInstrument);
            if ((note.instruments?.length || 0) > 1) {
                cell.classList.add('multi-note');
                cell.dataset.instrumentCount = String(note.instruments.length);
            }
            this.appendNoteSprite(cell, note, pitch);
        }

        if (selected) cell.classList.add('selected');

        const instrumentLabels = (note?.instruments || []).map(inst => this.getInstrumentLabel(inst)).join(', ');
        cell.title = note
            ? `${this.getNoteName(pitch)} / Tick ${tick} / ${instrumentLabels}`
            : `${this.getNoteName(pitch)} / Tick ${tick}`;
    }

    appendNoteSprite(target, note, pitch) {
        const instrument = note.instruments[0] || this.selectedInstrument;
        target.style.setProperty('--note-color', this.getInstrumentColor(instrument));
        target.style.setProperty('--note-accent', this.getInstrumentAccentColor(instrument));
        const block = document.createElement('span');
        block.className = ['note-block', 'nbs-sprite', this.getInstrumentBlockClass(instrument),
            this.getInstrumentCssClass(instrument), this.getNbsInstrumentClass(instrument)].join(' ');
        block.setAttribute('aria-hidden', 'true');
        const label = document.createElement('span');
        label.className = 'note-chip';
        label.textContent = this.getNoteCellLabel(note, pitch);
        target.append(block, label);
    }

    handleCellPointerDown(event, pitch, tick) {
        if (this.sessionExpired || this.dragPointerId !== null || event.isPrimary === false) return;
        if (event.button !== 0 && event.button !== 2) return;
        event.preventDefault();
        // Commit pending form changes and route subsequent arrow/delete keys to the roll.
        event.currentTarget.focus({ preventScroll: true });
        if (event.button === 0 && this.isSelectionGesture(event)) {
            this.handleNoteSelectionClick(event, pitch, tick);
            return;
        }

        const action = event.button === 2 ? 'erase' : this.tool;
        const note = this.getNote(pitch, tick);
        const selected = this.isSelectedNote(pitch, tick);
        this.trackDragPointer(event);
        if (action === 'select' && !selected) {
            this.dragAction = 'select';
            this.selectionDrag = { start: { pitch, tick }, end: { pitch, tick } };
            this.updateSelectionBox();
        } else if (action !== 'erase' && note) {
            if (!selected) this.selectSingleNote(pitch, tick);
            this.startMoveDrag(pitch, tick, selected);
        } else {
            this.dragAction = action;
            this.dragTouched.clear();
            this.lastDrawCell = null;
            this.applyDragAt(pitch, tick);
        }
    }

    handleGlobalPointerMove(event) {
        if ((!this.moveDrag && !this.dragAction) || !this.isActiveDragPointer(event)) return;
        if (event.buttons === 0) {
            this.endDrag(event);
            return;
        }
        const target = this.getCellFromPointerCoordinates(event);
        if (!target) {
            this.stopEdgeScroll();
            return;
        }
        event.preventDefault();
        this.autoScrollDuringDrag(event);
        this.updateDragTarget(target.pitch, target.tick);
    }

    updateDragTarget(pitch, tick) {
        if (this.selectionDrag) {
            this.selectionDrag.end = { pitch, tick };
            this.updateSelectionBox();
        } else if (this.moveDrag) {
            this.updateMoveDrag(pitch, tick);
        } else if (this.dragAction) {
            this.applyDragAt(pitch, tick);
        }
    }

    updateSelectionBox() {
        const box = document.getElementById('selection-box');
        if (!box) return;
        box.hidden = !this.selectionDrag;
        if (box.hidden) return;
        const { start, end } = this.selectionDrag;
        const left = Math.max(0, Math.min(start.tick, end.tick) - this.visibleTickStart);
        const right = Math.min(this.viewTicks, Math.max(start.tick, end.tick) + 1 - this.visibleTickStart);
        box.style.setProperty('--start', String(left));
        box.style.setProperty('--length', String(Math.max(0, right - left)));
        box.style.top = RULER_HEIGHT + (this.maxPitch - Math.max(start.pitch, end.pitch)) * this.noteRowHeight + 'px';
        box.style.height = (1 + Math.abs(start.pitch - end.pitch)) * this.noteRowHeight + 'px';
    }

    applyDragAt(pitch, tick) {
        // Fill gaps between sparse pointer events, including when the edge scrolls by several ticks.
        const last = this.lastDrawCell || { pitch, tick };
        const steps = Math.max(1, Math.abs(last.pitch - pitch), Math.abs(last.tick - tick));
        for (let i = 1; i <= steps; i++) {
            const row = Math.round(last.pitch + (pitch - last.pitch) * i / steps);
            const column = Math.round(last.tick + (tick - last.tick) * i / steps);
            const key = this.noteKey(row, column);
            if (this.dragTouched.has(key)) continue;
            const note = this.noteIndex.get(key);
            const erase = this.dragAction === 'erase';
            if (erase ? !note : note?.instruments.includes(this.selectedInstrument)) continue;
            if (!erase && !note && this.musicData.notes.length >= MAX_NOTES) {
                this.showStatus('作品已达到音符数量上限');
                break;
            }
            if (!this.dragTouched.size) this.saveStateForUndo();
            this.dragTouched.add(key);
            const options = { skipUndo: true, quiet: true };
            if (erase) this.removeNote(row, column, options);
            else this.addOrUpdateNote(row, column, options);
        }
        this.lastDrawCell = { pitch, tick };
    }

    endDrag(event = null, cancelled = false) {
        if (event && !this.isActiveDragPointer(event)) return;
        this.stopEdgeScroll();
        this.releaseDragPointer(event);
        if (this.moveDrag) {
            if (cancelled) {
                this.moveDrag = null;
                this.clearMovePreview();
            } else this.finishMoveDrag();
            return;
        }
        if (this.selectionDrag) {
            const { start, end } = this.selectionDrag;
            this.selectionDrag = null;
            this.updateSelectionBox();
            if (!cancelled) {
                const previous = this.selectedNotes;
                this.selectRange(start, end, false);
                this.refreshSelectionClasses(previous);
                this.updateSelectedNoteInfo();
            }
        } else if (this.dragTouched.size) {
            if (this.dragAction === 'erase') this.compactSelection();
            this.updateSelectedNoteInfo();
            this.showStatus('已更新 ' + this.dragTouched.size + ' 个音符');
        }
        this.dragAction = null;
        this.lastDrawCell = null;
        this.dragTouched.clear();
    }

    isSelectedNote(pitch, tick) {
        return this.selectedKeySet().has(this.noteKey(pitch, tick));
    }

    prepareMove() {
        const keys = this.selectedKeySet();
        const all = keys.size === this.noteIndex.size;
        const notes = all ? this.musicData.notes : this.selectedNotes
            .map(note => this.getNote(note.pitch, note.tick)).filter(Boolean);
        let minPitch = this.maxPitch, maxPitch = 0, minTick = this.maxTickLimit, maxTick = 0;
        for (const { pitch, tick } of notes) {
            minPitch = Math.min(minPitch, pitch);
            maxPitch = Math.max(maxPitch, pitch);
            minTick = Math.min(minTick, tick);
            maxTick = Math.max(maxTick, tick);
        }
        // For a large selection, test the inverse offset against the (smaller) set of
        // stationary notes. Moving the entire song then needs just the bounds check.
        let stationary = null;
        if (all) stationary = [];
        else if (notes.length > this.musicData.notes.length / 2) {
            stationary = this.musicData.notes.filter(note => !keys.has(this.noteKey(note.pitch, note.tick)));
        }
        return { keys, notes, stationary, minPitch, maxPitch, minTick, maxTick };
    }

    canMove(move, dp, dt) {
        if (!move.notes.length || move.minPitch + dp < 0 || move.maxPitch + dp > this.maxPitch
                || move.minTick + dt < 0 || move.maxTick + dt >= this.maxTickLimit) return false;
        if (move.stationary) {
            return !move.stationary.some(note => move.keys.has(this.noteKey(note.pitch - dp, note.tick - dt)));
        }
        return !move.notes.some(note => {
            const target = this.noteKey(note.pitch + dp, note.tick + dt);
            return this.noteIndex.has(target) && !move.keys.has(target);
        });
    }

    startMoveDrag(pitch, tick, wasSelected = true) {
        this.moveDrag = {
            ...this.prepareMove(), wasSelected, moved: false,
            originPitch: pitch, originTick: tick, lastPitch: pitch, lastTick: tick
        };
    }

    updateMoveDrag(pitch, tick) {
        if (!this.moveDrag || (pitch === this.moveDrag.lastPitch && tick === this.moveDrag.lastTick)) return;
        this.moveDrag.lastPitch = pitch;
        this.moveDrag.lastTick = tick;
        this.moveDrag.moved = true;
        this.updateMovePreview(this.moveDrag);
    }

    finishMoveDrag() {
        const move = this.moveDrag;
        this.moveDrag = null;
        this.stopEdgeScroll();
        this.clearMovePreview();
        if (!move.moved) {
            if (move.wasSelected) this.handleNoteSelectionClick({}, move.originPitch, move.originTick);
            return;
        }

        const deltaPitch = move.lastPitch - move.originPitch;
        const deltaTick = move.lastTick - move.originTick;
        if (deltaPitch === 0 && deltaTick === 0) return;

        if (!this.moveSelectedNotes(deltaPitch, deltaTick, move)) {
            this.showStatus('无法移动到该位置');
        }
    }

    moveSelectedNotes(deltaPitch, deltaTick, move = this.prepareMove()) {
        if (!this.canMove(move, deltaPitch, deltaTick)) return false;
        const movedNotes = move.notes.map(note => ({
            pitch: note.pitch + deltaPitch, tick: note.tick + deltaTick, instruments: [...note.instruments]
        }));
        this.saveStateForUndo();
        const remaining = move.stationary ?? this.musicData.notes.filter(
            note => !move.keys.has(this.noteKey(note.pitch, note.tick)));
        this.musicData.notes = remaining.concat(movedNotes);
        this.selectedNotes = movedNotes.map(note => ({ pitch: note.pitch, tick: note.tick }));
        this.lastSelectedNote = this.selectedNotes[this.selectedNotes.length - 1] || null;
        this.rebuildIndexes();
        this.ensureTimelineCapacity(this.getMaxNoteTick());
        this.clampVisibleTick();
        this.markDirty(true);
        this.renderTimeRuler();
        this.renderNoteGrid();
        this.updatePlayCursor();
        this.updateHeader();
        this.updateTimelineControls();
        this.updateSelectedNoteInfo();
        this.showStatus(`已移动 ${movedNotes.length} 个音符`);
        return true;
    }

    updateMovePreview(move) {
        const deltaPitch = move.lastPitch - move.originPitch;
        const deltaTick = move.lastTick - move.originTick;
        this.clearMovePreview();
        if (deltaPitch === 0 && deltaTick === 0) return;

        const invalid = !this.canMove(move, deltaPitch, deltaTick);
        // Look up the original note at each visible destination. No off-screen ghost
        // objects or per-frame copies of the selection, even when every note is selected.
        for (const [key, cell] of this.visibleCellIndex) {
            const source = move.keys.has(key);
            const pitch = Number(cell.dataset.pitch);
            const tick = Number(cell.dataset.tick);
            const origin = this.noteKey(pitch - deltaPitch, tick - deltaTick);
            const note = move.keys.has(origin) ? this.noteIndex.get(origin) : null;
            if (!source && !note) continue;
            this.movePreviewCells.push(cell);
            if (source) cell.classList.add('move-preview-source');
            if (invalid) cell.classList.add('move-preview-invalid');
            if (!note) continue;
            cell.classList.add('move-preview-target');
            const ghost = document.createElement('span');
            ghost.className = 'move-preview-ghost';
            this.appendNoteSprite(ghost, note, pitch);
            if (note.instruments.length > 1) {
                const count = document.createElement('span');
                count.className = 'move-preview-count';
                count.textContent = String(note.instruments.length);
                ghost.appendChild(count);
            }
            cell.appendChild(ghost);
            this.movePreviewGhosts.push(ghost);
        }
    }

    clearMovePreview() {
        for (const cell of this.movePreviewCells) {
            cell.classList.remove('move-preview-source', 'move-preview-target', 'move-preview-invalid');
        }
        for (const ghost of this.movePreviewGhosts) ghost.remove();
        this.movePreviewCells.length = 0;
        this.movePreviewGhosts.length = 0;
    }

    handleGridWheel(event) {
        if (this.sessionExpired) return;
        if (this.dragPointerId !== null) {
            event.preventDefault();
            return;
        }
        // Plain wheel uses native vertical scrolling. Shift+wheel pans the timeline.
        if (event.ctrlKey || event.metaKey) {
            event.preventDefault();
            const factor = event.deltaY < 0 ? 1.12 : 1 / 1.12;
            this.setGridZoom(factor, event);
            return;
        }
        const horizontalDelta = Math.abs(event.deltaX) > Math.abs(event.deltaY)
            ? event.deltaX
            : (event.shiftKey ? event.deltaY : 0);
        if (horizontalDelta === 0) return;

        event.preventDefault();
        const direction = horizontalDelta > 0 ? 1 : -1;
        const ticks = direction * Math.max(1, Math.round(Math.abs(horizontalDelta) / this.tickWidth));
        this.setVisibleTickStart(this.visibleTickStart + ticks);
    }

    setGridZoom(factor, pointer = null) {
        if (this.zoomAccumulator === null) {
            this.zoomAccumulator = 1;
            requestAnimationFrame(() => {
                this.applyZoom(this.zoomAccumulator, this.zoomAnchor);
                this.zoomAccumulator = null;
                this.zoomAnchor = null;
            });
        }
        this.zoomAccumulator *= factor;
        this.zoomAnchor = pointer;
    }

    applyZoom(factor, pointer = null) {
        const width = Math.round(Math.max(16, Math.min(80, this.tickWidth * factor)));
        if (width === this.tickWidth) return;
        const container = this.getGridContainer();
        const grid = document.getElementById('note-grid');
        if (!container || !grid) return;
        const rect = grid.getBoundingClientRect();
        const top = container.getBoundingClientRect().top + RULER_HEIGHT;
        const height = container.clientHeight - RULER_HEIGHT;
        const x = pointer ? Math.max(0, Math.min(1, (pointer.clientX - rect.left) / rect.width)) : 0.5;
        const y = pointer ? Math.max(0, Math.min(height, pointer.clientY - top)) : height / 2;
        const anchorTick = this.visibleTickStart + Math.floor(x * this.viewTicks);
        const anchorRow = (container.scrollTop + y) / this.noteRowHeight;

        this.tickWidth = width;
        this.noteRowHeight = Math.min(width, 64);
        this.applyEditorCssMetrics();
        this.measureViewport();
        this.visibleTickStart = anchorTick - Math.floor(x * this.viewTicks);
        this.clampVisibleTick();
        this.setVerticalScrollTop(anchorRow * this.noteRowHeight - y);
        this.renderTimeRuler();
        this.renderNoteGrid();
        this.updateTimelineControls();
        this.updatePlayCursor();
    }

    autoScrollDuringDrag(event) {
        if (!this.isActiveDragPointer(event)) {
            this.stopEdgeScroll();
            return;
        }
        const container = this.getGridContainer();
        if (!container) return;

        const rect = container.getBoundingClientRect();
        const left = document.getElementById('note-grid').getBoundingClientRect().left;
        const top = rect.top + RULER_HEIGHT;
        const zone = Math.min(DRAG_EDGE_SCROLL_ZONE, (rect.right - left) / 5, (rect.bottom - top) / 5);
        if (zone <= 0) return;
        let tickDelta = 0;
        let rowDelta = 0;

        if (event.clientX > rect.right - zone) {
            const strength = (event.clientX - (rect.right - zone)) / zone;
            tickDelta = Math.ceil(Math.min(1, Math.max(0, strength)) * DRAG_EDGE_SCROLL_MAX_TICKS);
        } else if (event.clientX < left + zone) {
            const strength = ((left + zone) - event.clientX) / zone;
            tickDelta = -Math.ceil(Math.min(1, Math.max(0, strength)) * DRAG_EDGE_SCROLL_MAX_TICKS);
        }

        if (event.clientY > rect.bottom - zone) {
            const strength = (event.clientY - (rect.bottom - zone)) / zone;
            rowDelta = Math.ceil(Math.min(1, Math.max(0, strength)) * DRAG_EDGE_SCROLL_MAX_ROWS);
        } else if (event.clientY < top + zone) {
            const strength = ((top + zone) - event.clientY) / zone;
            rowDelta = -Math.ceil(Math.min(1, Math.max(0, strength)) * DRAG_EDGE_SCROLL_MAX_ROWS);
        }

        if (tickDelta !== 0 || rowDelta !== 0) {
            this.startEdgeScroll(event, tickDelta, rowDelta);
        } else {
            this.stopEdgeScroll();
        }
    }

    startEdgeScroll(event, tickDelta, rowDelta) {
        this.edgeScrollPointer = {
            pointerId: event.pointerId,
            clientX: event.clientX,
            clientY: event.clientY
        };
        this.edgeScrollDelta = { tick: tickDelta, row: rowDelta };
        if (this.edgeScrollFrame) return;

        this.edgeScrollLastAt = performance.now();
        const step = timestamp => {
            if (!this.moveDrag && !this.dragAction) {
                this.stopEdgeScroll();
                return;
            }
            if (!this.edgeScrollPointer) {
                this.edgeScrollFrame = null;
                return;
            }
            if (!this.edgeScrollLastAt || timestamp - this.edgeScrollLastAt >= DRAG_EDGE_SCROLL_INTERVAL) {
                this.edgeScrollLastAt = timestamp;
                const container = this.getGridContainer();
                if (container) {
                    if (this.edgeScrollDelta.tick !== 0) {
                        this.setVisibleTickStart(this.visibleTickStart + this.edgeScrollDelta.tick);
                    }
                    if (this.edgeScrollDelta.row !== 0) {
                        this.setVerticalScrollTop(container.scrollTop + this.edgeScrollDelta.row * this.noteRowHeight);
                    }
                    const target = this.getCellFromPointerCoordinates(this.edgeScrollPointer);
                    if (target) this.updateDragTarget(target.pitch, target.tick);
                }
            }
            this.edgeScrollFrame = requestAnimationFrame(step);
        };
        this.edgeScrollFrame = requestAnimationFrame(step);
    }

    stopEdgeScroll() {
        if (this.edgeScrollFrame) {
            cancelAnimationFrame(this.edgeScrollFrame);
        }
        this.edgeScrollFrame = null;
        this.edgeScrollPointer = null;
        this.edgeScrollDelta = { tick: 0, row: 0 };
        this.edgeScrollLastAt = 0;
    }

    addOrUpdateNote(pitch, tick, options = {}) {
        if (tick < 0 || pitch < 0 || tick >= this.maxTickLimit || pitch > this.maxPitch) {
            if (!options.quiet) this.showStatus('超出可编辑范围');
            return;
        }
        const existing = this.getNote(pitch, tick);
        if (!existing && this.musicData.notes.length >= MAX_NOTES) {
            this.showStatus('作品已达到音符数量上限');
            return;
        }
        this.ensureTimelineCapacity(tick);
        if (existing) {
            if (existing.instruments.includes(this.selectedInstrument)) {
                if (!options.quiet) this.selectSingleNote(pitch, tick);
                return;
            }
            if (!options.skipUndo) this.saveStateForUndo();
            existing.instruments.push(this.selectedInstrument);
            this.markDirty(true);
            this.refreshCell(pitch, tick);
            if (!options.quiet) {
                this.updateSelectedNoteInfo();
                this.showStatus('已添加乐器');
            }
            return;
        }

        const note = {
            pitch,
            tick,
            instruments: [this.selectedInstrument]
        };

        if (!options.skipUndo) this.saveStateForUndo();
        this.musicData.notes.push(note);
        this.lastNoteTick = Math.max(this.lastNoteTick, tick);
        this.noteIndex.set(this.noteKey(pitch, tick), note);
        if (!this.notesByTick.has(tick)) {
            this.notesByTick.set(tick, []);
        }
        this.notesByTick.get(tick).push(note);
        this.markDirty(true);
        this.refreshCell(pitch, tick);
        this.updateHeader();
        if (!options.quiet) this.showStatus(`已添加 ${this.getNoteName(pitch)} / ${tick}`);
    }

    removeNote(pitch, tick, options = {}) {
        const key = this.noteKey(pitch, tick);
        if (!this.noteIndex.has(key)) return;

        if (!options.skipUndo) this.saveStateForUndo();
        const removed = this.noteIndex.get(key);
        const noteIndex = removed ? this.musicData.notes.indexOf(removed) : -1;
        if (noteIndex >= 0) {
            this.musicData.notes.splice(noteIndex, 1);
        }
        this.noteIndex.delete(key);
        this.selectedKeySet().delete(key);
        const tickNotes = this.notesByTick.get(tick);
        if (tickNotes) {
            const tickNoteIndex = tickNotes.findIndex(note => note.pitch === pitch && note.tick === tick);
            if (tickNoteIndex >= 0) {
                tickNotes.splice(tickNoteIndex, 1);
            }
            if (tickNotes.length === 0) {
                this.notesByTick.delete(tick);
                if (tick === this.lastNoteTick) {
                    this.lastNoteTick = this.musicData.notes.reduce((max, note) => Math.max(max, note.tick), 0);
                }
            }
        }
        this.markDirty(true);
        this.refreshCell(pitch, tick);
        this.updateHeader();
        if (!options.quiet) {
            this.compactSelection();
            this.updateSelectedNoteInfo();
            this.showStatus(`已删除 ${this.getNoteName(pitch)} / ${tick}`);
        }
    }

    compactSelection() {
        const selected = this.selectedKeySet();
        if (selected.size === this.selectedNotes.length) return;
        this.selectedNotes = this.selectedNotes.filter(note => selected.has(this.noteKey(note.pitch, note.tick)));
        this.selectedKeyIndexSource = this.selectedNotes;
        this.lastSelectedNote = this.selectedNotes.at(-1) || null;
    }

    handleNoteSelectionClick(event, pitch, tick) {
        if (event.shiftKey && this.lastSelectedNote) {
            const previous = this.selectedNotes;
            this.selectRange(this.lastSelectedNote, { pitch, tick }, this.isToggleSelectionGesture(event));
            this.refreshSelectionClasses(previous);
            this.updateSelectedNoteInfo();
        } else if (!this.getNote(pitch, tick)) {
            this.showStatus('该位置没有音符');
        } else if (this.isToggleSelectionGesture(event)) {
            this.toggleNoteSelection(pitch, tick);
        } else if (this.selectedNotes.length === 1 && this.isSelectedNote(pitch, tick)) {
            this.clearSelection();
        } else {
            this.selectSingleNote(pitch, tick);
        }
    }

    toggleNoteSelection(pitch, tick) {
        const previous = this.selectedNotes;
        this.selectedNotes = this.isSelectedNote(pitch, tick)
            ? previous.filter(note => note.pitch !== pitch || note.tick !== tick)
            : [...previous, { pitch, tick }];
        this.lastSelectedNote = this.selectedNotes.at(-1) || null;
        this.refreshSelectionClasses(previous);
        this.updateSelectedNoteInfo();
    }

    selectRange(start, end, keepExisting) {
        const minPitch = Math.min(start.pitch, end.pitch);
        const maxPitch = Math.max(start.pitch, end.pitch);
        const minTick = Math.min(start.tick, end.tick);
        const maxTick = Math.max(start.tick, end.tick);
        const next = keepExisting
            ? new Map(this.selectedNotes.map(note => [this.noteKey(note.pitch, note.tick), note]))
            : new Map();

        for (const note of this.musicData.notes) {
            if (note.pitch < minPitch || note.pitch > maxPitch || note.tick < minTick || note.tick > maxTick) {
                continue;
            }
            next.set(this.noteKey(note.pitch, note.tick), { pitch: note.pitch, tick: note.tick });
        }

        this.selectedNotes = Array.from(next.values());
        this.lastSelectedNote = this.selectedNotes.length ? { pitch: end.pitch, tick: end.tick } : null;
        this.showStatus(`已选中 ${this.selectedNotes.length} 个音符`);
    }

    changeSelectionInstrument(action) {
        const changes = [];
        for (const { pitch, tick } of this.selectedNotes) {
            const note = this.getNote(pitch, tick);
            if (!note) continue;
            const layers = note.instruments;
            const id = this.selectedInstrument;
            const has = layers.includes(id);
            if (action === 'replace' && (!has || layers.length > 1)) {
                changes.push([note, [id]]);
            } else if (action === 'add' && !has) {
                changes.push([note, [...layers, id]]);
            } else if (action === 'remove' && has && layers.length > 1) {
                changes.push([note, layers.filter(layer => layer !== id)]);
            }
        }
        if (!changes.length) return;
        this.saveStateForUndo();
        for (const [note, instruments] of changes) {
            note.instruments = instruments;
            this.refreshCell(note.pitch, note.tick);
        }
        this.markDirty(true);
        this.updateSelectedNoteInfo();
        this.showStatus('已更新 ' + changes.length + ' 个音符的乐器');
    }

    updateLayerControls() {
        const label = this.getInstrumentLabel(this.selectedInstrument);
        const active = document.getElementById('active-instrument');
        if (active) active.textContent = label;
        const count = document.getElementById('selection-count');
        if (count) count.textContent = String(this.selectedNotes.length);
        const panel = document.getElementById('btn-properties');
        if (panel) {
            panel.classList.toggle('has-selection', this.selectedNotes.length > 0);
            panel.querySelector('span').textContent = this.selectedNotes.length ? '选区 ' + this.selectedNotes.length : '属性';
        }
        const controls = document.getElementById('layer-controls');
        if (!controls) return;
        controls.hidden = !this.selectedNotes.length;
        if (controls.hidden) return;
        document.getElementById('layer-instrument').textContent = label;
        let add = false;
        let remove = false;
        let replace = false;
        for (const { pitch, tick } of this.selectedNotes) {
            const layers = this.getNote(pitch, tick)?.instruments;
            if (!layers) continue;
            const has = layers.includes(this.selectedInstrument);
            add ||= !has;
            remove ||= has && layers.length > 1;
            replace ||= !has || layers.length > 1;
            if (add && remove && replace) break;
        }
        document.getElementById('btn-add-layer').disabled = !add;
        document.getElementById('btn-remove-layer').disabled = !remove;
        document.getElementById('btn-replace-layer').disabled = !replace;
    }

    updateSelectedNoteInfo() {
        this.updateEditControls();
        this.updateLayerControls();
        const container = document.getElementById('selected-note-info');
        if (!container) return;
        container.innerHTML = '';

        if (this.selectedNotes.length === 0) {
            const empty = document.createElement('p');
            empty.textContent = '未选中音符';
            const hint = document.createElement('p');
            hint.className = 'selection-hint';
            hint.textContent = '点按音符或使用框选工具，可批量移动和更换乐器。';
            container.append(empty, hint);
            return;
        }

        if (this.selectedNotes.length === 1) {
            const selected = this.selectedNotes[0];
            const note = this.getNote(selected.pitch, selected.tick);
            const pitch = document.createElement('p');
            pitch.textContent = `音高: ${this.getNoteName(selected.pitch)}`;
            const tick = document.createElement('p');
            tick.textContent = `Tick: ${selected.tick}`;
            const instruments = document.createElement('p');
            instruments.textContent = `乐器: ${(note?.instruments || []).map(inst => this.getInstrumentLabel(inst)).join(', ')}`;
            const hint = document.createElement('p');
            hint.className = 'selection-hint';
            hint.textContent = '拖动或用方向键移动，Shift 点按可选取范围。';
            container.append(pitch, tick, instruments, hint);
            return;
        }

        const count = document.createElement('p');
        count.textContent = `已选中 ${this.selectedNotes.length} 个音符`;
        const hint = document.createElement('p');
        hint.className = 'selection-hint';
        hint.textContent = '拖动选中音符或使用方向键可移动整组选区。';
        container.append(count, hint);
    }

    updateHeader() {
        const musicName = document.getElementById('music-name');
        const noteCount = document.getElementById('note-count');
        const maxTicks = document.getElementById('max-ticks');
        if (musicName) {
            musicName.textContent = this.musicData?.title || 'Untitled';
            musicName.title = musicName.textContent;
        }
        if (noteCount) noteCount.textContent = this.musicData.notes.length + ' 音符';
        if (maxTicks) maxTicks.textContent = String(this.maxTickLimit);

        const fields = {
            'title-input': this.musicData.title,
            'bpm-input': this.musicData.tempo,
            'subdivision-input': this.musicData.beatSubdivision,
            'time-signature-input': this.musicData.timeSignature,
            'description-input': this.musicData.description || ''
        };
        for (const [id, value] of Object.entries(fields)) {
            const field = document.getElementById(id);
            if (field && field !== document.activeElement && field.value !== String(value)) field.value = value;
        }
        this.updatePlaybackControls();
        this.updateSaveState();
    }

    updatePropertyLimits() {
        const bpmInput = document.getElementById('bpm-input');
        if (bpmInput) {
            bpmInput.min = String(this.settings.minBpm);
            bpmInput.max = String(this.settings.maxBpm);
        }

        const timeSignatureInput = document.getElementById('time-signature-input');
        if (timeSignatureInput) {
            timeSignatureInput.innerHTML = '';
            this.settings.timeSignatures.forEach(value => {
                const option = document.createElement('option');
                option.value = value;
                option.textContent = value;
                timeSignatureInput.appendChild(option);
            });
        }
    }

    updateTimelineControls() {
        const scrollInput = document.getElementById('scroll-horizontal');
        if (scrollInput) {
            const maxStart = Math.max(0, this.maxTicks - this.viewTicks);
            scrollInput.min = '0';
            scrollInput.max = String(maxStart);
            scrollInput.step = '1';
            scrollInput.value = String(this.visibleTickStart);
            scrollInput.disabled = maxStart <= 0;
        }
        const range = document.getElementById('visible-range');
        const last = Math.min(this.maxTicks, this.visibleTickStart + this.viewTicks) - 1;
        if (range) range.textContent = 'Tick ' + this.visibleTickStart + ' – ' + last;
        this.updateVerticalScrollControl();
    }

    updateVerticalScrollControl() {
        const scrollInput = document.getElementById('scroll-vertical');
        const container = this.getGridContainer();
        if (!scrollInput || !container) return;

        const maxScrollTop = Math.max(0, container.scrollHeight - container.clientHeight);
        scrollInput.min = '0';
        scrollInput.max = String(Math.ceil(maxScrollTop));
        scrollInput.step = '1';
        scrollInput.value = String(Math.round(Math.min(container.scrollTop, maxScrollTop)));
        scrollInput.disabled = maxScrollTop <= 0;
    }

    setVerticalScrollTop(nextTop) {
        const container = this.getGridContainer();
        if (!container) return false;

        const maxScrollTop = Math.max(0, container.scrollHeight - container.clientHeight);
        const clamped = Math.max(0, Math.min(Number(nextTop) || 0, maxScrollTop));
        if (Math.round(container.scrollTop) === Math.round(clamped)) {
            this.updateVerticalScrollControl();
            return false;
        }
        container.scrollTop = clamped;
        this.updateVerticalScrollControl();
        return true;
    }

    updateTickPosition() {
        const field = document.getElementById('tick-input');
        if (field) {
            field.max = String(this.maxTickLimit - 1);
            if (field !== document.activeElement) field.value = String(this.currentTick);
        } else {
            const label = document.getElementById('tick-display');
            if (label) label.textContent = 'Tick ' + this.currentTick;
        }
    }

    updatePlaybackControls() {
        const play = document.getElementById('btn-play');
        if (play) {
            const text = this.isPlaying ? '暂停' : this.isPaused ? '继续' : '播放';
            play.classList.toggle('playing', this.isPlaying);
            play.setAttribute('aria-label', text);
            const label = play.querySelector('span') || play;
            if (label.textContent !== text) label.textContent = text;
        }
        this.updateTickPosition();
        const playhead = document.getElementById('playhead-slider');
        if (playhead) {
            playhead.max = String(this.getMaxNoteTick());
            playhead.disabled = this.sessionExpired || !this.getMaxNoteTick();
            playhead.value = String(this.currentTick);
        }

        const volumeSlider = document.getElementById('volume-slider');
        const volumeValue = document.getElementById('volume-value');
        if (volumeSlider && document.activeElement !== volumeSlider) {
            volumeSlider.value = String(Math.round(this.volume * 100));
        }
        if (volumeValue) volumeValue.textContent = `${Math.round(this.volume * 100)}%`;

        const speedSlider = document.getElementById('speed-slider');
        const speedValue = document.getElementById('speed-value');
        if (speedSlider && document.activeElement !== speedSlider) {
            speedSlider.value = String(Math.round(this.playbackSpeed * 100));
        }
        if (speedValue) speedValue.textContent = this.playbackSpeed + '×';
    }

    restartPlaybackAtCurrentTick() {
        clearTimeout(this.playTimer);
        const duration = 60000 / (this.musicData.tempo * this.getBeatTicks() * this.playbackSpeed);
        let deadline = performance.now() + duration;
        const advance = () => {
            if (!this.isPlaying) return;
            if (this.currentTick >= this.getMaxNoteTick()) {
                this.stopMusic(true);
                return;
            }
            this.playTick(++this.currentTick);
            // Account for render time without replaying a backlog after a suspended tab.
            deadline += duration;
            const now = performance.now();
            if (now - deadline > 4 * duration) deadline = now + duration;
            this.playTimer = setTimeout(advance, Math.max(0, deadline - now));
        };
        this.playTimer = setTimeout(advance, duration);
    }

    updateEditControls() {
        const selected = this.selectedNotes.length > 0;
        const enabled = {
            undo: this.undoStack.length, redo: this.redoStack.length,
            copy: selected, delete: selected, paste: this.clipboard.length,
            clear: this.musicData?.notes.length,
            import: !this.saveInFlight && !this.importInFlight,
            play: this.isPlaying || this.musicData?.notes.length,
            stop: this.isPlaying || this.lastHighlightedTick !== null
        };
        for (const [id, available] of Object.entries(enabled)) {
            const button = document.getElementById('btn-' + id);
            if (button) button.disabled = !available || this.sessionExpired;
        }
    }

    updateSaveState() {
        this.updateEditControls();
        const modal = document.getElementById('import-modal');
        modal?.querySelectorAll('input, button').forEach(control => {
            control.disabled = this.importInFlight || this.sessionExpired;
        });
        const saveState = document.getElementById('save-state');
        const saveButton = document.getElementById('btn-save');
        if (saveState) {
            saveState.textContent = this.saveConflict ? '版本冲突' : this.saveInFlight ? '保存中'
                : !this.serverRevision ? '加载中' : this.dirty ? '未保存' : '已保存';
            saveState.classList.toggle('dirty', this.dirty);
        }
        if (saveButton) {
            saveButton.disabled = (!this.serverRevision && !this.saveConflict) || this.saveInFlight || this.importInFlight || this.sessionExpired;
        }
    }

    setupWorkspaceControls() {
        const bind = (id, handler) => document.getElementById(id)?.addEventListener('click', handler);
        const search = document.getElementById('instrument-search');
        if (search) search.oninput = () => this.filterInstruments(search.value);
        this.filterInstruments();
        for (const id of ['instruments', 'properties']) bind('btn-' + id, () => this.togglePanel(id));
        document.querySelectorAll('.close-panel, .panel-shade').forEach(el => {
            el.onclick = () => this.togglePanel(null);
        });
        window.matchMedia('(max-width: 940px)').addEventListener('change', () => this.togglePanel(null));
        for (const tool of ['draw', 'select', 'erase']) bind('btn-' + tool, () => this.setTool(tool));
        for (const action of ['replace', 'add', 'remove']) {
            bind('btn-' + action + '-layer', () => this.changeSelectionInstrument(action));
        }
        bind('btn-zoom-out', () => this.setGridZoom(1 / 1.2));
        bind('btn-zoom-in', () => this.setGridZoom(1.2));
        bind('btn-zoom-reset', () => this.setGridZoom(TICK_WIDTH / this.tickWidth));
        bind('btn-focus', () => this.focusViewportOnContent());
        bind('btn-download', () => this.downloadDraft());
        bind('import-backup', () => this.downloadDraft());
        const help = document.getElementById('help-dialog');
        bind('btn-help', () => help.showModal());
        bind('close-help', () => help.close());
        document.getElementById('time-ruler').onclick = event => {
            const marker = event.target.closest('.time-marker');
            if (!marker) return;
            this.seekToTick(Number(marker.dataset.tick), false);
            document.getElementById('note-grid').focus({ preventScroll: true });
        };
    }

    setupPropertyInputs() {
        const bind = (id, key, normalize, live = false) => {
            const field = document.getElementById(id);
            let editing = false;
            const commit = event => {
                if (event.isComposing || this.sessionExpired) return;
                const previous = this.musicData[key];
                const next = normalize(field.value, previous);
                if (event.type === 'change') field.value = String(next);
                if (next === previous) return;
                // One undo entry per text edit, even when a draft/save happens before blur.
                if (!editing) this.saveStateForUndo();
                editing = event.type === 'input';
                this.musicData[key] = next;
                this.markDirty(true, false);
                if (key === 'timeSignature' || key === 'beatSubdivision') this.scheduleViewportRender();
                if (this.isPlaying && (key === 'tempo' || key === 'beatSubdivision')) this.restartPlaybackAtCurrentTick();
                this.updateHeader();
            };
            if (live) field.oninput = commit;
            field.onchange = commit;
            field.onblur = () => {
                editing = false;
                field.value = String(this.musicData[key]);
            };
        };
        bind('title-input', 'title', (value, previous) => value.trim() || previous, true);
        bind('description-input', 'description', value => value.slice(0, 1000), true);
        bind('bpm-input', 'tempo', (value, previous) =>
            this.normalizeInt(value, previous, this.settings.minBpm, this.settings.maxBpm));
        bind('subdivision-input', 'beatSubdivision', (value, previous) => this.normalizeInt(value, previous, 1, 16));
        bind('time-signature-input', 'timeSignature', (value, previous) =>
            this.settings.timeSignatures.includes(value) ? value : previous);
    }

    setupEventListeners() {
        this.setupWorkspaceControls();
        document.getElementById('btn-save').onclick = () => this.saveMusic();
        document.getElementById('btn-play').onclick = () => this.togglePlayback();
        document.getElementById('btn-stop').onclick = () => this.stopMusic();
        document.getElementById('btn-copy').onclick = () => this.copyNotes();
        document.getElementById('btn-paste').onclick = () => this.pasteNotes();
        document.getElementById('btn-delete').onclick = () => this.deleteSelectedNotes();
        document.getElementById('btn-clear').onclick = () => this.clearAllNotes();
        document.getElementById('btn-undo').onclick = () => this.undo();
        document.getElementById('btn-redo').onclick = () => this.redo();
        document.getElementById('btn-import').onclick = () => this.openImportDialog();

        const position = document.getElementById('tick-input');
        if (position) {
            position.onchange = () => {
                const tick = this.normalizeInt(position.value, this.currentTick, 0, this.maxTickLimit - 1);
                this.ensureTimelineCapacity(tick);
                this.seekToTick(tick);
                position.value = String(tick);
            };
            position.onkeydown = event => {
                if (event.isComposing) return;
                if (event.key === 'Escape') position.value = String(this.currentTick);
                if (event.key === 'Enter' || event.key === 'Escape') {
                    event.preventDefault();
                    position.blur();
                    document.getElementById('note-grid').focus({ preventScroll: true });
                }
            };
        }
        const playhead = document.getElementById('playhead-slider');
        if (playhead) {
            playhead.oninput = event => {
                const nextTick = this.normalizeInt(event.target.value, 0, 0, Number(playhead.max));
                this.seekToTick(nextTick);
            };
        }

        const volumeSlider = document.getElementById('volume-slider');
        if (volumeSlider) {
            volumeSlider.oninput = event => {
                this.volume = this.normalizeInt(event.target.value, 70, 0, 100) / 100;
                if (this.masterGain) this.masterGain.gain.value = this.volume;
                this.updatePlaybackControls();
            };
        }

        const speedSlider = document.getElementById('speed-slider');
        if (speedSlider) {
            speedSlider.oninput = event => {
                this.playbackSpeed = this.normalizeInt(event.target.value, 100, 25, 200) / 100;
                this.updatePlaybackControls();
                if (this.isPlaying) {
                    this.restartPlaybackAtCurrentTick();
                }
            };
        }

        this.setupPropertyInputs();
        document.addEventListener('keydown', event => this.handleKeyDown(event));

        const scrollInput = document.getElementById('scroll-horizontal');
        scrollInput.oninput = event => {
            this.setVisibleTickStart(event.target.value);
        };

        const verticalScrollInput = document.getElementById('scroll-vertical');
        verticalScrollInput.oninput = event => {
            this.setVerticalScrollTop(event.target.value);
        };

        const gridContainer = this.getGridContainer();
        gridContainer.onwheel = event => this.handleGridWheel(event);
        gridContainer.onscroll = () => {
            this.updateVerticalScrollControl();
            const previous = this.firstRow;
            this.measureRows();
            if (previous !== this.firstRow) this.scheduleViewportRender();
        };
        if (typeof ResizeObserver !== 'undefined') {
            this.resizeObserver = new ResizeObserver(() => this.resizeViewport());
            this.resizeObserver.observe(gridContainer);
        } else {
            window.addEventListener('resize', () => this.resizeViewport());
        }
        this.bindNoteGridEvents();

        window.addEventListener('pointermove', event => this.handleGlobalPointerMove(event));
        window.addEventListener('pointerup', event => this.endDrag(event));
        window.addEventListener('pointercancel', event => this.endDrag(event, true));
        window.addEventListener('blur', () => this.endDrag(null, true));

        const importModal = document.getElementById('import-modal');
        importModal.addEventListener('cancel', event => {
            event.preventDefault();
            if (!this.importInFlight) this.closeImportDialog();
        });
        document.getElementById('import-cancel').onclick = () => this.closeImportDialog();
        document.getElementById('import-confirm').onclick = () => this.importMusic();
        document.getElementById('import-path-input').onkeydown = event => {
            if (event.key === 'Enter' && !event.isComposing && event.keyCode !== 229) {
                event.preventDefault();
                this.importMusic();
            }
        };

        window.addEventListener('beforeunload', event => {
            if (this.sessionExpired) return;
            if (!this.dirty) return;
            this.saveToLocalStorage(true);
            event.preventDefault();
            event.returnValue = '';
        });
    }

    handleKeyDown(event) {
        if (event.defaultPrevented || event.isComposing || event.keyCode === 229 || this.sessionExpired) return;
        if (document.querySelector('#help-dialog[open], .revision-conflict-dialog, .restore-draft-dialog')) return;
        const importDialog = document.querySelector('#import-modal:not(.hidden), .import-warnings-dialog');
        if (importDialog) {
            if (event.key === 'Escape' && !this.importInFlight) {
                if (importDialog.id === 'import-modal') this.closeImportDialog();
                else importDialog.remove();
                document.getElementById('btn-import')?.focus();
            }
            return;
        }
        if (this.dragPointerId !== null) {
            if (event.key === 'Escape') this.endDrag(null, true);
            return;
        }
        if (event.key === 'Escape' && this.activePanel) {
            this.togglePanel(null);
            return;
        }

        const modifier = event.ctrlKey || event.metaKey;
        const key = event.key.toLowerCase();
        const field = event.target?.closest?.('input, textarea, select, [contenteditable]') || event.target?.isContentEditable;
        if (modifier && key === 's') {
            event.preventDefault();
            if (field) event.target.blur();
            if (!event.repeat) this.saveMusic();
            return;
        }
        // Leave native editing, IME, clipboard, undo and slider navigation alone.
        if (field || event.altKey) return;
        if (this.handleSelectionMoveShortcut(event)) return;
        if (modifier) {
            switch (key) {
                case 'a': this.selectAllNotes(); break;
                case 'c': this.copyNotes(); break;
                case 'v': this.pasteNotes(); break;
                case 'z': event.shiftKey ? this.redo() : this.undo(); break;
                case 'y': this.redo(); break;
                default: return;
            }
        } else if (event.key === 'Delete') {
            this.deleteSelectedNotes();
        } else if (event.key === 'Escape') {
            this.clearSelection();
        } else if (event.key === 'Home') {
            this.focusViewportOnContent();
        } else if (event.key === '?' && !event.repeat) {
            document.getElementById('help-dialog')?.showModal();
        } else if (event.key === ' ' && !event.target?.closest?.('button')) {
            if (!event.repeat) this.togglePlayback();
        } else return;
        event.preventDefault();
    }

    clearSelection() {
        const previous = this.selectedNotes;
        this.selectedNotes = [];
        this.lastSelectedNote = null;
        this.refreshSelectionClasses(previous);
        this.updateSelectedNoteInfo();
        this.showStatus('已取消选择');
    }

    selectAllNotes() {
        this.selectedNotes = this.musicData.notes.map(({ pitch, tick }) => ({ pitch, tick }));
        this.lastSelectedNote = this.selectedNotes.at(-1) || null;
        this.refreshSelectionClasses();
        this.updateSelectedNoteInfo();
        this.showStatus('已选中 ' + this.selectedNotes.length + ' 个音符');
    }

    handleSelectionMoveShortcut(event) {
        if (this.selectedNotes.length === 0) return false;
        const keyMap = {
            ArrowLeft: [0, -1],
            ArrowRight: [0, 1],
            ArrowUp: [1, 0],
            ArrowDown: [-1, 0]
        };
        const delta = keyMap[event.key];
        if (!delta) return false;

        event.preventDefault();
        const step = (event.ctrlKey || event.metaKey) ? this.getBeatTicks() : 1;
        const deltaPitch = delta[0];
        const deltaTick = delta[1] * step;
        if (!this.moveSelectedNotes(deltaPitch, deltaTick)) {
            this.showStatus('无法移动到该位置');
        } else if (this.lastSelectedNote) {
            this.ensureTickVisible(this.lastSelectedNote.tick);
            this.ensurePitchVisible(this.lastSelectedNote.pitch);
        }
        return true;
    }

    saveStateForUndo() {
        if (!this.musicData) return;
        const serialized = JSON.stringify(this.musicData);
        this.undoStack.push(serialized);
        this.undoChars += serialized.length;
        this.trimUndoStack();
        this.redoStack = [];
    }

    // Two caps, not one: the state count, and the total size of the retained snapshots.
    //
    // A snapshot is the whole song, so 80 of them is fine for a hand-written tune and hundreds of
    // MB for a 100,000-note import -- and the web editor accepts exactly that, since the server
    // permits NbsReader.MAX_NOTES on write. The newest state is never evicted, so a single snapshot
    // larger than the whole budget still gives one step of undo.
    trimUndoStack() {
        while (this.undoStack.length > MAX_UNDO_STATES
            || (this.undoChars > MAX_UNDO_CHARS && this.undoStack.length > 1)) {
            this.undoChars -= this.undoStack.shift().length;
        }
    }

    restoreState(serializedState) {
        this.applyMusicData(JSON.parse(serializedState), { dirty: true });
    }

    undo() {
        if (this.undoStack.length === 0) {
            this.showStatus('没有可撤销的操作');
            return;
        }

        const previous = this.undoStack.pop();
        this.undoChars -= previous.length;
        this.redoStack.push(JSON.stringify(this.musicData));
        this.restoreState(previous);
        this.showStatus('已撤销');
    }

    redo() {
        if (this.redoStack.length === 0) {
            this.showStatus('没有可重做的操作');
            return;
        }

        const serialized = JSON.stringify(this.musicData);
        this.undoStack.push(serialized);
        this.undoChars += serialized.length;
        this.trimUndoStack();
        this.restoreState(this.redoStack.pop());
        this.showStatus('已重做');
    }

    markDirty(dirty, notesChanged = true) {
        if (this.sessionExpired && dirty) return;
        this.dirty = Boolean(dirty);
        if (!this.dirty) this.setDraftWarning(false);
        if (this.dirty) {
            this.changeVersion++;
            if (notesChanged) this.notesVersion++;
            this.queueDraftSave();
        }
        this.updateSaveState();
    }

    startAutoSave() {
        if (this.sessionExpired || this.saveConflict) return;
        this.stopAutoSave();
        this.autoSaveTimer = setInterval(() => {
            if (this.dirty) {
                this.saveMusic(true);
            }
        }, AUTO_SAVE_INTERVAL);
    }

    stopAutoSave() {
        if (this.autoSaveTimer) {
            clearInterval(this.autoSaveTimer);
            this.autoSaveTimer = null;
        }
    }

    async handleConflictResponse(response) {
        if (response.status !== 409) return false;
        if (response.headers.get('Content-Type')?.includes('application/json')) {
            const error = await response.json();
            if (error.error === 'stale_revision') {
                this.handleRevisionConflict();
                return true;
            }
        }
        if (this.importInFlight) this.showImportFeedback('请退出游戏内的编辑器后再导入');
        else this.showStatus('请退出游戏内的编辑器后再保存');
        return true;
    }

    handleRevisionConflict(outsideBounds = false) {
        this.saveConflict = true;
        this.saveQueued = false;
        this.stopAutoSave();
        this.closeImportDialog();
        this.updateSaveState();
        this.showStatus(outsideBounds ? '草稿超出当前编辑范围，自动保存已暂停' : '服务器版本已变化，自动保存已暂停');
        if (document.querySelector('.revision-conflict-dialog')) return;
        const stored = this.saveToLocalStorage(true);
        const dialog = this.showDialog({
            className: 'revision-conflict-dialog',
            title: outsideBounds ? '草稿超出当前音域或长度限制' : '这首作品已在其他地方修改',
            lines: [
                ...(outsideBounds ? ['草稿中超出范围的音符已保留，请先下载副本。'] : []),
                '本页没有覆盖服务器上的作品。重新载入会替换当前编辑区的内容。',
                stored ? '本页草稿已保存在此浏览器中。' : '浏览器无法保存草稿，请先下载本地副本。'
            ],
            buttons: [
                { id: 'download', label: '下载草稿 JSON', onClick: () => this.downloadDraft() },
                { id: 'keep', label: '留在本页' },
                { id: 'reload', label: '载入服务器版本', primary: true, onClick: async current => {
                    if (this.saveInFlight || this.importInFlight) return;
                    if (!this.saveToLocalStorage(true)
                            && !confirm('无法保存本地草稿。确定要放弃本页修改吗？')) return;
                    const buttons = current.querySelectorAll('button');
                    buttons.forEach(button => { button.disabled = true; });
                    if (await this.loadMusic()) {
                        // Preserve the old draft even after the reloaded song is saved.
                        this.draftId = Date.now().toString(36) + '-' + Math.random().toString(36).slice(2);
                        current.remove();
                        this.startAutoSave();
                    } else {
                        buttons.forEach(button => { button.disabled = this.sessionExpired; });
                    }
                } }
            ]
        });
        dialog.setAttribute('role', 'dialog');
        dialog.setAttribute('aria-label', '作品版本冲突');
        dialog.querySelector('button').focus();
    }

    downloadDraft() {
        const file = new Blob([JSON.stringify(this.draftData())], { type: 'application/json' });
        const link = document.createElement('a');
        link.href = URL.createObjectURL(file);
        link.download = 'musicbox-draft-' + this.musicData.id + '.json';
        link.click();
        setTimeout(() => URL.revokeObjectURL(link.href), 1000);
    }

    async saveMusic(silent = false) {
        if (this.sessionExpired || !this.musicData || this.importInFlight) return;
        if (this.saveConflict) {
            if (!silent) this.handleRevisionConflict();
            return;
        }
        if (!this.serverRevision) return;
        if (silent && !this.dirty) return;

        if (this.saveInFlight) {
            this.saveQueued = true;
            return;
        }

        this.saveInFlight = true;
        const versionAtStart = this.changeVersion;
        const notesAtStart = this.notesVersion;
        this.updateSaveState();
        if (!silent) this.showStatus('保存中...');

        const payload = {
            revision: this.serverRevision,
            title: this.musicData.title,
            tempo: this.musicData.tempo,
            beatSubdivision: this.musicData.beatSubdivision,
            timeSignature: this.musicData.timeSignature,
            description: this.musicData.description || ''
        };
        if (notesAtStart !== this.savedNotesVersion) payload.notes = this.musicData.notes;

        try {
            const response = await this.apiFetch('/api/music', {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });

            if (response.ok) {
                const committed = await response.json();
                if (!committed?.revision) throw new Error('保存响应缺少作品版本');
                this.serverRevision = committed.revision;
                this.savedNotesVersion = notesAtStart;
                this.lastSavedAt = Date.now();
                if (this.changeVersion === versionAtStart) {
                    // Reflect title/description normalization without replacing the note grid.
                    this.musicData.title = committed.title;
                    this.musicData.description = committed.description || '';
                    this.updateHeader();
                    this.markDirty(false);
                    this.clearDraft();
                    if (!silent) this.showStatus('已保存');
                } else {
                    this.saveToLocalStorage(true);
                    this.saveQueued = true;
                }
            } else {
                if (this.handleApiUnauthorized(response) || await this.handleConflictResponse(response)) return;
                const text = await response.text();
                this.showStatus(`保存失败 (${response.status}) ${text}`);
            }
        } catch (error) {
            console.error('Save failed:', error);
            this.showStatus(`保存失败: ${error.message}`);
        } finally {
            this.saveInFlight = false;
            this.updateSaveState();
            if (this.saveQueued && !this.saveConflict) {
                this.saveQueued = false;
                if (this.dirty) {
                    this.saveMusic(true);
                }
            }
        }
    }

    togglePlayback() {
        if (this.isPlaying) this.pauseMusic();
        else return this.playMusic();
    }

    async playMusic() {
        if (this.sessionExpired || this.isPlaying) return;
        if (!this.musicData?.notes.length) {
            this.showStatus('请先添加音符');
            return;
        }
        const request = ++this.audioRequest;
        this.isPlaying = true;
        this.updatePlaybackControls();
        this.updateEditControls();
        const ready = await this.ensureAudio();
        if (request !== this.audioRequest) return;
        if (!ready) {
            this.isPlaying = false;
            this.updatePlaybackControls();
            this.updateEditControls();
            return;
        }
        if (this.currentTick > this.getMaxNoteTick()) {
            this.currentTick = 0;
            this.isPaused = false;
        }
        if (!this.isPaused) this.playTick(this.currentTick);
        this.isPaused = false;
        this.restartPlaybackAtCurrentTick();
        this.showStatus('播放中');
    }

    playTick(tick) {
        const notesAtTick = this.notesByTick.get(tick) || [];
        notesAtTick.forEach(note => this.playNote(note));
        if (notesAtTick.length > 0 && this.dragPointerId === null) {
            this.ensurePitchVisible(Math.max(...notesAtTick.map(note => note.pitch)));
        }
        this.highlightPlayingTick(tick);
        this.pulseMetronome(tick);

        this.updateTickPosition();
        const playhead = document.getElementById('playhead-slider');
        if (playhead) playhead.value = String(tick);
    }

    pulseMetronome(tick) {
        if (tick % this.getBeatTicks() !== 0) return;
        const light = document.getElementById('metronome-light');
        if (!light) return;
        light.classList.remove('pulse-beat');
        void light.offsetWidth;
        light.classList.add('pulse-beat');
    }

    highlightPlayingTick(tick) {
        if (this.dragPointerId === null) this.ensureTickVisible(tick);
        this.lastHighlightedTick = tick;
        this.updatePlayCursor();
    }

    ensurePlayCursor() {
        const inner = document.getElementById('piano-roll-inner');
        if (!inner) return null;

        let cursor = document.getElementById('play-cursor');
        if (!cursor) {
            cursor = document.createElement('div');
            cursor.id = 'play-cursor';
            cursor.className = 'play-cursor';
            inner.appendChild(cursor);
        }
        return cursor;
    }

    updatePlayingRulerMarker() {
        document.querySelectorAll('.time-marker.playing')
            .forEach(marker => marker.classList.remove('playing'));

        if (this.lastHighlightedTick === null) return;
        const marker = document.querySelector(`.time-marker[data-tick="${this.lastHighlightedTick}"]`);
        if (marker) marker.classList.add('playing');
    }

    updatePlayCursor() {
        const cursor = this.ensurePlayCursor();
        if (!cursor) return;

        const tick = this.lastHighlightedTick;
        const visible = tick !== null && tick < this.maxTicks
            && tick >= this.visibleTickStart
            && tick < this.visibleTickStart + this.viewTicks;

        cursor.classList.toggle('visible', visible);
        cursor.style.setProperty('--play-cursor-column', visible ? String(tick - this.visibleTickStart) : '-1');
        this.updatePlayingRulerMarker();
    }

    playNote(note) {
        if (!this.audioContext || !this.masterGain || !this.volume) return;
        const now = this.audioContext.currentTime;
        const layers = note.instruments.length || 1;
        for (const instrument of note.instruments) {
            if (this.voices.size >= MAX_PREVIEW_VOICES) break;
            const oscillator = this.audioContext.createOscillator();
            const gain = this.audioContext.createGain();
            oscillator.type = this.getWaveform(instrument);
            oscillator.frequency.value = this.getPlaybackFrequency(note.pitch);
            oscillator.connect(gain);
            gain.connect(this.masterGain);
            gain.gain.setValueAtTime(0.28 / layers, now);
            gain.gain.exponentialRampToValueAtTime(0.001, now + 0.24);
            this.voices.add(oscillator);
            oscillator.onended = () => {
                oscillator.disconnect();
                gain.disconnect();
                this.voices.delete(oscillator);
            };
            oscillator.start(now);
            oscillator.stop(now + 0.26);
        }
    }

    stopVoices() {
        for (const oscillator of this.voices) oscillator.stop();
        this.voices.clear();
    }

    getWaveform(instrument) {
        switch (instrument) {
            case 'BASS':
            case 'BASS_DRUM':
                return 'square';
            case 'SNARE_DRUM':
            case 'CLICKS':
                return 'triangle';
            case 'BELL':
            case 'CHIME':
            case 'PLING':
                return 'sine';
            default:
                return 'sine';
        }
    }

    getPlaybackFrequency(pitch) {
        const effectivePitch = this.settings.enable10octave
            ? Math.max(0, Math.min(119, pitch))
            : Math.max(0, Math.min(DEFAULT_MAX_PITCH, pitch));
        const midiKey = MIDI_KEY_FOR_EDITOR_PITCH_ZERO + effectivePitch;
        return 440 * Math.pow(2, (midiKey - 69) / 12);
    }

    pauseMusic() {
        this.audioRequest++;
        clearTimeout(this.playTimer);
        this.playTimer = null;
        this.stopVoices();
        this.isPlaying = false;
        this.isPaused = this.lastHighlightedTick !== null;
        this.updatePlaybackControls();
        this.updateEditControls();
        this.showStatus('已暂停');
    }

    stopMusic(letRing = false) {
        this.audioRequest++;
        clearTimeout(this.playTimer);
        this.playTimer = null;
        if (!letRing) this.stopVoices();
        this.isPlaying = false;
        this.isPaused = false;
        this.currentTick = 0;
        this.lastHighlightedTick = null;
        this.updatePlayCursor();
        this.updatePlaybackControls();
        this.updateEditControls();
        this.showStatus('已停止');
    }

    seekToTick(tick, center = true) {
        this.currentTick = this.normalizeInt(tick, 0, 0, this.maxTicks - 1);
        if (this.isPlaying && this.currentTick > this.getMaxNoteTick()) this.pauseMusic();
        this.isPaused = false;
        if (!this.isPlaying) {
            this.ensureTickVisible(this.currentTick, center);
            this.highlightPlayingTick(this.currentTick);
            this.showStatus('已定位到 Tick ' + this.currentTick);
        } else {
            this.stopVoices();
            this.playTick(this.currentTick);
            this.restartPlaybackAtCurrentTick();
        }
        this.updatePlaybackControls();
        this.updateEditControls();
    }

    ensureTickVisible(tick, center = false) {
        const maxStart = Math.max(0, this.maxTicks - this.viewTicks);
        let nextStart = this.visibleTickStart;
        if (center) {
            nextStart = Math.max(0, tick - Math.floor(this.viewTicks / 2));
        } else if (tick < this.visibleTickStart) {
            nextStart = tick;
        } else if (tick >= this.visibleTickStart + this.viewTicks) {
            nextStart = this.isPlaying ? tick - Math.floor(this.viewTicks / 4) : tick - this.viewTicks + 1;
        }
        nextStart = Math.max(0, Math.min(nextStart, maxStart));
        if (nextStart === this.visibleTickStart) {
            return false;
        }
        return this.setVisibleTickStart(nextStart);
    }

    copyNotes() {
        if (this.selectedNotes.length === 0) {
            this.showStatus('未选中音符');
            return;
        }

        this.clipboard = this.selectedNotes
            .map(note => this.getNote(note.pitch, note.tick))
            .filter(Boolean)
            .sort((a, b) => a.tick - b.tick || a.pitch - b.pitch)
            .map(note => ({
                pitch: note.pitch,
                tick: note.tick,
                instruments: [...note.instruments]
            }));

        this.updateEditControls();
        this.showStatus(`已复制 ${this.clipboard.length} 个音符`);
    }

    pasteNotes() {
        if (this.clipboard.length === 0) {
            this.showStatus('剪贴板为空');
            return;
        }

        if (this.clipboard.length + this.musicData.notes.length > MAX_NOTES) {
            this.showStatus('粘贴会超过音符数量上限');
            return;
        }
        if (this.clipboard.some(note => note.pitch > this.maxPitch)) {
            this.showStatus('剪贴板中的音符超出了当前音域');
            return;
        }
        // copyNotes sorts the clipboard by tick.
        const minTick = this.clipboard[0].tick;
        const maxRelativeTick = this.clipboard.at(-1).tick - minTick;
        const preferredTick = this.lastHighlightedTick ?? this.visibleTickStart;
        const targetTick = this.findPasteTick(minTick, preferredTick, this.maxTickLimit - maxRelativeTick);
        if (targetTick === null) {
            this.showStatus('从当前位置到作品结尾没有足够的空位');
            return;
        }
        const newNotes = this.clipboard.map(note => ({
            pitch: note.pitch, tick: note.tick - minTick + targetTick, instruments: [...note.instruments]
        }));

        this.saveStateForUndo();
        this.musicData.notes = this.musicData.notes.concat(newNotes);
        this.selectedNotes = newNotes.map(note => ({ pitch: note.pitch, tick: note.tick }));
        this.lastSelectedNote = this.selectedNotes[this.selectedNotes.length - 1] || null;
        this.rebuildIndexes();
        this.ensureTimelineCapacity(this.getMaxNoteTick());
        this.ensureTickVisible(newNotes[0].tick);
        this.ensurePitchVisible(newNotes[0].pitch);
        this.markDirty(true);
        this.renderNoteGrid();
        this.updateHeader();
        this.updateSelectedNoteInfo();
        this.showStatus(`已粘贴 ${newNotes.length} 个音符`);
    }

    findPasteTick(sourceMinTick, preferredTick, end) {
        // Probe the last collision first on the next attempt. Dense runs should not
        // repeatedly allocate and discard an almost complete copy of the clipboard.
        let start = 0;
        for (let target = preferredTick; target < end; target++) {
            let clear = true;
            for (let i = 0; i < this.clipboard.length; i++) {
                const index = (start + i) % this.clipboard.length;
                const note = this.clipboard[index];
                if (this.getNote(note.pitch, target + note.tick - sourceMinTick)) {
                    start = index;
                    clear = false;
                    break;
                }
            }
            if (clear) return target;
        }
        return null;
    }

    deleteSelectedNotes() {
        if (this.selectedNotes.length === 0) {
            this.showStatus('未选中音符');
            return;
        }

        const selected = this.selectedKeySet();
        this.saveStateForUndo();
        this.musicData.notes = this.musicData.notes.filter(note => !selected.has(this.noteKey(note.pitch, note.tick)));
        this.selectedNotes = [];
        this.rebuildIndexes();
        this.lastSelectedNote = null;
        this.maxTicks = this.createDisplayTimelineLength(this.getMaxNoteTick());
        this.clampVisibleTick();
        this.markDirty(true);
        this.renderTimeRuler();
        this.renderNoteGrid();
        this.updatePlayCursor();
        this.updateHeader();
        this.updateTimelineControls();
        this.updateSelectedNoteInfo();
        this.showStatus('已删除选中音符');
    }

    clearAllNotes() {
        if (!confirm('确定清空全部音符？')) return;

        this.saveStateForUndo();
        this.stopMusic();
        this.musicData.notes = [];
        this.selectedNotes = [];
        this.lastSelectedNote = null;
        this.rebuildIndexes();
        this.maxTicks = this.createDisplayTimelineLength(0);
        this.visibleTickStart = 0;
        this.markDirty(true);
        this.renderEditor();
        this.updateTimelineControls();
        this.updateHeader();
        this.updateSelectedNoteInfo();
        this.showStatus('已清空');
    }

    openImportDialog() {
        if (this.saveConflict) return this.handleRevisionConflict();
        if (this.saveInFlight || this.importInFlight) return this.showStatus('请等待当前操作完成');

        const modal = document.getElementById('import-modal');
        const input = document.getElementById('import-path-input');
        const fileInput = document.getElementById('import-file-input');
        if (!modal || !input) return;
        input.value = '';
        if (fileInput) fileInput.value = '';
        this.showImportFeedback('');
        modal.classList.remove('hidden');
        modal.showModal?.();
        if (fileInput) {
            fileInput.focus();
        } else {
            input.focus();
        }
    }

    closeImportDialog() {
        const modal = document.getElementById('import-modal');
        if (modal) {
            modal.close?.();
            modal.classList.add('hidden');
        }
    }

    showImportFeedback(message) {
        const feedback = document.getElementById('import-feedback');
        if (feedback) feedback.textContent = message;
        if (message) this.showStatus(message);
    }

    async importMusic() {
        if (this.sessionExpired || this.importInFlight || this.saveInFlight || !this.serverRevision) return;
        if (this.saveConflict) return this.handleRevisionConflict();
        const input = document.getElementById('import-path-input');
        const fileInput = document.getElementById('import-file-input');
        const requestedPath = input?.value?.trim();
        const uploadFile = fileInput?.files?.[0] || null;
        if (!uploadFile && !requestedPath) {
            this.showImportFeedback('请选择 NBS/MIDI 文件或输入服务器文件名');
            return;
        }
        if (uploadFile && requestedPath) {
            this.showImportFeedback('本地文件和服务器文件名只能填写一项');
            return;
        }
        if (uploadFile && !this.isSupportedImportFile(uploadFile.name)) {
            this.showImportFeedback('仅支持 .nbs、.mid、.midi 文件');
            return;
        }

        if (this.dirty && !confirm('导入会覆盖当前未保存的修改。继续导入？')) return;
        this.importInFlight = true;
        const versionAtStart = this.changeVersion;
        this.updateSaveState();
        this.showImportFeedback('导入中…');
        try {
            let response;
            if (uploadFile) {
                const formData = new FormData();
                formData.append('file', uploadFile, uploadFile.name);
                response = await this.apiFetch('/api/import', {
                    method: 'POST',
                    headers: { 'X-Music-Revision': this.serverRevision },
                    body: formData
                });
            } else {
                response = await this.apiFetch('/api/import', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json', 'X-Music-Revision': this.serverRevision },
                    body: JSON.stringify({ path: requestedPath })
                });
            }

            if (!response.ok) {
                if (this.handleApiUnauthorized(response) || await this.handleConflictResponse(response)) return;
                const text = await response.text();
                const messages = {
                    'Import contains no playable notes': '文件没有可播放的音符，已保留原作品。',
                    'Cannot read NBS or MIDI file': '无法读取文件，请检查文件内容、大小或服务器文件名。',
                    'Import save failed': '服务器未能保存导入结果，已保留原作品。'
                };
                this.showImportFeedback(`导入失败 (${response.status}) ${messages[text] || text}`);
                return;
            }

            const result = await response.json();
            if (versionAtStart !== this.changeVersion) {
                this.handleRevisionConflict();
                return;
            }
            this.acceptServerMusic(result.music);
            this.clearDraft();
            this.closeImportDialog();

            this.showImportResult(result.format, result.warnings);
        } catch (error) {
            console.error('Import failed:', error);
            this.showImportFeedback('导入失败，' + error.message);
        } finally {
            this.importInFlight = false;
            this.updateSaveState();
        }
    }

    showImportResult(format, warnings) {
        const messages = new Map([
            ['tempo_changes_collapsed', 'MIDI 变速已合并为统一速度，部分段落的节奏可能变化。'],
            ['tempo_remapped', '变速段已按原曲时间换算到固定节拍。'],
            ['dynamics_flattened', '编辑器统一了音量，并将左右声像移到中央。'],
            ['custom_to_harp', '自定义乐器已替换为竖琴。'],
            ['pitch_clamped_low', '低于编辑器音域的音符已移到最低音。'],
            ['pitch_clamped_high', '高于编辑器音域的音符已移到最高音。'],
            ['notes_quantized', '部分音符已对齐到编辑网格，重叠的同音可能已合并。']
        ]);
        const codes = [...new Set(Array.isArray(warnings) ? warnings : [])];
        const title = '已导入 ' + format;
        this.showStatus(codes.length ? title + '，' + codes.length + ' 项转换提示' : title);
        if (!codes.length) return;
        const dialog = this.showDialog({
            className: 'import-warnings-dialog',
            title: title + '，请核对以下变化',
            lines: codes.map(code => messages.get(code) || String(code)),
            buttons: [{ id: 'ok', label: '返回编辑器', primary: true, onClick: current => {
                current.remove();
                document.getElementById('btn-import')?.focus();
            } }]
        });
        dialog.setAttribute('role', 'dialog');
        dialog.setAttribute('aria-label', '导入转换提示');
        dialog.querySelector('button').focus();
    }

    isSupportedImportFile(fileName) {
        return /\.(nbs|mid|midi)$/i.test(fileName || '');
    }

    showDialog({ className, title, lines, buttons }) {
        document.querySelector('#help-dialog[open]')?.close();
        const dialog = document.createElement('dialog');
        dialog.className = className + ' modal';
        dialog.setAttribute('aria-label', title);
        dialog.addEventListener('cancel', event => {
            event.preventDefault();
            if (className === 'import-warnings-dialog') dialog.remove();
        });

        const content = document.createElement('div');
        content.className = 'dialog-content modal-content';

        const heading = document.createElement('h3');
        heading.textContent = title;
        content.appendChild(heading);

        lines.forEach(line => {
            const paragraph = document.createElement('p');
            paragraph.textContent = line;
            content.appendChild(paragraph);
        });

        const actions = document.createElement('div');
        actions.className = 'dialog-buttons modal-footer';
        buttons.forEach(buttonConfig => {
            const button = document.createElement('button');
            button.type = 'button';
            button.dataset.dialogAction = buttonConfig.id;
            button.className = buttonConfig.primary ? 'modal-btn confirm' : 'modal-btn cancel';
            button.textContent = buttonConfig.label;
            button.onclick = () => {
                if (typeof buttonConfig.onClick === 'function') {
                    buttonConfig.onClick(dialog);
                } else {
                    dialog.remove();
                }
            };
            actions.appendChild(button);
        });
        content.appendChild(actions);
        dialog.appendChild(content);
        document.body.appendChild(dialog);
        dialog.showModal();
        return dialog;
    }

    showStatus(text) {
        const status = document.getElementById('status-text');
        if (status) {
            status.textContent = text;
            status.title = text;
        }
    }
}

const editor = new MusicEditor();

document.addEventListener('DOMContentLoaded', () => editor.init());
