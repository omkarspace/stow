/* Stow® Static Site Interactions — Zero Trackers, Zero Cookies, Pure Vanilla JS */
(function () {
  'use strict';

  // 1. Light/Dark Theme Toggle (persisted in localStorage)
  const root = document.documentElement;
  const savedTheme = localStorage.getItem('stow_web_theme');
  if (savedTheme === 'dark' || savedTheme === 'light') {
    root.setAttribute('data-theme', savedTheme);
  } else if (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches) {
    root.setAttribute('data-theme', 'dark');
  }

  document.querySelectorAll('[data-theme-toggle]').forEach((btn) => {
    const syncIcon = () => {
      const dark = root.getAttribute('data-theme') === 'dark';
      btn.textContent = dark ? '☀' : '☾';
      btn.setAttribute('aria-label', dark ? 'Switch to ceramic light mode' : 'Switch to charcoal dark mode');
    };
    syncIcon();
    btn.addEventListener('click', () => {
      const next = root.getAttribute('data-theme') === 'dark' ? 'light' : 'dark';
      root.setAttribute('data-theme', next);
      localStorage.setItem('stow_web_theme', next);
      syncIcon();
    });
  });

  // 2. Interactive 4-Screen Phone Preview Switcher
  const tabs = document.querySelectorAll('[data-phone-tab]');
  const screens = document.querySelectorAll('[data-phone-screen]');
  const navLabels = document.querySelectorAll('[data-phone-nav]');

  function activateScreen(id) {
    tabs.forEach((t) => t.classList.toggle('active', t.getAttribute('data-phone-tab') === id));
    screens.forEach((s) => s.classList.toggle('active', s.getAttribute('data-phone-screen') === id));
    const navTarget = id === 'queue' ? 'queue' : id === 'vault' ? 'vault' : 'stow';
    navLabels.forEach((n) => n.classList.toggle('on', n.getAttribute('data-phone-nav') === navTarget));
  }

  tabs.forEach((t) => {
    t.addEventListener('click', () => activateScreen(t.getAttribute('data-phone-tab')));
  });

  // 3. Dynamic GitHub Releases APK Fetcher (graceful fallback to /releases/latest)
  const dlButtons = document.querySelectorAll('[data-apk-download]');
  const verLabels = document.querySelectorAll('[data-latest-version]');
  const sizeLabels = document.querySelectorAll('[data-latest-size]');

  if (dlButtons.length > 0 || verLabels.length > 0) {
    fetch('https://api.github.com/repos/omkarspace/stow/releases/latest', {
      headers: { Accept: 'application/vnd.github+json' }
    })
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        if (!data || !data.tag_name) return;
        const version = data.tag_name;
        const assets = Array.isArray(data.assets) ? data.assets : [];
        const arm64Apk =
          assets.find((a) => /arm64.*\.apk$/i.test(a.name)) ||
          assets.find((a) => /\.apk$/i.test(a.name));

        verLabels.forEach((el) => {
          el.textContent = version;
        });
        if (arm64Apk) {
          const mb = (arm64Apk.size / (1024 * 1024)).toFixed(1);
          sizeLabels.forEach((el) => {
            el.textContent = `${mb} MB · arm64-v8a`;
          });
          dlButtons.forEach((btn) => {
            btn.setAttribute('href', arm64Apk.browser_download_url);
          });
        }
      })
      .catch(() => {
        /* Fallback URLs already point to https://github.com/omkarspace/stow/releases/latest */
      });
  }

  // 4. Interactive "Will Stow Support My Link?" Checker
  const PLATFORM_DB = [
    {
      key: 'youtube',
      match: /(youtube\.com|youtu\.be|music\.youtube\.com)/i,
      name: 'YouTube & YouTube Shorts / Music',
      engine: 'yt-dlp Nightly + Bundled QuickJS (android_vr fast path ~1.2s)',
      summary: 'Downloads 4K/8K MKV (VP9/AV1) or 1080p H.264 MP4, full Playlists, Live streams from start, SponsorBlock skip, embedded chapters & subtitles, or MP3 320k / M4A / FLAC audio.',
      tags: ['4K HDR MKV', '1080p MP4', 'MP3 320k', 'M4A / FLAC', 'Playlists', 'SponsorBlock', 'Subtitles']
    },
    {
      key: 'instagram',
      match: /(instagram\.com|instagr\.am)/i,
      name: 'Instagram (Reels, Carousels, Photos & Highlights)',
      engine: 'Native Carousel & Highlight API (~200ms) + yt-dlp fallback',
      summary: 'Extracts HD Reels, multi-slide Photo+Video Carousels grouped into one Activity Stack, full-res Photos, and Story Highlights (with optional local WebView cookies).',
      tags: ['HD Reels', 'Multi-Slide Carousels', 'Story Highlights', 'Full-Res Photos', 'Cover Art', 'Audio Extract']
    },
    {
      key: 'tiktok',
      match: /tiktok\.com/i,
      name: 'TikTok (Watermark-Free Video & Photo Slideshows)',
      engine: 'Fast Native Slideshow API + yt-dlp fallback',
      summary: 'Saves HD videos without watermarks and extracts every slide of TikTok Photo Carousels into a single collapsible Activity Stack.',
      tags: ['No-Watermark HD', 'Photo Slideshows', 'Audio MP3/M4A', 'Short Links (vt/vm)']
    },
    {
      key: 'reddit',
      match: /(reddit\.com|redd\.it)/i,
      name: 'Reddit (DASH Video+Audio, Galleries, GIFs & Crossposts)',
      engine: 'Native Reddit JSON + Android MediaMuxer + yt-dlp',
      summary: 'Automatically muxes Reddit DASH video + audio tracks, saves multi-image Galleries, preserves animated GIFs, and resolves mobile /s/ share links & crossposts.',
      tags: ['DASH Video + Audio', 'Multi-Image Galleries', 'Animated GIF', 'Crossposts', 'Mobile /s/ Links']
    },
    {
      key: 'twitter',
      match: /(x\.com|twitter\.com|fxtwitter\.com|vxtwitter\.com)/i,
      name: 'X / Twitter (Videos, GIFs & Multi-Photo Tweets)',
      engine: 'Fast Native API + yt-dlp',
      summary: 'Saves highest-bitrate MP4 videos, GIFs, and multi-photo tweets directly to your Gallery or Vault — no X account required.',
      tags: ['HD Video MP4', 'GIFs', 'Multi-Photo', 'fx/vx Links']
    },
    {
      key: 'soundcloud',
      match: /(soundcloud\.com|bandcamp\.com|mixcloud\.com)/i,
      name: 'SoundCloud, Bandcamp & Mixcloud',
      engine: 'yt-dlp Nightly + FFmpeg Audio Pipeline',
      summary: 'Downloads full tracks and sets with embedded album cover art & metadata — playable offline in Stow’s Docked Audio Mini-Player.',
      tags: ['MP3 320k', 'M4A Original', 'FLAC / OPUS', 'Album Cover Art', 'Sets & Playlists']
    },
    {
      key: 'generic',
      match: /.*/,
      name: '1,000+ Supported Sites (Vimeo, Twitch, Threads, Pinterest, Dailymotion…)',
      engine: 'Embedded yt-dlp Nightly + FFmpeg + Aria2c',
      summary: 'Any public link supported by yt-dlp works 100% locally on your Android phone with Quality Deck selection, Trim, Subtitles, and Resume.',
      tags: ['1,000+ yt-dlp Sites', 'MP4 / MKV', 'MP3 / M4A / FLAC', 'Clip Trim', 'Pause & Resume']
    }
  ];

  const checkerInput = document.getElementById('link-checker-input');
  const checkerBtn = document.getElementById('link-checker-btn');
  const checkerTitle = document.getElementById('checker-title');
  const checkerEngine = document.getElementById('checker-engine');
  const checkerSummary = document.getElementById('checker-summary');
  const checkerTags = document.getElementById('checker-tags');
  const presetChips = document.querySelectorAll('[data-checker-sample]');

  function renderCheckerResult(item) {
    if (!checkerTitle) return;
    checkerTitle.textContent = item.name;
    checkerEngine.textContent = `ENGINE: ${item.engine}`;
    checkerSummary.textContent = item.summary;
    checkerTags.innerHTML = item.tags
      .map((t, i) => `<span class="format-tag${i === 0 ? ' accent' : ''}">${t}</span>`)
      .join('');
  }

  function evaluateLink(raw) {
    const val = (raw || '').trim();
    const match = PLATFORM_DB.find((p) => p.match.test(val)) || PLATFORM_DB[PLATFORM_DB.length - 1];
    renderCheckerResult(match);
    presetChips.forEach((c) => c.classList.toggle('active', c.getAttribute('data-checker-key') === match.key));
  }

  if (checkerInput && checkerBtn) {
    checkerBtn.addEventListener('click', () => evaluateLink(checkerInput.value));
    checkerInput.addEventListener('keydown', (e) => {
      if (e.key === 'Enter') {
        e.preventDefault();
        evaluateLink(checkerInput.value);
      }
    });
    presetChips.forEach((chip) => {
      chip.addEventListener('click', () => {
        const sample = chip.getAttribute('data-checker-sample') || '';
        checkerInput.value = sample;
        evaluateLink(sample);
      });
    });
    evaluateLink('https://www.youtube.com/watch?v=dQw4w9WgXcQ');
  }

  // 5. Search Filter on /supported-sites/ page
  const siteSearch = document.getElementById('site-matrix-search');
  const siteRows = document.querySelectorAll('[data-site-row]');
  if (siteSearch && siteRows.length > 0) {
    siteSearch.addEventListener('input', () => {
      const q = siteSearch.value.trim().toLowerCase();
      siteRows.forEach((row) => {
        const hay = (row.getAttribute('data-site-row') || '').toLowerCase();
        row.style.display = !q || hay.includes(q) ? '' : 'none';
      });
    });
  }
})();
