/*
 * Voice Playground: browser side of the GPT-Live WebRTC flow.
 *
 *  1. getUserMedia (mic) -> RTCPeerConnection + data channel "oai-events" (created BEFORE the offer)
 *  2. POST the SDP offer to OUR backend (the OpenAI API key never reaches the browser)
 *  3. apply the SDP answer returned by the backend; audio flows over WebRTC media tracks
 *  4. the data channel carries GPT-Live events. We only RENDER them (captions); the BACKEND executes tools.
 *     Do not send session.start: creating the session over HTTP already started it.
 */
(() => {
  const $ = id => document.getElementById(id);
  const startBtn = $('start-btn'), stopBtn = $('stop-btn'), agentSelect = $('agent'), customerSelect = $('customer');
  const dot = $('dot'), statusText = $('status-text'), sessionLabel = $('session-id');
  const captions = $('captions'), banner = $('error-banner'), micLevel = $('mic-level');
  const panel = DebugPanel.create($('events'), $('filters'));

  let pc = null, dc = null, micStream = null, audioCtx = null, levelTimer = null, events = null;
  let sessionId = null, closing = null, activeRole = null, activeBubble = null;

  function setStatus(text, kind) {
    statusText.textContent = text;
    dot.className = 'dot' + (kind ? ' ' + kind : '');
  }
  function showError(message) {
    banner.hidden = false;
    banner.textContent = message;
    setStatus('Error', 'err');
  }
  function clearError() { banner.hidden = true; banner.textContent = ''; }

  // --- captions ------------------------------------------------------------------------------------------------
  function appendCaption(role, text) {
    if (!text) return;
    if (captions.querySelector('.hint')) captions.innerHTML = '';
    if (role !== activeRole || !activeBubble) {
      activeRole = role;
      activeBubble = document.createElement('div');
      activeBubble.className = 'bubble ' + (role === 'user' ? 'user' : '');
      activeBubble.innerHTML = '<small></small><span></span>';
      activeBubble.querySelector('small').textContent = role === 'user' ? 'You' : 'Agent';
      captions.appendChild(activeBubble);
    }
    activeBubble.querySelector('span').textContent += text;
    captions.scrollTop = captions.scrollHeight;
  }

  // --- data channel events (display only) -----------------------------------------------------------------------
  function onChannelMessage(message) {
    let event;
    try { event = JSON.parse(message.data); } catch { return; }
    switch (event.type) {
      case 'session.started':
        setStatus('Live – speak now', 'live');
        break;
      case 'session.input_transcript.delta':
        appendCaption('user', event.delta);
        break;
      case 'session.output_transcript.delta':
        appendCaption('agent', event.delta);
        break;
      case 'session.closed':
        if (closing) closing.resolve();
        else cleanup('Session closed (' + (event.reason || 'unknown') + ')');
        break;
      case 'error':
        showError((event.error && (event.error.code + ': ' + event.error.message)) || 'Session error');
        break;
      default:
        // response.event (delegation / function calls) is intentionally ignored here:
        // the backend sideband owns tool execution. It appears in the Debug panel via the server event stream.
        break;
    }
  }

  // --- mic level -------------------------------------------------------------------------------------------------
  function watchMic(stream) {
    try {
      audioCtx = new AudioContext();
      const analyser = audioCtx.createAnalyser();
      analyser.fftSize = 256;
      audioCtx.createMediaStreamSource(stream).connect(analyser);
      const data = new Uint8Array(analyser.frequencyBinCount);
      levelTimer = setInterval(() => {
        analyser.getByteTimeDomainData(data);
        let peak = 0;
        for (const v of data) peak = Math.max(peak, Math.abs(v - 128));
        micLevel.style.width = Math.min(100, peak * 2.2) + '%';
      }, 80);
    } catch { /* level meter is optional */ }
  }

  function waitForIce(connection, timeoutMs = 10000) {
    if (connection.iceGatheringState === 'complete') return Promise.resolve();
    return new Promise(resolve => {
      const done = () => { connection.removeEventListener('icegatheringstatechange', check); resolve(); };
      const check = () => { if (connection.iceGatheringState === 'complete') done(); };
      connection.addEventListener('icegatheringstatechange', check);
      setTimeout(done, timeoutMs);
    });
  }

  // --- start / stop ----------------------------------------------------------------------------------------------
  async function start() {
    clearError();
    startBtn.disabled = true;
    agentSelect.disabled = true;
    customerSelect.disabled = true;
    captions.innerHTML = '<div class="hint">Connecting…</div>';
    activeRole = null; activeBubble = null;
    setStatus('Requesting microphone…', 'busy');
    try {
      micStream = await navigator.mediaDevices.getUserMedia({ audio: true });
      watchMic(micStream);

      pc = new RTCPeerConnection();
      pc.ontrack = e => { $('remote-audio').srcObject = e.streams[0]; };
      pc.onconnectionstatechange = () => {
        if (pc && pc.connectionState === 'failed') { showError('WebRTC connection failed'); cleanup(); }
      };
      micStream.getTracks().forEach(track => pc.addTrack(track, micStream));
      dc = pc.createDataChannel('oai-events');          // must exist before createOffer()
      dc.onmessage = onChannelMessage;

      setStatus('Creating session…', 'busy');
      await pc.setLocalDescription(await pc.createOffer());
      await waitForIce(pc);

      const res = await fetch('/api/live/sessions', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ agentCallId: Number(agentSelect.value), customerId: Number(customerSelect.value), sdp: pc.localDescription.sdp }),
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) throw new Error(body.error || ('Backend returned HTTP ' + res.status));

      sessionId = body.sessionId;
      sessionLabel.textContent = 'Session ' + sessionId;
      $('history-link').href = '/debug/' + encodeURIComponent(sessionId);
      $('events').innerHTML = '';
      events = new EventSource('/api/live/sessions/' + encodeURIComponent(sessionId) + '/events');
      events.addEventListener('log', e => panel.add(JSON.parse(e.data)));

      await pc.setRemoteDescription({ type: 'answer', sdp: body.sdp });
      setStatus('Connected – waiting for session.started…', 'busy');
      stopBtn.disabled = false;
    } catch (e) {
      console.error(e);
      showError(e.name === 'NotAllowedError' ? 'Microphone permission was denied.' : e.message);
      cleanup(null, true);
    }
  }

  async function stop() {
    if (!sessionId) { cleanup(); return; }
    stopBtn.disabled = true;
    setStatus('Ending call…', 'busy');
    // The backend sends session.close over its sideband; session.closed then arrives on our data channel.
    const closed = new Promise(resolve => { closing = { resolve }; setTimeout(resolve, 6000); });
    fetch('/api/live/sessions/' + encodeURIComponent(sessionId) + '/close', { method: 'POST' }).catch(() => {});
    await closed;
    closing = null;
    cleanup('Call ended');
  }

  function cleanup(message, keepError) {
    if (levelTimer) clearInterval(levelTimer);
    levelTimer = null;
    micLevel.style.width = '0';
    if (audioCtx) audioCtx.close().catch(() => {});
    audioCtx = null;
    if (micStream) micStream.getTracks().forEach(t => t.stop());
    micStream = null;
    if (dc) try { dc.close(); } catch { /* ignore */ }
    if (pc) try { pc.close(); } catch { /* ignore */ }
    dc = null; pc = null;
    // keep the event stream a moment so the final events (session.closed) are shown
    const stream = events; events = null;
    if (stream) setTimeout(() => stream.close(), 1500);
    sessionId = null;
    startBtn.disabled = false;
    stopBtn.disabled = true;
    agentSelect.disabled = false;
    customerSelect.disabled = false;
    if (!keepError) setStatus(message || 'Not connected');
  }

  startBtn.addEventListener('click', start);
  stopBtn.addEventListener('click', stop);
  window.addEventListener('beforeunload', () => {
    if (sessionId) navigator.sendBeacon('/api/live/sessions/' + encodeURIComponent(sessionId) + '/close');
  });
})();
