/**
 * What a product name from a leaflet is: food or something else (ported from the Android app's
 * `GroceryClassifier.kt`), and which ingredient of the recipes it stands for. No network, no storage.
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
  'pianka do (?:mycia|golenia|wlos|kapieli)', 'maszynk', 'golark', 'micelarn', 'do kapieli', 'kapiel', 'do wlosow', 'stylizuj', 'stylizacj',
  'modelujac', 'suplement', 'do ciala', 'do mycia', 'myjac', 'do twarzy', 'na usta', 'toner', 'protez', 'corega', 'masc$',
  'nivea', 'rexona', 'gillette', 'colgate', 'blend-a-med', 'sensodyne', 'oral-b', 'listerine', 'elmex', 'elseve', 'garnier', 'ziaja',
  'pantene', 'head & shoulders', 'old spice', 'syoss', 'taft', 'wellaflex', 'loreal', "l'oreal", 'eveline', 'bielenda', 'niuqi',
  'pampers', 'dada extra', 'kuniboo', 'kindii', 'always', 'bioelixire', 'gliss', 'schauma', 'jordan$', 'bepanthen', 'dove',
  // cleaning & laundry (kitchen/dish and laundry capsules are handled as groceries above, excluded here explicitly)
  'plyn do (?!naczyn|zmywania|prania)', 'proszek do (?!prania|zmywania|piecz)',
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
  'lopatk[ai]$', 'keksowk', 'tortownic', 'desk(?!a serow)', 'stolnic', 'tluczek', 'wyciskar', 'sitk', 'sitek', 'dzban', 'czajnik', 'ekspres',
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

/** Lowercase, strip Polish diacritics (ł → l, combining marks removed), unescape &amp;. */
export function normalize(text) {
  const lower = String(text ?? '').toLowerCase().replace(/ł/g, 'l');
  return lower.normalize('NFD').replace(combiningMarksRx, '').replace(/&amp;/g, '&');
}

// Anatomical cuts, oils and grains whose "z …" names the product itself rather than a flavour:
// "Filet z kurczaka", "Mielone z łopatki", "Oliwa z oliwek", "Płatki z pszenicy".
const CUT_HEAD_RX =
  /(?:filet|pier[śs]|piers|udka|udo|udziec|pa[łl]ki|podudzi|skrzyde[łl]|skrzyd[łl]|mi[ęe]so|mieso|mielon|stek|w[ąa]tr[óo]b|watrob|serca|[żz]o[łl][ąa]dk|zoladk|olej|oliwa|p[łl]atki|platki|m[ąa]ka|maka|kasza|kluski|makaron)\w*\s*$/i;

const FLAVOUR_TAIL_RX = /\b(?:o smaku|o sm|sm(?=\.)|smak|z dodatkiem|nadzieni\w*|w polewie)\b.*$/i;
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

/** Classifies an offer's name as 'FOOD' | 'NON_FOOD' | 'ALCOHOL' | 'UNKNOWN'. */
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

/**
 * Whipping cream printed as "Śmietana 30%" / "36%" or "kremówka" (Auchan's Mlekovita/Piątnica
 * offer): it is cream_30, never the sour cream the bare word "śmietana" would otherwise claim.
 */
const WHIPPING_CREAM_RX = [
  /[śs]mietan\S*\s*(?:30|36)(?:\s*%|\b)/i, /[śs]mietan\S* krem[óo]wk/i,
  // "Śmietanka Polska Mlekovita 30%": with words in between only a per cent sign says it is fat.
  /[śs]mietan\S*(?:\s+[\p{L}.-]+){1,5}\s+(?:30|36)\s*%/iu,
];

/** Signs that a boczek or a ham is already smoked, cooked or sliced: the thing a recipe means. */
const PROCESSED_PORK = 'w[ęe]dz|parzon|pieczon|gotowan|dojrzew|plast|konserw';
/** Signs of a cut still to be cooked: "Boczek bez żeberek", "Szynka wieprzowa z kością", "… surowy". */
const RAW_CUT = 'ze sk[óo]r|do pieczenia|surow|[śs]wie[żz][ya](?![a-ząćęłńóśźż])|bez [żz]eb|z [żz]ebe?r|bez ko[śs]c|z ko[śs]ci|\\bb/k\\b|\\bz/k\\b|\\bkulka\\b';
const RAW_PORK_RX = new RegExp(`^(?!.*(?:${PROCESSED_PORK}))(?=.*(?:${RAW_CUT}))`, 'i');

/** "Kabanosy wegańskie", "Parówki roślinne": they never stand for the meat or dairy of a recipe. */
const PLANT_BASED_RX = /wega[nń]|\bwege|ro[śs]linn|vegan|veggie|\bvege|sojow/i;
const ANIMAL_PRODUCT_IDS = new Set([
  'chicken_fillet', 'chicken_thighs', 'chicken_wings', 'chicken_drumsticks', 'whole_chicken', 'turkey_breast_fillet',
  'minced_meat', 'pork_loin', 'pork_neck', 'pork_shoulder', 'pork_ribs', 'pork_knuckle', 'beef_meat', 'veal_meat',
  'bacon_ham', 'raw_bacon', 'pork_ham_cooked', 'sausage', 'pate_liver', 'butter', 'milk', 'yogurt',
  'hard_cheese', 'twarog', 'cottage_cheese', 'mozzarella', 'parmesan', 'cheddar', 'feta_cheese', 'sour_cream',
  'cream_30', 'cream_cheese',
]);

/**
 * Formula, baby porridge and jars, by brand or by what the label calls them, and seasoning mixes sold
 * under the name of a dish ("Pomysł na… soczysty kurczak"): no recipe is cooked from them. Tested on
 * the normalized name, as in the Android app's Lookalikes; "kaszka manna" is plain semolina.
 */
const NO_INGREDIENT_RX = new RegExp(
  '\\bbebi(?:ko|lon)|\\bhipp\\b|\\bgerber\\b|bobovita|enfamil|\\bhumana\\b|\\bholle\\b(?! beek)|kabrita|neocate|sinlac|optipro|' +
  '\\bmleko\\s+(?:nan\\b|modyf|nast|poczatk|junior)|formula na bazie mleka|niemowl|dla juniora|' +
  '\\bpo \\d+\\.? ?(?:m-cu|mies)|\\bkaszka (?:mleczn|zboz|wieloz|ryz|owsian)|\\bwrap\\b|^\\s*(?:pomysl na|fix|lunch ?box)\\b'
);

/**
 * Milk for infants, the starting one and the later ones, whatever its number. It is not advertised to
 * anybody. Jars, porridge and teas for babies are ordinary food. Tested on the normalized name.
 */
const FORMULA_RX = new RegExp(
  '\\bbebi(?:ko|lon)|\\benfamil|\\bneocate|\\bnutramigen|\\bkabrita|\\boptipro|\\bcombiotik|\\bnan (?:pro|expert|comfort|sensitive|ha|[1-5])\\b|' +
  '\\bhumana (?:[1-5]|ha|ar|sl)\\b|\\bmlek[oa]\\b.*(?:\\bnan\\b|\\bhipp\\b|\\bholle\\b|\\bhumana\\b|modyfik|nastepn|poczatkow|niemowl|\\bpo \\d+\\.? ?(?:m-c|mies))|' +
  '\\bmleko (?:modyf|nast|poczatk|junior)|formula na bazie mleka|poczatkow\\w* zywieni|mlekozastepcz'
);
const BABY_FOOD_RX = /\bkasz|\bdeser|\bobiad|\bzup|\bdani[ea]\b|\bherbat|\bmus\b|\bprzecier|\bsloicz|\bbiszkopt|\bciastecz|\bchrupk/;

/** Whether an offer's name is that of infant formula. */
export function isInfantFormula(name) {
  const norm = normalize(name);
  return FORMULA_RX.test(norm) && !BABY_FOOD_RX.test(norm);
}

const HOUSEHOLD_IDS = new Set([
  'paper_towels', 'toilet_paper', 'aluminum_foil', 'cling_wrap', 'trash_bags_35l', 'table_napkins',
  'moist_toilet_paper', 'trash_bags_60l', 'dishwasher_tablets', 'laundry_capsules', 'dish_soap', 'all_purpose_cleaner',
]);

/** Drinks, sweets and candied peel only taste of the fruit or cocoa in their names. Tested on the normalized name. */
const ONLY_TASTES_RX = /^(?:wod[ay]\b|napo[ij]|nektar|sok[iu]?\b|syrop|oranzad|lemoniad|kompot|smoothie|koktajl|izotonik|herbat|kaw[ay]\b|piw[oa]\b|lizak|cukierk|ciast|wafel|wafl|baton|galaretk|zelk|gum[ay]\b|skork)/;
const TASTE_IDS = new Set([
  'avocado', 'banana', 'apples', 'pear', 'mandarin', 'plum', 'peach', 'berries', 'lemon', 'lime', 'orange', 'grapes', 'watermelon',
  'pineapple', 'kiwi', 'mango_fruit', 'pomegranate_fruit', 'grapefruit_fruit', 'pomelo_fruit', 'persimmon_fruit', 'cocoa',
]);

/** Household goods shown among the groceries, whatever the leaflet: those the app's own reader shows. */
export const SHOWN_HOUSEHOLD_IDS = new Set([
  'paper_towels', 'toilet_paper', 'moist_toilet_paper', 'trash_bags_35l', 'trash_bags_60l', 'dishwasher_tablets',
  'laundry_capsules', 'dish_soap',
]);

export const INGREDIENT_MATCHERS = [
  // meat & poultry
  { id: 'chicken_fillet', nameUk: 'Куряче філе', include: [/filet z piersi/i, /pier[śs] z kurczaka/i, /mi[ęe]so z piersi kurczaka/i], exclude: [/karm/i, /pies/i, /kot/i, /zupk/i, /indyk/i, /kacz/i, /g[ęe]si/i, /gotowan/i, DELI_EXCLUDE_RX] },
  { id: 'chicken_wings', nameUk: "Крильця курячі", include: [/skrzyd[łl]k[ao]/i, /skrzyd[łl][oa] (?:z )?kurczaka/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'chicken_drumsticks', nameUk: 'Гомілка куряча', include: [/podudzi/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'whole_chicken', nameUk: 'Курка ціла', include: [/kurczak(?: [śs]wie[żz]y)? ca[łl]y/i, /tuszka z kurczaka/i], exclude: [/filet/i, /piers/i, /karm/i, /zupk/i, DELI_EXCLUDE_RX] },
  { id: 'turkey_breast_fillet', nameUk: 'Індичка', include: [/(?:filet|pier[śs]) z indyka/i, /indyk\W+filet z piersi/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'minced_meat', nameUk: "Фарш м'ясний", include: [/mi[ęe]so mielone/i, /mielon[ae] z [łl]opatki/i, /mielon[ae] wieprzow/i], exclude: [/karm/i] },
  { id: 'pork_loin', nameUk: 'Свинина свіжа', include: [/schab wieprzow/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'pork_neck', nameUk: 'Свиняча шия', include: [/kark[óo]wka wieprzow/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'pork_shoulder', nameUk: 'Свиняча лопатка', include: [/[łl]opatka wieprzow/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'pork_ribs', nameUk: 'Свинячі реберця', include: [/[żz]eberka wieprzow/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  { id: 'beef_meat', nameUk: 'Яловичина', include: [/wo[łl]owin/i, /udziec wo[łl]ow/i, /gulaszow[ae] wo[łl]ow/i], exclude: [/karm/i, /mielon/i, DELI_EXCLUDE_RX] },
  { id: 'veal_meat', nameUk: 'Телятина', include: [/ciel[ęe]cin/i], exclude: [/karm/i, DELI_EXCLUDE_RX] },
  // Raw pork belly is a product of its own; a raw ham for roasting is none the app knows.
  { id: 'raw_bacon', nameUk: 'Сирий бекон', include: [/boczek/i], exclude: [/karm/i, /chips/i, new RegExp(PROCESSED_PORK, 'i'), new RegExp(`^(?!.*(?:${RAW_CUT}))`, 'i')] },
  { id: 'bacon_ham', nameUk: 'Шинка / Бекон', include: [/boczek/i, /szynka/i, /pol[ęe]dwica sopocka/i], exclude: [/karm/i, /chips/i, /mielon/i, RAW_PORK_RX] },
  { id: 'pork_ham_cooked', nameUk: 'Шинка в нарізці', include: [/szynka w plastrach/i, /szynka plastry/i], exclude: [/karm/i] },
  { id: 'sausage', nameUk: 'Ковбаски / Сосиски', include: [/kie[łl]basa/i, /par[óo]wki/i, /kabanos/i], exclude: [/karm/i] },
  { id: 'pate_liver', nameUk: 'Паштет', include: [/pasztet/i], exclude: [/karm/i] },
  // burgers & hot dogs
  { id: 'burger_buns', nameUk: 'Булочки для бургерів', include: [/bu[łl]k[ai] (?:do|na) burger/i, /bu[łl]ecz(?:ka|ki) (?:do|na) burger/i], exclude: [] },
  { id: 'hotdog_buns', nameUk: 'Булочки для хот-догів', include: [/bu[łl]k[ai] (?:do|na) hot ?dog/i], exclude: [] },
  { id: 'burger_patties', nameUk: 'Котлети для бургерів', include: [/kotlet[ya]? (?:do|na) burger/i, /burgery wo[łl]owe/i], exclude: [/karm/i] },
  { id: 'garlic_sauce', nameUk: 'Соус часниковий', include: [/sos czosnkow/i], exclude: [] },
  { id: 'bbq_sauce', nameUk: 'Соус барбекю', include: [/sos bbq/i, /sos barbecue/i], exclude: [] },
  { id: 'burger_sauce', nameUk: 'Соус бургер', include: [/sos (?:do )?burger/i], exclude: [] },
  // fish & seafood
  { id: 'smoked_salmon', nameUk: 'Копчений лосось', include: [/(?:^|\s)[łl]oso(?:[śs]|sie)\s(?:.* )?w[ęe]dzon/i, /w[ęe]dzony [łl]oso[śs](?:\s|$)/i], exclude: [/karm/i] },
  { id: 'salmon_fish', nameUk: 'Лосось / Риба', include: [/\b[łl]oso[śs]\b/i, /filet z dorsza/i, /filet z miruny/i], exclude: [/karm/i, /w[ęe]dzon/i, /marynowan/i, /pieczon/i, /\bsushi\b/i] },
  { id: 'tuna_canned', nameUk: 'Тунець консервований', include: [/\btu[ńn]czyk\b/i], exclude: [/karm/i, /kot/i] },
  { id: 'herring_fish', nameUk: 'Оселедець', include: [/[śs]led[źz]/i], exclude: [] },
  { id: 'fish_fingers', nameUk: 'Рибні палички', include: [/paluszk[io] rybn/i], exclude: [] },
  { id: 'shrimp_seafood', nameUk: 'Креветки', include: [/krewetk/i], exclude: [] },
  // dairy & eggs
  { id: 'butter', nameUk: 'Масло вершкове 82%', include: [/\bmas[łl]o\b/i], exclude: [/orzechow/i, /migda[łl]/i, /cia[łl]a/i, /kosmet/i, /maselnicz/i, /klarowan/i, /chips/i] },
  { id: 'milk', nameUk: 'Молоко свіже 1 л', include: [/\bmleko\b/i], exclude: [/kokosow/i, /zag[ęe]szcz/i, /proszk/i, /modyfikow/i, /czekolad/i, /do cia[łl]a/i, /czyszcz/i] },
  { id: 'eggs', nameUk: 'Яйця курячі 10 шт', include: [/\bjaja\b/i, /\bjajka\b/i], exclude: [/czekolad/i, /kinder/i, /niespodzian/i, /majonez/i, /makaron/i] },
  { id: 'twarog', nameUk: 'Сир кисломолочний', include: [/twar[óo]g/i, /ser bia[łl]y/i, /serek wiejski/i], exclude: [/sernik/i, /^deser/i, /almette/i] },
  // Polish ripened cheeses are sold under their regional name ("Ser Koryciński", "Ser Tylżycki"),
  // so matching only "ser żółty" left them to be mis-picked by whatever their flavour list named.
  { id: 'hard_cheese', nameUk: 'Сир твердий', include: [/ser koryci[ńn]sk/i, /ser podlask/i, /ser rycki/i, /ser liliput/i, /ser maasdam/i, /ser radamer/i, /ser tyl[żz]yck/i, /ser dziugas/i, /ser bursztyn/i, /ser gouda/i, /ser edam/i, /ser salami/i, /ser morsk/i, /ser kr[óo]lewsk/i, /ser [żz][óo][łl]t/i, /ser w plastr/i, /ser w kawa[łl]k/i], exclude: [/topion/i, /ple[śs]niow/i] },
  { id: 'cheddar', nameUk: 'Сир чедер', include: [/cheddar/i], exclude: [] },
  { id: 'mozzarella', nameUk: 'Моцарела', include: [/mozzarella/i], exclude: [/pizza/i] },
  { id: 'parmesan', nameUk: 'Пармезан', include: [/parmigiano/i, /parmezan/i, /grana padano/i], exclude: [] },
  { id: 'feta_cheese', nameUk: 'Сир фета', include: [/ser feta/i, /ser sa[łl]atkow/i], exclude: [] },
  { id: 'cream_cheese', nameUk: 'Крем-сир', include: [/serek [śs]mietankow/i, /\balmette\b/i, /\bphiladelphia\b/i], exclude: [] },
  { id: 'mascarpone', nameUk: 'Маскарпоне', include: [/mascarpone/i], exclude: [/ciast/i] },
  { id: 'sour_cream', nameUk: 'Сметана', include: [/[śs]mietana\s*1[28]%/i, /[śs]mietana/i], exclude: [/lod/i, /chips/i, /sos/i, ...WHIPPING_CREAM_RX] },
  { id: 'cream_30', nameUk: 'Вершки 30%', include: [/[śs]mietanka 30/i, /[śs]mietanka 36/i, /[śs]mietanka krem[óo]wk/i, ...WHIPPING_CREAM_RX], exclude: [] },
  { id: 'yogurt', nameUk: 'Йогурт натуральний', include: [/jogurt naturalny/i, /jogurt grecki/i, /skyr/i], exclude: [/pitny/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'kefir', nameUk: 'Кефір', include: [/\bkefir/i, /ma[śs]lank/i], exclude: [/owocow/i, /truskaw/i, /malin/i, /smak/i] },
  // vegetables
  { id: 'potatoes', nameUk: 'Картопля', include: [/\bziemniaki\b/i], exclude: [/chips/i, /frytk/i, /puree/i] },
  { id: 'tomatoes', nameUk: 'Помідори свіжі', include: [/\bpomidory\b/i, /\bpomidor\b/i], exclude: [/passata/i, /pasztet/i, /koncentrat/i, /ketchup/i, /sos/i, /zupa/i, /pusz/i, /suszon/i, /koktajlow/i, /cherry/i, /papryczkow/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'cherry_tomatoes', nameUk: 'Помідори чері', include: [/pomidor(?:y|ki) koktajlow/i, /pomidor(?:y|ki) (?:cherry|papryczkow)/i, /pomidor (?:koktajlow|cherry)/i], exclude: [] },
  { id: 'cucumber', nameUk: 'Огірки свіжі', include: [/\bog[óo]rki\b/i, /\bog[óo]rek\b/i], exclude: [/kiszon/i, /konserwow/i, /korniszon/i] },
  { id: 'mushrooms', nameUk: 'Печериці свіжі', include: [/\bpieczarki\b/i], exclude: [/marynowan/i, /sos/i, /zupa/i] },
  { id: 'onion', nameUk: 'Цибуля', include: [/\bcebula\b/i], exclude: [/chips/i, /pra[żz]on/i] },
  { id: 'garlic', nameUk: 'Часник', include: [/\bczosnek\b/i], exclude: [/sos/i, /granulowan/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'carrot', nameUk: 'Морква', include: [/\bmarchew/i], exclude: [/sok/i, /nektar/i] },
  { id: 'cabbage', nameUk: 'Капуста свіжа', include: [/\bkapusta\b/i], exclude: [/kiszon/i, /zasma[żz]/i, /z grzybami/i] },
  { id: 'broccoli', nameUk: 'Броколі', include: [/\bbroku[łl]\b/i], exclude: [] },
  { id: 'cauliflower', nameUk: 'Цвітна капуста', include: [/kalafior/i], exclude: [] },
  { id: 'bell_pepper', nameUk: 'Перець солодкий', include: [/papryka czerwon/i, /papryka [żz][óo][łl]t/i], exclude: [/chips/i, /mielon/i] },
  { id: 'spinach', nameUk: 'Шпинат', include: [/\bszpinak\b/i], exclude: [] },
  { id: 'lettuce', nameUk: 'Салат', include: [/sa[łl]ata/i], exclude: [/surowk/i] },
  { id: 'beetroot', nameUk: 'Буряк', include: [/\bburak/i], exclude: [/kiszon/i] },
  { id: 'zucchini', nameUk: 'Кабачок / Цукіні', include: [/\bcukini/i, /\bkabaczek/i], exclude: [] },
  { id: 'pumpkin', nameUk: 'Гарбуз', include: [/\bdyni[a-z]*\b/i], exclude: [] },
  { id: 'ginger', nameUk: 'Імбир', include: [/\bimbir/i], exclude: [/herbat/i, /piernicz/i] },
  { id: 'sweet_potato', nameUk: 'Батат', include: [/\bbataty?\b/i], exclude: [] },
  { id: 'leek_vegetable', nameUk: 'Порей', include: [/\bpor(?:y|u)?\b/i], exclude: [/sok/i] },
  { id: 'celeriac', nameUk: 'Коренева селера', include: [/seler korzeniow/i], exclude: [] },
  // fruit
  { id: 'avocado', nameUk: 'Авокадо', include: [/\bawokado\b/i], exclude: [/olej/i, /krem/i] },
  { id: 'banana', nameUk: 'Банани', include: [/\bbanany\b/i, /\bbanan\b/i], exclude: [/sok/i, /nektar/i, /mus/i, /chips/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'apples', nameUk: 'Яблука польські', include: [/\bjab[łl]ka\b/i], exclude: [/sok/i, /ocet/i, /mus/i] },
  { id: 'pear', nameUk: 'Груші', include: [/\bgruszk/i], exclude: [/sok/i, /nap[óo]j/i, /mus/i, /piwo/i, /deser/i] },
  { id: 'mandarin', nameUk: 'Мандарини', include: [/mandarynk/i, /klementynk/i], exclude: [] },
  { id: 'plum', nameUk: 'Сливи', include: [/\b[śs]liwk/i], exclude: [/suszon/i, /powid[łl]/i, /d[żz]em/i, /czekolad/i, /schab/i, /piernicz/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'peach', nameUk: 'Персики', include: [/brzoskwin/i, /nektarynk/i], exclude: [/sok/i, /nektar/i, /nap[óo]j/i, /pusz/i, /jogurt/i, /serek/i] },
  { id: 'berries', nameUk: 'Лохина / Полуниця', include: [/bor[óo]wk/i, /truskawk/i, /malin/i], exclude: [/d[żz]em/i, /sok/i, /jogurt/i, /herbat/i, /[żz]elk/i, /cukierk/i, /galaretk/i, /kisiel/i, /syrop/i, /serek/i, /budy[nń]/i, /\blody\b/i, /\bmus\b/i, /nap[óo]j/i, /p[łl]atk/i, /mro[źz]na/i, /nasza spi[żz]arni/i, /konfitur/i, /powid[łl]/i] },
  { id: 'lemon', nameUk: 'Лимон', include: [/\bcytryn[ya]\b/i], exclude: [/sok/i, /herbat/i] },
  { id: 'lime', nameUk: 'Лайм', include: [/\blimonk/i], exclude: [/sok/i] },
  { id: 'orange', nameUk: 'Апельсини', include: [/pomara[ńn]cz/i], exclude: [/sok/i, /nektar/i, /nap[óo]j/i, /herbat/i, /delicj/i, /galaretk/i, /ciast/i, /piwo/i, /serek/i, /izotonik/i, /fanta/i, /kaczka/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'grapes', nameUk: 'Виноград', include: [/winogron/i], exclude: [/sok/i] },
  { id: 'watermelon', nameUk: 'Кавун', include: [/arbuz/i], exclude: [] },
  { id: 'pineapple', nameUk: 'Ананас', include: [/ananas/i], exclude: [/sok/i] },
  { id: 'kiwi', nameUk: 'Ківі', include: [/\bkiwi\b/i], exclude: [] },
  { id: 'mango_fruit', nameUk: 'Манго', include: [/\bmango\b/i], exclude: [] },
  { id: 'pomegranate_fruit', nameUk: 'Гранат', include: [/\bgranat(?:y)?\b/i], exclude: [/p[łl]yn/i, /balsam/i, /sok/i, /nektar/i, /nap[óo]j/i, /herbat/i] },
  { id: 'grapefruit_fruit', nameUk: 'Грейпфрут', include: [/grejpfrut/i, /grapefruit/i], exclude: [/sok/i, /nap[óo]j/i, /\bgin\b/i] },
  { id: 'pomelo_fruit', nameUk: 'Помело', include: [/\bpomelo\b/i], exclude: [] },
  { id: 'persimmon_fruit', nameUk: 'Хурма', include: [/\bkaki\b/i, /persymon/i], exclude: [] },
  // pantry & grains
  { id: 'pasta', nameUk: 'Макарони / Паста', include: [/\bmakaron\b/i, /\bspaghetti\b/i], exclude: [/makaronik/i, /zupk/i] },
  // Without its marks only: \b takes the "ż" of "papier ryżowy" for the end of a word.
  { id: 'rice', nameUk: 'Рис', include: [/\bryz\b/i], exclude: [/wafle/i, /nap[óo]j/i, /mleko/i] },
  { id: 'buckwheat', nameUk: 'Гречка', include: [/kasza gryczana/i], exclude: [] },
  { id: 'oatmeal', nameUk: 'Вівсяні пластівці', include: [/p[łl]atki owsiane/i], exclude: [/ciastk/i, /baton/i] },
  { id: 'flour', nameUk: 'Борошно пшеничне', include: [/\bm[ąa]ka\b/i], exclude: [/ryzow/i, /kukurydz/i, /ziemniacz/i, /gryczan/i, /zytni/i, /migdal/i, /kokos/i, /ciecierzyc/i, /owsian/i, /jaglan/i] },
  { id: 'sugar', nameUk: 'Цукор', include: [/\bcukier\b/i], exclude: [/cukierk/i, /puder/i, /wanili/i] },
  { id: 'powdered_sugar', nameUk: 'Цукрова пудра', include: [/cukier puder/i], exclude: [] },
  { id: 'cocoa', nameUk: 'Какао', include: [/\bkakao\b/i], exclude: [/ciast/i, /wafel/i, /czekolad/i, /kulki/i, /nap[óo]j/i, /rogal/i, /croissant/i] },
  { id: 'vanilla_sugar', nameUk: 'Цукор ванільний', include: [/cukier wanili/i], exclude: [] },
  { id: 'fresh_yeast', nameUk: 'Дріжджі', include: [/dro[żz]d[żz]e/i], exclude: [] },
  { id: 'baking_powder', nameUk: 'Розпушувач', include: [/proszek do pieczenia/i], exclude: [] },
  { id: 'baking_soda', nameUk: 'Харчова сода', include: [/soda oczyszczon/i], exclude: [] },
  { id: 'breadcrumbs', nameUk: 'Панірувальні сухарі', include: [/bu[łl]ka tarta/i, /panierk/i], exclude: [] },
  { id: 'rice_noodles', nameUk: 'Рисова локшина', include: [/makaron ry[żz]ow/i, /makaron udon/i, /makaron chow mein/i], exclude: [] },
  { id: 'gnocchi', nameUk: 'Ньокі / Копитка', include: [/\bgnocchi\b/i, /\bkopytka\b/i], exclude: [] },
  { id: 'cornmeal', nameUk: 'Кукурудзяна крупа', include: [/kasza kukurydzian/i, /\bpolenta\b/i], exclude: [] },
  { id: 'canned_beans', nameUk: 'Квасоля консервована', include: [/fasola czerwona/i, /fasola bia[łl]a/i], exclude: [] },
  { id: 'chickpeas', nameUk: 'Нут', include: [/ciecierzyc/i], exclude: [] },
  { id: 'corn', nameUk: 'Кукурудза консервована', include: [/kukurydza konserwow/i], exclude: [] },
  { id: 'canned_green_peas', nameUk: 'Горошок консервований', include: [/groszek konserwow/i], exclude: [] },
  { id: 'canned_tomatoes', nameUk: 'Томати у власному соку', include: [/pomidory krojone/i, /pomidory pelati/i, /pomidory ca[łl]e w puszce/i], exclude: [] },
  { id: 'tomato_passata', nameUk: 'Томатна пасата', include: [/passata/i, /przecier pomidorow/i], exclude: [] },
  { id: 'tomato_paste', nameUk: 'Томатна паста', include: [/koncentrat pomidorow/i], exclude: [] },
  { id: 'olives', nameUk: 'Оливки', include: [/\boliwki\b/i], exclude: [] },
  // condiments & oils
  { id: 'oil', nameUk: 'Олія ріпакова / соняшникова', include: [/olej rzepakow/i, /olej s[łl]onecznikow/i, /olej kujawski/i], exclude: [/silnik/i] },
  { id: 'soy_sauce', nameUk: 'Соєвий соус', include: [/sos sojow/i], exclude: [] },
  { id: 'pesto', nameUk: 'Соус песто', include: [/\bpesto\b/i], exclude: [] },
  { id: 'ketchup', nameUk: 'Кетчуп', include: [/ketchup/i], exclude: [] },
  { id: 'mayo', nameUk: 'Майонез', include: [/majonez/i], exclude: [] },
  { id: 'mustard', nameUk: 'Гірчиця', include: [/musztard/i], exclude: [LOOKALIKE_EXCLUDE_RX] },
  { id: 'spirit_vinegar', nameUk: 'Оцет', include: [/\bocet\b/i], exclude: [] },
  { id: 'honey', nameUk: 'Мед', include: [/\bmi[óo]d\b/i], exclude: [/pitny/i, LOOKALIKE_EXCLUDE_RX] },
  { id: 'pickles', nameUk: 'Квашені огірки', include: [/og[óo]rki kiszon/i], exclude: [] },
  { id: 'sauerkraut', nameUk: 'Квашена капуста', include: [/kapusta kiszon/i], exclude: [] },
  { id: 'zurek_starter', nameUk: 'Закваска на журек', include: [/zakwas na [żz]urek/i, /[żz]urek domowy/i], exclude: [] },
  { id: 'stock_cubes', nameUk: 'Кубики бульйонні', include: [/kostk[ai] bulion/i, /bulion w kostk/i], exclude: [] },
  { id: 'instant_soup', nameUk: 'Суп в пакетику', include: [/zupa w (?:torebce|proszku)/i, /zupka chinska/i], exclude: [] },
  // frozen
  { id: 'pierogi_frozen', nameUk: 'Вареники / Pierogi', include: [/\bpierogi\b/i], exclude: [] },
  { id: 'frozen_fries', nameUk: 'Фрі заморожена', include: [/\bfrytki\b/i], exclude: [/chips/i] },
  { id: 'frozen_stir_fry_vegetables', nameUk: 'Овочева мішанка заморожена', include: [/mrozon[ae] warzyw/i, /mieszanka warzywna mrozon/i], exclude: [] },
  // bakery
  { id: 'bread', nameUk: 'Хліб', include: [/\bchleb\b/i], exclude: [] },
  { id: 'baguette', nameUk: 'Багет', include: [/bagiet/i], exclude: [] },
  { id: 'croissant', nameUk: 'Круасан', include: [/croissant/i, /rogal(?:ik)?/i], exclude: [] },
  { id: 'tortilla', nameUk: 'Тортилья', include: [/\btortill/i, /wrapy pszenne/i], exclude: [/chips/i, /strips/i] },
  // snacks
  { id: 'tortilla_chips', nameUk: 'Начос', include: [/tortill\w* chips/i, /chips\w* tortill/i, /\bnachos/i], exclude: [/\bsos\b/i, /\bdip\b/i] },
  { id: 'potato_chips_salted', nameUk: 'Чіпси', include: [/\bchipsy\b/i], exclude: [/frytk/i, /jab[łl]/i, /banan/i, /warzywn/i, /kukurydz/i, /burak/i] },
  { id: 'popcorn_snack', nameUk: 'Попкорн', include: [/popcorn/i], exclude: [] },
  { id: 'walnuts', nameUk: 'Горіхи', include: [/orzechy w[łl]oski/i], exclude: [/czekolad/i, /w miodzie/i] },
  { id: 'cashews', nameUk: "Кеш'ю", include: [/orzechy nerkowc/i], exclude: [/czekolad/i, /w miodzie/i] },
  { id: 'milk_chocolate', nameUk: 'Молочний шоколад', include: [/czekolad[a-z]* mleczna/i], exclude: [/gorac[ae] czekolad/i] },
  { id: 'dark_chocolate', nameUk: 'Чорний шоколад', include: [/czekolad[a-z]* gorzka/i], exclude: [/truskaw/i, /nadzien/i, /orzech/i] },
  { id: 'crackers', nameUk: 'Крекери', include: [/krakers/i], exclude: [] },
  { id: 'butter_biscuits', nameUk: 'Печиво', include: [/herbatniki/i], exclude: [/czekolad/i, /kakaow/i, /polew/i, /krem/i, /nadzie/i, /korzenn/i] },
  // drinks
  { id: 'coffee', nameUk: 'Кава мелена / зернова', include: [/kawa mielona/i, /kawa ziarnista/i], exclude: [/rozpuszczaln/i, /nap[óo]j/i] },
  { id: 'tea', nameUk: 'Чай', include: [/\bherbata\b/i], exclude: [/napar do kapieli/i] },
  { id: 'cola_drink', nameUk: 'Кола', include: [/coca-cola/i, /pepsi/i, /\bcola\b/i], exclude: [] },
  { id: 'juice', nameUk: 'Сік', include: [/\bsok\b/i, /\bsoki\b/i], exclude: [/wyciskarka/i] },
  { id: 'water', nameUk: 'Вода мінеральна', include: [/woda niegazowana/i, /woda [źz]r[óo]dlana/i, /woda gazowana/i, /woda mineralna/i], exclude: [] },
  { id: 'energy_drink', nameUk: 'Енергетичний напій', include: [/red bull/i, /napoj energetyczny/i], exclude: [] },
  { id: 'coconut_milk', nameUk: 'Кокосове молоко', include: [/mleczko kokosow/i, /mleko kokosow/i], exclude: [] },
  // household groceries
  { id: 'paper_towels', nameUk: 'Паперові рушники', include: [/r[ęe]cznik[ia]? papierow/i], exclude: [] },
  { id: 'moist_toilet_paper', nameUk: 'Вологий туалетний папір', include: [/papier toalet/i], exclude: [/^(?!.*nawil[żz])/i] },
  { id: 'toilet_paper', nameUk: 'Туалетний папір', include: [/papier toalet/i], exclude: [/nawil[żz]/i] },
  { id: 'aluminum_foil', nameUk: 'Алюмінієва фольга', include: [/folia aluminiow/i], exclude: [] },
  { id: 'cling_wrap', nameUk: 'Харчова плівка', include: [/folia spo[żz]ywcz/i, /folia do [żz]ywno[śs]ci/i], exclude: [] },
  // The litres say which bags they are; sizes the catalog has no entry for stay unlinked.
  { id: 'trash_bags_60l', nameUk: 'Пакети для сміття 60 л', include: [/worki na [śs]mieci/i], exclude: [/^(?!.*(?<!\d)(?:60|120) ?l\b)/i] },
  { id: 'trash_bags_35l', nameUk: 'Пакети для сміття', include: [/worki na [śs]mieci/i], exclude: [/(?<!\d)(?!35 ?l)\d{1,3} ?l\b/i] },
  { id: 'dishwasher_tablets', nameUk: 'Капсули для посудомийки', include: [/kapsu[łl]ki do zmywark/i, /tabletki do zmywark/i], exclude: [] },
  { id: 'laundry_capsules', nameUk: 'Капсули для прання', include: [/kapsu[łl]ki do prania/i], exclude: [] },
  { id: 'dish_soap', nameUk: 'Засіб для миття посуду', include: [/p[łl]yn do (?:mycia naczy[nń]|zmywania naczy[nń]|naczy[nń])/i], exclude: [] },
  { id: 'all_purpose_cleaner', nameUk: 'Універсальний засіб для чищення', include: [/p[łl]yn (?:do czyszczenia|uniwersalny)/i], exclude: [] },
  { id: 'table_napkins', nameUk: 'Серветки', include: [/serwetk/i], exclude: [] },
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
  // "Płyn do mycia naczyń Cytryna", "Żel pod prysznic Kozie mleko": only household goods may claim them.
  const isNoIngredient = NO_INGREDIENT_RX.test(norm) || nonFoodStrongRx.test(norm);
  for (const m of INGREDIENT_MATCHERS) {
    if (isNoIngredient && !HOUSEHOLD_IDS.has(m.id)) continue;
    if (m.exclude.some((rx) => rx.test(offerName) || rx.test(norm))) continue;
    if (ANIMAL_PRODUCT_IDS.has(m.id) && (PLANT_BASED_RX.test(offerName) || PLANT_BASED_RX.test(norm))) continue;
    if (TASTE_IDS.has(m.id) && ONLY_TASTES_RX.test(norm)) continue;
    if (m.include.some((rx) => rx.test(head) || rx.test(normHead))) return m;
  }
  return null;
}

/** Today's calendar date in Warsaw, where every leaflet's "Do dd.mm" is meant. */
export function warsawToday(now = new Date()) {
  const [year, month, day] = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Europe/Warsaw',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  })
    .format(now)
    .split('-')
    .map(Number);
  return { year, month, day };
}
