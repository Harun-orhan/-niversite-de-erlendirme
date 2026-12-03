from pathlib import Path
from docx import Document
from docx.shared import Inches, Pt, RGBColor, Cm
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_CELL_VERTICAL_ALIGNMENT
from docx.enum.section import WD_SECTION
from docx.oxml import OxmlElement
from docx.oxml.ns import qn


ROOT = Path(r"D:\universite_degerlendirme\-niversite-de-erlendirme")
OUT = ROOT / "output" / "docx"
OUT.mkdir(parents=True, exist_ok=True)
OUTPUT = OUT / "Harun_Orhan_Hafta3_Raporu.docx"

IMAGES = [
    (Path(r"C:\Users\ASUS\Downloads\WhatsApp Image 2026-12-02 at 20.26.45.jpeg"),
     "Şekil 1. Google Play üzerinden kurulan sürümün giriş ekranı."),
    (Path(r"C:\Users\ASUS\Downloads\WhatsApp Image 2026-12-02 at 20.26.46 (1).jpeg"),
     "Şekil 2. Üniversite ve hoca arama, harita ve doğrulama durumunun gösterildiği keşif ekranı."),
    (Path(r"C:\Users\ASUS\Downloads\WhatsApp Image 2026-12-02 at 20.28.46.jpeg"),
     "Şekil 3. Resmî haftalık program kaynağından alınan ders ve öğretim elemanı listesi."),
    (Path(r"C:\Users\ASUS\Downloads\WhatsApp Image 2026-12-02 at 20.26.46.jpeg"),
     "Şekil 4. Akdeniz Üniversitesi Bologna kataloğundan alınan derslerin listelenmesi."),
    (Path(r"C:\Users\ASUS\Downloads\WhatsApp Image 2026-12-02 at 20.26.45 (1).jpeg"),
     "Şekil 5. Üniversiteye yıldız ve metin tabanlı değerlendirme giriş ekranı."),
    (Path(r"C:\Users\ASUS\Downloads\WhatsApp Image 2026-12-02 at 20.30.18.jpeg"),
     "Şekil 6. Geçmiş dönemde farklı öğretim elemanından alınan ders için doğrulama talebi ekranı."),
]

GREEN = "175B50"
LIGHT_GREEN = "E7F3F0"
LIGHT_GRAY = "F2F2F2"
MID_GRAY = "D9D9D9"
WHITE = "FFFFFF"


def shade(cell, fill):
    tc_pr = cell._tc.get_or_add_tcPr()
    shd = tc_pr.find(qn("w:shd"))
    if shd is None:
        shd = OxmlElement("w:shd")
        tc_pr.append(shd)
    shd.set(qn("w:fill"), fill)


def set_cell_margins(cell, top=100, start=100, bottom=100, end=100):
    tc = cell._tc
    tc_pr = tc.get_or_add_tcPr()
    tc_mar = tc_pr.first_child_found_in("w:tcMar")
    if tc_mar is None:
        tc_mar = OxmlElement("w:tcMar")
        tc_pr.append(tc_mar)
    for m, v in (("top", top), ("start", start), ("bottom", bottom), ("end", end)):
        node = tc_mar.find(qn(f"w:{m}"))
        if node is None:
            node = OxmlElement(f"w:{m}")
            tc_mar.append(node)
        node.set(qn("w:w"), str(v))
        node.set(qn("w:type"), "dxa")


def add_hyperlink(paragraph, text, url, color=GREEN, underline=True):
    part = paragraph.part
    rid = part.relate_to(url, "http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink", is_external=True)
    hyperlink = OxmlElement("w:hyperlink")
    hyperlink.set(qn("r:id"), rid)
    run = OxmlElement("w:r")
    rpr = OxmlElement("w:rPr")
    c = OxmlElement("w:color")
    c.set(qn("w:val"), color)
    rpr.append(c)
    if underline:
        u = OxmlElement("w:u")
        u.set(qn("w:val"), "single")
        rpr.append(u)
    t = OxmlElement("w:t")
    t.text = text
    run.append(rpr)
    run.append(t)
    hyperlink.append(run)
    paragraph._p.append(hyperlink)


def add_page_number(paragraph):
    paragraph.alignment = WD_ALIGN_PARAGRAPH.CENTER
    field = OxmlElement("w:fldSimple")
    field.set(qn("w:instr"), "PAGE")
    paragraph._p.append(field)


def set_repeat_table_header(row):
    tr_pr = row._tr.get_or_add_trPr()
    tbl_header = OxmlElement("w:tblHeader")
    tbl_header.set(qn("w:val"), "true")
    tr_pr.append(tbl_header)


def format_table(table, widths=None):
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.style = "Table Grid"
    for r_idx, row in enumerate(table.rows):
        for c_idx, cell in enumerate(row.cells):
            set_cell_margins(cell)
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.TOP
            if widths:
                cell.width = widths[c_idx]
            if r_idx == 0:
                shade(cell, GREEN)
                for p in cell.paragraphs:
                    for run in p.runs:
                        run.font.bold = True
                        run.font.color.rgb = RGBColor(255, 255, 255)
            elif r_idx % 2 == 0:
                shade(cell, LIGHT_GREEN)
    set_repeat_table_header(table.rows[0])


doc = Document()
sec = doc.sections[0]
sec.page_width = Cm(21.0)
sec.page_height = Cm(29.7)
sec.top_margin = Cm(2.2)
sec.bottom_margin = Cm(2.0)
sec.left_margin = Cm(2.2)
sec.right_margin = Cm(2.2)

styles = doc.styles
styles["Normal"].font.name = "Times New Roman"
styles["Normal"].font.size = Pt(11)
styles["Normal"].paragraph_format.line_spacing = 1.15
styles["Normal"].paragraph_format.space_after = Pt(6)
styles["Title"].font.name = "Times New Roman"
styles["Title"].font.size = Pt(20)
styles["Title"].font.bold = True
styles["Title"].font.color.rgb = RGBColor.from_string(GREEN)
for border in styles["Title"].element.xpath("./w:pPr/w:pBdr/w:bottom"):
    border.set(qn("w:val"), "nil")
for name, size in (("Heading 1", 15), ("Heading 2", 13)):
    styles[name].font.name = "Times New Roman"
    styles[name].font.size = Pt(size)
    styles[name].font.bold = True
    styles[name].font.color.rgb = RGBColor.from_string(GREEN)
    styles[name].paragraph_format.keep_with_next = True

# Kapak
p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.space_after = Pt(20)
r = p.add_run("MUŞ ALPARSLAN ÜNİVERSİTESİ")
r.bold = True
r.font.name = "Times New Roman"
r.font.size = Pt(14)
r.font.color.rgb = RGBColor.from_string(GREEN)

p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.add_run("Mobil Programlama Dersi\n").font.size = Pt(14)
r = p.add_run("Final Projesi - 3. Hafta Raporu")
r.bold = True
r.font.size = Pt(22)
r.font.color.rgb = RGBColor.from_string(GREEN)

p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.paragraph_format.space_before = Pt(24)
r = p.add_run("PUSULAKADEMİ\n")
r.bold = True
r.font.size = Pt(26)
r.font.color.rgb = RGBColor.from_string(GREEN)
p.add_run("Çekirdek Özellik 1 ve İlk İmzalı Sürüm").font.size = Pt(15)

doc.add_paragraph("\n\n")
info = doc.add_table(rows=5, cols=2)
info_data = [
    ("Öğrenci", "Harun Orhan"),
    ("Proje", "PusulAkademi - Üniversite, ders ve öğretim elemanı değerlendirme uygulaması"),
    ("Paket adı", "com.harun.universite_degerlendirme"),
    ("Sürüm", "1.0 (versionCode 1)"),
    ("Tarih", "2 Aralık 2026"),
]
for row, (a, b) in zip(info.rows, info_data):
    row.cells[0].text = a
    row.cells[1].text = b
    shade(row.cells[0], GREEN)
    for run in row.cells[0].paragraphs[0].runs:
        run.font.bold = True
        run.font.color.rgb = RGBColor(255, 255, 255)
    set_cell_margins(row.cells[0], 120, 120, 120, 120)
    set_cell_margins(row.cells[1], 120, 120, 120, 120)
info.alignment = WD_TABLE_ALIGNMENT.CENTER
info.style = "Table Grid"

doc.add_page_break()

doc.add_heading("1. Haftanın amacı ve sonuç", level=1)
doc.add_paragraph(
    "Bu haftanın amacı, uygulamanın temel problemini çözen çekirdek işlevi çalışır hâle getirmek, "
    "Firebase tabanlı veri akışını güvenli biçimde kurmak ve ilk imzalı Android App Bundle (AAB) "
    "sürümünü Google Play Console dahili test kanalına yüklemekti. Hafta sonunda kullanıcı kaydı ve "
    "girişi, gerçek üniversite ve ders kataloglarında arama, ders ve öğretim elemanı görüntüleme, "
    "öğrenci doğrulama, değerlendirme ve geçmiş dönem öğretim elemanı talebi akışları gerçek cihazda "
    "çalıştırıldı. İmzalı 1.0 sürümü Play Store dahili test bağlantısı üzerinden telefona indirildi."
)

status = doc.add_table(rows=1, cols=3)
status.rows[0].cells[0].text = "3. hafta çıktısı"
status.rows[0].cells[1].text = "Durum"
status.rows[0].cells[2].text = "Kanıt"
for item in [
    ("Çekirdek özellik 1", "Tamamlandı", "Gerçek cihaz ekran görüntüleri"),
    ("Keystore ve imzalı AAB", "Tamamlandı", "1.0 sürümü, versionCode 1"),
    ("Google Play dahili test", "Tamamlandı", "Test bağlantısı ve telefona Play Store kurulumu"),
    ("Hafta içi en az 3 commit", "Tamamlandı", "30 Kasım 2026 tarihli üç anlamlı commit"),
    ("AI günlüğü", "Tamamlandı", "Bu raporda 10 satır"),
    ("Kişisel teknik kısıt", "Bekliyor", "Eğitmen tarafından henüz belirlenmedi"),
]:
    cells = status.add_row().cells
    for i, value in enumerate(item):
        cells[i].text = value
format_table(status, [Cm(7.2), Cm(3.2), Cm(6.0)])

doc.add_heading("2. Problem ve çekirdek özellik", level=1)
doc.add_paragraph(
    "Üniversite öğrencileri ders seçimi yaparken ders içeriği, öğretim elemanı ve üniversite yaşamı "
    "hakkında güvenilir, düzenli ve tek noktadan erişilebilir bilgi bulmakta zorlanmaktadır. "
    "PusulAkademi, resmî ders kataloglarını ve doğrulanmış öğrenci deneyimlerini aynı akışta birleştirir."
)

doc.add_heading("2.1. Çalışan temel akış", level=2)
steps = [
    "Kullanıcı kişisel e-posta adresi ve şifresiyle Firebase Authentication üzerinden kayıt olur veya giriş yapar.",
    "Üniversite ve bölüm seçerek sınıf ve dönem bazında resmî dersleri görüntüler.",
    "Ders ayrıntısında ders kodu, ders adı ve doğrulanmışsa öğretim elemanı bilgisine ulaşır.",
    "Öğrenci belgesi barkodu ve transkript yüklemek isteğe bağlıdır; belgesiz kullanıcılar içerikleri görüntüleyebilir.",
    "Belge kaydı yönetici tarafından approved durumuna getirilen kullanıcılar ders, öğretim elemanı ve üniversite değerlendirmesi gönderebilir.",
    "Geçmişte aynı dersi farklı öğretim elemanından alan öğrenci, mevcut öğretim elemanını değiştirmeden geçmiş dönem kaydı için doğrulama talebi açabilir.",
]
for s in steps:
    doc.add_paragraph(s, style="List Number")

doc.add_heading("2.2. Veri kaynakları ve yerel katalog", level=2)
doc.add_paragraph(
    "Üniversite ve bölüm listeleri YÖK Atlas verileriyle, dersler ise üniversitelerin resmî Bologna/bilgi "
    "paketi ve haftalık ders programlarıyla eşleştirildi. Ağ veya uzak katalog erişimi başarısız olduğunda "
    "uygulamanın tamamen boş kalmaması için katalog verileri bölünmüş JSON dosyaları olarak uygulama "
    "paketine eklendi. Kaynağı doğrulanmayan öğretim elemanı adı tahmin edilmedi; kullanıcıya açıkça "
    "“Dersi veren hoca henüz doğrulanmadı” bilgisi gösterildi."
)

doc.add_heading("3. Teknik gerçekleştirim", level=1)
tech = doc.add_table(rows=1, cols=3)
tech.rows[0].cells[0].text = "Bileşen"
tech.rows[0].cells[1].text = "Teknoloji"
tech.rows[0].cells[2].text = "Kullanım"
for item in [
    ("Mobil uygulama", "Kotlin, XML Activity", "Ekranlar, gezinme ve kullanıcı etkileşimleri"),
    ("Kimlik doğrulama", "Firebase Authentication", "Kayıt, giriş ve şifre sıfırlama"),
    ("Uzak veri", "Cloud Firestore", "Profil, doğrulama, değerlendirme ve düzeltme talepleri"),
    ("Güvenlik", "Firestore Security Rules", "Yalnızca approved öğrencilere yazma yetkisi"),
    ("Uygulama doğrulama", "Firebase App Check, Play Integrity", "Yetkisiz istemcilerden gelen istekleri azaltma"),
    ("Harita", "MapLibre", "Türkiye haritası ve aranan üniversitenin konumu"),
    ("Yerel veri", "Bölünmüş JSON katalog", "Üniversite, bölüm ve derslerin hızlı ve dayanıklı okunması"),
]:
    row = tech.add_row().cells
    for i, value in enumerate(item):
        row[i].text = value
format_table(tech, [Cm(4.0), Cm(4.8), Cm(7.6)])

doc.add_heading("3.1. Öğrenci doğrulama ve güvenlik", level=2)
doc.add_paragraph(
    "Transkript ve öğrenci belgesi barkodu kayıt sırasında veya daha sonra eklenebilir. Dosyalar yalnızca "
    "PDF, JPG veya PNG biçiminde ve en fazla 250 KB olarak kabul edilir. Dosya uzantısına güvenmek yerine "
    "içerik imzası da kontrol edilir. Yüklenen belge pending durumunda incelemeye alınır; bu durum "
    "değerlendirme yetkisi vermez. Firestore kuralları, studentVerificationDocuments kaydının kullanıcıya "
    "ait olmasını ve status alanının approved olmasını zorunlu tutar. Böylece yalnızca arayüz kontrolüne "
    "değil, sunucu tarafı güvenlik kuralına da dayanılır."
)

doc.add_heading("4. Çalışan özelliklerin ekran kanıtları", level=1)
doc.add_paragraph(
    "Aşağıdaki görüntüler, Google Play dahili test kanalından telefona kurulan 1.0 sürümünde alınmıştır. "
    "Görüntüler giriş, keşif, gerçek ders verisi, değerlendirme ve geçmiş dönem doğrulama akışlarını göstermektedir."
)

for idx in range(0, len(IMAGES), 2):
    if idx:
        doc.add_page_break()
    table = doc.add_table(rows=2, cols=2)
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    for col in table.columns:
        col.width = Cm(8.1)
    for offset in (0, 1):
        path, caption = IMAGES[idx + offset]
        image_cell = table.cell(0, offset)
        image_cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
        p = image_cell.paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.add_run().add_picture(str(path), width=Cm(7.3))
        cap_cell = table.cell(1, offset)
        cp = cap_cell.paragraphs[0]
        cp.alignment = WD_ALIGN_PARAGRAPH.CENTER
        cr = cp.add_run(caption)
        cr.italic = True
        cr.font.size = Pt(9)
        set_cell_margins(image_cell, 80, 80, 80, 80)
        set_cell_margins(cap_cell, 60, 80, 100, 80)
    for row in table.rows:
        row._tr.get_or_add_trPr().append(OxmlElement("w:cantSplit"))

doc.add_page_break()
doc.add_heading("5. İmzalama ve Google Play dahili test", level=1)
doc.add_paragraph(
    "Android Studio içindeki Generate Signed App Bundle or APK aracı kullanılarak 50 yıl geçerli bir "
    "keystore oluşturuldu. Keystore proje dizini dışında saklandı ve .gitignore içinde *.jks, *.keystore "
    "ve keystore.properties desenleri engellendi. Parolalar rapora veya Git deposuna eklenmedi."
)

sign = doc.add_table(rows=1, cols=2)
sign.rows[0].cells[0].text = "Ayar"
sign.rows[0].cells[1].text = "Değer"
for a, b in [
    ("Uygulama kimliği", "com.harun.universite_degerlendirme"),
    ("Sürüm", "1.0"),
    ("Sürüm kodu", "1"),
    ("Çıktı", "İmzalı Android App Bundle (AAB)"),
    ("Kanal", "Google Play Console - Dahili test"),
    ("Test sonucu", "Play Store bağlantısı üzerinden gerçek telefona başarıyla kuruldu"),
]:
    row = sign.add_row().cells
    row[0].text = a
    row[1].text = b
format_table(sign, [Cm(5.0), Cm(11.4)])

p = doc.add_paragraph()
p.add_run("Dahili test katılım bağlantısı: ").bold = True
add_hyperlink(p, "Google Play dahili test sayfası", "https://play.google.com/apps/internaltest/4700238214367744223")

doc.add_heading("5.1. Karşılaşılan uyarılar", level=2)
doc.add_paragraph(
    "Play Console, kod gösterme dosyası ve yerel hata ayıklama sembolleri bulunmadığına ilişkin iki sarı "
    "uyarı gösterdi. Bunlar engelleyici hata değildi. Bu sürümde R8 küçültme kapalı olduğundan mapping "
    "dosyası zorunlu değildi; yerel sembol uyarısı ise yalnızca ayrıntılı çökme analizini etkiledi. AAB "
    "geçerli kabul edildi ve dahili test kanalında etkinleştirildi."
)

doc.add_heading("6. Kişisel teknik kısıtın durumu", level=1)
p = doc.add_paragraph()
r = p.add_run("Kişisel teknik kısıt, eğitmen tarafından henüz belirlenmemiştir.")
r.bold = True
r.font.color.rgb = RGBColor.from_string(GREEN)
p.add_run(
    " Bu nedenle raporda tamamlanmamış bir kısıt çalışıyormuş gibi gösterilmemiştir. Kısıt bildirildiğinde "
    "önce en küçük çalışan prototip hazırlanacak, gerçek cihazda kanıtlanacak ve ayrı bir commit ile projeye eklenecektir."
)

doc.add_heading("7. Git commit geçmişi", level=1)
doc.add_paragraph("Hafta içinde kullanıcı arayüzü, Firebase altyapısı, çekirdek özellikler ve öğrenci doğrulama güvenliği dört ayrı anlamlı commit olarak kaydedildi.")
commits = doc.add_table(rows=1, cols=4)
for i, text in enumerate(("Tarih", "Commit", "Açıklama", "Kapsam")):
    commits.rows[0].cells[i].text = text
commit_rows = [
    ("30.11.2026", "1a725e0", "feat(ui): kayıt, giriş, arama ve ders ekranlarını tamamla", "Kullanıcı arayüzü ve ekran akışları"),
    ("30.11.2026", "db585ab", "feat(firebase): kimlik doğrulama ve Firestore altyapısını ekle", "Authentication, Firestore ve güvenlik altyapısı"),
    ("30.11.2026", "cfa828e", "feat(core): öğrenci doğrulama ve değerlendirme özelliklerini ekle", "Doğrulama, puanlama ve düzeltme talepleri"),
    ("02.12.2026", "fcc33fc", "fix(verification): sadece onaylı öğrencilere değerlendirme yetkisi ver", "Pending/approved ayrımı ve sunucu tarafı yetki kontrolü"),
]
for values in commit_rows:
    row = commits.add_row().cells
    for i, value in enumerate(values):
        row[i].text = value
format_table(commits, [Cm(2.5), Cm(2.3), Cm(7.0), Cm(4.6)])
p = doc.add_paragraph()
p.add_run("Git deposu: ").bold = True
add_hyperlink(p, "github.com/Harun-orhan/-niversite-de-erlendirme", "https://github.com/Harun-orhan/-niversite-de-erlendirme")

doc.add_page_break()
doc.add_heading("8. AI kullanım günlüğü", level=1)
doc.add_paragraph(
    "AI çıktıları doğrudan kabul edilmemiş; uygulamanın gerçek kullanım koşulları, güvenlik ihtiyacı ve "
    "kullanıcı deneyimi dikkate alınarak değiştirilmiştir. Aşağıdaki tabloda bu haftadaki başlıca kullanım kayıtları yer almaktadır."
)

ai = doc.add_table(rows=1, cols=4)
for i, text in enumerate(("AI'a verilen görev", "Alınan çıktı / sorun", "Benim yaptığım değişiklik", "Neden")):
    ai.rows[0].cells[i].text = text
ai_rows = [
    ("Firebase kayıt ve girişini kur", "E-posta ve şifre tabanlı temel akış önerildi.", "Kurumsal .edu.tr zorunluluğunu kaldırıp kişisel e-posta kullandım; şifre sıfırlamayı ekledim.", "Mezuniyet sonrası üniversite e-postaları kapanabildiği için kalıcı erişim sağlamak."),
    ("Şifre alanında Enter davranışını düzelt", "Enter tuşu Şifremi unuttum bağlantısını seçiyordu.", "IME action olayını Giriş yap işlemiyle eşleştirdim.", "Klavye akışını beklenen giriş davranışına dönüştürmek."),
    ("Üniversite arama akışını oluştur", "İlk prototip rastgele yazılan metni üniversite olarak kabul ediyordu.", "Gerçek üniversite listesi, geçersiz ad kontrolü ve arama önerisi ekledim.", "Sahte veya anlamsız sonuçları engellemek."),
    ("Ders kataloglarını genişlet", "Uzak katalog her üniversitede kararlı çalışmadı ve istek sınırına takıldı.", "Verileri resmî kaynaklardan bölünmüş yerel JSON kataloğuna aktardım.", "Ağ hatasında çökmeden gerçek dersleri göstermek ve maliyeti azaltmak."),
    ("Transkript yükleme doğrulaması ekle", "İlk uygulamada PDF/JPG/PNG seçimi yalnızca MIME bilgisine güveniyordu; farklı dosya da kabul edilebiliyordu.", "Dosya boyutu, türü ve PDF/JPEG/PNG içerik imzası kontrolü ekledim.", "Transkript olmayan dosyaların doğrulama kanıtı sayılmasını önlemek."),
    ("Belge yükleyen kullanıcıya değerlendirme izni ver", "İlk akış pending belgeyi yeterli sayarak anında puanlama açıyordu.", "İstemciyi ve Firestore kurallarını yalnızca status=approved olduğunda yazmaya izin verecek şekilde değiştirdim.", "Yönetici incelemesi olmadan sahte değerlendirme gönderilmesini engellemek."),
    ("Transkript depolama çözümü kur", "Firebase Storage önerildi; Blaze planı ve ön ödeme gereksinimi oluştu.", "250 KB sınırla Firestore tabanlı geçici belge akışı kullandım; kota ve yönetici kapatma kontrolleri ekledim.", "Prototip aşamasında maliyeti sınırlandırmak ve kötüye kullanımı azaltmak."),
    ("Eski öğretim elemanı bilgisini düzelt", "İlk tasarım mevcut öğretim elemanını tüm kullanıcılar için değiştirecekti.", "Mevcut kaydı koruyup geçmiş dönemde dersi veren öğretim elemanını ayrı kayıt olarak ekleyen talep akışı oluşturdum.", "Aynı dersin farklı yıllarda farklı kişilerce verilebilmesini doğru modellemek."),
    ("Üniversite değerlendirme ekranını ekle", "Ders ve öğretim elemanı puanlamasına benzer tek alanlı öneri geldi.", "Üniversiteyi derslerden bağımsız tuttum; kampüs, ulaşım, etkinlik ve sosyal yaşam yorumlarını destekledim.", "Üniversite deneyiminin ders performansından farklı olması."),
    ("İmzalı sürümü Play Console'a hazırla", "Keystore ve AAB üretim adımları oluşturuldu.", "Anahtarı proje dışında sakladım, Git desenlerini kontrol ettim ve imzalı AAB'yi dahili test kanalına yükledim.", "Güncelleme anahtarını korumak ve kılavuzdaki ilk imzalı sürüm şartını karşılamak."),
]
for values in ai_rows:
    row = ai.add_row().cells
    for i, value in enumerate(values):
        row[i].text = value
format_table(ai, [Cm(3.7), Cm(4.2), Cm(4.5), Cm(4.0)])

doc.add_heading("9. AI'ın yanlış veya eksik çıktısı ve düzeltmem", level=1)
doc.add_paragraph(
    "Bu haftanın en kritik AI hatası, kullanıcının bir dosya yüklemiş olmasını öğrenci doğrulaması için "
    "yeterli kabul eden akıştı. Bu yaklaşımda transkript olmayan bir dosya yüklenebiliyor ve pending "
    "durumundaki belge değerlendirme yetkisi verebiliyordu. Sorunu iki katmanda düzelttim: istemci "
    "tarafında dosya imzasını ve 250 KB sınırını kontrol ettim; Firestore kurallarında ise belge kaydının "
    "oturum açan kullanıcıya ait ve status alanının approved olmasını zorunlu tuttum. Düzeltme sonrasında "
    "bekleyen belgeler yalnızca inceleme kaydı oluşturmakta, puan ve yorum gönderememektedir."
)

doc.add_heading("10. Sonuç ve sonraki adımlar", level=1)
doc.add_paragraph(
    "Üçüncü hafta sonunda çekirdek özellik gerçek cihazda çalışmış, Firebase bağlantısı kurulmuş, güvenlik "
    "kuralları güçlendirilmiş ve imzalı 1.0 sürümü Google Play dahili test kanalından telefona kurulmuştur. "
    "Uygulama yalnızca birkaç örnek üniversite gösteren prototipten, resmî katalogları ve doğrulama temelli "
    "değerlendirmeyi bir araya getiren çalışan bir sürüme ilerlemiştir. Sonraki aşamada eğitmenin belirleyeceği "
    "kişisel teknik kısıt uygulanacak; hata yönetimi, offline davranış ve test senaryoları ayrıntılandırılacaktır."
)

doc.add_heading("Kaynaklar", level=1)
sources = [
    ("Final Projesi Öğrenci Kılavuzu - 3. hafta gereksinimleri", "C:\\Users\\ASUS\\Desktop\\mobil_programlama\\Final Projesi Öğrenci Kılavuzu.pdf"),
    ("PusulAkademi GitHub deposu", "https://github.com/Harun-orhan/-niversite-de-erlendirme"),
    ("Google Play dahili test katılım sayfası", "https://play.google.com/apps/internaltest/4700238214367744223"),
]
for label, url in sources:
    p = doc.add_paragraph(style="List Bullet")
    if url.startswith("http"):
        add_hyperlink(p, label, url)
    else:
        p.add_run(f"{label}: {url}")

for section in doc.sections:
    footer = section.footer.paragraphs[0]
    footer.text = "PusulAkademi - 3. Hafta Raporu    "
    add_page_number(footer)
    for run in footer.runs:
        run.font.name = "Times New Roman"
        run.font.size = Pt(9)
        run.font.color.rgb = RGBColor(90, 90, 90)

doc.core_properties.title = "PusulAkademi 3. Hafta Raporu"
doc.core_properties.subject = "Çekirdek özellik 1 ve ilk imzalı sürüm"
doc.core_properties.author = "Harun Orhan"
doc.core_properties.keywords = "PusulAkademi, Android, Firebase, Google Play, Dahili Test"
doc.save(OUTPUT)
print(OUTPUT)
