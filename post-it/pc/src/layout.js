/** Ramène une fenêtre dans l'écran le plus proche si elle n'est plus visible. */
function clampToDisplays(b, areas) {
  const overlap = a => Math.max(0, Math.min(b.x + b.width, a.x + a.width) - Math.max(b.x, a.x))
    * Math.max(0, Math.min(b.y + b.height, a.y + a.height) - Math.max(b.y, a.y));
  if (areas.some(a => overlap(a) >= b.width * b.height * 0.25)) return { ...b };
  const dist = a => Math.hypot(b.x - Math.min(Math.max(b.x, a.x), a.x + a.width), b.y - Math.min(Math.max(b.y, a.y), a.y + a.height));
  const a = [...areas].sort((p, q) => dist(p) - dist(q))[0];
  if (!a) return { ...b };
  const fit = (v, size, lo, len) => Math.max(lo, Math.min(v, lo + len - size));
  return { ...b, x: fit(b.x, b.width, a.x, a.width), y: fit(b.y, b.height, a.y, a.height) };
}
module.exports = { clampToDisplays };
