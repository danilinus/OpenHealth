#!/usr/bin/env python3
"""
Сборка справочника норм `catalog/references.json` из этого файла: данные удобнее править здесь, чем в JSON.

    python tools/catalog/build_catalog.py            # пишет catalog/references.json
    python tools/catalog/build_catalog.py --check    # только проверка

Нормы — общие ориентиры (взрослые, если не указан возраст) по распространённым лабораторным справочникам; норма
из бланка лаборатории всегда главнее. Правило нормы: зоны green/yellow/orange («от..до», пустая сторона — без
границы) и условия: sex (female/male), age (годы «от..до», до — не включая), trimester (0 — любой срок, 1–3),
regions (коды из REGIONS), note. Из подходящих выбирается самое точное правило.

Коды параметров постоянные: на них ссылаются нормы профилей. Код не меняют и не переиспользуют.
"""
import json
import os
import sys

VERSION = 8

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT = os.path.join(ROOT, "catalog", "references.json")

NOTE = ("Общие ориентиры; норма из бланка лаборатории главнее. Зоны: \"от..до\", пустая граница — не задана. "
        "Правила norms: sex, age (годы, до — не включая), trimester (0 — любой срок), regions. Собирается "
        "tools/catalog/build_catalog.py.")

GROUPS = {
    "cbc": ("Общий анализ крови", "Complete blood count"),
    "biochem": ("Биохимия", "Biochemistry"),
    "liver": ("Печень и поджелудочная", "Liver and pancreas"),
    "kidney": ("Почки", "Kidneys"),
    "diabetes": ("Углеводный обмен", "Glucose metabolism"),
    "lipids": ("Липидный профиль", "Lipid profile"),
    "minerals": ("Электролиты и микроэлементы", "Electrolytes and minerals"),
    "iron": ("Обмен железа", "Iron metabolism"),
    "inflammation": ("Воспаление и иммунитет", "Inflammation and immunity"),
    "cardiac": ("Сердце", "Cardiac"),
    "thyroid": ("Щитовидная железа", "Thyroid"),
    "hormones": ("Гормоны", "Hormones"),
    "vitamins": ("Витамины", "Vitamins"),
    "coag": ("Свёртываемость", "Coagulation"),
    "markers": ("Онкомаркеры", "Tumor markers"),
    "infections": ("Инфекции", "Infections"),
    "urine": ("Анализ мочи", "Urinalysis"),
    "swab": ("Мазок и ПЦР", "Swab and PCR"),
    "gas": ("Газы крови и КЩС", "Blood gases"),
    "bone": ("Костный обмен", "Bone metabolism"),
    "immunogram": ("Иммунограмма", "Lymphocyte subsets"),
    "autoimmune": ("Аутоантитела", "Autoantibodies"),
    "allergy": ("Аллергены (IgE)", "Allergens (IgE)"),
    "prenatal": ("Пренатальный скрининг", "Prenatal screening"),
    "drugs": ("Лекарства в крови", "Therapeutic drug monitoring"),
    "stool": ("Анализ кала", "Stool tests"),
    "semen": ("Спермограмма", "Semen analysis"),
    "other": ("Другое", "Other"),
}

REGIONS = {
    "cis": ("Россия и СНГ", "Russia and CIS"),
    "intl": ("Международные (США, Европа)", "International (US, Europe)"),
}


# Английские пояснения и нормы словами: без перевода сборка останавливается (KeyError)
NOTES_EN = {
    "нормализованное отношение": "normalized ratio",
    "ACG 2017": "ACG 2017",
    "ATA, I триместр": "ATA, 1st trimester",
    "ATA, II триместр": "ATA, 2nd trimester",
    "ATA, III триместр": "ATA, 3rd trimester",
    "терапевтический диапазон": "therapeutic range",
    "при беременности СОЭ растёт": "ESR rises during pregnancy",
    "утром": "in the morning",
    "при беременности лейкоцитов больше": "white cells are higher during pregnancy",
    "беременность: 8,5 и выше — гестационный диабет": "pregnancy: 8.5 and above is gestational diabetes",
    "беременность: 10,0 и выше — гестационный диабет": "pregnancy: 10.0 and above is gestational diabetes",
    "беременность: 5,1 и выше — гестационный диабет": "pregnancy: 5.1 and above is gestational diabetes",
    "постменопауза": "postmenopause",
    "ВОЗ: во II триместре — ниже 105": "WHO: below 105 in the 2nd trimester",
    "ВОЗ: анемия беременных — ниже 110": "WHO: anemia in pregnancy is below 110",
    "при беременности желательно не ниже 30": "preferably at least 30 during pregnancy",
    "вне беременности": "outside pregnancy",
    "у детей выше: растут кости": "higher in children: bones are growing",
    "классы sIgE: 0 — ниже 0,35": "sIgE classes: 0 is below 0.35",
    "IOM / NAM: достаточно от 20": "IOM / NAM: 20 and above is sufficient",
    "при беременности фибриноген растёт": "fibrinogen rises during pregnancy",
    "венозная плазма натощак": "fasting venous plasma",
    "в III триместре — плацентарная фракция": "placental fraction in the 3rd trimester",
    "артериальная кровь": "arterial blood",
    "выше 38 — риск преэклампсии": "above 38: risk of pre-eclampsia",
    "в III триместре чуть ниже": "slightly lower in the 3rd trimester",
    "зависит от фазы цикла": "depends on the cycle phase",
    "суточная моча": "24-hour urine",
    "FEU": "FEU",
}

DESCRIPTIONS_EN = {
    "hemoglobin": "Red-cell protein that carries oxygen. Low means anemia.",
    "egfr": "Estimated kidney function from creatinine; below 60 for three months in a row means chronic kidney disease.",
    "color_index": "How saturated red cells are with hemoglobin; used with manual counting.",
    "bun": "Urea nitrogen (US): multiply by 0.357 to get urea in mmol/L.",
}

WORDS_EN = {
    "оформленный": "formed", "мягкий": "soft", "не обнаружено": "not detected", "прозрачная": "clear",
    "единичные": "occasional", "NILM": "NILM", "коричневый": "brown", "норма (G/G)": "normal (G/G)",
    "норма (C/C)": "normal (C/C)", "незначительное количество": "small amount", "отрицательно": "negative",
    "соломенно-жёлтый": "straw-yellow", "светло-жёлтый": "light yellow", "жёлтый": "yellow",
}


def z(green=None, yellow=None, orange=None, sex=None, age=None, tri=None, regions=None, note=None):
    """Правило нормы."""
    r = {}
    for k, v in (("green", green), ("yellow", yellow), ("orange", orange)):
        if v is not None:
            r[k] = v
    if sex:
        r["sex"] = sex
    if age:
        r["age"] = age
    if tri is not None:
        r["trimester"] = tri
    if regions:
        r["regions"] = regions
    if note:
        r["note"] = note
        r["noteEn"] = NOTES_EN[note]
    return r


def f(green, **kw):
    return z(green, sex="female", **kw)


def m(green, **kw):
    return z(green, sex="male", **kw)


LABS = []


def lab(code, group, ru, en, aliases=(), unit="", norms=(), molar=None, specimen=None, units=None, desc=None, words=None):
    item = {"code": code, "group": group, "names": {"ru": ru, "en": en}}
    if aliases:
        item["aliases"] = list(aliases)
    if unit:
        item["unit"] = unit
    if molar:
        item["molarMass"] = molar
    if units:
        item["units"] = units
    if specimen:
        item["specimen"] = specimen
    if desc:
        item["description"] = {"ru": desc, "en": DESCRIPTIONS_EN[code]}
    if norms:
        item["norms"] = list(norms)
    if words:
        # Норма словами: допустимые результаты (цвет, прозрачность)
        item["normWords"] = {"ru": list(words), "en": [WORDS_EN[w] for w in words]}
    LABS.append(item)


# ---------------------------------------------------------------- Общий анализ крови
lab("hemoglobin", "cbc", "Гемоглобин", "Hemoglobin", ["Hb", "HGB", "Hgb"], "г/л", [
    f("120..150", yellow="110..160", orange="90..170"),
    m("130..170", yellow="120..180", orange="100..190"),
    z("110..140", yellow="100..", orange="90..", age="0.5..5"),
    z("115..145", yellow="105..", orange="90..", age="5..12"),
    z("120..160", yellow="110..", orange="90..", age="12..15"),
    f("110..140", yellow="100..", orange="90..", tri=1, note="ВОЗ: анемия беременных — ниже 110"),
    f("105..140", yellow="95..", orange="85..", tri=2, note="ВОЗ: во II триместре — ниже 105"),
    f("110..140", yellow="100..", orange="90..", tri=3),
], desc="Белок эритроцитов, переносит кислород. Низкий — анемия.")
lab("rbc", "cbc", "Эритроциты", "Red blood cells", ["RBC", "Эритроциты в крови"], "×10¹²/л", [
    f("3.8..5.1"), m("4.3..5.7"), z("3.7..5.3", age="1..12"), f("3.5..5.0", tri=0),
])
lab("wbc", "cbc", "Лейкоциты", "White blood cells", ["WBC", "Лейкоциты в крови"], "×10⁹/л", [
    z("4.0..9.0", yellow="3.5..11", orange="3.0..15"),
    z("6.0..17.5", age="0..1"), z("5.0..15.5", age="1..6"), z("4.5..13.5", age="6..16"),
    f("5.0..15", tri=0, note="при беременности лейкоцитов больше"),
])
lab("plt", "cbc", "Тромбоциты", "Platelets", ["PLT", "Тромбоциты в крови"], "×10⁹/л", [
    z("150..400", yellow="130..450", orange="100..600"),
    f("120..400", yellow="100..450", orange="80..600", tri=3, note="в III триместре чуть ниже"),
])
lab("hct", "cbc", "Гематокрит", "Hematocrit", ["HCT", "Ht"], "%", [f("35..45"), m("39..49"), f("32..42", tri=0)])
lab("esr", "cbc", "СОЭ", "Erythrocyte sedimentation rate", ["ESR", "Скорость оседания эритроцитов", "СОЭ по Вестергрену"], "мм/ч", [
    f("..20", yellow="..30"), m("..15", yellow="..25"),
    f("..30", yellow="..40", age="50.."), m("..20", yellow="..30", age="50.."),
    z("..10", age="..14"), f("..45", tri=0, note="при беременности СОЭ растёт"),
])
lab("mcv", "cbc", "Средний объём эритроцита", "Mean corpuscular volume", ["MCV"], "фл", [z("80..100")])
lab("mch", "cbc", "Среднее содержание гемоглобина в эритроците", "Mean corpuscular hemoglobin", ["MCH", "МСН"], "пг", [z("27..34")])
lab("mchc", "cbc", "Средняя концентрация гемоглобина в эритроците", "Mean corpuscular hemoglobin concentration", ["MCHC", "МСНС"], "г/л", [z("300..380")])
lab("rdw_cv", "cbc", "Ширина распределения эритроцитов, CV", "Red cell distribution width, CV", ["RDW-CV", "RDW", "RDW CV"], "%", [z("11.5..14.5")])
lab("rdw_sd", "cbc", "Ширина распределения эритроцитов, SD", "Red cell distribution width, SD", ["RDW-SD", "RDW SD"], "фл", [z("37..54")])
lab("mpv", "cbc", "Средний объём тромбоцитов", "Mean platelet volume", ["MPV"], "фл", [z("7.4..10.4")])
lab("pdw", "cbc", "Ширина распределения тромбоцитов", "Platelet distribution width", ["PDW"], "%", [z("10..20")])
lab("pct", "cbc", "Тромбокрит", "Plateletcrit", ["PCT"], "%", [z("0.15..0.40")])
lab("p_lcr", "cbc", "Коэффициент больших тромбоцитов", "Platelet large cell ratio", ["P-LCR"], "%", [z("13..43")])
lab("retic", "cbc", "Ретикулоциты", "Reticulocytes", ["RET", "RET%", "Ретикулоциты, %"], "%", [z("0.5..2.0")])
lab("neut_pct", "cbc", "Нейтрофилы, %", "Neutrophils, %", ["NEUT%", "Нейтрофилы", "NE%", "Нейтрофильные гранулоциты, %"], "%", [z("47..72")])
lab("neut_abs", "cbc", "Нейтрофилы, абс.", "Neutrophils, absolute", ["NEUT#", "NEUT", "NE#", "Нейтрофильные гранулоциты"], "×10⁹/л", [z("1.8..6.5"), z("1.5..8.5", age="1..16")])
lab("band_pct", "cbc", "Палочкоядерные нейтрофилы", "Band neutrophils", ["Палочкоядерные", "Палочкоядерные нейтрофилы, %"], "%", [z("1..6")])
lab("seg_pct", "cbc", "Сегментоядерные нейтрофилы", "Segmented neutrophils", ["Сегментоядерные", "Сегментоядерные нейтрофилы, %"], "%", [z("47..72")])
lab("band_abs", "cbc", "Палочкоядерные нейтрофилы, абс.", "Band neutrophils, absolute", ["Палочкоядерные, абс."], "×10⁹/л", [z("0.04..0.3")])
lab("seg_abs", "cbc", "Сегментоядерные нейтрофилы, абс.", "Segmented neutrophils, absolute", ["Сегментоядерные, абс."], "×10⁹/л", [z("2.0..5.5")])
lab("lymph_pct", "cbc", "Лимфоциты, %", "Lymphocytes, %", ["LYM%", "LYMPH%", "Лимфоциты", "LY%"], "%", [z("19..37"), z("30..60", age="1..6"), z("25..50", age="6..16")])
lab("lymph_abs", "cbc", "Лимфоциты, абс.", "Lymphocytes, absolute", ["LYM#", "LYMPH#", "LYMPH", "LY#"], "×10⁹/л", [z("1.0..4.8")])
lab("mono_pct", "cbc", "Моноциты, %", "Monocytes, %", ["MON%", "MONO%", "Моноциты", "MO%"], "%", [z("3..11")])
lab("mono_abs", "cbc", "Моноциты, абс.", "Monocytes, absolute", ["MON#", "MONO#", "MONO", "MO#"], "×10⁹/л", [z("0.1..0.8")])
lab("eos_pct", "cbc", "Эозинофилы, %", "Eosinophils, %", ["EO%", "EOS%", "Эозинофилы"], "%", [z("1..5")])
lab("eos_abs", "cbc", "Эозинофилы, абс.", "Eosinophils, absolute", ["EO#", "EOS#", "EO", "EOS"], "×10⁹/л", [z("0.02..0.5")])
lab("baso_pct", "cbc", "Базофилы, %", "Basophils, %", ["BA%", "BASO%", "Базофилы"], "%", [z("0..1")])
lab("baso_abs", "cbc", "Базофилы, абс.", "Basophils, absolute", ["BA#", "BASO#", "BASO"], "×10⁹/л", [z("..0.1")])
lab("nrbc", "cbc", "Нормобласты", "Nucleated red blood cells", ["NRBC", "NRBC%"], "%", [z("..0")])
lab("ig_pct", "cbc", "Незрелые гранулоциты", "Immature granulocytes", ["IG%", "IG"], "%", [z("..0.5")])

# ---------------------------------------------------------------- Биохимия
lab("total_protein", "biochem", "Общий белок", "Total protein", ["TP", "Белок общий"], "г/л", [z("64..83"), z("56..80", age="1..16"), f("55..75", tri=3)])
lab("albumin", "biochem", "Альбумин", "Albumin", ["ALB", "Альбумин в крови"], "г/л", [z("35..52"), f("28..45", tri=3)])
lab("globulin", "biochem", "Глобулины", "Globulins", ["GLOB"], "г/л", [z("20..35")])
lab("urea", "kidney", "Мочевина", "Urea", ["UREA", "Мочевина в крови", "Мочевина в сыворотке", "Harnstoff"], "ммоль/л", [z("2.8..7.2", yellow="..8.3"), z("1.8..6.4", age="..14"), z("3.0..9.2", age="60..")], molar="60.06")
lab("creatinine", "kidney", "Креатинин", "Creatinine", ["CREA", "Creat", "Креатинин в крови"], "мкмоль/л", [
    f("44..80", yellow="..100"), m("62..106", yellow="..130"),
    z("21..62", age="1..12"), f("35..70", tri=0),
], molar="113.12")
lab("egfr", "kidney", "Скорость клубочковой фильтрации", "Estimated GFR", ["СКФ", "eGFR", "СКФ CKD-EPI", "рСКФ"], "мл/мин/1,73м²", [z("90..", yellow="60..", orange="30..")],
    desc="Расчётная функция почек по креатинину; ниже 60 три месяца подряд — хроническая болезнь почек.")
lab("cystatin_c", "kidney", "Цистатин C", "Cystatin C", ["Cystatin C", "CysC"], "мг/л", [z("0.6..1.0")])
lab("uric_acid", "kidney", "Мочевая кислота", "Uric acid", ["UA", "URIC", "Мочевая кислота в крови"], "мкмоль/л", [f("143..340"), m("202..416")], molar="168.11")
lab("bilirubin_total", "liver", "Билирубин общий", "Total bilirubin", ["TBIL", "Билирубин", "BIL-T"], "мкмоль/л", [z("3.4..20.5", yellow="..34")], molar="584.66")
lab("bilirubin_direct", "liver", "Билирубин прямой", "Direct bilirubin", ["DBIL", "Билирубин связанный", "Билирубин конъюгированный", "BIL-D"], "мкмоль/л", [z("..5.1")], molar="584.66")
lab("bilirubin_indirect", "liver", "Билирубин непрямой", "Indirect bilirubin", ["IBIL", "Билирубин свободный", "Билирубин неконъюгированный"], "мкмоль/л", [z("..17")], molar="584.66")
lab("alt", "liver", "АЛТ", "ALT", ["ALT", "АлАТ", "Аланинаминотрансфераза", "GPT", "ALAT"], "Ед/л", [
    f("..33", yellow="..66", orange="..99"), m("..41", yellow="..82", orange="..123"),
    f("..25", yellow="..50", orange="..99", regions=["intl"], note="ACG 2017"),
    m("..33", yellow="..66", orange="..123", regions=["intl"], note="ACG 2017"),
])
lab("ast", "liver", "АСТ", "AST", ["AST", "АсАТ", "Аспартатаминотрансфераза", "GOT", "ASAT"], "Ед/л", [f("..32", yellow="..64", orange="..96"), m("..40", yellow="..80", orange="..120")])
lab("ggt", "liver", "ГГТ", "GGT", ["GGT", "Гамма-глутамилтрансфераза", "ГГТП", "Гамма-ГТ", "Гамма-глутамилтранспептидаза"], "Ед/л", [f("..40"), m("..60")])
lab("alp", "liver", "Щелочная фосфатаза", "Alkaline phosphatase", ["ALP", "ЩФ", "Фосфатаза щелочная"], "Ед/л", [
    f("35..105"), m("40..130"), z("..420", age="..15", note="у детей выше: растут кости"),
    f("..250", tri=3, note="в III триместре — плацентарная фракция"),
])
lab("ldh", "biochem", "ЛДГ", "Lactate dehydrogenase", ["LDH", "ЛДГ общая", "Лактатдегидрогеназа"], "Ед/л", [z("..247")])
lab("ck", "cardiac", "Креатинкиназа", "Creatine kinase", ["CK", "КФК", "Креатинфосфокиназа", "CPK"], "Ед/л", [f("..167"), m("..190")])
lab("ck_mb", "cardiac", "Креатинкиназа-МВ", "CK-MB", ["CK-MB", "КФК-МВ"], "Ед/л", [z("..24")])
lab("amylase", "liver", "Амилаза", "Amylase", ["AMY", "Альфа-амилаза", "Амилаза общая"], "Ед/л", [z("28..100")])
lab("amylase_panc", "liver", "Амилаза панкреатическая", "Pancreatic amylase", ["P-AMY", "Панкреатическая амилаза"], "Ед/л", [z("8..53")])
lab("lipase", "liver", "Липаза", "Lipase", ["LIP", "LPS"], "Ед/л", [z("13..60")])
lab("cholinesterase", "liver", "Холинэстераза", "Cholinesterase", ["CHE", "Псевдохолинэстераза"], "Ед/л", [f("4260..11250"), m("5320..12920")])
lab("ammonia", "liver", "Аммиак", "Ammonia", ["NH3"], "мкмоль/л", [f("11..51"), m("16..60")])
lab("lactate", "biochem", "Лактат", "Lactate", ["Молочная кислота", "LAC"], "ммоль/л", [z("0.5..2.2")])
lab("homocysteine", "cardiac", "Гомоцистеин", "Homocysteine", ["HCY", "Hcy"], "мкмоль/л", [z("5..15", yellow="..30")])

# ---------------------------------------------------------------- Углеводный обмен
lab("glucose", "diabetes", "Глюкоза", "Glucose", ["GLU", "Glu", "Сахар крови", "Глюкоза в крови", "Глюкоза плазмы", "Глюкоза натощак"], "ммоль/л", [
    z("3.9..5.5", yellow="..6.9", orange="3.0.."),
    z("3.9..6.0", yellow="..6.9", orange="3.0..", regions=["cis"], note="венозная плазма натощак"),
    z("3.3..5.5", age="..14"),
    f("3.3..5.0", yellow="..6.9", orange="3.0..", tri=0, note="беременность: 5,1 и выше — гестационный диабет"),
], molar="180.16")
lab("hba1c", "diabetes", "Гликированный гемоглобин", "Glycated hemoglobin", ["HbA1c", "A1c", "Гликозилированный гемоглобин", "Гликогемоглобин"], "%", [z("4.0..5.6", yellow="..6.4")])
lab("insulin", "diabetes", "Инсулин", "Insulin", ["INS", "Инсулин натощак"], "мкЕд/мл", [z("2.6..24.9")], units={"пмоль/л": "0.144"})
lab("c_peptide", "diabetes", "С-пептид", "C-peptide", ["C-peptide", "C-пептид"], "нг/мл", [z("1.1..4.4")])
lab("homa_ir", "diabetes", "Индекс HOMA-IR", "HOMA-IR", ["HOMA-IR", "HOMA", "Индекс инсулинорезистентности"], "", [z("..2.7")])
lab("fructosamine", "diabetes", "Фруктозамин", "Fructosamine", ["FRA"], "мкмоль/л", [z("205..285")])

# ---------------------------------------------------------------- Липиды
lab("cholesterol", "lipids", "Холестерин общий", "Total cholesterol", ["CHOL", "Холестерин", "ОХС", "TC"], "ммоль/л", [z("..5.2", yellow="..6.2")], molar="386.65")
lab("ldl", "lipids", "ЛПНП", "LDL cholesterol", ["LDL", "LDL-C", "Холестерин ЛПНП", "Липопротеины низкой плотности", "ХС-ЛПНП"], "ммоль/л", [z("..3.0", yellow="..4.1", orange="..4.9")], molar="386.65")
lab("hdl", "lipids", "ЛПВП", "HDL cholesterol", ["HDL", "HDL-C", "Холестерин ЛПВП", "Липопротеины высокой плотности", "ХС-ЛПВП"], "ммоль/л", [f("1.2.."), m("1.0..")], molar="386.65")
lab("vldl", "lipids", "ЛПОНП", "VLDL cholesterol", ["VLDL", "Холестерин ЛПОНП", "Липопротеины очень низкой плотности"], "ммоль/л", [z("0.26..1.04")], molar="386.65")
lab("non_hdl", "lipids", "Холестерин не-ЛПВП", "Non-HDL cholesterol", ["Non-HDL", "Не-ЛПВП"], "ммоль/л", [z("..3.8", yellow="..4.9")], molar="386.65")
lab("triglycerides", "lipids", "Триглицериды", "Triglycerides", ["TG", "TRIG", "ТГ"], "ммоль/л", [z("..1.7", yellow="..2.2", orange="..5.6")], molar="885.7")
lab("atherogenic_index", "lipids", "Коэффициент атерогенности", "Atherogenic index", ["КА", "Индекс атерогенности"], "", [z("..3.0", yellow="..4.0")])
lab("apo_a1", "lipids", "Аполипопротеин A1", "Apolipoprotein A1", ["ApoA1", "Апо-A1", "Аполипопротеин А1"], "г/л", [f("1.08..2.25"), m("1.04..2.02")])
lab("apo_b", "lipids", "Аполипопротеин B", "Apolipoprotein B", ["ApoB", "Апо-B", "Аполипопротеин В"], "г/л", [z("..1.0", yellow="..1.3")])
lab("lp_a", "lipids", "Липопротеин (а)", "Lipoprotein (a)", ["Lp(a)", "Лп(а)", "Липопротеин a"], "мг/дл", [z("..30", yellow="..50")])

# ---------------------------------------------------------------- Электролиты и микроэлементы
lab("potassium", "minerals", "Калий", "Potassium", ["K", "K+", "Калий в крови"], "ммоль/л", [z("3.5..5.1", orange="3.0..6.0")], molar="39.098")
lab("sodium", "minerals", "Натрий", "Sodium", ["Na", "Na+", "Натрий в крови"], "ммоль/л", [z("136..145", orange="130..150")], molar="22.99")
lab("chloride", "minerals", "Хлор", "Chloride", ["Cl", "Cl-", "Хлориды"], "ммоль/л", [z("98..107")], molar="35.45")
lab("calcium", "minerals", "Кальций общий", "Total calcium", ["Ca", "Кальций"], "ммоль/л", [z("2.15..2.55"), z("2.2..2.7", age="..18")], molar="40.078")
lab("calcium_ionized", "minerals", "Кальций ионизированный", "Ionized calcium", ["Ca++", "Ca2+", "iCa", "Кальций ионизированный (свободный)"], "ммоль/л", [z("1.16..1.32")], molar="40.078")
lab("magnesium", "minerals", "Магний", "Magnesium", ["Mg"], "ммоль/л", [z("0.66..1.07")], molar="24.305")
lab("phosphorus", "minerals", "Фосфор неорганический", "Phosphate", ["P", "PHOS", "Фосфор", "Фосфаты"], "ммоль/л", [z("0.81..1.45"), z("1.0..2.0", age="..14")], molar="30.974")
lab("zinc", "minerals", "Цинк", "Zinc", ["Zn"], "мкмоль/л", [z("10.7..18.4")], molar="65.38")
lab("copper", "minerals", "Медь", "Copper", ["Cu"], "мкмоль/л", [f("12.6..24.4"), m("11..22")], molar="63.546")
lab("selenium", "minerals", "Селен", "Selenium", ["Se"], "мкг/л", [z("70..150")])
lab("iodine_urine", "minerals", "Йод в моче", "Urine iodine", ["Йод (моча)", "Иодурия"], "мкг/л", [z("100..300")], specimen="urine")
lab("bicarbonate", "minerals", "Бикарбонат", "Bicarbonate", ["HCO3", "HCO3-", "Бикарбонаты"], "ммоль/л", [z("22..29")])

# ---------------------------------------------------------------- Железо
lab("iron", "iron", "Железо", "Iron", ["Fe", "Железо сывороточное", "Сывороточное железо"], "мкмоль/л", [f("9..30.4"), m("11.6..31.3")], molar="55.845")
lab("ferritin", "iron", "Ферритин", "Ferritin", ["FER", "FERR"], "нг/мл", [
    f("13..150", yellow="10.."), m("30..400", yellow="20.."), z("7..140", age="1..16"),
    f("30..150", yellow="15..", tri=0, note="при беременности желательно не ниже 30"),
])
lab("transferrin", "iron", "Трансферрин", "Transferrin", ["TRF"], "г/л", [z("2.0..3.6"), f("2.0..4.5", tri=3)])
lab("tibc", "iron", "ОЖСС", "Total iron-binding capacity", ["TIBC", "Общая железосвязывающая способность сыворотки", "ОЖСС (общая железосвязывающая способность)"], "мкмоль/л", [z("45..77")])
lab("uibc", "iron", "НЖСС", "Unsaturated iron-binding capacity", ["UIBC", "Латентная железосвязывающая способность", "ЛЖСС"], "мкмоль/л", [z("20..62")])
lab("transferrin_sat", "iron", "Насыщение трансферрина железом", "Transferrin saturation", ["TSAT", "Коэффициент насыщения трансферрина", "КНТ"], "%", [f("15..50"), m("20..50")])
lab("stfr", "iron", "Растворимые рецепторы трансферрина", "Soluble transferrin receptor", ["sTfR"], "мг/л", [z("0.76..1.76")])

# ---------------------------------------------------------------- Воспаление и иммунитет
lab("crp", "inflammation", "С-реактивный белок", "C-reactive protein", ["CRP", "СРБ", "СРБ количественный", "C-реактивный белок"], "мг/л", [z("..5", yellow="..10", orange="..50")])
lab("hs_crp", "inflammation", "С-реактивный белок высокочувствительный", "High-sensitivity CRP", ["hs-CRP", "hsCRP", "вчСРБ"], "мг/л", [z("..1.0", yellow="..3.0")])
lab("procalcitonin", "inflammation", "Прокальцитонин", "Procalcitonin", ["PCT (прокальцитонин)", "ПКТ"], "нг/мл", [z("..0.05", yellow="..0.5", orange="..2")])
lab("aslo", "inflammation", "Антистрептолизин-О", "Antistreptolysin O", ["АСЛО", "ASLO", "ASO"], "Ед/мл", [z("..200"), z("..150", age="..14")])
lab("rf", "inflammation", "Ревматоидный фактор", "Rheumatoid factor", ["РФ", "RF"], "Ед/мл", [z("..14")])
lab("anti_ccp", "inflammation", "Антитела к циклическому цитруллинированному пептиду", "Anti-CCP antibodies", ["АЦЦП", "Anti-CCP", "АЦЦП (anti-CCP)"], "Ед/мл", [z("..17")])
lab("ige_total", "inflammation", "Иммуноглобулин E общий", "Total IgE", ["IgE", "IgE общий", "Иммуноглобулин E"], "Ед/мл", [z("..100"), z("..60", age="..10")])
lab("iga", "inflammation", "Иммуноглобулин A", "Immunoglobulin A", ["IgA", "Иммуноглобулин А"], "г/л", [z("0.7..4.0")])
lab("igg", "inflammation", "Иммуноглобулин G", "Immunoglobulin G", ["IgG", "Иммуноглобулин G общий"], "г/л", [z("7.0..16.0")])
lab("igm", "inflammation", "Иммуноглобулин M", "Immunoglobulin M", ["IgM", "Иммуноглобулин М"], "г/л", [f("0.4..2.3"), m("0.4..2.3")])
lab("c3", "inflammation", "Комплемент C3", "Complement C3", ["C3", "Компонент комплемента C3"], "г/л", [z("0.9..1.8")])
lab("c4", "inflammation", "Комплемент C4", "Complement C4", ["C4", "Компонент комплемента C4"], "г/л", [z("0.1..0.4")])
lab("ana", "inflammation", "Антинуклеарный фактор", "Antinuclear antibodies", ["АНФ", "ANA", "Антинуклеарные антитела"], "")
lab("interleukin6", "inflammation", "Интерлейкин-6", "Interleukin 6", ["IL-6", "ИЛ-6"], "пг/мл", [z("..7")])

# ---------------------------------------------------------------- Сердце
lab("troponin_i", "cardiac", "Тропонин I", "Troponin I", ["TnI", "cTnI", "Тропонин I высокочувствительный", "hs-TnI"], "нг/л", [f("..16"), m("..34")])
lab("troponin_t", "cardiac", "Тропонин T", "Troponin T", ["TnT", "cTnT", "hs-TnT", "Тропонин Т"], "нг/л", [z("..14")])
lab("nt_probnp", "cardiac", "NT-proBNP", "NT-proBNP", ["NT-proBNP", "Натрийуретический пептид", "N-концевой фрагмент мозгового натрийуретического пептида"], "пг/мл", [z("..125"), z("..450", age="75..")])
lab("bnp", "cardiac", "BNP", "BNP", ["BNP", "Мозговой натрийуретический пептид"], "пг/мл", [z("..100")])
lab("myoglobin", "cardiac", "Миоглобин", "Myoglobin", ["MYO"], "нг/мл", [f("..65"), m("..72")])

# ---------------------------------------------------------------- Щитовидная железа
lab("tsh", "thyroid", "ТТГ", "TSH", ["TSH", "Тиреотропный гормон", "Тиреотропин"], "мЕд/л", [
    z("0.4..4.0", yellow="..10", orange="0.1.."),
    z("0.7..6.0", age="1..6"), z("0.6..4.8", age="6..11"), z("0.5..4.3", age="11..17"),
    f("0.1..2.5", tri=1, note="ATA, I триместр"), f("0.2..3.0", tri=2, note="ATA, II триместр"), f("0.3..3.0", tri=3, note="ATA, III триместр"),
])
lab("ft4", "thyroid", "Т4 свободный", "Free T4", ["FT4", "fT4", "Свободный Т4", "Тироксин свободный", "Т4 св."], "пмоль/л", [z("9..19"), f("10..17", tri=2), f("8..15", tri=3)], molar="776.87")
lab("ft3", "thyroid", "Т3 свободный", "Free T3", ["FT3", "fT3", "Свободный Т3", "Трийодтиронин свободный", "Т3 св."], "пмоль/л", [z("2.6..5.7")], molar="650.98")
lab("t4_total", "thyroid", "Т4 общий", "Total T4", ["TT4", "Тироксин общий", "T4 общий"], "нмоль/л", [z("66..181")], molar="776.87")
lab("t3_total", "thyroid", "Т3 общий", "Total T3", ["TT3", "Трийодтиронин общий", "T3 общий"], "нмоль/л", [z("1.3..3.1")], molar="650.98")
lab("anti_tpo", "thyroid", "Антитела к ТПО", "Anti-TPO antibodies", ["АТ-ТПО", "Anti-TPO", "Антитела к тиреопероксидазе", "АТ к ТПО"], "Ед/мл", [z("..34")])
lab("anti_tg", "thyroid", "Антитела к тиреоглобулину", "Anti-thyroglobulin antibodies", ["АТ-ТГ", "Anti-TG", "АТ к ТГ"], "Ед/мл", [z("..115")])
lab("thyroglobulin", "thyroid", "Тиреоглобулин", "Thyroglobulin", ["TG (тиреоглобулин)", "Thyroglobulin (Tg)"], "нг/мл", [z("3.5..77")])
lab("trab", "thyroid", "Антитела к рецепторам ТТГ", "TSH receptor antibodies", ["АТ-рТТГ", "TRAb", "АТ к рецепторам ТТГ"], "Ед/л", [z("..1.75")])
lab("calcitonin", "thyroid", "Кальцитонин", "Calcitonin", ["CT", "Тирокальцитонин"], "пг/мл", [f("..5"), m("..8.4")])

# ---------------------------------------------------------------- Гормоны
lab("testosterone", "hormones", "Тестостерон общий", "Total testosterone", ["TESTO", "Тестостерон"], "нмоль/л", [f("0.29..1.67"), m("8.64..29"), m("6.68..25.7", age="50..")], molar="288.42")
lab("testosterone_free", "hormones", "Тестостерон свободный", "Free testosterone", ["Free testosterone", "fT"], "пг/мл", [f("..4.2"), m("47..244")])
lab("shbg", "hormones", "ГСПГ", "Sex hormone-binding globulin", ["SHBG", "Глобулин, связывающий половые гормоны", "ССГ"], "нмоль/л", [f("26..110"), m("18..54")])
lab("estradiol", "hormones", "Эстрадиол", "Estradiol", ["E2", "Эстрадиол (E2)"], "пг/мл", [f("12.5..498", note="зависит от фазы цикла"), m("11..44"), f("..54.7", age="55..", note="постменопауза")])
lab("progesterone", "hormones", "Прогестерон", "Progesterone", ["PRG", "P4"], "нмоль/л", [f("0.2..27", note="зависит от фазы цикла"), m("0.2..0.9")])
lab("lh", "hormones", "ЛГ", "Luteinizing hormone", ["LH", "Лютеинизирующий гормон"], "мЕд/л", [f("2.4..95.6", note="зависит от фазы цикла"), m("1.7..8.6")])
lab("fsh", "hormones", "ФСГ", "Follicle-stimulating hormone", ["FSH", "Фолликулостимулирующий гормон"], "мЕд/л", [f("1.5..21.5", note="зависит от фазы цикла"), m("1.5..12.4"), f("25.8..134.8", age="55..", note="постменопауза")])
lab("prolactin", "hormones", "Пролактин", "Prolactin", ["PRL"], "мЕд/л", [f("102..496"), m("86..324")])
lab("amh", "hormones", "Антимюллеров гормон", "Anti-Müllerian hormone", ["АМГ", "AMH"], "нг/мл", [f("1.0..10.0"), m("1.4..14")])
lab("dhea_s", "hormones", "ДГЭА-сульфат", "DHEA sulfate", ["DHEA-S", "ДГЭА-С", "Дегидроэпиандростерон-сульфат"], "мкг/дл", [f("35..430"), m("80..560")])
lab("cortisol", "hormones", "Кортизол", "Cortisol", ["CORT", "Кортизол утренний", "Гидрокортизон"], "нмоль/л", [z("166..507", note="утром")])
lab("acth", "hormones", "АКТГ", "ACTH", ["ACTH", "Адренокортикотропный гормон"], "пг/мл", [z("7.2..63.3", note="утром")])
lab("aldosterone", "hormones", "Альдостерон", "Aldosterone", ["ALD"], "пг/мл", [z("25..315")])
lab("renin", "hormones", "Ренин", "Renin", ["Ренин прямой"], "мкЕд/мл", [z("4.4..46.1")])
lab("pth", "hormones", "Паратгормон", "Parathyroid hormone", ["PTH", "ПТГ", "Паратиреоидный гормон"], "пг/мл", [z("15..65")])
lab("somatotropin", "hormones", "Соматотропный гормон", "Growth hormone", ["СТГ", "GH", "Гормон роста"], "нг/мл", [f("..8"), m("..3")])
lab("igf1", "hormones", "ИФР-1", "IGF-1", ["IGF-1", "Соматомедин C", "Инсулиноподобный фактор роста"], "нг/мл", [z("115..307"), z("75..212", age="60..")])
lab("hcg", "hormones", "ХГЧ", "hCG", ["hCG", "бета-ХГЧ", "Хорионический гонадотропин", "β-ХГЧ"], "мЕд/мл", [z("..5", note="вне беременности")])
lab("seventeen_ohp", "hormones", "17-ОН-прогестерон", "17-OH progesterone", ["17-OHP", "17-ОП", "17-гидроксипрогестерон"], "нмоль/л", [f("0.3..9.5"), m("0.5..6.4")])

# ---------------------------------------------------------------- Витамины
lab("vitamin_d", "vitamins", "Витамин D (25-OH)", "Vitamin D (25-OH)", ["25(OH)D", "25-OH D", "Витамин D", "Vitamin D", "Кальцидиол", "25-ОН витамин D"], "нг/мл", [
    z("30..100", yellow="20..", orange="10..150"),
    z("20..100", yellow="12..", orange="10..150", regions=["intl"], note="IOM / NAM: достаточно от 20"),
], molar="400.64")
lab("vitamin_b12", "vitamins", "Витамин B12", "Vitamin B12", ["B12", "Цианокобаламин", "Кобаламин", "Витамин В12"], "пг/мл", [z("191..663", yellow="150..900")], molar="1355.37")
lab("holotc", "vitamins", "Активный B12 (голотранскобаламин)", "Holotranscobalamin", ["HoloTC", "Активный витамин B12"], "пмоль/л", [z("35..")])
lab("folate", "vitamins", "Фолиевая кислота", "Folate", ["Фолаты", "B9", "Витамин B9", "Витамин В9"], "нг/мл", [z("3.1..20.5")], molar="441.4")
lab("vitamin_a", "vitamins", "Витамин A", "Vitamin A", ["Ретинол", "Витамин А"], "мкг/мл", [z("0.3..0.8")])
lab("vitamin_e", "vitamins", "Витамин E", "Vitamin E", ["Токоферол", "Витамин Е"], "мкг/мл", [z("5..18")])
lab("vitamin_b1", "vitamins", "Витамин B1", "Vitamin B1", ["Тиамин", "Витамин В1"], "нмоль/л", [z("70..180")])
lab("vitamin_b6", "vitamins", "Витамин B6", "Vitamin B6", ["Пиридоксин", "Витамин В6", "PLP"], "нмоль/л", [z("35..110")])
lab("vitamin_c", "vitamins", "Витамин C", "Vitamin C", ["Аскорбиновая кислота", "Витамин С"], "мг/л", [z("4..20")])

# ---------------------------------------------------------------- Свёртываемость
lab("inr", "coag", "МНО", "INR", ["INR", "Международное нормализованное отношение"], "", [z("0.85..1.15")])
lab("pt_sec", "coag", "Протромбиновое время", "Prothrombin time", ["ПВ", "PT", "Протромбиновое время, сек"], "с", [z("9.4..12.5")])
lab("pt_quick", "coag", "Протромбин по Квику", "Prothrombin (Quick)", ["Квик", "Протромбин по Квику, %", "Quick"], "%", [z("70..130")])
lab("aptt", "coag", "АЧТВ", "aPTT", ["APTT", "aPTT", "Активированное частичное тромбопластиновое время", "АПТВ"], "с", [z("25.1..36.5")])
lab("fibrinogen", "coag", "Фибриноген", "Fibrinogen", ["FIB", "Fib"], "г/л", [z("2..4"), f("2..6", tri=0, note="при беременности фибриноген растёт")])
lab("thrombin_time", "coag", "Тромбиновое время", "Thrombin time", ["ТВ", "TT"], "с", [z("10.3..16.6")])
lab("d_dimer", "coag", "D-димер", "D-dimer", ["D-dimer", "Д-димер"], "нг/мл", [z("..500", note="FEU"), z("..700", age="70..")])
lab("antithrombin", "coag", "Антитромбин III", "Antithrombin III", ["AT III", "Антитромбин"], "%", [z("83..128")])

# ---------------------------------------------------------------- Онкомаркеры
lab("psa_total", "markers", "ПСА общий", "Total PSA", ["PSA", "ПСА", "Простатспецифический антиген", "tPSA"], "нг/мл", [
    m("..4.0", yellow="..10"),
    m("..2.5", yellow="..10", age="..50"), m("..3.5", yellow="..10", age="50..60"),
    m("..4.5", yellow="..10", age="60..70"), m("..6.5", yellow="..10", age="70.."),
])
lab("psa_free", "markers", "ПСА свободный", "Free PSA", ["fPSA", "ПСА свободный, нг/мл"], "нг/мл", [m("..0.93")])
lab("psa_ratio", "markers", "ПСА свободный / общий", "Free/total PSA ratio", ["%fPSA", "Индекс ПСА"], "%", [m("25..")])
lab("cea", "markers", "РЭА", "CEA", ["CEA", "Раково-эмбриональный антиген"], "нг/мл", [z("..5")])
lab("afp", "markers", "АФП", "Alpha-fetoprotein", ["AFP", "Альфа-фетопротеин"], "МЕ/мл", [z("..5.8")])
lab("ca125", "markers", "CA 125", "CA 125", ["CA-125", "СА 125", "CA125"], "Ед/мл", [f("..35")])
lab("ca153", "markers", "CA 15-3", "CA 15-3", ["CA15-3", "СА 15-3"], "Ед/мл", [f("..25")])
lab("ca199", "markers", "CA 19-9", "CA 19-9", ["CA19-9", "СА 19-9"], "Ед/мл", [z("..37")])
lab("ca724", "markers", "CA 72-4", "CA 72-4", ["CA72-4", "СА 72-4"], "Ед/мл", [z("..6.9")])
lab("he4", "markers", "HE4", "HE4", ["HE 4", "Человеческий эпидидимальный белок 4"], "пмоль/л", [f("..70"), f("..140", age="50..")])
lab("cyfra211", "markers", "CYFRA 21-1", "CYFRA 21-1", ["CYFRA21-1", "Цифра 21-1"], "нг/мл", [z("..3.3")])
lab("nse", "markers", "НСЕ", "Neuron-specific enolase", ["NSE", "Нейронспецифическая енолаза"], "нг/мл", [z("..16.3")])
lab("scc", "markers", "SCC", "SCC antigen", ["SCC", "Антиген плоскоклеточной карциномы"], "нг/мл", [z("..1.5")])
lab("beta2_microglobulin", "markers", "Бета-2-микроглобулин", "Beta-2 microglobulin", ["B2M", "β2-микроглобулин"], "мг/л", [z("0.8..2.2")])

# ---------------------------------------------------------------- Инфекции (качественные: нормы нет, есть названия)
lab("hbsag", "infections", "HBsAg", "HBsAg", ["Поверхностный антиген гепатита B", "Австралийский антиген"])
lab("anti_hcv", "infections", "Антитела к гепатиту C", "Anti-HCV", ["Anti-HCV", "Анти-HCV", "Антитела к вирусу гепатита C"])
lab("hiv", "infections", "ВИЧ 1/2 (антиген и антитела)", "HIV 1/2 Ag/Ab", ["ВИЧ", "HIV", "HIV Ag/Ab"])
lab("syphilis", "infections", "Сифилис (суммарные антитела)", "Syphilis antibodies", ["Treponema pallidum", "Сифилис", "RW", "Реакция Вассермана"])
lab("h_pylori_igg", "infections", "Антитела к Helicobacter pylori IgG", "H. pylori IgG", ["H. pylori IgG", "Хеликобактер IgG"])
lab("toxo_igg", "infections", "Токсоплазма IgG", "Toxoplasma IgG", ["Toxoplasma gondii IgG"])
lab("rubella_igg", "infections", "Краснуха IgG", "Rubella IgG", ["Rubella IgG"])
lab("cmv_igg", "infections", "Цитомегаловирус IgG", "CMV IgG", ["CMV IgG", "ЦМВ IgG"])
lab("blood_group", "infections", "Группа крови", "Blood group", ["Группа крови AB0", "ABO"])
lab("rh_factor", "infections", "Резус-фактор", "Rh factor", ["Rh", "Резус"])

# ---------------------------------------------------------------- Анализ мочи (материал — моча)
U = "urine"
lab("urine_color", "urine", "Цвет мочи", "Urine color", ["Цвет (моча)", "Цвет"], specimen=U,
    words=["соломенно-жёлтый", "светло-жёлтый", "жёлтый"])
lab("urine_clarity", "urine", "Прозрачность мочи", "Urine clarity", ["Прозрачность (моча)", "Прозрачность", "Мутность", "Мутность мочи"], specimen=U,
    words=["прозрачная"])
lab("urine_ph", "urine", "Реакция мочи (pH)", "Urine pH", ["pH мочи", "Реакция мочи", "pH (моча)", "Кислотность мочи"], "", [z("5.0..7.0", yellow="4.5..8.0")], specimen=U)
lab("urine_sg", "urine", "Удельный вес мочи", "Urine specific gravity", ["Удельный вес (моча)", "Удельный вес", "Относительная плотность мочи", "Относительная плотность", "Плотность мочи", "SG"], "", [z("1.010..1.025", yellow="1.005..1.030")], specimen=U)
lab("urine_protein", "urine", "Белок в моче", "Urine protein", ["Белок мочи", "Белок (моча)", "PRO"], "г/л", [z("..0.14")], specimen=U)
lab("urine_glucose", "urine", "Глюкоза в моче", "Urine glucose", ["Глюкоза мочи", "Глюкоза (моча)", "GLU (моча)"], "ммоль/л", [z("..2.8")], specimen=U)
lab("urine_ketones", "urine", "Кетоновые тела в моче", "Urine ketones", ["Кетоновые тела", "Кетоновые тела (моча)", "Кетоны", "KET"], "ммоль/л", [z("..0.5")], specimen=U)
lab("urine_bilirubin", "urine", "Билирубин в моче", "Urine bilirubin", ["Билирубин (моча)", "BIL (моча)"], specimen=U, words=["не обнаружено"])
lab("urine_urobilinogen", "urine", "Уробилиноген в моче", "Urine urobilinogen", ["Уробилиноген", "Уробилиноген (моча)", "UBG"], "мкмоль/л", [z("..34")], specimen=U)
lab("urine_nitrite", "urine", "Нитриты в моче", "Urine nitrite", ["Нитриты", "Нитриты (моча)", "NIT"], specimen=U, words=["не обнаружено"])
lab("urine_hemoglobin", "urine", "Гемоглобин в моче", "Urine hemoglobin", ["Гемоглобин (моча)", "Кровь в моче", "Кровь (моча)", "BLD"], specimen=U, words=["не обнаружено"])
# Тест-полоска (физико-химические свойства) и микроскопия осадка — разные исследования с разными нормами: на полоске
# «не обнаружено», в осадке — счёт клеток. Разбор бланка выбирает вариант «(тест-полоска)» по разделу бланка.
lab("urine_le", "urine", "Лейкоцитарная эстераза", "Leukocyte esterase", ["Лейкоциты в моче (тест-полоска)", "Лейкоциты (тест-полоска)", "LEU"], "/мкл", [z("..0")], specimen=U)
lab("urine_rbc_strip", "urine", "Эритроциты в моче (тест-полоска)", "Urine blood (dipstick)", ["Эритроциты (тест-полоска)", "Кровь в моче (тест-полоска)", "ERY", "BLD (тест-полоска)"], "/мкл", [z("..0")], specimen=U)
lab("urine_rbc", "urine", "Эритроциты в моче", "Urine red blood cells", ["Эритроциты (моча)", "Эритроциты в осадке", "RBC (моча)"], "/мкл", [z("..20")], specimen=U)
lab("urine_rbc_unlysed", "urine", "Неизменённые эритроциты в моче", "Unlysed urine red cells", ["Нелизированные эритроциты (моча)", "Неизмененные эритроциты (моча)"], "/мкл", [z("..20")], specimen=U)
lab("urine_wbc", "urine", "Лейкоциты в моче", "Urine white blood cells", ["Лейкоциты (моча)", "Лейкоциты в осадке", "WBC (моча)"], "/мкл", [f("..25"), m("..18")], specimen=U)
lab("urine_wbc_clumps", "urine", "Скопления лейкоцитов в моче", "Urine WBC clumps", ["Скопления лейкоцитов (моча)"], "/мкл", [z("..2")], specimen=U)
lab("urine_epith", "urine", "Эпителий в моче", "Urine epithelial cells", ["Эпителиальные клетки (моча)", "Эпителий (моча)"], "/мкл", [z("..30")], specimen=U)
lab("urine_epith_sq", "urine", "Плоский эпителий в моче", "Urine squamous epithelium", ["Клетки плоского эпителия (моча)", "Эпителий плоский (моча)"], "/мкл", [z("..30")], specimen=U)
lab("urine_epith_nsq", "urine", "Неплоский эпителий в моче", "Urine non-squamous epithelium", ["Клетки неплоского эпителия (моча)"], "/мкл", [z("..6")], specimen=U)
lab("urine_epith_trans", "urine", "Переходный эпителий в моче", "Urine transitional epithelium", ["Клетки переходного эпителия (моча)", "Эпителий переходный (моча)"], "/мкл", [z("..4")], specimen=U)
lab("urine_epith_renal", "urine", "Почечный эпителий в моче", "Urine renal epithelium", ["Эпителиальные клетки почечных канальцев (моча)", "Эпителий почечный (моча)"], "/мкл", [z("..1")], specimen=U)
lab("urine_casts", "urine", "Цилиндры в моче", "Urine casts", ["Цилиндры (моча)"], "/мкл", [z("..1")], specimen=U)
lab("urine_casts_hyaline", "urine", "Гиалиновые цилиндры в моче", "Urine hyaline casts", ["Гиалиновые цилиндры (моча)"], "/мкл", [z("..1")], specimen=U)
lab("urine_casts_path", "urine", "Негиалиновые цилиндры в моче", "Urine pathological casts", ["Негиалиновые цилиндры (моча)", "Патологические цилиндры (моча)"], "/мкл", [z("..0")], specimen=U)
lab("urine_bacteria", "urine", "Бактерии в моче", "Urine bacteria", ["Бактерии (моча)"], "/мкл", [z("..100")], specimen=U)
lab("urine_yeast", "urine", "Дрожжевые клетки в моче", "Urine yeast", ["Дрожжевидные клетки (моча)", "Дрожжевые грибы (моча)", "Дрожжеподобные грибы (моча)", "Дрожжеподобные клетки (моча)"], "/мкл", [z("..1")], specimen=U)
lab("urine_crystals", "urine", "Кристаллы в моче", "Urine crystals", ["Кристаллы (моча)", "Соли (моча)"], "/мкл", [z("..10")], specimen=U)
lab("urine_oxalate", "urine", "Оксалаты кальция в моче", "Urine calcium oxalate crystals", ["Кристаллы оксалата кальция (моча)", "Кристаллы (оксалаты) (моча)", "Оксалаты (моча)"], "/мкл", [z("..10")], specimen=U)
lab("urine_atypical", "urine", "Атипичные клетки в моче", "Urine atypical cells", ["Атипичные клетки (моча)"], "/мкл", [z("..1")], specimen=U)
lab("urine_mucus", "urine", "Слизь в моче", "Urine mucus", ["Слизь (моча)"], "/мкл", [z("..1")], specimen=U)
lab("urine_sperm", "urine", "Сперматозоиды в моче", "Urine sperm", ["Сперматозоиды (моча)"], "/мкл", [z("..0")], specimen=U)
lab("urine_albumin", "urine", "Микроальбумин в моче", "Urine albumin", ["Микроальбумин", "Альбумин в моче", "Альбумин (моча)", "MAU"], "мг/л", [z("..20", yellow="..200")], specimen=U)
lab("urine_acr", "urine", "Альбумин/креатинин в моче", "Urine albumin/creatinine ratio", ["АКС", "ACR", "Соотношение альбумин/креатинин"], "мг/ммоль", [z("..3", yellow="..30")], specimen=U)
lab("urine_creatinine", "urine", "Креатинин в моче", "Urine creatinine", ["Креатинин (моча)"], "ммоль/л", [f("2.5..20"), m("3.5..25")], specimen=U, molar="113.12")
lab("urine_culture", "urine", "Посев мочи", "Urine culture", ["Бактериологический посев мочи", "Посев мочи на флору"], specimen=U)

# ---------------------------------------------------------------- Мазок (урогенитальный): микроскопия и ПЦР
S = "swab"
NO = ["не обнаружено"]
lab("swab_wbc", "swab", "Лейкоциты в мазке", "Smear white blood cells", ["Лейкоциты (мазок)", "Лейкоциты в п/з (мазок)"], "", [z("..5")], specimen=S)
lab("swab_epith", "swab", "Эпителий в мазке", "Smear epithelium", ["Эпителий (мазок)", "Эпителий в п/з (мазок)"], specimen=S)
lab("swab_flora", "swab", "Флора в мазке", "Smear flora", ["Флора (мазок)", "Микрофлора (мазок)"], specimen=S)
lab("swab_trichomonas", "swab", "Трихомонады в мазке", "Smear Trichomonas", ["Трихомонады (мазок)", "Trichomonas (мазок)"], specimen=S, words=NO)
lab("swab_gonococci", "swab", "Гонококки в мазке", "Smear gonococci", ["Гонококки (мазок)", "Gonococci (мазок)"], specimen=S, words=NO)
lab("swab_mucus", "swab", "Слизь в мазке", "Smear mucus", ["Слизь (мазок)"], specimen=S)
lab("swab_yeast", "swab", "Дрожжевые грибы в мазке", "Smear yeast", ["Дрожжевые грибы (мазок)", "Дрожжеподобные грибы (мазок)", "Грибы (мазок)"], specimen=S, words=NO)
lab("swab_key_cells", "swab", "Ключевые клетки в мазке", "Clue cells", ["Ключевые клетки (мазок)"], specimen=S, words=NO)
lab("pcr_ngo", "swab", "ДНК Neisseria gonorrhoeae", "Neisseria gonorrhoeae DNA", ["Neisseria gonorrhoeae", "N. gonorrhoeae", "Гонококк ПЦР"], specimen=S, words=NO)
lab("pcr_ctr", "swab", "ДНК Chlamydia trachomatis", "Chlamydia trachomatis DNA", ["Chlamydia trachomatis", "C. trachomatis", "Хламидии ПЦР"], specimen=S, words=NO)
lab("pcr_mge", "swab", "ДНК Mycoplasma genitalium", "Mycoplasma genitalium DNA", ["Mycoplasma genitalium", "M. genitalium"], specimen=S, words=NO)
lab("pcr_mho", "swab", "ДНК Mycoplasma hominis", "Mycoplasma hominis DNA", ["Mycoplasma hominis", "M. hominis"], specimen=S, words=NO)
lab("pcr_uur", "swab", "ДНК Ureaplasma urealyticum", "Ureaplasma urealyticum DNA", ["Ureaplasma urealyticum", "U. urealyticum"], specimen=S, words=NO)
lab("pcr_upa", "swab", "ДНК Ureaplasma parvum", "Ureaplasma parvum DNA", ["Ureaplasma parvum", "U. parvum"], specimen=S, words=NO)
lab("pcr_tva", "swab", "ДНК Trichomonas vaginalis", "Trichomonas vaginalis DNA", ["Trichomonas vaginalis", "T. vaginalis"], specimen=S, words=NO)
lab("pcr_hsv", "swab", "ДНК Herpes simplex virus 1/2", "Herpes simplex virus 1/2 DNA", ["Herpes simplex virus", "ВПГ 1/2", "HSV 1/2"], specimen=S, words=NO)
lab("pcr_hpv_hr", "swab", "ДНК ВПЧ высокого риска", "High-risk HPV DNA", ["ВПЧ высокого канцерогенного риска", "HPV high risk", "ВПЧ ВКР"], specimen=S, words=NO)

# ---------------------------------------------------------------- Другое
lab("calprotectin", "stool", "Кальпротектин", "Calprotectin", ["Фекальный кальпротектин"], "мкг/г", [z("..50", yellow="..200")], specimen="stool")
lab("occult_blood", "stool", "Скрытая кровь в кале", "Fecal occult blood", ["Кровь скрытая (кал)", "FOB", "Скрытая кровь"], specimen="stool")
lab("osmolality", "other", "Осмоляльность плазмы", "Plasma osmolality", ["Осмоляльность"], "мОсм/кг", [z("275..295")])

# ================================================================ v6: расширение справочника
# Источники перечня и написаний: LOINC Top 2000++ (NLM), профили и каталоги Инвитро, Гемотест, KDL, Хеликс, CMD,
# немецкие таблицы Laborwerte, ВОЗ (спермограмма, 6-е изд., 2021). Нормы — только там, где ориентир общий для лабораторий.


def more(code, *aliases):
    """Дополнительные написания существующего параметра."""
    item = next(l for l in LABS if l["code"] == code)
    item.setdefault("aliases", []).extend(aliases)


# ---------------------------------------------------------------- Новые написания уже известных параметров
more("hemoglobin", "Hämoglobin", "Hemoglobin (Hb)", "Гемоглобин (HGB)")
more("rbc", "Erythrozyten", "Erythrocytes", "Red blood cell count", "RBC count")
more("wbc", "Leukozyten", "Leuko", "Leukocytes", "White blood cell count", "WBC count")
more("plt", "Thrombozyten", "Thrombo", "Platelet count")
more("hct", "Hämatokrit", "Hkt")
more("esr", "СОЭ по Панченкову", "BSG", "Blutsenkung", "Sed rate")
more("rdw_cv", "Erythrocyte distribution width", "Ширина распределения эритроцитов по объёму")
more("mpv", "Platelet mean volume")
more("retic", "Retikulozyten", "Reticulocytes, %")
more("lymph_pct", "Lymphozyten")
more("mono_pct", "Monozyten")
more("eos_pct", "Eosinophile")
more("baso_pct", "Basophile")
more("neut_pct", "Neutrophile")
more("total_protein", "Gesamteiweiß", "Protein, total", "Total protein (serum)")
more("creatinine", "Cr", "Kreatinin", "Creatinine (serum)")
more("uric_acid", "Harnsäure", "Urate", "Мочевая кислота (урат)")
more("bilirubin_total", "Bilirubin gesamt", "Bilirubin, total", "Билирубин общий (TBIL)")
more("bilirubin_direct", "Bilirubin direkt", "Bilirubin, direct")
more("alp", "Alkalische Phosphatase", "AP")
more("alt", "Alanine aminotransferase", "Alaninaminotransferase", "GPT (ALT)")
more("ast", "Aspartate aminotransferase", "Aspartataminotransferase", "GOT (AST)")
more("ggt", "Gamma glutamyl transferase", "Gamma-GT", "γ-GT")
more("ldh", "LDH (лактатдегидрогеназа)", "Laktatdehydrogenase")
more("amylase", "Alpha-Amylase")
more("glucose", "Blutzucker", "Glukose", "Glucose, fasting", "Fasting glucose", "Глюкоза венозной плазмы")
more("hba1c", "Hemoglobin A1c", "Hämoglobin A1c", "HbA1c (гликированный гемоглобин)")
more("cholesterol", "Холестерол общий", "Холестерол", "Cholesterin", "Gesamtcholesterin", "Cholesterol, total")
more("ldl", "Холестерол ЛПНП", "Холестерол-ЛПНП", "LDL-Cholesterin", "ЛПНП прямой")
more("hdl", "Холестерол ЛПВП", "Холестерол-ЛПВП", "HDL-Cholesterin")
more("vldl", "Холестерол ЛПОНП")
more("triglycerides", "Triglyzeride", "Triglyceride")
more("potassium", "Kalium")
more("sodium", "Natrium")
more("chloride", "Chlorid")
more("calcium", "Kalzium", "Calcium, total")
more("magnesium", "Magnesium (Mg)")
more("phosphorus", "Phosphat", "Phosphorus")
more("bicarbonate", "Бикарбонат (HCO3)", "Стандартный бикарбонат", "HCO3std", "Hydrogencarbonat")
more("iron", "Eisen", "Iron, serum")
more("tibc", "Iron binding capacity", "Железосвязывающая способность сыворотки", "ЖСС")
more("transferrin_sat", "Iron saturation", "Transferrinsättigung", "Процент насыщения трансферрина")
more("crp", "CRP (С-реактивный белок)", "C reactive protein")
more("aslo", "АСЛ-О", "Streptolysin O Ab", "Antistreptolysin")
more("rf", "Ревмофактор", "Rheumafaktor")
more("anti_ccp", "Антитела к цитруллинированному пептиду", "Cyclic citrullinated peptide Ab")
more("ana", "Nuclear Ab", "ANA-скрининг", "Антитела к ядерным антигенам")
more("troponin_i", "Troponin I cardiac", "hs-cTnI")
more("troponin_t", "Troponin T cardiac", "hs-cTnT")
more("nt_probnp", "Natriuretic peptide B prohormone", "NT-proBNP (N-терминальный фрагмент)")
more("bnp", "Natriuretic peptide B")
more("tsh", "Thyrotropin", "TSH basal", "Тиреотропный гормон (ТТГ)")
more("ft4", "Free thyroxine", "Thyroxine free", "fT4 (свободный тироксин)")
more("ft3", "Free triiodothyronine", "Triiodothyronine free")
more("anti_tpo", "Thyroperoxidase Ab", "TPO-AK")
more("anti_tg", "Thyroglobulin Ab", "TAK")
more("trab", "TSH receptor Ab", "TRAK")
more("fsh", "Follitropin")
more("lh", "Lutropin")
more("acth", "Corticotropin", "Кортикотропин")
more("somatotropin", "Somatotropin")
more("pth", "Parathyrin", "PTH intact", "Паратгормон интактный")
more("hcg", "Choriogonadotropin", "ХГЧ общий", "Total hCG")
more("estradiol", "Estradiol (E2)", "Östradiol")
more("vitamin_d", "25-гидроксивитамин D", "25-гидроксикальциферол", "Витамин D 25-OH", "25-OH-Vitamin D", "25-Hydroxyvitamin D", "Calcidiol")
more("vitamin_b12", "Cobalamin", "Vitamin B12 (cobalamin)")
more("folate", "Folsäure", "Folic acid", "Фолиевая кислота в сыворотке")
more("vitamin_a", "Retinol")
more("pt_quick", "Quick-Wert", "Протромбин по Квику (%)")
more("aptt", "PTT", "Activated partial thromboplastin time")
more("d_dimer", "D-Dimere", "Fibrin D-dimer")
more("psa_total", "Prostate specific antigen", "PSA total", "ПСА общий (PSA)")
more("psa_free", "Prostate specific antigen free", "PSA free")
more("cea", "Carcinoembryonic antigen")
more("afp", "Alpha-1-fetoprotein")
more("ca125", "Cancer antigen 125")
more("ca153", "Cancer antigen 15-3")
more("ca199", "Cancer antigen 19-9")
more("urine_ketones", "Ацетон в моче", "Ацетон (моча)", "Ketones (urine)")
more("urine_nitrite", "Nitrite (urine)")
more("urine_protein", "Protein (urine)", "Protein, urine")
more("urine_albumin", "Microalbumin (urine)", "Microalbumin")
more("urine_acr", "Microalbumin/Creatinine", "Albumin/Creatinine (urine)", "Альбумин-креатининовое соотношение")
more("urine_color", "Color of urine", "Urine colour")
more("urine_clarity", "Appearance of urine", "Urine appearance", "Clarity of urine")
more("urine_sg", "Specific gravity (urine)", "Spezifisches Gewicht")
more("urine_rbc", "Erythrocytes (urine sediment)")
more("urine_wbc", "Leukocytes (urine sediment)")
more("urine_casts_hyaline", "Hyaline casts")
more("occult_blood", "FIT", "iFOB", "Гемоглобин в кале", "Иммунохимический тест на скрытую кровь", "Hemoglobin gastrointestinal")
more("calprotectin", "Кальпротектин в кале", "Calprotectin (stool)")

# ---------------------------------------------------------------- Общий анализ крови: дополнительно
lab("color_index", "cbc", "Цветовой показатель", "Color index", ["ЦП", "Цв. показатель"], "", [z("0.85..1.05")],
    desc="Насыщенность эритроцитов гемоглобином: так считают при ручном подсчёте.")
lab("retic_abs", "cbc", "Ретикулоциты, абс.", "Reticulocytes, absolute", ["RET#", "Ретикулоциты абс."], "×10⁹/л", [z("25..85")])
lab("ret_he", "cbc", "Гемоглобин в ретикулоцитах", "Reticulocyte hemoglobin", ["RET-He", "Ret-He", "CHr", "Эквивалент гемоглобина в ретикулоцитах"], "пг", [z("28..36")])
lab("irf", "cbc", "Фракция незрелых ретикулоцитов", "Immature reticulocyte fraction", ["IRF"], "%")
lab("ig_abs", "cbc", "Незрелые гранулоциты, абс.", "Immature granulocytes, absolute", ["IG#"], "×10⁹/л", [z("..0.06")])
lab("nrbc_abs", "cbc", "Нормобласты, абс.", "Nucleated red blood cells, absolute", ["NRBC#"], "×10⁹/л", [z("..0")])
lab("atyp_lymph", "cbc", "Атипичные мононуклеары", "Variant lymphocytes", ["Атипичные лимфоциты", "Реактивные лимфоциты", "Reactive lymphocytes", "Lymphocytes Variant", "Атипичные мононуклеары, %"], "%", [z("..0")])
lab("plasma_cells", "cbc", "Плазматические клетки", "Plasma cells", ["Плазмоциты"], "%", [z("..0")])
lab("blasts", "cbc", "Бласты", "Blasts", ["Бластные клетки", "Blasten"], "%", [z("..0")])
lab("promyelocytes", "cbc", "Промиелоциты", "Promyelocytes", ["Promyelozyten"], "%", [z("..0")])
lab("myelocytes", "cbc", "Миелоциты", "Myelocytes", ["Myelozyten"], "%", [z("..0")])
lab("metamyelocytes", "cbc", "Метамиелоциты", "Metamyelocytes", ["Юные нейтрофилы", "Юные", "Metamyelozyten"], "%", [z("..0")])
lab("anisocytosis", "cbc", "Анизоцитоз", "Anisocytosis", ["Anisozytose"], words=["не обнаружено"])
lab("poikilocytosis", "cbc", "Пойкилоцитоз", "Poikilocytosis", ["Poikilozytose"], words=["не обнаружено"])
lab("hypochromia", "cbc", "Гипохромия", "Hypochromia", ["Гипохромия эритроцитов"], words=["не обнаружено"])
lab("hb_a2", "cbc", "Гемоглобин A2", "Hemoglobin A2", ["HbA2", "Hb A2"], "%", [z("2.0..3.3")])
lab("hb_f", "cbc", "Фетальный гемоглобин", "Hemoglobin F", ["HbF", "Hb F", "Гемоглобин F"], "%", [z("..1.0")])

# ---------------------------------------------------------------- Биохимия: белки и ферменты
lab("ag_ratio", "biochem", "Альбумин-глобулиновый коэффициент", "Albumin/globulin ratio", ["A/G", "А/Г", "Альбумин/глобулин", "Albumin/Globulin"], "", [z("1.1..2.5")])
lab("spe_albumin", "biochem", "Альбумин, %", "Albumin fraction, %", ["Альбумин (электрофорез)", "Альбумины, %", "Альбуминовая фракция"], "%", [z("55.8..66.1")])
lab("spe_alpha1", "biochem", "Альфа-1-глобулины", "Alpha-1 globulin", ["Альфа-1-глобулины, %", "Альфа1-глобулины", "α1-глобулины", "Alpha 1 globulin", "Альфа-1 глобулины"], "%", [z("2.9..4.9")])
lab("spe_alpha2", "biochem", "Альфа-2-глобулины", "Alpha-2 globulin", ["Альфа-2-глобулины, %", "Альфа2-глобулины", "α2-глобулины", "Alpha 2 globulin", "Альфа-2 глобулины"], "%", [z("7.1..11.8")])
lab("spe_beta", "biochem", "Бета-глобулины", "Beta globulin", ["Бета-глобулины, %", "β-глобулины", "Beta globulin", "Бета глобулины"], "%", [z("8.4..13.1")])
lab("spe_beta1", "biochem", "Бета-1-глобулины", "Beta-1 globulin", ["Бета1-глобулины", "β1-глобулины"], "%")
lab("spe_beta2", "biochem", "Бета-2-глобулины", "Beta-2 globulin", ["Бета2-глобулины", "β2-глобулины"], "%")
lab("spe_gamma", "biochem", "Гамма-глобулины", "Gamma globulin", ["Гамма-глобулины, %", "γ-глобулины", "Gamma globulin", "Гамма глобулины"], "%", [z("11.1..18.8")])
lab("m_protein", "biochem", "Парапротеин (М-градиент)", "Monoclonal protein", ["М-градиент", "Парапротеин", "M-protein", "Protein monoclonal", "Моноклональный белок"], "г/л", [z("..0")])
lab("prealbumin", "biochem", "Преальбумин", "Prealbumin", ["Транстиретин", "Transthyretin", "PAB"], "г/л", [z("0.2..0.4")])
lab("ceruloplasmin", "biochem", "Церулоплазмин", "Ceruloplasmin", ["CER", "Coeruloplasmin"], "г/л", [z("0.2..0.6")])
lab("haptoglobin", "biochem", "Гаптоглобин", "Haptoglobin", ["HPT", "Haptoglobin (HP)"], "г/л", [z("0.3..2.0")])
lab("a1_antitrypsin", "biochem", "Альфа-1-антитрипсин", "Alpha-1 antitrypsin", ["A1AT", "AAT", "Альфа1-антитрипсин", "α1-антитрипсин", "Alpha 1 antitrypsin"], "г/л", [z("0.9..2.0")])
lab("a2_macroglobulin", "biochem", "Альфа-2-макроглобулин", "Alpha-2 macroglobulin", ["A2M", "α2-макроглобулин"], "г/л")
lab("acid_phosphatase", "biochem", "Кислая фосфатаза", "Acid phosphatase", ["ACP", "Фосфатаза кислая"], "Ед/л")
lab("aldolase", "biochem", "Альдолаза", "Aldolase", ["ALD (альдолаза)"], "Ед/л", [z("..7.6")])
lab("ace", "biochem", "Ангиотензинпревращающий фермент", "Angiotensin converting enzyme", ["АПФ", "ACE", "SACE"], "Ед/л")
lab("bile_acids", "liver", "Желчные кислоты", "Bile acids", ["Желчные кислоты общие", "Total bile acids", "TBA", "Gallensäuren"], "мкмоль/л", [z("..10")])
lab("anion_gap", "biochem", "Анионный интервал", "Anion gap", ["Анионная разница", "AG", "Anionenlücke"], "ммоль/л", [z("8..16")])
lab("co2_total", "gas", "CO2 общий", "Total CO2", ["TCO2", "tCO2", "Углекислый газ общий", "Carbon dioxide total", "CO2"], "ммоль/л", [z("22..29")])
lab("beta_hb", "diabetes", "Бета-гидроксибутират", "Beta-hydroxybutyrate", ["β-гидроксибутират", "BHB", "3-гидроксибутират", "Кетоновые тела в крови"], "ммоль/л", [z("..0.6", yellow="..1.5", orange="..3")])
lab("bun", "kidney", "Азот мочевины", "Blood urea nitrogen", ["BUN", "Urea nitrogen", "Азот мочевины крови", "Harnstoff-N"], "мг/дл", [z("7..20")], molar="28.014",
    desc="Азот мочевины (США): в мочевину ммоль/л переводится как ×0,357.")
lab("bun_creatinine_ratio", "kidney", "Отношение азота мочевины к креатинину", "BUN/creatinine ratio", ["BUN/Creatinine", "Urea nitrogen/Creatinine", "BUN/Creat"], "", [z("10..20")])
lab("creatinine_clearance", "kidney", "Клиренс креатинина", "Creatinine clearance", ["CrCl", "Проба Реберга", "Клиренс креатинина (проба Реберга)", "Creatinine renal clearance"], "мл/мин", [f("88..128"), m("97..137")])
lab("osmolality_urine", "urine", "Осмоляльность мочи", "Urine osmolality", ["Осмоляльность (моча)", "Osmolality of urine"], "мОсм/кг", [z("50..1200")], specimen="urine")
lab("serum_amyloid_a", "inflammation", "Сывороточный амилоид А", "Serum amyloid A", ["SAA", "Амилоид А"], "мг/л", [z("..6.4")])
lab("presepsin", "inflammation", "Пресепсин", "Presepsin", ["sCD14-ST"], "пг/мл")
lab("ecp", "allergy", "Эозинофильный катионный белок", "Eosinophil cationic protein", ["ECP", "ЭКБ"], "мкг/л", [z("..24")])
lab("tryptase", "allergy", "Триптаза", "Tryptase", ["Триптаза общая", "Tryptase total"], "мкг/л", [z("..11.4")])
lab("ige_specific", "allergy", "Специфический IgE", "Specific IgE", ["sIgE", "IgE специфический"], "кЕд/л", [z("..0.35", yellow="..3.5", orange="..17.5")])

# ---------------------------------------------------------------- Углеводный обмен: дополнительно
lab("glucose_1h", "diabetes", "Глюкоза через 1 час после нагрузки", "Glucose 1 h post load", ["Глюкоза через 1 час", "Глюкоза, 60 мин", "ГТТ 60 мин", "ПГТТ 1 час", "Glucose 1 hour"], "ммоль/л", [
    z("..10.0", yellow="..11.0"), f("..10.0", tri=0, note="беременность: 10,0 и выше — гестационный диабет"),
], molar="180.16")
lab("glucose_2h", "diabetes", "Глюкоза через 2 часа после нагрузки", "Glucose 2 h post load", ["Глюкоза через 2 часа", "Глюкоза, 120 мин", "ГТТ 120 мин", "ПГТТ 2 часа", "Glucose 2 hour", "2-h OGTT"], "ммоль/л", [
    z("..7.8", yellow="..11.0"), f("..8.5", tri=0, note="беременность: 8,5 и выше — гестационный диабет"),
], molar="180.16")
lab("eag", "diabetes", "Средний уровень глюкозы (eAG)", "Estimated average glucose", ["eAG", "Расчётная средняя глюкоза", "Glucose mean value"], "ммоль/л", molar="180.16")
lab("anti_gad", "diabetes", "Антитела к глутаматдекарбоксилазе", "GAD antibodies", ["Anti-GAD", "GAD65", "Антитела к GAD", "Ат к GAD"], "Ед/мл")
lab("anti_ia2", "diabetes", "Антитела к тирозинфосфатазе (IA-2)", "IA-2 antibodies", ["Anti-IA2", "IA-2A", "Антитела к IA-2"], "Ед/мл")
lab("anti_insulin", "diabetes", "Антитела к инсулину", "Insulin antibodies", ["IAA", "Ат к инсулину"], "Ед/мл")
lab("islet_ab", "diabetes", "Антитела к островковым клеткам", "Islet cell antibodies", ["ICA (островковые клетки)", "Антитела к бета-клеткам"])
lab("proinsulin", "diabetes", "Проинсулин", "Proinsulin", [], "пмоль/л")

# ---------------------------------------------------------------- Липиды: дополнительно
lab("chol_hdl_ratio", "lipids", "Холестерин общий / ЛПВП", "Cholesterol/HDL ratio", ["Cholesterol total/HDL", "TC/HDL", "Chol/HDL"], "", [z("..5.0")])
lab("ldl_hdl_ratio", "lipids", "ЛПНП / ЛПВП", "LDL/HDL ratio", ["LDL/HDL"], "", [z("..3.0")])
lab("apob_apoa1", "lipids", "Отношение ApoB/ApoA1", "ApoB/ApoA1 ratio", ["ApoB/ApoA1", "Апо-B/Апо-A1"], "", [f("..0.8"), m("..0.9")])

# ---------------------------------------------------------------- Электролиты, микроэлементы, токсичные металлы
lab("calcium_corrected", "minerals", "Кальций скорректированный", "Corrected calcium", ["Кальций, скорректированный на альбумин", "Albumin-adjusted calcium", "Ca corr"], "ммоль/л", [z("2.15..2.55")], molar="40.078")
lab("chromium", "minerals", "Хром", "Chromium", [], "мкг/л")
lab("manganese", "minerals", "Марганец", "Manganese", ["Mn"], "мкг/л")
lab("cobalt", "minerals", "Кобальт", "Cobalt", [], "мкг/л")
lab("lead", "minerals", "Свинец", "Lead", ["Pb", "Свинец в крови"], "мкг/л", [z("..50")])
lab("mercury", "minerals", "Ртуть", "Mercury", ["Hg"], "мкг/л", [z("..10")])
lab("cadmium", "minerals", "Кадмий", "Cadmium", ["Cd"], "мкг/л", [z("..1.0")])
lab("arsenic", "minerals", "Мышьяк", "Arsenic", [], "мкг/л")

# ---------------------------------------------------------------- Газы крови и кислотно-щелочное состояние
lab("ph_blood", "gas", "pH крови", "Blood pH", ["pH", "pH артериальной крови", "pH венозной крови", "pH of blood"], "", [z("7.35..7.45", orange="7.25..7.55")])
lab("pco2", "gas", "pCO2", "pCO2", ["PCO2", "Парциальное давление CO2", "Парциальное давление углекислого газа"], "мм рт. ст.", [z("35..45")])
lab("po2", "gas", "pO2", "pO2", ["PO2", "Парциальное давление O2", "Парциальное давление кислорода"], "мм рт. ст.", [z("80..100", note="артериальная кровь")])
lab("so2", "gas", "Сатурация кислородом", "Oxygen saturation", ["sO2", "SO2", "SaO2", "Насыщение гемоглобина кислородом", "Oxygen saturation in blood"], "%", [z("95..100", note="артериальная кровь")])
lab("base_excess", "gas", "Избыток оснований", "Base excess", ["BE", "ABE", "SBE", "BE(B)", "BEecf", "BE(ecf)", "Дефицит оснований"], "ммоль/л", [z("-2..2", orange="-5..5")])
lab("cohb", "gas", "Карбоксигемоглобин", "Carboxyhemoglobin", ["COHb", "FCOHb", "HbCO"], "%", [z("..3", yellow="..10")])
lab("methb", "gas", "Метгемоглобин", "Methemoglobin", ["MetHb", "FMetHb"], "%", [z("..1.5")])
lab("o2hb", "gas", "Оксигемоглобин", "Oxyhemoglobin", ["O2Hb", "FO2Hb", "Fractional oxyhemoglobin"], "%", [z("94..98")])

# ---------------------------------------------------------------- Обмен железа: дополнительно
lab("epo", "iron", "Эритропоэтин", "Erythropoietin", ["EPO", "ЭПО"], "мЕд/мл", [z("4.3..29")])
lab("hepcidin", "iron", "Гепсидин", "Hepcidin", ["Гепсидин-25"], "нг/мл")

# ---------------------------------------------------------------- Щитовидная железа и гормоны: дополнительно
lab("rt3", "thyroid", "Т3 реверсивный", "Reverse T3", ["rT3", "Реверсивный Т3", "Triiodothyronine reverse"], "нг/дл")
lab("tbg", "thyroid", "Тироксинсвязывающий глобулин", "Thyroxine-binding globulin", ["TBG", "ТСГ"], "мг/л")
lab("androstenedione", "hormones", "Андростендион", "Androstenedione", ["A4", "Андростендион (A4)"], "нг/мл", [f("0.3..3.3"), m("0.6..3.1")])
lab("dhea", "hormones", "ДГЭА", "DHEA", ["DHEA", "Дегидроэпиандростерон"], "нг/мл")
lab("dht", "hormones", "Дигидротестостерон", "Dihydrotestosterone", ["DHT", "ДГТ", "5-альфа-дигидротестостерон"], "пг/мл", [f("24..368"), m("250..990")])
lab("fai", "hormones", "Индекс свободных андрогенов", "Free androgen index", ["FAI", "ИСА"], "%")
lab("testosterone_bio", "hormones", "Тестостерон биодоступный", "Bioavailable testosterone", ["Bioavailable testosterone"], "нмоль/л")
lab("estrone", "hormones", "Эстрон", "Estrone", ["E1"], "пг/мл")
lab("pregnenolone", "hormones", "Прегненолон", "Pregnenolone", [], "нг/мл")
lab("deoxycortisol", "hormones", "11-дезоксикортизол", "11-Deoxycortisol", ["Кортексолон", "Соединение S"], "нг/мл")
lab("inhibin_b", "hormones", "Ингибин B", "Inhibin B", ["Ингибин В"], "пг/мл")
lab("macroprolactin", "hormones", "Макропролактин", "Macroprolactin", ["Пролактин мономерный", "Monomeric prolactin"], "мЕд/л")
lab("cortisol_saliva", "hormones", "Кортизол в слюне", "Salivary cortisol", ["Кортизол (слюна)", "Кортизол слюны"], "нмоль/л", specimen="saliva")
lab("cortisol_urine", "hormones", "Кортизол свободный в суточной моче", "Free cortisol, 24 h urine", ["Кортизол свободный (моча)", "Кортизол в моче", "Cortisol free (urine)"], "нмоль/сут", specimen="urine")
lab("renin_activity", "hormones", "Активность ренина плазмы", "Plasma renin activity", ["АРП", "PRA", "Ренин (активность)"], "нг/мл/ч")
lab("arr", "hormones", "Альдостерон-рениновое соотношение", "Aldosterone/renin ratio", ["АРС", "ARR", "Альдостерон/ренин"])
lab("metanephrine", "hormones", "Метанефрин свободный", "Free metanephrine", ["Метанефрин", "Metanephrine"], "пг/мл", [z("..90")])
lab("normetanephrine", "hormones", "Норметанефрин свободный", "Free normetanephrine", ["Норметанефрин", "Normetanephrine"], "пг/мл", [z("..180")])
lab("serotonin", "hormones", "Серотонин", "Serotonin", ["5-HT", "5-гидрокситриптамин"], "нг/мл")
lab("gastrin", "hormones", "Гастрин", "Gastrin", ["Гастрин-17"], "пг/мл")
lab("leptin", "hormones", "Лептин", "Leptin", [], "нг/мл")
lab("calcitriol", "vitamins", "1,25-дигидроксивитамин D", "1,25-dihydroxyvitamin D", ["Кальцитриол", "1,25(OH)2D", "1,25-OH витамин D", "Calcitriol"], "пг/мл", [z("19.9..79.3")])

# ---------------------------------------------------------------- Пренатальный скрининг
lab("papp_a", "prenatal", "PAPP-A", "PAPP-A", ["Протеин A, связанный с беременностью", "Pregnancy associated plasma protein A", "РАРР-А"], "мЕд/мл")
lab("free_bhcg", "prenatal", "Свободная бета-субъединица ХГЧ", "Free beta-hCG", ["Свободный b-ХГЧ", "Free b-hCG", "Свободная β-субъединица ХГЧ", "св. β-ХГЧ"], "нг/мл")
lab("estriol_free", "prenatal", "Эстриол свободный", "Unconjugated estriol", ["uE3", "Estriol unconjugated", "Свободный эстриол"], "нмоль/л")
lab("inhibin_a", "prenatal", "Ингибин A", "Inhibin A", ["Ингибин А"], "пг/мл")
lab("plgf", "prenatal", "Плацентарный фактор роста", "Placental growth factor", ["PlGF", "ПФР"], "пг/мл")
lab("sflt1", "prenatal", "sFlt-1", "sFlt-1", ["Растворимая fms-подобная тирозинкиназа-1"], "пг/мл")
lab("sflt1_plgf", "prenatal", "Соотношение sFlt-1/PlGF", "sFlt-1/PlGF ratio", ["sFlt-1/PlGF"], "", [z("..38", note="выше 38 — риск преэклампсии")])

# ---------------------------------------------------------------- Витамины: дополнительно
lab("vitamin_b2", "vitamins", "Витамин B2", "Vitamin B2", ["Рибофлавин", "Витамин В2", "Riboflavin"], "мкг/л")
lab("vitamin_b3", "vitamins", "Витамин B3", "Vitamin B3", ["Ниацин", "Никотиновая кислота", "Витамин В3", "Витамин PP"], "мкг/мл")
lab("vitamin_b5", "vitamins", "Витамин B5", "Vitamin B5", ["Пантотеновая кислота", "Витамин В5"], "мкг/л")
lab("vitamin_k", "vitamins", "Витамин K", "Vitamin K", ["Филлохинон", "Витамин К", "Vitamin K1"], "нг/мл")
lab("folate_rbc", "vitamins", "Фолиевая кислота в эритроцитах", "RBC folate", ["Фолаты в эритроцитах", "Folate RBC", "Folate (red blood cells)"], "нг/мл")
lab("mma", "vitamins", "Метилмалоновая кислота", "Methylmalonic acid", ["MMA", "Methylmalonate"], "нмоль/л")
lab("coq10", "vitamins", "Коэнзим Q10", "Coenzyme Q10", ["CoQ10", "Убихинон"], "мкг/мл")
lab("omega3_index", "vitamins", "Омега-3 индекс", "Omega-3 index", ["Omega-3 Index"], "%", [z("8..", yellow="4..")])

# ---------------------------------------------------------------- Свёртываемость: дополнительно
lab("pti", "coag", "Протромбиновый индекс", "Prothrombin index", ["ПТИ", "PTI"], "%")
lab("rfmk", "coag", "РФМК", "Soluble fibrin monomer complexes", ["Растворимые фибрин-мономерные комплексы", "SFMC"], "мг/100мл", [z("..4.0")])
lab("protein_c", "coag", "Протеин C", "Protein C", ["Протеин С", "Protein C activity"], "%", [z("70..140")])
lab("protein_s", "coag", "Протеин S", "Protein S", ["Protein S free", "Протеин S свободный"], "%", [f("55..125"), m("75..135")])
lab("lupus_anticoagulant", "coag", "Волчаночный антикоагулянт", "Lupus anticoagulant", ["ВА", "LA", "Lupus anticoagulant (dRVVT)", "dRVVT"], "", [z("..1.2", note="нормализованное отношение")])
lab("factor_viii", "coag", "Фактор VIII", "Factor VIII", ["FVIII", "Фактор VIII свёртывания", "Coagulation factor VIII activity"], "%", [z("50..150")])
lab("factor_ix", "coag", "Фактор IX", "Factor IX", ["FIX", "Фактор IX свёртывания"], "%", [z("50..150")])
lab("vwf", "coag", "Фактор Виллебранда", "von Willebrand factor", ["vWF", "VWF:Ag", "Фактор фон Виллебранда"], "%", [z("50..160")])
lab("anti_xa", "coag", "Анти-Xa активность", "Anti-Xa activity", ["Anti-Xa", "Анти-Ха активность", "Гепарин (анти-Xa)"], "Ед/мл")
lab("bleeding_time", "coag", "Время кровотечения", "Bleeding time", ["Время кровотечения по Дюке"], "мин")
lab("clotting_time", "coag", "Время свёртывания крови", "Clotting time", ["Время свёртывания по Ли-Уайту", "Время свертывания"], "мин")
lab("f5_leiden", "coag", "Мутация фактора V (Лейден)", "Factor V Leiden", ["F5 Leiden", "F5 G1691A", "FV Leiden", "Лейденская мутация"], words=["норма (G/G)"])
lab("f2_mutation", "coag", "Мутация протромбина G20210A", "Prothrombin G20210A", ["F2 G20210A", "F2 gene G20210A", "Протромбин G20210A"], words=["норма (G/G)"])
lab("mthfr_c677t", "coag", "MTHFR C677T", "MTHFR C677T", ["Метилентетрагидрофолатредуктаза C677T", "MTHFR 677"], words=["норма (C/C)"])

# ---------------------------------------------------------------- Онкомаркеры: дополнительно
lab("ca242", "markers", "CA 242", "CA 242", ["CA-242", "СА 242"], "Ед/мл", [z("..20")])
lab("progrp", "markers", "ProGRP", "ProGRP", ["Pro-GRP", "Предшественник гастрин-рилизинг пептида"], "пг/мл")
lab("chromogranin_a", "markers", "Хромогранин A", "Chromogranin A", ["CgA", "Хромогранин А"], "нг/мл")
lab("roma", "markers", "Индекс ROMA", "ROMA index", ["ROMA"], "%")
lab("ca2729", "markers", "CA 27-29", "CA 27-29", ["CA27-29", "Cancer antigen 27-29"], "Ед/мл", [f("..38")])
lab("s100", "markers", "Белок S100", "S100 protein", ["S-100", "S100B"], "мкг/л")
lab("psa_phi", "markers", "Индекс здоровья простаты (phi)", "Prostate health index", ["phi", "PHI", "p2PSA"], "")
lab("kappa_free", "markers", "Свободные лёгкие цепи каппа", "Free kappa light chains", ["Kappa free", "Каппа свободные", "FLC kappa", "Лёгкие цепи каппа свободные"], "мг/л", [z("3.3..19.4")])
lab("lambda_free", "markers", "Свободные лёгкие цепи лямбда", "Free lambda light chains", ["Lambda free", "Лямбда свободные", "FLC lambda", "Лёгкие цепи лямбда свободные"], "мг/л", [z("5.7..26.3")])
lab("kappa_lambda", "markers", "Каппа/лямбда", "Kappa/lambda ratio", ["Kappa/Lambda", "Соотношение каппа/лямбда", "FLC ratio"], "", [z("0.26..1.65")])
lab("bence_jones", "markers", "Белок Бенс-Джонса", "Bence Jones protein", ["Белок Бенс-Джонса в моче"], specimen="urine", words=["не обнаружено"])

# ---------------------------------------------------------------- Костный обмен
lab("osteocalcin", "bone", "Остеокальцин", "Osteocalcin", ["N-MID остеокальцин", "N-MID Osteocalcin"], "нг/мл")
lab("ctx", "bone", "Бета-CrossLaps", "Beta-CrossLaps (CTX)", ["CTX", "β-CrossLaps", "C-концевой телопептид коллагена I типа", "CTx"], "нг/мл")
lab("p1np", "bone", "P1NP", "P1NP", ["PINP", "Проколлаген I типа N-концевой пропептид", "Total P1NP"], "нг/мл")
lab("dpd", "bone", "Дезоксипиридинолин", "Deoxypyridinoline", ["DPD", "ДПИД"], specimen="urine")
lab("alp_bone", "bone", "Костная щелочная фосфатаза", "Bone alkaline phosphatase", ["BAP", "Щелочная фосфатаза костная", "Bone ALP"], "мкг/л")

# ---------------------------------------------------------------- Иммунограмма (субпопуляции лимфоцитов)
lab("cd3_pct", "immunogram", "Т-лимфоциты (CD3+)", "T cells (CD3+), %", ["CD3+", "CD3", "Т-лимфоциты", "CD3 cells"], "%")
lab("cd4_pct", "immunogram", "Т-хелперы (CD3+CD4+)", "T helper cells (CD4+), %", ["CD4+", "CD3+CD4+", "Т-хелперы", "CD4"], "%")
lab("cd4_abs", "immunogram", "Т-хелперы (CD3+CD4+), абс.", "CD4+ cells, absolute", ["CD4+ абс.", "CD4 абс.", "CD4 count", "CD4+ T cells absolute"], "/мкл", [z("500..1600")])
lab("cd8_pct", "immunogram", "Т-цитотоксические (CD3+CD8+)", "Cytotoxic T cells (CD8+), %", ["CD8+", "CD3+CD8+", "Т-цитотоксические лимфоциты", "CD8"], "%")
lab("cd4_cd8", "immunogram", "Иммунорегуляторный индекс (CD4/CD8)", "CD4/CD8 ratio", ["CD4/CD8", "ИРИ", "Иммунорегуляторный индекс"], "")
lab("cd19_pct", "immunogram", "В-лимфоциты (CD19+)", "B cells (CD19+), %", ["CD19+", "CD19", "B-лимфоциты", "В-лимфоциты"], "%")
lab("nk_pct", "immunogram", "NK-клетки (CD3-CD16+CD56+)", "NK cells, %", ["NK-клетки", "CD16+CD56+", "CD3-CD16+CD56+", "Натуральные киллеры"], "%")

# ---------------------------------------------------------------- Аутоантитела
A = "autoimmune"
lab("anti_dsdna", A, "Антитела к двуспиральной ДНК", "Anti-dsDNA antibodies", ["Anti-dsDNA", "Ат к дсДНК", "Антитела к dsDNA", "Антитела к нативной ДНК", "DNA double strand Ab"], "МЕ/мл")
lab("ena_screen", A, "Антитела к экстрагируемым ядерным антигенам (скрининг)", "ENA screen", ["ENA", "ENA-скрин", "ENA screen"])
lab("anti_sm", A, "Антитела к Sm-антигену", "Anti-Sm antibodies", ["Anti-Sm", "Sm"])
lab("anti_rnp", A, "Антитела к RNP", "Anti-RNP antibodies", ["Anti-RNP", "U1-RNP", "nRNP/Sm"])
lab("anti_ssa", A, "Антитела к SS-A (Ro)", "Anti-SS-A (Ro) antibodies", ["Anti-SSA", "SS-A/Ro", "Anti-Ro", "SS-A"])
lab("anti_ssb", A, "Антитела к SS-B (La)", "Anti-SS-B (La) antibodies", ["Anti-SSB", "SS-B/La", "Anti-La", "SS-B"])
lab("anti_scl70", A, "Антитела к Scl-70", "Anti-Scl-70 antibodies", ["Anti-Scl-70", "Scl-70", "Топоизомераза I"])
lab("anti_jo1", A, "Антитела к Jo-1", "Anti-Jo-1 antibodies", ["Anti-Jo-1", "Jo-1"])
lab("anti_centromere", A, "Антитела к центромерам (CENP-B)", "Anti-centromere antibodies", ["Anti-CENP-B", "CENP-B", "Антицентромерные антитела", "Centromere protein B Ab"])
lab("anca", A, "АНЦА (антинейтрофильные цитоплазматические антитела)", "ANCA", ["АНЦА", "ANCA", "Neutrophil cytoplasmic Ab"])
lab("anti_mpo", A, "Антитела к миелопероксидазе", "Anti-MPO antibodies", ["Anti-MPO", "MPO-ANCA", "pANCA (MPO)", "Myeloperoxidase Ab"], "Ед/мл")
lab("anti_pr3", A, "Антитела к протеиназе 3", "Anti-PR3 antibodies", ["Anti-PR3", "PR3-ANCA", "cANCA (PR3)", "Proteinase 3 Ab"], "Ед/мл")
lab("ama", A, "Антимитохондриальные антитела", "Antimitochondrial antibodies", ["АМА", "AMA", "AMA-M2", "Mitochondria Ab"])
lab("asma", A, "Антитела к гладкой мускулатуре", "Smooth muscle antibodies", ["ASMA", "SMA", "Smooth muscle Ab"])
lab("anti_lkm", A, "Антитела к микросомам печени и почек (LKM-1)", "Anti-LKM-1 antibodies", ["LKM-1", "Anti-LKM"])
lab("anti_cardiolipin_igg", A, "Антитела к кардиолипину IgG", "Anticardiolipin IgG", ["aCL IgG", "Cardiolipin IgG Ab", "Антитела к кардиолипину, IgG"], "Ед/мл")
lab("anti_cardiolipin_igm", A, "Антитела к кардиолипину IgM", "Anticardiolipin IgM", ["aCL IgM", "Cardiolipin IgM Ab", "Антитела к кардиолипину, IgM"], "Ед/мл")
lab("anti_b2gp1_igg", A, "Антитела к бета-2-гликопротеину I IgG", "Anti-beta2-glycoprotein I IgG", ["Anti-β2GPI IgG", "β2-гликопротеин IgG", "Anti-b2GP1 IgG"], "Ед/мл")
lab("anti_b2gp1_igm", A, "Антитела к бета-2-гликопротеину I IgM", "Anti-beta2-glycoprotein I IgM", ["Anti-β2GPI IgM", "β2-гликопротеин IgM", "Anti-b2GP1 IgM"], "Ед/мл")
lab("anti_phospholipid", A, "Антитела к фосфолипидам (суммарные)", "Antiphospholipid antibodies", ["Антифосфолипидные антитела", "APL"], "Ед/мл")
lab("ttg_iga", A, "Антитела к тканевой трансглутаминазе IgA", "Tissue transglutaminase IgA", ["Anti-tTG IgA", "tTG IgA", "Антитела к tTG IgA", "Тканевая трансглутаминаза IgA", "Tissue transglutaminase IgA Ab"], "Ед/мл")
lab("ttg_igg", A, "Антитела к тканевой трансглутаминазе IgG", "Tissue transglutaminase IgG", ["Anti-tTG IgG", "tTG IgG", "Антитела к tTG IgG", "Тканевая трансглутаминаза IgG"], "Ед/мл")
lab("dgp_igg", A, "Антитела к деамидированным пептидам глиадина IgG", "Deamidated gliadin peptide IgG", ["DGP IgG", "Anti-DGP IgG", "Антитела к ДПГ IgG"], "Ед/мл")
lab("dgp_iga", A, "Антитела к деамидированным пептидам глиадина IgA", "Deamidated gliadin peptide IgA", ["DGP IgA", "Anti-DGP IgA", "Антитела к ДПГ IgA"], "Ед/мл")
lab("gliadin_iga", A, "Антитела к глиадину IgA", "Gliadin IgA", ["Gliadin IgA Ab", "Антиглиадиновые антитела IgA"], "Ед/мл")
lab("gliadin_igg", A, "Антитела к глиадину IgG", "Gliadin IgG", ["Gliadin IgG Ab", "Антиглиадиновые антитела IgG"], "Ед/мл")
lab("ema_iga", A, "Антитела к эндомизию IgA", "Endomysial IgA", ["EMA IgA", "Endomysium IgA Ab", "Антиэндомизиальные антитела"])
lab("anti_parietal", A, "Антитела к париетальным клеткам желудка", "Parietal cell antibodies", ["APCA", "Антитела к обкладочным клеткам"], "Ед/мл")
lab("anti_if", A, "Антитела к внутреннему фактору Кастла", "Intrinsic factor antibodies", ["Anti-IF", "Антитела к внутреннему фактору"], "Ед/мл")
lab("anti_sperm", A, "Антиспермальные антитела", "Antisperm antibodies", ["Антитела к сперматозоидам", "ASA"])

# ---------------------------------------------------------------- Инфекции (качественные; в бланке часто «коэффициент позитивности»)
I = "infections"
NEG = ["отрицательно", "не обнаружено"]
lab("anti_hbs", I, "Антитела к HBsAg", "Anti-HBs", ["Anti-HBs", "Анти-HBs", "HBsAb", "Антитела к HBs-антигену", "Anti-HBs (количественно)", "Hepatitis B virus surface Ab", "Антитела к поверхностному антигену гепатита B"], "мЕд/мл")
lab("anti_hbc", I, "Антитела к HBcAg суммарные", "Anti-HBc total", ["Anti-HBc", "Анти-HBc", "Anti-HBc total", "Hepatitis B virus core Ab", "HBcAb"])
lab("anti_hbc_igm", I, "Антитела к HBcAg IgM", "Anti-HBc IgM", ["Anti-HBc IgM", "Анти-HBc IgM", "Hepatitis B virus core IgM Ab"])
lab("hbeag", I, "HBeAg", "HBeAg", ["Hepatitis B virus e Ag", "HBe-антиген"], words=NEG)
lab("anti_hbe", I, "Антитела к HBeAg", "Anti-HBe", ["Anti-HBe", "Анти-HBe", "Hepatitis B virus e Ab"])
lab("hbv_dna", I, "ДНК вируса гепатита B", "HBV DNA", ["HBV DNA", "ДНК HBV", "Hepatitis B virus DNA", "ДНК ВГВ"], "МЕ/мл", words=NEG)
lab("hcv_rna", I, "РНК вируса гепатита C", "HCV RNA", ["HCV RNA", "РНК HCV", "Hepatitis C virus RNA", "РНК ВГС"], "МЕ/мл", words=NEG)
lab("hcv_genotype", I, "Генотип вируса гепатита C", "HCV genotype", ["HCV genotype", "Генотип HCV"])
lab("anti_hav_igm", I, "Антитела к гепатиту A IgM", "Anti-HAV IgM", ["Anti-HAV IgM", "Hepatitis A virus IgM Ab", "Анти-HAV IgM"])
lab("anti_hav_igg", I, "Антитела к гепатиту A IgG", "Anti-HAV IgG", ["Anti-HAV IgG", "Hepatitis A virus Ab", "Анти-HAV IgG"])
lab("anti_hdv", I, "Антитела к гепатиту D", "Anti-HDV", ["Anti-HDV", "Hepatitis D virus Ab", "Анти-HDV"])
lab("anti_hev_igg", I, "Антитела к гепатиту E IgG", "Anti-HEV IgG", ["Anti-HEV IgG", "Анти-HEV IgG"])
lab("anti_hev_igm", I, "Антитела к гепатиту E IgM", "Anti-HEV IgM", ["Anti-HEV IgM", "Анти-HEV IgM"])
lab("hiv_rna", I, "РНК ВИЧ", "HIV RNA", ["HIV-1 RNA", "РНК HIV", "Вирусная нагрузка ВИЧ", "HIV 1 RNA"], "копий/мл", words=NEG)
lab("treponema_igg", I, "Антитела к Treponema pallidum IgG", "Treponema pallidum IgG", ["Treponema pallidum IgG", "Сифилис IgG"])
lab("treponema_igm", I, "Антитела к Treponema pallidum IgM", "Treponema pallidum IgM", ["Treponema pallidum IgM", "Сифилис IgM"])
lab("rpr", I, "RPR (реагиновые антитела)", "RPR", ["RPR", "РМП", "Микрореакция преципитации", "Reagin Ab", "VDRL"])
lab("tpha", I, "РПГА к Treponema pallidum", "TPHA", ["TPHA", "РПГА", "TPPA"])
lab("ebv_vca_igm", I, "Антитела к капсидному антигену ВЭБ IgM", "EBV VCA IgM", ["EBV VCA IgM", "ВЭБ VCA IgM", "Epstein Barr virus capsid IgM Ab", "Эпштейна-Барр VCA IgM"])
lab("ebv_vca_igg", I, "Антитела к капсидному антигену ВЭБ IgG", "EBV VCA IgG", ["EBV VCA IgG", "ВЭБ VCA IgG", "Epstein Barr virus capsid IgG Ab", "Эпштейна-Барр VCA IgG"])
lab("ebv_ebna_igg", I, "Антитела к ядерному антигену ВЭБ IgG", "EBV EBNA IgG", ["EBV EBNA IgG", "ВЭБ EBNA IgG", "EBNA-1 IgG", "Epstein Barr virus nuclear IgG Ab"])
lab("ebv_ea_igg", I, "Антитела к раннему антигену ВЭБ IgG", "EBV EA IgG", ["EBV EA IgG", "ВЭБ EA IgG", "Epstein Barr virus early IgG Ab"])
lab("ebv_dna", I, "ДНК вируса Эпштейна-Барр", "EBV DNA", ["EBV DNA", "ДНК ВЭБ", "ДНК EBV"], words=NEG)
lab("cmv_igm", I, "Цитомегаловирус IgM", "CMV IgM", ["CMV IgM", "ЦМВ IgM", "Cytomegalovirus IgM Ab"])
lab("cmv_avidity", I, "Авидность IgG к цитомегаловирусу", "CMV IgG avidity", ["Авидность CMV IgG", "Индекс авидности ЦМВ"], "%")
lab("cmv_dna", I, "ДНК цитомегаловируса", "CMV DNA", ["CMV DNA", "ДНК ЦМВ", "ДНК CMV", "Cytomegalovirus DNA"], words=NEG)
lab("toxo_igm", I, "Токсоплазма IgM", "Toxoplasma IgM", ["Toxoplasma gondii IgM", "Токсоплазма гондии IgM"])
lab("toxo_avidity", I, "Авидность IgG к токсоплазме", "Toxoplasma IgG avidity", ["Авидность Toxoplasma IgG"], "%")
lab("rubella_igm", I, "Краснуха IgM", "Rubella IgM", ["Rubella IgM", "Rubella virus IgM Ab"])
lab("hsv_igg", I, "Вирус простого герпеса 1/2 IgG", "HSV 1/2 IgG", ["HSV 1/2 IgG", "ВПГ 1/2 IgG", "Herpes simplex virus 1+2 IgG Ab"])
lab("hsv_igm", I, "Вирус простого герпеса 1/2 IgM", "HSV 1/2 IgM", ["HSV 1/2 IgM", "ВПГ 1/2 IgM", "Herpes simplex virus 1+2 IgM Ab"])
lab("hsv2_igg", I, "Вирус простого герпеса 2 IgG", "HSV-2 IgG", ["HSV-2 IgG", "ВПГ-2 IgG", "Herpes simplex virus 2 IgG Ab"])
lab("vzv_igg", I, "Ветряная оспа (VZV) IgG", "Varicella zoster IgG", ["VZV IgG", "Varicella zoster virus IgG Ab", "Варицелла IgG"])
lab("vzv_igm", I, "Ветряная оспа (VZV) IgM", "Varicella zoster IgM", ["VZV IgM", "Varicella zoster virus IgM Ab", "Варицелла IgM"])
lab("measles_igg", I, "Корь IgG", "Measles IgG", ["Measles IgG", "Measles virus IgG Ab", "Антитела к вирусу кори IgG"])
lab("mumps_igg", I, "Эпидемический паротит IgG", "Mumps IgG", ["Mumps IgG", "Mumps virus IgG Ab", "Паротит IgG"])
lab("parvo_igg", I, "Парвовирус B19 IgG", "Parvovirus B19 IgG", ["Parvovirus B19 IgG", "Parvovirus B19 IgG Ab"])
lab("parvo_igm", I, "Парвовирус B19 IgM", "Parvovirus B19 IgM", ["Parvovirus B19 IgM", "Parvovirus B19 IgM Ab"])
lab("h_pylori_iga", I, "Антитела к Helicobacter pylori IgA", "H. pylori IgA", ["H. pylori IgA", "Хеликобактер IgA", "Helicobacter pylori IgA Ab"])
lab("h_pylori_ag", "stool", "Антиген Helicobacter pylori в кале", "H. pylori stool antigen", ["H. pylori Ag (кал)", "Helicobacter pylori Ag", "Антиген хеликобактера в кале"], specimen="stool", words=NEG)
lab("h_pylori_breath", I, "Дыхательный тест на Helicobacter pylori", "Urea breath test", ["Уреазный дыхательный тест", "13С-уреазный дыхательный тест", "Urea breath test"], words=NEG)
lab("borrelia_igg", I, "Боррелии IgG", "Borrelia IgG", ["Borrelia burgdorferi IgG", "Клещевой боррелиоз IgG", "Lyme IgG"])
lab("borrelia_igm", I, "Боррелии IgM", "Borrelia IgM", ["Borrelia burgdorferi IgM", "Клещевой боррелиоз IgM", "Lyme IgM"])
lab("tbe_igg", I, "Клещевой энцефалит IgG", "Tick-borne encephalitis IgG", ["TBE IgG", "Антитела к вирусу клещевого энцефалита IgG"])
lab("tbe_igm", I, "Клещевой энцефалит IgM", "Tick-borne encephalitis IgM", ["TBE IgM", "Антитела к вирусу клещевого энцефалита IgM"])
lab("chlamydia_igg", I, "Chlamydia trachomatis IgG", "Chlamydia trachomatis IgG", ["Хламидии IgG", "C. trachomatis IgG"])
lab("mycoplasma_pn_igm", I, "Mycoplasma pneumoniae IgM", "Mycoplasma pneumoniae IgM", ["M. pneumoniae IgM", "Микоплазма пневмонии IgM"])
lab("sars_cov2_igg", I, "Антитела к SARS-CoV-2 IgG", "SARS-CoV-2 IgG", ["SARS-CoV-2 IgG", "COVID-19 IgG", "Коронавирус IgG"])
lab("sars_cov2_rna", I, "РНК SARS-CoV-2", "SARS-CoV-2 RNA", ["SARS-CoV-2 RNA", "COVID-19 ПЦР", "РНК коронавируса SARS-CoV-2"], words=NEG)
lab("influenza_ag", I, "Антиген вируса гриппа A/B", "Influenza A/B antigen", ["Influenza A/B", "Грипп A/B"], words=NEG)
lab("strep_a_ag", I, "Антиген стрептококка группы A", "Strep A antigen", ["Strep A", "Streptococcus pyogenes Ag", "Стрептатест"], words=NEG)
lab("quantiferon", I, "QuantiFERON-TB", "QuantiFERON-TB", ["Квантиферон", "QuantiFERON", "IGRA", "T-SPOT.TB", "Т-СПОТ"], words=NEG)
lab("giardia_ab", I, "Антитела к лямблиям", "Giardia antibodies", ["Лямблии суммарные антитела", "Giardia lamblia Ab", "Антитела к Giardia lamblia"])
lab("toxocara_igg", I, "Антитела к токсокарам IgG", "Toxocara IgG", ["Toxocara canis IgG", "Токсокароз IgG"])
lab("opisthorchis_igg", I, "Антитела к описторхам IgG", "Opisthorchis IgG", ["Opisthorchis felineus IgG", "Описторхоз IgG"])
lab("ascaris_igg", I, "Антитела к аскаридам IgG", "Ascaris IgG", ["Ascaris lumbricoides IgG", "Аскаридоз IgG"])
lab("echinococcus_igg", I, "Антитела к эхинококку IgG", "Echinococcus IgG", ["Echinococcus granulosus IgG", "Эхинококкоз IgG"])
lab("trichinella_igg", I, "Антитела к трихинеллам IgG", "Trichinella IgG", ["Trichinella spiralis IgG", "Трихинеллёз IgG"])
lab("blood_group_antibodies", I, "Антиэритроцитарные антитела", "Red cell antibody screen", ["Антирезусные антитела", "Blood group antibody screen", "Антитела к антигенам эритроцитов"], words=["не обнаружено"])
lab("kell", I, "Антиген Kell", "Kell antigen", ["Kell", "Келл"])
lab("rh_phenotype", I, "Фенотип по антигенам системы Rh", "Rh phenotype", ["Фенотип Rh", "Антигены C, c, E, e"])

# ---------------------------------------------------------------- Анализ мочи: дополнительно
U = "urine"
lab("urine_casts_granular", U, "Зернистые цилиндры в моче", "Urine granular casts", ["Зернистые цилиндры (моча)", "Granular casts"], "/мкл", [z("..0")], specimen=U)
lab("urine_casts_waxy", U, "Восковидные цилиндры в моче", "Urine waxy casts", ["Восковидные цилиндры (моча)", "Waxy casts"], "/мкл", [z("..0")], specimen=U)
lab("urine_casts_rbc", U, "Эритроцитарные цилиндры в моче", "Urine RBC casts", ["Эритроцитарные цилиндры (моча)", "RBC casts"], "/мкл", [z("..0")], specimen=U)
lab("urine_urates", U, "Ураты в моче", "Urine urates", ["Ураты (моча)", "Аморфные ураты (моча)", "Urate crystals amorphous"], specimen=U, words=["не обнаружено"])
lab("urine_uric_crystals", U, "Кристаллы мочевой кислоты в моче", "Urine uric acid crystals", ["Мочевая кислота (кристаллы) (моча)", "Кристаллы мочевой кислоты (моча)"], specimen=U, words=["не обнаружено"])
lab("urine_triple_phosphate", U, "Трипельфосфаты в моче", "Urine triple phosphate crystals", ["Трипельфосфаты (моча)", "Трипельфосфаты", "Струвит (моча)"], specimen=U, words=["не обнаружено"])
lab("urine_amorph_phosphates", U, "Аморфные фосфаты в моче", "Urine amorphous phosphates", ["Аморфные фосфаты (моча)", "Фосфаты аморфные (моча)"], specimen=U, words=["не обнаружено"])
lab("urine_trichomonas", U, "Трихомонады в моче", "Urine Trichomonas", ["Трихомонады (моча)", "Trichomonas vaginalis (моча)"], specimen=U, words=["не обнаружено"])
lab("nech_wbc", U, "Лейкоциты по Нечипоренко", "Leukocytes (Nechiporenko)", ["Лейкоциты (по Нечипоренко)", "Лейкоциты в 1 мл мочи", "Анализ мочи по Нечипоренко: лейкоциты"], "/мл", [z("..2000")], specimen=U)
lab("nech_rbc", U, "Эритроциты по Нечипоренко", "Erythrocytes (Nechiporenko)", ["Эритроциты (по Нечипоренко)", "Эритроциты в 1 мл мочи", "Анализ мочи по Нечипоренко: эритроциты"], "/мл", [z("..1000")], specimen=U)
lab("nech_casts", U, "Цилиндры по Нечипоренко", "Casts (Nechiporenko)", ["Цилиндры (по Нечипоренко)", "Цилиндры в 1 мл мочи", "Цилиндры гиалиновые по Нечипоренко"], "/мл", [z("..20")], specimen=U)
lab("urine_amylase", U, "Амилаза в моче", "Urine amylase", ["Диастаза", "Диастаза мочи", "Альфа-амилаза в моче", "Амилаза (моча)", "Amylase (urine)"], "Ед/л", [z("..460")], specimen=U)
lab("urine_pcr", U, "Белок/креатинин в моче", "Urine protein/creatinine ratio", ["Соотношение белок/креатинин", "UPCR", "Protein/Creatinine"], "мг/ммоль", [z("..15", yellow="..50")], specimen=U)
lab("urine_protein_24h", U, "Белок в суточной моче", "24 h urine protein", ["Суточная протеинурия", "Белок (суточная моча)", "Protein 24 hour urine"], "г/сут", [z("..0.15", yellow="..0.5")], specimen=U)
lab("urine_albumin_24h", U, "Альбумин в суточной моче", "24 h urine albumin", ["Микроальбумин в суточной моче", "Альбумин (суточная моча)"], "мг/сут", [z("..30", yellow="..300")], specimen=U)
lab("urine_volume_24h", U, "Суточный диурез", "24 h urine volume", ["Объём суточной мочи", "Диурез", "Volume of 24 hour urine"], "мл", specimen=U)
lab("urine_sodium", U, "Натрий в моче", "Urine sodium", ["Натрий (моча)", "Натрий в суточной моче", "Sodium (urine)"], "ммоль/сут", [z("40..220", note="суточная моча")], specimen=U)
lab("urine_potassium", U, "Калий в моче", "Urine potassium", ["Калий (моча)", "Калий в суточной моче", "Potassium (urine)"], "ммоль/сут", [z("25..125", note="суточная моча")], specimen=U)
lab("urine_chloride", U, "Хлор в моче", "Urine chloride", ["Хлор (моча)", "Хлориды в моче", "Chloride (urine)"], "ммоль/сут", [z("110..250", note="суточная моча")], specimen=U)
lab("urine_calcium", U, "Кальций в моче", "Urine calcium", ["Кальций (моча)", "Кальций в суточной моче", "Calcium (urine)"], "ммоль/сут", [z("2.5..7.5", note="суточная моча")], specimen=U)
lab("urine_phosphorus", U, "Фосфор в моче", "Urine phosphorus", ["Фосфор (моча)", "Фосфор в суточной моче", "Phosphate (urine)"], "ммоль/сут", [z("13..42", note="суточная моча")], specimen=U)
lab("urine_magnesium", U, "Магний в моче", "Urine magnesium", ["Магний (моча)", "Магний в суточной моче"], "ммоль/сут", [z("3..5", note="суточная моча")], specimen=U)
lab("urine_urea", U, "Мочевина в моче", "Urine urea", ["Мочевина (моча)", "Мочевина в суточной моче", "Urea (urine)"], "ммоль/сут", [z("250..570", note="суточная моча")], specimen=U)
lab("urine_uric_acid", U, "Мочевая кислота в моче", "Urine uric acid", ["Мочевая кислота (моча)", "Мочевая кислота в суточной моче", "Uric acid (urine)"], "ммоль/сут", [z("1.5..4.4", note="суточная моча")], specimen=U)
lab("urine_oxalate_24h", U, "Оксалаты в суточной моче", "24 h urine oxalate", ["Оксалаты в моче (суточная)", "Щавелевая кислота в моче"], "мг/сут", [z("..40")], specimen=U)
lab("urine_citrate", U, "Цитрат в моче", "Urine citrate", ["Цитраты в моче", "Лимонная кислота в моче"], "мг/сут", [z("320..")], specimen=U)
lab("urine_hcg", U, "ХГЧ в моче (тест на беременность)", "Urine hCG (pregnancy test)", ["ХГЧ (моча)", "Тест на беременность", "Choriogonadotropin (pregnancy test)"], specimen=U)
lab("urine_drugs", U, "Наркотические вещества в моче (скрининг)", "Urine drug screen", ["Наркотики в моче", "Drug screen urine", "Химико-токсикологическое исследование мочи"], specimen=U, words=["не обнаружено"])

# ---------------------------------------------------------------- Мазок: дополнительно
S = "swab"
lab("pcr_gardnerella", S, "ДНК Gardnerella vaginalis", "Gardnerella vaginalis DNA", ["Gardnerella vaginalis", "G. vaginalis", "Гарднерелла ПЦР"], specimen=S)
lab("pcr_candida", S, "ДНК Candida spp.", "Candida DNA", ["Candida spp.", "Candida albicans", "Кандида ПЦР"], specimen=S)
lab("pcr_atopobium", S, "ДНК Atopobium vaginae", "Atopobium vaginae DNA", ["Atopobium vaginae", "Fannyhessea vaginae"], specimen=S)
lab("pcr_lactobacillus", S, "ДНК Lactobacillus spp.", "Lactobacillus DNA", ["Lactobacillus spp.", "Лактобактерии ПЦР", "Лактобациллы"], specimen=S)
lab("pcr_gbs", S, "Стрептококк группы B (S. agalactiae)", "Group B Streptococcus", ["Streptococcus agalactiae", "GBS", "СГБ"], specimen=S, words=NO)
lab("pcr_hpv16", S, "ДНК ВПЧ 16", "HPV 16 DNA", ["ВПЧ 16", "HPV 16", "ВПЧ 16 тип"], specimen=S, words=NO)
lab("pcr_hpv18", S, "ДНК ВПЧ 18", "HPV 18 DNA", ["ВПЧ 18", "HPV 18", "ВПЧ 18 тип"], specimen=S, words=NO)
lab("pcr_hpv_lr", S, "ДНК ВПЧ низкого риска (6/11)", "Low-risk HPV DNA (6/11)", ["ВПЧ 6/11", "HPV 6/11", "ВПЧ низкого канцерогенного риска"], specimen=S, words=NO)
lab("cytology_pap", S, "Цитология мазка (Пап-тест)", "Pap smear cytology", ["Пап-тест", "PAP-тест", "Цитологическое исследование мазка", "Жидкостная цитология", "Pap smear"], specimen=S, words=["NILM"])
lab("swab_ph", S, "pH влагалищного отделяемого", "Vaginal pH", ["pH (мазок)", "pH отделяемого"], "", [z("3.8..4.5")], specimen=S)
lab("swab_enterobius", "stool", "Соскоб на энтеробиоз", "Enterobius (pinworm) test", ["Энтеробиоз", "Яйца остриц", "Enterobius vermicularis"], specimen="stool", words=NO)

# ---------------------------------------------------------------- Анализ кала (копрограмма и антигены)
K = "stool"
lab("stool_elastase", K, "Панкреатическая эластаза в кале", "Fecal pancreatic elastase", ["Эластаза-1", "Эластаза панкреатическая", "Elastase-1", "Pancreatic elastase", "Эластаза кала"], "мкг/г", [z("200..", yellow="100..")], specimen=K)
lab("stool_color", K, "Цвет кала", "Stool color", ["Цвет (кал)"], specimen=K, words=["коричневый"])
lab("stool_consistency", K, "Консистенция кала", "Stool consistency", ["Консистенция (кал)", "Консистенция"], specimen=K, words=["оформленный", "мягкий"])
lab("stool_ph", K, "pH кала", "Stool pH", ["Реакция кала", "pH (кал)", "Реакция (кал)"], "", [z("6.0..8.0")], specimen=K)
lab("stool_mucus", K, "Слизь в кале", "Stool mucus", ["Слизь (кал)"], specimen=K, words=["не обнаружено"])
lab("stool_blood", K, "Кровь в кале (видимая)", "Visible blood in stool", ["Кровь (кал)"], specimen=K, words=["не обнаружено"])
lab("stool_muscle", K, "Мышечные волокна в кале", "Stool muscle fibers", ["Мышечные волокна (кал)", "Мышечные волокна переваренные", "Мышечные волокна непереваренные"], specimen=K, words=["единичные", "не обнаружено"])
lab("stool_fat", K, "Нейтральный жир в кале", "Stool neutral fat", ["Нейтральный жир (кал)", "Жир нейтральный"], specimen=K, words=["не обнаружено"])
lab("stool_fatty_acids", K, "Жирные кислоты в кале", "Stool fatty acids", ["Жирные кислоты (кал)"], specimen=K, words=["не обнаружено"])
lab("stool_soaps", K, "Мыла в кале", "Stool soaps", ["Мыла (кал)", "Соли жирных кислот (кал)"], specimen=K, words=["незначительное количество"])
lab("stool_starch", K, "Крахмал в кале", "Stool starch", ["Крахмал (кал)", "Крахмал внутриклеточный", "Крахмал внеклеточный"], specimen=K, words=["не обнаружено"])
lab("stool_fiber", K, "Растительная клетчатка в кале", "Stool plant fiber", ["Растительная клетчатка (кал)", "Клетчатка переваримая", "Клетчатка непереваримая"], specimen=K)
lab("stool_iodophilic", K, "Йодофильная флора в кале", "Stool iodophilic flora", ["Йодофильная флора (кал)"], specimen=K, words=["не обнаружено"])
lab("stool_detritus", K, "Детрит в кале", "Stool detritus", ["Детрит (кал)"], specimen=K)
lab("stool_wbc", K, "Лейкоциты в кале", "Stool leukocytes", ["Лейкоциты (кал)", "Leukocytes (stool)"], specimen=K, words=["не обнаружено", "единичные"])
lab("stool_rbc", K, "Эритроциты в кале", "Stool erythrocytes", ["Эритроциты (кал)"], specimen=K, words=["не обнаружено"])
lab("stool_yeast", K, "Дрожжевые грибы в кале", "Stool yeast", ["Дрожжевые грибы (кал)", "Дрожжеподобные грибы (кал)"], specimen=K, words=["не обнаружено"])
lab("stool_helminths", K, "Яйца гельминтов в кале", "Stool helminth eggs", ["Яйца глистов", "Яйца гельминтов", "Яйца гельминтов (кал)", "Ova and parasites"], specimen=K, words=["не обнаружено"])
lab("stool_protozoa", K, "Простейшие в кале", "Stool protozoa", ["Цисты простейших", "Простейшие (кал)", "Цисты лямблий"], specimen=K, words=["не обнаружено"])
lab("stool_giardia_ag", K, "Антиген лямблий в кале", "Giardia antigen (stool)", ["Giardia lamblia Ag", "Антиген Giardia в кале"], specimen=K, words=NO)
lab("stool_cdiff", K, "Токсины A и B Clostridioides difficile", "C. difficile toxins A/B", ["C. difficile toxin A+B", "Токсины клостридий", "Clostridium difficile toxin"], specimen=K, words=NO)
lab("stool_rotavirus", K, "Антиген ротавируса в кале", "Rotavirus antigen", ["Ротавирус", "Rotavirus Ag"], specimen=K, words=NO)
lab("stool_norovirus", K, "Норовирус в кале", "Norovirus", ["Норовирус", "Norovirus RNA"], specimen=K, words=NO)
lab("stool_culture", K, "Посев кала на патогенную флору", "Stool culture", ["Посев кала", "Кишечная группа", "Stool culture (Salmonella/Shigella)"], specimen=K)

# ---------------------------------------------------------------- Спермограмма (ВОЗ, 6-е изд., 2021: нижние границы — 5-й перцентиль)
E = "semen"
lab("semen_volume", E, "Объём эякулята", "Semen volume", ["Объём (эякулят)", "Объем эякулята", "Volume of semen"], "мл", [z("1.4..")], specimen=E)
lab("semen_ph", E, "pH эякулята", "Semen pH", ["pH (эякулят)"], "", [z("7.2..")], specimen=E)
lab("semen_liquefaction", E, "Время разжижения эякулята", "Semen liquefaction time", ["Время разжижения", "Разжижение"], "мин", [z("..60")], specimen=E)
lab("sperm_concentration", E, "Концентрация сперматозоидов", "Sperm concentration", ["Концентрация сперматозоидов в 1 мл", "Количество сперматозоидов в 1 мл", "Sperm concentration"], "млн/мл", [z("16..")], specimen=E)
lab("sperm_total", E, "Общее количество сперматозоидов", "Total sperm count", ["Общее число сперматозоидов", "Сперматозоидов в эякуляте", "Total sperm number"], "млн", [z("39..")], specimen=E)
lab("sperm_motility_total", E, "Подвижные сперматозоиды (PR+NP)", "Total motility (PR+NP)", ["PR+NP", "Общая подвижность", "Подвижные сперматозоиды"], "%", [z("42..")], specimen=E)
lab("sperm_progressive", E, "Прогрессивно подвижные сперматозоиды (PR)", "Progressive motility (PR)", ["PR", "Прогрессивно подвижные", "Категория A+B", "a+b"], "%", [z("30..")], specimen=E)
lab("sperm_nonprogressive", E, "Непрогрессивно подвижные сперматозоиды (NP)", "Non-progressive motility (NP)", ["NP", "Непрогрессивно подвижные"], "%", specimen=E)
lab("sperm_immotile", E, "Неподвижные сперматозоиды (IM)", "Immotile sperm (IM)", ["IM", "Неподвижные"], "%", specimen=E)
lab("sperm_vitality", E, "Живые сперматозоиды", "Sperm vitality", ["Жизнеспособность сперматозоидов", "Vitality"], "%", [z("54..")], specimen=E)
lab("sperm_morphology", E, "Морфологически нормальные сперматозоиды", "Normal sperm morphology", ["Нормальные формы", "Морфология по Крюгеру", "Морфология (строгие критерии)", "Normal forms"], "%", [z("4..")], specimen=E)
lab("semen_wbc", E, "Лейкоциты в эякуляте", "Semen leukocytes", ["Лейкоциты (эякулят)", "Пероксидазо-положительные лейкоциты"], "млн/мл", [z("..1")], specimen=E)
lab("mar_igg", E, "MAR-тест IgG", "MAR test IgG", ["MAR IgG", "MAR-тест"], "%", [z("..50")], specimen=E)
lab("sperm_dfi", E, "Фрагментация ДНК сперматозоидов", "Sperm DNA fragmentation index", ["DFI", "Индекс фрагментации ДНК", "TUNEL"], "%", [z("..30")], specimen=E)

# ---------------------------------------------------------------- Аллергены (специфические IgE): самые частые панели
def allergen(code, ru, en, aliases):
    lab(code, "allergy", ru, en, aliases, "кЕд/л", [z("..0.35", yellow="..3.5", orange="..17.5", note="классы sIgE: 0 — ниже 0,35")])


allergen("ige_d1", "Клещ домашней пыли D. pteronyssinus, IgE", "House dust mite D. pteronyssinus IgE", ["Dermatophagoides pteronyssinus IgE", "d1 Dermatophagoides pteronyssinus", "European house dust mite IgE Ab"])
allergen("ige_d2", "Клещ домашней пыли D. farinae, IgE", "House dust mite D. farinae IgE", ["Dermatophagoides farinae IgE", "d2 Dermatophagoides farinae", "American house dust mite IgE Ab"])
allergen("ige_e1", "Кошка, эпителий, IgE", "Cat dander IgE", ["Эпителий кошки IgE", "e1 Кошка", "Cat dander IgE Ab"])
allergen("ige_e5", "Собака, эпителий, IgE", "Dog dander IgE", ["Эпителий собаки IgE", "e5 Собака", "Dog epithelium IgE Ab"])
allergen("ige_t3", "Берёза, пыльца, IgE", "Birch pollen IgE", ["Пыльца берёзы IgE", "t3 Берёза", "White Birch IgE Ab"])
allergen("ige_g6", "Тимофеевка, пыльца, IgE", "Timothy grass IgE", ["Пыльца тимофеевки IgE", "g6 Тимофеевка", "Timothy IgE Ab"])
allergen("ige_w6", "Полынь, пыльца, IgE", "Mugwort IgE", ["Пыльца полыни IgE", "w6 Полынь", "Mugwort IgE Ab"])
allergen("ige_w1", "Амброзия, пыльца, IgE", "Ragweed IgE", ["Пыльца амброзии IgE", "w1 Амброзия", "Common Ragweed IgE Ab"])
allergen("ige_m6", "Alternaria alternata, IgE", "Alternaria IgE", ["Плесень Alternaria IgE", "m6 Alternaria", "Alternaria alternata IgE Ab"])
allergen("ige_f1", "Яичный белок, IgE", "Egg white IgE", ["Белок яйца IgE", "f1 Яичный белок", "Egg white IgE Ab"])
allergen("ige_f2", "Молоко коровье, IgE", "Cow's milk IgE", ["Коровье молоко IgE", "f2 Молоко", "Cow milk IgE Ab"])
allergen("ige_f13", "Арахис, IgE", "Peanut IgE", ["f13 Арахис", "Peanut IgE Ab"])
allergen("ige_f4", "Пшеница, IgE", "Wheat IgE", ["Пшеничная мука IgE", "f4 Пшеница", "Wheat IgE Ab"])
allergen("ige_f14", "Соя, IgE", "Soybean IgE", ["f14 Соя", "Soybean IgE Ab"])
allergen("ige_f17", "Фундук, IgE", "Hazelnut IgE", ["Лесной орех IgE", "f17 Фундук", "Hazelnut IgE Ab"])
allergen("ige_f24", "Креветки, IgE", "Shrimp IgE", ["f24 Креветка", "Shrimp IgE Ab"])
allergen("ige_f3", "Треска, IgE", "Codfish IgE", ["f3 Треска", "Codfish IgE Ab"])
allergen("ige_i1", "Пчела, яд, IgE", "Honey bee venom IgE", ["Яд пчелы IgE", "i1 Пчела"])
allergen("ige_i3", "Оса, яд, IgE", "Wasp venom IgE", ["Яд осы IgE", "i3 Оса"])
allergen("ige_inhal_panel", "Смесь ингаляционных аллергенов (Phadiatop), IgE", "Phadiatop", ["Phadiatop", "Фадиатоп"])

# ---------------------------------------------------------------- Лекарства в крови (терапевтический диапазон)
D = "drugs"
lab("lithium", D, "Литий", "Lithium", ["Li", "Литий в сыворотке"], "ммоль/л", [z("0.6..1.2", orange="..1.5", note="терапевтический диапазон")])
lab("digoxin", D, "Дигоксин", "Digoxin", [], "нг/мл", [z("0.5..2.0", note="терапевтический диапазон")])
lab("valproate", D, "Вальпроевая кислота", "Valproic acid", ["Вальпроаты", "Valproate", "Депакин"], "мг/л", [z("50..100", note="терапевтический диапазон")])
lab("carbamazepine", D, "Карбамазепин", "Carbamazepine", [], "мг/л", [z("4..12", note="терапевтический диапазон")])
lab("phenytoin", D, "Фенитоин", "Phenytoin", [], "мг/л", [z("10..20", note="терапевтический диапазон")])
lab("phenobarbital", D, "Фенобарбитал", "Phenobarbital", [], "мг/л", [z("10..40", note="терапевтический диапазон")])
lab("lamotrigine", D, "Ламотриджин", "Lamotrigine", [], "мг/л")
lab("levetiracetam", D, "Леветирацетам", "Levetiracetam", [], "мг/л")
lab("tacrolimus", D, "Такролимус", "Tacrolimus", ["FK506"], "нг/мл")
lab("cyclosporine", D, "Циклоспорин", "Cyclosporine", ["Циклоспорин A", "Ciclosporin"], "нг/мл")
lab("sirolimus", D, "Сиролимус", "Sirolimus", [], "нг/мл")
lab("vancomycin", D, "Ванкомицин", "Vancomycin", [], "мг/л")
lab("gentamicin", D, "Гентамицин", "Gentamicin", [], "мг/л")
lab("theophylline", D, "Теофиллин", "Theophylline", [], "мг/л", [z("10..20", note="терапевтический диапазон")])
lab("methotrexate", D, "Метотрексат", "Methotrexate", [], "мкмоль/л")
lab("ethanol", D, "Этанол в крови", "Blood ethanol", ["Алкоголь в крови", "Ethanol", "Этанол"], "г/л", [z("..0.3")])
lab("acetaminophen", D, "Парацетамол", "Acetaminophen", ["Paracetamol", "Ацетаминофен"], "мг/л")
lab("salicylates", D, "Салицилаты", "Salicylates", [], "мг/л")


def build():
    measurements = json.load(open(os.path.join(os.path.dirname(__file__), "measurements.json"), encoding="utf-8"))
    return {
        "version": VERSION,
        "note": NOTE,
        "groups": {k: {"ru": v[0], "en": v[1]} for k, v in GROUPS.items()},
        "regions": {k: {"ru": v[0], "en": v[1]} for k, v in REGIONS.items()},
        "measurements": measurements,
        "labs": LABS,
    }


def check(data):
    """Коды и написания не повторяются, группы и регионы существуют, зоны читаются."""
    errors = []
    codes = set()
    terms = {}
    for item in data["labs"]:
        code = item["code"]
        if code in codes:
            errors.append(f"повтор кода {code}")
        codes.add(code)
        if item["group"] not in data["groups"]:
            errors.append(f"{code}: нет группы {item['group']}")
        for t in list(item["names"].values()) + item.get("aliases", []) + [code]:
            key = " ".join(t.strip().lower().replace("ё", "е").split())
            if key in terms and terms[key] != code:
                errors.append(f"написание «{t}» у {terms[key]} и {code}")
            terms[key] = code
        for n in item.get("norms", []):
            for r in n.get("regions", []):
                if r not in data["regions"]:
                    errors.append(f"{code}: нет региона {r}")
            for k in ("green", "yellow", "orange", "age"):
                if k in n:
                    parts = n[k].split("..")
                    if len(parts) != 2:
                        errors.append(f"{code}: {k} «{n[k]}»")
                        continue
                    lo, hi = (float(p) if p else None for p in parts)
                    if lo is not None and hi is not None and lo > hi:
                        errors.append(f"{code}: {k} «{n[k]}» — от больше до")
    return errors


if __name__ == "__main__":
    data = build()
    problems = check(data)
    if problems:
        print("\n".join(problems))
        sys.exit(1)
    if "--check" not in sys.argv:
        with open(OUT, "w", encoding="utf-8", newline="\n") as out:
            json.dump(data, out, ensure_ascii=False, indent="\t")
            out.write("\n")
    print(f"параметров: {len(data['labs'])}, с нормами: {sum(1 for l in data['labs'] if l.get('norms'))}, групп: {len(data['groups'])}")
