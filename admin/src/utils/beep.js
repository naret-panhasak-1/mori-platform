let context = null;

/** Browsers only allow audio after a user gesture, so sound is enabled by a button click. */
export function enableSound() {
  const AudioContextClass = window.AudioContext || window.webkitAudioContext;
  if (!AudioContextClass) return false;
  context = context ?? new AudioContextClass();
  if (context.state === 'suspended') context.resume();
  return true;
}

function tone(frequency, startOffset) {
  const oscillator = context.createOscillator();
  const gain = context.createGain();
  oscillator.type = 'sine';
  oscillator.frequency.value = frequency;
  gain.gain.value = 0.25;
  oscillator.connect(gain);
  gain.connect(context.destination);
  const start = context.currentTime + startOffset;
  oscillator.start(start);
  oscillator.stop(start + 0.22);
}

/** Two-tone chime for a new order. Does nothing until enableSound() has been called. */
export function chime() {
  if (!context) return;
  tone(880, 0);
  tone(1175, 0.28);
}
