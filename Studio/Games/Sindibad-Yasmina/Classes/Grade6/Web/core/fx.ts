// A small screen shake for important moments. Ordinary screen transitions live in CSS.

const lite = () => document.body.classList.contains('lite') || document.body.classList.contains('calm');
export function shake(el: HTMLElement = document.body, strength = 1): void {
  if (lite() || matchMedia('(prefers-reduced-motion: reduce)').matches) return;
  el.style.setProperty('--shake', `${6 * strength}px`);
  el.classList.remove('shake'); void el.offsetWidth; el.classList.add('shake');
  el.addEventListener('animationend', () => el.classList.remove('shake'), { once: true });
}
