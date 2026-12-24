#!/usr/bin/env python3
"""Build the offline word index from the checked-in study notes and QPC text."""
import argparse
import gzip
import json
import re
import struct
import unicodedata
from collections import defaultdict
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[1] / "app/src/main/assets"
OUTPUT = ASSETS / "concepts.dat"

# Each line defines an equivalence, Indonesian first and English second.
# A phrase is a lookup alias, never a reason to index its individual words.
# Keep ambiguous terms like people, man, garden and land separate.
GROUPS = """
manusia human humans mankind humankind human_being human_beings umat_manusia
ilmu knowledge pengetahuan ilmu_pengetahuan
sabar patience kesabaran bersabar patient patiently
bumi earth
langit sky skies heaven heavens
surga paradise sorga jannah
air water
matahari sun
bulan moon rembulan
bulan_kalender month months
bintang star stars
gunung mountain mountains
laut sea seas lautan ocean oceans
sungai river rivers
hujan rain
awan cloud clouds
angin wind winds
pohon tree trees
buah fruit fruits
tumbuhan vegetation plants
burung bird birds
ikan fish
unta camel camels
kuda horse horses
sapi cow cows
domba sheep
semut ant ants
lebah bee bees
gajah elephant elephants
laba_laba spider spiders
malam night nights
siang daytime
fajar dawn
pagi morning
petang evening
kegelapan darkness gelap
cahaya light
api fire
tanah soil
debu dust
emas gold
perak silver
besi iron
bayangan shadow shadows
dunia world duniawi worldly
akhirat hereafter akhiratnya
kiamat resurrection hari_kiamat
neraka hell hellfire
kematian death mati die dies died
kehidupan life
kebenaran truth
kebohongan falsehood kedustaan
keadilan justice
kebijaksanaan wisdom hikmah
kesombongan arrogance
kesombongan_diri pride keangkuhan
rahmat mercy rahmatnya
ampunan forgiveness pengampunan maghfirah
petunjuk guidance hidayah
kedamaian peace perdamaian
syukur gratitude bersyukur grateful thankful
ketakutan fear takut
harapan hope berharap
cinta love mencintai loves mengasihi
kebencian hatred
kesedihan grief sorrow
kebahagiaan happiness
kegembiraan joy
kemarahan anger murka wrath
kesulitan hardship difficulty
kemudahan ease
kemenangan victory
pertolongan help bantuan
kebaikan goodness
kejahatan evil
pahala reward balasan_pahala
dosa sin sins
azab punishment hukuman torment siksa siksaan
tobat repentance taubat
tobatlah repent bertaubat bertobat
ampuni forgive mengampuni forgives
rezeki provision rezeki_nya rizki
berkah blessing blessings berkat
janji promise promises
perjanjian covenant covenants
tanda sign signs
mukjizat miracle miracles
wahyu revelation
berita news kabar
perumpamaan example parable parables
saksi witness witnesses
bukti proof evidence
agama religion
iman faith keimanan
mukmin believer believers mukminin
muslim muslims
kafir disbeliever disbelievers
munafik hypocrite hypocrites
takwa righteousness ketakwaan taqwa
ibadah worship menyembah sembah
salat prayer prayers shalat sholat solat
puasa fasting berpuasa
zakat zakah zakatnya
sedekah charity alms
haji pilgrimage hajj
masjid mosque mosques
kiblat direction_of_prayer qiblah qibla
doa supplication supplications
sujud prostration prostrate
malaikat angel angels
setan satan devil devils syaitan
iblis iblees
jin jinn
nabi prophet prophets
rasul messenger messengers
kitab book books
taurat torah
injil gospel
zabur psalms
quran qur_an al_quran al_qur_an alquran
tuhan lord tuhanmu tuhanku tuhannya
allah
ayah father ayahnya
ibu mother ibunya
orang_tua parents orangtua
keluarga family
anak children child
istri wife wives isteri
suami husband husbands
saudara brother brothers
yatim orphan orphans
miskin poor needy fakir
perempuan women woman wanita
lelaki male laki_laki
kaum nation nations bangsa
raja king kings
kerajaan kingdom kingdoms
hamba servant servants
teman friend friends sahabat
musuh enemy enemies
rumah house houses home homes
kota city cities town towns
jalan path way paths
perjalanan journey
kapal ship ships bahtera
makanan food
minuman drink
pakaian garments clothing clothes
kekayaan wealth harta
perdagangan trade perniagaan
riba usury
utang debt hutang debts
warisan inheritance
timbangan balance scales
perang war wars
pertempuran battle
hati heart hearts hatinya
jiwa soul souls
tangan hand hands
kaki feet foot
mata eye eyes
telinga ear ears
lidah tongue tongues
wajah face faces
kepala head heads
darah blood
tulang bone bones
kulit skin skins
pendengaran hearing
penglihatan sight vision
penyakit disease illness
penyembuhan healing
israel israil
musa moses
isa jesus
ibrahim abraham
yusuf joseph
yunus jonah
nuh noah
yakub jacob
sulaiman solomon
daud david
harun aaron
maryam mary
firaun pharaoh fir_aun
"""
# Filter function words in the appropriate language, not across languages.
EN_SKIP = set("""a an the and or but of to in is was are were i my you he she his her it
its they their for with as so has have your from by we them our at who whom that which
this be been what if on then those these him will do did can had when shall me us""".split())
ID_SKIP = set("""yang dan atau dari dengan ke kepada oleh di untuk bagi maka itu ini ia
dia mereka kamu nya aku kami kita engkau dia atas adalah telah jika akan dalam bahwa
pada lalu agar suatu tersebut ketika denganmu pun ya hai sebuah""".split())


def norm(text):
    return ''.join('ا' if c in 'ٱآأإ' else c for c in text
                   if unicodedata.category(c) == 'Lo' and c not in 'ۥۦ')


def rows(path):
    for line in path.read_text(encoding='utf-8').splitlines():
        if line.strip() and not line.startswith('#'):
            yield line.split('\t')


def aligned_words():
    notes = ASSETS / 'morphology'
    by_verse = defaultdict(list)
    for juz in range(1, 31):
        count = 0
        for entry, gloss in zip(rows(notes / f'juz{juz}.tsv'), rows(notes / f'gloss{juz}.tsv'), strict=True):
            ref, arabic, en = entry[:3]
            key, ind, _ = gloss
            if key != f'{ref}:{len(by_verse[ref]) + 1}':
                raise ValueError(key)
            by_verse[ref].append((norm(arabic), en, ind))
            count += 1
        if not count:
            raise ValueError(juz)
    return by_verse


def spans(ref, text, words):
    # Offsets refer to the original Android string, never the normalized form.
    if any(ord(c) > 0xffff for c in text):
        raise ValueError(f'{ref}: supplementary character requires UTF-16 offsets')
    parts = [m.span() for m in re.finditer(r'\S+', text) if norm(m[0])]
    if ref in ('2:181', '8:6', '13:37', '37:130'):
        combined = 'الياسين' if ref == '37:130' else 'بعدما'
        i = next(i for i, w in enumerate(words) if w[0] == combined)
        parts[i:i+2] = [(parts[i][0], parts[i+1][1])]
        if norm(text[slice(*parts[i])]) != combined:
            raise ValueError(ref)
    elif ref in ('15:7', '27:20', '36:22'):
        i = 3 if ref == '27:20' else 0
        if norm(text[slice(*parts[i])]).replace('ى', 'ي') != (words[i][0]+words[i+1][0]).replace('ى', 'ي'):
            raise ValueError(ref)
        parts.insert(i, parts[i])
    if len(parts) != len(words):
        raise ValueError(ref)
    return parts


def anchors(ar, en, ind):
    # Pin frequent polysemous queries to the actual Arabic word. In particular,
    # بشر can be a verb announcing news, and علم can be a verb of knowing.
    if ar in 'الناس للناس والناس بالناس الانسن للانسن اناس انسن واناسى والانس الانس انس انسيا'.split() or (
            ar in 'بشر بشرا لبشر للبشر البشر لبشرين ابشرا ابشر'.split() and 'manusia' in ind):
        yield 'manusia'
    if ar in 'العلم بعلم بعلمه علم علما علمه علمها علمهم علمى لعلم وعلما'.split() and (
            'knowledge' in en or ind & {'ilmu', 'pengetahuan', 'pengetahuannya', 'pengetahuanku'}
            or en == {'having', 'known'}):
        yield 'ilmu'
    if 'صبر' in ar or 'صابر' in ar or ar == 'صبار':
        yield 'sabar'
    if ar in 'السماء السموت سماء سموات سموت والسماء والسموت ويسماء'.split():
        yield 'langit'
    if ar in 'ارض ارضا ارضكم ارضنا ارضهم ارضى الارض وارض وارضا والارض وللارض يارض'.split():
        yield 'bumi'
    if ar in 'الماء بماء كماء ماء ماءك ماءها ماؤكم ماؤها وماء'.split():
        yield 'air'
    if ar in 'القمر للقمر وقمرا والقمر'.split():
        yield 'bulan'
    if ar in 'شهرا الاشهر والشهر الشهور اشهر بالشهر شهر الشهر شهرين'.split() and en & {'month', 'months'}:
        yield 'bulan kalender'
    if ar in 'نوركم ونور نوره بنورهم نورا لنوره بنور نورهم ونورهم النور نورنا نور والنور ضياء وضياء بضياء'.split():
        yield 'cahaya'
    if ar in 'الله فالله فلله لله ءالله تالله بالله ولله وتالله والله ابالله اللهم'.split():
        yield 'allah'
    if 'قرءان' in ar or ar == 'قرءنا':
        yield 'quran'
    if (('صلو' in ar or 'صلا' in ar or ar in 'صلاته صلاتى صلاتهم بصلاتك'.split())
            and en & {'prayer', 'prayers'} or ar in 'للمصلين المصلين'.split()
            or ar in 'يصلى يصلوا فليصلوا تصل صلى فصلى فصل'.split()
            and en & {'praying', 'prayed', 'pray', 'prays', 'them'}):
        yield 'salat'
    if ar == 'الفردوس' or ('جن' in ar and ('paradise' in en or ind & {'surga', 'sorga'})):
        yield 'surga'


def build():
    groups = {}
    aliases = {}
    for line in GROUPS.strip().splitlines():
        keys = [k.replace('_', ' ') for k in line.split()]
        groups[keys[0]] = keys
        for key in keys:
            if key in aliases:
                raise ValueError(key)
            aliases[key] = keys[0]
    pinned = set('manusia ilmu sabar bumi langit air surga'.split())
    pinned.update({'bulan', 'bulan kalender', 'cahaya', 'allah', 'quran', 'salat'})
    notes = aligned_words()
    with gzip.open(ASSETS / 'qpc_hafs_v22.dat', 'rt', encoding='utf-8') as source:
        verses = json.load(source)
    chapters = json.loads((ASSETS / 'surahs.json').read_text())
    refs = [f"{s['number']}:{a}" for s in chapters for a in range(1, s['numberOfAyahs']+1)]
    if list(notes) != refs or len(refs) != 6236 or sum(map(len, notes.values())) != 77429:
        raise ValueError('Unexpected study corpus')
    matches = defaultdict(dict)
    for n, (ref, (text, number)) in enumerate(zip(refs, verses, strict=True)):
        if n + 1 != number:
            raise ValueError(ref)
        words = notes[ref]
        for (ar, english, indonesian), (start, end) in zip(words, spans(ref, text, words), strict=True):
            en = set(re.findall('[a-z]{2,}', english.lower())) - EN_SKIP
            ind = set(re.findall('[a-z]{2,}', indonesian.lower())) - ID_SKIP
            # Never propagate equivalences transitively through a shared translation.
            concepts = {aliases.get(token, token) for token in en | ind} - pinned
            concepts.update(anchors(ar, en, ind))
            for concept in concepts:
                matches[concept].setdefault(n, (start, end))
    if groups.keys() - matches.keys():
        raise ValueError(groups.keys() - matches.keys())
    if len(set().union(*matches.values())) != len(refs):
        raise ValueError('A verse has no searchable words')
    # Big endian. Each group has ASCII aliases and a list of 32-bit locations.
    result = bytearray(struct.pack('>II', 1, len(matches)))
    for key, hits in sorted(matches.items()):
        names = groups.get(key, [key])
        aliases_bytes = '|'.join(names).encode('ascii')
        result.extend(struct.pack('>H', len(aliases_bytes)))
        result.extend(aliases_bytes)
        result.extend(struct.pack('>H', len(hits)))
        for n, (start, end) in hits.items():
            if not (0 <= n < 8192 and 0 <= start < 4096 and 0 < end - start < 128):
                raise ValueError((n, start, end))
            result.extend(struct.pack('>I', (n << 19) | (start << 7) | (end - start)))
    print(len(matches), 'entries,', len(groups.keys() & matches.keys()), 'alias groups,',
          len(set().union(*matches.values())), 'verses with searchable terms')
    print({k: len(matches[k]) for k in sorted(pinned)})
    return bytes(result)


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--check', action='store_true')
    data = build()
    if parser.parse_args().check:
        if gzip.decompress(OUTPUT.read_bytes()) != data:
            raise SystemExit('Stale concept index')
    else:
        OUTPUT.write_bytes(gzip.compress(data, mtime=0))
