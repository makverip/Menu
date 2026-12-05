/**
 * Pure, deterministic helpers shared by the Vercel `/api/promos` endpoint and the
 * `enrich-promos.mjs` GitHub Action script:
 *  - a grocery vs non-food/alcohol classifier for Blix leaflet offer names (ported from the
 *    Android app's `GroceryClassifier.kt`, tuned against real Biedronka/Lidl/Kaufland/Dino offers)
 *  - an expanded ingredient matcher table so promos link back to recipe ingredients
 *  - a Polish multi-buy leaflet banner OCR text parser (`parsePromoBannerText`)
 *
 * No network, no filesystem — safe to import from both serverless and CLI contexts.
 */

// ---------------------------------------------------------------------------
// Grocery / non-food / alcohol classifier
// ---------------------------------------------------------------------------

const FOOD_STEMS = [
  // meat & cold cuts
  'mies[oa]$', 'miesn', 'filet', 'fileci', 'piers(?:i)?$', 'udk[aio]', 'udziec', 'podudz', 'skrzyd', 'cwiartk', 'kurcz', 'drobiow',
  'indyk', 'kaczk[ai]$', 'kaczy', 'noga z', 'nogi z', 'ges$', 'gesi', 'perliczk', 'krolik', 'wolow', 'wieprz', 'cielec', 'jagniec',
  'schab', 'karkowk', 'karczek', 'lopatk', 'boczek', 'boczk', 'bekon', 'szynk', 'poledwic', 'kielbas', 'parow', 'serdel', 'kabanos',
  'salami', 'mortadel', 'pasztet', 'mielonk', 'golonk', 'zeber', 'watrob', 'zoladk', 'kotlet', 'stek', 'burger', 'gulasz', 'rostbef',
  'ligaw', 'medalion', 'gyros', 'nugget', 'kebab', 'wedlin', 'wedzonk', 'chorizo', 'coppa', 'prosciutto', 'pulpet', 'klops', 'sznycel',
  'tatar', 'kaszank', 'salceson', 'baleron', 'frankfurter', 'hot dog', 'pieczen', 'mielon',
  // ready meals, dough, sauces
  'pierog', 'pierozk', 'uszk[ai]$', 'kopytk', 'knedl', 'nalesnik', 'krokiet', 'golab', 'lazank', 'bigos', 'zup[aky]', 'barszcz',
  'zurek', 'rosol', 'bulion', 'sos$', 'sosy$', 'sosem', 'ketchup', 'majonez', 'musztard', 'chrzan', 'ocet', 'octem', 'pesto', 'dip$',
  'hummus', 'guacamole', 'tofu', 'pizz', 'pinsa', 'zapiekank', 'tortill', 'wrap', 'frytk', 'pyzy', 'plack', 'racuch', 'danie', 'dania',
  'obiad', 'posil', 'sushi', 'leczo', 'risotto', 'lasagne', 'pasztecik', 'kanapk', 'tost(?:y|ow[a-z]*)?$', 'grzank', 'kluski',
  'gnocchi', 'tortellini', 'ravioli', 'cappelletti', 'fix$', 'fixy', 'wegan', 'wegetarian', 'roslinn', 'falafel', 'zapiekan', 'kimchi',
  // dairy, eggs, fats
  'mlek', 'mlecz', 'smietan', 'jogurt', 'kefir', 'maslank', 'ser(?:y|a|ow|em|ek|ki|kow|ka)?$', 'twarog', 'mozzarel', 'gouda', 'feta',
  'parmezan', 'parmigian', 'gorgonzol', 'camembert', 'brie$', 'mascarpone', 'ricott', 'havarti', 'halloumi', 'skyr', 'deser', 'budyn',
  'kisiel', 'galaret', 'jaj', 'maslo', 'masla', 'margaryn', 'tluszcz', 'smalec', 'olej', 'oliw', 'cheddar',
  // fish & seafood
  'ryb(?:a|y|ny|ne|na|ki)$', 'losos', 'dorsz', 'sledz', 'sledzi', 'makrel', 'tunczyk', 'szprot', 'krewet', 'karp', 'mintaj', 'pstrag',
  'sum$', 'tilapi', 'morszczuk', 'halibut', 'paluszk', 'surimi', 'kalmar', 'malz', 'owoce morza', 'krajank', 'koreczk', 'matjas',
  'dorad', 'witlin', 'okon', 'szczupak', 'sandacz', 'flader', 'sardyn', 'anchois', 'kawior', 'srebrzyk',
  // bakery & sweets
  'chleb', 'bulk', 'bulecz', 'bagiet', 'polbagiet', 'ciabatt', 'grissini', 'rogal', 'croissant', 'paczek', 'paczk', 'drozdzow', 'ciast',
  'herbatnik', 'wafel', 'wafl', 'wafelk', 'rurk', 'sernik', 'makowiec', 'szarlotk', 'piernik', 'pierniczk', 'babk', 'babecz', 'muffin',
  'tort(?:y|u|ik)?$', 'torcik', 'keks$', 'chalk', 'strucl', 'brownie', 'biszkopt', 'faworki', 'chrust', 'barylk', 'warkocz', 'krakers',
  'precl', 'chips', 'chrup', 'prazyn', 'popcorn', 'nachos', 'orzech', 'orzesz', 'migdal', 'pistacj', 'nerkow', 'slonecznik', 'pestk',
  'bakali', 'rodzyn', 'daktyl', 'suszon', 'zurawin', 'zelk', 'cukier', 'cukierk', 'lizak', 'czekolad', 'pralin', 'bombonier', 'baton',
  'lod(?:y|ow)?$', 'rozek', 'rozki', 'gum(?:a|y) do zucia', 'marcepan', 'chalw', 'krowk', 'kajmak', 'masa$', 'masy$', 'dzem',
  'konfitur', 'powidl', 'miod', 'krem do smarow', 'krem czekolad', 'slodycz', 'trufl', 'drazet', 'mochi', 'lukier', 'posypk', 'polew',
  'aromat', 'drozdz', 'proszek do piecz', 'erytrytol', 'ksylitol', 'slodzik', 'panierk', 'bulka tart', 'wiork', 'skork',
  // pantry, spices, drinks
  'sol$', 'pieprz', 'przypraw', 'ziol', 'cynamon', 'wanili', 'kakao', 'kaw(?:a|y|ie|owy|owe)$', 'herbat', 'napar', 'yerba', 'napoj',
  'napoi', 'sok(?:i|u|ow|iem)?$', 'nektar', 'wod(?:a|y|e)$', 'lemoniad', 'syrop', 'smoothie', 'koktajl', 'shot', 'energety', 'cola$',
  'oranzad', 'kompot', 'kwas chlebow', 'izoton', 'makaron', 'spaghetti', 'penne', 'tagliatell', 'fusill',
  'swiderk', 'nitki', 'ryz(?:u|e|ow[a-z]*)?$', 'kasz', 'platk', 'musli', 'granol', 'owsian', 'otreb', 'fasol', 'groch', 'groszek',
  'ciecierzyc', 'soczewic', 'kukurydz', 'przecier', 'passat', 'koncentrat pomidor', 'pulpa', 'antipast', 'oliwk', 'kapar', 'korniszon',
  'konserw', 'pikl', 'mrozon', 'mus(?:y|ik)?$', 'puree', 'obiadek', 'deserek', 'kaszk', 'bialko', 'protein',
  // fruit & veg
  'warzyw', 'wloszczyzn', 'owoc', 'ziemniak', 'batat', 'pomidor', 'ogork', 'ogorek', 'ogoreczk', 'cebul', 'czosn', 'marchew', 'marchw',
  'burak', 'buracz', 'kapust', 'brokul', 'kalafior', 'cukini', 'papryk', 'pietrusz', 'seler', 'salat', 'surowk', 'rukol', 'szpinak',
  'dyni', 'imbir', 'rzodkiew', 'pieczark', 'boczniak', 'grzyb', 'kurki', 'borowik', 'jablk', 'grusz', 'banan', 'pomarancz', 'mandaryn',
  'klementyn', 'cytryn', 'limonk', 'grejpfrut', 'grapefruit', 'pomelo', 'kiwi', 'mango', 'ananas', 'melon', 'arbuz', 'winogron',
  'sliwk', 'brzoskwin', 'morel', 'wisni', 'czeresn', 'truskaw', 'malin', 'borowk', 'jagod', 'porzecz', 'granat', 'awokado', 'kokos',
  'szparag', 'por(?:y|u)?$', 'kalarep', 'koper(?:ek|ku)?$', 'szczypior', 'natk', 'bazyli', 'rzezuch', 'roszponk', 'fenkul', 'karczoch',
  'baklazan', 'figi$', 'liczi', 'marakuj', 'kaki$', 'persymon', 'physalis', 'dymk', 'kielk', 'mikroliscie',
  // household groceries (paper goods, cleaning, laundry — kept like the Android app keeps them)
  'recznik papier', 'papier toalet', 'papiery toalet', 'serwetk', 'folia aluminiow', 'folia spozywcz', 'folia do zywnosci',
  'worki na smieci', 'worek na smieci', 'kapsul[ei]k[ai] do (?:prania|zmywania|zmywark)', 'tabletki do (?:zmywark|prania)',
  'proszek do (?:prania|zmywania)', 'plyn do (?:naczyn|zmywania|prania)', 'plyny do (?:naczyn|zmywania)',
  // food brands that often stand in for the product type ("Produkty Lay's", "Artykuły marki Milka")
  "lay's", 'bonduelle', 'winiary', 'knorr', 'milka', 'kinder', 'mentos', 'alpro', 'haribo', 'wedel', 'wawel', 'lindt', 'nescafe',
  'jacobs', 'tchibo', 'hochland', 'piatnica', 'mlekovita', 'danone', 'hortex', 'tymbark', 'kubus', 'lajkonik', 'sonko', 'lubella',
  'lowicz', 'pudliszki', 'kotlin', 'prymat', 'kamis', 'hipp', 'bobovita', 'gerber', 'nutella', 'oreo', 'lotus', 'm&m', 'snickers',
  'twix', 'prince polo', 'grzeski', 'dr gerard', 'bakalland', 'helio', 'gellwe', 'dr. oetker', 'magnetic', 'goplana', 'kopernik',
  'sokolow', 'krakus', 'tarczynski', 'morliny', 'berlinki', 'zott', 'bakoma', 'almette', 'president', 'delicje', 'ferrero',
  'raffaello', 'merci', 'toffifee', 'skittles', 'maoam', 'chupa chups', 'pringles', 'crunchips', 'red bull',
  'pepsi', 'coca-cola', 'fanta', 'sprite', 'mirinda', '7up', 'kinley', 'schweppes', 'oshee', 'nalecz', 'muszyn', 'cisowianka',
  'zywiec zdr', 'kropla beskidu', 'staropolanka', 'polaris', 'magnesia', 'saguaro', 'primavera',
];

const NON_FOOD_STRONG = [
  // pets
  'karm[aey]$', 'dla (?:psa|psow|kota|kotow|zwierz|ptak|gryzon|szczeni|kociat)', 'pedigree', 'whiskas', 'felix', 'sheba', 'purina',
  'kitekat', 'friskies', 'dentastix', 'gourmet perle', 'zwirek', 'kuwet', 'przysmak(?:i)? dla',
  // baby care, hygiene, cosmetics
  'pieluch', 'pieluszk', 'chusteczk', 'podpask', 'wkladk', 'tampon', 'przewijan',
  'dezodorant', 'antyperspirant', 'roll-on', 'szampon', 'odzywk[ai] do', 'pod prysznic', 'do golenia', 'po goleniu', 'mydl',
  'pasta do zeb', 'szczotecz', 'nici dent', 'jamy ustnej', 'do ust', 'perfum', 'wod[ay] toalet', 'wod[ay] perfum', 'zapach do',
  'krem (?:do|pod|na) (?:twarz|rak|ciala|stop|golenia|protez|oczy|dzien|noc)', 'krem bb', 'balsam (?:do|po)', 'serum', 'maseczk',
  'maska do', 'maska hydro', 'lakier', 'paznokc', 'kosmety', 'makijaz', 'tusz do', 'pomadk', 'blyszczyk', 'esencja tonizuj',
  'pianka do (?:mycia|golenia|wlos|kapieli)', 'maszynk', 'golark', 'micelarn', 'do kapieli', 'kapiel', 'do wlosow', 'stylizuj',
  'modelujac', 'suplement', 'do ciala', 'do mycia', 'myjac', 'do twarzy', 'na usta', 'toner', 'protez', 'corega', 'masc$',
  'nivea', 'rexona', 'gillette', 'colgate', 'blend-a-med', 'sensodyne', 'oral-b', 'listerine', 'elmex', 'elseve', 'garnier', 'ziaja',
  'pantene', 'head & shoulders', 'old spice', 'syoss', 'taft', 'wellaflex', 'loreal', "l'oreal", 'eveline', 'bielenda', 'niuqi',
  'pampers', 'dada extra', 'kuniboo', 'kindii', 'always', 'bioelixire', 'gliss', 'schauma', 'jordan$', 'bepanthen', 'dove',
  // cleaning & laundry (kitchen/dish and laundry capsules are handled as groceries above, excluded here explicitly)
  'plyn do (?!naczyn|zmywania|prania)', 'proszek do (?!prania|zmywania)',
  'tabletki do (?!zmywark|prania)', 'zmywar', 'do tkanin', 'do wc', 'srodek do', 'srodki do', 'do czyszcz', 'czyszcz',
  'odplamiacz', 'wybielacz', 'odswiezacz', 'persil',
  'ariel', 'vizir', 'lenor', 'perwoll', 'bryza', 'lovela', 'domestos', 'vileda', 'coccolino', 'frosch', 'beckmann', 'air wick',
  'ambi pur', 'bref', 'cillit', 'somat', 'calgon', 'vanish', 'silan', 'finish', 'fairy', 'kret$', 'pronto', 'felce azzurra', 'eden$',
  'cif$', 'glade', 'do konserwacji',
  // home, decorations, plants, gadgets, toys
  'znicz', 'wklad olej', 'wklad(?:y)? do', 'swiec', 'lampk', 'led$', 'girland', 'lancuch swietl', 'swietln', 'doniczk', 'w kryzie',
  'w ceramice', 'zabaw', 'lego', 'klocki', 'puzzle', 'pluszak', 'plusz', 'maskotk', 'lalk', 'barbie', 'hot wheels',
  'play-doh', 'ciastolin', 'zuru', 'disney', 'kolejk', 'drewnian', 'imitujac', 'masa (?:plastyczn|sensoryczn)', 'formul[a-z]* 1',
  'parkside', 'silvercrest', 'livarno', 'esmara', 'crivit', 'smukee', 'wild trek', 'zestaw obiadowy', 'sprzet', 'akumulator', 'bateri',
  'zestaw kreatywny', 'ksiazk', 'kolorowank', 'gra planszowa', 'silnik', 'samochodow', 'kaczuszk', 'podkolanowk', 'skarpet',
  'zapalniczk',
];

const NON_FOOD_HEAD = [
  // kitchenware & appliances
  'garn', 'patel', 'minipatel', 'rondel', 'noz', 'sztuc', 'kub(?!us)', 'szklan', 'kielisz', 'filizan', 'talerz', 'misk[ai]$', 'misecz',
  'pojemnik', 'form(?!ul[a-z]* na bazie)', 'blach', 'naczyn', 'salaterk', 'serwis', 'akcesori', 'woreczk', 'wykrawacz', 'lyzk',
  'lopatk[ai]$', 'keksowk', 'tortownic', 'desk', 'stolnic', 'tluczek', 'wyciskar', 'sitk', 'sitek', 'dzban', 'czajnik', 'ekspres',
  'blender', 'mikser', 'robot', 'termorobot', 'frytkownic', 'toster', 'opiekacz', 'gofrownic', 'wolnowar', 'multicooker', 'sokowir',
  'rozdrabniacz', 'odkurzacz', 'zelazk', 'parownic', 'generator', 'suszark', 'prostownic', 'lokowk', 'urzadzen', 'dziadek do',
  // electronics & tools
  'lamp', 'latar', 'zarowk', 'kabel', 'kable', 'ladowar', 'sluchawk', 'glosnik', 'telewizor', 'smartfon', 'telefon', 'tablet',
  'laptop', 'drukar', 'kamer', 'zegar', 'projektor', 'wiertar', 'wkretar', 'mlotowiertar', 'szlifier', 'pila$', 'pilark', 'spawar',
  'klucz', 'narzedz', 'silikon', 'opaski',
  // clothes & accessories
  'koszul', 'spodni', 'legginsy', 'rajstop', 'skarpet', 'bokserk', 'majtk', 'biustonosz', 'pizam', 'bluz', 'kurtk', 'sweter', 'czapk',
  'szalik', 'komin', 'rekawic', 'kapci', 'buty', 'obuwi', 'sniegow', 'kozak', 'torb', 'torebk', 'plecak', 'portfel', 'pasek',
  'saszetk', 'okular', 'bizuter', 'szkatulk', 'kuferek', 'balaklaw',
  // home textiles & cleaning tools
  'posciel', 'komplet', 'przescierad', 'koc$', 'kocyk', 'koldr', 'poduszk', 'poszewk', 'obrus', 'serwet(?!k)', 'bieznik', 'dywan', 'firan',
  'zaslon', 'mata$', 'wycieraczk', 'wieszak', 'mop', 'miotl', 'zmiotk', 'szczotk', 'sciereczk', 'scierk', 'gabk', 'worki(?! na smieci)',
  'folia(?! aluminiow| spozywcz| do zywnosci)', 'rekaw', 'termofor', 'parasol', 'podstawk',
  // toys, stationery
  'pojazd', 'samochod', 'dron', 'kolejk', 'bolid', 'tor ', 'gra$', 'gry$', 'wyrzutni', 'gniotek', 'piasek', 'domek', 'sklep',
  'stoisko', 'koszyk', 'model ', 'zeszyt', 'kredk', 'flamastr', 'marker', 'dlugopis', 'farb', 'plastelin',
  'figurk[ai]? (?!czekolad|z czekolad|mikolaj)', 'figurka (?:pop|teleskop|dinozaur|interaktyw)',
  // plants & decorations
  'poinsecj', 'gwiazda betlejem', 'gwiazda (?!czekol)', 'grudnik', 'anturium', 'cyprys', 'golteri', 'amarylis', 'roslin(?!n)',
  'kwiat', 'storczyk', 'szlumberger', 'kalanchoe', 'vriesea', 'ostrokrzew', 'roza$', 'roze$', 'aranzacj', 'kompozycj', 'wianek',
  'wieniec', 'stroik', 'jodl', 'choink(?![a-z]* z pralin)', 'swierk', 'galazk', 'oslonk', 'nawoz', 'ziemia', 'skrzat', 'drzewko',
  'kurtyn', 'obrecz', 'kula led', 'bombk(?![a-z]* z pralin)', 'kokard', 'dekoracj(?![ae] (?:cukrow|do ciast))', 'ozdob',
  'kalendarz (?:scienn|ksiazkow|adwentowy (?:lego|disney|korean|beauty))',
  // furniture, storage, misc
  'stolek', 'stol$', 'krzesl', 'polk', 'organizer', 'kosz$', 'kosze$', 'pudel', 'pudl', 'opakowan', 'papier(?! toalet| toalety)',
  'sznurek', 'klej', 'tasm', 'nozyczk', 'ksiazecz', 'wklad(?! do (?:zmywark|prania))', 'zawieszk', 'brokat', 'saturator', 'butelk',
  'filtr', 'grzejnik', 'wentylator', 'nawilzacz', 'oczyszczacz', 'waga$', 'termometr', 'pilot', 'antena', 'rower', 'hulajnog',
  'deskorolk', 'sanki', 'narty', 'pilka', 'kask$', 'namiot', 'spiwor', 'materac', 'lorneto', 'mikroskop',
  // cosmetics / cleaning by product-type word
  'plyn(?! do naczyn| do zmywania| do prania)', 'zel (?!do (?:naczyn|zmywania))', 'krem do (?!smarow|picia)', 'balsam', 'mleczko do',
  'kapsulki dolce', 'kapsulki do (?!prania|zmywania|zmywark)', 'puder', 'podklad', 'korektor', 'paletk', 'mgielk',
];

const ALCOHOL = [
  'piw(?:o|a|em)$', 'piwn', 'win(?:o|a)$', 'winiak', 'wodk', 'whisk', 'likier', 'brandy', 'koniak', 'cognac', 'gin$', 'rum$', 'tequil',
  'wermut', 'nalewk', 'prosecco', 'szampan$', 'champagne', 'cydr', 'miod pitny', 'spumante', 'cava$', 'porto$', 'sherry', 'aperol',
  'jagermeister', 'soplica', 'zoladkowa', 'napoj[a-z]* (?:alkohol|winn|piwn)', 'grzaniec', 'radler', 'somersby', 'aperitivo',
  'martini', 'johnnie walker', 'jameson', 'ballantine', 'jack daniel', 'absolut', 'wyborowa', 'finlandia',
  'lubelska (?:cytryn|grejpfrut|wisn|pigw|gruszk)',
];

const WORD_END = '(?![a-z0-9])';

function alternation(stems) {
  return stems.map((s) => (s.endsWith('$') ? `${s.slice(0, -1)}${WORD_END}` : s)).join('|');
}

function anywhere(stems) {
  return new RegExp(`(?:^|[^a-z0-9])(?:${alternation(stems)})`);
}

function atStart(stems) {
  return new RegExp(`^(?:${alternation(stems)})`);
}

const foodAnyRx = anywhere(FOOD_STEMS);
const foodHeadRx = atStart(FOOD_STEMS);
const nonFoodStrongRx = anywhere(NON_FOOD_STRONG);
const nonFoodHeadRx = atStart(NON_FOOD_HEAD);
const alcoholAnyRx = anywhere(ALCOHOL);
const alcoholHeadRx = atStart(ALCOHOL);
const alcoholFreeRx = /bezalkohol|0[,.]0 ?%/;
const zestawRx = /^zestaw/;
const leadingJunkRx = /^[^a-z0-9]+/;
const combiningMarksRx = /[̀-ͯ]/g;

const NEUTRAL_HEAD_RX = new RegExp(
  '^(?:zestaw[a-z]*|produkt[a-z]*|artykul[a-z]*|wszystkie|wybrane|pomysl na\\.*|mix|miks|oferta|paczka|kolekcj[a-z]*|seria|linia|' +
    'asortyment|swiateczn[a-z]*|swiez[a-z]*|mrozon[a-z]*|polsk[a-z]*|domow[a-z]*|klasyczn[a-z]*|tradycyjn[a-z]*|mini|maxi|xxl|' +
    'duz[a-z]*|mal[aey]|nowy|nowe|nowa|ekstra|extra|premium|bio|eko|marki|marek|chlodzon[a-z]*|niechlodzon[a-z]*|pakowan[a-z]*|' +
    `sucha|sucho|mokra)${WORD_END}`
);

const NON_FOOD_LEAFLET_RX =
  /zabaw|non.?food|drogeri|dekoracj|modow|(?:^|[^a-z])moda(?![a-z])|do domu|karta win|(?:^|[^a-z])win[ao]?(?![a-z])|alkohol|whisk|barek|plakat|marzen|^katalog$/;

/** Lowercase, strip Polish diacritics (ł → l, combining marks removed), unescape &amp;. */
export function normalize(text) {
  const lower = String(text ?? '').toLowerCase().replace(/ł/g, 'l');
  return lower.normalize('NFD').replace(combiningMarksRx, '').replace(/&amp;/g, '&');
}

// Anatomical cuts, oils and grains whose "z …" names the product itself rather than a flavour:
// "Filet z kurczaka", "Mielone z łopatki", "Oliwa z oliwek", "Płatki z pszenicy".
const CUT_HEAD_RX =
  /(?:filet|pier[śs]|piers|udka|udo|udziec|pa[łl]ki|podudzi|skrzyde[łl]|skrzyd[łl]|mi[ęe]so|mieso|mielon|stek|w[ąa]tr[óo]b|watrob|serca|[żz]o[łl][ąa]dk|zoladk|olej|oliwa|p[łl]atki|platki|m[ąa]ka|maka|kasza|kluski|makaron)\w*\s*$/i;

const FLAVOUR_TAIL_RX = /\b(?:o smaku|smak|z dodatkiem|nadzieni\w*|w polewie)\b.*$/i;
const WITH_TAIL_RX = /\s+(?:z|ze)\s+.*$/i;

/**
 * The product a leaflet title is really about, without the flavour / filling / seasoning list it
 * tacks on: "Ser Koryciński swojski Zarzeccy: … pomidor, bazylia, czosnek" is a cheese, not a
 * tomato, and "Chleb z musztardą francuską" is bread, not mustard. Cuts and oils keep their "z …"
 * because that part names the product ("Filet z kurczaka").
 */
export function productHead(name) {
  const raw = String(name ?? '').trim();
  let head = raw.split(':')[0].replace(FLAVOUR_TAIL_RX, '');
  const withTail = WITH_TAIL_RX.exec(head);
  if (withTail && !CUT_HEAD_RX.test(head.slice(0, withTail.index))) {
    head = head.slice(0, withTail.index);
  }
  return head.trim() || raw;
}

/** Classifies a Blix offer name as 'FOOD' | 'NON_FOOD' | 'ALCOHOL' | 'UNKNOWN'. */
export function classify(productName) {
  const n = normalize(productName).replace(leadingJunkRx, '');
  if (!n) return 'UNKNOWN';
  if (nonFoodStrongRx.test(n)) return 'NON_FOOD';
  const alcoholFree = alcoholFreeRx.test(n);

  let head = n;
  let hadNeutralHead = false;
  for (let i = 0; i < 4; i++) {
    if (NEUTRAL_HEAD_RX.test(head)) {
      head = head.replace(NEUTRAL_HEAD_RX, '').replace(leadingJunkRx, '');
      hadNeutralHead = true;
    }
  }
  if (nonFoodHeadRx.test(head)) return 'NON_FOOD';
  if (!alcoholFree && alcoholHeadRx.test(head)) return 'ALCOHOL';
  if (foodHeadRx.test(head)) return 'FOOD';
  if (alcoholFree) return 'FOOD';
  if (alcoholAnyRx.test(n)) return 'ALCOHOL';
  if (foodAnyRx.test(n)) return 'FOOD';
  if (hadNeutralHead && zestawRx.test(n)) return 'NON_FOOD';
  return 'UNKNOWN';
}

/** Leaflets that are clearly not groceries (toys, drugstore, non-food, alcohol catalogues). */
export function isNonFoodLeaflet(leafletName) {
  return NON_FOOD_LEAFLET_RX.test(normalize(leafletName).trim());
}

const MOSTLY_FOOD_RATIO = 0.5;

/**
 * Which offers of one leaflet to keep. Food is always kept; names the classifier can't place are
 * kept only when the leaflet is mostly groceries (the weekly food gazetka), and dropped in
 * catalogues that are mostly toys, home goods or cosmetics.
 */
export function selectGroceries(names) {
  const kinds = names.map((n) => classify(n));
  const known = kinds.filter((k) => k !== 'UNKNOWN').length;
  const food = kinds.filter((k) => k === 'FOOD').length;
  const mostlyFood = known > 0 && food / known >= MOSTLY_FOOD_RATIO;
  return kinds.map((k) => k === 'FOOD' || (k === 'UNKNOWN' && mostlyFood));
}

const sizeRx = new RegExp(`(\\d+(?:[.,]\\d+)?) ?(kg|g|ml|l)${WORD_END}`);
const piecesRx = new RegExp(`(\\d+) ?(?:szt|sztuk)${WORD_END}`);
const multipackRx = new RegExp(`(\\d+) ?(?:x|-pak|pak)${WORD_END}`);

/** Pack size written in the name ("… 500 g", "… 4-pak 500 ml", "… 10 szt."), or null. */
export function parsePackSize(productName) {
  const n = normalize(productName);
  const multiplierMatch = multipackRx.exec(n);
  const multiplierRaw = multiplierMatch ? Number(multiplierMatch[1]) : NaN;
  const multiplier = multiplierRaw >= 2 && multiplierRaw <= 48 ? multiplierRaw : 1;

  const sizeMatch = sizeRx.exec(n);
  if (sizeMatch) {
    const value = Number(sizeMatch[1].replace(',', '.'));
    if (value > 0) {
      let qty = value;
      let unitCode = sizeMatch[2];
      if (unitCode === 'kg') {
        qty = value * 1000;
        unitCode = 'g';
      } else if (unitCode === 'l') {
        qty = value * 1000;
        unitCode = 'ml';
      }
      return { qty: qty * multiplier, unitCode };
    }
  }

  const piecesMatch = piecesRx.exec(n);
  if (piecesMatch) {
    const value = Number(piecesMatch[1]);
    if (value > 0) return { qty: value * multiplier, unitCode: 'pcs' };
  }

  return null;
}

// ---------------------------------------------------------------------------
// Ingredient matchers — 100+ Polish grocery categories, including household items.
// Offers that don't map to any of these are still groceries (ingredientId: "") as long as
// classify()/selectGroceries() keeps them — matching the Android app's LiveCatalogSync.
// ---------------------------------------------------------------------------

// Deli/cold-cut & cooked-meat terms that must NOT match raw-meat matchers (e.g. "Schab pieczony" is
// a ready-to-eat roast, not raw pork loin on promo).
const DELI_EXCLUDE_RX = /pieczon|w[ęe]dzon|plastr|w[ęe]dlin|kabanos|par[óo]w|kie[łl]bas/i;

/**
 * Sweets, snacks, teas, cheeses and baked goods that merely *name* a fruit, vegetable or condiment.
 * Tested against the full offer name (not the head), so "Batonik … banan-jabłko" is never a banana
 * and "Chipsy miód na ostro" is never honey.
 */
const LOOKALIKE_EXCLUDE_RX =
  /baton|mleczko|ptasie|alpejskie|chips|chrupk|herbat|[śs]led[źz]|sledz|\bser\b|chleb|bu[łl]k|bagiet/i;

export const INGREDIENT_MATCHERS = [
  // meat & poultry
  { id: 'chicken_fillet', packQty: 1000, unit: 'g', refPrice: 13.49, nameUk: 'Куряче філе', include: [/filet z piersi/i, /pier[śs] z kurczaka/i, /mi[ęe]so z piersi kurczaka/i], exclude: [/karm/i, /pies/i, /kot/i, /zupk/i, DELI_EXCLUDE_RX] },
  { id: 'chicken_wings', packQty: 1000, unit: 'g', refPrice: 10.99, nameUk: "Крильця курячі", include: [/skrzyd[łl]k[ao]/i, /skrzyd[łl]a z kurczaka/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'chicken_drumsticks', packQty: 1000, unit: 'g', refPrice: 9.99, nameUk: 'Гомілка куряча', include: [/podudzi/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'whole_chicken', packQty: 1000, unit: 'g', refPrice: 15.99, nameUk: 'Курка ціла', include: [/kurczak(?: cal| grillow| z rusztu)/i, /\bkurczak\b/i], exclude: [/filet/i, /piers/i, /karm/i, /zupk/i, DELI_EXCLUDE_RX] },
  { id: 'turkey_breast_fillet', packQty: 1000, unit: 'g', refPrice: 15.99, nameUk: 'Індичка', include: [/\bindyk/i, /z indyka/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'minced_meat', packQty: 500, unit: 'g', refPrice: 12.49, nameUk: "Фарш м'ясний", include: [/mi[ęe]so mielone/i, /mielon[ae] z [łl]opatki/i, /mielon[ae] wieprzow/i], exclude: [/karm/i] },
  { id: 'pork_loin', packQty: 1000, unit: 'g', refPrice: 14.99, nameUk: 'Свинина свіжа', include: [/schab wieprzow/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'pork_neck', packQty: 1000, unit: 'g', refPrice: 15.99, nameUk: 'Свиняча шия', include: [/kark[óo]wka wieprzow/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'pork_shoulder', packQty: 1000, unit: 'g', refPrice: 13.99, nameUk: 'Свиняча лопатка', include: [/[łl]opatka wieprzow/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'pork_ribs', packQty: 1000, unit: 'g', refPrice: 16.99, nameUk: 'Свинячі реберця', include: [/[żz]eberka wieprzow/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'beef_meat', packQty: 1000, unit: 'g', refPrice: 22.99, nameUk: 'Яловичина', include: [/wo[łl]owin/i, /udziec wo[łl]ow/i, /gulaszow[ae] wo[łl]ow/i], exclude: [/karm/i, /mielon/i, DELI_EXCLUDE_RX] },
  { id: 'veal_meat', packQty: 1000, unit: 'g', refPrice: 24.99, nameUk: 'Телятина', include: [/ciel[ęe]cin/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'bacon_ham', packQty: 200, unit: 'g', refPrice: 8.99, nameUk: 'Шинка / Бекон', include: [/boczek/i, /szynka/i, /pol[ęe]dwica sopocka/i], exclude: [/karm/i, /chips/i] },
  { id: 'pork_ham_cooked', packQty: 150, unit: 'g', refPrice: 7.49, nameUk: 'Шинка в нарізці', include: [/szynka w plastrach/i, /szynka plastry/i], exclude: [/karm/i] },
  { id: 'sausage', packQty: 400, unit: 'g', refPrice: 11.99, nameUk: 'Ковбаски / Сосиски', include: [/kie[łl]basa/i, /par[óo]wki/i, /kabanos/i], exclude: [/karm/i] },
  { id: 'pate_liver', packQty: 125, unit: 'g', refPrice: 4.49, nameUk: 'Паштет', include: [/pasztet/i], exclude: [/karm/i] },
  // burgers & hot dogs
  { id: 'burger_buns', packQty: 4, unit: 'pcs', refPrice: 5.99, nameUk: 'Булочки для бургерів', include: [/bu[łl]k[ai] (?:do|na) burger/i, /bu[łl]ecz(?:ka|ki) (?:do|na) burger/i], exclude: [] },
  { id: 'hotdog_buns', packQty: 4, unit: 'pcs', refPrice: 5.49, nameUk: 'Булочки для хот-догів', include: [/bu[łl]k[ai] (?:do|na) hot ?dog/i], exclude: [] },
  { id: 'burger_patties', packQty: 400, unit: 'g', refPrice: 12.99, nameUk: 'Котлети для бургерів', include: [/kotlet[ya]? (?:do|na) burger/i, /burgery wo[łl]owe/i], exclude: [/karm/i] },
  { id: 'garlic_sauce', packQty: 250, unit: 'ml', refPrice: 4.99, nameUk: 'Соус часниковий', include: [/sos czosnkow/i], exclude: [] },
  { id: 'bbq_sauce', packQty: 250, unit: 'ml', refPrice: 5.49, nameUk: 'Соус барбекю', include: [/sos bbq/i, /sos barbecue/i], exclude: [] },
  { id: 'burger_sauce', packQty: 250, unit: 'ml', refPrice: 5.49, nameUk: 'Соус бургер', include: [/sos (?:do )?burger/i], exclude: [] },
  // fish & seafood
  { id: 'salmon_fish', packQty: 250, unit: 'g', refPrice: 16.99, nameUk: 'Лосось / Риба', include: [/\b[łl]oso[śs]\b/i, /filet z dorsza/i, /filet z miruny/i], exclude: [/karm/i] },
  { id: 'tuna_canned', packQty: 160, unit: 'g', refPrice: 6.99, nameUk: 'Тунець консервований', include: [/\btu[ńn]czyk\b/i], exclude: [/karm/i, /kot/i] },
  { id: 'herring_fish', packQty: 200, unit: 'g', refPrice: 7.49, nameUk: 'Оселедець', include: [/[śs]led[źz]/i], exclude: [] },
  { id: 'fish_fingers', packQty: 250, unit: 'g', refPrice: 9.99, nameUk: 'Рибні палички', include: [/paluszk[io] rybn/i], exclude: [] },
  { id: 'shrimp_seafood', packQty: 200, unit: 'g', refPrice: 15.99, nameUk: 'Креветки', include: [/krewetk/i], exclude: [] },
  // dairy & eggs
  { id: 'butter', packQty: 200, unit: 'g', refPrice: 7.49, nameUk: 'Масло вершкове 82%', include: [/\bmas[łl]o\b/i], exclude: [/orzechow/i, /migda[łl]/i, /cia[łl]a/i, /kosmet/i, /maselnicz/i] },
  { id: 'milk', packQty: 1000, unit: 'ml', refPrice: 3.99, nameUk: 'Молоко свіже 1 л', include: [/\bmleko\b/i], exclude: [/kokosow/i, /zag[ęe]szcz/i, /proszk/i, /modyfikow/i, /czekolad/i, /do cia[łl]a/i, /czyszcz/i] },
  { id: 'eggs', packQty: 10, unit: 'pcs', refPrice: 10.49, nameUk: 'Яйця курячі 10 шт', include: [/\bjaja\b/i, /\bjajka\b/i], exclude: [/czekolad/i, /kinder/i, /niespodzian/i, /majonez/i, /makaron/i] },
  { id: 'twarog', packQty: 250, unit: 'g', refPrice: 5.49, nameUk: 'Сир кисломолочний', include: [/twar[óo]g/i, /ser bia[łl]y/i, /serek wiejski/i], exclude: [/sernik/i] },
  // Polish ripened cheeses are sold under their regional name ("Ser Koryciński", "Ser Tylżycki"),
  // so matching only "ser żółty" left them to be mis-picked by whatever their flavour list named.
  { id: 'hard_cheese', packQty: 300, unit: 'g', refPrice: 11.99, nameUk: 'Сир твердий', include: [/ser koryci[ńn]sk/i, /ser podlask/i, /ser rycki/i, /ser liliput/i, /ser maasdam/i, /ser radamer/i, /ser tyl[żz]yck/i, /ser dziugas/i, /ser bursztyn/i, /ser gouda/i, /ser edam/i, /ser salami/i, /ser morsk/i, /ser kr[óo]lewsk/i, /ser [żz][óo][łl]t/i, /ser w plastr/i, /ser w kawa[łl]k/i], exclude: [/topion/i, /ple[śs]niow/i] },
  { id: 'cheddar', packQty: 200, unit: 'g', refPrice: 9.99, nameUk: 'Сир чедер', include: [/cheddar/i], exclude: [] },
  { id: 'mozzarella', packQty: 125, unit: 'g', refPrice: 4.99, nameUk: 'Моцарела', include: [/mozzarella/i], exclude: [/pizza/i] },
  { id: 'parmesan', packQty: 150, unit: 'g', refPrice: 11.99, nameUk: 'Пармезан', include: [/parmigiano/i, /parmezan/i, /grana padano/i], exclude: [] },
  { id: 'feta_cheese', packQty: 200, unit: 'g', refPrice: 6.49, nameUk: 'Сир фета', include: [/ser feta/i, /ser sa[łl]atkow/i], exclude: [] },
  { id: 'cream_cheese', packQty: 150, unit: 'g', refPrice: 4.99, nameUk: 'Крем-сир', include: [/serek [śs]mietankow/i, /\balmette\b/i, /\bphiladelphia\b/i], exclude: [] },
  { id: 'mascarpone', packQty: 250, unit: 'g', refPrice: 9.99, nameUk: 'Маскарпоне', include: [/mascarpone/i], exclude: [/ciast/i] },
  { id: 'sour_cream', packQty: 330, unit: 'g', refPrice: 5.99, nameUk: 'Сметана', include: [/[śs]mietana\s*1[28]%/i, /[śs]mietana/i], exclude: [/lod/i, /chips/i, /sos/i] },
  { id: 'cream_30', packQty: 250, unit: 'ml', refPrice: 5.99, nameUk: 'Вершки 30%', include: [/[śs]mietanka 30/i, /[śs]mietanka 36/i, /[śs]mietanka krem[óo]wk/i], exclude: [] },
  { id: 'yogurt', packQty: 400, unit: 'g', refPrice: 5.49, nameUk: 'Йогурт натуральний', include: [/jogurt naturalny/i, /jogurt grecki/i, /skyr/i], exclude: [/pitny/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'kefir', packQty: 400, unit: 'g', refPrice: 3.49, nameUk: 'Кефір', include: [/\bkefir/i, /ma[śs]lank/i], exclude: [/owocow/i, /truskaw/i, /malin/i, /smak/i] },
  // vegetables
  { id: 'potatoes', packQty: 1000, unit: 'g', refPrice: 6.49, nameUk: 'Картопля', include: [/\bziemniaki\b/i], exclude: [/chips/i, /frytk/i, /puree/i] },
  { id: 'tomatoes', packQty: 1000, unit: 'g', refPrice: 8.99, nameUk: 'Помідори свіжі', include: [/\bpomidory\b/i, /\bpomidor\b/i], exclude: [/passata/i, /koncentrat/i, /ketchup/i, /sos/i, /zupa/i, /pusz/i, /suszon/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'cherry_tomatoes', packQty: 250, unit: 'g', refPrice: 7.99, nameUk: 'Помідори чері', include: [/pomidor(?:y|ki) koktajlow/i, /pomidorki cherry/i], exclude: [] },
  { id: 'cucumber', packQty: 1000, unit: 'g', refPrice: 6.49, nameUk: 'Огірки свіжі', include: [/\bog[óo]rki\b/i, /\bog[óo]rek\b/i], exclude: [/kiszon/i, /konserwow/i, /korniszon/i] },
  { id: 'mushrooms', packQty: 500, unit: 'g', refPrice: 7.49, nameUk: 'Печериці свіжі', include: [/\bpieczarki\b/i], exclude: [/marynowan/i, /sos/i, /zupa/i] },
  { id: 'onion', packQty: 1000, unit: 'g', refPrice: 4.49, nameUk: 'Цибуля', include: [/\bcebula\b/i], exclude: [/chips/i, /pra[żz]on/i] },
  { id: 'garlic', packQty: 1, unit: 'pcs', refPrice: 3.49, nameUk: 'Часник', include: [/\bczosnek\b/i], exclude: [/sos/i, /granulowan/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'carrot', packQty: 1000, unit: 'g', refPrice: 4.29, nameUk: 'Морква', include: [/\bmarchew/i], exclude: [/sok/i, /nektar/i] },
  { id: 'cabbage', packQty: 1000, unit: 'g', refPrice: 5.49, nameUk: 'Капуста свіжа', include: [/\bkapusta\b/i], exclude: [/kiszon/i] },
  { id: 'broccoli', packQty: 1, unit: 'pcs', refPrice: 6.99, nameUk: 'Броколі', include: [/\bbroku[łl]\b/i], exclude: [] },
  { id: 'cauliflower', packQty: 1, unit: 'pcs', refPrice: 6.49, nameUk: 'Цвітна капуста', include: [/kalafior/i], exclude: [] },
  { id: 'bell_pepper', packQty: 1000, unit: 'g', refPrice: 6.99, nameUk: 'Перець солодкий', include: [/papryka czerwon/i, /papryka [żz][óo][łl]t/i], exclude: [/chips/i, /mielon/i] },
  { id: 'spinach', packQty: 200, unit: 'g', refPrice: 5.49, nameUk: 'Шпинат', include: [/\bszpinak\b/i], exclude: [] },
  { id: 'lettuce', packQty: 1, unit: 'pcs', refPrice: 4.49, nameUk: 'Салат', include: [/sa[łl]ata/i], exclude: [/surowk/i] },
  { id: 'beetroot', packQty: 1000, unit: 'g', refPrice: 4.99, nameUk: 'Буряк', include: [/\bburak/i], exclude: [/kiszon/i] },
  { id: 'zucchini', packQty: 1000, unit: 'g', refPrice: 5.49, nameUk: 'Кабачок / Цукіні', include: [/\bcukini/i, /\bkabaczek/i], exclude: [] },
  { id: 'pumpkin', packQty: 1000, unit: 'g', refPrice: 5.99, nameUk: 'Гарбуз', include: [/\bdyni[a-z]*\b/i], exclude: [] },
  { id: 'ginger', packQty: 1000, unit: 'g', refPrice: 3.99, nameUk: 'Імбир', include: [/\bimbir/i], exclude: [/herbat/i, /piernicz/i] },
  { id: 'sweet_potato', packQty: 1000, unit: 'g', refPrice: 7.99, nameUk: 'Батат', include: [/\bbataty?\b/i], exclude: [] },
  { id: 'leek_vegetable', packQty: 1, unit: 'pcs', refPrice: 4.49, nameUk: 'Порей', include: [/\bpor(?:y|u)?\b/i], exclude: [/sok/i] },
  { id: 'celeriac', packQty: 1, unit: 'pcs', refPrice: 5.49, nameUk: 'Коренева селера', include: [/seler korzeniow/i], exclude: [] },
  // fruit
  { id: 'avocado', packQty: 1, unit: 'pcs', refPrice: 5.99, nameUk: 'Авокадо', include: [/\bawokado\b/i], exclude: [/olej/i, /krem/i] },
  { id: 'banana', packQty: 1000, unit: 'g', refPrice: 6.99, nameUk: 'Банани', include: [/\bbanany\b/i, /\bbanan\b/i], exclude: [/sok/i, /nektar/i, /mus/i, /chips/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'apples', packQty: 1000, unit: 'g', refPrice: 4.99, nameUk: 'Яблука польські', include: [/\bjab[łl]ka\b/i], exclude: [/sok/i, /ocet/i, /mus/i] },
  { id: 'pear', packQty: 1000, unit: 'g', refPrice: 6.49, nameUk: 'Груші', include: [/\bgruszk/i], exclude: [/sok/i, /nap[óo]j/i, /mus/i, /piwo/i, /deser/i] },
  { id: 'mandarin', packQty: 1000, unit: 'g', refPrice: 6.49, nameUk: 'Мандарини', include: [/mandarynk/i, /klementynk/i], exclude: [] },
  { id: 'plum', packQty: 1000, unit: 'g', refPrice: 5.99, nameUk: 'Сливи', include: [/\b[śs]liwk/i], exclude: [/suszon/i, /powid[łl]/i, /d[żz]em/i, /czekolad/i, /schab/i, /piernicz/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'peach', packQty: 1000, unit: 'g', refPrice: 6.99, nameUk: 'Персики', include: [/brzoskwin/i, /nektarynk/i], exclude: [/sok/i, /nektar/i, /nap[óo]j/i, /pusz/i, /jogurt/i, /serek/i] },
  { id: 'berries', packQty: 250, unit: 'g', refPrice: 11.99, nameUk: 'Лохина / Полуниця', include: [/bor[óo]wk/i, /truskawk/i, /malin/i], exclude: [/d[żz]em/i, /sok/i, /jogurt/i, /herbat/i, /[żz]elk/i, /cukierk/i, /galaretk/i, /kisiel/i, /syrop/i, /serek/i, /budy[nń]/i, /\blody\b/i, /\bmus\b/i, /nap[óo]j/i, /p[łl]atk/i, /mro[źz]na/i] },
  { id: 'lemon', packQty: 1000, unit: 'g', refPrice: 5.99, nameUk: 'Лимон', include: [/\bcytryn[ya]\b/i], exclude: [/sok/i, /herbat/i] },
  { id: 'lime', packQty: 1, unit: 'pcs', refPrice: 3.99, nameUk: 'Лайм', include: [/\blimonk/i], exclude: [/sok/i] },
  { id: 'orange', packQty: 1000, unit: 'g', refPrice: 6.49, nameUk: 'Апельсини', include: [/pomara[ńn]cz/i], exclude: [/sok/i, /nektar/i, /nap[óo]j/i, /herbat/i, /delicj/i, /galaretk/i, /ciast/i, /piwo/i, /serek/i, /izotonik/i, /fanta/i, /kaczka/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'grapes', packQty: 1000, unit: 'g', refPrice: 9.99, nameUk: 'Виноград', include: [/winogron/i], exclude: [/sok/i] },
  { id: 'watermelon', packQty: 1000, unit: 'g', refPrice: 12.99, nameUk: 'Кавун', include: [/arbuz/i], exclude: [] },
  { id: 'pineapple', packQty: 1, unit: 'pcs', refPrice: 8.99, nameUk: 'Ананас', include: [/ananas/i], exclude: [/sok/i] },
  { id: 'kiwi', packQty: 1, unit: 'pcs', refPrice: 7.99, nameUk: 'Ківі', include: [/\bkiwi\b/i], exclude: [] },
  { id: 'mango_fruit', packQty: 1, unit: 'pcs', refPrice: 7.99, nameUk: 'Манго', include: [/\bmango\b/i], exclude: [] },
  { id: 'pomegranate_fruit', packQty: 1, unit: 'pcs', refPrice: 8.99, nameUk: 'Гранат', include: [/\bgranat(?:y)?\b/i], exclude: [/p[łl]yn/i, /balsam/i, /sok/i, /nektar/i, /nap[óo]j/i, /herbat/i] },
  { id: 'grapefruit_fruit', packQty: 1, unit: 'pcs', refPrice: 6.99, nameUk: 'Грейпфрут', include: [/grejpfrut/i, /grapefruit/i], exclude: [/sok/i] },
  { id: 'pomelo_fruit', packQty: 1, unit: 'pcs', refPrice: 8.99, nameUk: 'Помело', include: [/\bpomelo\b/i], exclude: [] },
  { id: 'persimmon_fruit', packQty: 1, unit: 'pcs', refPrice: 8.99, nameUk: 'Хурма', include: [/\bkaki\b/i, /persymon/i], exclude: [] },
  // pantry & grains
  { id: 'pasta', packQty: 500, unit: 'g', refPrice: 6.49, nameUk: 'Макарони / Паста', include: [/\bmakaron\b/i, /\bspaghetti\b/i], exclude: [/makaronik/i, /zupk/i] },
  { id: 'rice', packQty: 400, unit: 'g', refPrice: 6.29, nameUk: 'Рис', include: [/\bry[żz]\b/i], exclude: [/wafle/i, /nap[óo]j/i, /mleko/i] },
  { id: 'buckwheat', packQty: 400, unit: 'g', refPrice: 5.99, nameUk: 'Гречка', include: [/kasza gryczana/i], exclude: [] },
  { id: 'oatmeal', packQty: 500, unit: 'g', refPrice: 4.99, nameUk: 'Вівсяні пластівці', include: [/p[łl]atki owsiane/i], exclude: [/ciastk/i, /baton/i] },
  { id: 'flour', packQty: 1000, unit: 'g', refPrice: 3.99, nameUk: 'Борошно пшеничне', include: [/\bm[ąa]ka\b/i], exclude: [] },
  { id: 'sugar', packQty: 1000, unit: 'g', refPrice: 4.49, nameUk: 'Цукор', include: [/\bcukier\b/i], exclude: [/cukierk/i, /puder/i] },
  { id: 'powdered_sugar', packQty: 400, unit: 'g', refPrice: 3.99, nameUk: 'Цукрова пудра', include: [/cukier puder/i], exclude: [] },
  { id: 'cocoa', packQty: 150, unit: 'g', refPrice: 6.99, nameUk: 'Какао', include: [/\bkakao\b/i], exclude: [/ciast/i, /wafel/i, /czekolad/i, /kulki/i, /nap[óo]j/i, /rogal/i, /croissant/i] },
  { id: 'vanilla_sugar', packQty: 16, unit: 'g', refPrice: 1.49, nameUk: 'Цукор ванільний', include: [/cukier wanilio/i], exclude: [] },
  { id: 'fresh_yeast', packQty: 100, unit: 'g', refPrice: 2.49, nameUk: 'Дріжджі', include: [/dro[żz]d[żz]e/i], exclude: [] },
  { id: 'baking_powder', packQty: 30, unit: 'g', refPrice: 1.99, nameUk: 'Розпушувач', include: [/proszek do pieczenia/i, /soda oczyszczona/i], exclude: [] },
  { id: 'breadcrumbs', packQty: 400, unit: 'g', refPrice: 3.49, nameUk: 'Панірувальні сухарі', include: [/bu[łl]ka tarta/i, /panierk/i], exclude: [] },
  { id: 'rice_noodles', packQty: 200, unit: 'g', refPrice: 5.99, nameUk: 'Рисова локшина', include: [/makaron ry[żz]ow/i, /makaron udon/i, /makaron chow mein/i], exclude: [] },
  { id: 'gnocchi', packQty: 500, unit: 'g', refPrice: 5.49, nameUk: 'Ньокі / Копитка', include: [/\bgnocchi\b/i, /\bkopytka\b/i], exclude: [] },
  { id: 'cornmeal', packQty: 400, unit: 'g', refPrice: 4.29, nameUk: 'Кукурудзяна крупа', include: [/kasza kukurydzian/i, /\bpolenta\b/i], exclude: [] },
  { id: 'canned_beans', packQty: 400, unit: 'g', refPrice: 3.99, nameUk: 'Квасоля консервована', include: [/fasola czerwona/i, /fasola bia[łl]a/i], exclude: [] },
  { id: 'chickpeas', packQty: 400, unit: 'g', refPrice: 4.29, nameUk: 'Нут', include: [/ciecierzyc/i], exclude: [] },
  { id: 'corn', packQty: 340, unit: 'g', refPrice: 3.49, nameUk: 'Кукурудза консервована', include: [/kukurydza konserwow/i], exclude: [] },
  { id: 'canned_green_peas', packQty: 400, unit: 'g', refPrice: 3.49, nameUk: 'Горошок консервований', include: [/groszek konserwow/i], exclude: [] },
  { id: 'canned_tomatoes', packQty: 400, unit: 'g', refPrice: 4.49, nameUk: 'Томати у власному соку', include: [/pomidory krojone/i, /pomidory pelati/i, /pomidory ca[łl]e w puszce/i], exclude: [] },
  { id: 'tomato_passata', packQty: 500, unit: 'g', refPrice: 6.29, nameUk: 'Томатна пасата', include: [/passata/i, /przecier pomidorow/i, /koncentrat pomidorow/i], exclude: [] },
  { id: 'olives', packQty: 150, unit: 'g', refPrice: 5.49, nameUk: 'Оливки', include: [/\boliwki\b/i], exclude: [] },
  // condiments & oils
  { id: 'oil', packQty: 1000, unit: 'ml', refPrice: 9.89, nameUk: 'Олія ріпакова / соняшникова', include: [/olej rzepakow/i, /olej s[łl]onecznikow/i, /olej kujawski/i], exclude: [/silnik/i] },
  { id: 'soy_sauce', packQty: 150, unit: 'ml', refPrice: 6.99, nameUk: 'Соєвий соус', include: [/sos sojow/i], exclude: [] },
  { id: 'pesto', packQty: 190, unit: 'g', refPrice: 6.99, nameUk: 'Соус песто', include: [/\bpesto\b/i], exclude: [] },
  { id: 'ketchup', packQty: 480, unit: 'g', refPrice: 6.49, nameUk: 'Кетчуп', include: [/ketchup/i], exclude: [] },
  { id: 'mayo', packQty: 400, unit: 'g', refPrice: 7.49, nameUk: 'Майонез', include: [/majonez/i], exclude: [] },
  { id: 'mustard', packQty: 185, unit: 'g', refPrice: 3.99, nameUk: 'Гірчиця', include: [/musztard/i], exclude: [LOOKALIKE_EXCLUDE_RX] },
  { id: 'spirit_vinegar', packQty: 500, unit: 'ml', refPrice: 3.49, nameUk: 'Оцет', include: [/\bocet\b/i], exclude: [] },
  { id: 'honey', packQty: 400, unit: 'g', refPrice: 14.99, nameUk: 'Мед', include: [/\bmi[óo]d\b/i], exclude: [/pitny/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'pickles', packQty: 400, unit: 'g', refPrice: 6.49, nameUk: 'Квашені огірки', include: [/og[óo]rki kiszon/i], exclude: [] },
  { id: 'sauerkraut', packQty: 500, unit: 'g', refPrice: 4.99, nameUk: 'Квашена капуста', include: [/kapusta kiszon/i], exclude: [] },
  { id: 'zurek_starter', packQty: 500, unit: 'ml', refPrice: 3.99, nameUk: 'Закваска на журек', include: [/zakwas na [żz]urek/i, /[żz]urek domowy/i], exclude: [] },
  { id: 'stock_cubes', packQty: 60, unit: 'g', refPrice: 2.99, nameUk: 'Кубики бульйонні', include: [/kostk[ai] bulion/i, /bulion w kostk/i], exclude: [] },
  { id: 'instant_soup', packQty: 60, unit: 'g', refPrice: 2.49, nameUk: 'Суп в пакетику', include: [/zupa w (?:torebce|proszku)/i, /zupka chinska/i], exclude: [] },
  // frozen
  { id: 'pierogi_frozen', packQty: 400, unit: 'g', refPrice: 8.99, nameUk: 'Вареники / Pierogi', include: [/\bpierogi\b/i], exclude: [] },
  { id: 'frozen_fries', packQty: 1000, unit: 'g', refPrice: 7.99, nameUk: 'Фрі заморожена', include: [/\bfrytki\b/i], exclude: [/chips/i] },
  { id: 'frozen_stir_fry_vegetables', packQty: 450, unit: 'g', refPrice: 5.49, nameUk: 'Овочева мішанка заморожена', include: [/mrozon[ae] warzyw/i, /mieszanka warzywna mrozon/i], exclude: [] },
  // bakery
  { id: 'bread', packQty: 500, unit: 'g', refPrice: 5.49, nameUk: 'Хліб', include: [/\bchleb\b/i], exclude: [] },
  { id: 'baguette', packQty: 250, unit: 'g', refPrice: 3.49, nameUk: 'Багет', include: [/bagiet/i], exclude: [] },
  { id: 'croissant', packQty: 4, unit: 'pcs', refPrice: 6.99, nameUk: 'Круасан', include: [/croissant/i, /rogal(?:ik)?/i], exclude: [] },
  { id: 'tortilla', packQty: 6, unit: 'pcs', refPrice: 5.99, nameUk: 'Тортилья', include: [/\btortill/i, /wrapy pszenne/i], exclude: [] },
  // snacks
  { id: 'potato_chips_salted', packQty: 150, unit: 'g', refPrice: 6.99, nameUk: 'Чіпси', include: [/\bchipsy\b/i], exclude: [/frytk/i] },
  { id: 'popcorn_snack', packQty: 100, unit: 'g', refPrice: 3.99, nameUk: 'Попкорн', include: [/popcorn/i], exclude: [] },
  { id: 'walnuts', packQty: 150, unit: 'g', refPrice: 8.99, nameUk: 'Горіхи', include: [/orzechy w[łl]oski/i, /orzechy nerkowc/i], exclude: [] },
  { id: 'milk_chocolate', packQty: 100, unit: 'g', refPrice: 5.99, nameUk: 'Шоколад', include: [/czekolad[a-z]* (?:mleczna|gorzka|biala)/i, /\btablic[za]ka czekolad/i], exclude: [/gorac[ae] czekolad/i] },
  { id: 'crackers', packQty: 200, unit: 'g', refPrice: 4.49, nameUk: 'Крекери', include: [/krakers/i], exclude: [] },
  { id: 'butter_biscuits', packQty: 200, unit: 'g', refPrice: 5.49, nameUk: 'Печиво', include: [/herbatnik/i, /\bciastka\b/i], exclude: [] },
  // drinks
  { id: 'coffee', packQty: 250, unit: 'g', refPrice: 19.99, nameUk: 'Кава мелена / зернова', include: [/kawa mielona/i, /kawa ziarnista/i], exclude: [/rozpuszczaln/i, /nap[óo]j/i] },
  { id: 'tea', packQty: 100, unit: 'g', refPrice: 9.99, nameUk: 'Чай', include: [/\bherbata\b/i], exclude: [/napar do kapieli/i] },
  { id: 'cola_drink', packQty: 1000, unit: 'ml', refPrice: 5.99, nameUk: 'Кола', include: [/coca-cola/i, /pepsi/i, /\bcola\b/i], exclude: [] },
  { id: 'juice', packQty: 1000, unit: 'ml', refPrice: 7.49, nameUk: 'Сік', include: [/\bsok\b/i, /\bsoki\b/i], exclude: [/wyciskarka/i] },
  { id: 'water', packQty: 1500, unit: 'ml', refPrice: 2.49, nameUk: 'Вода мінеральна', include: [/woda niegazowana/i, /woda [źz]r[óo]dlana/i, /woda gazowana/i, /woda mineralna/i], exclude: [] },
  { id: 'energy_drink', packQty: 250, unit: 'ml', refPrice: 4.99, nameUk: 'Енергетичний напій', include: [/red bull/i, /napoj energetyczny/i], exclude: [] },
  { id: 'coconut_milk', packQty: 400, unit: 'ml', refPrice: 6.49, nameUk: 'Кокосове молоко', include: [/mleczko kokosow/i, /mleko kokosow/i], exclude: [] },
  // household groceries
  { id: 'paper_towels', packQty: 2, unit: 'pcs', refPrice: 6.99, nameUk: 'Паперові рушники', include: [/r[ęe]cznik[ia]? papierow/i], exclude: [] },
  { id: 'toilet_paper', packQty: 8, unit: 'pcs', refPrice: 14.99, nameUk: 'Туалетний папір', include: [/papier toalet/i], exclude: [] },
  { id: 'aluminum_foil', packQty: 1, unit: 'pcs', refPrice: 5.99, nameUk: 'Алюмінієва фольга', include: [/folia aluminiow/i], exclude: [] },
  { id: 'cling_wrap', packQty: 1, unit: 'pcs', refPrice: 4.49, nameUk: 'Харчова плівка', include: [/folia spo[żz]ywcz/i, /folia do [żz]ywno[śs]ci/i], exclude: [] },
  { id: 'trash_bags_35l', packQty: 1, unit: 'pcs', refPrice: 7.99, nameUk: 'Пакети для сміття', include: [/worki na [śs]mieci/i], exclude: [] },
  { id: 'dishwasher_tablets', packQty: 1, unit: 'pcs', refPrice: 19.99, nameUk: 'Капсули для посудомийки', include: [/kapsu[łl]ki do zmywark/i, /tabletki do zmywark/i], exclude: [] },
  { id: 'laundry_capsules', packQty: 1, unit: 'pcs', refPrice: 24.99, nameUk: 'Капсули для прання', include: [/kapsu[łl]ki do prania/i], exclude: [] },
  { id: 'dish_soap', packQty: 1, unit: 'pcs', refPrice: 6.49, nameUk: 'Засіб для миття посуду', include: [/p[łl]yn do (?:mycia naczy[nń]|zmywania naczy[nń]|naczy[nń])/i], exclude: [] },
  { id: 'all_purpose_cleaner', packQty: 1, unit: 'pcs', refPrice: 8.99, nameUk: 'Універсальний засіб для чищення', include: [/p[łl]yn (?:do czyszczenia|uniwersalny)/i], exclude: [] },
  { id: 'table_napkins', packQty: 1, unit: 'pcs', refPrice: 3.99, nameUk: 'Серветки', include: [/serwetk/i], exclude: [] },
];

/**
 * First ingredient matcher whose include/exclude patterns match the offer name, or null.
 *
 * `include` is tested against the [productHead] only, so a flavour list cannot claim the offer;
 * `exclude` is tested against the full name, so "Schab ze śliwką" can still be ruled out.
 */
export function matchOfferToIngredient(offerName) {
  if (!offerName) return null;
  const norm = normalize(offerName);
  const head = productHead(offerName);
  const normHead = productHead(norm);
  for (const m of INGREDIENT_MATCHERS) {
    if (m.exclude.some((rx) => rx.test(offerName) || rx.test(norm))) continue;
    if (m.include.some((rx) => rx.test(head) || rx.test(normHead))) return m;
  }
  return null;
}

// Meat/fish/deli/hard-cheese ingredient ids — these are the ones Polish supermarkets commonly
// price per 100 g at the deli counter when the promo price is low (<= 6.49 zł).
const DELI_COUNTER_IDS = new Set([
  'chicken_fillet', 'chicken_wings', 'chicken_drumsticks', 'whole_chicken', 'turkey_breast_fillet',
  'minced_meat', 'pork_loin', 'pork_neck', 'pork_shoulder', 'pork_ribs', 'beef_meat', 'veal_meat',
  'bacon_ham', 'pork_ham_cooked', 'sausage', 'pate_liver', 'burger_patties',
  'salmon_fish', 'tuna_canned', 'herring_fish', 'fish_fingers', 'shrimp_seafood',
  'hard_cheese',
]);

const PACK_PER_100G_RX = /\bza\s*100\s*g\b|\/\s*100\s*g\b/i;
const PACK_PER_KG_RX = /\bna\s+wag[ęe]\b|\bza\s*1?\s*kg\b|\/\s*kg\b/i;

/**
 * Resolves the real pack size (qty + unit) for a promo offer: an explicit size in the offer name
 * wins, then explicit per-100g/per-kg pricing cues, then deli-counter 100g pricing heuristics for
 * low-priced meat/fish/deli/hard-cheese offers, falling back to the matcher's default pack size.
 */
export function resolvePromoPackSize(offerName, matcher, promoPricePln) {
  const explicit = parsePackSize(offerName);
  if (explicit) return explicit;

  const name = String(offerName ?? '');
  if (PACK_PER_100G_RX.test(name)) return { qty: 100, unitCode: 'g' };
  if (PACK_PER_KG_RX.test(name)) return { qty: 1000, unitCode: 'g' };

  if (
    matcher &&
    matcher.unit === 'g' &&
    DELI_COUNTER_IDS.has(matcher.id) &&
    Number(promoPricePln) > 0 &&
    Number(promoPricePln) <= 6.49
  ) {
    return { qty: 100, unitCode: 'g' };
  }

  return { qty: matcher?.packQty ?? 1, unitCode: matcher?.unit ?? 'pcs' };
}

// ---------------------------------------------------------------------------
// Polish multi-buy leaflet banner OCR parser
// ---------------------------------------------------------------------------

const BUY_X_GET_Y_RX = /(\d+)\s*\+\s*(\d+)\s*gr[a4]t[i1]s/i;
const SECOND_PERCENT_RX_1 = /drugi(?:\s+ta[nń]?szy)?(?:\s+produkt)?\s*(\d{2})\s*%\s*ta[nń][il]ej/i;
const SECOND_PERCENT_RX_2 = /2\.?\s*produkt\s*-?(\d{2})\s*%/i;
const MULTI_BUY_RX = /(?:przy zakupie|ka[zż]da z|kup)\s*(\d+)\s*(?:szt|opak|butel|pusz)[a-ząćęłńóśźż]*\.?\s*(\d{1,3}[,.]\d{2})?/i;
const REGULAR_PRICE_RX =
  /cena\s+(?:za\s+1\s*szt\.?\s*)?(?:przed\s+obni[zż]k[ąaę]?|poza\s+promocj[ąaę]?|regularna|najni[zż]sza\s+cena\s+z\s+30\s+dni)[^0-9]{0,25}(\d{1,3}[,.]\d{2})/i;
const LOOSE_PRICE_RX = /(\d{1,3}[,.]\d{2})\s*z[łl](?!\s*\/\s*(?:kg|l|100\s*g|100\s*ml|szt|op))/gi;
const LIMIT_RX = /limit\s+dzienny\s+[^\n]{1,40}/i;

function parsePrice(raw) {
  if (raw == null) return null;
  const n = Number(String(raw).replace(',', '.'));
  return Number.isFinite(n) ? Math.round(n * 100) / 100 : null;
}

function detectLoyaltyCard(text) {
  if (/lidl\s*plus/i.test(text)) return 'Lidl Plus';
  if (/kaufland\s*card/i.test(text)) return 'Kaufland Card';
  if (/skarbonka/i.test(text)) return 'Skarbonka';
  if (/moja\s+biedronka|kart[ąaę]?\s*mb\b|\bapk[ąaę]?\b/i.test(text)) return 'Moja Biedronka';
  return null;
}

function extractLimitLabel(text) {
  const m = LIMIT_RX.exec(text);
  if (!m) return null;
  let raw = m[0];
  const dotIdx = raw.indexOf('.');
  if (dotIdx !== -1) raw = raw.slice(0, dotIdx + 1);
  let label = raw.replace(/\s+/g, ' ').trim();
  if (!label) return null;
  label = label.charAt(0).toUpperCase() + label.slice(1);
  return label.slice(0, 40);
}

/**
 * Extracts structured multi-buy fields from Polish leaflet banner OCR text. Tolerant of minor OCR
 * noise ("2 + 2", "GR4TIS", "TANlEJ", commas/spaces in prices). `fallbackPriceGrosze` /
 * `fallbackPercentDiscount` seed `promoPrice` / `discountPercent` when the OCR text has no
 * stronger signal (e.g. Blix's own `price`/`percentDiscount` for the offer).
 */
export function parsePromoBannerText(ocrText, fallbackPriceGrosze = 0, fallbackPercentDiscount = 0) {
  const text = String(ocrText ?? '');
  const result = {
    mechanicType: null,
    minBuyQty: null,
    freeQty: null,
    secondDiscountPercent: null,
    discountPercent: Number(fallbackPercentDiscount) || 0,
    promoPrice: fallbackPriceGrosze ? Math.round(Number(fallbackPriceGrosze)) / 100 : null,
    regularPrice: null,
    promoBadgePl: null,
    promoBadgeUk: null,
    loyaltyCard: null,
    limitLabel: null,
  };
  if (!text.trim()) return result;

  const regularMatch = REGULAR_PRICE_RX.exec(text);
  if (regularMatch) result.regularPrice = parsePrice(regularMatch[1]);

  const buyXGetY = BUY_X_GET_Y_RX.exec(text);
  const secondOff = SECOND_PERCENT_RX_1.exec(text) || SECOND_PERCENT_RX_2.exec(text);
  const multiBuy = MULTI_BUY_RX.exec(text);

  if (buyXGetY) {
    const x = Number(buyXGetY[1]);
    const y = Number(buyXGetY[2]);
    result.mechanicType = 'BUY_X_GET_Y_FREE';
    result.minBuyQty = x + y;
    result.freeQty = y;
    result.discountPercent = Math.round((y / (x + y)) * 100);
    result.promoBadgePl = `${x}+${y} GRATIS`;
    result.promoBadgeUk = `${x}+${y} БЕЗКОШТОВНО`;
  } else if (secondOff) {
    const p = Number(secondOff[1]);
    result.mechanicType = 'SECOND_PERCENT_OFF';
    result.minBuyQty = 2;
    result.secondDiscountPercent = p;
    result.discountPercent = Math.round(p / 2);
    result.promoBadgePl = `Drugi -${p}%`;
    result.promoBadgeUk = `Другий -${p}%`;
  }

  if (multiBuy) {
    result.minBuyQty = Number(multiBuy[1]);
    const price = parsePrice(multiBuy[2]);
    if (price != null) result.promoPrice = price;
    if (!result.mechanicType) {
      result.mechanicType = 'MULTI_BUY_PRICE';
      result.promoBadgePl = `Przy zakupie ${result.minBuyQty} szt.`;
      result.promoBadgeUk = `При купівлі ${result.minBuyQty} шт`;
    }
  }

  if (result.promoPrice == null) {
    LOOSE_PRICE_RX.lastIndex = 0;
    let loose;
    while ((loose = LOOSE_PRICE_RX.exec(text))) {
      const overlapsRegular =
        regularMatch && loose.index >= regularMatch.index && loose.index <= regularMatch.index + regularMatch[0].length;
      if (overlapsRegular) continue;
      result.promoPrice = parsePrice(loose[1]);
      break;
    }
  }

  if (result.promoPrice != null && result.regularPrice != null && result.regularPrice > 0) {
    result.discountPercent = Math.round((1 - result.promoPrice / result.regularPrice) * 100);
  }

  result.loyaltyCard = detectLoyaltyCard(text);
  result.limitLabel = extractLimitLabel(text);

  return result;
}
