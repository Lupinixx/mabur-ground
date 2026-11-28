<script>
  import Icon from './Icon.svelte';
  import RecDot from './RecDot.svelte';
  import StatsGroups from './StatsGroups.svelte';
  import DebugTables from './DebugTables.svelte';
  import { clampScreenWidth, QUEST_MIN_SCREEN_M, QUEST_MAX_SCREEN_M } from '../lib/quest_bridge.js';

  let {
    tab, onTab,
    tag, chLine = '', live = false, busy = false, stopping = false,
    mode = 'spotter', onMode = () => {},
    radio = 'usb', onRadio = () => {},
    relayAddr = '', onRelayAddr = () => {}, showAddr = false,
    blocker = null, error = null, notice = null,
    onConnect = () => {}, onDisconnect = () => {},
    rec = false, recLabel = 'Record', recDisabled = true, recTitle = '', recErr = null, onRec = () => {},
    dvrBurnOsd = true, dvrActive = false, onDvrBurnOsd = () => {},
    questRecOn = false, questRecStarting = false, questRecLabel = 'Passthrough record', questRecError = null, onQuestRec = () => {},
    v, spark, groups, onCopy = () => {}, copyMsg = '',
    quest = {},
    onRecenter = () => {},
    onScreenWidth = () => {},
    onHandTracking = () => {},
    onDisableHandsWhenArmed = () => {},
    linkStatsMode = 'fpv',
    onLinkStatsMode = () => {},
    onRequestUsb = () => {},
    calActive = false,
    config, vtx, cal,
  } = $props();

  // Android WebViews inside a VirtualDisplay/Presentation cannot open native
  // <select> OS AlertDialogs inside the headset, so intercept <select> taps and
  // render a touch/ray-friendly in-DOM sheet inside the panel instead.
  let selectSheet = $state(null);
  let rootEl = $state(null);

  function onPanelPointerDown(e) {
    const sel = e.target?.closest?.('select');
    if (!sel || sel.disabled) return;
    e.preventDefault();
    e.stopPropagation();
    const labelEl = sel.id ? rootEl?.querySelector(`label[for="${CSS.escape(sel.id)}"]`) : null;
    const title = labelEl?.textContent?.trim() || sel.getAttribute('aria-label') || 'Select option';
    const options = [...sel.options].map((o) => ({
      value: o.value,
      label: o.textContent || o.value,
      disabled: o.disabled,
      selected: o.value === sel.value,
    }));
    selectSheet = { sel, title, options };
  }

  function pickSelectOption(val) {
    const s = selectSheet;
    selectSheet = null;
    if (!s?.sel) return;
    s.sel.value = val;
    s.sel.dispatchEvent(new Event('change', { bubbles: true }));
  }

</script>

<!-- svelte-ignore a11y_no_static_element_interactions -->
<div class="qroot mono" bind:this={rootEl} onpointerdowncapture={onPanelPointerDown}>
  <header class="qhdr rule-h">
    <div class="qbrand">
      <img class="qlogo" src="./maburxr-icon.png" width="24" height="24" alt="" />
      <span class="nav-brand" style="margin:0">MaburXR</span>
      <span class="tag {tag.on ? 'tag-accent' : 'tag-neutral'}" style="gap:6px">
        <span class="dot" class:on={tag.on}></span>{tag.label}
      </span>
      <span class="tag tag-neutral num">CH {chLine}</span>
    </div>

    <div class="qmode-row">
      <button type="button" class="btn btn-secondary qrecenter" title="Place screens in front of you" onclick={onRecenter}>
        <Icon name="corners-out" size="16px" />Recenter screens
      </button>
    </div>

    {#if quest.droneArmed && quest.disableHandsWhenArmed !== false}
      <div class="qgoggles-note">
        <Icon name="info" size="14px" />
        <span>Drone armed · Hand tracking paused (controllers active).</span>
      </div>
    {:else if quest.handTrackingEnabled === false}
      <div class="qgoggles-note">
        <Icon name="info" size="14px" />
        <span>Hand tracking off (controllers active).</span>
      </div>
    {/if}
  </header>

  <section class="qconn rule-h">
    <div class="qactions">
      {#if live}
        <button class="btn btn-secondary qbig" type="button" onclick={onDisconnect}>
          <Icon name="plugs" size="18px" />Disconnect
        </button>
      {:else}
        <button class="btn btn-primary qbig" type="button" onclick={onConnect} disabled={busy || !!blocker}>
          <Icon name="plugs-connected" size="18px" />
          {busy ? (stopping ? 'Disconnecting…' : 'Connecting…') : (mode === 'spotter' ? 'Connect as spotter' : 'Connect')}
        </button>
      {/if}
    </div>

    <div class="qrec-row">
      <button class="btn qrec-btn num {rec ? 'qrec-active' : 'btn-secondary'}" type="button"
        onclick={onRec} disabled={recDisabled} title={recTitle}>
        <RecDot on={rec} size={11} /><span>{recLabel}</span>
      </button>

      <button class="btn qrec-btn num {questRecOn ? 'qrec-active' : 'btn-secondary'}" type="button"
        onclick={onQuestRec} disabled={questRecStarting}
        title="Record what the Quest goggles display (MediaProjection)">
        <RecDot on={questRecOn} size={11} /><span>{questRecLabel}</span>
      </button>
    </div>

    {#if recErr}<div class="qmsg err">{recErr}</div>{/if}
    {#if questRecError}<div class="qmsg err">{questRecError}</div>{/if}

    {#if !live}
      <div class="qpre">
        <div class="seg" style="width:100%">
          <label class="seg-opt qseg"><input type="radio" name="q-mode" checked={mode === 'gs'} disabled={busy}
            onchange={() => onMode('gs')}><Icon name="broadcast" />Ground station</label>
          <label class="seg-opt qseg"><input type="radio" name="q-mode" checked={mode === 'spotter'} disabled={busy}
            onchange={() => onMode('spotter')}><Icon name="binoculars" />Spotter</label>
        </div>

        <div class="seg" style="width:100%">
          <label class="seg-opt qseg"><input type="radio" name="q-radio" checked={radio === 'usb'} disabled={busy}
            onchange={() => onRadio('usb')}><Icon name="plugs" />USB-C dongle</label>
          <label class="seg-opt qseg"><input type="radio" name="q-radio" checked={radio === 'relay'} disabled={busy}
            onchange={() => onRadio('relay')}><Icon name="broadcast" />CPE relay</label>
        </div>

        {#if radio === 'usb'}
          <div class="qusb">
            <span class="dim4" style="font-size:12px;flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">
              {quest.usbAttached ? `USB ready: ${quest.usbName || 'Realtek 88xx'}` : 'No supported USB-C Wi-Fi dongle attached'}
            </span>
            {#if !quest.usbAttached}
              <button type="button" class="btn btn-ghost" style="font-size:12px" onclick={onRequestUsb}>Scan USB</button>
            {/if}
          </div>
        {:else if showAddr}
          <input class="input" type="text" value={relayAddr} disabled={busy} spellcheck="false"
            aria-label="CPE relay address" placeholder="10.83.11.1:8310"
            oninput={(e) => onRelayAddr(e.currentTarget.value)} />
        {/if}

        {#if error}<div class="qmsg err">{error}</div>
        {:else if notice}<div class="qmsg">{notice}</div>{/if}
        {#if blocker}<div class="qmsg warn">{blocker}</div>{/if}
      </div>
    {/if}
  </section>

  <div class="qtabs-wrap">
    <div class="seg qtabs" style="flex:none">
      <label class="seg-opt qseg"><input type="radio" name="q-tab" checked={tab === 'stats'} onchange={() => onTab('stats')}><Icon name="chart-line-up" />Stats</label>
      <label class="seg-opt qseg"><input type="radio" name="q-tab" checked={tab === 'config'} onchange={() => onTab('config')}><Icon name="sliders-horizontal" />Config</label>
      <label class="seg-opt qseg"><input type="radio" name="q-tab" checked={tab === 'vtx'} onchange={() => onTab('vtx')}><Icon name="broadcast" />VTX</label>
      <label class="seg-opt qseg"><input type="radio" name="q-tab" checked={tab === 'cal'} onchange={() => onTab('cal')}>
        <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true">
          <circle cx="12" cy="12" r="7"/>
          <circle cx="12" cy="12" r="2.2"/>
          <path d="M12 2v3M12 19v3M2 12h3M19 12h3"/>
        </svg>
        Cal{#if calActive}<span class="dot on"></span>{/if}
      </label>
      <label class="seg-opt qseg"><input type="radio" name="q-tab" checked={tab === 'debug'} onchange={() => onTab('debug')}><Icon name="bug" />Debug</label>
    </div>
  </div>

  <div class="qbody scroll-thin">
    {#if tab === 'stats' && v}
      <div class="qstack">
        <StatsGroups {v} {spark} />
      </div>
    {:else if tab === 'config'}
      <div class="qstack">
        <div class="card cardg">
          <span class="card-kicker">Quest Spatial Display</span>

          <div class="field">
            <div class="qrange-hdr">
              <label for="q-screen-w">Screen width</label>
              <span class="num dim4">{Number(quest.screenWidthM ?? 1.92).toFixed(2)} m</span>
            </div>
            <div class="qstepper">
              <button type="button" class="btn btn-secondary qstep-btn"
                onclick={() => onScreenWidth(clampScreenWidth((quest.screenWidthM ?? 1.92) - 0.15))}>−</button>
              <input id="q-screen-w" type="range" min={QUEST_MIN_SCREEN_M} max={QUEST_MAX_SCREEN_M} step="0.05"
                value={quest.screenWidthM ?? 1.92}
                oninput={(e) => onScreenWidth(e.currentTarget.value)} />
              <button type="button" class="btn btn-secondary qstep-btn"
                onclick={() => onScreenWidth(clampScreenWidth((quest.screenWidthM ?? 1.92) + 0.15))}>+</button>
            </div>
          </div>

          <div class="field">
            <span class="fieldlabel">Hand tracking</span>
            <div class="seg" role="radiogroup">
              <label class="seg-opt qseg"><input type="radio" name="q-ht-en" checked={quest.handTrackingEnabled !== false}
                onchange={() => onHandTracking(true)}>On</label>
              <label class="seg-opt qseg"><input type="radio" name="q-ht-en" checked={quest.handTrackingEnabled === false}
                onchange={() => onHandTracking(false)}>Off</label>
            </div>
          </div>

          <div class="field">
            <span class="fieldlabel">Auto-disable hands when armed</span>
            <div class="seg" role="radiogroup">
              <label class="seg-opt qseg"><input type="radio" name="q-ht-arm" checked={quest.disableHandsWhenArmed !== false}
                onchange={() => onDisableHandsWhenArmed(true)}>On</label>
              <label class="seg-opt qseg"><input type="radio" name="q-ht-arm" checked={quest.disableHandsWhenArmed === false}
                onchange={() => onDisableHandsWhenArmed(false)}>Off</label>
            </div>
            <div class="hint">Pauses hand tracking automatically while holding your radio after arming (requires LOWPWR_ENABLE = 1 on the drone).</div>
          </div>

          <div class="field">
            <span class="fieldlabel">Link stats</span>
            <div class="seg" role="radiogroup">
              <label class="seg-opt qseg"><input type="radio" name="q-ls-mode" checked={linkStatsMode === 'off'}
                onchange={() => onLinkStatsMode('off')}>Off</label>
              <label class="seg-opt qseg"><input type="radio" name="q-ls-mode" checked={linkStatsMode === 'fpv'}
                onchange={() => onLinkStatsMode('fpv')}>FPV feed</label>
              <label class="seg-opt qseg"><input type="radio" name="q-ls-mode" checked={linkStatsMode === 'window'}
                onchange={() => onLinkStatsMode('window')}>Separate screen</label>
            </div>
            <div class="hint">
              {#if linkStatsMode === 'fpv'}
                Overlays the SBC two-row link stats bar and REC badge on the FPV screen (also burned into OSD DVR).
              {:else if linkStatsMode === 'window'}
                Shows link stats on a separate movable floating screen below the FPV video (point or pinch to move/resize).
              {:else}
                Link stats HUD overlay and floating screen are hidden.
              {/if}
            </div>
          </div>

          <div class="field">
            <span class="fieldlabel">DVR burn-in OSD</span>
            <div class="seg" role="radiogroup">
              <label class="seg-opt qseg"><input type="radio" name="q-dvr-osd" checked={dvrBurnOsd} disabled={dvrActive}
                onchange={() => onDvrBurnOsd(true)}>Burn OSD</label>
              <label class="seg-opt qseg"><input type="radio" name="q-dvr-osd" checked={!dvrBurnOsd} disabled={dvrActive}
                onchange={() => onDvrBurnOsd(false)}>Raw H.265</label>
            </div>
            <div class="hint">
              {dvrBurnOsd
                ? 'Encodes decoded FPV video + MSP OSD + link stats + colour correction to MP4 in Movies/MaburXR.'
                : 'Saves the untouched raw drone H.265 stream to MP4 without OSD overlays.'}
            </div>
          </div>
        </div>

        {@render config?.()}
      </div>
    {:else if tab === 'vtx'}
      {@render vtx?.()}
    {:else if tab === 'cal'}
      {@render cal?.()}
    {:else}
      <div class="qstack">
        <DebugTables {groups} {onCopy} {copyMsg} />
      </div>
    {/if}
  </div>

  {#if selectSheet}
    <!-- svelte-ignore a11y_click_events_have_key_events -->
    <div class="qsheet-backdrop" onclick={() => (selectSheet = null)}>
      <div class="qsheet glass-panel" onclick={(e) => e.stopPropagation()}>
        <div class="qsheet-hdr">
          <span class="card-kicker">{selectSheet.title}</span>
          <button type="button" class="btn btn-ghost btn-icon" aria-label="Close picker" onclick={() => (selectSheet = null)}>
            <Icon name="x" size="18px" />
          </button>
        </div>
        <div class="qsheet-list scroll-thin">
          {#each selectSheet.options as opt}
            <button type="button" class="btn qsheet-opt {opt.selected ? 'btn-primary' : 'btn-secondary'}"
              disabled={opt.disabled} onclick={() => pickSelectOption(opt.value)}>
              <span>{opt.label}</span>
              {#if opt.selected}<Icon name="check-circle" size="16px" />{/if}
            </button>
          {/each}
        </div>
      </div>
    </div>
  {/if}
</div>

<style>
  .qroot {
    position: absolute; inset: 0; display: flex; flex-direction: column;
    background: color-mix(in srgb, var(--color-bg) 96%, #000);
    color: var(--color-text); font-size: 14px;
    user-select: none; -webkit-user-select: none;
  }
  .qhdr { padding: 14px 16px 12px; display: flex; flex-direction: column; gap: 10px; flex: none; }
  .qbrand { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
  .qlogo { width: 24px; height: 24px; border-radius: 6px; flex: none; display: block; }
  .dot { width: 7px; height: 7px; border-radius: 50%; border: 1px solid var(--color-neutral-400); }
  .dot.on { background: var(--color-accent-300); border-color: var(--color-accent-300); }
  .qmode-row { display: flex; gap: 8px; align-items: stretch; }
  .qrecenter { flex: 1; min-height: 44px; padding: 8px 12px; font-size: 13px; }
  .qgoggles-note {
    display: flex; align-items: flex-start; gap: 7px; font-size: 11px;
    color: var(--color-accent-300); line-height: 1.35;
  }
  .qconn { padding: 12px 16px; display: flex; flex-direction: column; gap: 10px; flex: none; }
  .qactions { display: flex; gap: 8px; }
  .qbig { flex: 1; min-height: 44px; font-size: 14px; }
  .qrec-row { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
  .qrec-btn { min-height: 44px; gap: 8px; font-size: 13px; }
  .qrec-active {
    background: var(--color-accent-900);
    border-color: var(--color-accent);
    color: var(--color-accent-100);
  }
  .qpre { display: flex; flex-direction: column; gap: 8px; }
  .qseg { min-height: 40px; padding: 7px 8px; font-size: 13px; }
  .qusb {
    display: flex; align-items: center; gap: 8px; padding: 6px 10px;
    border-radius: var(--radius-md); background: var(--color-surface);
    border: 1px solid var(--color-divider);
  }
  .qmsg { font-size: 12px; color: var(--color-neutral-300); padding: 6px 10px; border-radius: var(--radius-md); background: var(--color-surface); }
  .qmsg.err { color: var(--color-accent-100); background: var(--color-accent-900); }
  .qmsg.warn { color: var(--color-status-caution); }
  .qtabs-wrap { padding: 10px 16px 6px; flex: none; }
  .qtabs { width: 100%; }
  .qtabs .qseg { padding: 7px 4px; gap: 4px; font-size: 12px; }
  .qbody { flex: 1; min-height: 0; overflow-y: auto; overflow-x: hidden; padding: 8px 16px 24px; touch-action: pan-y; }
  .qstack { display: flex; flex-direction: column; gap: 12px; }
  .qrange-hdr { display: flex; justify-content: space-between; align-items: center; font-size: 12px; margin-bottom: 6px; }
  .qstepper { display: flex; align-items: center; gap: 8px; }
  .qstepper input[type="range"] { flex: 1; accent-color: var(--color-accent); height: 28px; }
  .qstep-btn { width: 42px; height: 40px; padding: 0; font-size: 18px; flex: none; }
  .qsheet-backdrop {
    position: absolute; inset: 0; z-index: 20; display: flex; align-items: flex-end; justify-content: center;
    padding: 16px; background: rgba(0, 0, 0, 0.6);
  }
  .qsheet {
    width: 100%; max-height: 72%; display: flex; flex-direction: column; gap: 10px;
    padding: 14px; background: var(--color-surface);
  }
  .qsheet-hdr { display: flex; align-items: center; justify-content: space-between; }
  .qsheet-list { display: flex; flex-direction: column; gap: 8px; overflow-y: auto; padding-right: 4px; touch-action: pan-y; }
  .qsheet-opt {
    min-height: 44px; justify-content: space-between; text-align: left; padding: 10px 12px; font-size: 13px;
  }
  .qroot :global(.btn), .qroot :global(.chip), .qroot :global(.seg-opt), .qroot :global(.input) {
    min-height: 40px;
  }
  .qroot :global(.input.sm) { min-height: 36px; }
</style>
