package com.harun.universite_degerlendirme

data class CourseInfo(
    val code: String,
    val title: String,
    val instructor: String,
    val term: String = CourseCatalog.TERM_SPRING
)

object CourseCatalog {
    const val PILOT_UNIVERSITY = "Muş Alparslan Üniversitesi"
    const val PILOT_DEPARTMENT = "Bilişim Sistemleri ve Teknolojileri"
    const val TERM_FALL = "2025-2026 Güz dönemi"
    const val TERM_SPRING = "2025-2026 Bahar dönemi"

    private val fallCourses = mapOf(
        1 to listOf(
            CourseInfo("BST101", "Bilişim Sistemleri ve Teknolojileri I", "Dr. Öğr. Üyesi İnanç ALİ KILIÇ", TERM_FALL),
            CourseInfo("BST107", "Ayrık Matematik", "Prof. Dr. Yunus Levent EKİNCİ", TERM_FALL),
            CourseInfo("AİT129", "Atatürk İlkeleri ve İnkılap Tarihi I", "Öğr. Gör. Zikrullah AYKAÇ", TERM_FALL),
            CourseInfo("YDİ129", "İngilizce I", "Öğr. Gör. Yılmaz KILAVUZ", TERM_FALL),
            CourseInfo("BST103", "Algoritma ve Programlama I", "Dr. Öğr. Üyesi Erdal EKER", TERM_FALL),
            CourseInfo("TRD129", "Türk Dili I", "Öğr. Gör. Melik TAŞ", TERM_FALL),
            CourseInfo("BST105", "Öğrenme Teknolojileri", "Dr. Öğr. Üyesi Gökhan SATILMIŞ", TERM_FALL)
        ),
        2 to listOf(
            CourseInfo("BST209", "Olasılık ve İstatistik I", "Prof. Dr. Çerkez AĞAYEVA", TERM_FALL),
            CourseInfo("BST201", "Nesne Tabanlı Programlama", "Öğr. Gör. Dr. Şahiner GÜLER", TERM_FALL),
            CourseInfo("BST205", "Web Tasarımı ve Programlama", "Dr. Öğr. Üyesi İnanç ALİ KILIÇ", TERM_FALL),
            CourseInfo("BST211", "Mesleki İngilizce I", "Prof. Dr. Yunus Levent EKİNCİ", TERM_FALL),
            CourseInfo("BST207", "Temel Elektronik", "Dr. Öğr. Üyesi Ali ÖZDEMİR", TERM_FALL),
            CourseInfo("BST203", "Veri Tabanı Yönetim Sistemleri", "Öğr. Gör. Dr. Şahiner GÜLER", TERM_FALL)
        ),
        3 to listOf(
            CourseInfo("", "Python Kütüphaneleri", "Dr. Öğr. Üyesi Ali ÖZDEMİR", TERM_FALL),
            CourseInfo("BST303", "Bilgisayarlı Grafik ve Animasyon", "Dr. Öğr. Üyesi İnanç ALİ KILIÇ", TERM_FALL),
            CourseInfo("BST307", "Bilgisayar Mimarisi ve Organizasyonu", "Dr. Öğr. Üyesi Ali ÖZDEMİR", TERM_FALL),
            CourseInfo("", "Akademik İngilizce I", "Prof. Dr. Yunus Levent EKİNCİ", TERM_FALL),
            CourseInfo("BST301", "Bilgisayarlı Görüntü İşleme", "Dr. Öğr. Üyesi Gökhan SATILMIŞ", TERM_FALL),
            CourseInfo("BST305", "Bilgi Sistemleri Güvenliği", "Dr. Öğr. Üyesi Ali ÖZDEMİR", TERM_FALL)
        ),
        4 to listOf(
            CourseInfo("BST401", "Derin Öğrenme", "Dr. Öğr. Üyesi Gökhan SATILMIŞ", TERM_FALL),
            CourseInfo("BST403", "Robotik Otomasyon Sistemleri", "Öğr. Gör. Dr. Bilal COŞKUN", TERM_FALL),
            CourseInfo("BST405", "Mobil Uygulama Geliştirme", "Dr. Öğr. Üyesi İnanç ALİ KILIÇ", TERM_FALL),
            CourseInfo("STJ419", "Staj", "Dr. Öğr. Üyesi İnanç ALİ KILIÇ", TERM_FALL),
            CourseInfo("", "İnsan Bilgisayar Etkileşimi", "Dr. Öğr. Üyesi İnanç ALİ KILIÇ", TERM_FALL)
        )
    )

    private val springCourses = mapOf(
        1 to listOf(
            CourseInfo("BST102", "Bilişim Sistemleri ve Teknolojileri II", "Dr. Öğr. Üyesi İnan AKILILIÇ"),
            CourseInfo("BST104", "Algoritma ve Programlama II", "Dr. Öğr. Üyesi Erdal EKER"),
            CourseInfo("BST108", "Teknik Matematik ve Programlama", "Prof. Dr. Yunus Levent EKİNCİ"),
            CourseInfo("BST106", "Ekonominin Temelleri", "Dr. Öğr. Üyesi Vedat BAYDAR"),
            CourseInfo("AIT130", "Atatürk İlkeleri ve İnkılap Tarihi I", "Öğr. Gör. Zikrullah AYKAÇ"),
            CourseInfo("YDİ130", "İngilizce I", "Öğr. Gör. Yılmaz KILAVUZ"),
            CourseInfo("TRD130", "Türk Dili I", "Öğr. Gör. Melik TAŞ")
        ),
        2 to listOf(
            CourseInfo("BST202", "Veri Yapıları", "Öğr. Gör. Dr. Şahiner GÜLER"),
            CourseInfo("BST206", "Yapay Zekâ ve Etik", "Doç. Dr. Mustafa YAŞAR"),
            CourseInfo("BST208", "Sayısal Tasarım ve Programlama", "Dr. Öğr. Üyesi Ali ÖZDEMİR"),
            CourseInfo("BST204", "Bilgisayar Ağları ve Veri İletişimi", "Dr. Öğr. Üyesi İhsan TUĞAL"),
            CourseInfo("BST210", "Olasılık ve İstatistik II", "Prof. Dr. Çerkez AĞAYEVA"),
            CourseInfo("BST212", "Mesleki İngilizce II", "Prof. Dr. Yunus Levent EKİNCİ")
        ),
        3 to listOf(
            CourseInfo("BST304", "İşletim Sistemleri", "Dr. Öğr. Üyesi Ali ÖZDEMİR"),
            CourseInfo("BST312", "C# Dili Programlama", "Öğr. Gör. Dr. Şahiner GÜLER"),
            CourseInfo("BST306", "Makine Öğrenmesi", "Dr. Öğr. Üyesi Erdal EKER"),
            CourseInfo("BST302", "Oyun Programlama", "Dr. Öğr. Üyesi İnan AKILILIÇ"),
            CourseInfo("BST308", "Python Programlama Uygulamaları", "Dr. Öğr. Üyesi Ali ÖZDEMİR"),
            CourseInfo("BST324", "Akademik İngilizce II", "Prof. Dr. Yunus Levent EKİNCİ")
        ),
        4 to listOf(
            CourseInfo("BST402", "Doğal Dil İşleme", "Dr. Öğr. Üyesi İnan AKILILIÇ"),
            CourseInfo("BST406", "Bitirme Çalışması", "Dr. Öğr. Üyesi Ali ÖZDEMİR"),
            CourseInfo("BST418", "Nesnelerin İnterneti", "Doç. Dr. Salih ÖZER"),
            CourseInfo("BST404", "Büyük Veri Uygulamaları", "Dr. Öğr. Üyesi İnan AKILILIÇ"),
            CourseInfo("BST412", "Makine Öğrenmesi Uygulamaları", "Dr. Öğr. Üyesi Erdal EKER"),
            CourseInfo("PEF402", "Öğretmenlik Uygulaması", "Dr. Öğr. Üyesi İnan AKILILIÇ")
        )
    )

    fun isPilot(university: String, department: String, normalizer: (String) -> String): Boolean =
        normalizer(university) == normalizer(PILOT_UNIVERSITY) &&
            normalizer(department) == normalizer(PILOT_DEPARTMENT)

    fun fallCoursesFor(classYear: Int): List<CourseInfo> = fallCourses[classYear].orEmpty()

    fun springCoursesFor(classYear: Int): List<CourseInfo> = springCourses[classYear].orEmpty()
}
