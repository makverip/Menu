// The one style every generated recipe photo shares. It copies the look of the 112 photos the app already
// has (Wikimedia Commons): a real, home-cooked dish shot close up in daylight at about 45 degrees, filling
// a 4:3 landscape frame, on ordinary tableware. Not a studio product shot, not an illustration.
//
// A recipe's own description (dishes.json) says what is on the plate; keep it to what the recipe makes.
export const ASPECT_RATIO = '4:3';

export const STYLE = (subject) =>
  `Photorealistic food photograph of ${subject}. ` +
  'It looks like a real photo of a home-cooked meal, taken by a person at the table: natural daylight from a window, ' +
  'a camera angle of about 45 degrees from above, close up, so the dish fills most of a 4:3 landscape frame ' +
  'and the plate or bowl may be cut off at the edges. Shallow depth of field, the far edge softly blurred. ' +
  'Served in ordinary home tableware on a simple table or tablecloth; at most a fork, spoon or napkin at the edge. ' +
  'True-to-life natural colours, appetising but not over-styled, no glossy advertising look, no dramatic dark background. ' +
  'Portion and garnish as a family in Poland or Ukraine would serve it. ' +
  'No text, no labels, no logos, no watermark, no people, no hands.';

/** The full prompt for one recipe, or throws when the recipe has no description. */
export function promptFor(id, dishes) {
  const subject = dishes[id];
  if (typeof subject !== 'string' || !subject.trim()) throw new Error(`No description for ${id} in dishes.json`);
  return STYLE(subject.trim());
}
