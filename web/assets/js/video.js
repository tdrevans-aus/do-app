// The home page video (landing page). Until a visitor presses play, nothing loads from
// YouTube. Then the play button is swapped for YouTube's privacy-enhanced player.

export function initVideo(root = document) {
  const box = root.querySelector('[data-video]');
  const play = box && box.querySelector('[data-video-play]');
  if (!box || !play) return;
  play.addEventListener('click', (e) => {
    e.preventDefault();
    const id = encodeURIComponent(box.dataset.video);
    const frame = document.createElement('iframe');
    frame.src = 'https://www.youtube-nocookie.com/embed/' + id + '?autoplay=1&rel=0';
    frame.title = box.dataset.videoTitle || 'Video';
    frame.allow = 'autoplay; encrypted-media; picture-in-picture; fullscreen';
    frame.allowFullscreen = true;
    frame.referrerPolicy = 'strict-origin-when-cross-origin';
    frame.className = 'video-frame';
    box.replaceChildren(frame);
    frame.focus();
  });
}

if (typeof document !== 'undefined') initVideo();
