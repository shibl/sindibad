// Exercise the real audio module without requiring a speaker or a browser's
// autoplay settings. The first supported user gesture must resume the context
// synchronously, before the app schedules its music.
import assert from 'node:assert/strict';

class KeyboardInput { key = 'Enter'; metaKey = false; altKey = false; ctrlKey = false; isTrusted = true; }
class AudioOutput {
  state = 'suspended';
  starts = 0;
  pauses = 0;
  resume() { this.starts++; this.state = 'running'; return Promise.resolve(); }
  suspend() { this.pauses++; this.state = 'suspended'; return Promise.resolve(); }
}
type Input = { isTrusted: boolean; type?: string; pointerType?: string };
const input = new Map<string, (event: Input) => void>();
let visibilityChanged = () => {};
const page = { hidden: false, addEventListener: (_: string, listener: () => void) => { visibilityChanged = listener; } };
Object.assign(globalThis, {
  window: { AudioContext: AudioOutput, addEventListener: (type: string, listener: (event: Input) => void) => input.set(type, listener) },
  document: page,
  KeyboardEvent: KeyboardInput,
});

const { ac, enableAudioOnInput } = await import('../core/sound.js');
const output = () => ac() as unknown as AudioOutput;
let musicStarts = 0;
enableAudioOnInput(() => {
  assert.equal(output().state, 'running', 'resume happens inside the user gesture before starting music');
  musicStarts++;
});
const gesture = (type: string, pointerType?: string, isTrusted = true) => input.get(type)!({ type, isTrusted, pointerType });

assert.equal(ac(), null);
gesture('pointerdown', 'touch');
gesture('pointerup', 'touch', false);
assert.equal(ac(), null, 'touch-down and synthetic input do not unlock audio');
gesture('pointerup', 'touch');
assert.equal(musicStarts, 1);
const first = output();
assert.equal(first.starts, 1);
gesture('touchend');
gesture('click');
assert.equal(musicStarts, 1, 'later taps do not restart music');
assert.equal(output(), first);

page.hidden = true;
visibilityChanged();
assert.equal(first.pauses, 1);
gesture('pointerup', 'touch');
assert.equal(first.starts, 1, 'audio stays paused in the background');
page.hidden = false;
visibilityChanged();
assert.equal(first.state, 'running');
first.state = 'interrupted';
gesture('touchend');
assert.equal(first.state, 'running', 'a new touch also recovers interrupted Safari audio');
assert.equal(musicStarts, 1);
console.log('✓ touch release unlocks the shared audio context and foreground playback recovers');
