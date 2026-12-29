(() => {
  'use strict';

  const state = {
    config: null,
    sources: [],
    sourceId: 'danbooru',
    sourceMenuOpen: false,
    proxy: null,
    configPath: '',
    cacheDir: '',
    posts: [],
    postMap: new Map(),
    selected: new Map(), // `${sourceId}:${postId}` -> PostItem (persists across page turns & sources)
    lastClickedIndex: -1,

    query: '',
    sort: 'newest',
    ratings: new Set(['g', 's']),
    mediaType: 'all',
    blockedTags: [],
    quickSearches: [],
    qsPanelOpen: false,
    showTagTranslation: true,
    tagTranslations: new Map(),
    perPage: 40,

    // Pagination & Prefetch
    currentPage: 1,
    maxKnownPage: 1,
    knownLastPage: null,
    pageDirection: 0, // 1 = next (slide from right), -1 = prev (slide from left), 0 = fresh search
    pageCursors: new Map([[1, { apiPage: 1, offset: 0 }]]),
    hasMore: false,
    loading: false,
    hasSearched: false,
    lastSearchMeta: null,
    searchAbort: null,
    searchSeq: 0,
    filterDebounceTimer: null,
    prefetchTimer: null,
    prefetchAbort: null,

    // Autocomplete
    acItems: [],
    acActiveIdx: -1,
    acTimer: null,

    // Blocked tags tab draft & autocomplete
    blockedDraft: [],
    blockedAcItems: [],
    blockedAcActiveIdx: -1,
    blockedAcTimer: null,

    // Lightbox
    lbIndex: -1,
    lbShowingOrig: false,
    lbClosing: false,
    lbZoom: 1,
    lbPanX: 0,
    lbPanY: 0,

    // Downloads & Floating Hub
    dlStatus: null,
    dlPollTimer: null,
    fabTrayOpen: false,
    fabTrayTab: 'cart', // "cart" | "queue"
    pendingDownloadPosts: null,

    // Unified Left Settings Drawer, Downward Filter Popover, Persistent Search View & PC Rating Illustrations
    drawerOpen: false,
    filterOpen: false,
    currentView: 'home', // "home" | "results"
    savedGalleryScrollTop: 0,
    rightAddOpen: false,
    themeMode: 'dark',   // "dark" | "light"
    density: 'normal',   // "compact" | "normal" | "large"
    windowBackdropOpacity: 36,
    ratingIllustrations: {},
    filterIllustrations: [],
    settingsIllustrations: [],
    illusEditing: false,
    illusBarMinimized: false,
    illusEditTarget: '',         // "rating:g" | "filter:<id>" | "settings:<id>"
    pendingIllusUpload: null,    // { scope: 'rating'|'filter'|'settings', rating?: string, id?: string }
  };

  const el = {
    appShell: document.getElementById('appShell'),
    nativeTitlebar: document.getElementById('nativeTitlebar'),
    titlebarDrag: document.getElementById('titlebarDrag'),
    winMinBtn: document.getElementById('winMinBtn'),
    winMaxBtn: document.getElementById('winMaxBtn'),
    winMaxIcon: document.getElementById('winMaxIcon'),
    winRestoreIcon: document.getElementById('winRestoreIcon'),
    winCloseBtn: document.getElementById('winCloseBtn'),
    winResizeHandles: document.getElementById('winResizeHandles'),
    floatingNavDock: document.getElementById('floatingNavDock'),
    navGlassLens: document.getElementById('navGlassLens'),
    railHomeBtn: document.getElementById('railHomeBtn'),
    railResultsBtn: document.getElementById('railResultsBtn'),
    railSettingsBtn: document.getElementById('railSettingsBtn'),
    scrollTopBtn: document.getElementById('scrollTopBtn'),
    fabSelectAllBtn: document.getElementById('fabSelectAllBtn'),
    fabSelectAllLabel: document.getElementById('fabSelectAllLabel'),

    drawerBackdrop: document.getElementById('drawerBackdrop'),
    drawerSurfaceBg: document.getElementById('drawerSurfaceBg'),
    filterBackdrop: document.getElementById('filterBackdrop'),
    filterSurfaceBg: document.getElementById('filterSurfaceBg'),
    filterToggleBtn: document.getElementById('filterToggleBtn'),
    filterPopover: document.getElementById('filterPopover'),
    closeFilterBtn: document.getElementById('closeFilterBtn'),
    ratingIllusStage: document.getElementById('ratingIllusStage'),
    ratingIllusAnchor: document.getElementById('ratingIllusAnchor'),
    illusAnchorMark: document.getElementById('illusAnchorMark'),
    ratingIllusLayer: document.getElementById('ratingIllusLayer'),
    illusEditBar: document.getElementById('illusEditBar'),
    illusEditTargetTabs: document.getElementById('illusEditTargetTabs'),
    illusResetBtn: document.getElementById('illusResetBtn'),
    illusMinToggleBtn: document.getElementById('illusMinToggleBtn'),
    illusEditDoneBtn: document.getElementById('illusEditDoneBtn'),
    illusScaleSlider: document.getElementById('illusScaleSlider'),
    illusScaleVal: document.getElementById('illusScaleVal'),
    illusRotSlider: document.getElementById('illusRotSlider'),
    illusRotVal: document.getElementById('illusRotVal'),
    illusRotZeroBtn: document.getElementById('illusRotZeroBtn'),
    illusFlipHBtn: document.getElementById('illusFlipHBtn'),
    illusFlipVBtn: document.getElementById('illusFlipVBtn'),
    illusPivotGrid: document.getElementById('illusPivotGrid'),
    illusPivotVal: document.getElementById('illusPivotVal'),

    openIllusModalBtn: document.getElementById('openIllusModalBtn'),
    openSettingsIllusModalBtn: document.getElementById('openSettingsIllusModalBtn'),
    filterIllusModal: document.getElementById('filterIllusModal'),
    closeFilterIllusModalBtn: document.getElementById('closeFilterIllusModalBtn'),
    filterIllusEditAllBtn: document.getElementById('filterIllusEditAllBtn'),
    filterIllusCloseFootBtn: document.getElementById('filterIllusCloseFootBtn'),
    filterAlwaysSlots: document.getElementById('filterAlwaysSlots'),
    addFilterIllusBtn: document.getElementById('addFilterIllusBtn'),
    illusSlots: document.getElementById('illusSlots'),

    settingsIllusModal: document.getElementById('settingsIllusModal'),
    closeSettingsIllusModalBtn: document.getElementById('closeSettingsIllusModalBtn'),
    settingsIllusEditAllBtn: document.getElementById('settingsIllusEditAllBtn'),
    settingsIllusCloseFootBtn: document.getElementById('settingsIllusCloseFootBtn'),
    settingsAlwaysSlots: document.getElementById('settingsAlwaysSlots'),
    addSettingsIllusBtn: document.getElementById('addSettingsIllusBtn'),

    illusFileInput: document.getElementById('illusFileInput'),

    downloadDirModal: document.getElementById('downloadDirModal'),
    dlPromptSummary: document.getElementById('dlPromptSummary'),
    dlPromptCloseBtn: document.getElementById('dlPromptCloseBtn'),
    dlPromptDirInput: document.getElementById('dlPromptDirInput'),
    dlPromptResetDirBtn: document.getElementById('dlPromptResetDirBtn'),
    dlPromptPickBtn: document.getElementById('dlPromptPickBtn'),
    dlPromptSubfolder: document.getElementById('dlPromptSubfolder'),
    dlPromptResolvedPreview: document.getElementById('dlPromptResolvedPreview'),
    dlPromptSkipNext: document.getElementById('dlPromptSkipNext'),
    dlPromptCancelBtn: document.getElementById('dlPromptCancelBtn'),
    dlPromptConfirmBtn: document.getElementById('dlPromptConfirmBtn'),

    controlDrawer: document.getElementById('controlDrawer'),
    drawerBody: document.getElementById('drawerBody'),
    closeDrawerBtn: document.getElementById('closeDrawerBtn'),
    tabSettings: document.getElementById('tabSettings'),
    settingsBlockedCard: document.getElementById('settingsBlockedCard'),

    proxyStatusBtn: document.getElementById('proxyStatusBtn'),
    proxyDot: document.getElementById('proxyDot'),
    proxyStatusText: document.getElementById('proxyStatusText'),
    sourcePickerWrap: document.getElementById('sourcePickerWrap'),
    sourcePickerBtn: document.getElementById('sourcePickerBtn'),
    sourcePickerDot: document.getElementById('sourcePickerDot'),
    sourcePickerLabel: document.getElementById('sourcePickerLabel'),
    sourcePickerMenu: document.getElementById('sourcePickerMenu'),
    ratingSfwBadge: document.getElementById('ratingSfwBadge'),
    tagInput: document.getElementById('tagInput'),
    clearSearchBtn: document.getElementById('clearSearchBtn'),
    autocompleteList: document.getElementById('autocompleteList'),
    activeQueryTagsBar: document.getElementById('activeQueryTagsBar'),
    starSearchBtn: document.getElementById('starSearchBtn'),
    floatingSearchHub: document.getElementById('floatingSearchHub'),
    rightDrawerToggleBtn: document.getElementById('rightDrawerToggleBtn'),
    rightDrawerBackdrop: document.getElementById('rightDrawerBackdrop'),
    rightQuickDrawer: document.getElementById('rightQuickDrawer'),
    toggleRightAddBtn: document.getElementById('toggleRightAddBtn'),
    closeRightDrawerBtn: document.getElementById('closeRightDrawerBtn'),
    rightAddBox: document.getElementById('rightAddBox'),
    quickSearchCountBadge: document.getElementById('quickSearchCountBadge'),
    qsPanelCount: document.getElementById('qsPanelCount'),
    qsNameInput: document.getElementById('qsNameInput'),
    qsQueryInput: document.getElementById('qsQueryInput'),
    qsAddBtn: document.getElementById('qsAddBtn'),
    qsList: document.getElementById('qsList'),
    sortSelect: document.getElementById('sortSelect'),
    searchBtn: document.getElementById('searchBtn'),

    ratingChips: document.getElementById('ratingChips'),
    mediaTypeGroup: document.getElementById('mediaTypeGroup'),
    densityGroup: document.getElementById('densityGroup'),
    invertSelectBtn: document.getElementById('invertSelectBtn'),
    clearSelectBtn: document.getElementById('clearSelectBtn'),

    // Blocked Tags Tab
    blockedTagInput: document.getElementById('blockedTagInput'),
    blockedAcList: document.getElementById('blockedAcList'),
    addBlockedTagBtn: document.getElementById('addBlockedTagBtn'),
    blockedListCount: document.getElementById('blockedListCount'),
    clearAllBlockedBtn: document.getElementById('clearAllBlockedBtn'),
    blockedTagsList: document.getElementById('blockedTagsList'),
    saveBlockedBtn: document.getElementById('saveBlockedBtn'),

    // Settings Tab
    cfgProxyMode: document.getElementById('cfgProxyMode'),
    manualProxyRow: document.getElementById('manualProxyRow'),
    cfgProxyUrl: document.getElementById('cfgProxyUrl'),
    testConnBtn: document.getElementById('testConnBtn'),
    testConnResult: document.getElementById('testConnResult'),
    cfgBaseUrl: document.getElementById('cfgBaseUrl'),
    presetDanbooruBtn: document.getElementById('presetDanbooruBtn'),
    presetSafebooruBtn: document.getElementById('presetSafebooruBtn'),
    cfgUsername: document.getElementById('cfgUsername'),
    cfgApiKey: document.getElementById('cfgApiKey'),
    cfgMaxApiTags: document.getElementById('cfgMaxApiTags'),
    cfgPerPage: document.getElementById('cfgPerPage'),
    cfgSaveDir: document.getElementById('cfgSaveDir'),
    cfgPickDirBtn: document.getElementById('cfgPickDirBtn'),
    cfgOpenDirBtn: document.getElementById('cfgOpenDirBtn'),
    cfgResolvedDirPreview: document.getElementById('cfgResolvedDirPreview'),
    cfgNamingMode: document.getElementById('cfgNamingMode'),
    cfgDownloadQuality: document.getElementById('cfgDownloadQuality'),
    cfgConcurrency: document.getElementById('cfgConcurrency'),
    cfgThemeGroup: document.getElementById('cfgThemeGroup'),
    cfgBackdropRow: document.getElementById('cfgBackdropRow'),
    cfgWindowBackdrop: document.getElementById('cfgWindowBackdrop'),
    cfgBackdropOpacityRow: document.getElementById('cfgBackdropOpacityRow'),
    cfgBackdropOpacity: document.getElementById('cfgBackdropOpacity'),
    cfgBackdropOpacityVal: document.getElementById('cfgBackdropOpacityVal'),
    cfgBackdropOpacityResetBtn: document.getElementById('cfgBackdropOpacityResetBtn'),
    cfgShowTagTranslation: document.getElementById('cfgShowTagTranslation'),
    cfgSkipExisting: document.getElementById('cfgSkipExisting'),
    cfgSubfolderByTag: document.getElementById('cfgSubfolderByTag'),
    cfgSkipDownloadPrompt: document.getElementById('cfgSkipDownloadPrompt'),
    configPathNote: document.getElementById('configPathNote'),
    saveSettingsBtn: document.getElementById('saveSettingsBtn'),

    // Workspace & Pagination
    workspace: document.getElementById('workspace'),
    workspaceScrollViewport: document.getElementById('workspaceScrollViewport'),
    workspaceScroll: document.getElementById('workspaceScroll'),
    statusBanner: document.getElementById('statusBanner'),
    statusToolbarLeft: document.getElementById('statusToolbarLeft'),
    statusBannerText: document.getElementById('statusBannerText'),
    statusBannerActions: document.getElementById('statusBannerActions'),
    welcomeState: document.getElementById('welcomeState'),
    homeSavedTagsRow: document.getElementById('homeSavedTagsRow'),
    homeSavedTagsList: document.getElementById('homeSavedTagsList'),
    heroRippleCanvas: document.getElementById('heroRippleCanvas'),
    kineticStage: document.getElementById('kineticStage'),
    cursorRing: document.getElementById('cursorRing'),
    cursorDot: document.getElementById('cursorDot'),
    errorState: document.getElementById('errorState'),
    errorMessage: document.getElementById('errorMessage'),
    retrySearchBtn: document.getElementById('retrySearchBtn'),
    errorSettingsBtn: document.getElementById('errorSettingsBtn'),
    galleryGrid: document.getElementById('galleryGrid'),

    paginationBar: document.getElementById('paginationBar'),
    perPageSelect: document.getElementById('perPageSelect'),
    prevPageBtn: document.getElementById('prevPageBtn'),
    pageNumbers: document.getElementById('pageNumbers'),
    nextPageBtn: document.getElementById('nextPageBtn'),
    pagerEndBadge: document.getElementById('pagerEndBadge'),
    jumpPageInput: document.getElementById('jumpPageInput'),
    jumpPageBtn: document.getElementById('jumpPageBtn'),

    // Floating Bottom-Right Download Hub
    fabTray: document.getElementById('fabTray'),
    closeFabTrayBtn: document.getElementById('closeFabTrayBtn'),
    trayCartPane: document.getElementById('trayCartPane'),
    trayQueuePane: document.getElementById('trayQueuePane'),
    cartDrawerCount: document.getElementById('cartDrawerCount'),
    queueTabBadge: document.getElementById('queueTabBadge'),
    fabResolvedDir: document.getElementById('fabResolvedDir'),
    fabPickDirBtn: document.getElementById('fabPickDirBtn'),
    cartDrawerList: document.getElementById('cartDrawerList'),
    cartClearBtn: document.getElementById('cartClearBtn'),
    fabOpenDirFromTrayBtn: document.getElementById('fabOpenDirFromTrayBtn'),
    progressStateBadge: document.getElementById('progressStateBadge'),
    progressSpeedText: document.getElementById('progressSpeedText'),
    progressSummaryText: document.getElementById('progressSummaryText'),
    progressFill: document.getElementById('progressFill'),
    retryFailedBtn: document.getElementById('retryFailedBtn'),
    cancelDownloadBtn: document.getElementById('cancelDownloadBtn'),
    openDownloadDirBtn: document.getElementById('openDownloadDirBtn'),
    tasksDrawerList: document.getElementById('tasksDrawerList'),

    fabCapsule: document.getElementById('fabCapsule'),
    fabMiniBar: document.getElementById('fabMiniBar'),
    toggleCartBtn: document.getElementById('toggleCartBtn'),
    selectedCountBadge: document.getElementById('selectedCountBadge'),
    selectedSizeText: document.getElementById('selectedSizeText'),
    fabOpenFolderBtn: document.getElementById('fabOpenFolderBtn'),
    downloadBtn: document.getElementById('downloadBtn'),
    downloadBtnLabel: document.getElementById('downloadBtnLabel'),

    // Shared-Surface Proposal 3 Right Preview Pane
    lightboxModal: document.getElementById('lightboxModal'),
    inspectorScroll: document.getElementById('inspectorScroll'),
    inspectorHeroWrap: document.getElementById('inspectorHeroWrap'),
    inspectorMetaBar: document.getElementById('inspectorMetaBar'),
    lbBackBtn: document.getElementById('lbBackBtn'),
    lbStage: document.getElementById('lbStage'),
    lbMediaArea: document.getElementById('lbMediaArea'),
    lbPrevBtn: document.getElementById('lbPrevBtn'),
    lbNextBtn: document.getElementById('lbNextBtn'),
    lbSpinner: document.getElementById('lbSpinner'),
    lbImage: document.getElementById('lbImage'),
    lbVideo: document.getElementById('lbVideo'),
    lbQualityBadge: document.getElementById('lbQualityBadge'),
    lbZoomBadge: document.getElementById('lbZoomBadge'),
    lbResetZoomBtn: document.getElementById('lbResetZoomBtn'),
    lbLoadOrigBtn: document.getElementById('lbLoadOrigBtn'),
    lbPostLink: document.getElementById('lbPostLink'),
    lbRatingBadge: document.getElementById('lbRatingBadge'),
    lbFormatBadge: document.getElementById('lbFormatBadge'),
    lbMetaInline: document.getElementById('lbMetaInline'),
    lbTagsShelf: document.getElementById('lbTagsShelf'),
    lbSelectBtn: document.getElementById('lbSelectBtn'),
    lbSingleDownloadBtn: document.getElementById('lbSingleDownloadBtn'),
    lbTagsContainer: document.getElementById('lbTagsContainer'),

    // Tag Right-Click Context Menu
    tagContextMenu: document.getElementById('tagContextMenu'),
    tagCtxHeader: document.getElementById('tagCtxHeader'),
    tagCtxSearchBtn: document.getElementById('tagCtxSearchBtn'),
    tagCtxAppendBtn: document.getElementById('tagCtxAppendBtn'),
    tagCtxCopyBtn: document.getElementById('tagCtxCopyBtn'),
    tagCtxBlockBtn: document.getElementById('tagCtxBlockBtn'),

    toastContainer: document.getElementById('toastContainer'),
  };

  // Helpers
  async function apiJSON(url, options = {}) {
    const resp = await fetch(url, {
      headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
      ...options,
    });
    const text = await resp.text();
    let data = {};
    try { data = text ? JSON.parse(text) : {}; } catch { data = { error: text }; }
    if (!resp.ok) throw new Error(data.error || `请求失败 (${resp.status})`);
    return data;
  }

  function mediaProxyURL(raw) {
    return raw ? `/api/media?url=${encodeURIComponent(raw)}` : '';
  }

  function formatBytes(bytes) {
    if (!bytes || bytes <= 0) return '0 B';
    const units = ['B', 'KB', 'MB', 'GB'];
    let val = bytes;
    let idx = 0;
    while (val >= 1024 && idx < units.length - 1) { val /= 1024; idx++; }
    return `${val.toFixed(val >= 100 || idx === 0 ? 0 : 1)} ${units[idx]}`;
  }

  function formatCount(n) {
    if (n >= 1000000) return (n / 1000000).toFixed(1) + 'M';
    if (n >= 1000) return (n / 1000).toFixed(1) + 'k';
    return String(n);
  }

  function escapeHTML(str) {
    return String(str || '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  }

  function parseTagTokens(text) {
    return String(text || '')
      .split(/[\s,，\r\n]+/)
      .map((s) => s.trim().toLowerCase().replace(/^-+/, ''))
      .filter(Boolean);
  }

  function dedupTags(list) {
    const out = [];
    const seen = new Set();
    for (const raw of list || []) {
      for (const tok of parseTagTokens(raw)) {
        if (!seen.has(tok)) { seen.add(tok); out.push(tok); }
      }
    }
    return out;
  }

  function hasCJK(str) {
    return /[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af]/.test(str || '');
  }

  function mergeTranslations(obj) {
    if (!obj || typeof obj !== 'object') return;
    for (const [k, v] of Object.entries(obj)) {
      if (k && v) state.tagTranslations.set(k.toLowerCase(), v);
    }
  }

  function getTagZH(tag) {
    return tag ? (state.tagTranslations.get(String(tag).toLowerCase()) || '') : '';
  }

  async function ensureTranslations(tags) {
    const missing = [];
    for (const t of tags || []) {
      const k = String(t || '').toLowerCase();
      if (k && !state.tagTranslations.has(k)) missing.push(k);
    }
    if (missing.length === 0) return;
    try {
      const res = await apiJSON('/api/translate-tags', { method: 'POST', body: JSON.stringify({ tags: missing }) });
      mergeTranslations(res.translations);
    } catch {}
  }

  function showToast(msg, type = 'info') {
    const div = document.createElement('div');
    div.className = `toast ${type}`;
    div.textContent = msg;
    el.toastContainer.appendChild(div);
    setTimeout(() => {
      div.style.opacity = '0';
      div.style.transition = 'opacity 0.2s';
      setTimeout(() => div.remove(), 220);
    }, 2600);
  }

  function ratingLabel(r) {
    switch (r) {
      case 'g': return 'G 全年龄';
      case 's': return 'S 敏感';
      case 'q': return 'Q 可疑';
      case 'e': return 'E R18';
      default: return (r || '?').toUpperCase();
    }
  }

  // =========================================================================
  // Floating iOS 26 Liquid Glass Nav Dock (Press-and-Drag Lens + Persistent Search)
  // Downward Filter Popover (with Rating Illustrations) & Settings Drawer
  // =========================================================================
  let navLensDragging = false;
  let suppressNextNavClickUntil = 0;

  function getVisibleNavButtons() {
    const list = [el.railHomeBtn];
    if (state.hasSearched && el.railResultsBtn) list.push(el.railResultsBtn);
    list.push(el.railSettingsBtn);
    return list.filter(Boolean);
  }

  function getActiveNavButton() {
    if (state.drawerOpen) return el.railSettingsBtn;
    if (state.hasSearched && state.currentView === 'results') return el.railResultsBtn;
    return el.railHomeBtn;
  }

  function positionNavGlassLens(immediate = false) {
    const lens = el.navGlassLens;
    const dock = el.floatingNavDock;
    if (!lens || !dock || navLensDragging) return;
    const targetBtn = getActiveNavButton();
    if (!targetBtn) return;
    const y = targetBtn.offsetTop;
    if (immediate) {
      const prevTrans = lens.style.transition;
      lens.style.transition = 'none';
      lens.style.transform = `translate3d(0, ${y}px, 0) scale(1)`;
      lens.classList.add('ready');
      void lens.offsetWidth;
      lens.style.transition = prevTrans;
    } else {
      lens.style.transform = `translate3d(0, ${y}px, 0) scale(1)`;
      lens.classList.add('ready');
    }
  }

  function syncRailHighlight() {
    if (el.railResultsBtn) {
      el.railResultsBtn.classList.toggle('nav-slot-hidden', !state.hasSearched);
    }
    const activeBtn = getActiveNavButton();
    [el.railHomeBtn, el.railResultsBtn, el.railSettingsBtn].forEach((btn) => {
      if (!btn) return;
      const isAct = btn === activeBtn;
      btn.classList.toggle('active', isAct);
      btn.classList.toggle('drawer-active', isAct && btn === el.railSettingsBtn);
    });
    positionNavGlassLens(false);
    // Re-sync after middle "搜索" slot expand/collapse animation settles
    setTimeout(() => positionNavGlassLens(false), 300);
  }

  function activateNavKey(key) {
    if (key === 'home') {
      goHome();
    } else if (key === 'results') {
      showSearchResults();
    } else if (key === 'settings') {
      if (state.drawerOpen) closeDrawer();
      else openSidebarTab('settings');
    }
  }

  function initFloatingNavDockDrag() {
    const dock = el.floatingNavDock;
    const lens = el.navGlassLens;
    if (!dock || !lens) return;

    let pointerDown = false;
    let pointerId = -1;
    let startY = 0;
    let dragActive = false;
    let captured = false;
    let holdTimer = null;
    let pressedBtn = null;
    let hoveredBtn = null;

    const getBounds = () => {
      const btns = getVisibleNavButtons();
      if (btns.length === 0) return { minY: 7, maxY: 7, btns };
      const minY = btns[0].offsetTop;
      const maxY = btns[btns.length - 1].offsetTop;
      return { minY, maxY, btns };
    };

    const setHoveredBtn = (btn) => {
      if (hoveredBtn === btn) return;
      if (hoveredBtn) hoveredBtn.classList.remove('drag-hover');
      hoveredBtn = btn;
      if (hoveredBtn) hoveredBtn.classList.add('drag-hover');
    };

    const moveLensToClientY = (clientY) => {
      const dockRect = dock.getBoundingClientRect();
      const lensH = lens.offsetHeight || 50;
      const { minY, maxY, btns } = getBounds();
      let rawY = clientY - dockRect.top - lensH / 2;
      // Soft iOS rubber-band damping beyond dock ends
      if (rawY < minY) rawY = minY - (minY - rawY) * 0.22;
      else if (rawY > maxY) rawY = maxY + (rawY - maxY) * 0.22;

      lens.style.transform = `translate3d(0, ${rawY.toFixed(1)}px, 0) scale(1.16, 1.10)`;

      const lensCenterY = rawY + lensH / 2;
      let nearest = btns[0] || null;
      let bestDist = Infinity;
      for (const b of btns) {
        const c = b.offsetTop + b.offsetHeight / 2;
        const d = Math.abs(c - lensCenterY);
        if (d < bestDist) {
          bestDist = d;
          nearest = b;
        }
      }
      setHoveredBtn(nearest);
    };

    const engageDrag = (clientY) => {
      if (dragActive) return;
      dragActive = true;
      navLensDragging = true;
      if (!captured && pointerId >= 0) {
        try {
          dock.setPointerCapture(pointerId);
          captured = true;
        } catch {}
      }
      dock.classList.add('is-dragging');
      lens.classList.add('is-dragging', 'ready');
      moveLensToClientY(clientY);
    };

    // Only capture pointer once drag/hold actually engages, so quick clicks hit child <button> natively!
    dock.addEventListener('pointerdown', (e) => {
      if (e.button !== 0) return;
      pointerDown = true;
      pointerId = e.pointerId;
      startY = e.clientY;
      dragActive = false;
      captured = false;
      pressedBtn = e.target.closest('.floating-nav-btn');
      hoveredBtn = pressedBtn;
      clearTimeout(holdTimer);
      holdTimer = setTimeout(() => {
        if (pointerDown) engageDrag(startY);
      }, 180);
    });

    window.addEventListener('pointermove', (e) => {
      if (!pointerDown || e.pointerId !== pointerId) return;
      if (!dragActive && Math.abs(e.clientY - startY) >= 6) {
        clearTimeout(holdTimer);
        engageDrag(e.clientY);
      } else if (dragActive) {
        moveLensToClientY(e.clientY);
      }
    });

    const finishDrag = (e, cancelled = false) => {
      if (!pointerDown || (e && e.pointerId !== pointerId)) return;
      clearTimeout(holdTimer);
      const wasDragging = dragActive;
      const target = hoveredBtn;
      const originBtn = pressedBtn;
      const releaseId = pointerId;
      const wasCaptured = captured;
      pointerDown = false;
      dragActive = false;
      captured = false;
      navLensDragging = false;
      pressedBtn = null;
      pointerId = -1;
      dock.classList.remove('is-dragging');
      lens.classList.remove('is-dragging');
      setHoveredBtn(null);
      if (wasCaptured && releaseId >= 0) {
        try { dock.releasePointerCapture(releaseId); } catch {}
      }

      if (wasDragging) {
        suppressNextNavClickUntil = performance.now() + 280;
        if (!cancelled && target && target.dataset.nav) {
          activateNavKey(target.dataset.nav);
        } else {
          positionNavGlassLens(false);
        }
      } else if (!cancelled && originBtn && originBtn.dataset.nav) {
        // Normal quick click: if pointerup drifted slightly outside the button onto dock padding,
        // native <button> click won't fire, so activate it cleanly here; otherwise let native click fire.
        const upBtn = e && e.target && e.target.closest ? e.target.closest('.floating-nav-btn') : null;
        if (upBtn !== originBtn) {
          suppressNextNavClickUntil = performance.now() + 280;
          activateNavKey(originBtn.dataset.nav);
        }
      }
    };

    window.addEventListener('pointerup', (e) => finishDrag(e, false));
    window.addEventListener('pointercancel', (e) => finishDrag(e, true));
  }

  function positionFilterPopover() {
    if (!el.filterToggleBtn || !el.filterPopover || !el.filterSurfaceBg) return;
    const btnRect = el.filterToggleBtn.getBoundingClientRect();
    if (btnRect.width <= 0 || btnRect.height <= 0) return;

    const popW = Math.min(356, window.innerWidth - 32);
    const left = Math.round(Math.max(16, Math.min(btnRect.left, window.innerWidth - popW - 16)));
    const top = Math.round(btnRect.bottom + 10);

    el.filterPopover.style.left = `${left}px`;
    el.filterPopover.style.top = `${top}px`;
    el.filterPopover.style.width = `${popW}px`;

    const popH = Math.max(240, el.filterPopover.offsetHeight || 296);
    el.filterSurfaceBg.style.left = `${left}px`;
    el.filterSurfaceBg.style.top = `${top}px`;
    el.filterSurfaceBg.style.width = `${popW}px`;
    el.filterSurfaceBg.style.height = `${popH}px`;

    if (state.filterOpen && el.ratingIllusStage && el.ratingIllusAnchor) {
      const stageRect = el.ratingIllusStage.getBoundingClientRect();
      const anchorX = Math.round(left + popW - stageRect.left);
      const anchorY = Math.round(top + popH - stageRect.top);
      el.ratingIllusAnchor.style.setProperty('--illus-anchor-x', `${anchorX}px`);
      el.ratingIllusAnchor.style.setProperty('--illus-anchor-y', `${anchorY}px`);
      if (el.illusAnchorMark) el.illusAnchorMark.title = '筛选弹窗右下角位置基准点';
    }
  }

  function positionSettingsIllusAnchor() {
    if (!el.drawerSurfaceBg || !el.ratingIllusStage || !el.ratingIllusAnchor) return;
    const stageRect = el.ratingIllusStage.getBoundingClientRect();
    // Use layout offset geometry (unaffected by open/close CSS scale transform) so anchor never jumps
    const anchorX = Math.round(el.drawerSurfaceBg.offsetLeft + el.drawerSurfaceBg.offsetWidth - stageRect.left);
    const anchorY = Math.round(el.drawerSurfaceBg.offsetTop + el.drawerSurfaceBg.offsetHeight - stageRect.top);
    el.ratingIllusAnchor.style.setProperty('--illus-anchor-x', `${anchorX}px`);
    el.ratingIllusAnchor.style.setProperty('--illus-anchor-y', `${anchorY}px`);
    if (el.illusAnchorMark) el.illusAnchorMark.title = '设置侧边栏右下角位置基准点';
  }

  function syncFilterPopoverUI() {
    if (!el.filterPopover) return;
    if (state.filterOpen) positionFilterPopover();
    el.filterPopover.classList.toggle('open', state.filterOpen);
    if (el.filterSurfaceBg) el.filterSurfaceBg.classList.toggle('open', state.filterOpen);
    if (el.filterBackdrop) el.filterBackdrop.classList.toggle('visible', state.filterOpen);
    if (el.filterToggleBtn) {
      el.filterToggleBtn.classList.toggle('open', state.filterOpen);
      el.filterToggleBtn.setAttribute('aria-expanded', state.filterOpen ? 'true' : 'false');
    }
    if (!state.filterOpen && !state.drawerOpen && state.illusEditing) {
      state.illusEditing = false;
    }
    el.filterPopover.classList.toggle('illus-editing', state.filterOpen && state.illusEditing);
    syncRatingIllustrationsStage();
  }

  function openFilterPopover() {
    if (state.drawerOpen) {
      state.drawerOpen = false;
      syncDrawerUI();
    }
    state.filterOpen = true;
    syncFilterPopoverUI();
    // Re-sync surface height & illustration anchor right after open layout settles
    requestAnimationFrame(() => {
      positionFilterPopover();
      refreshIllustrationAdaptiveTransforms();
    });
  }

  function closeFilterPopover() {
    if (!state.filterOpen && !state.illusEditing) return;
    state.filterOpen = false;
    if (!state.drawerOpen) state.illusEditing = false;
    syncFilterPopoverUI();
  }

  function toggleFilterPopover() {
    if (state.filterOpen) closeFilterPopover();
    else openFilterPopover();
  }

  function syncDrawerUI() {
    el.controlDrawer.classList.toggle('open', state.drawerOpen);
    if (el.drawerSurfaceBg) el.drawerSurfaceBg.classList.toggle('open', state.drawerOpen);
    el.drawerBackdrop.classList.toggle('visible', state.drawerOpen);
    if (!state.drawerOpen && !state.filterOpen && state.illusEditing) {
      state.illusEditing = false;
    }
    el.controlDrawer.classList.toggle('illus-editing', state.drawerOpen && state.illusEditing);
    syncRailHighlight();
    syncRatingIllustrationsStage();
    if (state.drawerOpen) {
      requestAnimationFrame(() => refreshIllustrationAdaptiveTransforms());
    }
  }

  let wakeHomeRipples = null;

  // Switch to Homepage while PRESERVING current search results until next search or app close!
  function goHome() {
    if (state.currentView === 'results' && el.workspaceScroll) {
      state.savedGalleryScrollTop = el.workspaceScroll.scrollTop;
    }
    if (state.lbIndex >= 0) closeLightbox(true);
    state.currentView = 'home';
    state.drawerOpen = false;
    state.filterOpen = false;
    state.illusEditing = false;
    state.qsPanelOpen = false;
    hideAutocomplete();
    el.galleryGrid.classList.add('hidden');
    el.paginationBar.classList.add('hidden');
    el.statusBanner.classList.add('hidden');
    if (el.statusToolbarLeft) el.statusToolbarLeft.classList.add('hidden');
    el.errorState.classList.add('hidden');
    el.welcomeState.classList.remove('hidden');
    el.workspace.classList.add('is-home');
    resetScrollTopBtnState();
    if (el.workspaceScroll) el.workspaceScroll.scrollTo({ top: 0, behavior: 'instant' });
    updateQuickSearchUI();
    syncFilterPopoverUI();
    syncDrawerUI();
    if (typeof wakeHomeRipples === 'function') wakeHomeRipples();
  }

  // Return instantaneously to preserved search results (triggered by middle "搜索" dock button)
  function showSearchResults() {
    if (!state.hasSearched) return;
    state.currentView = 'results';
    state.drawerOpen = false;
    state.filterOpen = false;
    state.illusEditing = false;
    hideAutocomplete();
    el.welcomeState.classList.add('hidden');
    el.workspace.classList.remove('is-home');
    el.errorState.classList.add('hidden');
    el.galleryGrid.classList.remove('hidden');
    el.statusBanner.classList.remove('hidden');
    el.paginationBar.classList.remove('hidden');
    if (el.statusToolbarLeft) {
      const hasNotice = el.statusBannerText.innerHTML.trim() !== '' || el.statusBannerActions.childElementCount > 0;
      el.statusToolbarLeft.classList.toggle('hidden', !hasNotice);
    }
    syncFilterPopoverUI();
    syncDrawerUI();
    requestAnimationFrame(() => {
      relayoutMasonryIfNeeded(false);
      if (el.workspaceScroll) {
        el.workspaceScroll.scrollTo({ top: state.savedGalleryScrollTop || 0, behavior: 'instant' });
        markGalleryScrolling();
      }
    });
  }

  function prepareTabData(tabName) {
    if (tabName === 'settings') {
      populateSettingsForm();
      syncBlockedTabFromState();
    }
  }

  function openSidebarTab(tabName) {
    if (tabName === 'search') {
      openFilterPopover();
      return;
    }
    const focusBlocked = tabName === 'blocked';
    if (state.filterOpen) closeFilterPopover();
    state.drawerOpen = true;
    prepareTabData('settings');
    syncDrawerUI();
    if (focusBlocked && el.blockedTagInput) setTimeout(() => el.blockedTagInput.focus(), 80);
  }

  function handleRailTabClick(tabName) {
    if (performance.now() < suppressNextNavClickUntil) return;
    if (tabName === 'settings') {
      if (state.drawerOpen) closeDrawer();
      else openSidebarTab('settings');
      return;
    }
    openSidebarTab(tabName);
  }

  function closeDrawer() {
    if (!state.drawerOpen && !state.illusEditing) return;
    state.drawerOpen = false;
    if (!state.filterOpen) state.illusEditing = false;
    hideAutocomplete();
    hideBlockedAutocomplete();
    syncDrawerUI();
  }

  // Floating Bottom-Right Download Tray
  function syncFabTrayUI() {
    el.fabTray.classList.toggle('hidden', !state.fabTrayOpen);
    el.trayCartPane.classList.toggle('hidden', state.fabTrayTab !== 'cart');
    el.trayQueuePane.classList.toggle('hidden', state.fabTrayTab !== 'queue');
    el.fabTray.querySelectorAll('.fab-tray-tab').forEach((btn) => {
      btn.classList.toggle('active', btn.dataset.tray === state.fabTrayTab);
    });
    if (state.fabTrayOpen) {
      if (state.fabTrayTab === 'cart') renderCartDrawer();
      else renderTasksDrawer(state.dlStatus);
    }
  }

  // Bootstrap
  async function bootstrap() {
    state.drawerOpen = false;
    state.filterOpen = false;
    syncFilterPopoverUI();
    syncDrawerUI();
    initFloatingNavDockDrag();
    requestAnimationFrame(() => positionNavGlassLens(true));

    try {
      const data = await apiJSON('/api/bootstrap');
      state.config = data.config;
      state.sources = Array.isArray(data.sources) ? data.sources : [];
      state.sourceId = state.config.sourceId || (state.sources[0]?.id || 'danbooru');
      state.proxy = data.proxy;
      state.configPath = data.configPath || '';
      state.cacheDir = data.cacheDir || '';

      state.ratings = new Set(state.config.defaultRatings || ['g', 's']);
      state.mediaType = state.config.defaultMediaType || 'all';
      state.blockedTags = dedupTags(state.config.blockedTags || []);
      state.blockedDraft = [...state.blockedTags];
      state.quickSearches = Array.isArray(state.config.quickSearches) ? [...state.config.quickSearches] : [];
      state.ratingIllustrations = (state.config.ratingIllustrations && typeof state.config.ratingIllustrations === 'object')
        ? { ...state.config.ratingIllustrations }
        : {};
      state.filterIllustrations = Array.isArray(state.config.filterIllustrations)
        ? state.config.filterIllustrations.map((x) => ({ ...x }))
        : [];
      state.settingsIllustrations = Array.isArray(state.config.settingsIllustrations)
        ? state.config.settingsIllustrations.map((x) => ({ ...x }))
        : [];
      state.showTagTranslation = state.config.showTagTranslation !== false;
      state.themeMode = state.config.themeMode === 'light' ? 'light' : 'dark';
      state.windowBackdropOpacity = typeof state.config.windowBackdropOpacity === 'number'
        ? Math.max(0, Math.min(95, Math.round(state.config.windowBackdropOpacity)))
        : 36;
      applyBackdropOpacity(state.windowBackdropOpacity);
      applyThemeMode(state.themeMode);
      state.perPage = state.config.perPage || 40;
      mergeTranslations(data.tagTranslations);

      syncPerPageSelect();
      populateSettingsForm();

      renderProxyPill(data.proxy, data.proxyError);
      renderSourcePickerUI();
      syncFilterUI();
      updateBlockedBadgeUI();
      updateQuickSearchUI();
      renderIllustrationSlots();
      syncRatingIllustrationsStage();
      updateTranslateToggleUI();
      updateResolvedDirPreview();
      updateSelectionUI();

      if (data.downloadStatus && data.downloadStatus.total > 0) {
        applyDownloadStatus(data.downloadStatus);
        if (data.downloadStatus.active) startDownloadPolling();
      }
    } catch (err) {
      showToast('初始化失败: ' + err.message, 'err');
    }
  }

  function syncPerPageSelect() {
    const allowed = ['20', '40', '60', '100'];
    const valStr = String(state.perPage);
    if (!allowed.includes(valStr)) {
      let customOpt = el.perPageSelect.querySelector('option[data-custom="1"]');
      if (!customOpt) {
        customOpt = document.createElement('option');
        customOpt.dataset.custom = '1';
        el.perPageSelect.appendChild(customOpt);
      }
      customOpt.value = valStr;
      customOpt.textContent = `${valStr} 张`;
    }
    el.perPageSelect.value = valStr;
  }

  function renderProxyPill(proxyInfo, proxyErr) {
    if (proxyErr) {
      el.proxyDot.className = 'status-dot err';
      el.proxyStatusText.textContent = '代理配置无效';
      return;
    }
    if (!proxyInfo) return;
    if (proxyInfo.url) {
      el.proxyDot.className = 'status-dot';
      el.proxyStatusText.textContent = `${proxyInfo.source}: ${proxyInfo.url.replace(/^https?:\/\//, '')}`;
    } else {
      el.proxyDot.className = 'status-dot warn';
      el.proxyStatusText.textContent = proxyInfo.source || '直连';
    }
  }

  function getSupportedRatingsSet(src = getActiveSourceInfo()) {
    const list = Array.isArray(src?.supportedRatings) && src.supportedRatings.length > 0
      ? src.supportedRatings
      : (src?.sfwOnly ? ['g'] : ['g', 's', 'q', 'e']);
    return new Set(list.map((r) => String(r).toLowerCase()));
  }

  function getEffectiveActiveRatings(src = getActiveSourceInfo()) {
    const supported = getSupportedRatingsSet(src);
    const active = new Set();
    for (const r of state.ratings) {
      if (supported.has(r)) active.add(r);
    }
    if (active.size === 0) {
      for (const r of supported) active.add(r);
    }
    return active;
  }

  function syncFilterUI() {
    const src = getActiveSourceInfo();
    const supported = getSupportedRatingsSet(src);
    const effective = getEffectiveActiveRatings(src);

    el.ratingChips.querySelectorAll('.chip').forEach((btn) => {
      const r = btn.dataset.rating;
      const isSupported = supported.has(r);
      btn.classList.toggle('disabled', !isSupported);
      btn.setAttribute('aria-disabled', isSupported ? 'false' : 'true');
      btn.classList.toggle('active', isSupported && effective.has(r));
      btn.title = isSupported ? '' : `${src.name} 不支持「${RATING_NAMES[r] || r.toUpperCase()}」分级`;
    });

    if (el.ratingSfwBadge) {
      const allFour = supported.size >= 4;
      if (allFour) {
        el.ratingSfwBadge.classList.add('hidden');
      } else {
        const order = ['g', 's', 'q', 'e'].filter((r) => supported.has(r)).map((r) => r.toUpperCase());
        const supportsR18 = supported.has('e');
        el.ratingSfwBadge.textContent = supportsR18
          ? `支持 ${order.join(' / ')}`
          : (order.length === 1 && order[0] === 'G' ? '仅支持全年龄 G' : `仅支持 ${order.join(' / ')}（无 R18）`);
        el.ratingSfwBadge.classList.toggle('partial', supportsR18);
        el.ratingSfwBadge.classList.remove('hidden');
      }
    }

    el.mediaTypeGroup.querySelectorAll('.seg-btn').forEach((btn) => {
      btn.classList.toggle('active', btn.dataset.media === state.mediaType);
    });
  }

  function updateBlockedBadgeUI() {
    if (el.blockedListCount && state.activeTab !== 'settings') {
      el.blockedListCount.textContent = String(state.blockedTags.length);
    }
  }

  function updateTranslateToggleUI() {
    if (el.cfgShowTagTranslation) {
      el.cfgShowTagTranslation.checked = !!state.showTagTranslation;
    }
  }

  // Native Windows 11 Frameless DWM + Mica Bridge
  function postNativeWindow(cmd) {
    try {
      if (window.chrome && window.chrome.webview && typeof window.chrome.webview.postMessage === 'function') {
        window.chrome.webview.postMessage(cmd);
      }
    } catch {}
  }

  function applyNativeWindowState(info) {
    if (!info || !info.frameless) return;
    const root = document.documentElement;
    root.classList.add('native-frameless');
    root.classList.toggle('native-mica', !!info.mica);
    root.classList.toggle('native-acrylic', !!info.mica && info.backdrop === 'acrylic');
    root.classList.toggle('native-maximized', !!info.maximized);
    root.classList.toggle('native-unfocused', info.focused === false);

    if (el.winMaxIcon && el.winRestoreIcon && el.winMaxBtn) {
      el.winMaxIcon.classList.toggle('hidden', !!info.maximized);
      el.winRestoreIcon.classList.toggle('hidden', !info.maximized);
      el.winMaxBtn.title = info.maximized ? '向下还原' : '最大化';
      el.winMaxBtn.setAttribute('aria-label', info.maximized ? '向下还原' : '最大化');
    }
    if (el.cfgBackdropRow) {
      el.cfgBackdropRow.classList.remove('hidden');
    }
    if (el.cfgWindowBackdrop && info.backdrop) {
      el.cfgWindowBackdrop.value = info.backdrop;
    }
    syncBackdropOpacityRowVisibility();
  }

  function applyBackdropOpacity(pct) {
    const clean = Math.max(0, Math.min(95, Math.round(Number(pct) || 0)));
    state.windowBackdropOpacity = clean;
    document.documentElement.style.setProperty('--backdrop-alpha', (clean / 100).toFixed(2));
    if (el.cfgBackdropOpacity) el.cfgBackdropOpacity.value = String(clean);
    if (el.cfgBackdropOpacityVal) el.cfgBackdropOpacityVal.textContent = `${clean}%`;
  }

  function syncBackdropOpacityRowVisibility() {
    if (!el.cfgBackdropOpacityRow) return;
    const isFrameless = document.documentElement.classList.contains('native-frameless');
    const mode = el.cfgWindowBackdrop ? el.cfgWindowBackdrop.value : (state.config?.windowBackdrop || 'mica');
    el.cfgBackdropOpacityRow.classList.toggle('hidden', !isFrameless || mode === 'none');
  }

  function initNativeWindowBridge() {
    window.__onNativeWindowState = (info) => applyNativeWindowState(info);
    if (window.__NATIVE_WIN__ && window.__NATIVE_WIN__.frameless) {
      applyNativeWindowState(window.__NATIVE_WIN__);
    } else if (window.chrome && window.chrome.webview) {
      postNativeWindow('win:sync');
    }

    if (el.titlebarDrag) {
      el.titlebarDrag.addEventListener('pointerdown', (e) => {
        if (e.button !== 0) return;
        e.preventDefault();
        if (e.detail >= 2) {
          postNativeWindow('win:toggleMax');
        } else {
          postNativeWindow('win:drag');
        }
      });
    }
    if (el.winMinBtn) el.winMinBtn.addEventListener('click', () => postNativeWindow('win:min'));
    if (el.winMaxBtn) el.winMaxBtn.addEventListener('click', () => postNativeWindow('win:toggleMax'));
    if (el.winCloseBtn) el.winCloseBtn.addEventListener('click', () => postNativeWindow('win:close'));

    if (el.winResizeHandles) {
      el.winResizeHandles.addEventListener('pointerdown', (e) => {
        if (e.button !== 0) return;
        const edge = e.target.closest('.win-resize-edge');
        if (!edge || !edge.dataset.resize) return;
        e.preventDefault();
        e.stopPropagation();
        postNativeWindow('win:resize:' + edge.dataset.resize);
      });
    }
  }

  // Theme Mode & Smooth Zero-Flash Theme Reveal
  let activeThemeTransition = null;

  function applyThemeMode(mode, syncNative = true) {
    const clean = mode === 'light' ? 'light' : 'dark';
    state.themeMode = clean;
    document.documentElement.setAttribute('data-theme', clean);
    if (el.cfgThemeGroup) {
      el.cfgThemeGroup.querySelectorAll('.seg-btn').forEach((btn) => {
        btn.classList.toggle('active', btn.dataset.themeChoice === clean);
      });
    }
    if (syncNative) {
      postNativeWindow('win:theme:' + clean);
    }
  }

  function persistThemeConfig(nextMode) {
    if (state.config) {
      state.config.themeMode = nextMode;
      apiJSON('/api/settings', { method: 'POST', body: JSON.stringify(state.config) }).catch(() => {});
    }
  }

  function computeCalibratedOldBacking(fromMode) {
    const root = document.documentElement;
    const isAcrylic = root.classList.contains('native-acrylic');
    const alpha = Math.max(0, Math.min(0.95, (state.windowBackdropOpacity ?? 36) / 100));
    if (isAcrylic) {
      if (fromMode === 'light') {
        const a = Math.min(0.92, Math.max(0.46, 0.42 + alpha * 0.52));
        return `rgba(238, 240, 244, ${a.toFixed(2)})`;
      }
      const a = Math.min(0.95, Math.max(0.74, 0.72 + alpha * 0.24));
      return `rgba(18, 19, 24, ${a.toFixed(2)})`;
    }
    // Mica / Mica Alt
    if (fromMode === 'light') {
      const a = Math.min(0.96, 0.88 + alpha * 0.08);
      return `rgba(244, 244, 246, ${a.toFixed(2)})`;
    }
    const a = Math.min(0.96, 0.90 + alpha * 0.06);
    return `rgba(19, 20, 25, ${a.toFixed(2)})`;
  }

  function toggleThemeWithReveal(clickEvent, forcedMode = '') {
    const fromMode = state.themeMode;
    const nextMode = (forcedMode === 'dark' || forcedMode === 'light')
      ? forcedMode
      : (fromMode === 'dark' ? 'light' : 'dark');
    if (nextMode === fromMode) return;

    const root = document.documentElement;
    const canAnimate = typeof document.startViewTransition === 'function' &&
      !window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (!canAnimate) {
      applyThemeMode(nextMode, true);
      persistThemeConfig(nextMode);
      return;
    }

    if (activeThemeTransition) {
      try { activeThemeTransition.skipTransition(); } catch {}
      activeThemeTransition = null;
    }

    const originRect = el.cfgThemeGroup ? el.cfgThemeGroup.getBoundingClientRect() : null;
    const x = clickEvent?.clientX || (originRect && originRect.width > 0 ? originRect.left + originRect.width / 2 : window.innerWidth / 2);
    const y = clickEvent?.clientY || (originRect && originRect.height > 0 ? originRect.top + originRect.height / 2 : window.innerHeight / 2);
    const maxRadius = Math.hypot(
      Math.max(x, window.innerWidth - x),
      Math.max(y, window.innerHeight - y)
    );

    const isMica = root.classList.contains('native-mica');
    root.classList.remove('vt-mica-crossfade');
    if (isMica) {
      root.style.setProperty('--vt-old-bg', computeCalibratedOldBacking(fromMode));
      root.classList.add('vt-mica-crossfade');
    }

    // Keep callback 100% synchronous and defer Win32 DWM dark-mode switch until transition.ready
    // (when ::view-transition-old is already mounted with calibrated backing), eliminating the 1-frame flash.
    const transition = document.startViewTransition(() => {
      root.classList.add('theme-no-transition');
      applyThemeMode(nextMode, !isMica);
      void root.offsetWidth;
      root.classList.remove('theme-no-transition');
    });
    activeThemeTransition = transition;

    transition.ready.then(() => {
      if (isMica) {
        postNativeWindow('win:theme:' + nextMode);
        const easing = 'cubic-bezier(0.32, 0, 0.22, 1)';
        root.animate(
          { opacity: [1, 0] },
          {
            duration: 660,
            easing,
            fill: 'forwards',
            pseudoElement: '::view-transition-old(root)',
          }
        );
        root.animate(
          { opacity: [0, 1] },
          {
            duration: 660,
            easing,
            fill: 'forwards',
            pseudoElement: '::view-transition-new(root)',
          }
        );
      } else {
        root.animate(
          {
            clipPath: [
              `circle(0px at ${x}px ${y}px)`,
              `circle(${maxRadius}px at ${x}px ${y}px)`,
            ],
          },
          {
            duration: 720,
            easing: 'cubic-bezier(0.22, 1, 0.36, 1)',
            fill: 'forwards',
            pseudoElement: '::view-transition-new(root)',
          }
        );
      }
    }).catch(() => {
      if (isMica) postNativeWindow('win:theme:' + nextMode);
    });

    transition.finished.finally(() => {
      root.classList.remove('vt-mica-crossfade', 'theme-no-transition');
      if (activeThemeTransition === transition) activeThemeTransition = null;
      persistThemeConfig(nextMode);
    });
  }

  function spawnButtonRipple(btn, e) {
    const rect = btn.getBoundingClientRect();
    const size = Math.max(rect.width, rect.height);
    const ripple = document.createElement('span');
    ripple.className = 'btn-ripple';
    ripple.style.width = `${size}px`;
    ripple.style.height = `${size}px`;
    ripple.style.left = `${(e.clientX - rect.left) - size / 2}px`;
    ripple.style.top = `${(e.clientY - rect.top) - size / 2}px`;
    btn.appendChild(ripple);
    setTimeout(() => ripple.remove(), 540);
  }

  // Multi-Source Adapter Switcher (placed in front of search bar)
  function postSelectionKey(post) {
    if (!post) return '';
    return `${post.sourceId || state.sourceId || 'danbooru'}:${post.id}`;
  }

  function getActiveSourceInfo() {
    return state.sources.find((s) => s.id === state.sourceId) || state.sources[0] || {
      id: 'danbooru',
      name: 'Danbooru',
      shortName: 'Danbooru',
      badge: '全分级',
      sfwOnly: false,
      supportedRatings: ['g', 's', 'q', 'e'],
      accent: '#e79821',
    };
  }

  function toggleSourceMenu(forceOpen) {
    const next = typeof forceOpen === 'boolean' ? forceOpen : !state.sourceMenuOpen;
    state.sourceMenuOpen = next;
    if (el.sourcePickerMenu) el.sourcePickerMenu.classList.toggle('hidden', !next);
    if (el.sourcePickerBtn) {
      el.sourcePickerBtn.classList.toggle('open', next);
      el.sourcePickerBtn.setAttribute('aria-expanded', next ? 'true' : 'false');
    }
    if (next) hideAutocomplete();
  }

  function renderSourcePickerUI() {
    const active = getActiveSourceInfo();
    if (el.sourcePickerDot) el.sourcePickerDot.style.background = active.accent || 'var(--accent)';
    if (el.sourcePickerLabel) el.sourcePickerLabel.textContent = active.shortName || active.name || 'Danbooru';
    if (el.sourcePickerBtn) {
      el.sourcePickerBtn.title = `当前图源：${active.name}（${active.badge}）· 点击切换`;
    }
    if (!el.sourcePickerMenu) return;

    el.sourcePickerMenu.innerHTML = '';
    for (const src of state.sources) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'source-option' + (src.id === state.sourceId ? ' active' : '');
      btn.setAttribute('role', 'option');
      btn.setAttribute('aria-selected', src.id === state.sourceId ? 'true' : 'false');
      btn.innerHTML = `
        <span class="source-option-dot" style="background:${escapeHTML(src.accent || '#e79821')}"></span>
        <span class="source-option-body">
          <span class="source-option-top">
            <span class="source-option-name">${escapeHTML(src.name)}</span>
            <span class="source-option-badge ${src.sfwOnly ? 'sfw' : ''}">${escapeHTML(src.badge || '')}</span>
          </span>
          <span class="source-option-desc">${escapeHTML(src.description || '')}</span>
        </span>
        ${src.id === state.sourceId ? '<span class="source-option-check">✓</span>' : ''}
      `;
      btn.addEventListener('click', () => selectSource(src.id));
      el.sourcePickerMenu.appendChild(btn);
    }
  }

  async function selectSource(nextId) {
    toggleSourceMenu(false);
    if (!nextId || nextId === state.sourceId) return;
    state.sourceId = nextId;
    renderSourcePickerUI();
    syncFilterUI();
    hideAutocomplete();

    if (state.config) {
      state.config.sourceId = nextId;
      apiJSON('/api/settings', { method: 'POST', body: JSON.stringify(state.config) }).catch(() => {});
    }

    const src = getActiveSourceInfo();
    const supported = getSupportedRatingsSet(src);
    const hasOverlap = Array.from(state.ratings).some((r) => supported.has(r));
    if (state.hasSearched) {
      showToast(
        hasOverlap
          ? `已切换图源：${src.name}，正在刷新...`
          : `已切换至 ${src.name}（不支持原选分级，已自动按该站可用分级刷新）`
      );
      startNewSearch(false);
    } else {
      showToast(`已切换图源：${src.name}（${src.badge}）`, 'ok');
    }
  }

  // Quick Searches (Saved Shortcut Tags)
  function normalizeQueryStr(raw) {
    return String(raw || '').trim().replace(/\s+/g, ' ');
  }

  function isQuerySaved(rawQuery) {
    const clean = normalizeQueryStr(rawQuery).toLowerCase();
    if (!clean) return false;
    return state.quickSearches.some((item) => normalizeQueryStr(item.query).toLowerCase() === clean);
  }

  function updateStarButtonUI() {
    const starred = isQuerySaved(el.tagInput.value);
    el.starSearchBtn.classList.toggle('starred', starred);
    el.starSearchBtn.title = starred ? '已在快捷搜索中（点击取消收藏）' : '收藏当前搜索词到快捷搜索';
  }

  function updateQuickSearchUI() {
    const count = state.quickSearches.length;
    el.quickSearchCountBadge.textContent = String(count);
    el.quickSearchCountBadge.classList.toggle('hidden', count === 0);
    el.qsPanelCount.textContent = String(count);
    el.rightDrawerToggleBtn.classList.toggle('open', state.qsPanelOpen);
    el.rightQuickDrawer.classList.toggle('open', state.qsPanelOpen);
    el.rightDrawerBackdrop.classList.toggle('visible', state.qsPanelOpen);
    el.rightAddBox.classList.toggle('hidden', !state.rightAddOpen);
    updateStarButtonUI();
    renderQuickSearchList();
    renderHomeSavedTags();
  }

  function renderHomeSavedTags() {
    const topFive = state.quickSearches.slice(0, 5);
    el.homeSavedTagsRow.classList.toggle('hidden', topFive.length === 0);
    if (topFive.length === 0) return;
    el.homeSavedTagsList.innerHTML = '';
    for (const item of topFive) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'starter-tag starter-tag-saved';
      const tokens = item.query.split(/\s+/);
      const singleZH = state.showTagTranslation && !item.name && tokens.length === 1 ? getTagZH(tokens[0]) : '';
      const label = item.name || item.query;
      const sub = item.name ? item.query : singleZH;
      btn.innerHTML = sub ? `${escapeHTML(label)} <small>${escapeHTML(sub)}</small>` : escapeHTML(label);
      btn.title = `点击立即搜索：${item.query}`;
      btn.addEventListener('click', () => {
        el.tagInput.value = item.query;
        el.clearSearchBtn.classList.toggle('hidden', !item.query);
        startNewSearch(true);
      });
      el.homeSavedTagsList.appendChild(btn);
    }
  }

  function renderQuickSearchList() {
    if (state.quickSearches.length === 0) {
      el.qsList.innerHTML = '<div class="bookmark-empty">还没有收藏任何快捷书签。<br>点击顶部 <strong>+</strong> 或搜索框旁的 <strong>★</strong> 即可保存常用搜索词。</div>';
      return;
    }
    el.qsList.innerHTML = '';
    state.quickSearches.forEach((item, idx) => {
      const row = document.createElement('div');
      row.className = 'bookmark-row';

      const tokens = item.query.split(/\s+/);
      const singleZH = state.showTagTranslation && !item.name && tokens.length === 1 ? getTagZH(tokens[0]) : '';
      const title = item.name || (singleZH ? `${item.query} · ${singleZH}` : item.query);
      const sub = item.name ? item.query : '';

      const mainBtn = document.createElement('button');
      mainBtn.type = 'button';
      mainBtn.className = 'bookmark-row-main';
      mainBtn.title = `点击直接搜索：${item.query}`;
      mainBtn.innerHTML = sub
        ? `<span class="bookmark-row-title">${escapeHTML(title)}</span><span class="bookmark-row-sub">${escapeHTML(sub)}</span>`
        : `<span class="bookmark-row-title">${escapeHTML(title)}</span>`;
      mainBtn.addEventListener('click', () => {
        el.tagInput.value = item.query;
        el.clearSearchBtn.classList.toggle('hidden', !item.query);
        state.qsPanelOpen = false;
        updateQuickSearchUI();
        startNewSearch(true);
      });

      const tools = document.createElement('div');
      tools.className = 'bookmark-row-tools';
      if (idx > 0) {
        const pinBtn = document.createElement('button');
        pinBtn.type = 'button';
        pinBtn.className = 'bookmark-tool-btn';
        pinBtn.title = '置顶（优先展示在首页前 5 收藏栏）';
        pinBtn.textContent = '↑';
        pinBtn.addEventListener('click', (e) => {
          e.stopPropagation();
          moveQuickSearchToTop(item.query);
        });
        tools.appendChild(pinBtn);
      }

      const delBtn = document.createElement('button');
      delBtn.type = 'button';
      delBtn.className = 'bookmark-tool-btn del';
      delBtn.title = '删除书签';
      delBtn.innerHTML = '&times;';
      delBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        removeQuickSearch(item.query);
      });
      tools.appendChild(delBtn);

      row.appendChild(mainBtn);
      row.appendChild(tools);
      el.qsList.appendChild(row);
    });
  }

  async function moveQuickSearchToTop(rawQuery) {
    const clean = normalizeQueryStr(rawQuery).toLowerCase();
    const target = state.quickSearches.find((x) => normalizeQueryStr(x.query).toLowerCase() === clean);
    if (!target) return;
    const rest = state.quickSearches.filter((x) => normalizeQueryStr(x.query).toLowerCase() !== clean);
    await persistQuickSearches([target, ...rest]);
    showToast('已置顶到书签首位', 'ok');
  }

  // =========================================================================
  // PC Custom Illustrations (Filter Fixed-Size + Settings Window-Adaptive)
  // =========================================================================
  const RATING_NAMES = { g: 'G 全年龄', s: 'S 敏感', q: 'Q 可疑', e: 'E R18' };
  const DEFAULT_ILLUS_REF_WIDTH = 1520;
  const DEFAULT_ILLUS_REF_HEIGHT = 960;
  let illusSaveTimer = null;
  let illusResizeRaf = 0;

  function getActiveIllusSurface() {
    if (state.filterOpen) return 'filter';
    if (state.drawerOpen) return 'settings';
    return '';
  }

  function getIllusStageSize() {
    const rect = el.ratingIllusStage ? el.ratingIllusStage.getBoundingClientRect() : null;
    const w = rect && rect.width >= 120 ? rect.width : Math.max(360, window.innerWidth);
    const h = rect && rect.height >= 120 ? rect.height : Math.max(240, window.innerHeight - 38);
    return { w, h };
  }

  // Filter popover has a fixed size -> NEVER scale with window size (always 1.0).
  // Settings drawer resizes with window -> adaptively scale based on refWidth/refHeight!
  function getIllusFitFactor(surface, item) {
    if (surface !== 'settings') return 1;
    const { w: curW, h: curH } = getIllusStageSize();
    const refH = (item && typeof item.refHeight === 'number' && item.refHeight >= 240)
      ? item.refHeight
      : DEFAULT_ILLUS_REF_HEIGHT;
    const rawRefW = (item && typeof item.refWidth === 'number' && item.refWidth >= 320)
      ? item.refWidth
      : DEFAULT_ILLUS_REF_WIDTH;
    const effRefW = Math.min(rawRefW, refH * 1.9);
    const effCurW = Math.min(curW, curH * 1.9);
    const k = Math.min(curH / refH, effCurW / effRefW);
    return Math.max(0.3, Math.min(2.8, k));
  }

  function ensureIllustrationRefForPersist(item) {
    if (!item) return;
    if (!(typeof item.refWidth === 'number' && item.refWidth >= 320)) {
      item.refWidth = DEFAULT_ILLUS_REF_WIDTH;
    }
    if (!(typeof item.refHeight === 'number' && item.refHeight >= 240)) {
      item.refHeight = DEFAULT_ILLUS_REF_HEIGHT;
    }
  }

  function syncIllustrationsFromConfig(cfg) {
    if (!cfg) return;
    state.ratingIllustrations = (cfg.ratingIllustrations && typeof cfg.ratingIllustrations === 'object')
      ? { ...cfg.ratingIllustrations }
      : {};
    state.filterIllustrations = Array.isArray(cfg.filterIllustrations)
      ? cfg.filterIllustrations.map((x) => ({ ...x }))
      : [];
    state.settingsIllustrations = Array.isArray(cfg.settingsIllustrations)
      ? cfg.settingsIllustrations.map((x) => ({ ...x }))
      : [];
  }

  function shortIllusLabel(name, fallback) {
    const clean = String(name || '').trim();
    if (!clean) return fallback;
    return clean.length > 10 ? clean.slice(0, 10) + '…' : clean;
  }

  function resolveIllusByKey(key) {
    if (!key) return null;
    if (key.startsWith('rating:')) {
      const r = key.slice(7);
      const item = state.ratingIllustrations[r];
      if (!item || !item.file) return null;
      return { key, surface: 'filter', kind: 'rating', rating: r, item, label: RATING_NAMES[r] || r.toUpperCase() };
    }
    if (key.startsWith('filter:')) {
      const id = key.slice(7);
      const idx = state.filterIllustrations.findIndex((x) => x && x.id === id && x.file);
      if (idx < 0) return null;
      const item = state.filterIllustrations[idx];
      return { key, surface: 'filter', kind: 'filter', id, index: idx, item, label: `常驻#${idx + 1} ${shortIllusLabel(item.name, '')}`.trim() };
    }
    if (key.startsWith('settings:')) {
      const id = key.slice(9);
      const idx = state.settingsIllustrations.findIndex((x) => x && x.id === id && x.file);
      if (idx < 0) return null;
      const item = state.settingsIllustrations[idx];
      return { key, surface: 'settings', kind: 'settings', id, index: idx, item, label: `设置#${idx + 1} ${shortIllusLabel(item.name, '')}`.trim() };
    }
    return null;
  }

  function getVisibleStageEntries(surface) {
    const entries = [];
    if (surface === 'filter') {
      state.filterIllustrations.forEach((item, idx) => {
        if (item && item.file && item.id) {
          entries.push({
            key: `filter:${item.id}`,
            surface: 'filter',
            kind: 'filter',
            id: item.id,
            index: idx,
            item,
            label: `常驻#${idx + 1}`,
          });
        }
      });
      for (const r of ['g', 's', 'q', 'e']) {
        const item = state.ratingIllustrations[r];
        if (item && item.file && state.ratings.has(r)) {
          entries.push({
            key: `rating:${r}`,
            surface: 'filter',
            kind: 'rating',
            rating: r,
            item,
            label: RATING_NAMES[r],
          });
        }
      }
    } else if (surface === 'settings') {
      state.settingsIllustrations.forEach((item, idx) => {
        if (item && item.file && item.id) {
          entries.push({
            key: `settings:${item.id}`,
            surface: 'settings',
            kind: 'settings',
            id: item.id,
            index: idx,
            item,
            label: `插图#${idx + 1}`,
          });
        }
      });
    }
    return entries;
  }

  function scheduleSaveIllustrations() {
    clearTimeout(illusSaveTimer);
    illusSaveTimer = setTimeout(async () => {
      if (!state.config) return;
      state.config.ratingIllustrations = { ...state.ratingIllustrations };
      state.config.filterIllustrations = state.filterIllustrations.map((x) => ({ ...x }));
      state.config.settingsIllustrations = state.settingsIllustrations.map((x) => ({ ...x }));
      try {
        const res = await apiJSON('/api/settings', { method: 'POST', body: JSON.stringify(state.config) });
        state.config = res.config;
      } catch {}
    }, 350);
  }

  function findIllusNodeByKey(key) {
    if (!el.ratingIllusLayer || !key) return null;
    const nodes = el.ratingIllusLayer.querySelectorAll('.rating-illus-item');
    for (const n of nodes) {
      if (n.dataset.illusKey === key) return n;
    }
    return null;
  }

  function openFilterIllusModal() {
    if (!el.filterIllusModal) return;
    dismissCardHoverPortal(true);
    closeSettingsIllusModal();
    if (state.illusEditing) {
      state.illusEditing = false;
      syncFilterPopoverUI();
      syncDrawerUI();
    }
    renderIllustrationSlots();
    el.filterIllusModal.classList.remove('hidden');
  }

  function closeFilterIllusModal() {
    if (!el.filterIllusModal) return;
    el.filterIllusModal.classList.add('hidden');
  }

  function openSettingsIllusModal() {
    if (!el.settingsIllusModal) return;
    dismissCardHoverPortal(true);
    closeFilterIllusModal();
    if (state.illusEditing) {
      state.illusEditing = false;
      syncFilterPopoverUI();
      syncDrawerUI();
    }
    renderIllustrationSlots();
    el.settingsIllusModal.classList.remove('hidden');
  }

  function closeSettingsIllusModal() {
    if (!el.settingsIllusModal) return;
    el.settingsIllusModal.classList.add('hidden');
  }

  function closeAllIllusModals() {
    closeFilterIllusModal();
    closeSettingsIllusModal();
  }

  function normalizeDegrees(deg) {
    let d = Number(deg) || 0;
    while (d > 180) d -= 360;
    while (d < -180) d += 360;
    return Number(d.toFixed(1));
  }

  function ensureIllustrationDefaults(item) {
    if (!item) return;
    if (typeof item.scale !== 'number' || item.scale <= 0) item.scale = 1;
    if (typeof item.rotation !== 'number' || Number.isNaN(item.rotation)) item.rotation = 0;
    item.flipX = !!item.flipX;
    item.flipY = !!item.flipY;
    if (!item.pivotCustom && !item.pivotX && !item.pivotY) {
      item.pivotX = 50;
      item.pivotY = 50;
      item.pivotCustom = true;
    } else {
      item.pivotX = Math.max(0, Math.min(100, Number(item.pivotX ?? 50)));
      item.pivotY = Math.max(0, Math.min(100, Number(item.pivotY ?? 50)));
      item.pivotCustom = true;
    }
    if (typeof item.opacity !== 'number' || item.opacity <= 0) item.opacity = 1;
  }

  function applyIllustrationTransformToNode(node, item, surface = 'filter') {
    if (!node || !item) return;
    ensureIllustrationDefaults(item);
    const k = getIllusFitFactor(surface, item);
    const defaultOY = surface === 'settings' ? -260 : -150;
    const effOX = (item.offsetX ?? -140) * k;
    const effOY = (item.offsetY ?? defaultOY) * k;
    const effScale = (item.scale || 1) * k;
    node.style.setProperty('--illus-ox', `${effOX.toFixed(1)}px`);
    node.style.setProperty('--illus-oy', `${effOY.toFixed(1)}px`);
    node.style.setProperty('--illus-scale', effScale.toFixed(4));
    node.style.setProperty('--illus-rot', `${item.rotation || 0}deg`);
    node.style.setProperty('--illus-fx', item.flipX ? '-1' : '1');
    node.style.setProperty('--illus-fy', item.flipY ? '-1' : '1');
    node.style.setProperty('--illus-px', `${item.pivotX ?? 50}%`);
    node.style.setProperty('--illus-py', `${item.pivotY ?? 50}%`);
    node.style.opacity = String(item.opacity ?? 1);
  }

  function syncIllusAnchorPosition(surface) {
    if (surface === 'filter') positionFilterPopover();
    else if (surface === 'settings') positionSettingsIllusAnchor();
  }

  function refreshIllustrationAdaptiveTransforms() {
    const surface = getActiveIllusSurface();
    if (!el.ratingIllusStage || !el.ratingIllusLayer || !surface) return;
    const rect = el.ratingIllusStage.getBoundingClientRect();
    if (rect.width < 120 || rect.height < 120) return;
    syncIllusAnchorPosition(surface);
    el.ratingIllusLayer.querySelectorAll('.rating-illus-item').forEach((node) => {
      const entry = resolveIllusByKey(node.dataset.illusKey);
      if (entry && entry.item) applyIllustrationTransformToNode(node, entry.item, entry.surface);
    });
    if (state.illusEditing) syncIllusEditToolbar();
  }

  function scheduleIllustrationAdaptiveRefresh() {
    if (illusResizeRaf) return;
    illusResizeRaf = requestAnimationFrame(() => {
      illusResizeRaf = 0;
      refreshIllustrationAdaptiveTransforms();
    });
  }

  // Move the image's anchor/pivot point without visually jumping the image on screen
  function setIllustrationPivotPreserveVisual(key, nextPx, nextPy, node) {
    const entry = resolveIllusByKey(key);
    if (!entry || !entry.item) return;
    const item = entry.item;
    ensureIllustrationDefaults(item);
    const clampedPx = Math.max(0, Math.min(100, Number(nextPx)));
    const clampedPy = Math.max(0, Math.min(100, Number(nextPy)));
    const targetNode = node || findIllusNodeByKey(key);
    if (targetNode) {
      const W = targetNode.offsetWidth || 1;
      const H = targetNode.offsetHeight || 1;
      const dLocalX = ((clampedPx - item.pivotX) / 100) * W;
      const dLocalY = ((clampedPy - item.pivotY) / 100) * H;
      const rad = ((item.rotation || 0) * Math.PI) / 180;
      const s = item.scale || 1;
      const cos = Math.cos(rad);
      const sin = Math.sin(rad);
      const defaultOY = entry.surface === 'settings' ? -260 : -150;
      const nextOX = (item.offsetX ?? -140) + s * (dLocalX * cos - dLocalY * sin);
      const nextOY = (item.offsetY ?? defaultOY) + s * (dLocalX * sin + dLocalY * cos);
      item.offsetX = Number(Math.max(-1200, Math.min(2400, nextOX)).toFixed(1));
      item.offsetY = Number(Math.max(-2000, Math.min(800, nextOY)).toFixed(1));
    }
    item.anchor = 'drawer_br';
    if (entry.surface === 'settings') ensureIllustrationRefForPersist(item);
    item.pivotX = Number(clampedPx.toFixed(1));
    item.pivotY = Number(clampedPy.toFixed(1));
    item.pivotCustom = true;
    if (targetNode) applyIllustrationTransformToNode(targetNode, item, entry.surface);
    syncIllusEditToolbar();
    scheduleSaveIllustrations();
  }

  function formatIllusSummary(item) {
    ensureIllustrationDefaults(item);
    const pct = Math.round((item.scale || 1) * 100);
    const deg = Math.round(item.rotation || 0);
    const flipLabel = item.flipX && item.flipY
      ? ' · 双向翻转'
      : (item.flipX ? ' · 水平翻转' : (item.flipY ? ' · 垂直翻转' : ''));
    return `${pct}% · ${deg}°${flipLabel}`;
  }

  function renderAlwaysSlotsList(container, scope, list, emptyMsg) {
    if (!container) return;
    if (!Array.isArray(list) || list.length === 0) {
      container.innerHTML = `<div class="illus-empty-hint">${escapeHTML(emptyMsg)}</div>`;
      return;
    }
    container.innerHTML = list.map((item, idx) => {
      ensureIllustrationDefaults(item);
      const flipTransform = (item.flipX || item.flipY)
        ? ` style="transform:scale(${item.flipX ? -1 : 1},${item.flipY ? -1 : 1})"`
        : '';
      const displayName = item.name || `常驻插图 ${idx + 1}`;
      const subText = formatIllusSummary(item);
      return `
        <div class="illus-slot" data-scope="${scope}" data-id="${escapeHTML(item.id)}">
          <span class="illus-slot-badge r-always">#${idx + 1}</span>
          <span class="illus-slot-thumb">
            <img src="/api/illustrations/${encodeURIComponent(item.file)}" alt="${escapeHTML(displayName)}"${flipTransform}>
            <span class="illus-slot-meta">
              <span class="illus-slot-name" title="${escapeHTML(displayName)}">${escapeHTML(displayName)}</span>
              <span class="illus-slot-sub">${escapeHTML(subText)}</span>
            </span>
          </span>
          <button type="button" class="btn btn-xs btn-ghost illus-always-edit-btn" data-scope="${scope}" data-id="${escapeHTML(item.id)}">编辑</button>
          <button type="button" class="btn btn-xs btn-secondary illus-always-replace-btn" data-scope="${scope}" data-id="${escapeHTML(item.id)}">更换</button>
          <button type="button" class="btn btn-xs btn-ghost illus-always-del-btn" data-scope="${scope}" data-id="${escapeHTML(item.id)}" title="删除">&times;</button>
        </div>
      `;
    }).join('');
  }

  function renderIllustrationSlots() {
    let ratingBoundCount = 0;
    if (el.illusSlots) {
      for (const r of ['g', 's', 'q', 'e']) {
        const slot = el.illusSlots.querySelector(`.illus-slot[data-rating="${r}"]`);
        if (!slot) continue;
        const item = state.ratingIllustrations[r];
        const thumbBox = slot.querySelector('.illus-slot-thumb');
        const editBtn = slot.querySelector('.illus-edit-one-btn');
        const delBtn = slot.querySelector('.illus-del-btn');
        const upBtn = slot.querySelector('.illus-upload-btn');
        if (item && item.file) {
          ratingBoundCount++;
          ensureIllustrationDefaults(item);
          const flipTransform = (item.flipX || item.flipY)
            ? ` style="transform:scale(${item.flipX ? -1 : 1},${item.flipY ? -1 : 1})"`
            : '';
          thumbBox.innerHTML = `<img src="/api/illustrations/${encodeURIComponent(item.file)}" alt="${r}"${flipTransform}><span>已绑定 · ${formatIllusSummary(item)}</span>`;
          if (editBtn) editBtn.classList.remove('hidden');
          delBtn.classList.remove('hidden');
          upBtn.textContent = '更换';
        } else {
          thumbBox.textContent = '未设置';
          if (editBtn) editBtn.classList.add('hidden');
          delBtn.classList.add('hidden');
          upBtn.textContent = '上传';
        }
      }
    }

    renderAlwaysSlotsList(
      el.filterAlwaysSlots,
      'filter',
      state.filterIllustrations,
      '尚未添加筛选页常驻插图，点击右上角「+ 添加插图」可上传多张（不随分级开关变化）'
    );
    renderAlwaysSlotsList(
      el.settingsAlwaysSlots,
      'settings',
      state.settingsIllustrations,
      '尚未添加设置页常驻插图，点击右上角「+ 添加插图」可上传多张（自动随窗口大小等比缩放）'
    );

    const filterTotal = ratingBoundCount + state.filterIllustrations.length;
    const settingsTotal = state.settingsIllustrations.length;

    const activeSurface = getActiveIllusSurface();
    if (el.openIllusModalBtn) {
      el.openIllusModalBtn.classList.toggle('has-bound', filterTotal > 0);
      el.openIllusModalBtn.classList.toggle('editing', activeSurface === 'filter' && state.illusEditing);
      el.openIllusModalBtn.title = filterTotal > 0
        ? `筛选页自定义插图（已设置 ${filterTotal} 张，点击管理）`
        : '筛选页自定义插图（点击设置图片）';
    }
    if (el.openSettingsIllusModalBtn) {
      el.openSettingsIllusModalBtn.classList.toggle('has-bound', settingsTotal > 0);
      el.openSettingsIllusModalBtn.classList.toggle('editing', activeSurface === 'settings' && state.illusEditing);
      el.openSettingsIllusModalBtn.title = settingsTotal > 0
        ? `设置页自定义插图（已设置 ${settingsTotal} 张 · 随窗口缩放，点击管理）`
        : '设置页自定义插图（可多张 · 随窗口自动缩放）';
    }
    if (el.filterIllusEditAllBtn) {
      el.filterIllusEditAllBtn.disabled = filterTotal === 0;
    }
    if (el.settingsIllusEditAllBtn) {
      el.settingsIllusEditAllBtn.disabled = settingsTotal === 0;
    }
  }

  function syncIllusEditToolbar() {
    if (!el.illusEditBar) return;
    const surface = getActiveIllusSurface();
    const entries = getVisibleStageEntries(surface);
    if (entries.length === 0) {
      state.illusEditTarget = '';
      if (el.illusEditTargetTabs) el.illusEditTargetTabs.innerHTML = '';
      return;
    }
    if (!entries.some((e) => e.key === state.illusEditTarget)) {
      state.illusEditTarget = entries[0].key;
    }

    el.ratingIllusLayer.querySelectorAll('.rating-illus-item').forEach((n) => {
      n.classList.toggle('active-edit', n.dataset.illusKey === state.illusEditTarget);
    });

    if (el.illusEditTargetTabs) {
      el.illusEditTargetTabs.innerHTML = '';
      for (const entry of entries) {
        const pill = document.createElement('button');
        pill.type = 'button';
        pill.className = 'illus-target-pill' + (entry.key === state.illusEditTarget ? ' active' : '');
        pill.textContent = entry.label;
        if (entry.item?.name) pill.title = entry.item.name;
        pill.addEventListener('click', () => {
          state.illusEditTarget = entry.key;
          syncIllusEditToolbar();
        });
        el.illusEditTargetTabs.appendChild(pill);
      }
    }

    const activeEntry = resolveIllusByKey(state.illusEditTarget);
    if (!activeEntry || !activeEntry.item) return;
    const cur = activeEntry.item;
    ensureIllustrationDefaults(cur);
    const k = getIllusFitFactor(activeEntry.surface, cur);
    const scalePct = Math.round((cur.scale || 1) * 100);
    const actualPct = Math.round((cur.scale || 1) * k * 100);
    const rotDeg = Math.round(cur.rotation || 0);
    const px = Math.round(cur.pivotX ?? 50);
    const py = Math.round(cur.pivotY ?? 50);

    if (el.illusScaleSlider) el.illusScaleSlider.value = String(scalePct);
    if (el.illusScaleVal) {
      el.illusScaleVal.textContent = `${scalePct}%`;
      el.illusScaleVal.title = activeEntry.surface === 'settings'
        ? `基准缩放 ${scalePct}% × 当前窗口自适应 ${Math.round(k * 100)}% = 实际显示 ${actualPct}%`
        : `缩放 ${scalePct}%（筛选弹窗为固定尺寸，不随窗口缩放）`;
    }
    if (el.illusRotSlider) el.illusRotSlider.value = String(rotDeg);
    if (el.illusRotVal) el.illusRotVal.textContent = `${rotDeg}°`;
    if (el.illusFlipHBtn) {
      el.illusFlipHBtn.classList.toggle('active', !!cur.flipX);
      el.illusFlipHBtn.setAttribute('aria-pressed', cur.flipX ? 'true' : 'false');
    }
    if (el.illusFlipVBtn) {
      el.illusFlipVBtn.classList.toggle('active', !!cur.flipY);
      el.illusFlipVBtn.setAttribute('aria-pressed', cur.flipY ? 'true' : 'false');
    }
    if (el.illusPivotVal) el.illusPivotVal.textContent = `${px}%, ${py}%`;
    if (el.illusPivotGrid) {
      el.illusPivotGrid.querySelectorAll('.pivot-dot').forEach((dot) => {
        const dpx = Number(dot.dataset.px);
        const dpy = Number(dot.dataset.py);
        dot.classList.toggle('active', Math.abs(dpx - px) <= 6 && Math.abs(dpy - py) <= 6);
      });
    }
  }

  function syncRatingIllustrationsStage() {
    if (!el.ratingIllusStage || !el.ratingIllusLayer) return;
    const surface = getActiveIllusSurface();
    const showStage = !!surface;
    el.ratingIllusStage.classList.toggle('visible', showStage);
    el.ratingIllusStage.classList.toggle('editing', showStage && state.illusEditing);
    if (el.filterPopover) el.filterPopover.classList.toggle('illus-editing', surface === 'filter' && state.illusEditing);
    if (el.controlDrawer) el.controlDrawer.classList.toggle('illus-editing', surface === 'settings' && state.illusEditing);
    el.illusEditBar.classList.toggle('hidden', !(showStage && state.illusEditing));
    if (el.illusEditBar) {
      el.illusEditBar.classList.toggle('minimized', state.illusBarMinimized);
    }
    if (el.illusMinToggleBtn) {
      el.illusMinToggleBtn.textContent = state.illusBarMinimized ? '展开 ▾' : '收起 ▴';
      el.illusMinToggleBtn.setAttribute('aria-expanded', state.illusBarMinimized ? 'false' : 'true');
    }
    if (el.illusEditDoneBtn) {
      el.illusEditDoneBtn.textContent = state.illusBarMinimized ? '完成' : '完成摆放';
    }
    if (el.openIllusModalBtn) {
      el.openIllusModalBtn.classList.toggle('editing', surface === 'filter' && state.illusEditing);
    }
    if (el.openSettingsIllusModalBtn) {
      el.openSettingsIllusModalBtn.classList.toggle('editing', surface === 'settings' && state.illusEditing);
    }

    if (!showStage) {
      el.ratingIllusLayer.innerHTML = '';
      return;
    }

    syncIllusAnchorPosition(surface);

    const entries = getVisibleStageEntries(surface);
    if (state.illusEditing && entries.length === 0) {
      state.illusEditing = false;
      el.ratingIllusStage.classList.remove('editing');
      if (el.filterPopover) el.filterPopover.classList.remove('illus-editing');
      if (el.controlDrawer) el.controlDrawer.classList.remove('illus-editing');
      el.illusEditBar.classList.add('hidden');
    }

    // Keep DOM nodes stable when dragging/scaling/rotating/flipping so transitions stay silky
    const activeKeys = new Set(entries.map((e) => e.key));
    const existing = new Map();
    el.ratingIllusLayer.querySelectorAll('.rating-illus-item').forEach((node) => {
      existing.set(node.dataset.illusKey, node);
    });

    for (const [k, node] of existing.entries()) {
      if (!activeKeys.has(k)) node.remove();
    }

    const stageRect = el.ratingIllusStage.getBoundingClientRect();
    const anchorRect = el.ratingIllusAnchor ? el.ratingIllusAnchor.getBoundingClientRect() : null;
    let migratedAny = false;

    for (const entry of entries) {
      const item = entry.item;
      ensureIllustrationDefaults(item);
      if (item.anchor !== 'drawer_br') {
        const { w: stW, h: stH } = getIllusStageSize();
        item.refWidth = Math.round(stW);
        item.refHeight = Math.round(stH);
        if (stageRect.width > 0 && stageRect.height > 0 && anchorRect) {
          const legacyClientX = stageRect.left + ((item.x ?? 25) / 100) * stageRect.width;
          const legacyClientY = stageRect.top + ((item.y ?? 62) / 100) * stageRect.height;
          item.offsetX = Number(Math.max(-1200, Math.min(2400, legacyClientX - anchorRect.left)).toFixed(1));
          item.offsetY = Number(Math.max(-2000, Math.min(800, legacyClientY - anchorRect.top)).toFixed(1));
        } else {
          item.offsetX = -140;
          item.offsetY = surface === 'settings' ? -260 : -150;
        }
        item.anchor = 'drawer_br';
        migratedAny = true;
      }

      let node = existing.get(entry.key);
      const imgURL = `/api/illustrations/${encodeURIComponent(item.file)}`;
      if (!node) {
        node = document.createElement('div');
        node.className = 'rating-illus-item';
        node.dataset.illusKey = entry.key;
        node.innerHTML = `
          <span class="rating-illus-tag">${escapeHTML(entry.label)}</span>
          <button type="button" class="illus-rot-handle" title="拖动旋转（按住 Shift 吸附 15°）">↻</button>
          <button type="button" class="illus-scale-handle" title="拖动等比缩放">⤡</button>
          <button type="button" class="illus-pivot-handle" title="拖动自定义图片定位点（缩放与旋转中心）"></button>
          <img src="${imgURL}" alt="${escapeHTML(entry.label)}" draggable="false">
        `;
        bindIllustrationDrag(node, entry.key);
        el.ratingIllusLayer.appendChild(node);
      } else {
        const tagEl = node.querySelector('.rating-illus-tag');
        if (tagEl && tagEl.textContent !== entry.label) tagEl.textContent = entry.label;
        const img = node.querySelector('img');
        if (img && img.getAttribute('src') !== imgURL) img.src = imgURL;
      }
      applyIllustrationTransformToNode(node, item, entry.surface);
    }

    if (state.illusEditing) syncIllusEditToolbar();
    if (migratedAny) scheduleSaveIllustrations();
  }

  function bindIllustrationDrag(node, key) {
    const rotHandle = node.querySelector('.illus-rot-handle');
    const scaleHandle = node.querySelector('.illus-scale-handle');
    const pivotHandle = node.querySelector('.illus-pivot-handle');

    let mode = ''; // 'move' | 'rotate' | 'scale' | 'pivot'
    let startClientX = 0;
    let startClientY = 0;
    let originOX = -140;
    let originOY = -150;
    let originRot = 0;
    let originScale = 1;
    let startAngle = 0;
    let startDist = 1;
    let pivotScreenX = 0;
    let pivotScreenY = 0;

    const selectTarget = () => {
      state.illusEditTarget = key;
      syncIllusEditToolbar();
    };

    const getPivotScreen = (surface, item) => {
      const anchorRect = el.ratingIllusAnchor ? el.ratingIllusAnchor.getBoundingClientRect() : { left: 0, top: 0 };
      const k = getIllusFitFactor(surface, item);
      const defaultOY = surface === 'settings' ? -260 : -150;
      return {
        x: anchorRect.left + (item.offsetX ?? -140) * k,
        y: anchorRect.top + (item.offsetY ?? defaultOY) * k,
      };
    };

    // 1. Move body
    node.addEventListener('pointerdown', (e) => {
      if (!state.illusEditing || e.button !== 0) return;
      if (e.target.closest('.illus-rot-handle, .illus-scale-handle, .illus-pivot-handle')) return;
      const entry = resolveIllusByKey(key);
      if (!entry || !entry.item) return;
      e.preventDefault();
      e.stopPropagation();
      selectTarget();
      mode = 'move';
      node.classList.add('dragging');
      node.setPointerCapture(e.pointerId);
      const defaultOY = entry.surface === 'settings' ? -260 : -150;
      originOX = entry.item.offsetX ?? -140;
      originOY = entry.item.offsetY ?? defaultOY;
      startClientX = e.clientX;
      startClientY = e.clientY;
    });

    // 2. Rotate handle
    if (rotHandle) {
      rotHandle.addEventListener('pointerdown', (e) => {
        if (!state.illusEditing || e.button !== 0) return;
        const entry = resolveIllusByKey(key);
        if (!entry || !entry.item) return;
        e.preventDefault();
        e.stopPropagation();
        selectTarget();
        mode = 'rotate';
        node.classList.add('dragging');
        node.setPointerCapture(e.pointerId);
        const p = getPivotScreen(entry.surface, entry.item);
        pivotScreenX = p.x;
        pivotScreenY = p.y;
        originRot = entry.item.rotation || 0;
        startAngle = Math.atan2(e.clientY - pivotScreenY, e.clientX - pivotScreenX);
      });
    }

    // 3. Scale handle
    if (scaleHandle) {
      scaleHandle.addEventListener('pointerdown', (e) => {
        if (!state.illusEditing || e.button !== 0) return;
        const entry = resolveIllusByKey(key);
        if (!entry || !entry.item) return;
        e.preventDefault();
        e.stopPropagation();
        selectTarget();
        mode = 'scale';
        node.classList.add('dragging');
        node.setPointerCapture(e.pointerId);
        const p = getPivotScreen(entry.surface, entry.item);
        pivotScreenX = p.x;
        pivotScreenY = p.y;
        originScale = entry.item.scale || 1;
        startDist = Math.max(14, Math.hypot(e.clientX - pivotScreenX, e.clientY - pivotScreenY));
      });
    }

    // 4. Custom Pivot / Anchor Point handle directly on image
    if (pivotHandle) {
      pivotHandle.addEventListener('pointerdown', (e) => {
        if (!state.illusEditing || e.button !== 0) return;
        if (!resolveIllusByKey(key)) return;
        e.preventDefault();
        e.stopPropagation();
        selectTarget();
        mode = 'pivot';
        node.classList.add('dragging');
        node.setPointerCapture(e.pointerId);
      });
    }

    node.addEventListener('pointermove', (e) => {
      if (!mode) return;
      const entry = resolveIllusByKey(key);
      if (!entry || !entry.item) return;
      const item = entry.item;
      const surface = entry.surface;
      ensureIllustrationDefaults(item);

      if (mode === 'move') {
        const anchorRect = el.ratingIllusAnchor ? el.ratingIllusAnchor.getBoundingClientRect() : null;
        const stageRect = el.ratingIllusStage.getBoundingClientRect();
        const k = getIllusFitFactor(surface, item);
        const dx = (e.clientX - startClientX) / k;
        const dy = (e.clientY - startClientY) / k;

        let minOX = -1200;
        let maxOX = 2400;
        let minOY = -2000;
        let maxOY = 800;
        if (anchorRect && stageRect.width > 0 && stageRect.height > 0) {
          minOX = Math.max(-1200, (stageRect.left - anchorRect.left) / k);
          maxOX = Math.min(2400, (stageRect.right - anchorRect.left) / k);
          minOY = Math.max(-2000, (stageRect.top - anchorRect.top) / k);
          maxOY = Math.min(800, (stageRect.bottom - anchorRect.top) / k);
        }

        item.anchor = 'drawer_br';
        if (surface === 'settings') ensureIllustrationRefForPersist(item);
        item.offsetX = Number(Math.max(minOX, Math.min(maxOX, originOX + dx)).toFixed(1));
        item.offsetY = Number(Math.max(minOY, Math.min(maxOY, originOY + dy)).toFixed(1));
        applyIllustrationTransformToNode(node, item, surface);
      } else if (mode === 'rotate') {
        const curAngle = Math.atan2(e.clientY - pivotScreenY, e.clientX - pivotScreenX);
        let nextDeg = originRot + (curAngle - startAngle) * (180 / Math.PI);
        if (e.shiftKey) nextDeg = Math.round(nextDeg / 15) * 15;
        if (surface === 'settings') ensureIllustrationRefForPersist(item);
        item.rotation = normalizeDegrees(nextDeg);
        applyIllustrationTransformToNode(node, item, surface);
        syncIllusEditToolbar();
      } else if (mode === 'scale') {
        const curDist = Math.max(10, Math.hypot(e.clientX - pivotScreenX, e.clientY - pivotScreenY));
        const nextScale = Math.max(0.25, Math.min(2.5, originScale * (curDist / startDist)));
        if (surface === 'settings') ensureIllustrationRefForPersist(item);
        item.scale = Number(nextScale.toFixed(3));
        applyIllustrationTransformToNode(node, item, surface);
        syncIllusEditToolbar();
      } else if (mode === 'pivot') {
        const W = node.offsetWidth || 1;
        const H = node.offsetHeight || 1;
        const p = getPivotScreen(surface, item);
        const vx = e.clientX - p.x;
        const vy = e.clientY - p.y;
        const rad = ((item.rotation || 0) * Math.PI) / 180;
        const effScale = (item.scale || 1) * getIllusFitFactor(surface, item);
        const cos = Math.cos(rad);
        const sin = Math.sin(rad);
        const localDx = (vx * cos + vy * sin) / effScale;
        const localDy = (-vx * sin + vy * cos) / effScale;
        const nextPx = item.pivotX + (localDx / W) * 100;
        const nextPy = item.pivotY + (localDy / H) * 100;
        setIllustrationPivotPreserveVisual(key, nextPx, nextPy, node);
      }
    });

    const stopDrag = (e) => {
      if (!mode) return;
      mode = '';
      node.classList.remove('dragging');
      try { node.releasePointerCapture(e.pointerId); } catch {}
      renderIllustrationSlots();
      scheduleSaveIllustrations();
    };
    node.addEventListener('pointerup', stopDrag);
    node.addEventListener('pointercancel', stopDrag);

    node.addEventListener('wheel', (e) => {
      if (!state.illusEditing) return;
      const entry = resolveIllusByKey(key);
      if (!entry || !entry.item) return;
      e.preventDefault();
      e.stopPropagation();
      selectTarget();
      const item = entry.item;
      ensureIllustrationDefaults(item);
      if (entry.surface === 'settings') ensureIllustrationRefForPersist(item);
      if (e.shiftKey) {
        item.rotation = normalizeDegrees((item.rotation || 0) + (e.deltaY < 0 ? 5 : -5));
      } else {
        const factor = e.deltaY < 0 ? 1.08 : 0.92;
        const nextScale = Math.max(0.25, Math.min(2.5, (item.scale || 1) * factor));
        item.scale = Number(nextScale.toFixed(3));
      }
      applyIllustrationTransformToNode(node, item, entry.surface);
      syncIllusEditToolbar();
      renderIllustrationSlots();
      scheduleSaveIllustrations();
    }, { passive: false });
  }

  async function uploadIllustrationFiles(pending, files) {
    if (!pending || !files || files.length === 0) return;
    const { w, h } = getIllusStageSize();
    const list = pending.scope === 'rating' || pending.id ? [files[0]] : Array.from(files);
    let lastKey = '';
    let uploadedCount = 0;

    try {
      for (const file of list) {
        const fd = new FormData();
        fd.append('scope', pending.scope || 'rating');
        if (pending.scope === 'rating') {
          fd.append('rating', pending.rating || '');
        } else if (pending.id) {
          fd.append('id', pending.id);
        }
        fd.append('refWidth', String(Math.round(w)));
        fd.append('refHeight', String(Math.round(h)));
        fd.append('file', file);

        const resp = await fetch('/api/illustrations/upload', { method: 'POST', body: fd });
        const data = await resp.json();
        if (!resp.ok) throw new Error(data.error || '上传失败');
        state.config = data.config;
        syncIllustrationsFromConfig(data.config);
        uploadedCount++;
        if (pending.scope === 'rating') {
          lastKey = `rating:${pending.rating}`;
        } else if (data.id) {
          lastKey = `${pending.scope}:${data.id}`;
        }
      }

      if (uploadedCount === 0) return;
      if (pending.scope === 'rating' && pending.rating && !state.ratings.has(pending.rating)) {
        state.ratings.add(pending.rating);
        syncFilterUI();
        persistQuickFilters();
      }
      const targetSurface = pending.scope === 'settings' ? 'settings' : 'filter';
      closeAllIllusModals();
      if (targetSurface === 'settings') {
        state.filterOpen = false;
        state.drawerOpen = true;
        prepareTabData('settings');
      } else {
        state.drawerOpen = false;
        state.filterOpen = true;
      }
      state.illusEditTarget = lastKey;
      state.illusEditing = true;
      state.illusBarMinimized = false;
      syncFilterPopoverUI();
      syncDrawerUI();
      renderIllustrationSlots();
      syncIllusEditToolbar();

      if (pending.scope === 'rating') {
        showToast(`已绑定 ${RATING_NAMES[pending.rating]} 插图，已进入位置编辑`, 'ok');
      } else {
        const pageLabel = targetSurface === 'settings' ? '设置页' : '筛选页';
        const actionLabel = pending.id ? '已更换' : (uploadedCount > 1 ? `已添加 ${uploadedCount} 张` : '已添加');
        showToast(`${actionLabel}${pageLabel}常驻插图，已进入位置编辑`, 'ok');
      }
    } catch (err) {
      showToast('上传插图失败: ' + err.message, 'err');
    }
  }

  async function deleteIllustrationEntry(scope, target) {
    try {
      const body = scope === 'rating'
        ? { scope: 'rating', rating: target }
        : { scope, id: target };
      const res = await apiJSON('/api/illustrations/delete', {
        method: 'POST',
        body: JSON.stringify(body),
      });
      state.config = res.config;
      syncIllustrationsFromConfig(res.config);
      renderIllustrationSlots();
      syncRatingIllustrationsStage();
      showToast(scope === 'rating' ? `已移除 ${RATING_NAMES[target]} 插图` : '已移除该常驻插图');
    } catch (err) {
      showToast('删除失败: ' + err.message, 'err');
    }
  }

  async function persistQuickSearches(nextList) {
    state.quickSearches = nextList;
    updateQuickSearchUI();
    if (!state.config) return;
    state.config.quickSearches = [...nextList];
    try {
      const res = await apiJSON('/api/settings', { method: 'POST', body: JSON.stringify(state.config) });
      state.config = res.config;
      state.quickSearches = Array.isArray(res.config.quickSearches) ? [...res.config.quickSearches] : nextList;
      updateQuickSearchUI();
    } catch (err) {
      showToast('保存快捷搜索失败: ' + err.message, 'err');
    }
  }

  async function addQuickSearch(rawQuery, rawName = '') {
    const cleanQuery = normalizeQueryStr(rawQuery);
    const cleanName = String(rawName || '').trim();
    if (!cleanQuery) {
      showToast('请输入要收藏的搜索 Tag', 'err');
      return;
    }
    const existingIdx = state.quickSearches.findIndex(
      (x) => normalizeQueryStr(x.query).toLowerCase() === cleanQuery.toLowerCase()
    );
    let next;
    if (existingIdx >= 0) {
      if (cleanName && state.quickSearches[existingIdx].name !== cleanName) {
        next = state.quickSearches.map((item, i) => (i === existingIdx ? { name: cleanName, query: cleanQuery } : item));
        showToast('已更新快捷搜索备注', 'ok');
      } else {
        showToast('该搜索已在快捷搜索列表中');
        return;
      }
    } else {
      next = [{ name: cleanName, query: cleanQuery }, ...state.quickSearches];
      showToast('已保存到快捷搜索', 'ok');
    }
    await persistQuickSearches(next);
    await ensureTranslations(cleanQuery.split(/\s+/));
    renderQuickSearchList();
  }

  async function removeQuickSearch(rawQuery) {
    const clean = normalizeQueryStr(rawQuery).toLowerCase();
    const next = state.quickSearches.filter((x) => normalizeQueryStr(x.query).toLowerCase() !== clean);
    await persistQuickSearches(next);
    showToast('已移出快捷搜索');
  }

  function toggleQuickSearchPanel(forceState) {
    state.qsPanelOpen = typeof forceState === 'boolean' ? forceState : !state.qsPanelOpen;
    if (state.qsPanelOpen) {
      hideAutocomplete();
      const cur = normalizeQueryStr(el.tagInput.value);
      if (cur && !el.qsQueryInput.value.trim()) {
        el.qsQueryInput.value = cur;
      }
    }
    updateQuickSearchUI();
  }

  let previewTimer = null;
  function updateResolvedDirPreview() {
    clearTimeout(previewTimer);
    previewTimer = setTimeout(async () => {
      const saveDir = (el.cfgSaveDir?.value || state.config?.saveDir || '').trim();
      const subfolderByTag = el.cfgSubfolderByTag ? el.cfgSubfolderByTag.checked : !!state.config?.subfolderByTag;
      const searchQuery = el.tagInput.value.trim();
      try {
        const res = await apiJSON('/api/resolve-dir', {
          method: 'POST',
          body: JSON.stringify({ saveDir, subfolderByTag, searchQuery }),
        });
        if (el.cfgResolvedDirPreview) {
          el.cfgResolvedDirPreview.textContent = `默认输出：${res.targetDir}`;
          el.cfgResolvedDirPreview.title = res.targetDir;
        }
        el.fabResolvedDir.textContent = `默认：${res.targetDir}`;
        el.fabResolvedDir.title = res.targetDir;
      } catch {
        if (el.cfgResolvedDirPreview) el.cfgResolvedDirPreview.textContent = `默认输出：${saveDir || '-'}`;
        el.fabResolvedDir.textContent = `默认：${saveDir || '-'}`;
      }
    }, 100);
  }

  // Paginated Search + Next-Page Background Prefetch
  function cancelPrefetch() {
    clearTimeout(state.prefetchTimer);
    if (state.prefetchAbort) {
      state.prefetchAbort.abort();
      state.prefetchAbort = null;
    }
  }

  function cancelActiveSearch() {
    clearTimeout(state.filterDebounceTimer);
    state.filterDebounceTimer = null;
    cancelPrefetch();
    state.searchSeq++;
    if (state.searchAbort) {
      state.searchAbort.abort();
      state.searchAbort = null;
    }
  }

  function scheduleFilterSearch() {
    // Cancel any in-flight stale search immediately so old ratings can never overwrite the gallery,
    // and briefly coalesce rapid multi-chip clicks (e.g. unchecking G -> S -> Q in a row).
    cancelActiveSearch();
    state.loading = false;
    setSearchLoadingUI(false);
    state.filterDebounceTimer = setTimeout(() => {
      state.filterDebounceTimer = null;
      if (state.hasSearched && state.currentView === 'results') startNewSearch(false);
    }, 180);
  }

  function scheduleNextPagePrefetch(nextPageNum) {
    cancelPrefetch();
    if (!state.hasMore || state.sort === 'random' || !state.pageCursors.has(nextPageNum)) return;
    const cursor = state.pageCursors.get(nextPageNum);
    if (!cursor || cursor.apiPage > 1000) return;

    state.prefetchTimer = setTimeout(() => {
      const ctrl = new AbortController();
      state.prefetchAbort = ctrl;
      const payload = {
        sourceId: state.sourceId,
        tags: state.query,
        sort: state.sort,
        ratings: Array.from(getEffectiveActiveRatings()),
        mediaType: state.mediaType,
        blockedTags: state.blockedTags,
        apiPage: cursor.apiPage,
        offset: cursor.offset,
        targetCount: state.perPage || 40,
      };
      fetch('/api/search', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
        signal: ctrl.signal,
      }).catch(() => {});
    }, 450);
  }

  function startNewSearch(autoCollapseDrawer = false) {
    cancelActiveSearch();
    if (state.lbIndex >= 0) closeLightbox(true);
    state.qsPanelOpen = false;
    state.query = el.tagInput.value.trim();
    state.sort = el.sortSelect.value;
    state.currentPage = 1;
    state.maxKnownPage = 1;
    state.knownLastPage = null;
    state.pageDirection = 0;
    state.pageCursors = new Map([[1, { apiPage: 1, offset: 0 }]]);
    state.hasSearched = true;
    state.currentView = 'results';
    state.savedGalleryScrollTop = 0;
    updateQuickSearchUI();
    updateResolvedDirPreview();
    renderActiveQueryTagsBar();
    if (autoCollapseDrawer) {
      closeDrawer();
      closeFilterPopover();
    } else {
      syncDrawerUI();
    }
    syncRailHighlight();
    return loadPage(1, 0);
  }

  async function loadPage(pageNum, explicitDir = null) {
    pageNum = Math.max(1, Math.min(1000, Math.floor(Number(pageNum) || 1)));

    // Block jumping beyond the confirmed last page of the current search
    if (state.knownLastPage !== null && pageNum > state.knownLastPage) {
      showToast(`当前筛选结果共 ${state.knownLastPage} 页，已到最后一页，无法跳转到第 ${pageNum} 页`);
      if (el.jumpPageInput) el.jumpPageInput.value = String(state.knownLastPage);
      return;
    }

    // When local multi-page scanning shifted API cursors away from 1:1 page numbers,
    // jumping blindly beyond maxKnownPage would fall back to an earlier API page.
    if (!state.pageCursors.has(pageNum) && pageNum > state.maxKnownPage) {
      const maxCur = state.pageCursors.get(state.maxKnownPage);
      const localScanDiverged = !!(maxCur && (maxCur.apiPage > state.maxKnownPage || maxCur.offset > 0));
      if (localScanDiverged) {
        showToast(`当前处于本地筛选分页模式，最远已探索至第 ${state.maxKnownPage} 页，请点击「下页」继续向后扫描`);
        return;
      }
    }

    cancelActiveSearch();
    hideAutocomplete();

    const effectiveRatings = getEffectiveActiveRatings();
    if (effectiveRatings.size === 0) {
      showToast('请至少勾选一个可用分级', 'err');
      return;
    }

    const reqSeq = state.searchSeq;
    const ctrl = new AbortController();
    state.searchAbort = ctrl;

    const prevPageNum = state.currentPage;
    const prevPosts = state.posts;
    const hadPosts = state.posts.length > 0 && !el.galleryGrid.classList.contains('hidden');
    const turnDir = explicitDir !== null
      ? explicitDir
      : (hadPosts && pageNum !== state.currentPage ? (pageNum > state.currentPage ? 1 : -1) : 0);
    state.pageDirection = turnDir;

    const cursor = state.pageCursors.get(pageNum) || { apiPage: pageNum, offset: 0 };

    dismissCardHoverPortal(true);
    state.loading = true;
    setSearchLoadingUI(true);

    // Cross-slide exit transition while fetching in parallel; only show skeleton if slow (>160ms)
    let skeletonTimer = null;
    el.galleryGrid.classList.remove('page-enter-from-right', 'page-enter-from-left', 'page-exit-left', 'page-exit-right');
    if (turnDir !== 0 && hadPosts) {
      el.galleryGrid.classList.add(turnDir > 0 ? 'page-exit-left' : 'page-exit-right');
      skeletonTimer = setTimeout(() => {
        if (state.loading && reqSeq === state.searchSeq) {
          el.galleryGrid.classList.remove('page-exit-left', 'page-exit-right');
          renderGallerySkeleton();
        }
      }, 190);
    } else {
      renderGallerySkeleton();
    }

    const minExitDelay = turnDir !== 0 && hadPosts
      ? new Promise((r) => setTimeout(r, 145))
      : Promise.resolve();

    try {
      const payload = {
        sourceId: state.sourceId,
        tags: state.query,
        sort: state.sort,
        ratings: Array.from(effectiveRatings),
        mediaType: state.mediaType,
        blockedTags: state.blockedTags,
        apiPage: cursor.apiPage,
        offset: cursor.offset,
        targetCount: state.perPage || 40,
      };
      const [res] = await Promise.all([
        apiJSON('/api/search', { method: 'POST', body: JSON.stringify(payload), signal: ctrl.signal }),
        minExitDelay,
      ]);
      clearTimeout(skeletonTimer);
      if (reqSeq !== state.searchSeq) return;

      const incoming = res.posts || [];

      // If stepping to the next page hit the true end with 0 new posts while previous page had items,
      // stay on the real last page instead of rendering a blank page and lock knownLastPage cleanly!
      if (incoming.length === 0 && !res.hasMore && pageNum > 1 && hadPosts && pageNum === prevPageNum + 1) {
        state.currentPage = prevPageNum;
        state.posts = prevPosts;
        state.hasMore = false;
        state.knownLastPage = prevPageNum;
        state.maxKnownPage = prevPageNum;
        for (const k of Array.from(state.pageCursors.keys())) {
          if (k > prevPageNum) state.pageCursors.delete(k);
        }
        el.galleryGrid.classList.remove('hidden', 'page-exit-left', 'page-exit-right', 'page-enter-from-right', 'page-enter-from-left');
        renderCurrentPageCards();
        renderStatusBanner(state.lastSearchMeta || res);
        renderPaginationBar();
        showToast(`已到达最后一页（共 ${prevPageNum} 页，后面没有更多图片了）`);
        return;
      }

      mergeTranslations(res.tagTranslations);
      state.currentPage = pageNum;
      state.posts = incoming;
      state.postMap.clear();
      for (const p of incoming) state.postMap.set(p.id, p);
      state.lastClickedIndex = -1;
      state.hasMore = !!res.hasMore;
      state.lastSearchMeta = res;

      state.pageCursors.set(pageNum, cursor);
      if (res.hasMore) {
        state.pageCursors.set(pageNum + 1, {
          apiPage: res.nextApiPage || (cursor.apiPage + 1),
          offset: res.nextOffset || 0,
        });
        if (pageNum + 1 > state.maxKnownPage) state.maxKnownPage = pageNum + 1;
      } else {
        state.knownLastPage = pageNum;
        state.maxKnownPage = pageNum;
        for (const k of Array.from(state.pageCursors.keys())) {
          if (k > pageNum) state.pageCursors.delete(k);
        }
      }

      el.welcomeState.classList.add('hidden');
      el.workspace.classList.remove('is-home');
      el.railHomeBtn.classList.remove('active');
      el.errorState.classList.add('hidden');
      el.galleryGrid.classList.remove('hidden', 'page-exit-left', 'page-exit-right', 'page-enter-from-right', 'page-enter-from-left');

      renderCurrentPageCards();
      if (turnDir !== 0) {
        void el.galleryGrid.offsetWidth;
        const enterCls = turnDir > 0 ? 'page-enter-from-right' : 'page-enter-from-left';
        el.galleryGrid.classList.add(enterCls);
        el.galleryGrid.addEventListener('animationend', () => el.galleryGrid.classList.remove(enterCls), { once: true });
      }

      renderStatusBanner(res);
      renderPaginationBar();
      if (el.workspaceScroll) el.workspaceScroll.scrollTo({ top: 0, behavior: 'instant' });
      resetScrollTopBtnState();

      if (!res.hasMore && (pageNum > 1 || incoming.length > 0)) {
        if (incoming.length > 0) {
          showToast(pageNum === 1 ? `已加载全部结果（共 1 页 · ${incoming.length} 张）` : `已到达最后一页（共 ${pageNum} 页 · 本页 ${incoming.length} 张）`);
        } else {
          showToast(`已到达结果末尾（第 ${pageNum} 页无更多符合条件的图片）`);
        }
      }

      // Quietly pre-warm next page in backend cache so clicking "下一页" feels instant
      scheduleNextPagePrefetch(pageNum + 1);
    } catch (err) {
      clearTimeout(skeletonTimer);
      if ((err && err.name === 'AbortError') || reqSeq !== state.searchSeq) return;
      el.galleryGrid.classList.remove('page-exit-left', 'page-exit-right', 'page-enter-from-right', 'page-enter-from-left');
      el.welcomeState.classList.add('hidden');
      el.workspace.classList.remove('is-home');
      el.galleryGrid.classList.add('hidden');
      el.paginationBar.classList.add('hidden');
      el.statusBanner.classList.add('hidden');
      if (el.statusToolbarLeft) el.statusToolbarLeft.classList.add('hidden');
      el.errorState.classList.remove('hidden');
      el.errorMessage.textContent = err.message;
    } finally {
      if (reqSeq === state.searchSeq) {
        if (state.searchAbort === ctrl) state.searchAbort = null;
        state.loading = false;
        setSearchLoadingUI(false);
      }
    }
  }

  let masonryColCount = 0;

  function computeMasonryColCount() {
    const w = (el.galleryGrid && el.galleryGrid.clientWidth > 120)
      ? el.galleryGrid.clientWidth
      : Math.max(360, (el.workspaceScroll ? el.workspaceScroll.clientWidth : window.innerWidth) - 40);
    const density = state.density || 'normal';
    const gap = 10;
    if (density === 'compact') {
      return Math.max(3, Math.min(8, Math.floor((w + gap) / 185)));
    }
    if (density === 'large') {
      return Math.max(2, Math.min(4, Math.floor((w + gap) / 330)));
    }
    return Math.max(2, Math.min(6, Math.floor((w + gap) / 245)));
  }

  function renderGallerySkeleton() {
    el.welcomeState.classList.add('hidden');
    el.workspace.classList.remove('is-home');
    el.errorState.classList.add('hidden');
    el.galleryGrid.classList.remove('hidden');
    const cols = computeMasonryColCount();
    const aspects = ['3 / 4', '4 / 3', '2 / 3', '1 / 1', '16 / 10', '3 / 5', '5 / 4', '4 / 5'];
    el.galleryGrid.innerHTML = '';
    const frag = document.createDocumentFragment();
    for (let c = 0; c < cols; c++) {
      const colEl = document.createElement('div');
      colEl.className = 'masonry-col';
      for (let r = 0; r < 3; r++) {
        const sk = document.createElement('div');
        sk.className = 'masonry-skeleton-item';
        sk.style.aspectRatio = aspects[(c * 3 + r) % aspects.length];
        colEl.appendChild(sk);
      }
      frag.appendChild(colEl);
    }
    el.galleryGrid.appendChild(frag);
  }

  function setSearchLoadingUI(isLoading) {
    el.searchBtn.querySelector('.btn-label').textContent = isLoading ? '加载中...' : '搜索';
    el.prevPageBtn.disabled = isLoading || state.currentPage <= 1;
    el.nextPageBtn.disabled = isLoading || !state.hasMore;
    el.jumpPageBtn.disabled = isLoading;
  }

  function formatTagListWithZH(tags) {
    return (tags || []).map((t) => {
      const zh = state.showTagTranslation ? getTagZH(t) : '';
      return zh ? `${t}(${zh})` : t;
    }).join(' ');
  }

  // Coalesced Gallery Scroll State (avoids layout thrash & suppresses mid-scroll hover tilt)
  let isGalleryScrolling = false;
  let galleryScrollEndTimer = null;
  let onGalleryScrollStart = null;
  let lastScrollTopBtnVisible = false;
  let scrollUiRafPending = false;

  function resetScrollTopBtnState() {
    lastScrollTopBtnVisible = false;
    el.scrollTopBtn.classList.remove('visible');
  }

  function markGalleryScrolling() {
    if (!isGalleryScrolling) {
      isGalleryScrolling = true;
      if (typeof onGalleryScrollStart === 'function') onGalleryScrollStart();
    }
    clearTimeout(galleryScrollEndTimer);
    galleryScrollEndTimer = setTimeout(() => {
      isGalleryScrolling = false;
    }, 130);

    if (!scrollUiRafPending) {
      scrollUiRafPending = true;
      requestAnimationFrame(() => {
        scrollUiRafPending = false;
        const showTop = !!(el.workspaceScroll && el.workspaceScroll.scrollTop > 260);
        if (showTop !== lastScrollTopBtnVisible) {
          lastScrollTopBtnVisible = showTop;
          el.scrollTopBtn.classList.toggle('visible', showTop);
        }
      });
    }
  }

  function renderStatusBanner(meta) {
    el.statusBanner.classList.remove('hidden');
    const parts = [];
    if (meta && meta.note) {
      parts.push(`<span class="meta-pill warn">${escapeHTML(meta.note)}</span>`);
    }
    el.statusBannerText.innerHTML = parts.join('');

    el.statusBannerActions.innerHTML = '';
    const supportedSet = getSupportedRatingsSet();
    const effectiveSet = getEffectiveActiveRatings();
    if (meta && state.posts.length === 0 && meta.filteredRatingCount > 0 && effectiveSet.size < supportedSet.size) {
      const btn = document.createElement('button');
      btn.className = 'btn btn-xs btn-secondary';
      btn.textContent = '显示该站全部分级';
      btn.onclick = () => {
        for (const r of supportedSet) state.ratings.add(r);
        syncFilterUI();
        syncRatingIllustrationsStage();
        persistQuickFilters();
        startNewSearch(false);
      };
      el.statusBannerActions.appendChild(btn);
    }

    const hasLeft = parts.length > 0 || el.statusBannerActions.childElementCount > 0;
    if (el.statusToolbarLeft) {
      el.statusToolbarLeft.classList.toggle('hidden', !hasLeft);
    }
  }

  function renderPaginationBar() {
    el.paginationBar.classList.remove('hidden');
    el.prevPageBtn.disabled = state.currentPage <= 1;
    el.nextPageBtn.disabled = !state.hasMore;
    el.nextPageBtn.title = state.hasMore ? '下一页' : '已到最后一页';

    const cap = state.knownLastPage !== null ? state.knownLastPage : 1000;
    el.jumpPageInput.max = String(cap);
    el.jumpPageInput.value = '';
    el.jumpPageInput.placeholder = state.knownLastPage !== null
      ? `${state.currentPage}/${state.knownLastPage}`
      : String(state.currentPage);

    if (el.pagerEndBadge) {
      const atEnd = !state.hasMore && state.hasSearched;
      el.pagerEndBadge.classList.toggle('hidden', !atEnd);
      if (atEnd) {
        el.pagerEndBadge.textContent = state.knownLastPage !== null ? `已到末页 · 共${state.knownLastPage}页` : '已到末页';
      }
    }

    const cur = state.currentPage;
    const maxP = state.knownLastPage !== null
      ? Math.min(state.knownLastPage, Math.max(cur, state.maxKnownPage))
      : Math.max(cur, state.maxKnownPage);
    const pages = new Set([1]);
    for (let p = Math.max(1, cur - 2); p <= Math.min(maxP, cur + 2); p++) pages.add(p);
    pages.add(maxP);

    const sorted = Array.from(pages).sort((a, b) => a - b);
    el.pageNumbers.innerHTML = '';
    let prev = 0;
    for (const p of sorted) {
      if (prev > 0 && p - prev > 1) {
        const dots = document.createElement('span');
        dots.className = 'page-ellipsis';
        dots.textContent = '…';
        el.pageNumbers.appendChild(dots);
      }
      const btn = document.createElement('button');
      btn.className = 'page-num-btn' + (p === cur ? ' active' : '');
      btn.textContent = String(p);
      btn.disabled = p === cur;
      btn.onclick = () => loadPage(p);
      el.pageNumbers.appendChild(btn);
      prev = p;
    }
  }

  function getSelectionOrderMap() {
    const order = new Map();
    let idx = 1;
    for (const key of state.selected.keys()) {
      order.set(key, idx++);
    }
    return order;
  }

  function getPostMasonryAspect(post) {
    if (post && post.width > 0 && post.height > 0) {
      return Math.max(0.42, Math.min(2.35, post.width / post.height));
    }
    return 0.78;
  }

  function distributeMasonryItems(items, colCount) {
    const cols = [];
    const heights = new Array(colCount).fill(0);
    for (let c = 0; c < colCount; c++) {
      const colEl = document.createElement('div');
      colEl.className = 'masonry-col';
      cols.push(colEl);
    }
    for (const item of items) {
      let shortest = 0;
      for (let c = 1; c < colCount; c++) {
        if (heights[c] < heights[shortest]) shortest = c;
      }
      cols[shortest].appendChild(item);
      const ratio = Number(item.dataset.aspect) || 0.78;
      heights[shortest] += (1 / ratio) + 0.04;
    }
    el.galleryGrid.innerHTML = '';
    const frag = document.createDocumentFragment();
    for (const colEl of cols) frag.appendChild(colEl);
    el.galleryGrid.appendChild(frag);
    masonryColCount = colCount;
  }

  function relayoutMasonryIfNeeded(force = false) {
    if (!el.galleryGrid || el.galleryGrid.classList.contains('hidden') || state.posts.length === 0) return;
    const nextCols = computeMasonryColCount();
    if (!force && nextCols === masonryColCount) return;
    const items = Array.from(el.galleryGrid.querySelectorAll('.masonry-item'));
    if (items.length === 0) return;
    items.sort((a, b) => Number(a.dataset.index) - Number(b.dataset.index));
    distributeMasonryItems(items, nextCols);
    if (splitTrackIndex >= 0) {
      centerCardInMasonryViewport(splitTrackIndex, false);
    } else if (state.lbIndex >= 0) {
      centerCardInMasonryViewport(state.lbIndex, false);
    }
  }

  function renderCurrentPageCards() {
    el.galleryGrid.innerHTML = '';
    if (state.posts.length === 0) {
      masonryColCount = 0;
      el.galleryGrid.innerHTML = `
        <div class="masonry-empty-msg">
          本页没有符合当前筛选条件（Tag / 分级 / 屏蔽词 / 媒体类型）的图片。
        </div>
      `;
      return;
    }
    const orderMap = getSelectionOrderMap();
    const items = [];
    for (let i = 0; i < state.posts.length; i++) {
      items.push(createPostCard(state.posts[i], i, orderMap));
    }
    distributeMasonryItems(items, computeMasonryColCount());
  }

  function createPostCard(post, index, orderMap = null) {
    const item = document.createElement('div');
    const selKey = postSelectionKey(post);
    const selOrder = orderMap ? (orderMap.get(selKey) || 0) : 0;
    const isAnimated = post.mediaKind === 'gif' || post.mediaKind === 'video' || post.mediaKind === 'ugoira';
    const shouldAnimateEnter = index < 24;
    item.className = 'masonry-item'
      + (shouldAnimateEnter ? ' card-enter' : '')
      + (selOrder > 0 ? ' selected' : '')
      + (isAnimated ? ' is-animated' : '')
      + (state.lbIndex === index ? ' inspecting' : '');
    if (shouldAnimateEnter) {
      const delayMs = Math.min(index, 14) * 18;
      item.style.setProperty('--stagger-delay', `${delayMs}ms`);
      const clearEnter = () => item.classList.remove('card-enter');
      item.addEventListener('animationend', clearEnter, { once: true });
      setTimeout(clearEnter, delayMs + 520);
    }

    const ratio = getPostMasonryAspect(post);
    item.style.aspectRatio = ratio.toFixed(4);
    item.dataset.id = String(post.id);
    item.dataset.selKey = selKey;
    item.dataset.index = String(index);
    item.dataset.aspect = ratio.toFixed(4);

    const extLabel = post.mediaKind === 'ugoira' ? 'UGOIRA' : (post.fileExt || 'IMG').toUpperCase();
    const ratingCode = (post.rating || '?').toUpperCase();
    const fetchPrioAttr = index >= 18 ? ' fetchpriority="low"' : '';

    item.innerHTML = `
      <img class="masonry-thumb img-loading" src="${mediaProxyURL(post.thumbUrl)}" alt="#${post.id}" loading="lazy" decoding="async"${fetchPrioAttr}>
      <button type="button" class="masonry-check-hit" title="勾选/取消勾选（支持 Shift 连续勾选）" aria-label="勾选此图">
        <span class="masonry-check-badge">
          <svg class="check-icon-svg" viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round">
            <polyline points="20 6 9 17 4 12"/>
          </svg>
          <span class="check-num-label">${selOrder > 0 ? selOrder : ''}</span>
        </span>
      </button>
      <div class="masonry-hover-badges">
        ${isAnimated ? '<span class="masonry-badge-anim">▶</span>' : ''}
        <span>${escapeHTML(extLabel)}</span>
        <span class="masonry-badge-sep">·</span>
        <span class="masonry-badge-rating r-${escapeHTML(post.rating)}">${escapeHTML(ratingCode)}</span>
      </div>
      <div class="masonry-hover-foot">
        <span>${post.width}×${post.height} · ${formatBytes(post.fileSize)}</span>
        <span class="masonry-foot-score">★ ${post.score}</span>
      </div>
    `;

    const img = item.querySelector('.masonry-thumb');
    const markLoaded = () => {
      img.classList.remove('img-loading');
      img.classList.add('img-loaded');
    };
    if (img.complete && img.naturalWidth > 0) markLoaded();
    else {
      img.addEventListener('load', markLoaded, { once: true });
      img.addEventListener('error', markLoaded, { once: true });
    }

    const checkBtn = item.querySelector('.masonry-check-hit');
    checkBtn.addEventListener('click', (e) => {
      e.stopPropagation();
      toggleSelectIndex(index, e.shiftKey);
      const badge = checkBtn.querySelector('.masonry-check-badge');
      badge.classList.remove('check-pop');
      void badge.offsetWidth;
      badge.classList.add('check-pop');
    });
    item.addEventListener('click', () => openLightbox(index));
    return item;
  }

  // Proposal 2 borderless masonry needs zero pop-out card portal (pure 120fps native scroll)
  const dismissCardHoverPortal = () => {};

  if (el.galleryGrid && typeof ResizeObserver !== 'undefined') {
    let masonryResizeRaf = 0;
    const masonryRO = new ResizeObserver(() => {
      if (masonryResizeRaf) return;
      masonryResizeRaf = requestAnimationFrame(() => {
        masonryResizeRaf = 0;
        relayoutMasonryIfNeeded(false);
      });
    });
    masonryRO.observe(el.galleryGrid);
  }

  // Selection Management + Fly-to-Cart Parabolic Arc
  function launchFlyToCart(index) {
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const post = state.posts[index];
    if (!post) return;

    const card = el.galleryGrid.querySelector(`.masonry-item[data-index="${index}"]`);
    const targetEl = el.selectedCountBadge || el.fabCapsule;
    if (!card || !targetEl) return;

    const fromRect = card.getBoundingClientRect();
    const toRect = targetEl.getBoundingClientRect();
    if (fromRect.width === 0 || toRect.width === 0) return;

    const ghost = document.createElement('div');
    ghost.className = 'fly-cart-ghost';
    ghost.innerHTML = `<img src="${mediaProxyURL(post.thumbUrl)}" alt="">`;
    document.body.appendChild(ghost);

    const startX = fromRect.left + fromRect.width * 0.28 - 26;
    const startY = fromRect.top + fromRect.height * 0.22 - 31;
    const endX = toRect.left + toRect.width / 2 - 26;
    const endY = toRect.top + toRect.height / 2 - 31;
    const ctrlX = (startX + endX) / 2 + (endX >= startX ? 40 : -40);
    const ctrlY = Math.min(startY, endY) - 115;

    const duration = 500;
    const startTime = performance.now();

    function step(now) {
      const rawT = Math.min(1, (now - startTime) / duration);
      // Cubic ease-in-out for crisp acceleration into cart
      const t = rawT < 0.5 ? 2 * rawT * rawT : 1 - Math.pow(-2 * rawT + 2, 2) / 2;
      const omt = 1 - t;
      const x = omt * omt * startX + 2 * omt * t * ctrlX + t * t * endX;
      const y = omt * omt * startY + 2 * omt * t * ctrlY + t * t * endY;
      const scale = 1 - 0.66 * t;
      const rot = 14 * t;
      const opacity = rawT > 0.78 ? Math.max(0, 1 - (rawT - 0.78) / 0.22) : 1;

      ghost.style.transform = `translate3d(${x.toFixed(1)}px, ${y.toFixed(1)}px, 0) scale(${scale.toFixed(3)}) rotate(${rot.toFixed(1)}deg)`;
      ghost.style.opacity = String(opacity);

      if (rawT < 1) {
        requestAnimationFrame(step);
      } else {
        ghost.remove();
        el.fabCapsule.classList.remove('capsule-receive');
        void el.fabCapsule.offsetWidth;
        el.fabCapsule.classList.add('capsule-receive');
      }
    }
    requestAnimationFrame(step);
  }

  function toggleSelectIndex(index, shiftKey) {
    const post = state.posts[index];
    if (!post) return;

    const newlyAddedIndices = [];
    if (shiftKey && state.lastClickedIndex >= 0 && state.lastClickedIndex < state.posts.length) {
      const targetSelected = !state.selected.has(postSelectionKey(post));
      const lo = Math.min(state.lastClickedIndex, index);
      const hi = Math.max(state.lastClickedIndex, index);
      for (let i = lo; i <= hi; i++) {
        const p = state.posts[i];
        const k = postSelectionKey(p);
        if (targetSelected) {
          if (!state.selected.has(k)) newlyAddedIndices.push(i);
          state.selected.set(k, p);
        } else {
          state.selected.delete(k);
        }
      }
    } else {
      const k = postSelectionKey(post);
      if (state.selected.has(k)) {
        state.selected.delete(k);
      } else {
        state.selected.set(k, post);
        newlyAddedIndices.push(index);
      }
    }
    state.lastClickedIndex = index;
    syncAllCardSelectionClasses();
    updateSelectionUI();

    // Launch parabolic fly-to-cart ghost(s) when selecting from gallery
    if (state.lbIndex < 0 && newlyAddedIndices.length > 0) {
      newlyAddedIndices.slice(0, 6).forEach((idx, n) => {
        if (n === 0) launchFlyToCart(idx);
        else setTimeout(() => launchFlyToCart(idx), n * 48);
      });
    }
  }

  function syncAllCardSelectionClasses() {
    const orderMap = getSelectionOrderMap();
    el.galleryGrid.querySelectorAll('.masonry-item').forEach((card) => {
      const selOrder = orderMap.get(card.dataset.selKey || '') || 0;
      card.classList.toggle('selected', selOrder > 0);
      const numEl = card.querySelector('.check-num-label');
      if (numEl) numEl.textContent = selOrder > 0 ? String(selOrder) : '';
    });
  }

  function updateSelectionUI() {
    const count = state.selected.size;
    let totalBytes = 0;
    for (const p of state.selected.values()) totalBytes += p.fileSize || 0;

    const prevCount = el.selectedCountBadge.textContent;
    el.selectedCountBadge.textContent = String(count);
    if (prevCount !== String(count) && count > 0) {
      el.selectedCountBadge.classList.remove('count-bump');
      void el.selectedCountBadge.offsetWidth;
      el.selectedCountBadge.classList.add('count-bump');
    }
    el.selectedSizeText.textContent = count > 0 ? formatBytes(totalBytes) : '0 B';
    el.cartDrawerCount.textContent = String(count);
    el.toggleCartBtn.classList.toggle('has-items', count > 0);
    el.fabCapsule.classList.toggle('has-selection', count > 0);

    if (el.fabSelectAllBtn) {
      const hasPosts = state.posts.length > 0;
      const allPageSelected = hasPosts && state.posts.every((p) => state.selected.has(postSelectionKey(p)));
      el.fabSelectAllBtn.disabled = !hasPosts;
      el.fabSelectAllBtn.classList.toggle('active', allPageSelected);
      if (el.fabSelectAllLabel) {
        el.fabSelectAllLabel.textContent = allPageSelected ? '取消全选' : '全选';
      }
    }

    const isDownloading = !!(state.dlStatus && state.dlStatus.active);
    el.downloadBtn.classList.toggle('downloading', isDownloading);
    if (isDownloading) {
      const snap = state.dlStatus;
      const done = snap.done + snap.skipped + snap.failed + snap.cancelled;
      el.downloadBtn.disabled = false;
      el.downloadBtnLabel.textContent = `下载中 ${done}/${snap.total}` + (snap.speedBps > 0 ? ` · ${formatBytes(snap.speedBps)}/s` : '');
    } else {
      el.downloadBtn.disabled = count === 0;
      el.downloadBtnLabel.textContent = count > 0 ? `开始下载 (${count})` : '开始下载';
    }

    if (state.fabTrayOpen && state.fabTrayTab === 'cart') renderCartDrawer();
    if (state.lbIndex >= 0) updateLightboxSelectButton();
  }

  function renderCartDrawer() {
    el.cartDrawerCount.textContent = String(state.selected.size);
    if (state.selected.size === 0) {
      el.cartDrawerList.innerHTML = '<span style="color:var(--text-muted);font-size:12px;">尚未勾选任何图片（悬停图片点击左上角勾选圆圈即可勾选）</span>';
      return;
    }
    el.cartDrawerList.innerHTML = '';
    for (const post of state.selected.values()) {
      const chip = document.createElement('div');
      chip.className = 'cart-chip';
      const selKey = postSelectionKey(post);
      const srcPrefix = post.sourceName && post.sourceId && post.sourceId !== 'danbooru'
        ? `${escapeHTML(post.sourceName)} `
        : '';
      chip.innerHTML = `
        <img src="${mediaProxyURL(post.thumbUrl)}" alt="#${post.id}">
        <span>${srcPrefix}#${post.id} (${escapeHTML((post.fileExt || '').toUpperCase())})</span>
        <button class="cart-chip-remove" title="移除">&times;</button>
      `;
      chip.querySelector('.cart-chip-remove').onclick = () => {
        state.selected.delete(selKey);
        syncAllCardSelectionClasses();
        updateSelectionUI();
      };
      el.cartDrawerList.appendChild(chip);
    }
  }

  // Main Search Multi-Tag Tokenizer & Autocomplete
  function splitQueryTokens(raw) {
    return String(raw || '')
      .trim()
      .split(/[\s,，、;；]+/)
      .map((s) => s.trim())
      .filter(Boolean);
  }

  function renderActiveQueryTagsBar() {
    if (!el.activeQueryTagsBar) return;
    const tokens = splitQueryTokens(el.tagInput ? el.tagInput.value : '');
    const show = tokens.length >= 2;
    el.activeQueryTagsBar.classList.toggle('hidden', !show);
    if (el.workspace) el.workspace.classList.toggle('has-multi-tag-bar', show);
    if (!show) {
      el.activeQueryTagsBar.innerHTML = '';
      return;
    }
    el.activeQueryTagsBar.innerHTML = '';
    tokens.forEach((tok, idx) => {
      const chip = document.createElement('span');
      const isNeg = tok.startsWith('-');
      const isOr = tok.startsWith('~') || tok.includes('|');
      chip.className = 'query-tag-chip' + (isNeg ? ' is-neg' : (isOr ? ' is-or' : ''));
      const zh = state.showTagTranslation ? getTagZH(tok) : '';
      chip.innerHTML = `<span>${escapeHTML(tok)}</span>${zh ? `<span class="query-tag-chip-zh">${escapeHTML(zh)}</span>` : ''}<button type="button" class="query-tag-chip-del" title="移除此标签">&times;</button>`;
      chip.querySelector('.query-tag-chip-del').addEventListener('click', () => {
        const remaining = tokens.filter((_, i) => i !== idx);
        const nextVal = remaining.join(' ');
        el.tagInput.value = nextVal;
        el.clearSearchBtn.classList.toggle('hidden', !nextVal);
        updateStarButtonUI();
        updateResolvedDirPreview();
        renderActiveQueryTagsBar();
        if (state.hasSearched && state.currentView === 'results') {
          startNewSearch(false);
        } else {
          el.tagInput.focus();
        }
      });
      el.activeQueryTagsBar.appendChild(chip);
    });
  }

  function getCurrentTokenRange(inputEl) {
    const val = inputEl.value;
    const pos = inputEl.selectionStart ?? val.length;
    const sepRe = /[\s,，、;；|]/;
    let start = pos;
    while (start > 0 && !sepRe.test(val[start - 1])) start--;
    let end = pos;
    while (end < val.length && !sepRe.test(val[end])) end++;
    return { start, end, token: val.slice(start, end) };
  }

  function scheduleAutocomplete() {
    clearTimeout(state.acTimer);
    const { token } = getCurrentTokenRange(el.tagInput);
    const clean = token.replace(/^[-~]/, '');
    const minLen = hasCJK(clean) ? 1 : 2;
    if (clean.length < minLen || clean.includes(':')) { hideAutocomplete(); return; }
    state.acTimer = setTimeout(async () => {
      try {
        const items = await apiJSON(`/api/autocomplete?q=${encodeURIComponent(token)}&sourceId=${encodeURIComponent(state.sourceId)}`);
        if (!Array.isArray(items) || items.length === 0) { hideAutocomplete(); return; }
        state.acItems = items;
        state.acActiveIdx = -1;
        renderAutocomplete();
      } catch { hideAutocomplete(); }
    }, hasCJK(clean) ? 100 : 180);
  }

  function renderAutocomplete() {
    if (state.qsPanelOpen) {
      state.qsPanelOpen = false;
      updateQuickSearchUI();
    }
    el.autocompleteList.innerHTML = '';
    state.acItems.forEach((item, idx) => {
      const row = document.createElement('div');
      row.className = 'ac-item' + (idx === state.acActiveIdx ? ' active' : '');
      const ant = item.antecedent ? `<span class="ac-antecedent">→ ${escapeHTML(item.antecedent)}</span>` : '';
      let zhHTML = '';
      if (item.zh) {
        const synNote = item.matchedAs && item.matchedAs !== item.zh ? ` (${item.matchedAs})` : '';
        zhHTML = `<span class="ac-zh">${escapeHTML(item.zh + synNote)}</span>`;
      }
      const localTag = item.source === 'local' ? `<span class="ac-local-badge">词典</span>` : '';
      row.innerHTML = `
        <div class="ac-main">
          <span class="ac-tag ac-cat-${item.category ?? 0}">${escapeHTML(item.value)}</span>
          ${zhHTML}${ant}
        </div>
        <div class="ac-meta-right">${localTag}<span class="ac-count">${formatCount(item.post_count || 0)}</span></div>
      `;
      row.addEventListener('mousedown', (e) => {
        e.preventDefault();
        if (item.zh) state.tagTranslations.set(item.value.toLowerCase(), item.zh);
        applyAutocomplete(item.value);
      });
      el.autocompleteList.appendChild(row);
    });
    el.autocompleteList.classList.remove('hidden');
  }

  function applyAutocomplete(value) {
    const { start, end } = getCurrentTokenRange(el.tagInput);
    const val = el.tagInput.value;
    const before = val.slice(0, start);
    const after = val.slice(end).replace(/^\s+/, '');
    const nextVal = before + value + ' ' + after;
    el.tagInput.value = nextVal;
    const cursor = (before + value + ' ').length;
    el.tagInput.setSelectionRange(cursor, cursor);
    el.clearSearchBtn.classList.toggle('hidden', !nextVal);
    hideAutocomplete();
    updateStarButtonUI();
    updateResolvedDirPreview();
    renderActiveQueryTagsBar();
    el.tagInput.focus();
  }

  function hideAutocomplete() {
    state.acItems = [];
    state.acActiveIdx = -1;
    el.autocompleteList.classList.add('hidden');
  }

  // Blocked Tags Tab (Unified inside Sidebar)
  async function syncBlockedTabFromState() {
    state.blockedDraft = [...state.blockedTags];
    renderBlockedDraftUI();
    await ensureTranslations(state.blockedDraft);
    renderBlockedDraftUI();
  }

  function renderBlockedDraftUI() {
    el.blockedListCount.textContent = String(state.blockedDraft.length);
    const draftSet = new Set(state.blockedDraft);

    if (el.settingsBlockedCard) {
      el.settingsBlockedCard.querySelectorAll('.quick-block-chip').forEach((chip) => {
        chip.classList.toggle('added', draftSet.has(chip.dataset.tag));
      });
    }

    if (state.blockedDraft.length === 0) {
      el.blockedTagsList.innerHTML = '<span style="color:var(--text-muted);font-size:12px;">暂未添加任何屏蔽词</span>';
      return;
    }

    el.blockedTagsList.innerHTML = '';
    for (const tag of state.blockedDraft) {
      const chip = document.createElement('span');
      chip.className = 'blocked-tag-chip';
      const zh = state.showTagTranslation ? getTagZH(tag) : '';
      const zhSpan = zh ? `<span class="tag-zh">${escapeHTML(zh)}</span>` : '';
      chip.innerHTML = `<span class="blocked-tag-label" title="${escapeHTML(zh ? `${tag} · ${zh}（左键复制 · 右键搜索或加入搜索栏）` : '左键复制 · 右键搜索或加入搜索栏')}"><span>${escapeHTML(tag)}</span>${zhSpan}</span><button type="button" title="移除">&times;</button>`;
      const labelEl = chip.querySelector('.blocked-tag-label');
      labelEl.addEventListener('click', () => copyTagToClipboard(tag));
      labelEl.addEventListener('contextmenu', (e) => openTagContextMenu(e, tag, chip));
      chip.querySelector('button').onclick = () => {
        state.blockedDraft = state.blockedDraft.filter((t) => t !== tag);
        renderBlockedDraftUI();
      };
      el.blockedTagsList.appendChild(chip);
    }
  }

  async function addDraftBlockedTagsFromInput() {
    const rawTokens = parseTagTokens(el.blockedTagInput.value);
    if (rawTokens.length === 0) return;

    const resolved = [];
    for (const tok of rawTokens) {
      if (hasCJK(tok)) {
        try {
          const hits = await apiJSON(`/api/autocomplete?q=${encodeURIComponent(tok)}`);
          if (Array.isArray(hits) && hits.length > 0) {
            resolved.push(hits[0].value);
            if (hits[0].zh) state.tagTranslations.set(hits[0].value.toLowerCase(), hits[0].zh);
            continue;
          }
        } catch {}
      }
      resolved.push(tok);
    }

    state.blockedDraft = dedupTags([...state.blockedDraft, ...resolved]);
    el.blockedTagInput.value = '';
    hideBlockedAutocomplete();
    renderBlockedDraftUI();
    await ensureTranslations(resolved);
    renderBlockedDraftUI();
    el.blockedTagInput.focus();
  }

  function scheduleBlockedAutocomplete() {
    clearTimeout(state.blockedAcTimer);
    const { token } = getCurrentTokenRange(el.blockedTagInput);
    const clean = token.replace(/^-/, '');
    const minLen = hasCJK(clean) ? 1 : 2;
    if (clean.length < minLen || clean.includes(':') || clean.includes('*')) { hideBlockedAutocomplete(); return; }
    state.blockedAcTimer = setTimeout(async () => {
      try {
        const items = await apiJSON(`/api/autocomplete?q=${encodeURIComponent(clean)}`);
        if (!Array.isArray(items) || items.length === 0) { hideBlockedAutocomplete(); return; }
        state.blockedAcItems = items;
        state.blockedAcActiveIdx = -1;
        renderBlockedAutocomplete();
      } catch { hideBlockedAutocomplete(); }
    }, hasCJK(clean) ? 100 : 180);
  }

  function renderBlockedAutocomplete() {
    el.blockedAcList.innerHTML = '';
    state.blockedAcItems.forEach((item, idx) => {
      const row = document.createElement('div');
      row.className = 'ac-item' + (idx === state.blockedAcActiveIdx ? ' active' : '');
      let zhHTML = '';
      if (item.zh) {
        const synNote = item.matchedAs && item.matchedAs !== item.zh ? ` (${item.matchedAs})` : '';
        zhHTML = `<span class="ac-zh">${escapeHTML(item.zh + synNote)}</span>`;
      }
      row.innerHTML = `
        <div class="ac-main"><span class="ac-tag ac-cat-${item.category ?? 0}">${escapeHTML(item.value)}</span>${zhHTML}</div>
        <span class="ac-count">${formatCount(item.post_count || 0)}</span>
      `;
      row.addEventListener('mousedown', (e) => {
        e.preventDefault();
        if (item.zh) state.tagTranslations.set(item.value.toLowerCase(), item.zh);
        state.blockedDraft = dedupTags([...state.blockedDraft, item.value]);
        el.blockedTagInput.value = '';
        hideBlockedAutocomplete();
        renderBlockedDraftUI();
        el.blockedTagInput.focus();
      });
      el.blockedAcList.appendChild(row);
    });
    el.blockedAcList.classList.remove('hidden');
  }

  function hideBlockedAutocomplete() {
    state.blockedAcItems = [];
    state.blockedAcActiveIdx = -1;
    el.blockedAcList.classList.add('hidden');
  }

  async function saveBlockedTags(nextList, shouldReload = true) {
    state.blockedTags = dedupTags(nextList);
    state.blockedDraft = [...state.blockedTags];
    updateBlockedBadgeUI();
    renderBlockedDraftUI();
    if (state.config) {
      state.config.blockedTags = [...state.blockedTags];
      try {
        const res = await apiJSON('/api/settings', { method: 'POST', body: JSON.stringify(state.config) });
        state.config = res.config;
      } catch (err) {
        showToast('保存屏蔽词失败: ' + err.message, 'err');
        return;
      }
    }
    if (shouldReload && state.hasSearched) startNewSearch(false);
  }

  async function quickBlockTagFromLightbox(tag) {
    const clean = tag.toLowerCase().trim();
    if (!clean) return;
    if (state.blockedTags.includes(clean)) { showToast(`${clean} 已在屏蔽词列表中`); return; }
    await saveBlockedTags([...state.blockedTags, clean], false);
    showToast(`已屏蔽标签「${clean}」，已刷新搜索结果`, 'ok');
    if (state.lbIndex >= 0) closeLightbox(true);
    if (state.hasSearched) startNewSearch(false);
  }

  async function toggleBlockTagFromMenu(tag) {
    const clean = String(tag || '').toLowerCase().trim();
    if (!clean) return;
    if (state.blockedTags.includes(clean)) {
      await saveBlockedTags(state.blockedTags.filter((t) => t !== clean), false);
      showToast(`已取消屏蔽「${clean}」`, 'ok');
      if (state.lbIndex >= 0) renderLightbox();
      if (state.hasSearched) startNewSearch(false);
    } else {
      await quickBlockTagFromLightbox(clean);
    }
  }

  // Settings Tab (Unified inside Sidebar)
  function populateSettingsForm() {
    const cfg = state.config || {};
    el.cfgProxyMode.value = cfg.proxyMode || 'auto';
    el.cfgProxyUrl.value = cfg.proxyUrl || '';
    el.cfgBaseUrl.value = cfg.baseUrl || 'https://danbooru.donmai.us';
    el.cfgUsername.value = cfg.username || '';
    el.cfgApiKey.value = cfg.apiKey || '';
    el.cfgMaxApiTags.value = cfg.maxApiTags || 2;
    el.cfgPerPage.value = state.perPage || cfg.perPage || 40;
    el.cfgSaveDir.value = cfg.saveDir || '';
    el.cfgNamingMode.value = cfg.namingMode || 'id_artist';
    el.cfgDownloadQuality.value = cfg.downloadQuality || 'original';
    el.cfgConcurrency.value = cfg.concurrency || 3;
    if (el.cfgWindowBackdrop) el.cfgWindowBackdrop.value = cfg.windowBackdrop || 'mica';
    const opPct = typeof cfg.windowBackdropOpacity === 'number'
      ? Math.max(0, Math.min(95, Math.round(cfg.windowBackdropOpacity)))
      : state.windowBackdropOpacity;
    applyBackdropOpacity(opPct);
    syncBackdropOpacityRowVisibility();
    if (el.cfgThemeGroup) {
      el.cfgThemeGroup.querySelectorAll('.seg-btn').forEach((btn) => {
        btn.classList.toggle('active', btn.dataset.themeChoice === state.themeMode);
      });
    }
    if (el.cfgShowTagTranslation) el.cfgShowTagTranslation.checked = !!state.showTagTranslation;
    el.cfgSkipExisting.checked = cfg.skipExisting !== false;
    el.cfgSubfolderByTag.checked = !!cfg.subfolderByTag;
    if (el.cfgSkipDownloadPrompt) el.cfgSkipDownloadPrompt.checked = !!cfg.skipDownloadDirPrompt;
    updateResolvedDirPreview();

    const lines = [];
    if (state.configPath) lines.push(`配置：${state.configPath}`);
    if (state.cacheDir) lines.push(`缓存：${state.cacheDir}`);
    el.configPathNote.textContent = lines.join('\n');
    el.configPathNote.style.whiteSpace = 'pre-line';
    el.testConnResult.textContent = '';
    el.testConnResult.className = 'test-conn-result';
    syncManualProxyVisibility();
  }

  function syncManualProxyVisibility() {
    el.manualProxyRow.classList.toggle('hidden', el.cfgProxyMode.value !== 'manual');
  }

  function collectSettingsForm() {
    return {
      ...(state.config || {}),
      proxyMode: el.cfgProxyMode.value,
      proxyUrl: el.cfgProxyUrl.value.trim(),
      sourceId: state.sourceId,
      baseUrl: el.cfgBaseUrl.value.trim() || 'https://danbooru.donmai.us',
      username: el.cfgUsername.value.trim(),
      apiKey: el.cfgApiKey.value.trim(),
      maxApiTags: Number(el.cfgMaxApiTags.value) || 2,
      perPage: Number(el.cfgPerPage.value) || 40,
      blockedTags: [...state.blockedTags],
      quickSearches: [...state.quickSearches],
      ratingIllustrations: { ...state.ratingIllustrations },
      filterIllustrations: state.filterIllustrations.map((x) => ({ ...x })),
      settingsIllustrations: state.settingsIllustrations.map((x) => ({ ...x })),
      saveDir: el.cfgSaveDir.value.trim(),
      namingMode: el.cfgNamingMode.value,
      downloadQuality: el.cfgDownloadQuality.value,
      concurrency: Number(el.cfgConcurrency.value) || 3,
      skipExisting: el.cfgSkipExisting.checked,
      subfolderByTag: el.cfgSubfolderByTag.checked,
      skipDownloadDirPrompt: !!(el.cfgSkipDownloadPrompt && el.cfgSkipDownloadPrompt.checked),
      defaultRatings: Array.from(state.ratings),
      defaultMediaType: state.mediaType,
      showTagTranslation: el.cfgShowTagTranslation ? el.cfgShowTagTranslation.checked : state.showTagTranslation,
      themeMode: state.themeMode,
      windowBackdrop: el.cfgWindowBackdrop ? el.cfgWindowBackdrop.value : (state.config?.windowBackdrop || 'mica'),
      windowBackdropOpacity: state.windowBackdropOpacity,
      windowBackdropOpacityCustom: true,
    };
  }

  async function persistQuickFilters() {
    if (!state.config) return;
    state.config.defaultRatings = Array.from(state.ratings);
    state.config.defaultMediaType = state.mediaType;
    state.config.perPage = state.perPage;
    state.config.showTagTranslation = state.showTagTranslation;
    apiJSON('/api/settings', { method: 'POST', body: JSON.stringify(state.config) }).catch(() => {});
  }

  async function pickFolderInto(targetInput, persist = true) {
    try {
      const res = await apiJSON('/api/pick-folder', {
        method: 'POST',
        body: JSON.stringify({ initialDir: targetInput.value.trim(), persist }),
      });
      if (!res.cancelled && res.path) {
        targetInput.value = res.path;
        if (persist) {
          el.cfgSaveDir.value = res.path;
          if (res.config) state.config = res.config;
          updateResolvedDirPreview();
          showToast('已更新默认保存目录', 'ok');
        }
        return res.path;
      }
    } catch (err) {
      showToast('打开文件夹选择器失败: ' + err.message, 'err');
    }
    return '';
  }

  // Shared-Surface Proposal 3 Right Preview Pane + Collapsing/Squeezing Hero Artwork Scroll
  let inspectorScrollRaf = 0;
  let splitTrackRaf = 0;
  let splitTrackIndex = -1;
  let splitTrackUntil = 0;

  function stopSplitCardTracking() {
    if (splitTrackRaf) {
      cancelAnimationFrame(splitTrackRaf);
      splitTrackRaf = 0;
    }
    splitTrackIndex = -1;
    splitTrackUntil = 0;
  }

  function centerCardInMasonryViewport(index, smooth = false) {
    if (index < 0 || !el.workspaceScroll || !el.galleryGrid) return;
    const card = el.galleryGrid.querySelector(`.masonry-item[data-index="${index}"]`);
    if (!card) return;
    const scroller = el.workspaceScroll;
    const scrollRect = scroller.getBoundingClientRect();
    const cardRect = card.getBoundingClientRect();
    if (scrollRect.height <= 0 || cardRect.height <= 0) return;
    const targetTop = scroller.scrollTop
      + (cardRect.top - scrollRect.top)
      - (scrollRect.height - cardRect.height) / 2;
    const maxScroll = Math.max(0, scroller.scrollHeight - scroller.clientHeight);
    const clamped = Math.max(0, Math.min(maxScroll, targetTop));
    scroller.scrollTo({ top: clamped, behavior: smooth ? 'smooth' : 'instant' });
  }

  // Keep the clicked card dead-center in the left masonry viewport across the entire 360ms flex-basis squeeze & column re-pack
  function lockCardCenterDuringSplitTransition(index, durationMs = 430) {
    stopSplitCardTracking();
    if (index < 0) return;
    splitTrackIndex = index;
    splitTrackUntil = performance.now() + durationMs;
    const tick = (now) => {
      if (splitTrackIndex < 0) {
        splitTrackRaf = 0;
        return;
      }
      relayoutMasonryIfNeeded(false);
      centerCardInMasonryViewport(splitTrackIndex, false);
      if (now < splitTrackUntil) {
        splitTrackRaf = requestAnimationFrame(tick);
      } else {
        splitTrackRaf = 0;
        splitTrackIndex = -1;
      }
    };
    centerCardInMasonryViewport(index, false);
    splitTrackRaf = requestAnimationFrame(tick);
  }

  if (el.workspaceScroll) {
    el.workspaceScroll.addEventListener('wheel', stopSplitCardTracking, { passive: true });
    el.workspaceScroll.addEventListener('pointerdown', stopSplitCardTracking, { passive: true });
  }

  function syncInspectingHighlight(index) {
    el.galleryGrid.querySelectorAll('.masonry-item.inspecting').forEach((n) => n.classList.remove('inspecting'));
    if (index >= 0) {
      const activeCard = el.galleryGrid.querySelector(`.masonry-item[data-index="${index}"]`);
      if (activeCard) activeCard.classList.add('inspecting');
    }
  }

  function applyInspectorHeroSqueeze() {
    if (!el.inspectorScroll || !el.lbStage) return;
    const st = el.inspectorScroll.scrollTop;
    const heroH = el.inspectorHeroWrap ? (el.inspectorHeroWrap.offsetHeight || 420) : 420;
    const p = Math.max(0, Math.min(1, st / Math.max(120, heroH * 0.92)));
    const translateY = st * 0.44;
    const scale = 1 - p * 0.18;
    const opacity = Math.max(0, 1 - Math.pow(p, 1.32));
    el.lbStage.style.transform = `translate3d(0, ${translateY.toFixed(1)}px, 0) scale(${scale.toFixed(4)})`;
    el.lbStage.style.opacity = opacity.toFixed(3);
    if (el.inspectorMetaBar) {
      el.inspectorMetaBar.classList.toggle('is-stuck', st >= heroH - 12);
    }
  }

  function resetInspectorScroll() {
    if (el.inspectorScroll) el.inspectorScroll.scrollTop = 0;
    if (el.lbStage) {
      el.lbStage.style.transform = 'translate3d(0, 0, 0) scale(1)';
      el.lbStage.style.opacity = '1';
    }
    if (el.inspectorMetaBar) el.inspectorMetaBar.classList.remove('is-stuck');
  }

  function openLightbox(index) {
    if (index < 0 || index >= state.posts.length) return;
    const wasAlreadyOpen = el.workspace.classList.contains('inspecting-open');
    if (state.filterOpen) closeFilterPopover();
    if (state.drawerOpen) closeDrawer();
    state.lbClosing = false;
    state.lbIndex = index;
    state.lbShowingOrig = false;

    el.workspace.classList.add('inspecting-open');
    resetInspectorScroll();
    syncInspectingHighlight(index);
    renderLightbox();
    if (!wasAlreadyOpen) {
      lockCardCenterDuringSplitTransition(index, 440);
    } else {
      centerCardInMasonryViewport(index, true);
    }
  }

  function closeLightbox(immediate = false) {
    hideTagContextMenu();
    if (state.lbIndex < 0 && !el.workspace.classList.contains('inspecting-open')) return;

    const closingIndex = state.lbIndex;
    if (state.lbZoom > 1.02) resetLightboxZoom(false);
    el.lbVideo.pause();
    el.lbVideo.removeAttribute('src');
    el.lbVideo.load();
    el.workspace.classList.remove('inspecting-open');
    resetInspectorScroll();
    syncInspectingHighlight(-1);
    state.lbIndex = -1;
    state.lbClosing = false;

    if (!immediate && closingIndex >= 0) {
      lockCardCenterDuringSplitTransition(closingIndex, 440);
      const card = el.galleryGrid.querySelector(`.masonry-item[data-index="${closingIndex}"]`);
      if (card) {
        card.classList.remove('card-return-flash');
        void card.offsetWidth;
        card.classList.add('card-return-flash');
      }
    } else {
      stopSplitCardTracking();
    }
  }

  function renderLightbox() {
    hideTagContextMenu();
    const post = state.posts[state.lbIndex];
    if (!post) return;
    resetLightboxZoom();
    resetInspectorScroll();
    syncInspectingHighlight(state.lbIndex);
    if (splitTrackIndex < 0) {
      centerCardInMasonryViewport(state.lbIndex, true);
    }

    el.lbPrevBtn.disabled = state.lbIndex <= 0;
    el.lbNextBtn.disabled = state.lbIndex >= state.posts.length - 1;
    el.lbPostLink.textContent = `#${post.id}`;
    el.lbRatingBadge.textContent = (post.rating || '?').toUpperCase();
    el.lbRatingBadge.className = `rating-badge r-${post.rating}`;
    el.lbFormatBadge.textContent = (post.fileExt || 'IMG').toUpperCase();
    el.lbFormatBadge.className = 'format-badge' + (post.mediaKind !== 'static' ? ' animated' : '');

    if (el.lbMetaInline) {
      el.lbMetaInline.textContent = `${post.width}×${post.height} · ${formatBytes(post.fileSize)} · ★ ${post.score} · ♥ ${post.favCount} · ${post.sourceName || 'Danbooru'}`;
    }

    updateLightboxSelectButton();

    el.lbVideo.pause();
    el.lbVideo.removeAttribute('src');
    el.lbVideo.load();
    el.lbVideo.classList.add('hidden');
    el.lbImage.classList.add('hidden');
    el.lbSpinner.classList.remove('hidden');

    const previewUrl = state.lbShowingOrig ? post.originalUrl : (post.sampleUrl || post.originalUrl);
    const isVideoURL = /\.(mp4|webm)(\?|$)/i.test(previewUrl) || post.mediaKind === 'video';

    if (isVideoURL) {
      el.lbLoadOrigBtn.classList.add('hidden');
      el.lbZoomBadge.classList.add('hidden');
      el.lbResetZoomBtn.classList.add('hidden');
      el.lbQualityBadge.textContent = '视频播放预览';
      el.lbVideo.src = mediaProxyURL(previewUrl);
      el.lbVideo.onloadeddata = () => el.lbSpinner.classList.add('hidden');
      el.lbVideo.onerror = () => { el.lbSpinner.textContent = '视频加载失败（可点击右侧直接下载）'; };
      el.lbVideo.classList.remove('hidden');
    } else {
      const canLoadOrig = !state.lbShowingOrig && post.originalUrl && post.originalUrl !== post.sampleUrl;
      el.lbLoadOrigBtn.classList.toggle('hidden', !canLoadOrig);
      el.lbZoomBadge.classList.remove('hidden');
      el.lbQualityBadge.textContent = state.lbShowingOrig || !canLoadOrig ? '100% 原图' : '高清预览图';
      el.lbSpinner.textContent = '加载预览中...';
      el.lbImage.onload = () => el.lbSpinner.classList.add('hidden');
      el.lbImage.onerror = () => { el.lbSpinner.textContent = '预览加载失败，请检查代理连接'; };
      el.lbImage.src = mediaProxyURL(previewUrl);
      el.lbImage.classList.remove('hidden');
      el.lbImage.classList.add('zoomable');
    }

    const blockedSet = new Set(state.blockedTags);
    const groups = [
      { label: '画师 (Artist)', cls: 'cat-artist', items: post.artists },
      { label: '角色 (Character)', cls: 'cat-character', items: post.characters },
      { label: '作品 (Copyright)', cls: 'cat-copyright', items: post.copyrights },
      { label: '常规标签 (General)', cls: 'cat-general', items: post.generalTags },
      { label: '元标签 (Meta)', cls: 'cat-meta', items: post.metaTags },
    ];
    el.lbTagsContainer.innerHTML = '';
    for (const g of groups) {
      if (!g.items || g.items.length === 0) continue;
      const sec = document.createElement('div');
      const title = document.createElement('div');
      title.className = 'tag-group-label';
      title.textContent = g.label;
      const wrap = document.createElement('div');
      wrap.className = 'tag-pills';
      for (const tag of g.items) {
        const pillWrap = document.createElement('span');
        pillWrap.className = 'tag-pill-wrap';

        const zh = getTagZH(tag);
        const pill = document.createElement('button');
        pill.className = `tag-pill ${g.cls}`;
        if (state.showTagTranslation && zh) {
          pill.innerHTML = `<span>${escapeHTML(tag)}</span><span class="tag-zh">${escapeHTML(zh)}</span>`;
        } else {
          pill.textContent = tag;
        }
        pill.title = zh
          ? `${tag} · ${zh}（左键复制 · 右键搜索或添加进搜索栏）`
          : `${tag}（左键复制 · 右键搜索或添加进搜索栏）`;
        pill.onclick = () => copyTagToClipboard(tag, pill);
        pill.addEventListener('contextmenu', (e) => openTagContextMenu(e, tag, pillWrap));

        const blockBtn = document.createElement('button');
        blockBtn.className = 'tag-pill-block' + (blockedSet.has(tag.toLowerCase()) ? ' is-blocked' : '');
        blockBtn.textContent = '⊘';
        blockBtn.title = zh ? `屏蔽标签 ${tag} (${zh})` : `屏蔽标签 ${tag}`;
        blockBtn.onclick = () => quickBlockTagFromLightbox(tag);

        pillWrap.appendChild(pill);
        pillWrap.appendChild(blockBtn);
        wrap.appendChild(pillWrap);
      }
      sec.appendChild(title);
      sec.appendChild(wrap);
      el.lbTagsContainer.appendChild(sec);
    }
  }

  function clampLightboxPan() {
    if (state.lbZoom <= 1.01) {
      state.lbPanX = 0;
      state.lbPanY = 0;
      return;
    }
    const stageRect = (el.lbMediaArea || el.lbStage).getBoundingClientRect();
    const baseW = el.lbImage.offsetWidth || 1;
    const baseH = el.lbImage.offsetHeight || 1;
    const scaledW = baseW * state.lbZoom;
    const scaledH = baseH * state.lbZoom;
    const maxPanX = Math.max(0, (scaledW - (stageRect.width - 20)) / 2);
    const maxPanY = Math.max(0, (scaledH - (stageRect.height - 16)) / 2);
    state.lbPanX = Math.max(-maxPanX, Math.min(maxPanX, state.lbPanX));
    state.lbPanY = Math.max(-maxPanY, Math.min(maxPanY, state.lbPanY));
  }

  function applyLightboxZoomTransform(smooth = false) {
    clampLightboxPan();
    el.lbImage.style.transition = smooth ? 'transform 0.2s cubic-bezier(0.22, 1, 0.36, 1)' : 'none';
    el.lbImage.style.transform = `translate3d(${state.lbPanX.toFixed(1)}px, ${state.lbPanY.toFixed(1)}px, 0) scale(${state.lbZoom.toFixed(4)})`;
    const isZoomed = state.lbZoom > 1.02;
    el.lbImage.classList.toggle('zoomed', isZoomed);
    el.lbZoomBadge.textContent = `${Math.round(state.lbZoom * 100)}%`;
    el.lbResetZoomBtn.classList.toggle('hidden', !isZoomed);
  }

  function resetLightboxZoom(smooth = false) {
    state.lbZoom = 1;
    state.lbPanX = 0;
    state.lbPanY = 0;
    el.lbImage.classList.remove('zoomed', 'panning');
    applyLightboxZoomTransform(smooth);
  }

  function initLightboxZoomAndPan() {
    let panning = false;
    let startX = 0;
    let startY = 0;
    let startPanX = 0;
    let startPanY = 0;

    if (el.inspectorScroll) {
      el.inspectorScroll.addEventListener('scroll', () => {
        hideTagContextMenu();
        if (inspectorScrollRaf) return;
        inspectorScrollRaf = requestAnimationFrame(() => {
          inspectorScrollRaf = 0;
          applyInspectorHeroSqueeze();
        });
      }, { passive: true });
    }

    el.lbStage.addEventListener('wheel', (e) => {
      if (state.lbIndex < 0 || el.lbImage.classList.contains('hidden')) return;
      // When scrolled down into tags, let wheel scroll naturally back up to restore hero artwork
      if (el.inspectorScroll && el.inspectorScroll.scrollTop > 4) return;
      // At 100% zoom, scrolling DOWN naturally scrolls into tags & squeezes hero artwork upward!
      if (state.lbZoom <= 1.02 && e.deltaY > 0) return;

      e.preventDefault();
      e.stopPropagation();

      const oldZoom = state.lbZoom;
      const factor = e.deltaY < 0 ? 1.18 : 1 / 1.18;
      let nextZoom = Math.max(1, Math.min(8, oldZoom * factor));
      if (nextZoom < 1.04) nextZoom = 1;

      if (nextZoom === 1) {
        resetLightboxZoom(true);
        return;
      }

      // Zoom around mouse cursor relative to media viewport center
      const stageRect = (el.lbMediaArea || el.lbStage).getBoundingClientRect();
      const cx = stageRect.left + stageRect.width / 2;
      const cy = stageRect.top + stageRect.height / 2;
      const dx = e.clientX - cx;
      const dy = e.clientY - cy;
      const ratio = nextZoom / oldZoom;
      state.lbPanX = dx - (dx - state.lbPanX) * ratio;
      state.lbPanY = dy - (dy - state.lbPanY) * ratio;
      state.lbZoom = nextZoom;
      applyLightboxZoomTransform(false);
    }, { passive: false });

    el.lbImage.addEventListener('pointerdown', (e) => {
      if (e.button !== 0 || state.lbZoom <= 1.02) return;
      e.preventDefault();
      panning = true;
      el.lbImage.classList.add('panning');
      el.lbImage.setPointerCapture(e.pointerId);
      startX = e.clientX;
      startY = e.clientY;
      startPanX = state.lbPanX;
      startPanY = state.lbPanY;
    });

    el.lbImage.addEventListener('pointermove', (e) => {
      if (!panning) return;
      state.lbPanX = startPanX + (e.clientX - startX);
      state.lbPanY = startPanY + (e.clientY - startY);
      applyLightboxZoomTransform(false);
    });

    const endPan = (e) => {
      if (!panning) return;
      panning = false;
      el.lbImage.classList.remove('panning');
      try { el.lbImage.releasePointerCapture(e.pointerId); } catch {}
    };
    el.lbImage.addEventListener('pointerup', endPan);
    el.lbImage.addEventListener('pointercancel', endPan);

    el.lbImage.addEventListener('dblclick', (e) => {
      if (state.lbIndex < 0) return;
      e.preventDefault();
      if (state.lbZoom > 1.05) {
        resetLightboxZoom(true);
      } else {
        const stageRect = (el.lbMediaArea || el.lbStage).getBoundingClientRect();
        const dx = e.clientX - (stageRect.left + stageRect.width / 2);
        const dy = e.clientY - (stageRect.top + stageRect.height / 2);
        state.lbZoom = 2.4;
        state.lbPanX = -dx * 1.1;
        state.lbPanY = -dy * 1.1;
        applyLightboxZoomTransform(true);
      }
    });

    el.lbResetZoomBtn.addEventListener('click', () => resetLightboxZoom(true));
  }

  initLightboxZoomAndPan();

  function updateLightboxSelectButton() {
    const post = state.posts[state.lbIndex];
    if (!post) return;
    const isSel = state.selected.has(postSelectionKey(post));
    el.lbSelectBtn.textContent = isSel ? '✓ 已勾选' : '勾选 (Space)';
    el.lbSelectBtn.classList.toggle('is-selected', isSel);
  }

  async function copyTagToClipboard(tag, triggerEl = null) {
    const text = String(tag || '').trim();
    if (!text) return;
    let copied = false;
    try {
      if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
        await navigator.clipboard.writeText(text);
        copied = true;
      }
    } catch {}
    if (!copied) {
      try {
        const ta = document.createElement('textarea');
        ta.value = text;
        ta.setAttribute('readonly', '');
        ta.style.position = 'fixed';
        ta.style.left = '-9999px';
        ta.style.opacity = '0';
        document.body.appendChild(ta);
        ta.select();
        copied = document.execCommand('copy');
        ta.remove();
      } catch {}
    }
    if (copied) {
      if (triggerEl) {
        triggerEl.classList.add('copied');
        setTimeout(() => triggerEl.classList.remove('copied'), 320);
      }
      const zh = state.showTagTranslation ? getTagZH(text) : '';
      showToast(zh ? `已复制标签：${text}（${zh}）` : `已复制标签：${text}`, 'ok');
    } else {
      showToast('复制失败，请手动选中复制', 'err');
    }
  }

  function searchTagDirectly(tag) {
    const clean = String(tag || '').trim();
    if (!clean) return;
    if (state.lbIndex >= 0) closeLightbox(true);
    el.tagInput.value = clean;
    el.clearSearchBtn.classList.remove('hidden');
    updateStarButtonUI();
    updateResolvedDirPreview();
    renderActiveQueryTagsBar();
    startNewSearch(true);
  }

  function appendTagToSearch(tag) {
    const clean = String(tag || '').trim();
    if (!clean) return;
    const parts = splitQueryTokens(el.tagInput.value);
    if (!parts.some((p) => p.toLowerCase() === clean.toLowerCase())) {
      parts.push(clean);
      const nextVal = parts.join(' ') + ' ';
      el.tagInput.value = nextVal;
      el.clearSearchBtn.classList.remove('hidden');
      updateStarButtonUI();
      updateResolvedDirPreview();
      renderActiveQueryTagsBar();
      el.tagInput.focus();
      try { el.tagInput.setSelectionRange(nextVal.length, nextVal.length); } catch {}
      showToast(`已将 ${clean} 添加进搜索栏`, 'ok');
    } else {
      showToast(`${clean} 已在搜索栏中`);
    }
  }

  // PC Tag Right-Click Context Menu
  let tagCtxCurrentTag = '';
  let tagCtxAnchorWrap = null;

  function hideTagContextMenu() {
    if (tagCtxAnchorWrap) {
      tagCtxAnchorWrap.classList.remove('ctx-open');
      tagCtxAnchorWrap = null;
    }
    tagCtxCurrentTag = '';
    if (el.tagContextMenu) el.tagContextMenu.classList.add('hidden');
  }

  function openTagContextMenu(e, tag, anchorWrap = null) {
    if (!el.tagContextMenu) return;
    e.preventDefault();
    e.stopPropagation();

    hideTagContextMenu();
    const clean = String(tag || '').trim();
    if (!clean) return;

    tagCtxCurrentTag = clean;
    if (anchorWrap) {
      tagCtxAnchorWrap = anchorWrap;
      anchorWrap.classList.add('ctx-open');
    }

    const zh = state.showTagTranslation ? getTagZH(clean) : '';
    if (el.tagCtxHeader) {
      el.tagCtxHeader.innerHTML = zh
        ? `<span class="tag-ctx-name">${escapeHTML(clean)}</span><span class="tag-ctx-zh">${escapeHTML(zh)}</span>`
        : `<span class="tag-ctx-name">${escapeHTML(clean)}</span>`;
    }
    if (el.tagCtxBlockBtn) {
      const isBlocked = state.blockedTags.includes(clean.toLowerCase());
      const lbl = el.tagCtxBlockBtn.querySelector('span');
      if (lbl) lbl.textContent = isBlocked ? '取消屏蔽此标签' : '屏蔽此标签';
    }

    const menu = el.tagContextMenu;
    menu.classList.remove('hidden');
    menu.style.left = '0px';
    menu.style.top = '0px';
    const rect = menu.getBoundingClientRect();
    const pad = 10;
    const minTop = parseInt(getComputedStyle(document.documentElement).getPropertyValue('--titlebar-h') || '0', 10) + 6;
    const left = Math.max(pad, Math.min(e.clientX, window.innerWidth - rect.width - pad));
    const top = Math.max(minTop, Math.min(e.clientY, window.innerHeight - rect.height - pad));
    menu.style.left = `${Math.round(left)}px`;
    menu.style.top = `${Math.round(top)}px`;
  }

  if (el.tagContextMenu) {
    el.tagContextMenu.addEventListener('contextmenu', (e) => e.preventDefault());
    el.tagCtxSearchBtn.addEventListener('click', () => {
      const tag = tagCtxCurrentTag;
      hideTagContextMenu();
      searchTagDirectly(tag);
    });
    el.tagCtxAppendBtn.addEventListener('click', () => {
      const tag = tagCtxCurrentTag;
      hideTagContextMenu();
      appendTagToSearch(tag);
    });
    el.tagCtxCopyBtn.addEventListener('click', () => {
      const tag = tagCtxCurrentTag;
      hideTagContextMenu();
      copyTagToClipboard(tag);
    });
    el.tagCtxBlockBtn.addEventListener('click', () => {
      const tag = tagCtxCurrentTag;
      hideTagContextMenu();
      toggleBlockTagFromMenu(tag);
    });

    document.addEventListener('pointerdown', (e) => {
      if (el.tagContextMenu.classList.contains('hidden')) return;
      if (el.tagContextMenu.contains(e.target)) return;
      hideTagContextMenu();
    }, true);
    window.addEventListener('resize', hideTagContextMenu, { passive: true });
    window.addEventListener('blur', hideTagContextMenu);
    if (el.lbTagsShelf) el.lbTagsShelf.addEventListener('scroll', hideTagContextMenu, { passive: true });
    if (el.drawerBody) el.drawerBody.addEventListener('scroll', hideTagContextMenu, { passive: true });
  }

  // Downloads
  function buildDownloadItems(postsList) {
    return postsList.map((p) => ({
      postId: p.id,
      url: p.originalUrl,
      sampleUrl: p.sampleUrl,
      fileExt: p.fileExt,
      artists: p.artists || [],
      characters: p.characters || [],
      generalTags: p.generalTags || [],
      fileSize: p.fileSize || 0,
    }));
  }

  let dlPromptPreviewTimer = null;
  function updateDownloadPromptPreview() {
    clearTimeout(dlPromptPreviewTimer);
    dlPromptPreviewTimer = setTimeout(async () => {
      const saveDir = (el.dlPromptDirInput.value || state.config?.saveDir || '').trim();
      const subfolderByTag = el.dlPromptSubfolder.checked;
      const searchQuery = el.tagInput.value.trim();
      try {
        const res = await apiJSON('/api/resolve-dir', {
          method: 'POST',
          body: JSON.stringify({ saveDir, subfolderByTag, searchQuery }),
        });
        el.dlPromptResolvedPreview.textContent = `实际输出：${res.targetDir}`;
        el.dlPromptResolvedPreview.title = res.targetDir;
      } catch {
        el.dlPromptResolvedPreview.textContent = `实际输出：${saveDir || '-'}`;
      }
    }, 80);
  }

  function openDownloadDirModal(postsList) {
    state.pendingDownloadPosts = postsList;
    let totalBytes = 0;
    for (const p of postsList) totalBytes += p.fileSize || 0;
    const sizeNote = totalBytes > 0 ? ` · 约 ${formatBytes(totalBytes)}` : '';
    el.dlPromptSummary.textContent = `准备下载 ${postsList.length} 张图片${sizeNote}`;
    el.dlPromptDirInput.value = state.config?.saveDir || '';
    el.dlPromptDirInput.disabled = false;
    el.dlPromptPickBtn.disabled = false;
    el.dlPromptSubfolder.checked = !!state.config?.subfolderByTag;
    el.dlPromptSkipNext.checked = false;
    el.downloadDirModal.classList.remove('hidden');
    updateDownloadPromptPreview();
  }

  function closeDownloadDirModal() {
    state.pendingDownloadPosts = null;
    el.downloadDirModal.classList.add('hidden');
  }

  async function executeDownload(postsList, saveDir, subfolderByTag) {
    const searchQuery = el.tagInput.value.trim();
    const targetSaveDir = (saveDir || state.config?.saveDir || '').trim();
    try {
      const snap = await apiJSON('/api/download/start', {
        method: 'POST',
        body: JSON.stringify({
          items: buildDownloadItems(postsList),
          saveDir: targetSaveDir,
          subfolderByTag: !!subfolderByTag,
          searchQuery,
          skipExisting: state.config?.skipExisting ?? true,
          namingMode: state.config?.namingMode || 'id_artist',
          quality: state.config?.downloadQuality || 'original',
        }),
      });
      applyDownloadStatus(snap);
      startDownloadPolling();
      showToast(`已开始下载 ${snap.total} 个文件`, 'ok');
    } catch (err) {
      showToast(err.message, 'err');
    }
  }

  function startDownload(postsList) {
    if (!postsList || postsList.length === 0) {
      showToast('请先勾选至少一张图片', 'err');
      return;
    }
    if (state.config && state.config.skipDownloadDirPrompt) {
      executeDownload(postsList, state.config.saveDir, !!state.config.subfolderByTag);
      return;
    }
    openDownloadDirModal(postsList);
  }

  function startDownloadPolling() {
    stopDownloadPolling();
    state.dlPollTimer = setInterval(async () => {
      try {
        const snap = await apiJSON('/api/download/status');
        applyDownloadStatus(snap);
        if (!snap.active) {
          stopDownloadPolling();
          if (snap.failed === 0 && snap.cancelled === 0) {
            showToast(`下载完成！成功 ${snap.done}，跳过已存在 ${snap.skipped}`, 'ok');
          } else {
            showToast(`下载结束：成功 ${snap.done}，跳过 ${snap.skipped}，失败 ${snap.failed}`, 'err');
          }
        }
      } catch { stopDownloadPolling(); }
    }, 350);
  }

  function stopDownloadPolling() {
    if (state.dlPollTimer) { clearInterval(state.dlPollTimer); state.dlPollTimer = null; }
  }

  function applyDownloadStatus(snap) {
    state.dlStatus = snap;
    if (!snap || snap.total === 0) {
      el.fabMiniBar.style.width = '0%';
      el.queueTabBadge.classList.add('hidden');
      updateSelectionUI();
      return;
    }

    const finished = snap.done + snap.skipped + snap.failed + snap.cancelled;
    const pct = snap.total > 0 ? Math.min(100, Math.round((finished / snap.total) * 100)) : 0;
    el.progressFill.style.width = `${pct}%`;
    el.fabMiniBar.style.width = snap.active ? `${pct}%` : '0%';

    el.queueTabBadge.textContent = `${finished}/${snap.total}`;
    el.queueTabBadge.classList.remove('hidden');

    if (snap.active) {
      el.progressStateBadge.textContent = `下载中 (${snap.activeWorkers} 线程)`;
      el.progressStateBadge.className = 'progress-badge';
    } else if (snap.failed > 0 || snap.cancelled > 0) {
      el.progressStateBadge.textContent = '部分未完成';
      el.progressStateBadge.className = 'progress-badge warn';
    } else {
      el.progressStateBadge.textContent = '全部完成';
      el.progressStateBadge.className = 'progress-badge done';
    }

    el.progressSummaryText.textContent =
      `进度 ${finished}/${snap.total}（成功 ${snap.done} · 跳过 ${snap.skipped} · 失败 ${snap.failed}）`;

    if (snap.active && snap.speedBps > 0) {
      el.progressSpeedText.textContent = `${formatBytes(snap.speedBps)}/s · 已接收 ${formatBytes(snap.bytesDone)}`;
    } else if (snap.bytesDone > 0) {
      el.progressSpeedText.textContent = `本次共接收 ${formatBytes(snap.bytesDone)}`;
    } else {
      el.progressSpeedText.textContent = '';
    }

    el.cancelDownloadBtn.classList.toggle('hidden', !snap.active);
    el.retryFailedBtn.classList.toggle('hidden', snap.active || (snap.failed + snap.cancelled) === 0);

    if (state.fabTrayOpen && state.fabTrayTab === 'queue') renderTasksDrawer(snap);
    updateSelectionUI();
  }

  function renderTasksDrawer(snap) {
    if (!snap || !snap.tasks || snap.tasks.length === 0) {
      el.tasksDrawerList.innerHTML = '<span style="color:var(--text-muted);font-size:12px;">暂无下载队列记录</span>';
      return;
    }
    const statusText = {
      queued: '排队中', downloading: '下载中', done: '已完成',
      skipped: '已存在跳过', failed: '失败', cancelled: '已取消',
    };
    el.tasksDrawerList.innerHTML = snap.tasks.map((t) => {
      let detail = statusText[t.status] || t.status;
      if (t.status === 'downloading' && t.totalBytes > 0) {
        detail += ` (${Math.min(100, Math.round((t.bytesWritten / t.totalBytes) * 100))}%)`;
      } else if (t.status === 'failed' && t.error) {
        detail += `: ${t.error}`;
      }
      return `
        <div class="task-row">
          <span class="task-name" title="${escapeHTML(t.destPath)}">${escapeHTML(t.fileName)}</span>
          <span class="task-status st-${escapeHTML(t.status)}">${escapeHTML(detail)}</span>
        </div>
      `;
    }).join('');
  }

  // Disable accidental WebView2 page zooming via Ctrl+Wheel or Ctrl+Plus/Minus
  window.addEventListener('wheel', (e) => {
    if (e.ctrlKey) e.preventDefault();
  }, { passive: false });

  // Event Bindings
  // Left Floating iOS Liquid Glass Dock (Click fallback alongside Press-and-Drag Lens)
  el.railHomeBtn.addEventListener('click', () => {
    if (performance.now() < suppressNextNavClickUntil) return;
    goHome();
  });
  if (el.railResultsBtn) {
    el.railResultsBtn.addEventListener('click', () => {
      if (performance.now() < suppressNextNavClickUntil) return;
      showSearchResults();
    });
  }
  el.railSettingsBtn.addEventListener('click', () => handleRailTabClick('settings'));
  el.proxyStatusBtn.addEventListener('click', () => openSidebarTab('settings'));
  el.errorSettingsBtn.addEventListener('click', () => openSidebarTab('settings'));

  // Top Downward Filter Popover Bindings
  if (el.filterToggleBtn) el.filterToggleBtn.addEventListener('click', toggleFilterPopover);
  if (el.closeFilterBtn) el.closeFilterBtn.addEventListener('click', closeFilterPopover);
  if (el.filterBackdrop) el.filterBackdrop.addEventListener('click', closeFilterPopover);
  window.addEventListener('resize', () => {
    if (state.filterOpen) positionFilterPopover();
    positionNavGlassLens(true);
  }, { passive: true });

  // PC Custom Illustrations Modal & Transform Toolbar Bindings (Filter Fixed-Size + Settings Adaptive)
  const triggerIllusUpload = (pending) => {
    state.pendingIllusUpload = pending;
    el.illusFileInput.multiple = pending.scope !== 'rating' && !pending.id;
    el.illusFileInput.value = '';
    el.illusFileInput.click();
  };

  const toggleIllusEditing = (forceVal, opts = {}) => {
    const nextVal = typeof forceVal === 'boolean' ? forceVal : !state.illusEditing;
    if (nextVal) {
      const surface = opts.surface || (opts.key && opts.key.startsWith('settings:') ? 'settings' : (getActiveIllusSurface() || 'filter'));
      const targetKey = opts.key || '';

      if (surface === 'settings') {
        if (state.settingsIllustrations.length === 0) {
          showToast('请先在设置页插图管理中添加至少一张图片');
          return;
        }
        closeAllIllusModals();
        state.filterOpen = false;
        state.drawerOpen = true;
        prepareTabData('settings');
        state.illusEditTarget = (targetKey && resolveIllusByKey(targetKey))
          ? targetKey
          : `settings:${state.settingsIllustrations[0].id}`;
      } else {
        const boundRatings = ['g', 's', 'q', 'e'].filter((r) => state.ratingIllustrations[r]?.file);
        const hasFilterAlways = state.filterIllustrations.length > 0;
        if (!hasFilterAlways && boundRatings.length === 0) {
          showToast('请先在筛选页插图管理中上传至少一张图片');
          return;
        }
        if (targetKey.startsWith('rating:')) {
          const r = targetKey.slice(7);
          if (state.ratingIllustrations[r]?.file && !state.ratings.has(r)) {
            state.ratings.add(r);
            syncFilterUI();
            persistQuickFilters();
          }
          state.illusEditTarget = targetKey;
        } else if (targetKey && resolveIllusByKey(targetKey)) {
          state.illusEditTarget = targetKey;
        } else {
          const visibleNow = getVisibleStageEntries('filter');
          if (visibleNow.length > 0) {
            state.illusEditTarget = visibleNow[0].key;
          } else if (boundRatings.length > 0) {
            state.ratings.add(boundRatings[0]);
            syncFilterUI();
            persistQuickFilters();
            state.illusEditTarget = `rating:${boundRatings[0]}`;
          }
        }
        closeAllIllusModals();
        state.drawerOpen = false;
        state.filterOpen = true;
      }
      state.illusBarMinimized = false;
    }
    state.illusEditing = nextVal;
    syncFilterPopoverUI();
    syncDrawerUI();
    renderIllustrationSlots();
    if (state.illusEditing) syncIllusEditToolbar();
    else scheduleSaveIllustrations();
  };

  // Filter Page Illustration Modal Bindings (completely separate from Settings)
  el.openIllusModalBtn.addEventListener('click', openFilterIllusModal);
  el.closeFilterIllusModalBtn.addEventListener('click', closeFilterIllusModal);
  el.filterIllusCloseFootBtn.addEventListener('click', closeFilterIllusModal);
  el.filterIllusModal.addEventListener('click', (e) => {
    if (e.target === el.filterIllusModal) closeFilterIllusModal();
  });
  el.filterIllusEditAllBtn.addEventListener('click', () => {
    toggleIllusEditing(true, { surface: 'filter' });
  });
  if (el.addFilterIllusBtn) {
    el.addFilterIllusBtn.addEventListener('click', () => triggerIllusUpload({ scope: 'filter' }));
  }

  // Settings Page Illustration Modal Bindings (completely separate from Filter)
  if (el.openSettingsIllusModalBtn) {
    el.openSettingsIllusModalBtn.addEventListener('click', openSettingsIllusModal);
  }
  el.closeSettingsIllusModalBtn.addEventListener('click', closeSettingsIllusModal);
  el.settingsIllusCloseFootBtn.addEventListener('click', closeSettingsIllusModal);
  el.settingsIllusModal.addEventListener('click', (e) => {
    if (e.target === el.settingsIllusModal) closeSettingsIllusModal();
  });
  el.settingsIllusEditAllBtn.addEventListener('click', () => {
    toggleIllusEditing(true, { surface: 'settings' });
  });
  if (el.addSettingsIllusBtn) {
    el.addSettingsIllusBtn.addEventListener('click', () => triggerIllusUpload({ scope: 'settings' }));
  }

  const bindAlwaysSlotsEvents = (container) => {
    if (!container) return;
    container.addEventListener('click', (e) => {
      const editBtn = e.target.closest('.illus-always-edit-btn');
      if (editBtn) {
        const scope = editBtn.dataset.scope;
        toggleIllusEditing(true, { surface: scope, key: `${scope}:${editBtn.dataset.id}` });
        return;
      }
      const repBtn = e.target.closest('.illus-always-replace-btn');
      if (repBtn) {
        triggerIllusUpload({ scope: repBtn.dataset.scope, id: repBtn.dataset.id });
        return;
      }
      const delBtn = e.target.closest('.illus-always-del-btn');
      if (delBtn) {
        deleteIllustrationEntry(delBtn.dataset.scope, delBtn.dataset.id);
      }
    });
  };
  bindAlwaysSlotsEvents(el.filterAlwaysSlots);
  bindAlwaysSlotsEvents(el.settingsAlwaysSlots);

  el.illusSlots.addEventListener('click', (e) => {
    const editBtn = e.target.closest('.illus-edit-one-btn');
    if (editBtn) {
      toggleIllusEditing(true, { surface: 'filter', key: `rating:${editBtn.dataset.rating}` });
      return;
    }
    const upBtn = e.target.closest('.illus-upload-btn');
    if (upBtn) {
      triggerIllusUpload({ scope: 'rating', rating: upBtn.dataset.rating });
      return;
    }
    const delBtn = e.target.closest('.illus-del-btn');
    if (delBtn) {
      deleteIllustrationEntry('rating', delBtn.dataset.rating);
    }
  });
  el.illusFileInput.addEventListener('change', () => {
    const files = el.illusFileInput.files;
    if (files && files.length > 0 && state.pendingIllusUpload) {
      uploadIllustrationFiles(state.pendingIllusUpload, files);
    }
  });
  if (el.illusMinToggleBtn) {
    el.illusMinToggleBtn.addEventListener('click', () => {
      state.illusBarMinimized = !state.illusBarMinimized;
      syncRatingIllustrationsStage();
    });
  }
  el.illusEditDoneBtn.addEventListener('click', () => {
    toggleIllusEditing(false);
    showToast('已保存插图位置、缩放、旋转、翻转与定位点', 'ok');
  });

  // Floating Transform Toolbar Controls (Scale, Rotate, Flip H/V, 9-Point Pivot, Reset)
  const getActiveEditIllus = () => {
    const entry = resolveIllusByKey(state.illusEditTarget);
    if (!entry || !entry.item) return null;
    const node = findIllusNodeByKey(entry.key);
    return { ...entry, node };
  };

  const toggleActiveIllusFlip = (axis) => {
    const cur = getActiveEditIllus();
    if (!cur) return;
    ensureIllustrationDefaults(cur.item);
    if (cur.surface === 'settings') ensureIllustrationRefForPersist(cur.item);
    if (axis === 'x') cur.item.flipX = !cur.item.flipX;
    else cur.item.flipY = !cur.item.flipY;
    applyIllustrationTransformToNode(cur.node, cur.item, cur.surface);
    syncIllusEditToolbar();
    renderIllustrationSlots();
    scheduleSaveIllustrations();
  };

  if (el.illusFlipHBtn) {
    el.illusFlipHBtn.addEventListener('click', () => toggleActiveIllusFlip('x'));
  }
  if (el.illusFlipVBtn) {
    el.illusFlipVBtn.addEventListener('click', () => toggleActiveIllusFlip('y'));
  }

  el.illusScaleSlider.addEventListener('input', () => {
    const cur = getActiveEditIllus();
    if (!cur) return;
    if (cur.surface === 'settings') ensureIllustrationRefForPersist(cur.item);
    cur.item.scale = Number((Number(el.illusScaleSlider.value) / 100).toFixed(3));
    applyIllustrationTransformToNode(cur.node, cur.item, cur.surface);
    syncIllusEditToolbar();
    renderIllustrationSlots();
    scheduleSaveIllustrations();
  });

  el.illusRotSlider.addEventListener('input', () => {
    const cur = getActiveEditIllus();
    if (!cur) return;
    if (cur.surface === 'settings') ensureIllustrationRefForPersist(cur.item);
    cur.item.rotation = normalizeDegrees(Number(el.illusRotSlider.value));
    applyIllustrationTransformToNode(cur.node, cur.item, cur.surface);
    syncIllusEditToolbar();
    renderIllustrationSlots();
    scheduleSaveIllustrations();
  });

  el.illusRotZeroBtn.addEventListener('click', () => {
    const cur = getActiveEditIllus();
    if (!cur) return;
    if (cur.surface === 'settings') ensureIllustrationRefForPersist(cur.item);
    cur.item.rotation = 0;
    applyIllustrationTransformToNode(cur.node, cur.item, cur.surface);
    syncIllusEditToolbar();
    renderIllustrationSlots();
    scheduleSaveIllustrations();
  });

  el.illusPivotGrid.addEventListener('click', (e) => {
    const dot = e.target.closest('.pivot-dot');
    if (!dot) return;
    const cur = getActiveEditIllus();
    if (!cur) return;
    setIllustrationPivotPreserveVisual(cur.key, Number(dot.dataset.px), Number(dot.dataset.py), cur.node);
  });

  el.illusResetBtn.addEventListener('click', () => {
    const cur = getActiveEditIllus();
    if (!cur) return;
    const { w, h } = getIllusStageSize();
    cur.item.scale = 1;
    cur.item.rotation = 0;
    cur.item.flipX = false;
    cur.item.flipY = false;
    cur.item.pivotX = 50;
    cur.item.pivotY = 50;
    cur.item.pivotCustom = true;
    cur.item.anchor = 'drawer_br';
    cur.item.offsetX = -140;
    cur.item.offsetY = cur.surface === 'settings' ? -260 : -150;
    cur.item.refWidth = Math.round(w);
    cur.item.refHeight = Math.round(h);
    applyIllustrationTransformToNode(cur.node, cur.item, cur.surface);
    syncIllusEditToolbar();
    renderIllustrationSlots();
    scheduleSaveIllustrations();
    showToast(`已重置 ${cur.label} 插图变换`, 'ok');
  });

  if (el.ratingIllusStage && typeof ResizeObserver !== 'undefined') {
    const illusStageRO = new ResizeObserver(() => scheduleIllustrationAdaptiveRefresh());
    illusStageRO.observe(el.ratingIllusStage);
  }
  window.addEventListener('resize', scheduleIllustrationAdaptiveRefresh, { passive: true });

  // Download Location Prompt Modal Bindings
  el.dlPromptCloseBtn.addEventListener('click', closeDownloadDirModal);
  el.dlPromptCancelBtn.addEventListener('click', closeDownloadDirModal);
  el.downloadDirModal.addEventListener('click', (e) => {
    if (e.target === el.downloadDirModal) closeDownloadDirModal();
  });
  el.dlPromptDirInput.addEventListener('input', updateDownloadPromptPreview);
  el.dlPromptSubfolder.addEventListener('change', updateDownloadPromptPreview);
  el.dlPromptResetDirBtn.addEventListener('click', () => {
    el.dlPromptDirInput.value = state.config?.saveDir || '';
    updateDownloadPromptPreview();
  });
  el.dlPromptPickBtn.addEventListener('click', async () => {
    const picked = await pickFolderInto(el.dlPromptDirInput, false);
    if (picked) updateDownloadPromptPreview();
  });
  el.dlPromptSkipNext.addEventListener('change', () => {
    const skip = el.dlPromptSkipNext.checked;
    if (skip) {
      el.dlPromptDirInput.value = state.config?.saveDir || '';
    }
    el.dlPromptDirInput.disabled = skip;
    el.dlPromptPickBtn.disabled = skip;
    updateDownloadPromptPreview();
  });
  el.dlPromptConfirmBtn.addEventListener('click', async () => {
    const postsList = state.pendingDownloadPosts;
    if (!postsList || postsList.length === 0) {
      closeDownloadDirModal();
      return;
    }
    const skipNext = el.dlPromptSkipNext.checked;
    const subfolder = el.dlPromptSubfolder.checked;
    const chosenDir = skipNext
      ? (state.config?.saveDir || '')
      : (el.dlPromptDirInput.value.trim() || state.config?.saveDir || '');

    if (skipNext && state.config) {
      state.config.skipDownloadDirPrompt = true;
      if (el.cfgSkipDownloadPrompt) el.cfgSkipDownloadPrompt.checked = true;
      apiJSON('/api/settings', { method: 'POST', body: JSON.stringify(state.config) }).catch(() => {});
    }
    closeDownloadDirModal();
    await executeDownload(postsList, chosenDir, subfolder);
  });

  // Bottom-Right Floating Select-All Pill
  el.fabSelectAllBtn.addEventListener('click', () => {
    if (state.posts.length === 0) {
      showToast('当前页暂无图片可勾选');
      return;
    }
    const allSelected = state.posts.every((p) => state.selected.has(postSelectionKey(p)));
    if (allSelected) {
      for (const p of state.posts) state.selected.delete(postSelectionKey(p));
      showToast('已取消勾选本页图片');
    } else {
      for (const p of state.posts) state.selected.set(postSelectionKey(p), p);
      showToast(`已勾选本页 ${state.posts.length} 张图片`, 'ok');
    }
    syncAllCardSelectionClasses();
    updateSelectionUI();
  });

  // Single Coalesced Scroll Listener for Gallery (zero layout thrash while scrolling)
  if (el.workspaceScroll) {
    el.workspaceScroll.addEventListener('scroll', markGalleryScrolling, { passive: true });
  }
  el.scrollTopBtn.addEventListener('click', () => {
    if (el.workspaceScroll) el.workspaceScroll.scrollTo({ top: 0, behavior: 'smooth' });
  });

  // Subtle Tactile Ripple on Primary Pill Buttons
  document.addEventListener('pointerdown', (e) => {
    const btn = e.target.closest('.btn-primary, .capsule-search-btn, .fab-download-btn');
    if (btn && !btn.disabled) spawnButtonRipple(btn, e);
  });

  // =========================================================================
  // Custom Desktop Cursor (on-demand rAF: zero idle work while scrolling!)
  // =========================================================================
  function initCustomCursor() {
    const ring = el.cursorRing;
    const dot = el.cursorDot;
    if (!ring || !dot || !window.matchMedia('(pointer: fine)').matches) return;

    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    const rootEl = document.documentElement;

    let targetX = -100;
    let targetY = -100;
    let curX = -100;
    let curY = -100;
    let visible = false;
    let ringRafId = 0;
    let lastHoverTarget = null;

    const tickRing = () => {
      ringRafId = 0;
      if (!visible) return;
      if (reducedMotion) {
        curX = targetX;
        curY = targetY;
        ring.style.transform = `translate3d(${curX}px, ${curY}px, 0)`;
        return;
      }
      const dx = targetX - curX;
      const dy = targetY - curY;
      if (Math.abs(dx) < 0.2 && Math.abs(dy) < 0.2) {
        curX = targetX;
        curY = targetY;
        ring.style.transform = `translate3d(${curX}px, ${curY}px, 0)`;
        return;
      }
      curX += dx * 0.26;
      curY += dy * 0.26;
      ring.style.transform = `translate3d(${curX}px, ${curY}px, 0)`;
      ringRafId = requestAnimationFrame(tickRing);
    };

    const scheduleRing = () => {
      if (!ringRafId && visible) {
        ringRafId = requestAnimationFrame(tickRing);
      }
    };

    const showCursor = (x, y) => {
      targetX = x;
      targetY = y;
      dot.style.transform = `translate3d(${x}px, ${y}px, 0)`;
      if (!visible) {
        curX = x;
        curY = y;
        ring.style.transform = `translate3d(${x}px, ${y}px, 0)`;
        visible = true;
        ring.classList.add('visible');
        dot.classList.add('visible');
        rootEl.classList.add('custom-cursor-active');
      } else {
        scheduleRing();
      }
    };

    const hideCursor = () => {
      if (ringRafId) {
        cancelAnimationFrame(ringRafId);
        ringRafId = 0;
      }
      lastHoverTarget = null;
      if (!visible) return;
      visible = false;
      ring.classList.remove('visible', 'pressing', 'interactive', 'text-ibeam');
      dot.classList.remove('visible', 'pressing', 'interactive', 'text-ibeam');
      rootEl.classList.remove('custom-cursor-active');
    };

    document.addEventListener('pointermove', (e) => {
      if (e.pointerType && e.pointerType !== 'mouse' && e.pointerType !== 'pen') {
        hideCursor();
        return;
      }
      const moved = e.clientX !== targetX || e.clientY !== targetY;
      if (moved || !visible) {
        showCursor(e.clientX, e.clientY);
      }
      if (isGalleryScrolling && !moved) return;

      const target = e.target;
      if (target === lastHoverTarget) return;
      lastHoverTarget = target;

      const resizeEl = target && target.closest ? target.closest('.win-resize-edge') : null;
      const resizeKind = resizeEl ? resizeEl.dataset.resize : '';
      const isCloseBtn = !!(target && target.closest && target.closest('.win-cap-close'));
      const isText = !resizeKind && !!(target && target.closest && target.closest('input[type="text"], input[type="password"], input[type="number"], input[type="search"], input:not([type]), textarea, [contenteditable="true"]'));
      const isInteractive = !resizeKind && !isText && !!(target && target.closest && target.closest('button, a, select, label, input[type="checkbox"], input[type="range"], .masonry-item, .floating-nav-dock, .starter-tag, .qs-chip, .ac-item, .bookmark-row-main, .tag-ctx-item, .blocked-tag-label, .rating-illus-stage.editing .rating-illus-item, .illus-rot-handle, .illus-scale-handle, .illus-pivot-handle, .pivot-dot, .lb-media.zoomable, .lb-media.zoomed'));
      ring.classList.toggle('text-ibeam', isText);
      dot.classList.toggle('text-ibeam', isText);
      ring.classList.toggle('interactive', isInteractive);
      dot.classList.toggle('interactive', isInteractive);
      ring.classList.toggle('cap-danger', isCloseBtn);
      ring.classList.toggle('resize-mode', !!resizeKind);
      dot.classList.toggle('resize-mode', !!resizeKind);
    }, { passive: true });

    document.addEventListener('pointerdown', (e) => {
      if (e.pointerType && e.pointerType !== 'mouse' && e.pointerType !== 'pen') return;
      showCursor(e.clientX, e.clientY);
      ring.classList.add('pressing');
      dot.classList.add('pressing');
    }, { passive: true });

    document.addEventListener('pointerup', () => {
      ring.classList.remove('pressing');
      dot.classList.remove('pressing');
    }, { passive: true });

    document.addEventListener('pointerleave', hideCursor);
    rootEl.addEventListener('mouseleave', hideCursor);
    window.addEventListener('blur', hideCursor);
  }

  // =========================================================================
  // Interactive Water Ripple Canvas + Stage Parallax
  // =========================================================================
  function initInteractiveWaterStage() {
    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (reducedMotion) return;

    // Water Ripple Canvas on Welcome Stage + Subtle Parallax
    const canvas = el.heroRippleCanvas;
    const host = el.welcomeState;
    if (!canvas || !host) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const ripples = [];
    let dpr = Math.min(window.devicePixelRatio || 1, 2);
    let width = 0;
    let height = 0;
    let lastX = -999;
    let lastY = -999;
    let lastMoveAt = performance.now();
    let rafId = 0;

    function resizeCanvas() {
      const rect = host.getBoundingClientRect();
      width = Math.max(1, Math.floor(rect.width));
      height = Math.max(1, Math.floor(rect.height));
      dpr = Math.min(window.devicePixelRatio || 1, 2);
      canvas.width = Math.floor(width * dpr);
      canvas.height = Math.floor(height * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }

    function addRipple(x, y, opts = {}) {
      const now = performance.now();
      ripples.push({
        x,
        y,
        born: now,
        duration: opts.duration || 1150,
        startR: opts.startR || 8,
        maxR: opts.maxR || 118,
        lineWidth: opts.lineWidth || 1.6,
        alpha: opts.alpha || 0.36,
        secondary: opts.secondary !== false,
      });
      if (ripples.length > 42) ripples.splice(0, ripples.length - 42);
      ensureLoop();
    }

    function drawFrame(now) {
      if (host.classList.contains('hidden')) {
        rafId = 0;
        return;
      }

      // Gentle ambient raindrop ripple when idle
      if (now - lastMoveAt > 3200 && ripples.length < 3 && width > 100 && height > 100) {
        lastMoveAt = now - 900;
        addRipple(
          width * (0.2 + Math.random() * 0.6),
          height * (0.22 + Math.random() * 0.56),
          { maxR: 135, duration: 1850, alpha: 0.22, lineWidth: 1.2 }
        );
      }

      ctx.clearRect(0, 0, width, height);
      const isLight = state.themeMode === 'light';
      const primaryRGB = isLight ? '231, 152, 33' : '243, 177, 74';
      const subtleRGB = isLight ? '17, 17, 17' : '255, 255, 255';

      for (let i = ripples.length - 1; i >= 0; i--) {
        const rp = ripples[i];
        const t = (now - rp.born) / rp.duration;
        if (t >= 1) {
          ripples.splice(i, 1);
          continue;
        }
        const ease = 1 - Math.pow(1 - t, 3);
        const r = rp.startR + (rp.maxR - rp.startR) * ease;
        const fade = Math.pow(1 - t, 1.55);

        // Soft refractive water wash inside the wave crest
        const grad = ctx.createRadialGradient(rp.x, rp.y, Math.max(0, r - 18), rp.x, rp.y, r + 4);
        grad.addColorStop(0, `rgba(${primaryRGB}, 0)`);
        grad.addColorStop(0.75, `rgba(${primaryRGB}, ${(rp.alpha * 0.24 * fade).toFixed(4)})`);
        grad.addColorStop(1, `rgba(${primaryRGB}, 0)`);
        ctx.fillStyle = grad;
        ctx.beginPath();
        ctx.arc(rp.x, rp.y, r + 4, 0, Math.PI * 2);
        ctx.fill();

        // Crisp primary wave ring
        ctx.strokeStyle = `rgba(${primaryRGB}, ${(rp.alpha * fade).toFixed(4)})`;
        ctx.lineWidth = Math.max(0.5, rp.lineWidth * (1 - t * 0.55));
        ctx.beginPath();
        ctx.arc(rp.x, rp.y, r, 0, Math.PI * 2);
        ctx.stroke();

        // Secondary trailing wave crest
        if (rp.secondary && r > 20) {
          ctx.strokeStyle = `rgba(${subtleRGB}, ${(rp.alpha * 0.34 * fade).toFixed(4)})`;
          ctx.lineWidth = Math.max(0.4, rp.lineWidth * 0.65 * (1 - t * 0.5));
          ctx.beginPath();
          ctx.arc(rp.x, rp.y, r * 0.68, 0, Math.PI * 2);
          ctx.stroke();
        }
      }

      if (ripples.length > 0 || !host.classList.contains('hidden')) {
        rafId = requestAnimationFrame(drawFrame);
      } else {
        rafId = 0;
      }
    }

    function ensureLoop() {
      if (!rafId && !host.classList.contains('hidden')) {
        rafId = requestAnimationFrame(drawFrame);
      }
    }

    host.addEventListener('pointermove', (e) => {
      if (host.classList.contains('hidden')) return;
      const rect = host.getBoundingClientRect();
      const x = e.clientX - rect.left;
      const y = e.clientY - rect.top;
      lastMoveAt = performance.now();

      // Parallax shift for layered kinetic stage
      if (el.kineticStage) {
        const nx = (x / Math.max(1, rect.width) - 0.5) * 28;
        const ny = (y / Math.max(1, rect.height) - 0.5) * 22;
        el.kineticStage.style.setProperty('--px', `${nx.toFixed(1)}px`);
        el.kineticStage.style.setProperty('--py', `${ny.toFixed(1)}px`);
      }

      const dist = Math.hypot(x - lastX, y - lastY);
      if (dist >= 22) {
        lastX = x;
        lastY = y;
        const speedBoost = Math.min(50, dist * 0.65);
        addRipple(x, y, {
          maxR: 88 + speedBoost,
          duration: 1050,
          alpha: 0.32,
          lineWidth: 1.45,
        });
      }
    }, { passive: true });

    host.addEventListener('pointerdown', (e) => {
      if (host.classList.contains('hidden')) return;
      const rect = host.getBoundingClientRect();
      const x = e.clientX - rect.left;
      const y = e.clientY - rect.top;
      lastMoveAt = performance.now();
      addRipple(x, y, { maxR: 180, duration: 1350, alpha: 0.48, lineWidth: 2.0 });
      setTimeout(() => addRipple(x, y, { maxR: 125, duration: 1150, alpha: 0.30, lineWidth: 1.2, secondary: false }), 120);
    }, { passive: true });

    host.addEventListener('pointerleave', () => {
      if (el.kineticStage) {
        el.kineticStage.style.setProperty('--px', '0px');
        el.kineticStage.style.setProperty('--py', '0px');
      }
    });

    const ro = new ResizeObserver(() => resizeCanvas());
    ro.observe(host);
    resizeCanvas();
    ensureLoop();
    wakeHomeRipples = () => {
      resizeCanvas();
      lastMoveAt = performance.now();
      ensureLoop();
    };
  }

  if (el.cfgThemeGroup) {
    el.cfgThemeGroup.addEventListener('click', (e) => {
      const btn = e.target.closest('.seg-btn[data-theme-choice]');
      if (!btn) return;
      toggleThemeWithReveal(e, btn.dataset.themeChoice);
    });
  }

  let backdropOpacitySaveTimer = null;
  function scheduleSaveBackdropOpacity() {
    clearTimeout(backdropOpacitySaveTimer);
    backdropOpacitySaveTimer = setTimeout(() => {
      if (!state.config) return;
      state.config.windowBackdropOpacity = state.windowBackdropOpacity;
      state.config.windowBackdropOpacityCustom = true;
      apiJSON('/api/settings', { method: 'POST', body: JSON.stringify(state.config) }).catch(() => {});
    }, 260);
  }

  if (el.cfgBackdropOpacity) {
    el.cfgBackdropOpacity.addEventListener('input', () => {
      applyBackdropOpacity(el.cfgBackdropOpacity.value);
      scheduleSaveBackdropOpacity();
    });
  }
  if (el.cfgBackdropOpacityResetBtn) {
    el.cfgBackdropOpacityResetBtn.addEventListener('click', () => {
      applyBackdropOpacity(36);
      scheduleSaveBackdropOpacity();
      showToast('已恢复默认毛玻璃透明度 (36%)', 'ok');
    });
  }

  if (el.cfgWindowBackdrop) {
    el.cfgWindowBackdrop.addEventListener('change', () => {
      const mode = el.cfgWindowBackdrop.value || 'mica';
      postNativeWindow('win:backdrop:' + mode);
      syncBackdropOpacityRowVisibility();
      if (state.config) {
        state.config.windowBackdrop = mode;
        apiJSON('/api/settings', { method: 'POST', body: JSON.stringify(state.config) }).catch(() => {});
      }
      const names = { mica: 'Mica 云母', mica_alt: 'Mica Alt 深层云母', acrylic: 'Acrylic 亚克力', none: '纯色背景' };
      showToast(`已切换窗口材质：${names[mode] || mode}`, 'ok');
    });
  }

  initNativeWindowBridge();
  initCustomCursor();
  initInteractiveWaterStage();
  el.closeDrawerBtn.addEventListener('click', closeDrawer);
  el.drawerBackdrop.addEventListener('click', closeDrawer);

  // Multi-Source Switcher Events
  if (el.sourcePickerBtn) {
    el.sourcePickerBtn.addEventListener('click', (e) => {
      e.stopPropagation();
      toggleSourceMenu();
    });
  }
  document.addEventListener('click', (e) => {
    if (state.sourceMenuOpen && el.sourcePickerWrap && !el.sourcePickerWrap.contains(e.target)) {
      toggleSourceMenu(false);
    }
  });

  // Search Input & Filters
  el.tagInput.addEventListener('input', () => {
    el.clearSearchBtn.classList.toggle('hidden', !el.tagInput.value);
    updateStarButtonUI();
    scheduleAutocomplete();
    updateResolvedDirPreview();
    renderActiveQueryTagsBar();
  });

  el.starSearchBtn.addEventListener('click', () => {
    const q = normalizeQueryStr(el.tagInput.value);
    if (!q) {
      state.rightAddOpen = true;
      toggleQuickSearchPanel(true);
      setTimeout(() => el.qsQueryInput.focus(), 60);
      return;
    }
    if (isQuerySaved(q)) removeQuickSearch(q);
    else addQuickSearch(q);
  });

  el.rightDrawerToggleBtn.addEventListener('click', () => toggleQuickSearchPanel());
  el.closeRightDrawerBtn.addEventListener('click', () => toggleQuickSearchPanel(false));
  el.rightDrawerBackdrop.addEventListener('click', () => toggleQuickSearchPanel(false));
  el.toggleRightAddBtn.addEventListener('click', () => {
    state.rightAddOpen = !state.rightAddOpen;
    if (state.rightAddOpen) {
      const cur = normalizeQueryStr(el.tagInput.value);
      if (cur && !el.qsQueryInput.value.trim()) el.qsQueryInput.value = cur;
      setTimeout(() => el.qsQueryInput.focus(), 40);
    }
    updateQuickSearchUI();
  });
  el.qsAddBtn.addEventListener('click', async () => {
    const q = normalizeQueryStr(el.qsQueryInput.value);
    const name = el.qsNameInput.value.trim();
    if (!q) { showToast('请输入要保存的搜索 Tag', 'err'); el.qsQueryInput.focus(); return; }
    await addQuickSearch(q, name);
    el.qsNameInput.value = '';
    el.qsQueryInput.value = '';
  });
  el.qsQueryInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); el.qsAddBtn.click(); }
  });
  el.qsNameInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); el.qsQueryInput.focus(); }
  });

  el.tagInput.addEventListener('keydown', (e) => {
    if (!el.autocompleteList.classList.contains('hidden') && state.acItems.length > 0) {
      if (e.key === 'ArrowDown') { e.preventDefault(); state.acActiveIdx = (state.acActiveIdx + 1) % state.acItems.length; renderAutocomplete(); return; }
      if (e.key === 'ArrowUp') { e.preventDefault(); state.acActiveIdx = (state.acActiveIdx - 1 + state.acItems.length) % state.acItems.length; renderAutocomplete(); return; }
      if ((e.key === 'Tab' || e.key === 'Enter') && state.acActiveIdx >= 0) { e.preventDefault(); applyAutocomplete(state.acItems[state.acActiveIdx].value); return; }
      if (e.key === 'Tab' && state.acActiveIdx === -1) { e.preventDefault(); applyAutocomplete(state.acItems[0].value); return; }
      if (e.key === 'Escape') { hideAutocomplete(); return; }
    }
    if (e.key === 'Enter') { e.preventDefault(); startNewSearch(true); }
  });
  el.tagInput.addEventListener('blur', () => setTimeout(hideAutocomplete, 160));
  el.clearSearchBtn.addEventListener('click', () => {
    el.tagInput.value = '';
    el.clearSearchBtn.classList.add('hidden');
    hideAutocomplete();
    updateStarButtonUI();
    updateResolvedDirPreview();
    renderActiveQueryTagsBar();
    el.tagInput.focus();
  });

  el.searchBtn.addEventListener('click', () => startNewSearch(true));
  el.sortSelect.addEventListener('change', () => { if (state.hasSearched) startNewSearch(false); });
  el.retrySearchBtn.addEventListener('click', () => loadPage(state.currentPage));

  document.querySelectorAll('.starter-tag').forEach((btn) => {
    btn.addEventListener('click', () => {
      el.tagInput.value = btn.dataset.tag;
      el.clearSearchBtn.classList.remove('hidden');
      startNewSearch(true);
    });
  });

  el.ratingChips.addEventListener('click', (e) => {
    const btn = e.target.closest('.chip');
    if (!btn) return;
    const r = btn.dataset.rating;
    const src = getActiveSourceInfo();
    const supported = getSupportedRatingsSet(src);
    if (!supported.has(r)) {
      showToast(`${src.name} 不支持「${RATING_NAMES[r] || r.toUpperCase()}」分级`);
      return;
    }
    const effective = getEffectiveActiveRatings(src);
    const hadOverlap = Array.from(state.ratings).some((x) => supported.has(x));
    if (effective.has(r)) {
      if (effective.size <= 1) {
        showToast('当前图源至少需要保留一个可用分级');
        return;
      }
      if (!hadOverlap) {
        // Materialize fallback supported ratings before unchecking this one
        for (const sr of supported) state.ratings.add(sr);
      }
      state.ratings.delete(r);
    } else {
      state.ratings.add(r);
    }
    syncFilterUI();
    syncRatingIllustrationsStage();
    persistQuickFilters();
    if (state.hasSearched) scheduleFilterSearch();
  });

  el.mediaTypeGroup.addEventListener('click', (e) => {
    const btn = e.target.closest('.seg-btn');
    if (!btn) return;
    state.mediaType = btn.dataset.media;
    syncFilterUI();
    syncRatingIllustrationsStage();
    persistQuickFilters();
    if (state.hasSearched) scheduleFilterSearch();
  });

  el.cfgShowTagTranslation.addEventListener('change', () => {
    state.showTagTranslation = el.cfgShowTagTranslation.checked;
    updateTranslateToggleUI();
    persistQuickFilters();
    if (state.lastSearchMeta) renderStatusBanner(state.lastSearchMeta);
    if (state.activeTab === 'settings') renderBlockedDraftUI();
    renderQuickSearchList();
    renderHomeSavedTags();
    if (state.lbIndex >= 0) renderLightbox();
    showToast(state.showTagTranslation ? '已开启标签中文译名显示' : '已切换为纯英文标签显示');
  });

  el.densityGroup.addEventListener('click', (e) => {
    const btn = e.target.closest('.seg-btn');
    if (!btn) return;
    el.densityGroup.querySelectorAll('.seg-btn').forEach((b) => b.classList.toggle('active', b === btn));
    state.density = btn.dataset.density || 'normal';
    el.galleryGrid.classList.remove('density-compact', 'density-normal', 'density-large');
    el.galleryGrid.classList.add('density-' + state.density);
    relayoutMasonryIfNeeded(true);
  });

  el.invertSelectBtn.addEventListener('click', () => {
    for (const p of state.posts) {
      const k = postSelectionKey(p);
      if (state.selected.has(k)) state.selected.delete(k);
      else state.selected.set(k, p);
    }
    syncAllCardSelectionClasses();
    updateSelectionUI();
  });
  el.clearSelectBtn.addEventListener('click', () => {
    state.selected.clear();
    syncAllCardSelectionClasses();
    updateSelectionUI();
  });
  el.cartClearBtn.addEventListener('click', () => {
    state.selected.clear();
    syncAllCardSelectionClasses();
    updateSelectionUI();
  });

  // Pagination
  el.prevPageBtn.addEventListener('click', () => { if (state.currentPage > 1) loadPage(state.currentPage - 1); });
  el.nextPageBtn.addEventListener('click', () => {
    if (!state.hasMore) {
      showToast(state.knownLastPage !== null ? `已到达最后一页（共 ${state.knownLastPage} 页）` : '已到达最后一页');
      return;
    }
    loadPage(state.currentPage + 1);
  });
  el.jumpPageBtn.addEventListener('click', () => {
    const target = Math.floor(Number(el.jumpPageInput.value));
    if (!target || target < 1) { showToast('请输入有效页码 (>= 1)', 'err'); return; }
    if (state.knownLastPage !== null && target > state.knownLastPage) {
      showToast(`当前筛选结果共 ${state.knownLastPage} 页，已到最后一页，无法跳转到第 ${target} 页`);
      el.jumpPageInput.value = String(state.knownLastPage);
      return;
    }
    loadPage(target);
  });
  el.jumpPageInput.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); el.jumpPageBtn.click(); } });
  el.perPageSelect.addEventListener('change', () => {
    state.perPage = Number(el.perPageSelect.value) || 40;
    persistQuickFilters();
    if (state.hasSearched) startNewSearch(false);
  });

  // Default Save Directory (in Settings) & Folder Picker
  el.cfgSaveDir.addEventListener('input', updateResolvedDirPreview);
  el.cfgSubfolderByTag.addEventListener('change', updateResolvedDirPreview);
  el.fabPickDirBtn.addEventListener('click', () => pickFolderInto(el.cfgSaveDir, true));
  el.cfgPickDirBtn.addEventListener('click', () => pickFolderInto(el.cfgSaveDir, true));

  async function openResolvedFolder() {
    const dir = (el.cfgSaveDir?.value || state.config?.saveDir || '').trim();
    const subfolderByTag = el.cfgSubfolderByTag ? el.cfgSubfolderByTag.checked : !!state.config?.subfolderByTag;
    try {
      await apiJSON('/api/open-folder', {
        method: 'POST',
        body: JSON.stringify({
          dir,
          subfolderByTag,
          searchQuery: el.tagInput.value.trim(),
        }),
      });
    } catch (err) { showToast(err.message, 'err'); }
  }
  el.cfgOpenDirBtn.addEventListener('click', openResolvedFolder);
  el.fabOpenFolderBtn.addEventListener('click', openResolvedFolder);
  el.fabOpenDirFromTrayBtn.addEventListener('click', openResolvedFolder);
  el.openDownloadDirBtn.addEventListener('click', async () => {
    const dir = state.dlStatus?.targetDir || (state.config?.saveDir || '').trim();
    try {
      await apiJSON('/api/open-folder', { method: 'POST', body: JSON.stringify({ dir, exact: true }) });
    } catch (err) { showToast(err.message, 'err'); }
  });

  // Floating Bottom-Right Download Hub Events
  el.toggleCartBtn.addEventListener('click', () => {
    state.fabTrayOpen = !state.fabTrayOpen;
    if (state.fabTrayOpen && state.dlStatus && state.dlStatus.active) {
      state.fabTrayTab = 'queue';
    }
    syncFabTrayUI();
  });
  el.closeFabTrayBtn.addEventListener('click', () => {
    state.fabTrayOpen = false;
    syncFabTrayUI();
  });
  el.fabTray.querySelectorAll('.fab-tray-tab').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.fabTrayTab = btn.dataset.tray;
      syncFabTrayUI();
    });
  });

  el.downloadBtn.addEventListener('click', () => {
    if (state.dlStatus && state.dlStatus.active) {
      state.fabTrayOpen = true;
      state.fabTrayTab = 'queue';
      syncFabTrayUI();
      return;
    }
    startDownload(Array.from(state.selected.values()));
  });

  el.cancelDownloadBtn.addEventListener('click', async () => {
    try {
      const snap = await apiJSON('/api/download/cancel', { method: 'POST' });
      applyDownloadStatus(snap);
      showToast('正在取消剩余下载任务...');
    } catch (err) { showToast(err.message, 'err'); }
  });
  el.retryFailedBtn.addEventListener('click', async () => {
    try {
      const snap = await apiJSON('/api/download/retry', { method: 'POST' });
      applyDownloadStatus(snap);
      startDownloadPolling();
      showToast(`正在重试 ${snap.total} 个未完成任务`, 'ok');
    } catch (err) { showToast(err.message, 'err'); }
  });

  // Blocked Tags Tab Events
  el.addBlockedTagBtn.addEventListener('click', addDraftBlockedTagsFromInput);
  el.blockedTagInput.addEventListener('input', scheduleBlockedAutocomplete);
  el.blockedTagInput.addEventListener('blur', () => setTimeout(hideBlockedAutocomplete, 160));
  el.blockedTagInput.addEventListener('keydown', (e) => {
    if (!el.blockedAcList.classList.contains('hidden') && state.blockedAcItems.length > 0) {
      if (e.key === 'ArrowDown') { e.preventDefault(); state.blockedAcActiveIdx = (state.blockedAcActiveIdx + 1) % state.blockedAcItems.length; renderBlockedAutocomplete(); return; }
      if (e.key === 'ArrowUp') { e.preventDefault(); state.blockedAcActiveIdx = (state.blockedAcActiveIdx - 1 + state.blockedAcItems.length) % state.blockedAcItems.length; renderBlockedAutocomplete(); return; }
      if ((e.key === 'Tab' || e.key === 'Enter') && state.blockedAcActiveIdx >= 0) {
        e.preventDefault();
        const item = state.blockedAcItems[state.blockedAcActiveIdx];
        if (item.zh) state.tagTranslations.set(item.value.toLowerCase(), item.zh);
        state.blockedDraft = dedupTags([...state.blockedDraft, item.value]);
        el.blockedTagInput.value = '';
        hideBlockedAutocomplete();
        renderBlockedDraftUI();
        return;
      }
      if (e.key === 'Escape') { hideBlockedAutocomplete(); return; }
    }
    if (e.key === 'Enter') { e.preventDefault(); addDraftBlockedTagsFromInput(); }
  });

  if (el.settingsBlockedCard) {
    el.settingsBlockedCard.querySelectorAll('.quick-block-chip').forEach((btn) => {
      btn.addEventListener('click', () => {
        const t = btn.dataset.tag;
        if (state.blockedDraft.includes(t)) state.blockedDraft = state.blockedDraft.filter((x) => x !== t);
        else state.blockedDraft = dedupTags([...state.blockedDraft, t]);
        renderBlockedDraftUI();
      });
    });
  }

  el.clearAllBlockedBtn.addEventListener('click', () => {
    state.blockedDraft = [];
    renderBlockedDraftUI();
  });

  el.saveBlockedBtn.addEventListener('click', async () => {
    if (el.blockedTagInput.value.trim()) await addDraftBlockedTagsFromInput();
    await saveBlockedTags(state.blockedDraft, true);
    showToast(`已保存 ${state.blockedTags.length} 个屏蔽词并刷新`, 'ok');
    if (state.hasSearched) closeDrawer();
  });

  // Settings Tab Events
  el.cfgProxyMode.addEventListener('change', syncManualProxyVisibility);
  el.presetDanbooruBtn.addEventListener('click', () => { el.cfgBaseUrl.value = 'https://danbooru.donmai.us'; });
  el.presetSafebooruBtn.addEventListener('click', () => { el.cfgBaseUrl.value = 'https://safebooru.donmai.us'; });

  el.testConnBtn.addEventListener('click', async () => {
    el.testConnBtn.disabled = true;
    el.testConnResult.className = 'test-conn-result';
    el.testConnResult.textContent = '正在测试连接...';
    try {
      const res = await apiJSON('/api/test-connection', { method: 'POST', body: JSON.stringify(collectSettingsForm()) });
      el.testConnResult.className = `test-conn-result ${res.ok ? 'ok' : 'err'}`;
      el.testConnResult.textContent = `[${res.proxySource || '直连'}] ${res.message}`;
    } catch (err) {
      el.testConnResult.className = 'test-conn-result err';
      el.testConnResult.textContent = err.message;
    } finally { el.testConnBtn.disabled = false; }
  });

  el.saveSettingsBtn.addEventListener('click', async () => {
    if (el.blockedTagInput && el.blockedTagInput.value.trim()) await addDraftBlockedTagsFromInput();
    const prevBlockedKey = state.blockedTags.join('|');
    const nextCfg = collectSettingsForm();
    nextCfg.blockedTags = dedupTags(state.blockedDraft);
    const prevPerPage = state.perPage;
    try {
      const res = await apiJSON('/api/settings', { method: 'POST', body: JSON.stringify(nextCfg) });
      state.config = res.config;
      state.proxy = res.proxy;
      state.perPage = res.config.perPage || 40;
      state.blockedTags = dedupTags(res.config.blockedTags || []);
      state.blockedDraft = [...state.blockedTags];
      state.showTagTranslation = res.config.showTagTranslation !== false;
      updateBlockedBadgeUI();
      renderBlockedDraftUI();
      updateTranslateToggleUI();
      syncPerPageSelect();
      renderProxyPill(res.proxy, res.proxyError);
      updateResolvedDirPreview();
      showToast('设置已保存并立即生效', 'ok');
      const blockedChanged = state.blockedTags.join('|') !== prevBlockedKey;
      if (state.hasSearched && (prevPerPage !== state.perPage || blockedChanged)) startNewSearch(false);
    } catch (err) {
      showToast(err.message, 'err');
    }
  });

  // Shared-Surface Proposal 3 Right Preview Pane Events
  el.lbBackBtn.addEventListener('click', () => closeLightbox(false));
  el.lbPrevBtn.addEventListener('click', () => { if (state.lbIndex > 0) { state.lbIndex--; state.lbShowingOrig = false; renderLightbox(); } });
  el.lbNextBtn.addEventListener('click', () => { if (state.lbIndex < state.posts.length - 1) { state.lbIndex++; state.lbShowingOrig = false; renderLightbox(); } });
  el.lbLoadOrigBtn.addEventListener('click', () => { state.lbShowingOrig = true; renderLightbox(); });
  el.lbSelectBtn.addEventListener('click', () => { if (state.lbIndex >= 0) toggleSelectIndex(state.lbIndex, false); });
  el.lbSingleDownloadBtn.addEventListener('click', () => { const p = state.posts[state.lbIndex]; if (p) startDownload([p]); });
  el.lbPostLink.addEventListener('click', () => {
    const p = state.posts[state.lbIndex];
    if (p && p.postUrl) apiJSON('/api/open-url', { method: 'POST', body: JSON.stringify({ url: p.postUrl }) }).catch(() => {});
  });

  // Global Keyboard Shortcuts (also block Ctrl/Meta + +/-/0 page zoom)
  document.addEventListener('keydown', (e) => {
    if ((e.ctrlKey || e.metaKey) && (e.key === '+' || e.key === '=' || e.key === '-' || e.key === '_' || e.key === '0')) {
      e.preventDefault();
      if (state.lbIndex >= 0 && e.key === '0') resetLightboxZoom(true);
      return;
    }

    if (el.tagContextMenu && !el.tagContextMenu.classList.contains('hidden')) {
      if (e.key === 'Escape') { e.preventDefault(); hideTagContextMenu(); return; }
    }

    if (el.downloadDirModal && !el.downloadDirModal.classList.contains('hidden')) {
      if (e.key === 'Escape') { e.preventDefault(); closeDownloadDirModal(); return; }
      if (e.key === 'Enter') { e.preventDefault(); el.dlPromptConfirmBtn.click(); return; }
      return;
    }

    if ((el.filterIllusModal && !el.filterIllusModal.classList.contains('hidden')) ||
        (el.settingsIllusModal && !el.settingsIllusModal.classList.contains('hidden'))) {
      if (e.key === 'Escape') { e.preventDefault(); closeAllIllusModals(); return; }
      return;
    }

    const tag = (document.activeElement?.tagName || '').toLowerCase();
    const typing = tag === 'input' || tag === 'textarea' || tag === 'select';

    if (e.key === 'Escape') {
      if (state.sourceMenuOpen) { toggleSourceMenu(false); return; }
      if (state.illusEditing) { toggleIllusEditing(false); return; }
      if (state.filterOpen) { closeFilterPopover(); return; }
      if (state.qsPanelOpen) { toggleQuickSearchPanel(false); return; }
      if (state.fabTrayOpen) { state.fabTrayOpen = false; syncFabTrayUI(); return; }
      if (state.drawerOpen) { closeDrawer(); return; }
      if (state.lbIndex >= 0) { closeLightbox(); return; }
    }

    if (!typing && state.illusEditing && !e.ctrlKey && !e.metaKey && !e.altKey) {
      if (e.key === 'h' || e.key === 'H') { e.preventDefault(); toggleActiveIllusFlip('x'); return; }
      if (e.key === 'v' || e.key === 'V') { e.preventDefault(); toggleActiveIllusFlip('y'); return; }
    }

    if (!typing && state.lbIndex >= 0) {
      if (e.key === 'ArrowLeft' && state.lbIndex > 0) { e.preventDefault(); state.lbIndex--; state.lbShowingOrig = false; renderLightbox(); return; }
      if (e.key === 'ArrowRight' && state.lbIndex < state.posts.length - 1) { e.preventDefault(); state.lbIndex++; state.lbShowingOrig = false; renderLightbox(); return; }
      if (e.key === ' ') { e.preventDefault(); toggleSelectIndex(state.lbIndex, false); return; }
    }

    if (!typing && e.key === '/') {
      e.preventDefault();
      el.tagInput.focus();
      el.tagInput.select();
    }
  });

  bootstrap();
})();
