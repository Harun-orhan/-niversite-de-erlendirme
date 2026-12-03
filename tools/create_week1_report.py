from pathlib import Path

from PIL import Image, ImageEnhance, ImageOps
from docx import Document
from docx.enum.table import WD_CELL_VERTICAL_ALIGNMENT, WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor


ROOT = Path(r"D:\universite_degerlendirme\-niversite-de-erlendirme")
OUT = ROOT / "output" / "docx"
TMP = ROOT / "tmp" / "week1_report"
OUT.mkdir(parents=True, exist_ok=True)
TMP.mkdir(parents=True, exist_ok=True)
OUTPUT = OUT / "Harun_Orhan_Hafta1_Raporu.docx"

PAPER_PHOTO = Path(r"C:\Users\ASUS\Desktop\WhatsApp Unknown 2026-12-03 at 10.53.09\WhatsApp Image 2026-12-03 at 10.53.01.jpeg")
LOGIN_SCREEN = Path(r"C:\Users\ASUS\Downloads\WhatsApp Image 2026-12-02 at 20.26.45.jpeg")
DISCOVER_SCREEN = Path(r"C:\Users\ASUS\Downloads\WhatsApp Image 2026-12-02 at 20.26.46 (1).jpeg")

GREEN = "175B50"
LIGHT_GREEN = "E7F3F0"
PALE = "F4F8F7"
WHITE = "FFFFFF"


def shade(cell, fill):
    tc_pr = cell._tc.get_or_add_tcPr()
    shd = tc_pr.find(qn("w:shd"))
    if shd is None:
        shd = OxmlElement("w:shd")
        tc_pr.append(shd)
    shd.set(qn("w:fill"), fill)


def margins(cell, top=65, start=75, bottom=65, end=75):
    tc_pr = cell._tc.get_or_add_tcPr()
    tc_mar = tc_pr.first_child_found_in("w:tcMar")
    if tc_mar is None:
        tc_mar = OxmlElement("w:tcMar")
        tc_pr.append(tc_mar)
    for name, value in (("top", top), ("start", start), ("bottom", bottom), ("end", end)):
        node = tc_mar.find(qn(f"w:{name}"))
        if node is None:
            node = OxmlElement(f"w:{name}")
            tc_mar.append(node)
        node.set(qn("w:w"), str(value))
        node.set(qn("w:type"), "dxa")


def set_font(run, size=9, bold=False, color=None, italic=False):
    run.font.name = "Times New Roman"
    run.font.size = Pt(size)
    run.bold = bold
    run.italic = italic
    if color:
        run.font.color.rgb = RGBColor.from_string(color)


def format_table(table, header=True, font_size=8.4, widths=None):
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.style = "Table Grid"
    for r_idx, row in enumerate(table.rows):
        for c_idx, cell in enumerate(row.cells):
            margins(cell)
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.TOP
            if widths:
                cell.width = widths[c_idx]
            if header and r_idx == 0:
                shade(cell, GREEN)
            elif r_idx % 2 == 0:
                shade(cell, LIGHT_GREEN)
            for p in cell.paragraphs:
                p.paragraph_format.space_after = Pt(0)
                p.paragraph_format.line_spacing = 1.0
                for run in p.runs:
                    set_font(run, font_size, bold=(header and r_idx == 0), color=(WHITE if header and r_idx == 0 else None))


def add_heading(doc, text, size=11):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(4)
    p.paragraph_format.space_after = Pt(2)
    p.paragraph_format.keep_with_next = True
    set_font(p.add_run(text), size=size, bold=True, color=GREEN)
    return p


def add_caption(cell, text):
    p = cell.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(2)
    p.paragraph_format.space_after = Pt(0)
    set_font(p.add_run(text), size=7.3, italic=True)


def prepare_photo(source, target, max_side=1800):
    image = Image.open(source).convert("RGB")
    # El yazısı fotoğrafında masa/klasör kenarlarını azaltıp sayfayı öne çıkarır.
    if source == PAPER_PHOTO:
        w, h = image.size
        image = image.crop((int(w * 0.055), int(h * 0.055), int(w * 0.96), int(h * 0.91)))
        image = ImageOps.autocontrast(image, cutoff=1)
        image = ImageEnhance.Contrast(image).enhance(1.05)
    image.thumbnail((max_side, max_side))
    image.save(target, quality=92)


paper = TMP / "paper_design.jpg"
login = TMP / "login.jpg"
discover = TMP / "discover.jpg"
prepare_photo(PAPER_PHOTO, paper)
prepare_photo(LOGIN_SCREEN, login)
prepare_photo(DISCOVER_SCREEN, discover)

doc = Document()
sec = doc.sections[0]
sec.page_width = Cm(21.0)
sec.page_height = Cm(29.7)
sec.top_margin = Cm(1.15)
sec.bottom_margin = Cm(1.1)
sec.left_margin = Cm(1.25)
sec.right_margin = Cm(1.25)

normal = doc.styles["Normal"]
normal.font.name = "Times New Roman"
normal.font.size = Pt(9)
normal.paragraph_format.line_spacing = 1.0
normal.paragraph_format.space_after = Pt(2)

title = doc.add_paragraph()
title.alignment = WD_ALIGN_PARAGRAPH.CENTER
title.paragraph_format.space_after = Pt(2)
set_font(title.add_run("PUSULAKADEMİ - 1. HAFTA RAPORU"), size=16, bold=True, color=GREEN)

meta = doc.add_paragraph()
meta.alignment = WD_ALIGN_PARAGRAPH.CENTER
meta.paragraph_format.space_after = Pt(4)
set_font(meta.add_run("Öğrenci: Harun Orhan    Öğrenci No: __________    Tarih: 22 Kasım 2026"), size=8.5, bold=True)
meta.add_run("\n")
set_font(meta.add_run("Proje: Üniversite, ders ve öğretim elemanı değerlendirme uygulaması"), size=8.5)

add_heading(doc, "1. Problem, hedef kullanıcı ve çözüm")
summary = doc.add_table(rows=3, cols=2)
summary.cell(0, 0).text = "Problem"
summary.cell(0, 1).text = (
    "Üniversite öğrencileri zorunlu veya seçmeli dersleri seçerken dersi veren öğretim elemanı, "
    "dersin işlenişi ve içeriğin niteliği hakkında güvenilir bilgiye tek noktadan ulaşamamaktadır."
)
summary.cell(1, 0).text = "Hedef kullanıcı"
summary.cell(1, 1).text = (
    "Birincil kullanıcılar ders seçimi yapan üniversite öğrencileridir. İkincil kullanıcılar ise "
    "üniversite ve bölüm araştıran aday öğrencilerdir."
)
summary.cell(2, 0).text = "Çözüm"
summary.cell(2, 1).text = (
    "Resmî ders kataloglarını ve doğrulanmış öğrenci deneyimlerini birleştirerek üniversite, ders ve "
    "öğretim elemanlarının 1-5 arasında puanlanıp yorumlanabildiği bir mobil uygulama geliştirmek."
)
format_table(summary, header=False, font_size=8.4, widths=[Cm(3.0), Cm(15.0)])
for row in summary.rows:
    shade(row.cells[0], GREEN)
    for run in row.cells[0].paragraphs[0].runs:
        set_font(run, 8.4, bold=True, color=WHITE)

add_heading(doc, "2. AI'siz başlangıç tasarımı ve temel akış")
flow = doc.add_paragraph()
flow.alignment = WD_ALIGN_PARAGRAPH.CENTER
flow.paragraph_format.space_after = Pt(2)
set_font(flow.add_run("Giriş  →  Keşif ve Türkiye haritası  →  Üniversite / bölüm / sınıf seçimi"), size=8.6, bold=True, color=GREEN)

evidence = doc.add_table(rows=1, cols=3)
for cell in evidence.rows[0].cells:
    margins(cell, 30, 30, 30, 30)
    cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.TOP
evidence.cell(0, 0).paragraphs[0].alignment = WD_ALIGN_PARAGRAPH.CENTER
evidence.cell(0, 0).paragraphs[0].add_run().add_picture(str(paper), width=Cm(8.0))
add_caption(evidence.cell(0, 0), "Şekil 1. AI kullanılmadan hazırlanan problem, kullanıcı, çözüm ve üç ekran taslağı.")
evidence.cell(0, 1).paragraphs[0].alignment = WD_ALIGN_PARAGRAPH.CENTER
evidence.cell(0, 1).paragraphs[0].add_run().add_picture(str(login), width=Cm(4.0))
add_caption(evidence.cell(0, 1), "Şekil 2. Taslağın çalışan giriş ekranına dönüşümü.")
evidence.cell(0, 2).paragraphs[0].alignment = WD_ALIGN_PARAGRAPH.CENTER
evidence.cell(0, 2).paragraphs[0].add_run().add_picture(str(discover), width=Cm(4.0))
add_caption(evidence.cell(0, 2), "Şekil 3. Arama, harita ve keşif ekranının çalışan hâli.")

add_heading(doc, "3. Personalar ve AI varsayımlarının düzeltilmesi")
personas = doc.add_table(rows=1, cols=4)
for i, text in enumerate(("Persona", "Neden kullanır?", "AI'ın gerçek dışı varsayımı", "Benim düzeltmem")):
    personas.rows[0].cells[i].text = text
persona_rows = [
    ("Burak, 21\nBilgisayar Müh. 2. sınıf", "Ders seçerken işleniş tarzını ve sınav yoğunluğunu önceden görmek ister.", "Tüm akademik yorumları ve özgeçmişleri tek tek inceleyip analitik karşılaştırma yapar.", "Uzun araştırma yerine dersi daha önce alan öğrencilerin kısa yorumlarına ve puanlarına bakar."),
    ("Zeynep, 22\nTıp öğrencisi", "Yoğun programında ders ve öğretim elemanı hakkında hızlı bilgi edinmek ister.", "Bir öğretim elemanı için haftalarca istatistiksel veri inceler.", "Mobilde kısa sürede puanları ve öğrenci yorumlarını görmeyi tercih eder."),
    ("Emre, 20\nİşletme öğrencisi", "Bölümü dışındaki seçmeli dersleri hatalı seçim yapmadan karşılaştırmak ister.", "Farklı fakültelerin bütün ders izlencelerini tek tek okuyup karşılaştırır.", "Zaman kaybetmeden doğrulanmış deneyimlere ve 1-5 puanlara güvenir."),
]
for values in persona_rows:
    cells = personas.add_row().cells
    for i, value in enumerate(values):
        cells[i].text = value
format_table(personas, header=True, font_size=7.6, widths=[Cm(3.2), Cm(4.7), Cm(5.1), Cm(5.1)])

doc.add_page_break()

add_heading(doc, "4. Fikir üretimi ve yaptığım değişiklik")
intro = doc.add_paragraph()
intro.paragraph_format.space_after = Pt(2)
set_font(intro.add_run("AI ile 20 fikir üretildi; gerçek bir öğrenci problemini doğrudan çözdüğü için PusulAkademi fikri seçildi."), size=8.6)

ideas = doc.add_table(rows=1, cols=3)
for i, text in enumerate(("AI önerisi", "Benim değişikliğim", "Neden değiştirdim")):
    ideas.rows[0].cells[i].text = text
cells = ideas.add_row().cells
cells[0].text = "Öğrencilerin öğretim elemanlarını gerçek isimleriyle 1-5 arasında puanlaması ve yorum yazması."
cells[1].text = "Değerlendirmeyi kamuya anonim, sistem içinde doğrulanmış öğrenci hesabına bağlı hâle getirdim; ders ve üniversite değerlendirmesini de ekledim."
cells[2].text = "Tam anonimlik kötüye kullanımı artırabilir. Doğrulama, yalnızca gerçekten öğrenci olanların katkı vermesini ve gerektiğinde moderasyon yapılmasını sağlar."
format_table(ideas, header=True, font_size=8.1, widths=[Cm(5.7), Cm(6.5), Cm(6.5)])

add_heading(doc, "5. Kişisel teknik kısıtın durumu")
constraint = doc.add_table(rows=1, cols=1)
constraint.cell(0, 0).text = (
    "Kişisel teknik kısıt eğitmen tarafından henüz belirlenmemiştir. Kısıt bildirildiğinde uygulamadaki "
    "kullanım planı hazırlanacak ve en küçük çalışan prototipi üçüncü hafta raporunda kanıtlanacaktır."
)
shade(constraint.cell(0, 0), LIGHT_GREEN)
margins(constraint.cell(0, 0), 90, 100, 90, 100)
for run in constraint.cell(0, 0).paragraphs[0].runs:
    set_font(run, 8.5, bold=True, color=GREEN)

add_heading(doc, "6. Git deposu ve ilk commit")
git_table = doc.add_table(rows=2, cols=3)
git_table.rows[0].cells[0].text = "Depo"
git_table.rows[0].cells[1].text = "İlk commit"
git_table.rows[0].cells[2].text = "Tarih ve açıklama"
git_table.rows[1].cells[0].text = "github.com/Harun-orhan/-niversite-de-erlendirme"
git_table.rows[1].cells[1].text = "9a0c0ec"
git_table.rows[1].cells[2].text = "19.11.2026 - Initial commit"
format_table(git_table, header=True, font_size=8.2, widths=[Cm(10.0), Cm(3.0), Cm(5.7)])

add_heading(doc, "7. AI kullanım günlüğü")
ai = doc.add_table(rows=1, cols=4)
for i, text in enumerate(("AI'a verilen görev", "AI çıktısı", "Benim yaptığım", "Neden?")):
    ai.rows[0].cells[i].text = text
ai_rows = [
    ("Üç persona oluştur", "Üç öğrenci profili ve davranışları önerdi.", "Gerçek dışı uzun araştırma varsayımlarını kısa mobil kullanım davranışlarıyla değiştirdim.", "Personaları gerçek öğrenci alışkanlıklarına yaklaştırmak."),
    ("Üniversite öğrencileri için fikir üret", "Öğretim elemanı puanlama ve yorum sistemi önerdi.", "Doğrulanmış öğrenci, ders ve üniversite değerlendirmesi ile kamuya anonim gösterim ekledim.", "Sahte yorumları azaltmak ve kapsamı gerçek probleme göre genişletmek."),
    ("Seçilen fikrin risklerini değerlendir", "Tam anonim yorumlaşmayı önerdi.", "Kimliği sistem içinde UID ile ilişkilendirip yalnızca diğer kullanıcılara gizledim.", "Kötüye kullanım denetimi ile kullanıcı mahremiyetini birlikte korumak."),
]
for values in ai_rows:
    cells = ai.add_row().cells
    for i, value in enumerate(values):
        cells[i].text = value
format_table(ai, header=True, font_size=7.6, widths=[Cm(4.1), Cm(4.3), Cm(5.7), Cm(4.6)])

add_heading(doc, "8. Engel, çözüm ve gelecek hafta planı")
wrap = doc.add_table(rows=2, cols=2)
wrap.cell(0, 0).text = "Engel ve çözüm"
wrap.cell(0, 1).text = "Kişisel kısıt henüz atanmadığı için raporda durum açıkça belirtildi; kısıt uydurulmadı. Hedef kullanıcı tanımı, ders seçimi yapan öğrencileri merkeze alacak şekilde netleştirildi."
wrap.cell(1, 0).text = "Gelecek hafta"
wrap.cell(1, 1).text = "En az beş ekranlık wireframe ve geçişleri hazırlamak; Firebase, REST ve Room mimarilerini karşılaştırmak; açılış ekranını çalıştırıp hafta içinde en az üç commit atmak."
format_table(wrap, header=False, font_size=8.1, widths=[Cm(3.2), Cm(15.5)])
for row in wrap.rows:
    shade(row.cells[0], GREEN)
    for run in row.cells[0].paragraphs[0].runs:
        set_font(run, 8.1, bold=True, color=WHITE)

add_heading(doc, "9. Zorunlu kanıt kontrolü ve hocadan beklentim")
check = doc.add_table(rows=1, cols=3)
for i, text in enumerate(("Rapor 1 kanıtı", "Durum", "Rapordaki yeri")):
    check.rows[0].cells[i].text = text
for values in [
    ("AI'siz kâğıt tasarımı ve üç ekran", "Tamamlandı", "Şekil 1 ve temel akış"),
    ("Problem ve hedef kullanıcı", "Tamamlandı", "Bölüm 1"),
    ("Üç persona ve AI varsayımı düzeltmeleri", "Tamamlandı", "Bölüm 3"),
    ("AI önerisi / değişiklik / neden tablosu", "Tamamlandı", "Bölüm 4"),
    ("Kişisel teknik kısıt", "Eğitmen kararı bekleniyor", "Bölüm 5"),
    ("Git deposu ve ilk commit", "Tamamlandı", "Bölüm 6"),
    ("En az üç satırlık AI günlüğü", "Tamamlandı", "Bölüm 7"),
]:
    cells = check.add_row().cells
    for i, value in enumerate(values):
        cells[i].text = value
format_table(check, header=True, font_size=7.5, widths=[Cm(8.3), Cm(5.0), Cm(5.4)])

expectation = doc.add_paragraph()
expectation.paragraph_format.space_before = Pt(3)
expectation.paragraph_format.space_after = Pt(0)
set_font(expectation.add_run("Hocadan beklentim: "), size=8.3, bold=True, color=GREEN)
set_font(expectation.add_run("Kişisel teknik kısıtın bildirilmesi ve seçilen problem-kullanıcı eşleşmesinin onaylanması."), size=8.3)

footer = sec.footer.paragraphs[0]
footer.alignment = WD_ALIGN_PARAGRAPH.CENTER
set_font(footer.add_run("PusulAkademi - 1. Hafta Raporu"), size=8, color="666666")

doc.core_properties.title = "PusulAkademi - 1. Hafta Raporu"
doc.core_properties.author = "Harun Orhan"
doc.core_properties.subject = "Problem, kullanıcı, fikir ve kişisel kısıt"
doc.save(OUTPUT)
print(OUTPUT)
