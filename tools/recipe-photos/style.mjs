// The one style every recipe photo shares: a crisp, tight 90-degree top-down overhead shot of a home-cooked dish
// isolated on a uniform dark charcoal surface, with zero room, window, table or props around it.
//
// A recipe's own description (dishes.json / everyday-dishes.json) says what is on the plate; keep it to what the recipe makes.
export const ASPECT_RATIO = '4:3';

export const STYLE = (subject) =>
  `Photorealistic food photograph of ${subject}. ` +
  'Straight-down 90-degree overhead flat-lay shot, tightly framed and centered so the dish and its plate, bowl or pan fill about 82% of the 4:3 landscape frame. ' +
  'Isolated on a completely uniform, seamless matte dark charcoal studio surface (#1C1C1C) extending cleanly to all four edges, ' +
  'with only a faint, soft natural contact shadow directly beneath the vessel. ' +
  'Zero surroundings: no kitchen, no room, no window, no plants, no wooden table, no tablecloth, no napkins, no cutlery, no glasses, no extra props, no blurred background or bokeh. ' +
  'Authentic, unretouched, natural home-cooked food texture and realistic colours under soft, even, diffused overhead daylight — ' +
  'not glossy CGI, not over-saturated advertising photography. ' +
  'Served in a simple, ordinary matte ceramic or stoneware plate or bowl (or the skillet/baking dish named in the description). ' +
  'A real home portion with nothing on the plate that is not named here: no extra herbs, spices or garnish. ' +
  'No text, no labels, no logos, no watermark, no people, no hands.';

/** The full prompt for one recipe, or throws when the recipe has no description. */
export function promptFor(id, dishes) {
  const subject = dishes[id];
  if (typeof subject !== 'string' || !subject.trim()) throw new Error(`No description for ${id} in dishes.json`);
  return STYLE(subject.trim());
}
