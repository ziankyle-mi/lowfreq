(() => {
  const track = document.querySelector('audio');
  const button = document.querySelector('#sound');
  const preference = 'lowfreq-muted';

  function setState(action, playing = false) {
    button.classList.toggle('playing', playing);
    button.setAttribute('aria-label', action);
    button.title = action;
  }

  function remember(muted) {
    try { localStorage.setItem(preference, String(muted)); }
    catch { /* Storage can be unavailable in private browsing. */ }
  }

  async function play() {
    if (track.error) track.load();
    track.muted = false;
    try {
      await track.play();
      if (!track.paused) setState('Mute music', true);
    } catch (error) {
      if (error.name === 'NotAllowedError') setState('Play music');
      else if (error.name !== 'AbortError') setState('Retry music');
    }
  }

  if ('mediaSession' in navigator && 'MediaMetadata' in window) {
    navigator.mediaSession.metadata = new MediaMetadata({ title: 'lowfreq' });
  }

  track.volume = .28;
  button.addEventListener('click', () => {
    if (track.paused || track.error) {
      remember(false);
      play();
    } else {
      track.muted = true;
      track.pause();
      remember(true);
      setState('Unmute music');
    }
  });

  let muted = false;
  try { muted = localStorage.getItem(preference) === 'true'; } catch {}
  if (muted) setState('Unmute music');
  else play();
})();
