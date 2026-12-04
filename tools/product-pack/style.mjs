// The one style every product picture shares. The background matches the app's tile colour (#1C1C1C).
//
// Rule for subjects (products.json): products that look alike on their own (white dairy, grains and
// flours, sauces, tins, bottled drinks) are shown in the packaging a Polish shopper knows from the
// store, so the picture matches what is in the fridge; products with a distinctive look of their own
// (fruit, vegetables, meat, bread) are shown bare. Packaging is always a generic design: a plain
// Polish product word, no brand, no logo, no copy of any real brand's look.
export const STYLE = (subject) =>
  `Photorealistic studio product photograph of ${subject}. ` +
  'Centered, the subject fills about 70% of a square frame, seen at a three-quarter angle from slightly above. ' +
  'Seamless matte very dark charcoal grey background (#1c1c1c) with a faint soft spotlight behind the subject, ' +
  'soft diffused key light from the upper left, a soft natural contact shadow beneath the subject. ' +
  'True-to-life natural colours, crisp focus, high detail, appetising. ' +
  'Any packaging looks like an ordinary Polish supermarket product but is a generic design of its own: ' +
  'no brand names, no logos, no mascots, and no resemblance to a real brand\'s packaging; ' +
  'the only readable text is the product word quoted in this description, plus at most a weight or volume. ' +
  'No hands, no people, no cutlery, no extra props.';
