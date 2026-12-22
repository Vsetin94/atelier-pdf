const DAY = 86400000;
/**
 * Rappels à signaler maintenant. `done` retient, par note, le dernier rappel traité sur cet appareil.
 * Un rappel manqué (PC éteint) est signalé au retour, sauf s'il date de plus d'un jour.
 */
function due(notes, done, now) {
  const out = [];
  for (const n of notes) {
    if (n.deleted || n.trashed || !n.remind || n.remind > now || done[n.id] === n.remind) continue;
    done[n.id] = n.remind;
    if (now - n.remind < DAY) out.push(n);
  }
  return out;
}
module.exports = { due };
