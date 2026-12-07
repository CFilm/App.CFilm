package com.cfilm.app.ui.utils

import android.content.Context

object SectionTitleTranslator {

    fun getLocalizedTitle(title: String, context: Context): String {
        val lang = LanguageManager.getCurrentLanguageCode(context)
        if (lang == "es") return title

        return when {
            title.contains("Continuar Viendo", ignoreCase = true) -> get("🍿 Continue Watching", "🍿 Continuar Assistindo", "🍿 Continuer à regarder", "🍿 Weiter ansehen", "🍿 Continua a guardare", "🍿 Продолжить просмотр", "🍿 继续观看", "🍿 Pokračovat ve sledování", "🍿 視聴を再開", "🍿 이어서 보기", "🍿 İzlemeye Devam Et", "🍿 متابعة المشاهدة", "🍿 देखना जारी रखें", "🍿 Lanjutkan Menonton", "🍿 Verder Kijken", "🍿 Kontynuuj oglądanie", "🍿 Tiếp tục xem", "🍿 รับชมต่อ", lang)

            title.contains("Recién Agregados", ignoreCase = true) ||
            title.contains("Últimas Películas Agregadas", ignoreCase = true) ||
            title.contains("Últimas Series Agregadas", ignoreCase = true) -> get("🆕 Recently Added", "🆕 Adicionados Recentemente", "🆕 Récemment ajoutés", "🆕 Kürzlich hinzugefügt", "🆕 Aggiunti di recente", "🆕 Недавно добавленные", "🆕 最近添加", "🆕 Nedávno přidané", "🆕 新着作品", "🆕 최근 추가됨", "🆕 Yeni Eklenenler", "🆕 أضيف مؤخراً", "🆕 हाल ही में जोड़े गए", "🆕 Baru Ditambahkan", "🆕 Onlangs Toegevoegd", "🆕 Ostatnio dodane", "🆕 Mới thêm gần đây", "🆕 เพิ่มล่าสุด", lang)

            title.contains("Recomendados", ignoreCase = true) ||
            title.contains("Recomendadas", ignoreCase = true) -> get("✨ Recommended for You", "✨ Recomendados para Você", "✨ Recommandés pour vous", "✨ Empfehlungen des Tages", "✨ Consigliati per te", "✨ Рекомендации дня", "✨ 今日推荐", "✨ Doporučeno pro vás", "✨ 本日のおすすめ", "✨ 오늘의 추천작", "✨ Günün Tavsiyeleri", "✨ مقترحات اليوم", "✨ आज की सिफारिशें", "✨ Rekomendasi Hari Ini", "✨ Aanbevolen voor jou", "✨ Polecane dla Ciebie", "✨ Đề xuất cho bạn", "✨ แนะนำสำหรับคุณ", lang)

            title.contains("Tendencias", ignoreCase = true) ||
            title.contains("Populares", ignoreCase = true) || title.contains("Más Vistas", ignoreCase = true) || title.contains("Más Comentadas", ignoreCase = true) || title.contains("Éxitos", ignoreCase = true) -> get("🔥 Trending Worldwide", "🔥 Tendências Globais", "🔥 Tendances mondiales", "🔥 Globale Trends", "🔥 Tendenze globali", "🔥 Мировые тренды", "🔥 全球热门", "🔥 Globální trendy", "🔥 世界のトレンド", "🔥 글로벌 트렌드", "🔥 Dünya Trendleri", "🔥 التوجهات العالمية", "🔥 ग्लोबल ट्रेंड्स", "🔥 Tren Global", "🔥 Wereldwijde Trends", "🔥 Globalne trendy", "🔥 Xu hướng toàn cầu", "🔥 เทรนด์ฮิตทั่วโลก", lang)

            title.contains("Estrenos", ignoreCase = true) ||
            title.contains("Recientes", ignoreCase = true) -> get("🚀 New Releases", "🚀 Lançamentos", "🚀 Nouveautés", "🚀 Neuerscheinungen", "🚀 Nuove uscite", "🚀 Новинки", "🚀 最新上映", "🚀 Novinky", "🚀 新作リリース", "🚀 신작 출시", "🚀 Yeni Çıkanlar", "🚀 الإصدارات الجديدة", "🚀 नई रिलीज़", "🚀 Rilis Baru", "🚀 Nieuwe Releases", "🚀 Nowości", "🚀 Phim mới phát hành", "🚀 ผลงานใหม่ล่าสุด", lang)

            title.contains("Valorados", ignoreCase = true) ||
            title.contains("Valoradas", ignoreCase = true) ||
            title.contains("Aclamadas", ignoreCase = true) -> get("⭐ Top Rated", "⭐ Mais Avaliados", "⭐ Les mieux notés", "⭐ Am besten bewertet", "⭐ I più votati", "⭐ Лучшие по рейтингу", "⭐ 高分好评", "⭐ Nejlépe hodnocené", "⭐ 高評価作品", "⭐ 최고 평점", "⭐ En Çok Beğenilenler", "⭐ الأعلى تقييماً", "⭐ टॉप रेटेड", "⭐ Rating Tertinggi", "⭐ Best Beoordeeld", "⭐ Najwyżej oceniane", "⭐ Đánh giá cao nhất", "⭐ คะแนนสูงสุด", lang)

            title.contains("Guardados", ignoreCase = true) -> get("🕒 Saved for Later", "🕒 Salvos para Depois", "🕒 Enregistrés pour plus tard", "🕒 Für später gespeichert", "🕒 Salvati per dopo", "🕒 Сохраненные", "🕒 稍后观看", "🕒 Uloženo na později", "🕒 後で見る", "🕒 나중에 볼 콘텐츠", "🕒 Daha Sonra İçin Kaydedilenler", "🕒 المحفوظة لاحقاً", "🕒 बाद के लिए सहेजा गया", "🕒 Disimpan untuk Nanti", "🕒 Opgeslagen voor later", "🕒 Zapisane na później", "🕒 Đã lưu để xem sau", "🕒 บันทึกไว้ดูภายหลัง", lang)

            title.contains("Selección", ignoreCase = true) || title.contains("Joyas Ocultas", ignoreCase = true) || title.contains("Imperdibles", ignoreCase = true) || title.contains("Favoritas De La Crítica", ignoreCase = true) || title.contains("Grandes Producciones", ignoreCase = true) || title.contains("Grandes Sagas", ignoreCase = true) || title.contains("Adaptaciones", ignoreCase = true) -> get("❤️ Special Selection", "❤️ Seleção Especial", "❤️ Sélection spéciale", "❤️ Spezielle Auswahl", "❤️ Selezione speciale", "❤️ Специальная подборка", "❤️ 精选推荐", "❤️ Speciální výběr", "❤️ スペシャルセレクション", "❤️ 스페셜 셀렉션", "❤️ Özel Seçim", "❤️ تشكيلة خاصة", "❤️ विशेष चयन", "❤️ Pilihan Khusus", "❤️ Speciale Selectie", "❤️ Wybór specjalny", "❤️ Tuyển tập đặc biệt", "❤️ คัดสรรพิเศษ", lang)

            title.contains("Obras Maestras", ignoreCase = true) -> get("🏆 Masterpieces", "🏆 Obras-Primas", "🏆 Chefs-d'œuvre", "🏆 Meisterwerke", "🏆 Capolavori", "🏆 Шедевры кинематографа", "🏆 影史经典", "🏆 Mistrovská díla", "🏆 傑作", "🏆 걸작", "🏆 Başyapıtlar", "🏆 روائع سينمائية", "🏆 मास्टरपीस", "🏆 Mahakarya", "🏆 Meesterwerken", "🏆 Arcydzieła", "🏆 Kiệt tác điện ảnh", "🏆 ผลงานชิ้นเอก", lang)

            title.contains("Acción", ignoreCase = true) || title.contains("Artes Marciales", ignoreCase = true) || title.contains("Superhéroes", ignoreCase = true) || title.contains("Velocidad", ignoreCase = true) || title.contains("Persecuciones", ignoreCase = true) || title.contains("Agentes", ignoreCase = true) || title.contains("Espionaje", ignoreCase = true) || title.contains("Tensión", ignoreCase = true) || title.contains("Venganza", ignoreCase = true) -> get("💥 Action & Adrenaline", "💥 Ação e Adrenalina", "💥 Action & Adrénaline", "💥 Action & Adrenalin", "💥 Azione & Adrenalina", "💥 Экшн и Адреналин", "💥 动作与刺激", "💥 Akce a Adrenalin", "💥 アクション＆アドレナリン", "💥 액션 & 스릴", "💥 Aksiyon ve Adrenalin", "💥 أكشن وإثارة", "💥 एक्शन और रोमांच", "💥 Aksi & Adrenalin", "💥 Actie & Adrenaline", "💥 Akcja i Adrenalina", "💥 Hành động & Kịch tính", "💥 แอ็กชันสุดมันส์", lang)

            title.contains("Terror", ignoreCase = true) || title.contains("Horror", ignoreCase = true) || title.contains("Espantosas", ignoreCase = true) || title.contains("Invasión", ignoreCase = true) || title.contains("Sobrenatural", ignoreCase = true) || title.contains("Paranormal", ignoreCase = true) || title.contains("Criaturas", ignoreCase = true) -> get("😱 Horror & Thrill", "😱 Terror e Horror", "😱 Horreur & Frissons", "😱 Horror & Nervenkitzel", "😱 Horror & Brividi", "😱 Ужасы и Хорор", "😱 恐怖惊悚", "😱 Horor a Strach", "😱 ホラー＆スリラー", "😱 공포 & 호러", "😱 Korku ve Gerilim", "😱 رعب وإثارة", "😱 हॉरर और खौफ", "😱 Horor & Mencekam", "😱 Horror & Griezel", "😱 Horror i Groza", "😱 Kinh dị & Rùng rợn", "😱 สยองขวัญ", lang)

            title.contains("Comedia", ignoreCase = true) || title.contains("Risa", ignoreCase = true) || title.contains("Chispas", ignoreCase = true) -> get("😂 Comedy & Laughs", "😂 Comédia e Risadas", "😂 Comédie & Rires", "😂 Komödie & Lachen", "😂 Commedia & Risate", "😂 Комедии и Смех", "😂 喜剧搞笑", "😂 Komedie a Zábava", "😂 コメディ＆爆笑", "😂 코미디 & 웃음", "😂 Komedi ve Kahkaha", "😂 كوميديا وضحت", "😂 कॉमेडी और हंसी", "😂 Komedi & Tawa", "😂 Komedie & Lachen", "😂 Komedia i Śmiech", "😂 Hài hước & Tiếng cười", "😂 ตลกเฮฮา", lang)

            title.contains("Drama", ignoreCase = true) || title.contains("Dramáticas", ignoreCase = true) || title.contains("Pasiones", ignoreCase = true) || title.contains("Intrigas", ignoreCase = true) -> get("🎭 Intense Drama", "🎭 Dramas Intensos", "🎭 Drame intense", "🎭 Intensives Drama", "🎭 Dramma intenso", "🎭 Драмы и Эмоции", "🎭 深度剧情", "🎭 Intenzivní Drama", "🎭 ドラマ＆感動", "🎭 감동 드라마", "🎭 Yoğun Dram", "🎭 دراما مؤثرة", "🎭 ड्रामा और भावनाएं", "🎭 Drama Mendalam", "🎭 Intens Drama", "🎭 Dramat i Emocje", "🎭 Phim tâm lý drama", "🎭 ดราม่าสุดเข้มข้น", lang)

            title.contains("Fantasía", ignoreCase = true) || title.contains("Fantasy", ignoreCase = true) || title.contains("Universos Fantásticos", ignoreCase = true) || title.contains("Leyendas", ignoreCase = true) || title.contains("Espada", ignoreCase = true) || title.contains("Reinos", ignoreCase = true) -> get("🦄 Fantasy & Magic", "🦄 Fantasia e Magia", "🦄 Fantastique & Magie", "🦄 Fantasy & Magie", "🦄 Fantasy & Magia", "🦄 Фэнтези и Магия", "🦄 奇幻冒险", "🦄 Fantazie a Magie", "🦄 ファンタジー＆魔法", "🦄 판타지 & 마법", "🦄 Fantazi ve Büyü", "🦄 خيال وسحر", "🦄 फंतासी और जादू", "🦄 Fantasi & Keajaiban", "🦄 Fantasie & Magie", "🦄 Fantastyka i Magia", "🦄 Phim kỳ ảo", "🦄 แฟนตาซีและเวทมนตร์", lang)

            title.contains("Ciencia Ficción", ignoreCase = true) || title.contains("Sci-Fi", ignoreCase = true) || title.contains("Cyberpunk", ignoreCase = true) || title.contains("Robots", ignoreCase = true) || title.contains("Viajes En El Tiempo", ignoreCase = true) || title.contains("Espaciales", ignoreCase = true) || title.contains("Inteligencia", ignoreCase = true) || title.contains("Dimensiones", ignoreCase = true) -> get("🛸 Sci-Fi & Future", "🛸 Ficção Científica", "🛸 Science-Fiction", "🛸 Sci-Fi", "🛸 Fantascienza", "🛸 Научная фантастика", "🛸 科幻未来", "🛸 Sci-Fi", "🛸 SF＆未来", "🛸 SF & 미래", "🛸 Bilim Kurgu", "🛸 خيال علمي", "🛸 साइंस फिक्शन", "🛸 Sains Fiksi", "🛸 Sci-Fi", "🛸 Sci-Fi", "🛸 Khoa học viễn tưởng", "🛸 ไซไฟและอนาคต", lang)

            title.contains("Suspenso", ignoreCase = true) || title.contains("Thriller", ignoreCase = true) -> get("🔪 Thriller & Suspense", "🔪 Suspense e Thriller", "🔪 Thriller & Suspense", "🔪 Thriller & Spannung", "🔪 Thriller & Suspense", "🔪 Триллер и Саспенс", "🔪 惊悚悬疑", "🔪 Thriller a Napětí", "🔪 スリラー＆サスペンス", "🔪 스릴러 & 서스펜스", "🔪 Gerilim ve Gizem", "🔪 إثارة وغموض", "🔪 थ्रिलर और सस्पेंस", "🔪 Thriller & Ketegangan", "🔪 Thriller & Spanning", "🔪 Thriller i Suspense", "🔪 Giật gân & Hồi hộp", "🔪 ระทึกขวัญและลึกลับ", lang)

            title.contains("Misterio", ignoreCase = true) || title.contains("Crimen", ignoreCase = true) || title.contains("Detectives", ignoreCase = true) || title.contains("Casos", ignoreCase = true) || title.contains("Enigmas", ignoreCase = true) || title.contains("Rompecabezas", ignoreCase = true) || title.contains("Psicológicos", ignoreCase = true) || title.contains("Mente", ignoreCase = true) -> get("🔍 Mystery & Crime", "🔍 Mistério e Crime", "🔍 Mystère & Crime", "🔍 Mystery & Verbrechen", "🔍 Misterio & Crimen", "🔍 Детективы и Криминал", "🔍 悬疑犯罪", "🔍 Záhada a Kriminálka", "🔍 ミステリー＆クライム", "🔍 미스터리 & 범죄", "🔍 Gizem ve Suç", "🔍 غموض وجريمة", "🔍 रहस्य और अपराध", "🔍 Misteri & Kejahatan", "🔍 Mysterie & Misdaad", "🔍 Tajemnica i Kryminał", "🔍 Bí ẩn & Tội phạm", "🔍 ปริศนาและอาชญากรรม", lang)

            title.contains("Romance", ignoreCase = true) || title.contains("Historias De Amor", ignoreCase = true) || title.contains("Romántica", ignoreCase = true) -> get("💘 Romance & Love", "💘 Romance e Amor", "💘 Romance & Amour", "💘 Romantik & Liebe", "💘 Romance & Amore", "💘 Романтика и Любовь", "💘 浪漫爱情", "💘 Romantika a Láska", "💘 ロマンス＆愛", "💘 로맨스 & 사랑", "💘 Romantik ve Aşk", "💘 رومانسية وحب", "💘 रोमांस और प्यार", "💘 Romantis & Cinta", "💘 Romantiek & Liefde", "💘 Romans i Miłość", "💘 Lãng mạn & Tình yêu", "💘 โรแมนติกและความรัก", lang)

            title.contains("Aventura", ignoreCase = true) || title.contains("Piratas", ignoreCase = true) || title.contains("Misiones", ignoreCase = true) || title.contains("Odiseas", ignoreCase = true) || title.contains("Naturaleza", ignoreCase = true) -> get("🌴 Adventure & Exploration", "🌴 Aventura e Exploração", "🌴 Aventure & Exploration", "🌴 Abenteuer & Entdeckung", "🌴 Avventura & Esplorazione", "🌴 Приключения и Открытия", "🌴 惊险 探险", "🌴 Dobrodružství a Objevování", "🌴 冒険＆探索", "🌴 모험 & 탐험", "🌴 Macera ve Keşif", "🌴 مغامرة واكتشاف", "🌴 एडवेंचर और खोज", "🌴 Petualangan & Eksplorasi", "🌴 Avontuur & Verkenning", "🌴 Przygoda i Odkrycia", "🌴 Phiêu lưu & Khám phá", "🌴 การผจญภัยและการสำรวจ", lang)

            title.contains("Animación", ignoreCase = true) || title.contains("Anime", ignoreCase = true) -> get("👾 Animation & Anime", "👾 Animação e Anime", "👾 Animation & Anime", "👾 Animation & Anime", "👾 Animazione & Anime", "👾 Анимация и Аниме", "👾 动画动漫", "👾 Animace a Anime", "👾 アニメーション＆アニメ", "👾 애니메이션 & 애니", "👾 Animasyon ve Anime", "👾 رسوم متحركة وأنيمي", "👾 एनिमेशन और एनीमे", "👾 Animasi & Anime", "👾 Animatie & Anime", "👾 Animacja i Anime", "👾 Hoạt hình & Anime", "👾 แอนิเมชันและอนิเมะ", lang)

            title.contains("Familia", ignoreCase = true) -> get("👪 Family Entertainment", "👪 Entretenimento em Família", "👪 Divertissement familial", "👪 Familienunterhaltung", "👪 Intrattenimento per famiglie", "👪 Семейное кино", "👪 家庭娱乐", "👪 Rodinná zábava", "👪 ファミリーエンタメ", "👪 가족 엔터테인먼트", "👪 Aile Eğlencesi", "👪 ترفيه عائلي", "👪 पारिवारिक मनोरंजन", "👪 Hiburan Keluarga", "👪 Familie-entertainment", "👪 Rozrywka rodzinna", "👪 Giải trí gia đình", "👪 ความบันเทิงสำหรับครอบครัว", lang)

            title.contains("Historia", ignoreCase = true) || title.contains("Hechos Reales", ignoreCase = true) || title.contains("Épicas", ignoreCase = true) -> get("📜 True Stories & History", "📜 Histórias Reais e História", "📜 Histoires vraies et Histoire", "📜 Wahre Geschichten & Geschichte", "📜 Storie vere e Storia", "📜 Реальные истории и история", "📜 真实故事与历史", "📜 Skutečné příběhy a historie", "📜 実話と歴史", "📜 실화와 역사", "📜 Gerçek Hikâyeler ve Tarih", "📜 قصص حقيقية وتاريخ", "📜 सच्ची कहानियाँ और इतिहास", "📜 Kisah Nyata & Sejarah", "📜 Waargebeurde verhalen & geschiedenis", "📜 Prawdziwe historie i historia", "📜 Câu chuyện có thật & Lịch sử", "📜 เรื่องจริงและประวัติศาสตร์", lang)

            title.contains("Música", ignoreCase = true) || title.contains("Musicales", ignoreCase = true) -> get("🎶 Music & Show", "🎶 Música e Espetáculo", "🎶 Musique et spectacle", "🎶 Musik & Show", "🎶 Musica e spettacolo", "🎶 Музыка и шоу", "🎶 音乐与表演", "🎶 Hudba a show", "🎶 音楽とショー", "🎶 음악과 쇼", "🎶 Müzik ve Gösteri", "🎶 الموسيقى والعروض", "🎶 संगीत और शो", "🎶 Musik & Pertunjukan", "🎶 Muziek & show", "🎶 Muzyka i show", "🎶 Âm nhạc & Trình diễn", "🎶 ดนตรีและการแสดง", lang)

            title.contains("Miniseries", ignoreCase = true) -> get("⌛ Miniseries & Special Editions", "⌛ Minisséries e Edições Especiais", "⌛ Mini-séries et éditions spéciales", "⌛ Miniserien & Sondereditionen", "⌛ Miniserie ed edizioni speciali", "⌛ Мини-сериалы и спецвыпуски", "⌛ 迷你剧与特别版", "⌛ Minisérie a speciální edice", "⌛ ミニシリーズ＆特別版", "⌛ 미니시리즈 및 특별판", "⌛ Mini Diziler ve Özel Bölümler", "⌛ مسلسلات قصيرة وإصدارات خاصة", "⌛ मिनीसीरीज़ और विशेष संस्करण", "⌛ Miniseri & Edisi Khusus", "⌛ Miniseries & speciale edities", "⌛ Miniseriale i edycje specjalne", "⌛ Miniseries & Phiên bản đặc biệt", "⌛ มินิซีรีส์และฉบับพิเศษ", lang)

            else -> title
        }
    }

    fun getLocalizedGenre(genre: String, context: Context): String {
        val lang = LanguageManager.getCurrentLanguageCode(context)
        if (lang == "es") return genre

        return when {
            genre.equals("Acción", ignoreCase = true) -> get("Action", "Ação", "Action", "Action", "Azione", "Экшн", "动作", "Akce", "アクション", "액션", "Aksiyon", "أكشن", "एक्शन", "Aksi", "Actie", "Akcja", "Hành động", "แอ็กชัน", lang)
            genre.equals("Comedia", ignoreCase = true) -> get("Comedy", "Comédia", "Comédie", "Komödie", "Commedia", "Комедия", "喜剧", "Komedie", "コメディ", "코미디", "Komedi", "كوميديا", "कॉमेडी", "Komedi", "Komedie", "Komedia", "Hài hước", "ตลก", lang)
            genre.equals("Terror", ignoreCase = true) -> get("Horror", "Terror", "Horreur", "Horror", "Horror", "Ужасы", "恐怖", "Horor", "ホラー", "공포", "Korku", "رعب", "हॉरर", "Horor", "Horror", "Horror", "Kinh dị", "สยองขวัญ", lang)
            genre.equals("Ciencia Ficción", ignoreCase = true) -> get("Sci-Fi", "Ficção Científica", "Science-Fiction", "Sci-Fi", "Fantascienza", "Фантастика", "科幻", "Sci-Fi", "SF", "SF", "Bilim Kurgu", "خيال علمي", "साइंस फिक्शन", "Sains Fiksi", "Sci-Fi", "Sci-Fi", "Khoa học viễn tưởng", "ไซไฟ", lang)
            genre.equals("Drama", ignoreCase = true) -> get("Drama", "Drama", "Drame", "Drama", "Dramma", "Драма", "剧情", "Drama", "ドラマ", "드라마", "Dram", "دراما", "ड्रामा", "Drama", "Drama", "Dramat", "Kịch tính", "ดราม่า", lang)
            genre.equals("Suspenso", ignoreCase = true) -> get("Thriller", "Suspense", "Thriller", "Thriller", "Thriller", "Триллер", "惊悚", "Thriller", "スリラー", "스릴러", "Gerilim", "إثارة", "थ्रिलर", "Pengabdi", "Thriller", "Thriller", "Giật gân", "ระทึกขวัญ", lang)
            genre.equals("Aventura", ignoreCase = true) -> get("Adventure", "Aventura", "Aventure", "Abenteuer", "Avventura", "Приключения", "冒险", "Dobrodružný", "冒険", "모험", "Macera", "مغامرة", "एडवेंचर", "Petualangan", "Avontuur", "Przygodowy", "Phiêu lưu", "การผจญภัย", lang)
            genre.equals("Animación", ignoreCase = true) -> get("Animation", "Animação", "Animation", "Animation", "Animazione", "Анимация", "动画", "Animovaný", "アニメーション", "애니메이션", "Animasyon", "رسوم متحركة", "एनिमेशन", "Animasi", "Animatie", "Animacja", "Hoạt hình", "แอนิเมชัน", lang)
            genre.equals("Fantasía", ignoreCase = true) -> get("Fantasy", "Fantasia", "Fantastique", "Fantasy", "Fantasy", "Фэнтези", "奇幻", "Fantazie", "ファンタジー", "판타지", "Fantazi", "خيال", "फंतासी", "Fantasi", "Fantasie", "Fantastyka", "Kỳ ảo", "แฟนตาซี", lang)
            genre.equals("Romance", ignoreCase = true) -> get("Romance", "Romance", "Romance", "Romantik", "Romantico", "Мелодрама", "浪漫", "Romantický", "ロマンス", "ロマンス", "Romantik", "رومانسية", "रोमांस", "Romantis", "Romantiek", "Romans", "Lãng mạn", "โรแมนติก", lang)
            genre.equals("Crimen", ignoreCase = true) -> get("Crime", "Crime", "Crime", "Krimi", "Crime", "Криминал", "犯罪", "Krimi", "犯罪", "범죄", "Suç", "جريمة", "अपराध", "Kejahatan", "Misdaad", "Kryminał", "Tội phạm", "อาชญากรรม", lang)
            genre.equals("Misterio", ignoreCase = true) -> get("Mystery", "Mistério", "Mystère", "Mystery", "Mistero", "Детектив", "悬疑", "Mysteriózní", "ミステリー", "미스터리", "Gizem", "غموض", "रहस्य", "Misteri", "Mysterie", "Tajemnica", "Bí ẩn", "ปริศนา", lang)
            else -> genre
        }
    }

    private fun get(
        en: String, pt: String, fr: String, de: String, it: String,
        ru: String, zh: String, cs: String, ja: String, ko: String,
        tr: String, ar: String, hi: String, id: String, nl: String,
        pl: String, vi: String, th: String, lang: String
    ): String {
        return when (lang) {
            "en" -> en
            "pt" -> pt
            "fr" -> fr
            "de" -> de
            "it" -> it
            "ru" -> ru
            "zh" -> zh
            "cs" -> cs
            "ja" -> ja
            "ko" -> ko
            "tr" -> tr
            "ar" -> ar
            "hi" -> hi
            "id" -> id
            "nl" -> nl
            "pl" -> pl
            "vi" -> vi
            "th" -> th
            else -> en
        }
    }
}