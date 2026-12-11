# STORM SNES 1.3.0

## Русский (RU)
- **Единые оверлеи, 3D-анимации и 8-осевой аркадный рычаг:** обновлена анимация утапливания крестовины во всех эмуляторах, добавлен анимированный 8-осевой рычаг для аркадных платформ, горячие клавиши скрываются по умолчанию в аккуратную 2-рядную панель с быстрой заменой и переменой местами стика и крестовины.
- **Стабильный Vulkan 1.0 и поворот экрана:** устранен ложный откат Vulkan на OpenGL при повороте в ландшафтный режим и добавлены безопасные фоллбэки Vulkan 1.0 для старых устройств.
- **Ядро, производительность и исправления:** добавлен 8-осевой аркадный рычаг и полные английские названия для Nintendo Super System, а также исправление Vulkan 1.0 при повороте экрана.

## English (EN)
- **Unified Overlays, 3D Press Animations & 8-Way Arcade Lever:** upgraded inward-depress D-Pad animations across all emulators, added an animated 8-way arcade lever for arcade systems, and unified hotkeys into a hidden-by-default 2-row drawer with 1-tap D-Pad/Stick toggle and position swap.
- **Stable Vulkan 1.0 & Landscape Rotation:** eliminated false Vulkan-to-OpenGL fallbacks during landscape rotation and added safe Vulkan 1.0 fallbacks for older devices.
- **Core, Performance & Fixes:** added animated 8-way arcade lever and full English titles for Nintendo Super System, plus fixed Vulkan 1.0 landscape rotation fallback.

## Español (ES)
- **STORM SNES 1.3.0:** Animaciones unificadas de cruceta hundida, palanca arcade de 8 direcciones, panel desplegable de 2 filas para teclas rapidas con intercambio de cruceta y stick, correccion de Vulkan 1.0 en horizontal y mejoras de rendimiento y estabilidad.

## Français (FR)
- **STORM SNES 1.3.0:** Animations unifiees de croix directionnelle, levier arcade 8 directions, tiroir de raccourcis sur 2 lignes masque par defaut avec permutation croix/stick, correctif Vulkan 1.0 en mode paysage et optimisations de performances.

## Deutsch (DE)
- **STORM SNES 1.3.0:** Einheitliche 3D-Steuerkreuz-Animationen, animierter 8-Wege-Arcade-Hebel, standardmaessig ausgeblendete 2-zeilige Hotkey-Leiste mit D-Pad/Stick-Tausch, Vulkan-1.0-Querformat-Fix sowie Leistungs- und Stabilitaetsverbesserungen.

## Italiano (IT)
- **STORM SNES 1.3.0:** Animazioni unificate del D-Pad, leva arcade a 8 direzioni, pannello tasti rapidi su 2 righe nascosto di default con scambio D-Pad/Stick, correzione Vulkan 1.0 in orizzontale e miglioramenti di prestazioni e stabilita.

## Português (PT-BR)
- **STORM SNES 1.3.0:** Animacoes unificadas do D-Pad, alavanca arcade de 8 direcoes, painel recolhivel de atalhos em 2 linhas com troca de posicao D-Pad/Stick, correcao do Vulkan 1.0 no modo paisagem e melhorias de desempenho e estabilidade.

## Bahasa Indonesia (ID)
- **STORM SNES 1.3.0:** Animasi D-Pad terpadu, tuas arkade 8 arah, panel tombol pintas 2 baris tersembunyi secara default dengan penukaran posisi D-Pad/Stick, perbaikan Vulkan 1.0 mode lanskap, serta peningkatan performa dan stabilitas.

## 日本語 (JA)
- **STORM SNES 1.3.0:** 全エミュレータ共通の十字キー押し込みアニメーション、8方向アーケードレバー、標準非表示の2段ホットキーパネル(十字キー/スティック切替・位置入替対応)、横画面Vulkan 1.0修正、パフォーマンスと安定性の向上を実施しました。

## 한국어 (KO)
- **STORM SNES 1.3.0:** 통합 십자키 눌림 애니메이션, 8방향 아케이드 레버, 기본 숨김 2줄 단축키 패널(십자키/스틱 전환 및 위치 교환 지원), 가로 화면 Vulkan 1.0 수정 및 성능/안정성 개선을 적용했습니다.

## 简体中文 (ZH-Hans)
- **STORM SNES 1.3.0:** 统一十字键下沉按压动画与8方向街机摇杆，新增默认隐藏的双行快捷键抽屉(支持十字键与摇杆切换及位置互换)，修复横屏 Vulkan 1.0 回退问题并全面优化核心性能与稳定性。

## हिन्दी (HI)
- **STORM SNES 1.3.0:** एकीकृत D-Pad एनिमेशन, 8-दिशा आर्केड लीवर, डिफॉल्ट रूप से छिपा हुआ 2-पंक्ति हॉटकी पैनल (D-Pad/स्टिक स्विच और स्थान अदला-बदली सहित), लैंडस्केप Vulkan 1.0 सुधार तथा प्रदर्शन और स्थिरता अनुकूलन शामिल हैं।

---

# STORM SNES 1.2.0

## Русский (RU)
- **Vulkan 1.0 и поддержка драйвера MaliSX2 0.7.0:** снижено минимальное требование Vulkan с 1.1 до 1.0 для старых устройств и внедрена полная поддержка драйвера `bmdhacks/malisx2` 0.7.0 (включая GPU Mali 5-го поколения и Android 9+).
- **Гибкая настройка управления и оверлеев:** расширены настройки оверлея (иконки, цветовые акценты, стили стиков и кнопок) и исправлено срабатывание анимации левого стика при нажатии на крестовину.
- **Оптимизация и исправления платформы:** исправлено автоизвлечение BIOS `BS-X.bin` (Satellaview) и `STBIOS.bin` (Sufami Turbo), фильтр `MSU-1` теперь показывает только совместимые MSU-1 игры, добавлено извлечение образов Nintendo Super System из ZIP.

## English (EN)
- **Vulkan 1.0 & MaliSX2 0.7.0 Driver Support:** lowered minimum Vulkan requirement from 1.1 to 1.0 for older devices and integrated full `bmdhacks/malisx2` 0.7.0 driver support (including 5th-gen Mali GPUs and Android 9+).
- **Flexible Controls & Overlay Customization:** expanded touch overlay customization (icons, accent colors, stick and button styles) and fixed D-Pad presses triggering left stick animation.
- **Platform Optimizations & Fixes:** fixed automatic `BS-X.bin` (Satellaview) and `STBIOS.bin` (Sufami Turbo) BIOS seeding, isolated `MSU-1` filter to MSU-1 titles only, and added Nintendo Super System ZIP ROM extraction.

## Español (ES)
- **STORM SNES 1.2.0:** Soporte completo de Vulkan 1.0 y controlador `bmdhacks/malisx2` 0.7.0, personalizacion flexible de controles y superposiciones, ademas de mejoras de rendimiento y estabilidad de plataforma.

## Français (FR)
- **STORM SNES 1.2.0:** Prise en charge de Vulkan 1.0 et du pilote `bmdhacks/malisx2` 0.7.0, personnalisation avancee des commandes tactiles, ainsi que des optimisations de performances et correctifs de plateforme.

## Deutsch (DE)
- **STORM SNES 1.2.0:** Volle Vulkan-1.0-Unterstuetzung und `bmdhacks/malisx2` 0.7.0 Treiberintegration, flexible Overlay- und Steuerungsanpassung sowie Plattform-Optimierungen und Fehlerbehebungen.

## Italiano (IT)
- **STORM SNES 1.2.0:** Supporto completo Vulkan 1.0 e driver `bmdhacks/malisx2` 0.7.0, personalizzazione avanzata dei controlli e degli overlay, insieme a miglioramenti di prestazioni e stabilita.

## Português (PT-BR)
- **STORM SNES 1.2.0:** Suporte a Vulkan 1.0 e driver `bmdhacks/malisx2` 0.7.0, personalizacao flexivel de controles e overlays, alem de otimizacoes de desempenho e correcoes de plataforma.

## Bahasa Indonesia (ID)
- **STORM SNES 1.2.0:** Dukungan penuh Vulkan 1.0 dan driver `bmdhacks/malisx2` 0.7.0, kustomisasi kontrol dan overlay yang fleksibel, serta optimasi performa dan perbaikan platform.

## 日本語 (JA)
- **STORM SNES 1.2.0:** Vulkan 1.0対応および `bmdhacks/malisx2` 0.7.0 ドライバー統合、柔軟なオーバーレイ・操作カスタマイズ、プラットフォーム最適化と不具合修正を実施しました。

## 한국어 (KO)
- **STORM SNES 1.2.0:** Vulkan 1.0 지원 및 `bmdhacks/malisx2` 0.7.0 드라이버 통합, 유연한 오버레이 및 컨트롤 사용자 지정, 플랫폼 성능 최적화와 오류 수정을 적용했습니다.

## 简体中文 (ZH-Hans)
- **STORM SNES 1.2.0:** 完整支持 Vulkan 1.0 与 `bmdhacks/malisx2` 0.7.0 驱动，新增灵活的触控覆盖层与按键定制，并进行平台性能优化与问题修复。

## हिन्दी (HI)
- **STORM SNES 1.2.0:** Vulkan 1.0 और `bmdhacks/malisx2` 0.7.0 ड्राइवर समर्थन, लचीला कंट्रोल व ओवरले कस्टमाइजेशन, तथा प्लेटफॉर्म प्रदर्शन अनुकूलन और बग सुधार शामिल किए गए हैं।

---

# STORM SNES 1.1.1

## Русский (RU)
- **STORM GAMES WORLD (вкладка «Все» по умолчанию):** фильтр «Все» теперь всегда отображается первым и открывается по умолчанию на Android и Windows.
- **Обложки игр для всех 6 платформ:** подключены индексы обложек Nintendo Satellaview и Bandai Sufami Turbo, исправлено сопоставление для MSU-1 и Nintendo Super System, добавлен онлайн-поиск в Libretro Thumbnails и резервная загрузка обложек из STORM GAMES WORLD (включая сохранение валидных обложек SGW на Windows при несовпадении региона).
- **Автораспаковка BIOS на Windows:** встроенные файлы BIOS и сопроцессоров (`BS-X.bin`, `STBIOS.bin`, DSP1-4, CX4, ST010/011/018, SGB1/2) автоматически копируются в рабочую папку `bios` при запуске с автоподключением путей.
- **Единый интерфейс и бейджи:** компактный бейдж `RA` вместо длинного `RetroAchievements` на карточках Android и Windows, очистка упоминаний `SkyEmu LCD` на `STORM LCD` и унифицированные заголовки галереи шейдеров.

## English (EN)
- **STORM GAMES WORLD ("All" Tab First & Default):** the "All" filter chip is now always first and selected by default on both Android and Windows.
- **Complete BoxArt Coverage Across All 6 Platforms:** wired Satellaview and Sufami Turbo boxart indexes, clean `MSU-1` and `NSS` mapping, online Libretro Thumbnails fallback when local indexes miss, Android SGW `coverUrl` final fallback for local ROMs, and Windows SGW `coverUrl` fallback retention even when region tags differ.
- **Windows Embedded BIOS Auto-Setup:** bundled BIOS and expansion chip ROMs (`BS-X.bin`, `STBIOS.bin`, DSP1-4, CX4, ST010/011/018, SGB1/2) automatically extract to the runtime `bios` directory on startup and auto-wire empty BIOS paths.
- **UI Unification & Compact RA Badge:** replaced verbose `RetroAchievements` card badges with compact `RA` badges across Android and Windows, replaced `SkyEmu LCD` references with `STORM LCD`, and unified Shader & Filter Gallery section labels.

## Español (ES)
- **STORM SNES 1.1.1:** Filtro "Todos" primero y predeterminado en STORM GAMES WORLD, soporte completo de portadas para Satellaview, Sufami Turbo, MSU-1 y NSS con respaldo online de Libretro y SGW, extraccion automatica de BIOS integrados en Windows, insignia compacta `RA` y etiquetas unificadas de `STORM LCD` y galeria de shaders.

## Français (FR)
- **STORM SNES 1.1.1:** Filtre "Tout" en premiere position et selectionne par defaut dans STORM GAMES WORLD, jaquettes completes pour Satellaview, Sufami Turbo, MSU-1 et NSS avec repli en ligne Libretro et SGW, extraction automatique des BIOS integres sous Windows, badge compact `RA` et libelles unifies `STORM LCD` et galerie de shaders.

## Deutsch (DE)
- **STORM SNES 1.1.1:** Filter "Alle" immer zuerst und standardmaessig aktiv in STORM GAMES WORLD, vollstaendige Cover-Unterstuetzung fuer Satellaview, Sufami Turbo, MSU-1 und NSS mit Online-Libretro- und SGW-Fallback, automatische BIOS-Einrichtung unter Windows, kompaktes `RA`-Abzeichen sowie bereinigte `STORM LCD`- und Shader-Galerie-Titel.

## Italiano (IT)
- **STORM SNES 1.1.1:** Filtro "Tutti" sempre primo e predefinito in STORM GAMES WORLD, supporto completo copertine per Satellaview, Sufami Turbo, MSU-1 e NSS con fallback online Libretro e SGW, estrazione automatica dei BIOS integrati su Windows, badge compatto `RA` ed etichette unificate `STORM LCD` e galleria shader.

## Português (PT-BR)
- **STORM SNES 1.1.1:** Filtro "Todos" sempre em primeiro e padrao no STORM GAMES WORLD, suporte completo de capas para Satellaview, Sufami Turbo, MSU-1 e NSS com fallback online Libretro e SGW, extracao automatica de BIOS embutidos no Windows, selo compacto `RA` e rotulos unificados de `STORM LCD` e galeria de shaders.

## Bahasa Indonesia (ID)
- **STORM SNES 1.1.1:** Filter "Semua" selalu pertama dan default di STORM GAMES WORLD, dukungan sampul lengkap untuk Satellaview, Sufami Turbo, MSU-1, dan NSS dengan fallback online Libretro & SGW, ekstraksi BIOS otomatis di Windows, lencana ringkas `RA`, serta label terpadu `STORM LCD` dan galeri shader.

## 日本語 (JA)
- **STORM SNES 1.1.1:** STORM GAMES WORLDで「すべて」タブを常に先頭かつデフォルト表示に統一し、Satellaview / Sufami Turbo / MSU-1 / NSSのボックスアート対応とLibretro・SGWオンラインフォールバックを追加。Windowsでの内蔵BIOS自動展開・自動設定、コンパクトな`RA`バッジ、`STORM LCD`表記およびシェーダーギャラリー見出しを統一しました。

## 한국어 (KO)
- **STORM SNES 1.1.1:** STORM GAMES WORLD에서 "전체" 필터를 항상 첫 번째 기본 탭으로 설정하고, Satellaview / Sufami Turbo / MSU-1 / NSS 커버 인덱스 및 Libretro·SGW 온라인 폴백을 추가했습니다. Windows 내장 BIOS 자동 추출 및 경로 연결, 간결한 `RA` 배지, `STORM LCD` 및 셰이더 갤러리 제목 통일을 적용했습니다.

## 简体中文 (ZH-Hans)
- **STORM SNES 1.1.1:** STORM GAMES WORLD 默认首选并置顶“全部”筛选标签，完善 Satellaview、Sufami Turbo、MSU-1 与 NSS 封面索引及 Libretro/SGW 在线回退机制；Windows 端新增内置 BIOS 启动自动解压与路径配置，统一精简 `RA` 徽章、`STORM LCD` 文本及着色器库标题。

## हिन्दी (HI)
- **STORM SNES 1.1.1:** STORM GAMES WORLD में "सभी" फ़िल्टर अब हमेशा पहला और डिफ़ॉल्ट है, Satellaview, Sufami Turbo, MSU-1 और NSS के लिए पूर्ण कवर इंडेक्स व ऑनलाइन Libretro/SGW फ़ॉलबैक जोड़ा गया है, Windows पर एम्बेडेड BIOS स्वतः एक्सट्रैक्ट व कॉन्फ़िगर होते हैं, और कॉम्पैक्ट `RA` बैज व एकीकृत `STORM LCD` व शेडर गैलरी शीर्षक लागू किए गए हैं।

---

# STORM SNES 1.1.0

## Русский (RU)
- **Кристально четкое изображение без размытия и сдвига цвета:** по умолчанию включен режим пиксельной резкости, сохранение оригинальной цветопередачи во всех шейдерах/бэкендах и 100% заполнение экрана по высоте в горизонтальной ориентации с сохранением исходных пропорций.
- **Студийные рамки и защита от конфликтов:** добавлены высокодетализированные безелы (альбомный и портретный режимы в стиле Mega Bezel / Duimon) и автоматическая взаимная блокировка конфликтующих опций (3D-скины и рамки, шейдеры и встроенные фильтры, FSR 3.1, соотношение сторон).
- **AMD FSR 3.1 (6 профилей):** добавлен полный 6-уровневый масштабатор AMD FSR 3.1 с режимом «Супер качество (80%)» по умолчанию.
- **STORM GAMES WORLD и платформы:** устранено дублирование карточек обновлений, добавлено мгновенное обновление статуса при установке, обновлении и удалении игр, возвращены полные названия платформ, связанные вкладки фильтров, а также встроенные BIOS-файлы и оптимизации STORM CORE / STORM COMPILER (AVX2/NEON + Lock-Free Triple Buffer).
- **Мультиплеер (4 режима):** полная поддержка локальной игры, локальной сети (LAN), игры через интернет по коду комнаты и режима «Локальный через интернет».

## English (EN)
- **Crisp Zero-Blur Video & Color Fidelity:** pixel-sharp default filtering, color-neutral swapchains/shaders, and full top-to-bottom height scaling in landscape while preserving original aspect ratio.
- **Studio Bezels & Setting Interlocks:** high-resolution landscape and portrait Mega Bezel / Duimon studio bezels plus automatic mutual exclusion for conflicting video/netplay options (including 3D Skin vs Bezel).
- **AMD FSR 3.1 (6 Tiers):** full 6-tier AMD FidelityFX FSR 3.1 pipeline defaulting to Super Quality (80%).
- **STORM GAMES WORLD, Platforms & Core Speed:** canonical update card deduplication, live install/update/delete status sync, full official platform names with linked tabs, embedded BIOS assets, and AVX2/NEON + lock-free Triple Buffer core optimizations.
- **4-Mode Multiplayer:** Local, LAN Discovery/TCP, Internet Room Code Relay, and Local-over-Internet tunneling.

## Español (ES)
- **STORM SNES 1.1.0:** Video nitido sin desenfoque ni alteracion de color, altura completa en horizontal con proporcion original, biseles HD en vertical y horizontal, AMD FSR 3.1 (Super Quality 80%), bloqueo automatico de ajustes conflictivos, BIOS integrados, mejoras AVX2/NEON y multijugador Local, LAN, Internet y Local por Internet.

## Français (FR)
- **STORM SNES 1.1.0:** Image nette sans flou ni derive de couleur, hauteur 100% en paysage avec ratio original, bordures HD portrait/paysage, AMD FSR 3.1 (Super Quality 80%), verrouillage mutuel des options conflictuelles, BIOS integres, optimisations AVX2/NEON et multijoueur Local, LAN, Internet et Local sur Internet.

## Deutsch (DE)
- **STORM SNES 1.1.0:** Gestochen scharfes Bild ohne Unschaerfe oder Farbverschiebung, volle Hoehe im Querformat bei Original-Seitenverhaeltnis, HD-Bezels im Hoch- und Querformat, AMD FSR 3.1 (Super Quality 80%), automatische Konfliktsperre, integrierte BIOS-Dateien, AVX2/NEON-Optimierungen und Mehrspieler (Lokal, LAN, Internet, Lokal ueber Internet).

## Italiano (IT)
- **STORM SNES 1.1.0:** Video nitido pixel-perfetto senza alterazioni di colore, schermo a tutta altezza in orizzontale con proporzioni originali, cornici HD verticali e orizzontali, AMD FSR 3.1 (Super Quality 80%), blocco automatico delle impostazioni in conflitto, BIOS integrati, ottimizzazioni AVX2/NEON e multigiocatore Locale, LAN, Internet e Locale via Internet.

## Português (PT-BR)
- **STORM SNES 1.1.0:** Imagem nitida sem desfoque ou desvio de cor, altura total na horizontal mantendo proporcao original, molduras HD em retrato e paisagem, AMD FSR 3.1 (Super Quality 80%), bloqueio mutuo de opcoes conflitantes, BIOS embutidos, otimizacoes AVX2/NEON e multiplayer Local, LAN, Internet e Local pela Internet.

## Bahasa Indonesia (ID)
- **STORM SNES 1.1.0:** Tampilan tajam tanpa blur atau pergeseran warna, tinggi layar penuh di lanskap dengan rasio asli, bezel HD potret & lanskap, AMD FSR 3.1 (Super Quality 80%), penguncian otomatis pengaturan bentrok, BIOS terintegrasi, optimasi AVX2/NEON, serta multipemain Lokal, LAN, Internet, dan Lokal via Internet.

## 日本語 (JA)
- **STORM SNES 1.1.0:** 滲み・色ずれゼロの鮮明映像、横向きフルハイト表示 (元アスペクト比維持)、縦横高精細スタジオベゼル、AMD FSR 3.1 (Super Quality 80%)、競合設定の相互ロック、BIOS内蔵、AVX2/NEON最適化、ローカル・LAN・インターネット・インターネット経由ローカルマルチプレイに対応しました。

## 한국어 (KO)
- **STORM SNES 1.1.0:** 흐림 및 색상 왜곡 없는 선명한 화질, 원본 비율 유지 가로 전체 높이, 가로/세로 고해상도 베젤, AMD FSR 3.1 (Super Quality 80%), 충돌 설정 상호 잠금, BIOS 내장, AVX2/NEON 최적화, 로컬/LAN/인터넷/인터넷 경유 로컬 멀티플레이를 지원합니다.

## 简体中文 (ZH-Hans)
- **STORM SNES 1.1.0:** 清晰无模糊、无偏色画面输出，横屏全高保持原始比例，横竖屏高分辨率边框，AMD FSR 3.1（80% 超级质量），冲突设置自动互斥锁定，内置 BIOS，AVX2/NEON 性能优化，以及本地、局域网、互联网与互联网联机隧道多人模式。

## हिन्दी (HI)
- **STORM SNES 1.1.0:** बिना धुंधलापन व रंग बदलाव के स्पष्ट वीडियो, मूल अनुपात में पूर्ण ऊंचाई लैंडस्केप, पोर्ट्रेट/लैंडस्केप HD बेज़ेल, AMD FSR 3.1 (Super Quality 80%), परस्पर विरोधी सेटिंग लॉक, एम्बेडेड BIOS, AVX2/NEON सुधार और लोकल, LAN, इंटरनेट व इंटरनेट-द्वारा-लोकल मल्टीप्लेयर।

---

# STORM SNES 1.0.2

## Русский (RU)
- **Плавное управление при подключении геймпада:** добавлена плавная анимация скрытия виртуального оверлея с сохранением панели горячих клавиш.

## English (EN)
- **Smooth Gamepad Overlay:** added smooth fade transition when physical controllers connect/disconnect while keeping hotkeys visible.

## Español (ES)
- **STORM SNES 1.0.2:** Actualizacion de estabilidad, ocultacion suave de controles con gamepad y escalado de resolucion real.

## Français (FR)
- **STORM SNES 1.0.2:** Mise a jour de stabilite, masquage fluide de l'overlay avec manette et mise a l'echelle de resolution.

## Deutsch (DE)
- **STORM SNES 1.0.2:** Stabilitaetsupdate mit sanftem Controller-Overlay-Fade und echter Aufloesungsskalierung.

## Italiano (IT)
- **STORM SNES 1.0.2:** Aggiornamento stabilita con dissolvenza fluida dell'overlay con gamepad e scaling reale della risoluzione.

## Português (PT)
- **STORM SNES 1.0.2:** Atualizacao de estabilidade com ocultacao suave do overlay com controle e escala de resolucao real.

## Bahasa Indonesia (ID)
- **STORM SNES 1.0.2:** Pembaruan stabilitas dengan transisi sembunyi kontrol halus saat gamepad terhubung dan skala resolusi penuh.

## 日本語 (JA)
- **STORM SNES 1.0.2:** 映像描画の安定化、ゲームパッド接続時のオーバーレイ滑らかフェード、解像度スケーリング動作を改善しました。

## 한국어 (KO)
- **STORM SNES 1.0.2:** 영상 갱신 안정화, 게임패드 연결 시 오버레이 부드러운 페이드 및 해상도 스케일링 동작을 개선했습니다.

## 简体中文 (ZH)
- **STORM SNES 1.0.2:** 修复画面刷新与渲染问题，新增手柄连接平滑淡出并完善全平台分辨率缩放功能。

## हिन्दी (HI)
- **STORM SNES 1.0.2:** वीडियो रेंडरिंग स्थिरता, गेमपैड कनेक्ट होने पर स्मूद ओवरले फेड और पूर्ण रिज़ॉल्यूशन स्केलिंग में सुधार।
# STORM SNES 1.0.1

## Русский (RU)
- **Обложки STORM GAMES WORLD и полные названия платформ:** добавлен полный индекс Libretro Boxarts (Shadowrun и вся библиотека SNES), исправлены ID платформ (197, 198, 583, 584, 522) и заменены фильтры и сводки на полные официальные названия (Super Nintendo Entertainment System, Nintendo Super Famicom, Nintendo Satellaview, Bandai Sufami Turbo, Nintendo Super System, SNES MSU-1).
- **Поворот экрана и размер кнопок:** исправлен вьюпорт Vulkan/GLES при смене ориентации, перенесена генерация 3D-скинов/безелов в фоновый поток и увеличены кнопки X/Y/A/B и крестовина в горизонтальном режиме.

## English (EN)
- **STORM GAMES WORLD Covers & Full Platform Names:** bundled complete Libretro boxart index (fixing Shadowrun and missing titles), fixed canonical platform IDs (197, 198, 583, 584, 522), and updated all filters and summaries to full official names (Super Nintendo Entertainment System, Nintendo Super Famicom, Nintendo Satellaview, Bandai Sufami Turbo, Nintendo Super System, SNES MSU-1).
- **Rotation Viewport & Ergonomics:** fixed Vulkan/GLES orientation viewport sync, offloaded skin/bezel rendering off the UI thread, and enlarged X/Y/A/B diamond buttons and landscape D-Pad.

## Español (ES)
- **STORM SNES 1.0.1:** Actualizacion de rendimiento, portadas de STORM GAMES WORLD, rotacion de pantalla, botones comodos y nombres completos de plataformas.

## Français (FR)
- **STORM SNES 1.0.1:** Mise a jour des performances, jaquettes STORM GAMES WORLD, rotation de l'ecran, boutons tactiles agrandis et noms complets des plateformes.

## Deutsch (DE)
- **STORM SNES 1.0.1:** Leistungsverbesserungen, STORM GAMES WORLD Cover, stabiler Bildschirm-Drehungs-Viewport, groessere Tasten und vollstaendige Plattformnamen.

## Italiano (IT)
- **STORM SNES 1.0.1:** Miglioramenti delle prestazioni, copertine STORM GAMES WORLD, rotazione schermo stabile, tasti piu comodi e nomi completi delle piattaforme.

## Português (PT)
- **STORM SNES 1.0.1:** Melhorias de desempenho, capas STORM GAMES WORLD, rotacao de tela estavel, botoes maiores e nomes completos das plataformas.

## Bahasa Indonesia (ID)
- **STORM SNES 1.0.1:** Pembaruan performa, sampul STORM GAMES WORLD, rotasi layar stabil, ukuran tombol nyaman, dan nama platform lengkap.

## 日本語 (JA)
- **STORM SNES 1.0.1:** パフォーマンス改善、STORM GAMES WORLDカバー表示修正、画面回転時のビューポート安定化、ボタンサイズ最適化、プラットフォーム正式名称統一。

## 한국어 (KO)
- **STORM SNES 1.0.1:** 성능 최적화, STORM GAMES WORLD 커버 표시 수정, 화면 회전 뷰포트 안정화, 버튼 크기 개선 및 정식 플랫폼 명칭 적용.

## 简体中文 (ZH)
- **STORM SNES 1.0.1:** 性能优化、STORM GAMES WORLD封面加载修复、横竖屏旋转视口同步修复、触控按键尺寸优化以及完整平台名称统一。

## हिन्दी (HI)
- **STORM SNES 1.0.1:** प्रदर्शन सुधार, STORM GAMES WORLD कवर लोडिंग, स्क्रीन रोटेशन व्यूपोर्ट फिक्स, बड़े टच बटन और पूर्ण प्लेटफ़ॉर्म नाम।
# STORM SNES 1.0.0

## Русский (RU)
- **Первый релиз STORM SNES 1.0.0 для Android и Windows x64:** единое нативное ядро STORM CORE с поддержкой всех 6 систем семейства: Super Nintendo (SNES), Super Famicom, Satellaview (BS-X), Bandai Sufami Turbo, Nintendo Super System (NSS) и MSU-1 Enhanced.
- **Спецчипы и расширенное железо:** полная поддержка SuperFX (разгон 100-800%), SA-1, CX4, S-DD1, SPC7110, DSP1-4, OBC1, MSU-1 CD-аудио, двойного слота Sufami Turbo и трансляции BS-X.
- **5-профильный STORM COMPILER:** режимы Auto, Compatibility, Balanced, Performance и Ultra с управлением снижением замедлений, Hi-Res 512px сглаживанием и Run-Ahead.
- **60 уникальных 3D-корпусов и оверлеи:** по 10 аутентичных 3D-скинов для каждой из 6 платформ на Android и Windows, безрамочные безелы и сенсорная раскладка A/B/X/Y + L/R + NSS Coin/1P без перекрытий.
- **RetroAchievements, шейдеры и читы:** полная интеграция RetroAchievements, шейдеры librashader / SkSL, Pro Action Replay / Game Genie, поиск в WRAM/SRAM и полная локализация на 12 языков.

## English (EN)
- **Initial STORM SNES 1.0.0 release for Android and Windows x64:** unified native STORM CORE supporting all 6 SNES-family systems: Super Nintendo (SNES), Super Famicom, Satellaview (BS-X), Bandai Sufami Turbo, Nintendo Super System (NSS), and MSU-1 Enhanced.
- **Co-Processors & Add-ons:** full support for SuperFX (100-800% overclock), SA-1, CX4, S-DD1, SPC7110, DSP1-4, OBC1, MSU-1 CD audio streaming, Sufami Turbo dual-slot linking, and BS-X Satellaview.
- **5-Profile STORM COMPILER:** Auto, Compatibility, Balanced, Performance, and Ultra profiles controlling slowdown reduction, 512px Hi-Res blending, audio interpolation, and Run-Ahead frames.
- **60 Unique 3D Console Skins & Overlays:** 10 hardware skins per platform across all 6 platforms on Android and Windows, plus non-overlapping A/B/X/Y diamond, L/R shoulders, and NSS arcade touch overlays.
- **RetroAchievements, Shaders & Cheats:** RetroAchievements Softcore/Hardcore support, librashader / SkSL CRT & FSR filters, PAR/Game Genie cheats, WRAM/SRAM search, and 12-language localization.

## Español (ES)
- **Lanzamiento inicial de STORM SNES 1.0.0 para Android y Windows x64:** motor nativo unificado STORM CORE compatible con las 6 plataformas: SNES, Super Famicom, Satellaview (BS-X), Sufami Turbo, Nintendo Super System (NSS) y MSU-1 Enhanced.
- **Coprocesadores y extras:** compatibilidad completa con SuperFX (100-800%), SA-1, CX4, S-DD1, SPC7110, DSP1-4, OBC1 y audio CD MSU-1.
- **STORM COMPILER de 5 perfiles y 60 carcasas 3D:** modos Auto a Ultra, 10 aspectos 3D exclusivos por cada plataforma, superposiciones A/B/X/Y sin solapamientos, RetroAchievements y 12 idiomas.

## Français (FR)
- **Lancement initial de STORM SNES 1.0.0 pour Android et Windows x64 :** moteur natif unifié STORM CORE pour les 6 plateformes : SNES, Super Famicom, Satellaview (BS-X), Sufami Turbo, Nintendo Super System (NSS) et MSU-1 Enhanced.
- **Coprocesseurs et extensions :** prise en charge complète de SuperFX (100-800%), SA-1, CX4, S-DD1, SPC7110, DSP1-4, OBC1 et audio CD MSU-1.
- **STORM COMPILER 5 profils et 60 coques 3D :** profils Auto à Ultra, 10 thèmes 3D uniques par console, contrôles A/B/X/Y sans chevauchement, RetroAchievements et 12 langues.

## Deutsch (DE)
- **Erstveroeffentlichung STORM SNES 1.0.0 fuer Android und Windows x64:** einheitlicher nativer STORM CORE fuer alle 6 Plattformen: SNES, Super Famicom, Satellaview (BS-X), Sufami Turbo, Nintendo Super System (NSS) und MSU-1 Enhanced.
- **Spezialchips & Erweiterungen:** volle Unterstuetzung fuer SuperFX (100-800%), SA-1, CX4, S-DD1, SPC7110, DSP1-4, OBC1 und MSU-1 CD-Audio.
- **5-Profil STORM COMPILER & 60 3D-Gehaeuse:** Auto bis Ultra Profile, 10 einzigartige 3D-Skins pro Plattform, ueberlappungsfreie A/B/X/Y-Overlays, RetroAchievements und 12 Sprachen.

## Italiano (IT)
- **Prima release STORM SNES 1.0.0 per Android e Windows x64:** core nativo unificato STORM CORE per tutte le 6 piattaforme: SNES, Super Famicom, Satellaview (BS-X), Sufami Turbo, Nintendo Super System (NSS) e MSU-1 Enhanced.
- **Coprocessori ed espansioni:** supporto completo per SuperFX (100-800%), SA-1, CX4, S-DD1, SPC7110, DSP1-4, OBC1 e audio CD MSU-1.
- **STORM COMPILER a 5 profili e 60 scocche 3D:** da Auto a Ultra, 10 skin 3D uniche per piattaforma, overlay A/B/X/Y senza sovrapposizioni, RetroAchievements e 12 lingue.

## Português (PT)
- **Lançamento inicial STORM SNES 1.0.0 para Android e Windows x64:** núcleo nativo unificado STORM CORE com suporte às 6 plataformas: SNES, Super Famicom, Satellaview (BS-X), Sufami Turbo, Nintendo Super System (NSS) e MSU-1 Enhanced.
- **Coprocessadores e extras:** suporte completo a SuperFX (100-800%), SA-1, CX4, S-DD1, SPC7110, DSP1-4, OBC1 e áudio CD MSU-1.
- **STORM COMPILER de 5 perfis e 60 skins 3D:** perfis Auto a Ultra, 10 skins 3D por console, controles A/B/X/Y sem sobreposição, RetroAchievements e 12 idiomas.

## Bahasa Indonesia (ID)
- **Rilis perdana STORM SNES 1.0.0 untuk Android dan Windows x64:** inti native STORM CORE terpadu untuk seluruh 6 sistem: SNES, Super Famicom, Satellaview (BS-X), Sufami Turbo, Nintendo Super System (NSS), dan MSU-1 Enhanced.
- **Ko-prosesor & Ekstensi:** dukungan penuh SuperFX (100-800%), SA-1, CX4, S-DD1, SPC7110, DSP1-4, OBC1, serta audio CD MSU-1.
- **STORM COMPILER 5 Profil & 60 Skin 3D:** mode Auto hingga Ultra, 10 cangkang 3D unik per platform, tata letak A/B/X/Y bebas tumpang tindih, RetroAchievements, dan 12 bahasa.

## 日本語 (JA)
- **Android / Windows x64 向け STORM SNES 1.0.0 初回リリース:** スーパーファミコン (SFC)、SNES、サテラビュー (BS-X)、スーファミターボ、Nintendo Super System (NSS)、MSU-1 Enhanced の全6プラットフォームに単一ネイティブコア STORM CORE で対応しました。
- **特殊チップ対応:** SuperFX (100-800% オーバークロック)、SA-1、CX4、S-DD1、SPC7110、DSP1-4、OBC1、MSU-1 CD オーディオを完全サポート。
- **5段階 STORM COMPILER と 60種の 3D 本体スキン:** Auto から Ultra まで5プロファイル、各機種10種類の 3D シェル、重なりゼロの A/B/X/Y + L/R レイアウト、RetroAchievements、12言語ローカライズを搭載しました。

## 한국어 (KO)
- **Android 및 Windows x64용 STORM SNES 1.0.0 최초 출시:** SNES, 슈퍼 패미컴, 사텔라뷰 (BS-X), 수파미 터보, 닌텐도 슈퍼 시스템 (NSS), MSU-1 Enhanced 등 6개 플랫폼을 단일 네이티브 STORM CORE로 지원합니다.
- **특수 칩 및 확장 기능:** SuperFX (100-800% 오버클럭), SA-1, CX4, S-DD1, SPC7110, DSP1-4, OBC1 및 MSU-1 CD 오디오를 완벽하게 지원합니다.
- **5단계 STORM COMPILER 및 60종의 3D 콘솔 스킨:** 플랫폼별 10개 3D 스킨, 겹침 없는 A/B/X/Y + L/R 오버레이, RetroAchievements 및 12개 언어를 제공합니다.

## 简体中文 (ZH)
- **Android 与 Windows x64 版 STORM SNES 1.0.0 首发:** 统一原生内核 STORM CORE 全面支持 SNES、Super Famicom、Satellaview (BS-X)、Sufami Turbo、Nintendo Super System (NSS) 与 MSU-1 Enhanced 六大平台。
- **特殊协处理器与扩展:** 完整支持 SuperFX (100-800% 超频)、SA-1、CX4、S-DD1、SPC7110、DSP1-4、OBC1 与 MSU-1 CD 音轨流媒体。
- **5 档 STORM COMPILER 与 60 款 3D 机身皮肤:** 每个平台提供 10 款独立 3D 外壳、无重叠的 A/B/X/Y + L/R 触控布局、RetroAchievements 成就系统与 12 国语言支持。

## हिन्दी (HI)
- **Android और Windows x64 के लिए STORM SNES 1.0.0 का पहला रिलीज़:** एकीकृत नेटिव कोर सभी 6 सिस्टम का समर्थन करता है: SNES, Super Famicom, Satellaview (BS-X), Sufami Turbo, Nintendo Super System (NSS), और MSU-1 Enhanced।
- **को-प्रोसेसर और विस्तार:** SuperFX (100-800% ओवरक्लॉक), SA-1, CX4, S-DD1, SPC7110, DSP1-4, OBC1, और MSU-1 सीडी ऑडियो का पूर्ण समर्थन।
- **5-प्रोफ़ाइल STORM COMPILER और 60 3D स्किन्स:** प्रत्येक प्लेटफ़ॉर्म के लिए 10 अद्वितीय 3D शेल, बिना ओवरलैप A/B/X/Y + L/R ओवरले, RetroAchievements और 12 भाषाएं शामिल हैं।
