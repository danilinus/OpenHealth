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

VERSION = 5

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
    "other": ("Другое", "Other"),
}

REGIONS = {
    "cis": ("Россия и СНГ", "Russia and CIS"),
    "intl": ("Международные (США, Европа)", "International (US, Europe)"),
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
        item["description"] = {"ru": desc}
    if norms:
        item["norms"] = list(norms)
    if words:
        # Норма словами: допустимые результаты (цвет, прозрачность)
        item["normWords"] = {"ru": list(words)}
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
lab("urea", "kidney", "Мочевина", "Urea", ["UREA", "BUN", "Мочевина в крови"], "ммоль/л", [z("2.8..7.2", yellow="..8.3"), z("1.8..6.4", age="..14"), z("3.0..9.2", age="60..")], molar="60.06")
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
lab("urine_hemoglobin", "urine", "Гемоглобин в моче", "Urine hemoglobin", ["Гемоглобин (моча)", "Кровь в моче", "BLD"], specimen=U, words=["не обнаружено"])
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
lab("urine_creatinine", "urine", "Креатинин в моче", "Urine creatinine", ["Креатинин (моча)"], "ммоль/л", [f("2.5..20"), m("3.5..25")], specimen=U)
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
lab("calprotectin", "other", "Кальпротектин", "Calprotectin", ["Фекальный кальпротектин"], "мкг/г", [z("..50", yellow="..200")], specimen="stool")
lab("occult_blood", "other", "Скрытая кровь в кале", "Fecal occult blood", ["Кровь скрытая (кал)", "FOB", "Скрытая кровь"], specimen="stool")
lab("osmolality", "other", "Осмоляльность плазмы", "Plasma osmolality", ["Осмоляльность"], "мОсм/кг", [z("275..295")])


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
