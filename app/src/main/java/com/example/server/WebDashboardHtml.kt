package com.example.server

object WebDashboardHtml {

    // Strictly 3 solid colors, zero gradients, zero external CDN dependencies:
    // #121212 (Hitam Arang), #F5F5F5 (Putih Bersih), #E53935 (Merah Alert)
    val loginPage: String = """<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#121212">
<title>WatchNode — Terminal Akses</title>
<style>
:root{--bg:#121212;--fg:#F5F5F5;--alert:#E53935}
*{box-sizing:border-box;margin:0;padding:0;scrollbar-width:thin;scrollbar-color:#F5F5F5 #121212}
*::-webkit-scrollbar{width:6px;height:6px}
*::-webkit-scrollbar-track{background:#121212;border-left:1px solid #F5F5F5}
*::-webkit-scrollbar-thumb{background:#F5F5F5;border-radius:0}
*::-webkit-scrollbar-thumb:hover{background:#E53935}
html,body{background:var(--bg);color:var(--fg);font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,Helvetica,Arial,sans-serif;min-height:100vh;min-height:100dvh}
body{display:flex;align-items:center;justify-content:center;padding:16px}
.mono{font-family:ui-monospace,SFMono-Regular,Menlo,Consolas,monospace}
.shell{width:100%;max-width:420px;border:1px solid var(--fg);background:var(--bg);position:relative}
.top-bar{display:flex;justify-content:space-between;align-items:center;padding:12px 14px;border-bottom:1px solid var(--fg);font-size:11px;letter-spacing:0.1em}
.brand{display:flex;align-items:center;gap:8px;font-weight:700;font-size:14px;letter-spacing:0.14em}
.dot{width:10px;height:10px;background:var(--alert);display:inline-block}
.body{padding:24px 18px}
.sub{font-size:12px;line-height:1.55;margin-bottom:18px;border-left:2px solid var(--alert);padding-left:10px}
.pin-boxes{display:grid;grid-template-columns:repeat(6,1fr);gap:6px;margin-bottom:16px;cursor:text}
.pin-box{height:52px;border:1px solid var(--fg);display:flex;align-items:center;justify-content:center;font-size:22px;font-weight:700;background:var(--bg);color:var(--fg)}
.pin-box.filled{border:2px solid var(--alert)}
.hidden-input{position:absolute;opacity:0;pointer-events:none;width:1px;height:1px}
.pad{display:grid;grid-template-columns:repeat(3,1fr);border-top:1px solid var(--fg);border-left:1px solid var(--fg);margin-bottom:16px}
.pad button{min-height:56px;background:var(--bg);color:var(--fg);border:none;border-right:1px solid var(--fg);border-bottom:1px solid var(--fg);font-size:20px;font-weight:700;cursor:pointer;-webkit-tap-highlight-color:transparent;touch-action:manipulation}
.pad button:hover,.pad button:active{background:var(--fg);color:var(--bg)}
.pad button.fn{font-size:11px;letter-spacing:0.08em}
.submit{width:100%;background:var(--fg);color:var(--bg);border:1px solid var(--fg);padding:14px;font-size:13px;font-weight:700;letter-spacing:0.14em;text-transform:uppercase;cursor:pointer;min-height:52px}
.submit:hover:not(:disabled),.submit:active:not(:disabled){background:var(--alert);color:var(--fg);border-color:var(--alert)}
.submit:disabled{opacity:0.4;cursor:not-allowed}
.err{margin-top:14px;padding:10px 12px;background:var(--alert);color:var(--fg);font-size:12px;font-weight:700;display:none;line-height:1.45;border:1px solid var(--fg)}
.foot{padding:10px 14px;border-top:1px solid var(--fg);font-size:10px;letter-spacing:0.1em;display:flex;justify-content:space-between}
@media(max-width:380px){.body{padding:18px 14px}.pin-box{height:46px;font-size:18px}.pad button{min-height:50px}}
</style>
</head>
<body>
<main class="shell">
  <div class="top-bar mono">
    <div class="brand"><span class="dot"></span><span>WATCHNODE</span></div>
    <span>AUTH // PIN</span>
  </div>
  <div class="body">
    <p class="sub">Masukkan PIN 4–6 digit dari aplikasi WatchNode untuk membuka monitor siaran langsung lokal.</p>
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
      <button type="button" class="fn" data-key="DEL">DEL</button>
    </div>
    <button id="submitBtn" class="submit mono" type="button" disabled>Masuk Monitor</button>
    <div id="errBox" class="err mono" role="alert"></div>
  </div>
  <div class="foot mono"><span>LAN PRIVAT</span><span>OFFLINE AI</span></div>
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
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#121212">
<title>WatchNode — Command Center</title>
<style>
:root{
  --bg:#121212;
  --fg:#F5F5F5;
  --alert:#E53935;
  --hdr-h:52px;
  --mob-nav-h:58px;
}
/* Custom sleek scrollbar everywhere */
*{
  box-sizing:border-box;
  margin:0;
  padding:0;
  scrollbar-width:thin;
  scrollbar-color:#F5F5F5 #121212;
}
*::-webkit-scrollbar{width:6px;height:6px}
*::-webkit-scrollbar-track{background:#121212;border-left:1px solid #F5F5F5}
*::-webkit-scrollbar-thumb{background:#F5F5F5;border-radius:0}
*::-webkit-scrollbar-thumb:hover,*::-webkit-scrollbar-thumb:active{background:#E53935}
*::-webkit-scrollbar-corner{background:#121212}

html,body{
  background:var(--bg);
  color:var(--fg);
  font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,Helvetica,Arial,sans-serif;
  min-height:100vh;
  min-height:100dvh;
  overflow-x:hidden;
}
.mono{font-family:ui-monospace,SFMono-Regular,Menlo,Consolas,monospace}

/* Top Broadcast Bar */
.topbar{
  position:sticky;
  top:0;
  z-index:40;
  height:var(--hdr-h);
  border-bottom:1px solid var(--fg);
  background:var(--bg);
  padding:0 12px;
  display:flex;
  align-items:center;
  justify-content:space-between;
  gap:8px;
}
.brand{display:flex;align-items:center;gap:8px;min-width:0}
.brand h1{font-size:14px;letter-spacing:0.16em;text-transform:uppercase;white-space:nowrap}
.live-dot{width:10px;height:10px;background:var(--alert);flex-shrink:0}
.live-dot.blink{animation:pulse 1s steps(2,start) infinite}
@keyframes pulse{to{visibility:hidden}}
.hdr-right{display:flex;align-items:center;gap:6px;font-size:11px;flex-shrink:0}
.clock{display:none}
@media(min-width:520px){.clock{display:inline}}
.badge{
  border:1px solid var(--fg);
  padding:3px 7px;
  font-size:10px;
  font-weight:700;
  letter-spacing:0.08em;
  text-transform:uppercase;
  white-space:nowrap;
  background:var(--bg);
  color:var(--fg);
}
.badge-alert{background:var(--alert);border-color:var(--alert);color:var(--fg)}
.badge-solid{background:var(--fg);border-color:var(--fg);color:var(--bg)}

/* Alert Banner */
.alert-banner{
  display:none;
  background:var(--alert);
  color:var(--fg);
  border-bottom:1px solid var(--fg);
  padding:10px 14px;
  align-items:center;
  justify-content:space-between;
  gap:10px;
  flex-wrap:wrap;
  position:sticky;
  top:var(--hdr-h);
  z-index:35;
}
.alert-banner.visible{display:flex}
.alert-text{font-weight:700;font-size:12px;letter-spacing:0.08em}
.alert-meta{font-size:11px;margin-top:2px}
.alert-actions{display:flex;gap:6px}

/* Buttons */
button,.btn{
  background:var(--bg);
  color:var(--fg);
  border:1px solid var(--fg);
  padding:8px 12px;
  font-size:11px;
  font-weight:700;
  letter-spacing:0.08em;
  text-transform:uppercase;
  cursor:pointer;
  min-height:42px;
  display:inline-flex;
  align-items:center;
  justify-content:center;
  gap:6px;
  text-decoration:none;
  -webkit-tap-highlight-color:transparent;
  touch-action:manipulation;
}
button:hover:not(:disabled),.btn:hover{background:var(--fg);color:var(--bg)}
button.active,.btn.active{background:var(--fg);color:var(--bg)}
button.danger,.btn.danger{background:var(--alert);border-color:var(--alert);color:var(--fg)}
button.danger:hover:not(:disabled){background:var(--bg);color:var(--alert);border-color:var(--alert)}
button.danger-outline{border-color:var(--alert);color:var(--alert);background:var(--bg)}
button.danger-outline:hover:not(:disabled){background:var(--alert);color:var(--fg)}
button.compact,.btn.compact{min-height:32px;padding:4px 9px;font-size:10px;letter-spacing:0.06em}
button:disabled{opacity:0.35;cursor:not-allowed}

/* Primary Responsive Workspace */
.workspace{
  display:flex;
  flex-direction:column;
  width:100%;
  padding-bottom:calc(var(--mob-nav-h) + env(safe-area-inset-bottom,0px));
}
.stage-col{
  display:flex;
  flex-direction:column;
  gap:10px;
  padding:10px;
}
.panel-col{
  display:flex;
  flex-direction:column;
  min-height:0;
  border-top:1px solid var(--fg);
  background:var(--bg);
}

/* Mobile section visibility */
@media(max-width:679px){
  .mob-hide{display:none !important}
  .panel-tabs{display:none !important}
  .stage-col{gap:10px}
  .deck-panel{display:none}
  .deck-panel.mob-open{display:flex;flex-direction:column;gap:10px}
  .panel-col{border-top:none;display:none}
  .panel-col.mob-open{display:flex}
  .tab-pane{display:none;padding:12px 10px 20px}
  .tab-pane.active{display:flex;flex-direction:column;gap:10px}
  .gallery{grid-template-columns:repeat(2,1fr)}
}

/* Mobile Sticky Bottom Tab Dock */
.mob-nav{
  position:fixed;
  bottom:0;
  left:0;
  right:0;
  z-index:45;
  height:calc(var(--mob-nav-h) + env(safe-area-inset-bottom,0px));
  padding-bottom:env(safe-area-inset-bottom,0px);
  display:grid;
  grid-template-columns:repeat(5,1fr);
  background:var(--bg);
  border-top:1px solid var(--fg);
}
.mob-nav button{
  border:none;
  border-right:1px solid var(--fg);
  min-height:var(--mob-nav-h);
  font-size:9px;
  letter-spacing:0.06em;
  flex-direction:column;
  padding:4px 2px;
  position:relative;
}
.mob-nav button:last-child{border-right:none}
.mob-nav button.active{background:var(--bg);color:var(--fg)}
.mob-nav button.active::before{
  content:'';
  position:absolute;
  top:0;left:0;right:0;
  height:3px;
  background:var(--alert);
}
@media(min-width:680px){
  .mob-nav{display:none}
  .workspace{padding-bottom:0}
  .deck-panel{display:flex !important;flex-direction:column;gap:10px}
  .panel-tabs{display:grid;grid-template-columns:repeat(4,1fr);border-bottom:1px solid var(--fg);flex-shrink:0}
  .panel-tabs button{border:none;border-right:1px solid var(--fg);min-height:42px;font-size:10px;padding:6px 4px}
  .panel-tabs button:last-child{border-right:none}
  .panel-tabs button.active{background:var(--fg);color:var(--bg)}
  .panel-body{overflow-y:auto;padding:12px;flex:1;min-height:0}
  .tab-pane{display:none;flex-direction:column;gap:10px}
  .tab-pane.active{display:flex}
}

/* Tablet layout: 2-column scrollable deck */
@media(min-width:680px) and (max-width:1099px){
  .stage-col{padding:14px}
  .panel-col{min-height:420px}
  .gallery{grid-template-columns:repeat(3,1fr)}
}

/* Desktop workstation: locked 100vh with independently scrollable side panel */
@media(min-width:1100px){
  html,body{height:100vh;overflow:hidden}
  .workspace{
    height:calc(100vh - var(--hdr-h));
    display:grid;
    grid-template-columns:minmax(0,1.55fr) minmax(390px,0.95fr);
    overflow:hidden;
  }
  .stage-col{
    height:100%;
    overflow-y:auto;
    padding:14px 16px;
    border-right:1px solid var(--fg);
  }
  .panel-col{
    height:100%;
    border-top:none;
    overflow:hidden;
  }
  .gallery{grid-template-columns:repeat(2,1fr)}
}

@media(min-width:1480px){
  .gallery{grid-template-columns:repeat(3,1fr)}
}

/* Viewfinder */
.vf-wrap{border:1px solid var(--fg);background:var(--bg);display:flex;flex-direction:column}
.vf-wrap.alert-ring{border:2px solid var(--alert)}
.vf-bar{
  display:flex;
  justify-content:space-between;
  align-items:center;
  gap:8px;
  padding:7px 10px;
  border-bottom:1px solid var(--fg);
  font-size:10px;
  letter-spacing:0.08em;
  flex-wrap:wrap;
}
.vf-bar-group{display:flex;align-items:center;gap:6px;flex-wrap:wrap}
.vf-stage{
  position:relative;
  width:100%;
  aspect-ratio:16/10;
  max-height:56vh;
  display:flex;
  align-items:center;
  justify-content:center;
  overflow:hidden;
  background:var(--bg);
}
@media(min-width:1100px){.vf-stage{max-height:54vh}}
.vf-stage img{width:100%;height:100%;object-fit:contain;display:block}
.reticle{position:absolute;width:20px;height:20px;pointer-events:none;border-color:var(--fg);border-style:solid;border-width:0}
.vf-wrap.alert-ring .reticle{border-color:var(--alert)}
.r-tl{top:10px;left:10px;border-top-width:2px;border-left-width:2px}
.r-tr{top:10px;right:10px;border-top-width:2px;border-right-width:2px}
.r-bl{bottom:10px;left:10px;border-bottom-width:2px;border-left-width:2px}
.r-br{bottom:10px;right:10px;border-bottom-width:2px;border-right-width:2px}
.vf-trusted{
  position:absolute;
  top:10px;
  left:50%;
  transform:translateX(-50%);
  background:var(--fg);
  color:var(--bg);
  border:1px solid var(--bg);
  padding:3px 9px;
  font-size:10px;
  font-weight:700;
  letter-spacing:0.1em;
  display:none;
  white-space:nowrap;
}
.vf-trusted.visible{display:block}
.stream-fallback{
  position:absolute;
  inset:0;
  display:none;
  align-items:center;
  justify-content:center;
  flex-direction:column;
  gap:12px;
  background:var(--bg);
  padding:20px;
  text-align:center;
}

/* Telemetry & Motion Meter */
.matrix{
  display:grid;
  grid-template-columns:repeat(2,1fr);
  border-top:1px solid var(--fg);
  border-left:1px solid var(--fg);
}
@media(min-width:520px){.matrix{grid-template-columns:repeat(4,1fr)}}
.cell{border-right:1px solid var(--fg);border-bottom:1px solid var(--fg);padding:8px 10px}
.cell-label{font-size:9px;text-transform:uppercase;letter-spacing:0.08em;margin-bottom:3px;opacity:0.7}
.cell-val{font-size:12px;font-weight:700;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.meter-bar{border:1px solid var(--fg);padding:8px 10px;display:flex;align-items:center;gap:10px}
.meter-segs{flex:1;display:grid;grid-template-columns:repeat(12,1fr);gap:3px}
.meter-seg{height:8px;border:1px solid var(--fg);background:var(--bg)}
.meter-seg.on{background:var(--fg)}
.meter-seg.alert{background:var(--alert);border-color:var(--alert)}

/* Control Deck */
.sec-head{
  display:flex;
  align-items:center;
  justify-content:space-between;
  gap:8px;
  padding-bottom:6px;
  border-bottom:1px solid var(--fg);
}
.sec-head h2{font-size:11px;letter-spacing:0.12em;text-transform:uppercase}
.sec-idx{color:var(--alert);margin-right:6px}
.deck{
  display:grid;
  grid-template-columns:repeat(2,1fr);
  border-top:1px solid var(--fg);
  border-left:1px solid var(--fg);
}
@media(min-width:560px){.deck{grid-template-columns:repeat(5,1fr)}}
.deck button{
  border:none;
  border-right:1px solid var(--fg);
  border-bottom:1px solid var(--fg);
  min-height:46px;
  font-size:10px;
  padding:6px 4px;
}
.seg{display:grid;border:1px solid var(--fg)}
.seg-3{grid-template-columns:repeat(3,1fr)}
.seg-4{grid-template-columns:repeat(4,1fr)}
.seg button{border:none;border-right:1px solid var(--fg);min-height:38px;font-size:10px;padding:4px}
.seg button:last-child{border-right:none}

/* Shortcuts hint strip on desktop */
.shortcuts{display:none;font-size:9px;letter-spacing:0.08em;opacity:0.75;gap:12px;flex-wrap:wrap;padding-top:2px}
@media(min-width:1100px){.shortcuts{display:flex}}
.kbd{border:1px solid var(--fg);padding:1px 4px;margin-right:4px}

/* Gallery */
.gallery{display:grid;gap:8px}
.snap-card{border:1px solid var(--fg);background:var(--bg);display:flex;flex-direction:column}
.snap-card.alert-card{border-color:var(--alert)}
.snap-img-wrap{position:relative;border-bottom:1px solid var(--fg);background:var(--bg)}
.snap-card img{width:100%;aspect-ratio:4/3;object-fit:cover;cursor:pointer;display:block}
.snap-idx{position:absolute;top:0;left:0;background:var(--bg);color:var(--fg);border-right:1px solid var(--fg);border-bottom:1px solid var(--fg);padding:2px 5px;font-size:9px;font-weight:700}
.snap-card.alert-card .snap-idx{background:var(--alert);border-color:var(--alert)}
.snap-meta{padding:8px;display:flex;flex-direction:column;gap:6px}
.snap-top{display:flex;justify-content:space-between;align-items:center;font-size:10px;gap:4px}
.snap-time{font-size:11px;font-weight:700}
.snap-btns{display:grid;grid-template-columns:1fr 1fr;gap:4px}
.snap-btns button,.snap-btns a{min-height:32px;padding:4px;font-size:9px}

/* Trusted Faces List */
.face-list{display:flex;flex-direction:column;gap:8px}
.face-row{
  display:flex;
  align-items:center;
  gap:10px;
  border:1px solid var(--fg);
  padding:8px;
}
.face-row.disabled{opacity:0.5}
.face-thumb{width:54px;height:54px;object-fit:cover;border:1px solid var(--fg);flex-shrink:0;background:var(--bg)}
.face-info{flex:1;min-width:0}
.face-name{font-size:13px;font-weight:700;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.face-sub{font-size:10px;opacity:0.7;margin-top:2px}
.face-actions{display:flex;gap:4px;flex-shrink:0}
.note-box{border:1px solid var(--fg);border-left:3px solid var(--alert);padding:9px 10px;font-size:11px;line-height:1.45}

/* Interactive 3x3 ROI Zone Grid */
.roi-grid{
  display:grid;
  grid-template-columns:repeat(3,1fr);
  gap:4px;
  max-width:340px;
  width:100%;
  margin:0 auto;
}
.roi-cell{
  aspect-ratio:4/3;
  border:1px solid var(--fg);
  background:var(--bg);
  color:var(--fg);
  font-size:11px;
  font-weight:700;
  flex-direction:column;
  gap:3px;
}
.roi-cell.on{background:var(--alert);border-color:var(--alert);color:var(--fg)}
.roi-actions{display:grid;grid-template-columns:repeat(3,1fr);gap:6px}

/* Activity Log Feed */
.log-list{display:flex;flex-direction:column;border:1px solid var(--fg)}
.log-item{
  padding:7px 9px;
  border-bottom:1px solid var(--fg);
  font-size:11px;
  line-height:1.4;
  display:flex;
  gap:8px;
}
.log-item:last-child{border-bottom:none}
.log-item.alert-log{border-left:3px solid var(--alert)}
.log-ts{font-size:10px;opacity:0.7;flex-shrink:0}

.empty{border:1px solid var(--fg);padding:24px 16px;text-align:center;font-size:11px;line-height:1.5;opacity:0.8;grid-column:1/-1}

/* Modal */
.modal{
  position:fixed;
  inset:0;
  background:#121212;
  display:none;
  align-items:center;
  justify-content:center;
  padding:14px;
  z-index:60;
}
.modal.open{display:flex}
.modal-box{border:1px solid var(--fg);background:var(--bg);max-width:960px;width:100%;max-height:94vh;display:flex;flex-direction:column}
.modal-head{padding:10px 12px;border-bottom:1px solid var(--fg);display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap}
.modal-body{padding:12px;display:flex;justify-content:center;overflow:auto;flex:1}
.modal-body img{max-width:100%;max-height:76vh;object-fit:contain}

/* Toast */
.toast{
  position:fixed;
  bottom:calc(var(--mob-nav-h) + 12px + env(safe-area-inset-bottom,0px));
  right:14px;
  background:var(--fg);
  color:var(--bg);
  border:1px solid var(--bg);
  padding:10px 14px;
  font-size:11px;
  font-weight:700;
  letter-spacing:0.06em;
  display:none;
  z-index:70;
  max-width:calc(100vw - 28px);
}
@media(min-width:680px){.toast{bottom:16px}}
.toast.visible{display:block}
</style>
</head>
<body>
<header class="topbar">
  <div class="brand">
    <span id="liveDot" class="live-dot blink" aria-hidden="true"></span>
    <h1>WatchNode</h1>
    <span id="statusBadge" class="badge badge-alert mono">LIVE</span>
    <span id="armedBadge" class="badge mono">ARMED</span>
  </div>
  <div class="hdr-right mono">
    <span id="clockNow" class="clock">--:--:--</span>
    <span id="clientCount" class="badge">1C</span>
    <span id="connState" class="badge">OK</span>
    <button id="logoutBtn" class="compact" type="button">Keluar</button>
  </div>
</header>

<div id="alertBanner" class="alert-banner" role="alert">
  <div>
    <div id="alertTitle" class="alert-text mono">ALERT // WAJAH ASING TERDETEKSI</div>
    <div id="alertMeta" class="alert-meta mono"></div>
  </div>
  <div class="alert-actions">
    <button id="alertViewBtn" class="compact" type="button">Lihat</button>
    <button id="alertSirenBtn" class="compact danger" type="button">Sirine</button>
    <button id="alertDismissBtn" class="compact" type="button">Tutup</button>
  </div>
</div>

<div class="workspace">
  <!-- LEFT / PRIMARY STAGE -->
  <section id="stageCol" class="stage-col">
    <div id="videoFrame" class="vf-wrap">
      <div class="vf-bar mono">
        <div class="vf-bar-group">
          <span id="streamOverlay">REC // CAM BELAKANG</span>
          <span id="sirenTag" class="badge badge-alert" style="display:none">SIRINE ON</span>
        </div>
        <span id="streamSpec">720P • 0 FPS</span>
      </div>
      <div id="vfStage" class="vf-stage">
        <img id="streamImg" src="/stream" alt="Live stream kamera WatchNode">
        <span class="reticle r-tl"></span><span class="reticle r-tr"></span>
        <span class="reticle r-bl"></span><span class="reticle r-br"></span>
        <div id="trustedOverlay" class="vf-trusted mono"></div>
        <div id="streamFallback" class="stream-fallback">
          <div class="mono" style="font-size:12px">SIARAN TERPUTUS SEMENTARA</div>
          <button id="retryStreamBtn" type="button">Sambungkan Ulang</button>
        </div>
      </div>
    </div>

    <!-- Live Motion Meter -->
    <div class="meter-bar mono">
      <span style="font-size:10px;font-weight:700;letter-spacing:0.08em;white-space:nowrap">GERAK</span>
      <div id="motionMeter" class="meter-segs" aria-label="Level gerakan"></div>
      <span id="motionPctLabel" style="font-size:11px;font-weight:700;min-width:36px;text-align:right">0%</span>
    </div>

    <!-- Hardware Telemetry Matrix -->
    <div class="matrix mono">
      <div class="cell"><div class="cell-label">Resolusi</div><div id="metricRes" class="cell-val">—</div></div>
      <div class="cell"><div class="cell-label">AI Wajah</div><div id="metricDetect" class="cell-val">—</div></div>
      <div class="cell"><div class="cell-label">Whitelist</div><div id="metricWhitelist" class="cell-val">—</div></div>
      <div class="cell"><div class="cell-label">Baterai HP</div><div id="metricBattery" class="cell-val">—</div></div>
    </div>

    <!-- Controls & Presets (toggled on mobile via KONTROL tab, always visible on tablet/desktop) -->
    <div id="deckPanel" class="deck-panel">
      <div class="sec-head">
        <h2 class="mono"><span class="sec-idx">01</span>Deck Kontrol</h2>
        <button id="btnRefreshSnaps" class="compact" type="button">Sync</button>
      </div>
      <div class="deck mono">
        <button id="btnSwitchCam" type="button">Kamera</button>
        <button id="btnTorch" type="button">Senter: OFF</button>
        <button id="btnDetect" type="button">Wajah: ON</button>
        <button id="btnWhitelist" type="button">Whitelist: ON</button>
        <button id="btnMotion" type="button">Gerak: OFF</button>
        <button id="btnWatermark" type="button">HUD: ON</button>
        <button id="btnSnapshot" type="button">Snapshot</button>
        <button id="btnAudio" type="button">Beep Web: OFF</button>
        <button id="btnFullscreen" type="button">Fullscreen</button>
        <button id="btnSiren" class="danger-outline" type="button">Sirine HP</button>
      </div>
      <div class="seg seg-3 mono">
        <button class="preset-btn" data-preset="LOW_480P" type="button">480P Hemat</button>
        <button class="preset-btn" data-preset="MEDIUM_720P" type="button">720P Standar</button>
        <button class="preset-btn" data-preset="HIGH_1080P" type="button">1080P Tajam</button>
      </div>
      <div class="shortcuts mono">
        <span><span class="kbd">S</span>Snapshot</span>
        <span><span class="kbd">C</span>Ganti Kamera</span>
        <span><span class="kbd">F</span>Fullscreen</span>
        <span><span class="kbd">M</span>Gerak On/Off</span>
        <span><span class="kbd">Esc</span>Tutup Modal</span>
      </div>
    </div>
  </section>

  <!-- RIGHT / WORKSTATION PANELS -->
  <aside id="panelCol" class="panel-col">
    <nav class="panel-tabs mono" aria-label="Panel WatchNode">
      <button class="tab-btn active" data-tab="ARSIP" type="button">Arsip (<span id="tabSnapCount">0</span>)</button>
      <button class="tab-btn" data-tab="WAJAH" type="button">Wajah (<span id="tabFaceCount">0</span>)</button>
      <button class="tab-btn" data-tab="ZONA" type="button">Zona ROI</button>
      <button class="tab-btn" data-tab="LOG" type="button">Log (<span id="tabLogCount">0</span>)</button>
    </nav>
    <div class="panel-body">
      <!-- ARSIP TAB -->
      <div id="pane-ARSIP" class="tab-pane active">
        <div class="sec-head">
          <h2 class="mono"><span class="sec-idx">02</span>Arsip Snapshot (<span id="snapCount">0</span>)</h2>
          <button id="clearAllBtn" class="compact danger" type="button">Hapus Semua</button>
        </div>
        <div class="seg seg-4 mono" id="filterBar">
          <button class="filter-btn active" data-filter="ALL" type="button">Semua</button>
          <button class="filter-btn" data-filter="FACE" type="button">Asing</button>
          <button class="filter-btn" data-filter="MOTION" type="button">Gerakan</button>
          <button class="filter-btn" data-filter="MANUAL" type="button">Manual</button>
        </div>
        <div id="gallery" class="gallery"></div>
      </div>

      <!-- WAJAH WHITELIST TAB -->
      <div id="pane-WAJAH" class="tab-pane">
        <div class="sec-head">
          <h2 class="mono"><span class="sec-idx">03</span>Wajah Dikenal (<span id="faceCount">0</span>)</h2>
          <button id="btnRefreshFaces" class="compact" type="button">Muat Ulang</button>
        </div>
        <div class="note-box mono">
          Wajah aktif di sini akan diabaikan oleh alarm dan snapshot otomatis. Daftarkan wajah baru langsung dari tab Pengaturan di aplikasi HP (via Galeri atau Kamera Live).
        </div>
        <div id="faceList" class="face-list"></div>
      </div>

      <!-- ZONA ROI 3x3 & MOTION TAB -->
      <div id="pane-ZONA" class="tab-pane">
        <div class="sec-head">
          <h2 class="mono"><span class="sec-idx">04</span>Zona Aktif ROI 3×3</h2>
          <span id="zoneActiveCount" class="badge mono">9/9</span>
        </div>
        <div class="note-box mono">
          Pilih petak area yang ingin dipantau sensor gerakan. Area hitam tidak memicu alert gerakan (berguna untuk mengabaikan kipas, pohon, atau jalan raya).
        </div>
        <div id="roiGrid" class="roi-grid mono"></div>
        <div class="roi-actions mono">
          <button id="btnZoneAll" type="button" class="compact">Semua</button>
          <button id="btnZoneCenter" type="button" class="compact">Tengah</button>
          <button id="btnZoneBottom" type="button" class="compact">Bawah</button>
        </div>
        <button id="btnSaveZone" type="button" class="active mono">Simpan Zona Aktif</button>

        <div class="sec-head" style="margin-top:6px">
          <h2 class="mono"><span class="sec-idx">05</span>Sensitivitas Gerakan</h2>
        </div>
        <div class="seg seg-3 mono" id="sensBar">
          <button class="sens-btn" data-sens="LOW" type="button">Rendah</button>
          <button class="sens-btn" data-sens="MEDIUM" type="button">Sedang</button>
          <button class="sens-btn" data-sens="HIGH" type="button">Tinggi</button>
        </div>
      </div>

      <!-- LIVE LOG FEED TAB -->
      <div id="pane-LOG" class="tab-pane">
        <div class="sec-head">
          <h2 class="mono"><span class="sec-idx">06</span>Aktivitas Langsung</h2>
          <button id="btnClearLog" class="compact" type="button">Bersihkan</button>
        </div>
        <div id="logList" class="log-list mono"></div>
      </div>
    </div>
  </aside>
</div>

<!-- Mobile Bottom Dock -->
<nav class="mob-nav mono" aria-label="Navigasi Mobile">
  <button class="mob-btn active" data-mob="LIVE" type="button">Live</button>
  <button class="mob-btn" data-mob="KONTROL" type="button">Kontrol</button>
  <button class="mob-btn" data-mob="ARSIP" type="button">Arsip</button>
  <button class="mob-btn" data-mob="WAJAH" type="button">Wajah</button>
  <button class="mob-btn" data-mob="ZONA" type="button">Zona</button>
</nav>

<div id="previewModal" class="modal" role="dialog" aria-modal="true">
  <div class="modal-box">
    <div class="modal-head">
      <span id="modalTitle" class="mono" style="font-size:12px">SNAPSHOT</span>
      <div style="display:flex;gap:6px">
        <a id="modalDownload" class="btn compact" href="#" download>Unduh</a>
        <button id="modalCloseBtn" class="compact" type="button">Tutup</button>
      </div>
    </div>
    <div class="modal-body">
      <img id="modalImg" src="" alt="Foto snapshot WatchNode">
    </div>
  </div>
</div>

<div id="toast" class="toast mono"></div>

<script>
const ZONE_LABELS = ['TL','TC','TR','ML','MC','MR','BL','BC','BR'];
const ALL_ZONES_MASK = 511;

let allSnapshots = [];
let allFaces = [];
let activityLogs = [];
let activeFilter = 'ALL';
let activeTab = 'ARSIP';
let activeMob = 'LIVE';
let audioAlertEnabled = false;
let lastAlertFile = '';
let draftZoneMask = ALL_ZONES_MASK;
let zoneDirty = false;
let latestMotionThreshold = 8;
let streamRetryTimer = null;
let sirenActive = false;

const el = (id) => document.getElementById(id);

// Build motion meter segments once
(() => {
  const meter = el('motionMeter');
  for (let i = 0; i < 12; i++) {
    const seg = document.createElement('div');
    seg.className = 'meter-seg';
    meter.appendChild(seg);
  }
})();

// Build 3x3 ROI grid once
(() => {
  const grid = el('roiGrid');
  for (let i = 0; i < 9; i++) {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'roi-cell';
    btn.dataset.bit = String(i);
    btn.textContent = ZONE_LABELS[i];
    btn.addEventListener('click', () => {
      const next = draftZoneMask ^ (1 << i);
      if (next === 0) {
        showToast('Minimal 1 zona harus aktif');
        return;
      }
      draftZoneMask = next;
      zoneDirty = true;
      renderRoiGrid();
    });
    grid.appendChild(btn);
  }
})();

setInterval(() => {
  el('clockNow').textContent = new Date().toLocaleTimeString('id-ID', {hour12:false});
}, 1000);

function showToast(msg) {
  const t = el('toast');
  t.textContent = String(msg).toUpperCase();
  t.classList.add('visible');
  clearTimeout(showToast._timer);
  showToast._timer = setTimeout(() => t.classList.remove('visible'), 2500);
}

function addLog(message, isAlert = false, ts = Date.now()) {
  activityLogs.unshift({ ts, message: String(message), isAlert });
  if (activityLogs.length > 100) activityLogs.length = 100;
  renderLogs();
}

function renderLogs() {
  el('tabLogCount').textContent = String(activityLogs.length);
  const box = el('logList');
  box.replaceChildren();
  if (activityLogs.length === 0) {
    const empty = document.createElement('div');
    empty.className = 'empty';
    empty.textContent = 'BELUM ADA AKTIVITAS TERCATAT';
    box.appendChild(empty);
    return;
  }
  activityLogs.forEach((item) => {
    const row = document.createElement('div');
    row.className = 'log-item' + (item.isAlert ? ' alert-log' : '');
    const ts = document.createElement('span');
    ts.className = 'log-ts';
    ts.textContent = new Date(item.ts).toLocaleTimeString('id-ID', {hour12:false});
    const txt = document.createElement('span');
    txt.textContent = item.message;
    row.appendChild(ts);
    row.appendChild(txt);
    box.appendChild(row);
  });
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
      osc.frequency.value = 920;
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

function renderMotionMeter(pct, thresholdPct) {
  const segs = el('motionMeter').children;
  const clamped = Math.max(0, Math.min(100, Number(pct) || 0));
  const lit = Math.round((clamped / 35) * 12);
  const isAlert = clamped >= thresholdPct && clamped > 0;
  for (let i = 0; i < segs.length; i++) {
    segs[i].classList.remove('on', 'alert');
    if (i < lit) segs[i].classList.add(isAlert ? 'alert' : 'on');
  }
  el('motionPctLabel').textContent = clamped + '%';
  el('motionPctLabel').style.color = isAlert ? '#E53935' : '#F5F5F5';
}

function renderRoiGrid() {
  let count = 0;
  const cells = el('roiGrid').children;
  for (let i = 0; i < 9; i++) {
    const on = (draftZoneMask & (1 << i)) !== 0;
    if (on) count++;
    cells[i].classList.toggle('on', on);
  }
  el('zoneActiveCount').textContent = count + '/9';
  el('btnSaveZone').textContent = zoneDirty ? 'Simpan Zona Aktif *' : 'Zona Tersimpan';
}

function applyStatus(s) {
  el('clientCount').textContent = (s.connectedClients || 0) + 'C';
  el('metricRes').textContent = (s.resolutionLabel || '-') + ' / ' + (s.actualFps || 0) + ' FPS';
  el('streamSpec').textContent = (s.resolutionLabel || '-') + ' • ' + (s.actualFps || 0) + ' FPS';
  el('metricDetect').textContent = s.detectionEnabled
    ? ((s.lastFaceCount || 0) > 0 ? s.lastFaceCount + ' ASING' : 'AKTIF')
    : 'JEDA';
  el('metricWhitelist').textContent = s.whitelistEnabled ? 'AKTIF' : 'OFF';
  el('metricBattery').textContent = (s.batteryPct >= 0 ? s.batteryPct + '%' : '-') + (s.isCharging ? ' +' : '');
  el('streamOverlay').textContent = 'REC // CAM ' + (s.cameraFacing === 'FRONT' ? 'DEPAN' : 'BELAKANG');

  const armed = s.isArmedNow !== false;
  el('armedBadge').textContent = armed ? 'ARMED' : 'QUIET';
  el('armedBadge').className = armed ? 'badge mono' : 'badge badge-solid mono';

  const trustedName = (s.recognizedTrustedName || '').trim();
  const trustedEl = el('trustedOverlay');
  if (trustedName && s.detectionEnabled) {
    trustedEl.textContent = 'DIKENAL: ' + trustedName.toUpperCase();
    trustedEl.classList.add('visible');
  } else {
    trustedEl.classList.remove('visible');
  }

  latestMotionThreshold = s.motionSensitivity === 'LOW' ? 14 : (s.motionSensitivity === 'HIGH' ? 4 : 8);
  renderMotionMeter(s.motionEnabled ? (s.motionPercent || 0) : 0, latestMotionThreshold);

  const btnTorch = el('btnTorch');
  btnTorch.textContent = 'Senter: ' + (s.torchEnabled ? 'ON' : 'OFF');
  btnTorch.classList.toggle('active', Boolean(s.torchEnabled));
  btnTorch.disabled = !s.hasTorch;

  const btnDetect = el('btnDetect');
  btnDetect.textContent = 'Wajah: ' + (s.detectionEnabled ? 'ON' : 'OFF');
  btnDetect.classList.toggle('active', Boolean(s.detectionEnabled));

  const btnWL = el('btnWhitelist');
  btnWL.textContent = 'Whitelist: ' + (s.whitelistEnabled ? 'ON' : 'OFF');
  btnWL.classList.toggle('active', Boolean(s.whitelistEnabled));

  const btnMot = el('btnMotion');
  btnMot.textContent = 'Gerak: ' + (s.motionEnabled ? 'ON' : 'OFF');
  btnMot.classList.toggle('active', Boolean(s.motionEnabled));

  const btnWm = el('btnWatermark');
  btnWm.textContent = 'HUD: ' + (s.watermarkEnabled !== false ? 'ON' : 'OFF');
  btnWm.classList.toggle('active', s.watermarkEnabled !== false);

  sirenActive = Boolean(s.sirenPlaying);
  const btnSiren = el('btnSiren');
  btnSiren.textContent = sirenActive ? 'MATIKAN SIRINE' : 'Sirine HP';
  btnSiren.className = sirenActive ? 'danger' : 'danger-outline';
  el('sirenTag').style.display = sirenActive ? 'inline-block' : 'none';

  if (typeof s.autoAudioAlertWeb === 'boolean' && el('btnAudio').dataset.touched !== '1') {
    audioAlertEnabled = s.autoAudioAlertWeb;
    el('btnAudio').textContent = 'Beep Web: ' + (audioAlertEnabled ? 'ON' : 'OFF');
    el('btnAudio').classList.toggle('active', audioAlertEnabled);
  }

  document.querySelectorAll('.preset-btn').forEach((b) => {
    b.classList.toggle('active', b.dataset.preset === s.resolutionId);
  });
  document.querySelectorAll('.sens-btn').forEach((b) => {
    b.classList.toggle('active', b.dataset.sens === s.motionSensitivity);
  });

  if (!zoneDirty && typeof s.zoneMask === 'number' && s.zoneMask > 0) {
    draftZoneMask = s.zoneMask;
    renderRoiGrid();
  }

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
      body: JSON.stringify({action, value: value !== undefined ? String(value) : ''})
    });
    if (res.status === 401) { window.location.href = '/'; return; }
    const data = await res.json().catch(() => ({}));
    if (data.status) applyStatus(data.status);
    if (data.message) showToast(data.message);
    if (action === 'manual_snapshot') loadSnapshots();
    if (action === 'set_zone_mask' && data.ok) {
      zoneDirty = false;
      renderRoiGrid();
    }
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
    if (activeFilter === 'MOTION') return it.triggerType === 'MOTION_AUTO';
    if (activeFilter === 'MANUAL') return it.faceCount === 0 && it.triggerType !== 'MOTION_AUTO';
    return true;
  });
  el('snapCount').textContent = String(allSnapshots.length);
  el('tabSnapCount').textContent = String(allSnapshots.length);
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
    const isMotion = item.triggerType === 'MOTION_AUTO';
    const isAlert = isFace || isMotion;
    const card = document.createElement('article');
    card.className = 'snap-card' + (isAlert ? ' alert-card' : '');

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
    tag.className = isAlert ? 'badge badge-alert' : 'badge';
    tag.style.padding = '2px 5px';
    tag.textContent = isFace ? (item.faceCount + ' ASING') : (isMotion ? 'GERAKAN' : 'MANUAL');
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

function renderFaces() {
  el('faceCount').textContent = String(allFaces.length);
  el('tabFaceCount').textContent = String(allFaces.length);
  const box = el('faceList');
  box.replaceChildren();
  if (allFaces.length === 0) {
    const empty = document.createElement('div');
    empty.className = 'empty mono';
    empty.textContent = 'BELUM ADA WAJAH TERDAFTAR. TAMBAHKAN DARI PENGATURAN APLIKASI HP.';
    box.appendChild(empty);
    return;
  }
  allFaces.forEach((f) => {
    const row = document.createElement('div');
    row.className = 'face-row' + (f.enabled ? '' : ' disabled');

    const img = document.createElement('img');
    img.className = 'face-thumb';
    img.src = '/api/faces/file?name=' + encodeURIComponent(f.thumbnailFileName);
    img.alt = 'Foto ' + f.name;

    const info = document.createElement('div');
    info.className = 'face-info mono';
    const name = document.createElement('div');
    name.className = 'face-name';
    name.textContent = f.name;
    const sub = document.createElement('div');
    sub.className = 'face-sub';
    sub.textContent = (f.enabled ? 'AKTIF (DIABAIKAN)' : 'NONAKTIF') + ' • ' + formatTime(f.createdAtMs);
    info.appendChild(name);
    info.appendChild(sub);

    const actions = document.createElement('div');
    actions.className = 'face-actions mono';
    const tgl = document.createElement('button');
    tgl.type = 'button';
    tgl.className = 'compact' + (f.enabled ? ' active' : '');
    tgl.textContent = f.enabled ? 'ON' : 'OFF';
    tgl.addEventListener('click', async () => {
      const r = await fetch('/api/faces/toggle', {
        method: 'POST',
        headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({id: f.id, enabled: !f.enabled})
      });
      if (r.ok) { showToast(f.name + (!f.enabled ? ' aktif' : ' dijeda')); loadFaces(); }
    });
    const del = document.createElement('button');
    del.type = 'button';
    del.className = 'compact danger';
    del.textContent = 'Hapus';
    del.addEventListener('click', async () => {
      if (!confirm('Hapus wajah "' + f.name + '" dari whitelist?')) return;
      const r = await fetch('/api/faces?id=' + encodeURIComponent(f.id), {method: 'DELETE'});
      if (r.ok) { showToast('Wajah dihapus'); loadFaces(); }
    });
    actions.appendChild(tgl);
    actions.appendChild(del);

    row.appendChild(img);
    row.appendChild(info);
    row.appendChild(actions);
    box.appendChild(row);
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

async function loadFaces() {
  try {
    const res = await fetch('/api/faces');
    if (res.status === 401) { window.location.href = '/'; return; }
    const data = await res.json();
    allFaces = data.items || [];
    renderFaces();
  } catch (_) {}
}

function showAlertBanner(payload, isMotion) {
  lastAlertFile = payload.imageFileName || '';
  if (isMotion) {
    el('alertTitle').textContent = 'ALERT // GERAKAN TERDETEKSI (' + (payload.motionPct || 0) + '%)';
    addLog('ALERT GERAKAN ' + (payload.motionPct || 0) + '% pada CAM ' + (payload.cameraFacing === 'FRONT' ? 'DEPAN' : 'BELAKANG'), true, payload.timestampMs);
  } else {
    el('alertTitle').textContent = 'ALERT // ' + (payload.faceCount || 1) + ' WAJAH ASING TERDETEKSI';
    addLog('ALERT WAJAH ASING (' + (payload.faceCount || 1) + ') pada CAM ' + (payload.cameraFacing === 'FRONT' ? 'DEPAN' : 'BELAKANG'), true, payload.timestampMs);
  }
  el('alertMeta').textContent = formatTime(payload.timestampMs || Date.now()) + ' • CAM ' + (payload.cameraFacing === 'FRONT' ? 'DEPAN' : 'BELAKANG');
  el('alertBanner').classList.add('visible');
  el('videoFrame').classList.add('alert-ring');
  playWarningBeep();
}

function selectDesktopTab(tab) {
  activeTab = tab;
  document.querySelectorAll('.tab-btn').forEach((b) => b.classList.toggle('active', b.dataset.tab === tab));
  document.querySelectorAll('.tab-pane').forEach((p) => p.classList.toggle('active', p.id === 'pane-' + tab));
}

function selectMobileMode(mode) {
  activeMob = mode;
  document.querySelectorAll('.mob-btn').forEach((b) => b.classList.toggle('active', b.dataset.mob === mode));
  const stage = el('stageCol');
  const deck = el('deckPanel');
  const panel = el('panelCol');

  if (mode === 'LIVE') {
    stage.classList.remove('mob-hide');
    deck.classList.remove('mob-open');
    panel.classList.remove('mob-open');
  } else if (mode === 'KONTROL') {
    stage.classList.remove('mob-hide');
    deck.classList.add('mob-open');
    panel.classList.remove('mob-open');
  } else {
    stage.classList.add('mob-hide');
    deck.classList.remove('mob-open');
    panel.classList.add('mob-open');
    selectDesktopTab(mode);
  }
}

function reconnectStream() {
  el('streamFallback').style.display = 'none';
  el('streamImg').src = '/stream?t=' + Date.now();
}

function toggleFullscreen() {
  const s = el('vfStage');
  if (!document.fullscreenElement && s.requestFullscreen) s.requestFullscreen();
  else if (document.exitFullscreen) document.exitFullscreen();
}

// Event bindings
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
el('btnWhitelist').addEventListener('click', () => sendControl('toggle_whitelist'));
el('btnMotion').addEventListener('click', () => sendControl('toggle_motion'));
el('btnWatermark').addEventListener('click', () => sendControl('toggle_watermark'));
el('btnSnapshot').addEventListener('click', () => sendControl('manual_snapshot'));
el('btnSiren').addEventListener('click', () => sendControl('toggle_siren'));
el('alertSirenBtn').addEventListener('click', () => sendControl('toggle_siren'));
el('btnRefreshSnaps').addEventListener('click', () => { loadSnapshots(); loadFaces(); showToast('Data disinkronkan'); });
el('btnRefreshFaces').addEventListener('click', loadFaces);
el('btnClearLog').addEventListener('click', () => { activityLogs = []; renderLogs(); });
el('btnFullscreen').addEventListener('click', toggleFullscreen);
el('btnAudio').addEventListener('click', () => {
  audioAlertEnabled = !audioAlertEnabled;
  el('btnAudio').dataset.touched = '1';
  el('btnAudio').textContent = 'Beep Web: ' + (audioAlertEnabled ? 'ON' : 'OFF');
  el('btnAudio').classList.toggle('active', audioAlertEnabled);
  if (audioAlertEnabled) playWarningBeep();
});
document.querySelectorAll('.preset-btn').forEach((b) => {
  b.addEventListener('click', () => sendControl('set_preset', b.dataset.preset));
});
document.querySelectorAll('.sens-btn').forEach((b) => {
  b.addEventListener('click', () => sendControl('set_motion_sensitivity', b.dataset.sens));
});
document.querySelectorAll('.filter-btn').forEach((b) => {
  b.addEventListener('click', () => {
    activeFilter = b.dataset.filter;
    document.querySelectorAll('.filter-btn').forEach((x) => x.classList.toggle('active', x === b));
    renderGallery();
  });
});
document.querySelectorAll('.tab-btn').forEach((b) => {
  b.addEventListener('click', () => selectDesktopTab(b.dataset.tab));
});
document.querySelectorAll('.mob-btn').forEach((b) => {
  b.addEventListener('click', () => selectMobileMode(b.dataset.mob));
});
el('btnZoneAll').addEventListener('click', () => { draftZoneMask = 511; zoneDirty = true; renderRoiGrid(); });
el('btnZoneCenter').addEventListener('click', () => { draftZoneMask = 16; zoneDirty = true; renderRoiGrid(); });
el('btnZoneBottom').addEventListener('click', () => { draftZoneMask = 448; zoneDirty = true; renderRoiGrid(); });
el('btnSaveZone').addEventListener('click', () => sendControl('set_zone_mask', draftZoneMask));
el('alertDismissBtn').addEventListener('click', () => el('alertBanner').classList.remove('visible'));
el('alertViewBtn').addEventListener('click', () => {
  if (lastAlertFile) openPreview(lastAlertFile, 'Tangkapan Peringatan');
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

// Keyboard shortcuts for desktop command center
document.addEventListener('keydown', (e) => {
  const tag = (e.target && e.target.tagName) || '';
  if (tag === 'INPUT' || tag === 'TEXTAREA') return;
  if (e.key === 'Escape') el('previewModal').classList.remove('open');
  else if (e.key === 's' || e.key === 'S') sendControl('manual_snapshot');
  else if (e.key === 'c' || e.key === 'C') sendControl('switch_camera');
  else if (e.key === 'f' || e.key === 'F') toggleFullscreen();
  else if (e.key === 'm' || e.key === 'M') sendControl('toggle_motion');
});

function connectEvents() {
  const es = new EventSource('/events');
  es.addEventListener('open', () => { el('connState').textContent = 'OK'; });
  es.addEventListener('error', () => { el('connState').textContent = 'RETRY'; });
  es.addEventListener('status', (e) => {
    try { applyStatus(JSON.parse(e.data)); } catch (_) {}
  });
  es.addEventListener('face_alert', (e) => {
    try { showAlertBanner(JSON.parse(e.data), false); loadSnapshots(); } catch (_) {}
  });
  es.addEventListener('motion_alert', (e) => {
    try { showAlertBanner(JSON.parse(e.data), true); loadSnapshots(); } catch (_) {}
  });
  es.addEventListener('activity', (e) => {
    try {
      const p = JSON.parse(e.data);
      addLog(p.message || '', false, p.timestampMs || Date.now());
    } catch (_) {}
  });
  es.addEventListener('snapshots_changed', () => loadSnapshots());
  es.addEventListener('faces_changed', () => loadFaces());
}

renderRoiGrid();
renderLogs();
(async () => {
  try {
    const r = await fetch('/api/status');
    if (r.status === 401) { window.location.href = '/'; return; }
    if (r.ok) applyStatus(await r.json());
  } catch (_) {}
  addLog('Dashboard lokal terhubung ke kamera', false);
  loadSnapshots();
  loadFaces();
  connectEvents();
})();
</script>
</body>
</html>"""
}
