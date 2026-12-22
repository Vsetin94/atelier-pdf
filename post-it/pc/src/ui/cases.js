// Cases à cocher, écrites dans le texte lui-même. Mêmes règles que Cases.kt ; exemples dans partage/vecteurs.json.
const Cases = (() => {
  const BOX = /^[☐☑] /;
  const lineStart = (t, p) => t.lastIndexOf('\n', p - 1) + 1;
  const lineEnd = (t, p) => { const i = t.indexOf('\n', p); return i < 0 ? t.length : i; };

  /** Ajoute une case aux lignes choisies, ou les retire si elles en ont toutes une. */
  function list(text, start, end) {
    const a = lineStart(text, start), b = lineEnd(text, end);
    const lines = text.slice(a, b).split('\n');
    const all = lines.every(l => BOX.test(l));
    const next = lines.map(l => (all ? l.slice(2) : BOX.test(l) ? l : '☐ ' + l)).join('\n');
    const out = text.slice(0, a) + next + text.slice(b);
    return { text: out, pos: Math.max(a, end + next.length - (b - a)) };
  }
  /** Touche Entrée : continue la liste, ou la termine si la ligne est vide. null = Entrée ordinaire. */
  function enter(text, pos) {
    const a = lineStart(text, pos);
    if (!BOX.test(text.slice(a)) || pos < a + 2) return null;
    if (lineEnd(text, pos) === a + 2) return { text: text.slice(0, a) + text.slice(a + 2), pos: a };
    return { text: text.slice(0, pos) + '\n☐ ' + text.slice(pos), pos: pos + 3 };
  }
  /** Coche ou décoche si la position touche une case. */
  function tick(text, pos) {
    const a = lineStart(text, pos);
    if (!BOX.test(text.slice(a)) || pos > a + 1) return null;
    return { text: text.slice(0, a) + (text[a] === '☐' ? '☑' : '☐') + text.slice(a + 1), pos };
  }
  return { list, enter, tick };
})();
if (typeof module !== 'undefined') module.exports = Cases;
