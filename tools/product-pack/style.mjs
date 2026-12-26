// The one style every product picture shares: cut out on plain white, like the shops' own product photos
// and the packages from Open Food Facts, because the app shows them all on the same white tile.
//
// Rule for subjects (products.json): products that look alike on their own (white dairy, grains and
// flours, sauces, tins, bottled drinks) are shown in the packaging a Polish shopper knows from the
// store, so the picture matches what is in the fridge; products with a distinctive look of their own
// (fruit, vegetables, meat, bread) are shown bare. Packaging is always a generic design: a plain
// Polish product word, no brand, no logo, no copy of any real brand's look.
//
// shared-subjects.json has the subjects of pictures that stand for several products at once (one
// "SOS" for garlic, kebab and burger sauce), so they must not name just one of them.

/** Older descriptions end with a background and lighting of their own; the shared style decides those. */
const OWN_BACKDROP = /,? centred on a soft neutral light-grey studio background.*$/s;

/** A word in quotes is what the package says, so only such a subject is a labelled package. */
const isLabelled = (subject) => subject.includes('"') || /plain generic Polish supermarket packaging/.test(subject);

const PACKAGE =
  'The packaging looks like an ordinary Polish supermarket product but is a generic design of its own: ' +
  'no brand names, no logos, no mascots, and no resemblance to a real brand\'s packaging; ' +
  'the only text on it is the word quoted in this description, with no other words, kinds, numbers or small print. ';

const LOOSE =
  'It is shown exactly as described, with nothing added to it: no extra tray, plastic wrap, bag, box, label or sticker, ' +
  'and no text or lettering anywhere. ';

export const STYLE = (description) => {
  const subject = description.replace(OWN_BACKDROP, '').trim();
  return `Photorealistic studio product photograph of ${subject}. ` +
    'Centered, the whole subject inside a square frame, filling about 80% of it, seen at a three-quarter angle from slightly above. ' +
    'Isolated on a completely plain, pure white seamless background (#ffffff) up to every edge of the picture, ' +
    'soft even light, only a faint short contact shadow directly beneath the subject. ' +
    'True-to-life natural colours, crisp focus, high detail, appetising. ' +
    (isLabelled(subject) ? PACKAGE : LOOSE) +
    'No hands, no people, no cutlery, no extra props, no table.';
};
