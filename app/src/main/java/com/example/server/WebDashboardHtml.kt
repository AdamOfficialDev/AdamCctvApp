package com.example.server

object WebDashboardHtml {

    // Strictly 3 solid colors, zero gradients:
    // #121212 (Hitam Arang), #F5F5F5 (Putih Bersih), #E53935 (Merah Alert)
    val loginPage: String = """<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>WatchNode — Terminal Akses</title>
<style>
:root{--bg:#121212;--fg:#F5F5F5;--alert:#E53935}
*{box-sizing:border-box;margin:0;padding:0}
body{background:var(--bg);color:var(--fg);font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,Helvetica,Arial,sans-serif;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:20px}
.mono{font-family:ui-monospace,SFMono-Regular,Menlo,Consolas,monospace}
.shell{width:100%;max-width:400px;border:1px solid var(--fg);background:var(--bg);position:relative}
.top-bar{display:flex;justify-content:space-between;align-items:center;padding:10px 14px;border-bottom:1px solid var(--fg);font-size:11px;letter-spacing:0.1em}
.brand{display:flex;align-items:center;gap:8px;font-weight:700;font-size:14px}
.dot{width:10px;height:10px;background:var(--alert);display:inline-block}
.body{padding:24px 20px}
.sub{font-size:12px;line-height:1.5;opacity:0.8;margin-bottom:18px}
.pin-boxes{display:grid;grid-template-columns:repeat(6,1fr);gap:6px;margin-bottom:14px}
.pin-box{height:48px;border:1px solid var(--fg);display:flex;align-items:center;justify-content:center;font-size:22px;font-weight:700}
.pin-box.filled{border-color:var(--alert);background:var(--bg)}
.hidden-input{position:absolute;opacity:0;pointer-events:none;width:1px;height:1px}
.pad{display:grid;grid-template-columns:repeat(3,1fr);border-top:1px solid var(--fg);border-left:1px solid var(--fg);margin-bottom:14px}
.pad button{min-height:54px;background:var(--bg);color:var(--fg);border:none;border-right:1px solid var(--fg);border-bottom:1px solid var(--fg);font-size:18px;font-weight:700;cursor:pointer}
.pad button:hover,.pad button:active{background:var(--fg);color:var(--bg)}
.pad button.fn{font-size:11px;letter-spacing:0.08em}
.submit{width:100%;background:var(--fg);color:var(--bg);border:1px solid var(--fg);padding:14px;font-size:13px;font-weight:700;letter-spacing:0.12em;text-transform:uppercase;cursor:pointer;min-height:50px}
.submit:hover,.submit:active{background:var(--alert);color:var(--fg);border-color:var(--alert)}
.submit:disabled{opacity:0.4;cursor:not-allowed}
.err{margin-top:14px;padding:10px 12px;background:var(--alert);color:var(--fg);font-size:12px;font-weight:700;display:none;line-height:1.4}
.foot{padding:10px 14px;border-top:1px solid var(--fg);font-size:10px;letter-spacing:0.08em;display:flex;justify-content:space-between;opacity:0.75}
</style>
</head>
<body>
<main class="shell">
  <div class="top-bar mono">
    <div class="brand"><span class="dot"></span><span>WATCHNODE</span></div>
    <span>AUTH // PIN</span>
  </div>
  <div class="body">
    <p class="sub">Masukkan PIN 4–6 digit dari layar kamera untuk membuka siaran langsung CCTV lokal.</p>
    <input id="pinInput" class="hidden-input" type="password" inputmode="numeric" maxlength="6" autocomplete="off" autofocus>
    <div id="pinBoxes" class="pin-boxes mono" aria-label="Digit PIN"></div>
    <div class="pad mono" aria-label="Keypad PIN">
      <button type="button" data-key="1">1</button>
      <button type="button" data-key="2">2</button>
      <button type="button" data-key="3">3</button>
      <button type="button" data-key="4">4</button>
      <button type="button" data-key="5">5</button>
      <button type="button" data-key="6">6</button>
      <button type="button" data-key="7">7</button>
      <button type="button" data-key="8">8</button>
      <button type="button" data-key="9">9</button>
      <button type="button" class="fn" data-key="CLR">HAPUS</button>
      <button type="button" data-key="0">0</button>
      <button type="button" class="fn" data-key="DEL">⌫</button>
    </div>
    <button id="submitBtn" class="submit mono" type="button" disabled>Masuk Monitor</button>
    <div id="errBox" class="err mono" role="alert"></div>
  </div>
  <div class="foot mono"><span>LAN ONLY</span><span>NO CLOUD</span></div>
</main>
<script>
const pinInput = document.getElementById('pinInput');
const pinBoxes = document.getElementById('pinBoxes');
const submitBtn = document.getElementById('submitBtn');
const errBox = document.getElementById('errBox');
let pin = '';

function renderBoxes() {
  pinBoxes.replaceChildren();
  for (let i = 0; i < 6; i++) {
    const d = document.createElement('div');
    d.className = 'pin-box' + (i < pin.length ? ' filled' : '');
    d.textContent = i < pin.length ? '•' : '';
    pinBoxes.appendChild(d);
  }
  submitBtn.disabled = pin.length < 4;
}

function appendKey(k) {
  errBox.style.display = 'none';
  if (k === 'CLR') { pin = ''; }
  else if (k === 'DEL') { pin = pin.slice(0, -1); }
  else if (pin.length < 6 && /^[0-9]$/.test(k)) { pin += k; }
  pinInput.value = pin;
  renderBoxes();
}

async function doLogin() {
  if (pin.length < 4) return;
  submitBtn.disabled = true;
  errBox.style.display = 'none';
  try {
    const res = await fetch('/api/login', {
      method: 'POST',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify({pin})
    });
    const data = await res.json().catch(() => ({}));
    if (res.ok && data.ok) { window.location.href = '/'; return; }
    errBox.textContent = data.message || 'PIN tidak valid.';
    errBox.style.display = 'block';
    pin = '';
    pinInput.value = '';
    renderBoxes();
  } catch (_) {
    errBox.textContent = 'Gagal terhubung ke kamera.';
    errBox.style.display = 'block';
  } finally {
    submitBtn.disabled = pin.length < 4;
  }
}

document.querySelectorAll('.pad button').forEach((b) => {
  b.addEventListener('click', () => appendKey(b.dataset.key));
});
pinBoxes.addEventListener('click', () => pinInput.focus());
document.addEventListener('keydown', (e) => {
  if (e.key >= '0' && e.key <= '9') appendKey(e.key);
  else if (e.key === 'Backspace') appendKey('DEL');
  else if (e.key === 'Escape') appendKey('CLR');
  else if (e.key === 'Enter' && pin.length >= 4) doLogin();
});
submitBtn.addEventListener('click', doLogin);
renderBoxes();
</script>
</body>
</html>"""

    val dashboardPage: String = """<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>WatchNode — Broadcast Monitor</title>
<style>
:root{--bg:#121212;--fg:#F5F5F5;--alert:#E53935}
*{box-sizing:border-box;margin:0;padding:0}
body{background:var(--bg);color:var(--fg);font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,Helvetica,Arial,sans-serif;min-height:100vh}
.mono{font-family:ui-monospace,SFMono-Regular,Menlo,Consolas,monospace}
header{border-bottom:1px solid var(--fg);padding:10px 16px;display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap;background:var(--bg)}
.brand{display:flex;align-items:center;gap:10px}
.live-dot{width:10px;height:10px;background:var(--alert);display:inline-block}
.live-dot.blink{animation:pulse 1s steps(2,start) infinite}
@keyframes pulse{to{visibility:hidden}}
header h1{font-size:15px;letter-spacing:0.16em;text-transform:uppercase}
.header-right{display:flex;align-items:center;gap:10px;font-size:11px}
.badge{border:1px solid var(--fg);padding:4px 8px;font-size:10px;font-weight:700;letter-spacing:0.08em;text-transform:uppercase}
.badge-alert{background:var(--alert);border-color:var(--alert);color:var(--fg)}
.alert-banner{display:none;background:var(--alert);color:var(--fg);border-bottom:1px solid var(--fg);padding:12px 16px;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap}
.alert-banner.visible{display:flex}
.alert-text{font-weight:700;font-size:13px;letter-spacing:0.06em}
.alert-actions{display:flex;gap:8px}
main{display:grid;grid-template-columns:1fr;max-width:1520px;margin:0 auto}
@media(min-width:980px){main{grid-template-columns:1.65fr 1fr;min-height:calc(100vh - 53px)}}
.stream-col{border-bottom:1px solid var(--fg);padding:14px;display:flex;flex-direction:column;gap:12px}
@media(min-width:980px){.stream-col{border-bottom:none;border-right:1px solid var(--fg);padding:18px}}
.side-col{padding:14px;display:flex;flex-direction:column;gap:12px}
@media(min-width:980px){.side-col{padding:18px}}
.vf-wrap{border:1px solid var(--fg);background:var(--bg)}
.vf-wrap.alert-ring{border:2px solid var(--alert)}
.vf-bar{display:flex;justify-content:space-between;align-items:center;padding:6px 10px;border-bottom:1px solid var(--fg);font-size:11px;letter-spacing:0.06em}
.vf-stage{position:relative;width:100%;aspect-ratio:16/10;display:flex;align-items:center;justify-content:center;overflow:hidden;background:var(--bg)}
.vf-stage img{width:100%;height:100%;object-fit:contain;display:block}
.reticle{position:absolute;width:22px;height:22px;pointer-events:none;border-color:var(--fg);border-style:solid;border-width:0}
.vf-wrap.alert-ring .reticle{border-color:var(--alert)}
.r-tl{top:10px;left:10px;border-top-width:2px;border-left-width:2px}
.r-tr{top:10px;right:10px;border-top-width:2px;border-right-width:2px}
.r-bl{bottom:10px;left:10px;border-bottom-width:2px;border-left-width:2px}
.r-br{bottom:10px;right:10px;border-bottom-width:2px;border-right-width:2px}
.stream-fallback{position:absolute;inset:0;display:none;align-items:center;justify-content:center;flex-direction:column;gap:12px;background:var(--bg);padding:20px;text-align:center}
.matrix{display:grid;grid-template-columns:repeat(2,1fr);border-top:1px solid var(--fg);border-left:1px solid var(--fg)}
@media(min-width:600px){.matrix{grid-template-columns:repeat(4,1fr)}}
.cell{border-right:1px solid var(--fg);border-bottom:1px solid var(--fg);padding:10px 12px}
.cell-label{font-size:10px;text-transform:uppercase;letter-spacing:0.08em;opacity:0.65;margin-bottom:3px}
.cell-val{font-size:14px;font-weight:700}
.deck{display:grid;grid-template-columns:repeat(2,1fr);border-top:1px solid var(--fg);border-left:1px solid var(--fg)}
@media(min-width:600px){.deck{grid-template-columns:repeat(3,1fr)}}
.deck button{border:none;border-right:1px solid var(--fg);border-bottom:1px solid var(--fg);min-height:52px}
button,.btn{background:var(--bg);color:var(--fg);border:1px solid var(--fg);padding:10px 12px;font-size:11px;font-weight:700;letter-spacing:0.08em;text-transform:uppercase;cursor:pointer;min-height:46px;display:inline-flex;align-items:center;justify-content:center;text-decoration:none}
button:hover,.btn:hover{background:var(--fg);color:var(--bg)}
button.active,.btn.active{background:var(--fg);color:var(--bg)}
button.danger,.btn.danger{background:var(--alert);border-color:var(--alert);color:var(--fg)}
button.danger:hover{background:var(--bg);color:var(--alert);border-color:var(--alert)}
button.compact,.btn.compact{min-height:36px;padding:6px 10px;font-size:10px}
button:disabled{opacity:0.35;cursor:not-allowed}
.seg{display:grid;grid-template-columns:repeat(3,1fr);border:1px solid var(--fg)}
.seg button{border:none;border-right:1px solid var(--fg);min-height:44px}
.seg button:last-child{border-right:none}
.sec-head{display:flex;align-items:center;justify-content:space-between;gap:8px;padding-bottom:8px;border-bottom:1px solid var(--fg)}
.sec-head h2{font-size:12px;letter-spacing:0.12em;text-transform:uppercase}
.sec-idx{color:var(--alert);margin-right:6px}
.gallery{display:grid;grid-template-columns:repeat(2,1fr);gap:8px;max-height:66vh;overflow-y:auto}
.snap-card{border:1px solid var(--fg);background:var(--bg);display:flex;flex-direction:column}
.snap-card.face{border-color:var(--alert)}
.snap-img-wrap{position:relative;border-bottom:1px solid var(--fg)}
.snap-card img{width:100%;aspect-ratio:4/3;object-fit:cover;cursor:pointer;display:block}
.snap-idx{position:absolute;top:0;left:0;background:var(--bg);padding:2px 5px;font-size:9px;font-weight:700}
.snap-card.face .snap-idx{background:var(--alert)}
.snap-meta{padding:8px;display:flex;flex-direction:column;gap:5px}
.snap-top{display:flex;justify-content:space-between;align-items:center;font-size:10px;gap:4px}
.snap-time{font-size:11px;font-weight:700}
.snap-btns{display:grid;grid-template-columns:1fr 1fr;gap:4px}
.snap-btns button,.snap-btns a{min-height:32px;padding:4px;font-size:9px}
.empty{border:1px solid var(--fg);padding:28px;text-align:center;font-size:12px;opacity:0.75;grid-column:1/-1}
.modal{position:fixed;inset:0;background:rgba(18,18,18,0.96);display:none;align-items:center;justify-content:center;padding:18px;z-index:50}
.modal.open{display:flex}
.modal-box{border:1px solid var(--fg);background:var(--bg);max-width:920px;width:100%;max-height:92vh;display:flex;flex-direction:column}
.modal-head{padding:10px 14px;border-bottom:1px solid var(--fg);display:flex;justify-content:space-between;align-items:center;gap:12px}
.modal-body{padding:12px;display:flex;justify-content:center;overflow:auto}
.modal-body img{max-width:100%;max-height:74vh;object-fit:contain}
.toast{position:fixed;bottom:16px;right:16px;background:var(--fg);color:var(--bg);border:1px solid var(--fg);padding:10px 14px;font-size:11px;font-weight:700;letter-spacing:0.06em;display:none;z-index:60}
.toast.visible{display:block}
</style>
</head>
<body>
<header>
  <div class="brand">
    <span id="liveDot" class="live-dot blink" aria-hidden="true"></span>
    <h1>WatchNode</h1>
    <span id="statusBadge" class="badge badge-alert mono">LIVE</span>
  </div>
  <div class="header-right mono">
    <span id="clockNow">--:--:--</span>
    <span id="clientCount">1C</span>
    <span id="connState" class="badge">OK</span>
    <button id="logoutBtn" class="compact" type="button">Keluar</button>
  </div>
</header>

<div id="alertBanner" class="alert-banner" role="alert">
  <div>
    <div id="alertTitle" class="alert-text mono">ALERT // WAJAH TERDETEKSI</div>
    <div id="alertMeta" class="mono" style="font-size:11px;margin-top:2px"></div>
  </div>
  <div class="alert-actions">
    <button id="alertViewBtn" class="compact" type="button">Lihat</button>
    <button id="alertDismissBtn" class="compact" type="button">Tutup</button>
  </div>
</div>

<main>
  <section class="stream-col">
    <div id="videoFrame" class="vf-wrap">
      <div class="vf-bar mono">
        <span id="streamOverlay">REC // CAM BELAKANG</span>
        <span id="streamSpec">720P • 0 FPS</span>
      </div>
      <div id="vfStage" class="vf-stage">
        <img id="streamImg" src="/stream" alt="Live stream kamera WatchNode">
        <span class="reticle r-tl"></span><span class="reticle r-tr"></span>
        <span class="reticle r-bl"></span><span class="reticle r-br"></span>
        <div id="streamFallback" class="stream-fallback">
          <div class="mono" style="font-size:12px">SIARAN TERPUTUS SEMENTARA</div>
          <button id="retryStreamBtn" type="button">Sambungkan Ulang</button>
        </div>
      </div>
    </div>

    <div class="matrix mono">
      <div class="cell"><div class="cell-label">Resolusi</div><div id="metricRes" class="cell-val">—</div></div>
      <div class="cell"><div class="cell-label">Deteksi AI</div><div id="metricDetect" class="cell-val">—</div></div>
      <div class="cell"><div class="cell-label">Baterai HP</div><div id="metricBattery" class="cell-val">—</div></div>
      <div class="cell"><div class="cell-label">Retensi</div><div class="cell-val">7 HARI</div></div>
    </div>

    <div class="deck mono">
      <button id="btnSwitchCam" type="button">Ganti Kamera</button>
      <button id="btnTorch" type="button">Senter: OFF</button>
      <button id="btnDetect" type="button">Deteksi: ON</button>
      <button id="btnSnapshot" type="button">Snapshot</button>
      <button id="btnAudio" type="button">Alarm: OFF</button>
      <button id="btnFullscreen" type="button">Layar Penuh</button>
    </div>

    <div>
      <div class="sec-head" style="margin-bottom:8px">
        <h2 class="mono"><span class="sec-idx">01</span>Kualitas Stream</h2>
        <button id="btnRefreshSnaps" class="compact" type="button">Sync Log</button>
      </div>
      <div class="seg mono">
        <button class="preset-btn" data-preset="LOW_480P" type="button">480P Hemat</button>
        <button class="preset-btn" data-preset="MEDIUM_720P" type="button">720P Standar</button>
        <button class="preset-btn" data-preset="HIGH_1080P" type="button">1080P Tajam</button>
      </div>
    </div>
  </section>

  <section class="side-col">
    <div class="sec-head">
      <h2 class="mono"><span class="sec-idx">02</span>Arsip (<span id="snapCount">0</span>)</h2>
      <button id="clearAllBtn" class="compact danger" type="button">Hapus Semua</button>
    </div>
    <div class="seg mono" id="filterBar">
      <button class="filter-btn active" data-filter="ALL" type="button">Semua</button>
      <button class="filter-btn" data-filter="FACE" type="button">Wajah</button>
      <button class="filter-btn" data-filter="MANUAL" type="button">Manual</button>
    </div>
    <div id="gallery" class="gallery"></div>
  </section>
</main>

<div id="previewModal" class="modal" role="dialog" aria-modal="true">
  <div class="modal-box">
    <div class="modal-head">
      <span id="modalTitle" class="mono" style="font-size:12px">SNAPSHOT</span>
      <div style="display:flex;gap:8px">
        <a id="modalDownload" class="btn compact" href="#" download>Unduh</a>
        <button id="modalCloseBtn" class="compact" type="button">Tutup</button>
      </div>
    </div>
    <div class="modal-body">
      <img id="modalImg" src="" alt="Foto snapshot deteksi wajah">
    </div>
  </div>
</div>

<div id="toast" class="toast mono"></div>

<script>
let allSnapshots = [];
let activeFilter = 'ALL';
let audioAlertEnabled = false;
let lastAlertFile = '';
let streamRetryTimer = null;

const el = (id) => document.getElementById(id);

setInterval(() => {
  el('clockNow').textContent = new Date().toLocaleTimeString('id-ID', {hour12:false});
}, 1000);

function showToast(msg) {
  const t = el('toast');
  t.textContent = msg.toUpperCase();
  t.classList.add('visible');
  setTimeout(() => t.classList.remove('visible'), 2500);
}

function playWarningBeep() {
  if (!audioAlertEnabled) return;
  try {
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    [0, 0.22].forEach((offset) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'square';
      osc.frequency.value = 880;
      gain.gain.value = 0.12;
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(ctx.currentTime + offset);
      osc.stop(ctx.currentTime + offset + 0.14);
    });
  } catch (_) {}
}

function formatTime(ms) {
  return new Date(ms).toLocaleString('id-ID', {
    day:'2-digit', month:'2-digit', hour:'2-digit', minute:'2-digit', second:'2-digit'
  });
}

function formatBytes(b) {
  if (b < 1024) return b + ' B';
  if (b < 1048576) return (b / 1024).toFixed(0) + ' KB';
  return (b / 1048576).toFixed(1) + ' MB';
}

function applyStatus(s) {
  el('clientCount').textContent = (s.connectedClients || 0) + 'C';
  el('metricRes').textContent = (s.resolutionLabel || '-') + ' / ' + (s.actualFps || 0) + ' FPS';
  el('streamSpec').textContent = (s.resolutionLabel || '-') + ' • ' + (s.actualFps || 0) + ' FPS';
  el('metricDetect').textContent = s.detectionEnabled
    ? ((s.lastFaceCount || 0) > 0 ? s.lastFaceCount + ' WAJAH' : 'AKTIF')
    : 'JEDA';
  el('metricBattery').textContent = (s.batteryPct >= 0 ? s.batteryPct + '%' : '-') + (s.isCharging ? ' +' : '');
  el('streamOverlay').textContent = 'REC // CAM ' + (s.cameraFacing === 'FRONT' ? 'DEPAN' : 'BELAKANG');

  const btnTorch = el('btnTorch');
  btnTorch.textContent = 'Senter: ' + (s.torchEnabled ? 'ON' : 'OFF');
  btnTorch.classList.toggle('active', Boolean(s.torchEnabled));
  btnTorch.disabled = !s.hasTorch;

  const btnDetect = el('btnDetect');
  btnDetect.textContent = 'Deteksi: ' + (s.detectionEnabled ? 'ON' : 'OFF');
  btnDetect.classList.toggle('active', Boolean(s.detectionEnabled));

  if (typeof s.autoAudioAlertWeb === 'boolean' && el('btnAudio').dataset.touched !== '1') {
    audioAlertEnabled = s.autoAudioAlertWeb;
    el('btnAudio').textContent = 'Alarm: ' + (audioAlertEnabled ? 'ON' : 'OFF');
    el('btnAudio').classList.toggle('active', audioAlertEnabled);
  }

  document.querySelectorAll('.preset-btn').forEach((b) => {
    b.classList.toggle('active', b.dataset.preset === s.resolutionId);
  });

  if (s.lastFaceCount > 0 && s.detectionEnabled) {
    el('videoFrame').classList.add('alert-ring');
    el('statusBadge').textContent = 'ALERT';
  } else {
    el('videoFrame').classList.remove('alert-ring');
    el('statusBadge').textContent = 'LIVE';
  }
}

async function sendControl(action, value) {
  try {
    const res = await fetch('/api/control', {
      method: 'POST',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify({action, value: value || ''})
    });
    if (res.status === 401) { window.location.href = '/'; return; }
    const data = await res.json().catch(() => ({}));
    if (data.status) applyStatus(data.status);
    if (data.message) showToast(data.message);
    if (action === 'manual_snapshot') loadSnapshots();
  } catch (_) {
    showToast('Gagal kirim perintah');
  }
}

function openPreview(fileName, label) {
  const url = '/api/snapshots/file?name=' + encodeURIComponent(fileName);
  el('modalImg').src = url;
  el('modalTitle').textContent = label;
  el('modalDownload').href = url;
  el('modalDownload').download = fileName;
  el('previewModal').classList.add('open');
}

function renderGallery() {
  const filtered = allSnapshots.filter((it) => {
    if (activeFilter === 'FACE') return it.faceCount > 0;
    if (activeFilter === 'MANUAL') return it.faceCount === 0;
    return true;
  });
  el('snapCount').textContent = String(allSnapshots.length);
  const gallery = el('gallery');
  gallery.replaceChildren();
  if (filtered.length === 0) {
    const empty = document.createElement('div');
    empty.className = 'empty mono';
    empty.textContent = 'BELUM ADA SNAPSHOT PADA FILTER INI';
    gallery.appendChild(empty);
    return;
  }
  filtered.forEach((item) => {
    const isFace = item.faceCount > 0;
    const card = document.createElement('article');
    card.className = 'snap-card' + (isFace ? ' face' : '');

    const wrap = document.createElement('div');
    wrap.className = 'snap-img-wrap';
    const img = document.createElement('img');
    const imgUrl = '/api/snapshots/file?name=' + encodeURIComponent(item.imageFileName);
    img.src = imgUrl;
    img.alt = 'Snapshot ' + item.imageFileName;
    img.loading = 'lazy';
    img.addEventListener('click', () => openPreview(item.imageFileName, formatTime(item.timestampMs)));
    const idxTag = document.createElement('span');
    idxTag.className = 'snap-idx mono';
    idxTag.textContent = '#' + String(item.id).padStart(3, '0');
    wrap.appendChild(img);
    wrap.appendChild(idxTag);

    const meta = document.createElement('div');
    meta.className = 'snap-meta mono';
    const top = document.createElement('div');
    top.className = 'snap-top';
    const tag = document.createElement('span');
    tag.className = isFace ? 'badge badge-alert' : 'badge';
    tag.style.padding = '2px 5px';
    tag.textContent = isFace ? (item.faceCount + ' WAJAH') : 'MANUAL';
    const size = document.createElement('span');
    size.textContent = formatBytes(item.fileSizeBytes || 0);
    top.appendChild(tag);
    top.appendChild(size);

    const time = document.createElement('div');
    time.className = 'snap-time';
    time.textContent = formatTime(item.timestampMs);

    const btns = document.createElement('div');
    btns.className = 'snap-btns';
    const dl = document.createElement('a');
    dl.className = 'btn';
    dl.href = imgUrl;
    dl.download = item.imageFileName;
    dl.textContent = 'Unduh';
    const del = document.createElement('button');
    del.className = 'danger';
    del.type = 'button';
    del.textContent = 'Hapus';
    del.addEventListener('click', async () => {
      const r = await fetch('/api/snapshots?id=' + encodeURIComponent(item.id), {method: 'DELETE'});
      if (r.ok) { showToast('Snapshot dihapus'); loadSnapshots(); }
    });
    btns.appendChild(dl);
    btns.appendChild(del);

    meta.appendChild(top);
    meta.appendChild(time);
    meta.appendChild(btns);
    card.appendChild(wrap);
    card.appendChild(meta);
    gallery.appendChild(card);
  });
}

async function loadSnapshots() {
  try {
    const res = await fetch('/api/snapshots');
    if (res.status === 401) { window.location.href = '/'; return; }
    const data = await res.json();
    allSnapshots = data.items || [];
    renderGallery();
  } catch (_) {}
}

function showAlertBanner(payload) {
  lastAlertFile = payload.imageFileName || '';
  el('alertTitle').textContent = 'ALERT // ' + (payload.faceCount || 1) + ' WAJAH TERDETEKSI';
  el('alertMeta').textContent = formatTime(payload.timestampMs || Date.now()) + ' • CAM ' + (payload.cameraFacing === 'FRONT' ? 'DEPAN' : 'BELAKANG');
  el('alertBanner').classList.add('visible');
  el('videoFrame').classList.add('alert-ring');
  playWarningBeep();
}

function reconnectStream() {
  el('streamFallback').style.display = 'none';
  el('streamImg').src = '/stream?t=' + Date.now();
}

el('streamImg').addEventListener('error', () => {
  el('streamFallback').style.display = 'flex';
  clearTimeout(streamRetryTimer);
  streamRetryTimer = setTimeout(reconnectStream, 3000);
});
el('streamImg').addEventListener('load', () => { el('streamFallback').style.display = 'none'; });
el('retryStreamBtn').addEventListener('click', reconnectStream);
el('btnSwitchCam').addEventListener('click', () => sendControl('switch_camera'));
el('btnTorch').addEventListener('click', () => sendControl('toggle_torch'));
el('btnDetect').addEventListener('click', () => sendControl('toggle_detection'));
el('btnSnapshot').addEventListener('click', () => sendControl('manual_snapshot'));
el('btnRefreshSnaps').addEventListener('click', loadSnapshots);
el('btnFullscreen').addEventListener('click', () => {
  const s = el('vfStage');
  if (!document.fullscreenElement && s.requestFullscreen) s.requestFullscreen();
  else if (document.exitFullscreen) document.exitFullscreen();
});
el('btnAudio').addEventListener('click', () => {
  audioAlertEnabled = !audioAlertEnabled;
  el('btnAudio').dataset.touched = '1';
  el('btnAudio').textContent = 'Alarm: ' + (audioAlertEnabled ? 'ON' : 'OFF');
  el('btnAudio').classList.toggle('active', audioAlertEnabled);
  if (audioAlertEnabled) playWarningBeep();
});
document.querySelectorAll('.preset-btn').forEach((b) => {
  b.addEventListener('click', () => sendControl('set_preset', b.dataset.preset));
});
document.querySelectorAll('.filter-btn').forEach((b) => {
  b.addEventListener('click', () => {
    activeFilter = b.dataset.filter;
    document.querySelectorAll('.filter-btn').forEach((x) => x.classList.toggle('active', x === b));
    renderGallery();
  });
});
el('alertDismissBtn').addEventListener('click', () => el('alertBanner').classList.remove('visible'));
el('alertViewBtn').addEventListener('click', () => {
  if (lastAlertFile) openPreview(lastAlertFile, 'Tangkapan Peringatan Wajah');
});
el('modalCloseBtn').addEventListener('click', () => el('previewModal').classList.remove('open'));
el('previewModal').addEventListener('click', (e) => {
  if (e.target === el('previewModal')) el('previewModal').classList.remove('open');
});
el('clearAllBtn').addEventListener('click', async () => {
  if (!confirm('Hapus semua snapshot tersimpan?')) return;
  const r = await fetch('/api/snapshots/clear', {method: 'POST'});
  if (r.ok) { showToast('Semua snapshot dihapus'); loadSnapshots(); }
});
el('logoutBtn').addEventListener('click', async () => {
  await fetch('/api/logout', {method: 'POST'});
  window.location.href = '/';
});

function connectEvents() {
  const es = new EventSource('/events');
  es.addEventListener('open', () => { el('connState').textContent = 'OK'; });
  es.addEventListener('error', () => { el('connState').textContent = 'RETRY'; });
  es.addEventListener('status', (e) => {
    try { applyStatus(JSON.parse(e.data)); } catch (_) {}
  });
  es.addEventListener('face_alert', (e) => {
    try { showAlertBanner(JSON.parse(e.data)); loadSnapshots(); } catch (_) {}
  });
  es.addEventListener('snapshots_changed', () => loadSnapshots());
}

(async () => {
  try {
    const r = await fetch('/api/status');
    if (r.status === 401) { window.location.href = '/'; return; }
    if (r.ok) applyStatus(await r.json());
  } catch (_) {}
  loadSnapshots();
  connectEvents();
})();
</script>
</body>
</html>"""
}
