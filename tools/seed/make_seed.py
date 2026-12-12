#!/usr/bin/env python3
"""Выдуманные тестовые данные для профиля «[test] Демо»: давление с пульсом, вес, два набора анализов с файлами.
Запуск: python tools/seed/make_seed.py <папка> — в папке появятся seed.json, blank-photo.png, test-report.pdf.
Загрузка в debug-сборку — docs/TESTING.md. Реальные данные сюда не добавлять."""
import json, random, datetime, sys, os, zlib, struct
out = os.path.join(sys.argv[1], "seed.json"); os.makedirs(sys.argv[1], exist_ok=True)
random.seed(7)
recs = []
end = datetime.date.today()  # последние 30 дней до сегодня
for d in range(30):
    day = end - datetime.timedelta(days=29 - d)
    for hh, base in ((8, 0), (21, 6)):
        if random.random() < 0.15: continue
        sys_ = 118 + base + random.randint(-6, 10) + (14 if d in (9, 10, 22) else 0)
        dia = 76 + base // 2 + random.randint(-4, 7) + (8 if d in (9, 10, 22) else 0)
        rec = {"systolic": str(sys_), "diastolic": str(dia)}
        if random.random() > 0.1: rec["pulse"] = str(64 + random.randint(-5, 18))
        recs.append({"type": "BLOOD_PRESSURE", "at": f"{day}T{hh:02d}:{random.randint(0,59):02d}", "values": rec})
    if d % 3 == 0:
        recs.append({"type": "WEIGHT", "at": f"{day}T07:30", "values": {"weight": f"{72 + random.uniform(-1,1):.1f}"}})
# простая картинка PNG (серый лист) и минимальный PDF без реальных данных
def png(path, w=600, h=800):
    raw = b''.join(b'\x00' + bytes([230, 230, 225] * w) for _ in range(h))
    def chunk(t, data): return struct.pack('>I', len(data)) + t + data + struct.pack('>I', zlib.crc32(t + data) & 0xffffffff)
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 2, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b''))
def pdf(path, text):
    content = f"BT /F1 18 Tf 60 760 Td ({text}) Tj ET".encode()
    objs = [b"<< /Type /Catalog /Pages 2 0 R >>", b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>",
            b"<< /Length %d >>\nstream\n" % len(content) + content + b"\nendstream", b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"]
    body = b"%PDF-1.4\n"; offs = []
    for i, o in enumerate(objs, 1):
        offs.append(len(body)); body += b"%d 0 obj\n" % i + o + b"\nendobj\n"
    x = len(body)
    body += b"xref\n0 %d\n0000000000 65535 f \n" % (len(objs) + 1) + b''.join(b"%010d 00000 n \n" % o for o in offs)
    body += b"trailer\n<< /Size %d /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n" % (len(objs) + 1, x)
    open(path, 'wb').write(body)
d = os.path.dirname(out)
png(os.path.join(d, 'blank-photo.png')); pdf(os.path.join(d, 'test-report.pdf'), 'TEST LAB REPORT - fictional data')
labs = [
  {"date": str(end - datetime.timedelta(days=7)), "name": "Общий анализ крови", "laboratory": "Тест-лаб", "note": "Выдуманный набор для проверки",
   "values": [{"name": "Гемоглобин", "value": "128", "unit": "г/л", "min": "130", "max": "160"},
              {"name": "Лейкоциты", "value": "6.1", "unit": "10^9/л", "min": "4", "max": "9"},
              {"name": "Тромбоциты", "value": "250", "unit": "10^9/л", "min": "150", "max": "400"},
              {"name": "СОЭ", "value": "18", "unit": "мм/ч", "min": "2", "max": "15"}],
   "files": ["blank-photo.png", "test-report.pdf"]},
  {"date": str(end - datetime.timedelta(days=21)), "name": "", "laboratory": "Тест-лаб",
   "values": [{"name": "Глюкоза", "value": "5.2", "unit": "ммоль/л", "min": "3.9", "max": "6.1"},
              {"name": "Холестерин общий", "value": "5.6", "unit": "ммоль/л", "max": "5.2"}]},
  # История с разными нормами (другая лаборатория) — для полосы нормы и подписей на графике
  {"date": str(end - datetime.timedelta(days=70)), "name": "Общий анализ крови", "laboratory": "Другая тест-лаб",
   "values": [{"name": "Гемоглобин", "value": "125", "unit": "г/л", "min": "120", "max": "150"},
              {"name": "Лейкоциты", "value": "8.6", "unit": "10^9/л", "min": "4", "max": "9"}]},
  {"date": str(end - datetime.timedelta(days=150)), "name": "Общий анализ крови", "laboratory": "Тест-лаб",
   "values": [{"name": "Гемоглобин", "value": "137", "unit": "г/л", "min": "130", "max": "160"},
              {"name": "Лейкоциты", "value": "5.0", "unit": "10^9/л", "min": "4", "max": "9"}]},
]
json.dump({"profile": "[test] Демо", "replace": True, "sex": "MALE", "records": recs, "labs": labs}, open(out, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print(len(recs), 'records')
