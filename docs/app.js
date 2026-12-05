/* Stow® Static Site Interactions — Zero Trackers, Zero Cookies, Pure Vanilla JS */
(function () {
  'use strict';

  const root = document.documentElement;
  root.classList.add('js-ready');

  // 1. Light/Dark Theme Toggle (persisted safely in localStorage)
  let savedTheme = null;
  try {
    savedTheme = localStorage.getItem('stow_web_theme');
  } catch (_) {
    savedTheme = null;
  }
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
      try {
        localStorage.setItem('stow_web_theme', next);
      } catch (_) {
        /* ignore private-mode storage errors */
      }
      syncIcon();
    });
  });

  // 2. Mobile Navigation Drawer
  const mobileToggle = document.querySelector('[data-mobile-menu-toggle]');
  const mobileDrawer = document.getElementById('mobile-drawer');
  if (mobileToggle && mobileDrawer) {
    const closeDrawer = () => {
      mobileDrawer.hidden = true;
      mobileToggle.setAttribute('aria-expanded', 'false');
      mobileToggle.textContent = '☰';
    };
    mobileToggle.addEventListener('click', () => {
      const open = mobileDrawer.hidden;
      mobileDrawer.hidden = !open;
      mobileToggle.setAttribute('aria-expanded', open ? 'true' : 'false');
      mobileToggle.textContent = open ? '✕' : '☰';
    });
    mobileDrawer.querySelectorAll('a').forEach((link) => {
      link.addEventListener('click', closeDrawer);
    });
  }

  // 3. Interactive 4-Screen Hardware Phone Demo
  const tabs = document.querySelectorAll('[data-phone-tab]');
  const screens = document.querySelectorAll('[data-phone-screen]');
  const navBtns = document.querySelectorAll('[data-phone-nav]');
  const formatTiles = document.querySelectorAll('[data-phone-format]');
  const deckCta = document.getElementById('phone-deck-cta');

  function selectPhoneFormat(formatLabel) {
    if (!formatLabel) return;
    formatTiles.forEach((tile) => {
      const match = tile.getAttribute('data-phone-format') === formatLabel;
      tile.classList.toggle('selected', match);
    });
    if (deckCta) {
      deckCta.textContent = `DOWNLOAD ${formatLabel.toUpperCase()} →`;
    }
  }

  function activateScreen(id) {
    tabs.forEach((t) => {
      const active = t.getAttribute('data-phone-tab') === id;
      t.classList.toggle('active', active);
      t.setAttribute('aria-selected', active ? 'true' : 'false');
    });
    screens.forEach((s) => s.classList.toggle('active', s.getAttribute('data-phone-screen') === id));
    const navTarget = id === 'queue' ? 'queue' : id === 'vault' ? 'vault' : 'stow';
    navBtns.forEach((n) => n.classList.toggle('on', n.getAttribute('data-phone-nav') === navTarget));
  }

  tabs.forEach((t) => {
    t.addEventListener('click', () => activateScreen(t.getAttribute('data-phone-tab')));
  });

  document.querySelectorAll('[data-phone-jump]').forEach((el) => {
    el.addEventListener('click', () => {
      const preset = el.getAttribute('data-phone-preset');
      if (preset) selectPhoneFormat(preset);
      activateScreen(el.getAttribute('data-phone-jump'));
    });
  });

  formatTiles.forEach((tile) => {
    tile.addEventListener('click', () => {
      selectPhoneFormat(tile.getAttribute('data-phone-format'));
    });
  });

  document.querySelectorAll('[data-phone-pill]').forEach((pill) => {
    pill.addEventListener('click', () => {
      pill.classList.toggle('active');
    });
  });

  // Live animated Queue demo (Pause/Resume + throughput + segmented bar)
  const pauseBtn = document.getElementById('phone-pause-btn');
  const throughputEl = document.getElementById('phone-throughput');
  const queueStatusEl = document.getElementById('phone-queue-status');
  const stackCountEl = document.getElementById('phone-stack-count');
  const segBar = document.getElementById('phone-seg-bar');
  let queuePaused = false;
  let segFilled = 9;
  const reducedMotion = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  if (pauseBtn && throughputEl && queueStatusEl) {
    pauseBtn.addEventListener('click', () => {
      queuePaused = !queuePaused;
      pauseBtn.textContent = queuePaused ? 'RESUME ALL' : 'PAUSE ALL';
      queueStatusEl.textContent = queuePaused ? '❚❚ PAUSED' : '● 2 LIVE';
      throughputEl.textContent = queuePaused ? '0.0 MB/s' : '14.8 MB/s';
    });

    if (!reducedMotion && segBar) {
      const segs = Array.from(segBar.querySelectorAll('.p-seg'));
      const speeds = ['13.4 MB/s', '14.8 MB/s', '16.2 MB/s', '15.1 MB/s'];
      let tick = 0;
      window.setInterval(() => {
        if (queuePaused) return;
        const queueScreen = document.querySelector('[data-phone-screen="queue"]');
        if (!queueScreen || !queueScreen.classList.contains('active')) return;
        tick += 1;
        throughputEl.textContent = speeds[tick % speeds.length];
        segFilled = segFilled >= 12 ? 4 : segFilled + 1;
        segs.forEach((s, idx) => s.classList.toggle('on', idx < segFilled));
        if (stackCountEl) {
          const slideNum = Math.min(10, Math.max(3, Math.round((segFilled / 12) * 10)));
          stackCountEl.textContent = `${slideNum}/10 SLIDES`;
        }
      }, 1500);
    }
  }

  // Interactive Vault filter + Mini-Player Play/Pause & Speed
  const vaultFilters = document.querySelectorAll('[data-vault-filter]');
  const vaultItems = document.querySelectorAll('[data-vault-item]');
  vaultFilters.forEach((btn) => {
    btn.addEventListener('click', () => {
      const filter = btn.getAttribute('data-vault-filter');
      vaultFilters.forEach((b) => {
        const active = b === btn;
        b.classList.toggle('p-btn', active);
        b.classList.toggle('p-btn-sub', !active);
      });
      vaultItems.forEach((item) => {
        const kind = item.getAttribute('data-vault-item');
        item.style.display = filter === 'all' || kind === filter ? '' : 'none';
      });
    });
  });

  const playBtn = document.getElementById('phone-play-btn');
  const playerStateEl = document.getElementById('phone-player-state');
  const speedBtn = document.getElementById('phone-speed-btn');
  if (playBtn && playerStateEl) {
    let playing = true;
    playBtn.addEventListener('click', () => {
      playing = !playing;
      playBtn.textContent = playing ? '❚❚' : '▶';
      playerStateEl.textContent = playing ? '▶ PLAYING' : '❚❚ PAUSED';
    });
  }
  if (speedBtn) {
    const speeds = ['1.0×', '1.25×', '1.5×', '2.0×'];
    let idx = 1;
    speedBtn.addEventListener('click', () => {
      idx = (idx + 1) % speeds.length;
      speedBtn.textContent = speeds[idx];
    });
  }

  // 4. Dynamic GitHub Releases APK + 3-ABI Switcher + Live Repo Stats
  const dlButtons = document.querySelectorAll('[data-apk-download]');
  const verLabels = document.querySelectorAll('[data-latest-version]');
  const sizeLabels = document.querySelectorAll('[data-latest-size]');
  const abiButtons = document.querySelectorAll('[data-abi]');
  const abiFilenameEl = document.getElementById('abi-filename');
  const abiSizeEl = document.getElementById('abi-size');
  const abiDownloadBtn = document.getElementById('abi-download-btn');
  const abiChecksumLink = document.getElementById('abi-checksum-link');

  const abiCatalog = {
    'arm64-v8a': {
      name: 'stow-v3.2.0-arm64-v8a.apk',
      size: '63.6 MB',
      url: 'https://github.com/omkarspace/stow/releases/latest'
    },
    'armeabi-v7a': {
      name: 'stow-v3.2.0-armeabi-v7a.apk',
      size: '56.8 MB',
      url: 'https://github.com/omkarspace/stow/releases/latest'
    },
    x86_64: {
      name: 'stow-v3.2.0-x86_64.apk',
      size: '66.5 MB',
      url: 'https://github.com/omkarspace/stow/releases/latest'
    }
  };
  let selectedAbi = 'arm64-v8a';

  function renderAbiSelection(abi) {
    selectedAbi = abi;
    const info = abiCatalog[abi] || abiCatalog['arm64-v8a'];
    abiButtons.forEach((btn) => btn.classList.toggle('active', btn.getAttribute('data-abi') === abi));
    if (abiFilenameEl) abiFilenameEl.textContent = info.name;
    if (abiSizeEl) abiSizeEl.textContent = info.size;
    if (abiDownloadBtn) {
      abiDownloadBtn.setAttribute('href', info.url);
      abiDownloadBtn.textContent = `↓ Download ${abi} APK`;
    }
  }

  abiButtons.forEach((btn) => {
    btn.addEventListener('click', () => renderAbiSelection(btn.getAttribute('data-abi')));
  });

  if (dlButtons.length > 0 || verLabels.length > 0) {
    fetch('https://api.github.com/repos/omkarspace/stow/releases/latest', {
      headers: { Accept: 'application/vnd.github+json' }
    })
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        if (!data || !data.tag_name) return;
        const version = data.tag_name;
        const assets = Array.isArray(data.assets) ? data.assets : [];

        verLabels.forEach((el) => {
          el.textContent = version;
        });

        ['arm64-v8a', 'armeabi-v7a', 'x86_64'].forEach((abi) => {
          const found = assets.find((a) => a.name && a.name.toLowerCase().includes(abi) && /\.apk$/i.test(a.name));
          if (found) {
            abiCatalog[abi] = {
              name: found.name,
              size: `${(found.size / (1024 * 1024)).toFixed(1)} MB`,
              url: found.browser_download_url
            };
          }
        });

        const checksumAsset = assets.find((a) => /checksums?\.txt$/i.test(a.name || ''));
        if (checksumAsset && abiChecksumLink) {
          abiChecksumLink.setAttribute('href', checksumAsset.browser_download_url);
        }

        const primaryApk =
          assets.find((a) => /arm64.*\.apk$/i.test(a.name || '')) ||
          assets.find((a) => /\.apk$/i.test(a.name || ''));
        if (primaryApk) {
          const mb = (primaryApk.size / (1024 * 1024)).toFixed(1);
          sizeLabels.forEach((el) => {
            el.textContent = `${mb} MB · arm64-v8a`;
          });
          dlButtons.forEach((btn) => {
            if (btn.id !== 'abi-download-btn') {
              btn.setAttribute('href', primaryApk.browser_download_url);
            }
          });
        }

        renderAbiSelection(selectedAbi);
      })
      .catch(() => {
        /* Fallback URLs already point to https://github.com/omkarspace/stow/releases/latest */
      });
  }

  // Live GitHub Stars & Total Release Downloads (shown only if > 0)
  const starsEl = document.querySelector('[data-github-stars]');
  const starsWrap = document.querySelector('[data-github-stars-wrap]');
  const dlCountEl = document.querySelector('[data-github-downloads]');
  const dlCountWrap = document.querySelector('[data-github-downloads-wrap]');

  if (starsEl && starsWrap) {
    fetch('https://api.github.com/repos/omkarspace/stow', {
      headers: { Accept: 'application/vnd.github+json' }
    })
      .then((r) => (r.ok ? r.json() : null))
      .then((repo) => {
        if (repo && typeof repo.stargazers_count === 'number' && repo.stargazers_count > 0) {
          starsEl.textContent = `★ ${repo.stargazers_count.toLocaleString()}`;
          starsWrap.hidden = false;
        }
      })
      .catch(() => {});
  }

  if (dlCountEl && dlCountWrap) {
    fetch('https://api.github.com/repos/omkarspace/stow/releases?per_page=10', {
      headers: { Accept: 'application/vnd.github+json' }
    })
      .then((r) => (r.ok ? r.json() : null))
      .then((releases) => {
        if (!Array.isArray(releases)) return;
        const total = releases.reduce((acc, rel) => {
          const assets = Array.isArray(rel.assets) ? rel.assets : [];
          return acc + assets.reduce((s, a) => s + (a.download_count || 0), 0);
        }, 0);
        if (total > 0) {
          dlCountEl.textContent = `${total.toLocaleString()} APKs`;
          dlCountWrap.hidden = false;
        }
      })
      .catch(() => {});
  }

  // 5. 1-Click Copy Buttons (Obtainium, ReVanced, Release URL)
  document.querySelectorAll('[data-copy]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const value = btn.getAttribute('data-copy') || '';
      const finish = () => {
        const orig = btn.textContent;
        btn.textContent = 'COPIED ✓';
        btn.classList.add('copied');
        window.setTimeout(() => {
          btn.textContent = orig;
          btn.classList.remove('copied');
        }, 1800);
      };
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(value).then(finish).catch(() => {
          fallbackCopy(value);
          finish();
        });
      } else {
        fallbackCopy(value);
        finish();
      }
    });
  });

  function fallbackCopy(text) {
    const ta = document.createElement('textarea');
    ta.value = text;
    ta.style.position = 'fixed';
    ta.style.opacity = '0';
    document.body.appendChild(ta);
    ta.select();
    try {
      document.execCommand('copy');
    } catch (_) {
      /* ignore */
    }
    document.body.removeChild(ta);
  }

  // 6. QR Modal & Screen Lightbox Modal
  const qrModal = document.getElementById('qr-modal');
  const lightboxModal = document.getElementById('lightbox-modal');
  const lightboxImg = document.getElementById('lightbox-img');
  const lightboxCaption = document.getElementById('lightbox-caption');

  function closeAllModals() {
    if (qrModal) qrModal.hidden = true;
    if (lightboxModal) lightboxModal.hidden = true;
    document.body.style.overflow = '';
  }

  document.querySelectorAll('[data-open-qr]').forEach((btn) => {
    btn.addEventListener('click', () => {
      if (!qrModal) return;
      qrModal.hidden = false;
      document.body.style.overflow = 'hidden';
    });
  });

  document.querySelectorAll('[data-lightbox-src]').forEach((trigger) => {
    trigger.addEventListener('click', () => {
      if (!lightboxModal || !lightboxImg) return;
      lightboxImg.src = trigger.getAttribute('data-lightbox-src') || '';
      if (lightboxCaption) {
        lightboxCaption.textContent = trigger.getAttribute('data-lightbox-caption') || '';
      }
      lightboxModal.hidden = false;
      document.body.style.overflow = 'hidden';
    });
  });

  document.querySelectorAll('[data-close-modal]').forEach((btn) => {
    btn.addEventListener('click', closeAllModals);
  });

  [qrModal, lightboxModal].forEach((modal) => {
    if (!modal) return;
    modal.addEventListener('click', (e) => {
      if (e.target === modal) closeAllModals();
    });
  });

  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') closeAllModals();
  });

  // 7. Sticky Mobile Download Bar (appears after scrolling past hero)
  const stickyBar = document.getElementById('sticky-mobile-bar');
  const stickyClose = document.getElementById('sticky-mobile-close');
  const heroEl = document.getElementById('top-hero');
  let stickyDismissed = false;

  if (stickyClose && stickyBar) {
    stickyClose.addEventListener('click', () => {
      stickyDismissed = true;
      stickyBar.hidden = true;
    });
  }

  if (stickyBar && heroEl && 'IntersectionObserver' in window) {
    const heroObs = new IntersectionObserver(
      (entries) => {
        if (stickyDismissed) return;
        stickyBar.hidden = entries[0].isIntersecting;
      },
      { threshold: 0.1 }
    );
    heroObs.observe(heroEl);
  }

  // 8. Smooth Scroll-Reveal Micro-Animations (with strict visibility failsafe)
  const revealEls = document.querySelectorAll('.reveal');
  if (revealEls.length > 0) {
    if (!reducedMotion && 'IntersectionObserver' in window) {
      const revealObs = new IntersectionObserver(
        (entries) => {
          entries.forEach((entry) => {
            if (entry.isIntersecting) {
              entry.target.classList.add('in');
              revealObs.unobserve(entry.target);
            }
          });
        },
        { threshold: 0.01, rootMargin: '0px 0px 120px 0px' }
      );
      revealEls.forEach((el) => {
        const rect = el.getBoundingClientRect();
        if (rect.top < window.innerHeight + 80) {
          el.classList.add('in');
        } else {
          revealObs.observe(el);
        }
      });
      // Failsafe: never leave any section hidden
      window.setTimeout(() => {
        revealEls.forEach((el) => el.classList.add('in'));
      }, 1200);
    } else {
      revealEls.forEach((el) => el.classList.add('in'));
    }
  }

  // 9. Interactive "Will Stow Support My Link?" Checker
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

  // 10. Search Filter on /supported-sites/ page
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
