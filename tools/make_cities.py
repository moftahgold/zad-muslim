"""Builds app/src/main/assets/cities.tsv from GeoNames (CC BY 4.0), as packed by geonamescache.

usage: python3 -I tools/make_cities.py <folder that holds geonamescache/data> <out.tsv>
"""
import json
import re
import sys

ARAB = set('LY EG TN DZ MA MR SD SS TD NE SA YE OM AE QA BH KW IQ JO PS LB SY SO DJ KM'.split())
LETTERS = re.compile(r'^[\u0621-\u063A\u0641-\u064A \-]+$')
ADMIN = ('شعبية', 'قرية', 'مدينة', 'قصر ', 'ولاية', 'بلدية', 'محافظة', 'مركز', 'دائرة', 'مرسى', 'منطقة', 'إمارة', 'امارة')

# GeoNames has no Arabic name for these, or puts a misspelling first.
LIBYA = {
    'Tripoli': 'طرابلس', 'Benghazi': 'بنغازي', 'Sabha': 'سبها', 'Ajdabiya': 'إجدابيا', 'Tarhuna': 'ترهونة',
    'Tājūrā’': 'تاجوراء', 'Qaşr Bin Ghashīr': 'قصر بن غشير', 'As Sawānī': 'السواني', 'Shahhat': 'شحات',
    'Al Aşābi‘ah': 'الأصابعة', 'Az Zahrā’': 'الزهراء', 'An Nāşirīyah': 'الناصرية', 'Ar Rayāyinah': 'الرياينة',
    'At Tāj': 'التاج', 'Jālū': 'جالو', 'Kiklah': 'ككلة', 'Qaşr Lībiyā': 'قصر ليبيا', 'Qirnādah': 'قرنادة',
    'Sulţān': 'سلطان', 'Al Jaghbūb': 'الجغبوب', 'Sīdī aş Şayd': 'سيدي الصيد', 'Al ‘Awinat': 'العوينات',
    'Al Qawāsim': 'القواسم', 'Al Ḩawāmid': 'الحوامد', 'Abū Zayyān': 'أبو زيان', 'Qarqūzah': 'قرقوزة',
    "Umm Sā'ad": 'أم سعد', "Wādī 'Utbah": 'وادي عتبة', 'Wardāmah': 'وردامة', 'Al Bardīyah': 'البردي',
    'Mukhaylá': 'المخيلي', 'Qaryat al Qī‘ān': 'القيعان', 'Qasr Abu Hadi': 'قصر أبو هادي', 'Idrī': 'إدري',
    'Al Jawf': 'الكفرة',
}
WORLD = {
    ('EG', 'Cairo'): 'القاهرة', ('SA', 'Makkah'): 'مكة المكرمة', ('SA', 'Medina'): 'المدينة المنورة',
    ('SA', 'Riyadh'): 'الرياض', ('SA', 'Jeddah'): 'جدة', ('SA', 'Dammam'): 'الدمام', ('SA', 'Ta’if'): 'الطائف',
    ('TR', 'Istanbul'): 'إسطنبول', ('TR', 'Ankara'): 'أنقرة', ('TR', 'İzmir'): 'إزمير', ('TR', 'Bursa'): 'بورصة',
    ('TR', 'Antalya'): 'أنطاليا', ('TR', 'Konya'): 'قونية', ('AE', 'Dubai'): 'دبي', ('AE', 'Abu Dhabi'): 'أبوظبي',
    ('AE', 'Sharjah'): 'الشارقة', ('QA', 'Doha'): 'الدوحة', ('KW', 'Kuwait City'): 'الكويت', ('BH', 'Manama'): 'المنامة',
    ('OM', 'Muscat'): 'مسقط', ('YE', 'Sanaa'): 'صنعاء', ('YE', 'Aden'): 'عدن', ('DZ', 'Algiers'): 'الجزائر',
    ('DZ', 'Oran'): 'وهران', ('DZ', 'Constantine'): 'قسنطينة', ('MA', 'Casablanca'): 'الدار البيضاء', ('MA', 'Rabat'): 'الرباط',
    ('MA', 'Fes'): 'فاس', ('MA', 'Marrakesh'): 'مراكش', ('MA', 'Tangier'): 'طنجة', ('TN', 'Tunis'): 'تونس', ('TN', 'Sfax'): 'صفاقس',
    ('TN', 'Sousse'): 'سوسة', ('SD', 'Khartoum'): 'الخرطوم', ('IQ', 'Baghdad'): 'بغداد', ('IQ', 'Basrah'): 'البصرة',
    ('IQ', 'Mosul'): 'الموصل', ('JO', 'Amman'): 'عمّان', ('PS', 'Gaza'): 'غزة', ('PS', 'Jerusalem'): 'القدس', ('IL', 'Jerusalem'): 'القدس',
    ('LB', 'Beirut'): 'بيروت', ('LB', 'Tripoli'): 'طرابلس الشام', ('SY', 'Damascus'): 'دمشق', ('SY', 'Aleppo'): 'حلب',
    ('SY', 'Homs'): 'حمص', ('MR', 'Nouakchott'): 'نواكشوط', ('SO', 'Mogadishu'): 'مقديشو', ('MT', 'Valletta'): 'فاليتا',
    ('GB', 'London'): 'لندن', ('GB', 'Manchester'): 'مانشستر', ('GB', 'Birmingham'): 'برمنغهام', ('FR', 'Paris'): 'باريس',
    ('FR', 'Marseille'): 'مرسيليا', ('FR', 'Lyon'): 'ليون', ('DE', 'Berlin'): 'برلين', ('DE', 'Munich'): 'ميونخ',
    ('DE', 'Hamburg'): 'هامبورغ', ('DE', 'Frankfurt am Main'): 'فرانكفورت', ('IT', 'Rome'): 'روما', ('IT', 'Milan'): 'ميلانو',
    ('ES', 'Madrid'): 'مدريد', ('ES', 'Barcelona'): 'برشلونة', ('NL', 'Amsterdam'): 'أمستردام', ('BE', 'Brussels'): 'بروكسل',
    ('CH', 'Geneva'): 'جنيف', ('CH', 'Zürich'): 'زيورخ', ('AT', 'Vienna'): 'فيينا', ('SE', 'Stockholm'): 'ستوكهولم',
    ('NO', 'Oslo'): 'أوسلو', ('DK', 'Copenhagen'): 'كوبنهاغن', ('GR', 'Athens'): 'أثينا', ('RU', 'Moscow'): 'موسكو',
    ('UA', 'Kyiv'): 'كييف', ('PL', 'Warsaw'): 'وارسو', ('US', 'New York City'): 'نيويورك', ('US', 'Washington'): 'واشنطن',
    ('US', 'Chicago'): 'شيكاغو', ('US', 'Houston'): 'هيوستن', ('US', 'Los Angeles'): 'لوس أنجلوس', ('CA', 'Toronto'): 'تورونتو',
    ('CA', 'Montréal'): 'مونتريال', ('CA', 'Ottawa'): 'أوتاوا', ('PK', 'Karachi'): 'كراتشي', ('PK', 'Lahore'): 'لاهور',
    ('PK', 'Islamabad'): 'إسلام آباد', ('IN', 'Delhi'): 'دلهي', ('IN', 'New Delhi'): 'نيودلهي', ('IN', 'Mumbai'): 'مومباي',
    ('BD', 'Dhaka'): 'دكا', ('MY', 'Kuala Lumpur'): 'كوالالمبور', ('SG', 'Singapore'): 'سنغافورة', ('ID', 'Jakarta'): 'جاكرتا',
    ('CN', 'Beijing'): 'بكين', ('CN', 'Shanghai'): 'شنغهاي', ('CN', 'Guangzhou'): 'غوانزو', ('JP', 'Tokyo'): 'طوكيو',
    ('KR', 'Seoul'): 'سيول', ('AU', 'Sydney'): 'سيدني', ('AU', 'Melbourne'): 'ملبورن', ('NG', 'Lagos'): 'لاغوس',
    ('NG', 'Abuja'): 'أبوجا', ('TD', "N'Djamena"): 'إنجمينا', ('NE', 'Niamey'): 'نيامي', ('ML', 'Bamako'): 'باماكو',
    ('SN', 'Dakar'): 'داكار', ('ET', 'Addis Ababa'): 'أديس أبابا', ('KE', 'Nairobi'): 'نيروبي', ('ZA', 'Johannesburg'): 'جوهانسبرغ',
    ('ZA', 'Cape Town'): 'كيب تاون', ('IR', 'Tehran'): 'طهران', ('AF', 'Kabul'): 'كابل', ('UZ', 'Tashkent'): 'طشقند',
    ('BR', 'São Paulo'): 'ساو باولو', ('AR', 'Buenos Aires'): 'بوينس آيرس', ('MX', 'Mexico City'): 'مكسيكو سيتي',
    ('BA', 'Sarajevo'): 'سراييفو', ('AL', 'Tirana'): 'تيرانا', ('MT', 'Birkirkara'): 'بيركيركارا', ('CY', 'Nicosia'): 'نيقوسيا',
}

EXTRA = {
    'Suez': 'السويس', 'Ismailia': 'الإسماعيلية', 'Al Manşūrah': 'المنصورة', 'Luxor': 'الأقصر', 'Aswan': 'أسوان',
    'Al Hufūf': 'الهفوف', 'Al Mubarraz': 'المبرز', 'Najaf': 'النجف', 'Al Mawşil al Jadīdah': 'الموصل الجديدة',
}


def odd(name):
    """Higher is less like standard Arabic spelling. GeoNames mixes in Uyghur, Egyptian dotless ya and typos."""
    words = name.split()
    return (
        3 * name.startswith('ئ') + 3 * sum('ى' in w[:-1] for w in words) + 2 * name.count('لأن')
        + sum(w.endswith('ى') for w in words) + sum(w.endswith('ه') for w in words)
        + 4 * name.startswith(ADMIN)
    )


def arabic(city):
    fixed = LIBYA.get(city['name']) if city['countrycode'] == 'LY' else WORLD.get((city['countrycode'], city['name']))
    if fixed:
        return fixed
    if city['name'] in EXTRA:
        return EXTRA[city['name']]
    names = []
    for raw in city['alternatenames']:
        name = re.sub(r'[\u064b-\u0652\u0640\u200e\u200f]', '', raw).strip()
        if LETTERS.match(name) and len(name) > 1:
            names.append(name)
    known = set(names)
    return min(names, key=lambda n: (odd(n) + 2 * ('ال' + n in known), -sum(n.count(c) for c in 'أإآ'), len(n)), default='')


def main(folder, out):
    data = json.load(open(f'{folder}/geonamescache/data/cities1000.json'))
    cities = [
        c for c in data.values()
        if c['population'] >= 15000 or (c['countrycode'] in ARAB and c['population'] >= 1000)
    ]
    cities.sort(key=lambda c: -c['population'])
    zones = sorted({c['timezone'] for c in cities})
    index = {z: i for i, z in enumerate(zones)}
    seen = set()
    with open(out, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\t'.join(zones) + '\n')
        for c in cities:
            name = arabic(c)
            key = (c['countrycode'], name or c['name'], round(c['latitude'], 1), round(c['longitude'], 1))
            if key in seen:
                continue
            seen.add(key)
            f.write('\t'.join([
                name, c['name'], c['countrycode'], str(round(c['latitude'] * 1e4)), str(round(c['longitude'] * 1e4)),
                str(index[c['timezone']]), str(c['population']),
            ]) + '\n')
    print(len(seen), 'cities', len(zones), 'zones')


main(*sys.argv[1:])
