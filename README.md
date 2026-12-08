<div align="center">

<img src="src/main/resources/assets/void_client/icon.png" alt="Void Client" width="128" height="128">

# Void Client

**Kumpulan fitur Survival & Hardcore lengkap untuk Minecraft Java 1.21.9 – 26.1.2 (Fabric) —
dengan dashboard modern, AI Auto Pilot, System Quest ala manhwa, Time Stop sinematik, dan banyak lagi.**

![Minecraft](https://img.shields.io/badge/Minecraft-1.21.9--26.1.2-62B47A?style=for-the-badge&logo=minecraft&logoColor=white)
![Fabric](https://img.shields.io/badge/Fabric_Loader-0.17.3%2B-DBD0B4?style=for-the-badge)
![Java](https://img.shields.io/badge/Java-21%2B-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Version](https://img.shields.io/badge/Versi-2.0.0-A855F7?style=for-the-badge)
![License](https://img.shields.io/badge/Lisensi-GPL--3.0-BD0000?style=for-the-badge&logo=gnu&logoColor=white)

*oleh **xVoid Axell***

</div>

---

## 📑 Daftar Isi

- [Sekilas](#-sekilas)
- [Persyaratan](#-persyaratan)
- [Instalasi](#-instalasi)
- [Kontrol & Command](#-kontrol--command)
- [Fitur](#-fitur)
  - [Dashboard](#-dashboard)
  - [Protection](#️-protection)
  - [Vein & Tree, Sneak Grow, Ore Plus+](#️-vein--tree-sneak-grow-ore-plus)
  - [Auto Pilot — AI Miner](#-auto-pilot--ai-miner)
  - [Weapons, Aim Assist & Auto Critical](#️-weapons-aim-assist--auto-critical)
  - [Gear & Magic](#-gear--magic)
  - [Navigasi](#-navigasi)
  - [System Quest](#-system-quest)
  - [Wheel of Adaptation](#️-wheel-of-adaptation)
  - [House Builder](#-house-builder)
  - [Void Backpack](#-void-backpack)
  - [Merchant Decree](#-merchant-decree)
- [Fitur dari Meteor Client](#️-fitur-dari-meteor-client)
  - [HUD (Meteor)](#-hud-meteor)
  - [Akun (Meteor)](#-akun-meteor)
  - [Baritone (opsional)](#-baritone-opsional)
- [Multiplayer & Izin](#-multiplayer--izin)
- [Build dari Source](#️-build-dari-source)
- [Migrasi dari Versi Lama](#-migrasi-dari-hardcore-tools--void-sovereign)
- [FAQ](#-faq)
- [Lisensi](#-lisensi)

---

## ✨ Sekilas

Void Client adalah mod Fabric "all-in-one" yang mengumpulkan puluhan fitur dalam **satu dashboard** (tombol `H`).
Semua fitur bisa dinyalakan atau dimatikan satu per satu, dan pengaturannya tersimpan per pemain di setiap world.

| | |
|---|---|
| 🖥️ **Dashboard modern** | GUI *frosted glass* dengan 21 tab, 5 tema warna, dan teks dua bahasa (Indonesia / English). |
| 🤖 **Auto Pilot** | AI yang menambang sendiri seperti pemain asli: mencari rute, bertarung, crafting, lalu menyimpan loot. |
| ⏳ **Time Stop & Return by Death** | Bekukan waktu dunia dengan animasi sinematik, atau putar balik dunia saat kamu mati. |
| 📜 **System Quest** | Hologram 3D ala manhwa: Hunter Rank, quest harian, Shadow Army (`« ARISE »`), dan Rune Skill. |
| 🏠 **House Builder** | Pratinjau dan bangun otomatis 308+ struktur, atau scan bangunanmu sendiri jadi blueprint. |
| 🎒 **Void Backpack** | Tas 270 slot (5 halaman) dengan Sort, Quick-Stack ke peti, dan penampung hasil tambang. |

> [!NOTE]
> Void Client dibuat untuk **singleplayer dan LAN bersama teman** — untuk seru-seruan, eksperimen, atau ngerjain teman.
> Banyak fiturnya (Immortal, Aimbot, Auto Pilot, Teleport, dll.) **termasuk cheat**. Jangan dipakai di server publik:
> melanggar aturan server dan bisa membuat akunmu di-ban.

---

## 📋 Persyaratan

| Komponen | Versi |
|---|---|
| Minecraft Java Edition | `1.21.9` – `1.21.11` atau `26.1` – `26.1.2` (pilih `.jar` yang sesuai, lihat tabel di bawah) |
| Java | `21` atau lebih baru (`25` untuk Minecraft `26.1.x`) |
| [Fabric Loader](https://fabricmc.net/use/installer/) | `0.17.3+` (`0.18.4+` untuk Minecraft `26.1.x`) |
| [Fabric API](https://modrinth.com/mod/fabric-api) | versi untuk Minecraft yang kamu pakai |

| Versi Minecraft | File Void Client | Fabric API (teruji) |
|---|---|---|
| `26.1` – `26.1.2` | `void-client-fabric-2.0.0+26.1.2.jar` | `0.155.4+26.1.2` |
| `1.21.11` | `void-client-fabric-2.0.0+1.21.11.jar` | `0.141.6+1.21.11` |
| `1.21.9` – `1.21.10` | `void-client-fabric-2.0.0+1.21.10.jar` | `0.138.4+1.21.10` |

> **Catatan 26.1.x:** di Minecraft 26.1 waktu dunia diatur oleh *world clock* di server, jadi saat **Return by Death**
> memutar balik waktu, langit di sisi client mengikuti server (tidak di-*rewind* sendiri seperti di 1.21.x).

---

## 📦 Instalasi

1. Install **Fabric Loader** untuk versi Minecraft kamu lewat [Fabric Installer](https://fabricmc.net/use/installer/).
2. Unduh **Fabric API** untuk versi Minecraft yang sama.
3. Ambil file `.jar` Void Client. Kamu bisa [build sendiri](#️-build-dari-source) atau mengunduhnya dari tab
   **Actions** di GitHub (artifact **Artifacts** dari build terbaru).
4. Salin `.jar` Void Client yang cocok dengan versi Minecraft-mu (lihat tabel [Persyaratan](#-persyaratan)) dan `fabric-api-*.jar` ke folder `.minecraft/mods/`.
   Pakai file yang **tidak** berakhiran `-sources.jar`.
5. Jalankan Minecraft dengan profil **Fabric**, masuk ke world, lalu tekan **`H`**.

---

## 🎮 Kontrol & Command

### Keybind

Semua tombol bisa diganti di **Options → Controls → Key Binds → Void Client**.

| Tombol | Fungsi |
|:---:|---|
| `H` | Buka **Dashboard** utama |
| `R` | Buka **Quick Radial Wheel** (tekan sekali, tidak perlu ditahan) |
| `B` | Buka **Void Backpack** |
| `G` | Toggle **Fullbright** |
| `V` | **Time Stop**: bekukan / jalankan lagi waktu dunia (nyalakan dulu toggle-nya di tab *Protection*) |
| `J` | Buka jendela hologram **System Quest** |
| `Z` | **`« ARISE »`**: ekstrak prajurit bayangan dari mob yang baru dikalahkan, atau panggil / simpan Shadow Army |
| `X` | Pakai **Rune Skill** aktif (*Bloodlust*, *Quicksilver Dash*, *Shadow Stealth*, *Ruler's Authority*) |

### Command

Command bisa dipakai di world **Survival maupun Hardcore tanpa menyalakan cheat** (izin level 0).

| Command | Fungsi |
|---|---|
| `/vc` · `/vc config` · `/vc:config` | Buka dashboard |
| `/vc back` | Kembali ke lokasi sebelum teleport terakhir |
| `/vc damage <angka> [speed]` | Atur damage (dan attack speed) item di tangan |
| `/vc damage reset` | Kembalikan damage item di tangan ke bawaan |
| `/vc gamemode <mode>` · `/vc gm <mode>` | Ganti gamemode: `survival`, `creative`, `adventure`, `spectator`, `hardcore` |
| `/gamemode hardcore` | Tambahan untuk command vanilla: pindah ke mode Hardcore |
| `/vc help` · `/vc commands` | Daftar command client (dari Meteor Client, lihat di bawah) |

**Command client** (port dari Meteor Client) juga diketik di bawah `/vc` dan dijalankan di sisi client, jadi ikut
muncul di saran (autocomplete) chat dan bisa dipakai di server mana pun — bahkan yang tidak memasang Void Client:
`bind`, `binds`, `commands`, `disconnect`, `dismount`, `drop`, `enchant`, `ender-chest`, `fake-player`, `fov`,
`friends`, `give`, `hclip`, `help`, `input`, `inventory`, `locate`, `macro`, `modules`, `name-history`, `nbt`,
`notebot`, `peek`, `profiles`, `reload`, `reset`, `rotation`, `save-map`, `say`, `server`, `settings`, `spectate`,
`swarm`, `toggle`, `vclip`, `wasp`, `waypoint`, serta `selfdamage` (`.damage` Meteor) dan `fake-gamemode` (`.gamemode`
Meteor) — dua nama terakhir diganti supaya tidak bentrok dengan `/vc damage` dan `/vc gamemode` milik Void.
Contoh: `/vc toggle kill-aura`, `/vc settings nametags` (membuka modul di dashboard), `/vc settings hud`,
`/vc toggle hud`, `/vc reset hud`, `/vc waypoint add Rumah`. `/vc help <command>` menampilkan penjelasan dan cara pakai
satu command, dan `/vc fov <angka>` ikut tersimpan di `options.txt` (nilai di luar 30–110 kembali ke bawaan saat game
dibuka ulang).
Link chat biasa berisi `/vc ...` (misalnya dari pesan server) tidak langsung dijalankan dan tidak dikirim ke server:
command-nya dimasukkan ke kotak chat dan baru jalan setelah kamu menekan Enter.

---

## 🧩 Fitur

Semua fitur di bagian ini adalah **fitur asli Void Client**. Modul yang diambil dari Meteor Client dicantumkan terpisah di
[Fitur dari Meteor Client](#️-fitur-dari-meteor-client).

### 🖥 Dashboard

- **Sidebar kategori** tanpa ikon: Search, Favorites, Combat, Player, Movement, Render, World, Misc. Fitur Void dan modul
  digabung per kategori; tiap modul punya toggle, favorit, bind, dan halaman settings. Tab **Info** merangkum semua fitur.
- **5 tema**: Crimson Obsidian, Witch's Amethyst, Cyber Emerald, Solar Gold, Arctic Sapphire.
- Teks dashboard tersedia dalam **Bahasa Indonesia & English**. Nama item dan keybind diterjemahkan ke 29 bahasa.
- **Quick Radial Wheel** (`R`): menu roda transparan berisi pintasan ke fitur utama.

### 🛡️ Protection

| Fitur | Keterangan |
|---|---|
| **Immortal** | Kebal semua damage, lapar selalu penuh, dan otomatis diselamatkan saat jatuh ke Void. |
| **Fullbright** | Terang penuh di gua dan Nether tanpa kabut (`G`). |
| **Auto-Totem** | Totem of Undying dipakai otomatis dari slot mana pun di tas saat terkena serangan mematikan. Ada **Auto-Refill** dan **Low-HP Panic Saver** dengan batas HP yang bisa diatur. |
| **Return by Death** | Mencegah mati permanen lalu memutar balik dunia (pemain, mob, blok) ke kondisi aman sampai **60 detik** sebelumnya. Durasi dan cooldown bisa diatur. |
| **Time Stop** | `V` membekukan waktu dunia dengan animasi sinematik: kamera mengorbit, karakter menjentikkan jari, lalu muncul gelombang kejut dan dunia jadi monokrom. Serangan ke mob yang membeku akan menumpuk, lalu meledak bersamaan saat waktu berjalan lagi. Animasi *resume* sama panjangnya, dan gerakan dikunci selama animasi berjalan. |

### ⛏️ Vein & Tree, Sneak Grow, Ore Plus+

- **Vein Miner & Tree Capitator**: tambang satu urat bijih atau tebang satu pohon sekaligus. Jumlah blok maksimal bisa diatur.
- **Auto-Collect**: hasil langsung masuk ke inventory. **Instant Smelt** melebur hasil tambang langsung. **Fast Leaf Decay** membuat daun cepat rontok.
- **Sneak Grow**: jongkok di dekat tanaman atau bibit untuk mempercepat tumbuhnya. Radius, kecepatan, *Instant Maturity*, dan partikel bisa diatur.
- **Ore Plus+**: lipatgandakan drop bijih mentah, dengan filter per jenis bijih.

### 🤖 Auto Pilot — AI Miner

Ada di dashboard → tab **Vein & Tree** → bagian **Auto Pilot**. AI ini mengendalikan karakter seperti pemain sungguhan,
lewat **keybind asli** (WASD, lompat, klik kiri/kanan, tombol 1–9, `E`) dan **kamera yang bergerak natural**.

<details>
<summary><b>🧭 Navigasi & menambang</b></summary>

- Mengetahui lokasi bijih di chunk yang sudah termuat, lalu mencari rute (A*): lewat gua bila ada, menggali bila perlu.
- Menghindari lava, air, dan lubang. Mencari rute dibagi beberapa tick dengan batas waktu supaya FPS tidak drop.
- Pilihan bijih: klik sekali = **ON**, klik lagi = **★ Prioritas**, klik lagi = **OFF**. Radius dan batas Y bisa diatur.
- Kamera bebas: F5 tetap jalan. Gerak kamera punya akselerasi dan pengereman (maks ±180°/detik) dan tidak berputar-putar.
- **Jalan mulus (`PathFollower`):** rute A* diikuti seperti pemain asli, tidak lagi blok per blok.
  - *String pulling*: AI berjalan lurus ke sel terjauh di rute yang bisa dicapai dengan garis lurus, jadi rute zig-zag jadi diagonal.
    Garis itu dicek untuk seluruh hitbox (0,6 × 0,6): ada lantai, ada ruang kepala, tidak ada lava. Sudut dinding tidak pernah terpotong.
  - A* memilih rute "tangga" di sepanjang garis lurus ke tujuan, bukan bentuk L.
  - Tombol WASD mengikuti arah dunia, jadi AI tetap berjalan saat kamera masih berbelok (tidak berhenti di setiap tikungan).
  - Mata melihat tanah ±3 blok di depan, ikut naik-turun di tanjakan. Tidak ada lagi lompatan pitch.
- **Kamera kurva-S:** saat berjalan dan menambang, percepatan kamera naik dan turun bertahap (*jerk-limited*, seperti gerakan tangan),
  tanpa overshoot. Saat combat, kamera tetap pakai profil responsif + feed-forward.
- **Menambang sisi yang terlihat:** AI memilih sisi bijih yang benar-benar terlihat (dicek dengan raycast), bukan sisi yang terdekat.
  Contohnya, bijih di bawah langkan tidak lagi "ditambang" lewat atasnya yang tertutup.
- **Pilihan target sadar biaya (`approachCost`):** skor = jarak horizontal + biaya naik/turun + waktu gali blok yang menghalangi
  garis lurus ke bijih (blok terbuka memberi diskon). Bijih terkubur yang dekat tidak lagi menang hanya karena jarak.
- **Selesaikan satu urat:** setiap bijih yang dikenal dalam radius 6 blok memberi bonus skor, jadi AI menghabiskan satu
  urat / deretan bijih dulu sebelum berpindah tempat.
- **Scan lengkap dulu:** target hanya dipilih setelah satu putaran penuh scanner — tidak lagi memilih dari setengah peta
  (dulu bijih terkubur kadang menang karena vein di sebelahnya belum ter-scan).
- **Berhenti saat sudah terjangkau:** kalau bijih terlihat lurus dari posisi kaki dan masih dalam jangkauan blok (~4 blok),
  AI membuangnya dari situ, bukan berjalan sampai menempel ke mukanya. Rute berhenti lebih awal = jalan lebih sedikit,
  dan bijih di dinding tidak perlu digali dulu hanya untuk berdiri di sebelahnya.
- **Strip-mine ke arah segar:** kalau tidak ada bijih dalam radius, arah gali dipilih dari tujuan yang paling jauh dari
  semua tujuan yang sudah dicoba; arah yang baru gagal dilewati. AI tidak menggali ulang koridor yang sama berulang kali.
- **Rantai menambang:** begitu satu bijih habis dan bijih berikutnya sudah dalam jangkauan, AI langsung membuang yang
  berikutnya tanpa singgah ke tempat jatuhnya drop. Satu sapuan mengambil semua drop saat cluster selesai.
- **Drop tidak tertinggal:** posisi tiap bijih yang ditambang dicatat (`dropSpots`). Kalau ada loot di luar kotak sapuan
  (mis. jatuh ke bawah saat menambang dinding), AI kembali ke situ lewat rute A* — tidak ada diamond yang hilang diam-diam.
- **Jalan ke drop tidak macet:** kalau jalan serakah ke item tidak maju selama 1 detik, AI membuat rute A* sungguhan
  ke item itu, bukan terus mendorong ke dinding sampai waktu habis.
- **Tidak mengejar drop ke lava:** item yang berada di sel lava dilewati — AI tidak mati demi satu rotten flesh.
- Klik mouse kamu sendiri diabaikan selama AI bermain. Matikan toggle untuk berhenti. AI otomatis pause saat kamu membuka menu.

</details>

<details>
<summary><b>🛡️ Keselamatan (safety)</b></summary>

- **Celup ke lava / terbakar:** sebelum fase lain (combat, perencanaan, menambang), AI mencari sel teraman terdekat
  (lantai padat + ruang kepala, tanpa lava atau api) lalu berenang/meloncat ke sana sambil terus menekan lompat.
  Dari kolam lava tertutup ia keluar dalam ~1,6 detik — sebelumnya AI terjebak di tempat sampai berhenti sambil
  terus terbakar.
- **Tenggelam:** kalau sisa udara < 5 detik, AI langsung berenang ke permukaan sambil mendongak — tidak menunggu
  rute atau target dulu.
- **Kebakaran di tanah:** menjauh ke sel aman terdekat; kalau ternyata sudah berdiri di tempat aman, tinggal menunggu
  api padam.
- **A* menilai bahaya di setiap langkah:** sel yang berdampingan dengan jurang ≥ 4 blok kena biaya tambahan
  (`EDGE_PENALTY`), jadi rute memilih menyusur satu blok lebih jauh dari tepi — jatuh karena terpukul balik
  tidak lagi jadi risiko yang "gratis". Lava/api sudah punya penilaian sendiri (`LAVA_NEAR_PENALTY`).
- Diuji di audit CI dengan dua kursus keselamatan (kolam lava tertutup + kolam air berudara 4 detik): keduanya
  berakhir `ESCAPED` di semua mode build. Self-test jalur di CI: sebelum penilaian bahaya rute menepi 22 langkah
  di tepi jurang, sesudahnya **0 langkah** (detour selebar satu blok).

</details>

<details>
<summary><b>🧱 Skill blok (otomatis)</b></summary>

Memakai blok sampah (cobble, dirt, netherrack, deepslate…). Satu stack selalu disimpan, tidak ikut dibuang.

- **Jembatan**: jongkok di tepi lalu memasang blok untuk menyeberangi lubang atau lava.
- **Towering**: terjebak di lubang atau di depan dinding 2+ blok → lompat sambil memasang blok di bawah kaki.
- **Ore tinggi**: menumpuk blok sampai bisa menjangkau bijih di dinding/atap gua, lalu turun dengan menggali pilarnya sendiri.
- **Kabur di terowongan**: menutup lorong di belakangnya. **Creeper mendesis**: memasang blok penghalang.
- **Terpojok saat HP rendah**: *pillar up* 2 blok, menunggu HP pulih, lalu turun lagi.
- **MLG water bucket**: saat jatuh dari ketinggian berbahaya, memasang air tepat sebelum mendarat lalu mengambilnya lagi (tidak berlaku di Nether).

</details>

<details>
<summary><b>⚔️ Combat & keamanan</b></summary>

- Melawan mob, kabur saat HP rendah, dan *kiting* saat dikeroyok. Arah kabur dipilih yang tertutup dari pandangan skeleton/creeper.
- **Shield**: dibuat sendiri setelah punya iron, dipasang di off hand, dan diangkat saat creeper mendesis atau skeleton menarik busur. Totem di off hand tidak pernah diganti.
- **Armor**: membuat armor iron sendiri dan memakai armor yang lebih bagus dari inventory.
- **Creeper**: dipukul sambil sprint lalu mundur. Kalau mendesis, AI mengangkat shield atau berlindung di balik dinding.
- **Skeleton**: AI bergerak menyamping saat busur ditarik, menghindari panah dengan *side-step*, lalu mendekat saat skeleton reload.
- Makan lebih awal saat terluka (food < 18) supaya HP beregenerasi.

**Otak combat (matematika di `CombatMath`):**

- **Tracking mob (filter α-β):** posisi dan kecepatan setiap mob diperkirakan per tick, jadi gerakan mob bisa diprediksi.
- **Aim mendahului target:** kamera membidik posisi mob saat kamera sampai, bukan posisi sekarang. Ditambah *feed-forward* kecepatan sudut,
  jadi mob yang bergerak menyamping tetap di crosshair.
- **Jarak ideal (kontroler PD):** jarak antar-hitbox dijaga di luar jangkauan pukulan mob, tapi masih dalam jangkauan pedang kita.
  AI baru maju saat pukulan sudah penuh ketika sampai, dan mundur selama cooldown. Saat dikeroyok, ada dorongan menjauh dari mob lain (1/d²) plus *circle-strafe*.
- **Pilih target (aturan Smith):** urutan bunuh = ancaman ÷ (waktu mendekat + waktu membunuh). Urutan ini meminimalkan total damage yang diterima.
  Target saat ini dapat bonus +35 % supaya kamera tidak pindah-pindah antara dua mob.
- **Creeper:** sisa sumbu dan damage ledakan dihitung pakai rumus vanilla (power 3, dikurangi armor). Selama sumbu masih cukup untuk lari keluar radius
  aman (~5,5 blok), AI memukul dulu lalu lari (*hit & run*).
- **Panah:** lintasan panah disimulasikan per tick (drag + gravitasi) terhadap hitbox kita. AI hanya menghindar kalau panah benar-benar akan kena,
  ke sisi yang sudah menjauh dari garis panah.
- **Kabur prediktif:** laju damage yang diterima dibandingkan dengan waktu untuk menghabisi sisa mob (ala Lanchester). Kalau AI akan kalah, ia kabur
  sebelum HP mencapai batas.
- Mob yang sedang mengejar tetap jadi target walau tertinggal jauh, jadi AI tidak jalan-jalan menjelajah sambil dikejar.
- **Pakai fitur yang sedang aktif — Aim Silent:** kalau Aim Silent menyala, AI menyerang dari jarak `aimMaxReach`
  (default 6 blok) — jarak dipertahankan oleh pengendali spasi, bukan didekati. Pukulan dikirim lewat mekanik
  silent asli (cone FOV + garis pandang dicek server), jadi tidak perlu menempel ke mob sama sekali.
  Busur/panah tetap didekati sampai dekat — jarak jauh justru bikin kena panah.
- **Pakai fitur yang sedang aktif — Time Stop:** saat darah kritis (≤ ambang kabur) di tengah fight dan fitur
  Time Stop menyala di Protection, AI **menekan keybind aslinya** (jalur yang sama dengan menekan V), menghabisi
  mob selama dunia beku (damage menumpuk), lalu **menekan keybind lagi** untuk kembali normal begitu damage
  menumpuk cukup membunuh sisa mob — dengan batas keras 15 detik. Kalau fiturnya mati, tidak terjadi apa-apa.

</details>

<details>
<summary><b>🛠️ Auto Craft & inventory</b></summary>

- Pickaxe rusak/habis → AI membuat sendiri: kayu → planks → stick → crafting table → pickaxe.
  Ada raw iron → membuat furnace, melebur iron, lalu membuat iron pickaxe. 3 diamond → diamond pickaxe.
- Obor dibuat sendiri dari coal + stick. Crafting table dan furnace diambil lagi setelah dipakai.
- Semua dilakukan lewat **menu asli** dengan **kursor palsu** yang bergerak mulus. Mouse asli kamu tidak digerakkan dan disembunyikan selama AI memakai menu. Tekan **Esc** untuk menginterupsi.
- Membuang sampah (cobble, dirt, gravel…) dan memindahkan loot ke **Void Backpack**.
- 💡 Bawa beberapa log/planks: di bawah tanah tidak ada kayu.

</details>

### ⚔️ Weapons, Aim Assist & Auto Critical

Tab **Weapons** punya tiga mode:

- **⚔ All-Weapons**: atur Attack Damage dan Attack Speed setiap senjata (bisa juga lewat `/vc damage`).
- **🎒 Bag Forge**: atur damage senjata yang ada di tas.
- **🎯 Aim & FOV**:
  - **Aimbot** dan **Silent Aim**, dengan FOV, jangkauan, dan kehalusan yang bisa diatur, plus lingkaran FOV di layar.
  - Opsi *Visible Targets Only* dan *Weapons & Tools Only*.
  - **Target Protection**: abaikan peliharaan, villager & golem, hewan pasif, mob netral, mob bernama, atau pemain.
  - **Auto Critical**: setiap pukulan melee jadi *critical hit* (×1.5, suara & partikel crit) tanpa perlu lompat. Seperti vanilla, critical tidak memicu *sweep attack*. Diproses di server.

### 🔮 Gear & Magic

| Tab | Keterangan |
|---|---|
| **Enchants** | Pasang enchant sampai Lv. 25, *Max Vanilla* sekali klik, dan **God Stack** untuk menggabungkan enchant yang biasanya bentrok. |
| **Ench. Books** | Ambil Enchanted Book apa pun secara instan. |
| **Repair** | Pulihkan durability item di tangan, armor, hotbar, atau seluruh inventory tanpa biaya XP. |
| **Item Upgrader** | Gacha tempa: korbankan item untuk peluang mendapat item target, enchant ikut diwariskan, dengan jaminan **Divine Pity 100%**. |
| **Uncraft** | Urai item kembali ke bahan dasarnya, dan pisahkan enchant menjadi buku. |
| **Effects** | Berikan efek potion apa pun (tier & durasi bebas, bisa tak terbatas), hapus efek buruk, atau hapus semua efek. |
| **XP Manager** | Atur level XP secara instan. |

### 🧭 Navigasi

- **Teleport**: ke biome, struktur, pemain lain, atau koordinat X Y Z, lintas dimensi (Overworld / Nether / End). `/vc back` untuk kembali.
- **Waypoints**: simpan lokasi favorit dengan label 3D di dunia (nama · jarak), lalu teleport ke sana kapan saja.
- **Console**: ganti gamemode (termasuk Hardcore), atur waktu & cuaca, *Heal & Feed*, *Clear Drops*, toggle gamerule
  (*Keep Inventory*, *Mob Griefing*, *Daylight/Weather Cycle*, *PvP*, *Immediate Respawn*), dan jalankan command bebas.

### 📜 System Quest

Sistem RPG ala manhwa *Solo Leveling* yang muncul sebagai **hologram 3D di dunia**. Buka dengan `J` setelah System
"bangkit" secara otomatis.

- 5 tab: **STATUS**, **QUESTS**, **SHADOWS**, **SKILLS**, **STORE**.
- Hunter Rank, alokasi stat, quest harian acak bertingkat (bisa di-*reroll*), kontrak bounty, skenario utama, dan anomali dunia.
- **Shadow Army** (`Z` — `« ARISE »`), **Rune Skill** (`X`), dan gelar rahasia `[ TITLES ]`.
- Bisa dimatikan total (kembali ke vanilla) lewat *Master Toggle* di tab **System Quest**.

### ☸️ Wheel of Adaptation

Item **Wheel of Adaptation**, roda dharma delapan gagang yang tampil sebagai halo 3D di atas kepala. Pasang di
**Sub-Slot Kepala** di inventory (atau klik kanan). Roda ini beradaptasi otomatis terhadap jenis serangan, proyektil,
efek buruk, dan armor lawan. Ada pengaturan *stance*, jumlah slot adaptasi, dan *Keep on Death*.

### 🏠 House Builder

- Pratinjau hologram 3D dan bangun otomatis **308+ struktur** pakai **Builder Wand**.
- **Blueprint Scanner**: scan bangunanmu sendiri untuk dijadikan blueprint kustom.
- **Auto-Foundation**, *Clear Air*, partikel, dan kecepatan bangun yang bisa diatur.
- Blok bisa diambil dari tas, Void Backpack, dan peti di sekitar.

### 🎒 Void Backpack

Tekan `B` untuk membuka **270 slot** (5 halaman) dengan **Sort** dan **Quick-Stack** ke peti terdekat.
Opsi tambahan: *Mining Overflow* (hasil tambang masuk backpack saat inventory penuh), *Hotbar Auto-Refill*,
*Mining Junk Filter*, dan *Builder Material Pull*.

### 🏘 Merchant Decree

Untuk villager: *reroll* trade instan, **diskon 1 Emerald**, **restock tanpa batas**, *sniper* buku Mending, dan breeding instan.

---

## ☄️ Fitur dari Meteor Client

Modul di bawah ini di-port dari **[Meteor Client](https://github.com/MeteorDevelopment/meteor-client)** (GPL-3.0,
© Meteor Development) dan disesuaikan untuk Void Client. Setiap file yang di-port menyimpan header hak cipta Meteor
beserta catatan perubahan; daftar lengkapnya ada di [CREDITS.md](CREDITS.md). Port dilakukan bertahap per kategori.

| Kategori | Modul |
|---|---|
| Combat | Anchor Aura, Anti Anchor, Anti Anvil, Anti Bed, Arrow Dodge, Attribute Swap, Auto Anvil, Auto Armor, Auto City, Auto EXP, Auto Log, Auto Trap, Auto Weapon, Auto Web, Bed Aura, Bow Aimbot, Bow Spam, Burrow, Crystal Aura, Hitboxes, Hole Filler, Kill Aura, Offhand, Quiver, Self Anvil, Self Trap, Self Web, Surround |
| Movement | Air Jump, Anchor, Anti Void, Auto Jump, Auto Walk, Auto Wasp, Blink, Click TP, Elytra Boost, Elytra Fly (Vanilla / Packet / Pitch40 / Bounce), Entity Control, Fast Climb, Flight, GUI Move, High Jump, Jesus, Long Jump, No Fall, No Slow, Parkour, Reverse Step, Safe Walk, Scaffold, Slippy, Sneak, Speed (Strafe / Vanilla), Spider, Sprint, Step, Trident Boost, Velocity |
| Player | Air Place, Anti AFK, Anti Hunger, Auto Clicker, Auto Eat, Auto Fish, Auto Gap, Auto Mend, Auto Replenish, Auto Respawn, Auto Tool, Break Delay, Chest Swap, EXP Thrower, Fake Player, Fast Use, Ghost Hand, Instant Rebreak, Liquid Interact, Middle Click Extra, Multitask, Name Protect, No Interact, No Mining Trace, No Rotate, No Status Effects, Portals, Potion Saver, Reach, Rotation, Speed Mine |
| World | Ambience, Auto Breed, Auto Brewer, Auto Mount, Auto Nametag, Auto Shearer, Auto Sign, Auto Smelter, Build Height, Collisions, EChest Farmer, Enderman Look, Excavator (perlu Baritone), Flamethrower, Highway Builder, Liquid Filler, No Ghost Blocks, Nuker, Packet Mine, Spawn Proofer, Stash Finder, Timer |
| Misc | Anti Packet Kick, Auto Reconnect, Better Beacons, Better Chat, Book Bot, Inventory Tweaks, Message Aura, Notebot, Notifier, Packet Canceller, Packet Logger, Server Spoof, Sound Blocker, Spam, Swarm |
| Render | Better Tab, Better Tooltips (inti), Block ESP, Block Selection, Blur (blur vanilla), Boss Stack, Break Indicators, Breadcrumbs, Camera Tweaks, Chams, City ESP, Entity Owner, ESP (Box / 2D / Glow), Free Look, Freecam, Hand View, Hole ESP, Item Highlight, Item Physics, Light Overlay, Logout Spots, Marker (Cuboid / Sphere 2D), Nametags, No Render, Pop Chams, Time Changer, Tracers, Trail, Trajectories, Tunnel ESP, Void ESP, Wall Hack, Weather Changer, Xray, Zoom |

Modul yang tumpang tindih dengan fitur asli (misalnya Fullbright, Waypoints, Auto Totem, Criticals, Vein Miner, dan Infinity Miner) tetap memakai versi Void. Excavator hanya muncul kalau Baritone terpasang.

Auto Replenish tidak mengisi offhand selama Auto Totem Void (mode offhand) aktif, dan Auto Tool serta sorting Inventory
Tweaks (klik tengah di inventory/peti) diam saat Auto Pilot mengendalikan pemain. Sort di Void Backpack (sisi server)
dan sorting Inventory Tweaks (sisi client, untuk peti dan inventory biasa) berjalan terpisah. Fake Player: aktifkan modul untuk memunculkan satu fake player, matikan untuk menghapus semuanya.
Auto Eat / Auto Gap menjeda Kill Aura, Crystal Aura, Anchor Aura, dan Bed Aura selama makan. Offhand menganggap Auto
Totem Void (mode offhand) sebagai pengunci totem, dan Auto Log mematikan Auto Reconnect saat logout
(opsi *toggle-auto-reconnect*).
Better Chat (filter regex, anti spam, anti clear, timestamp, kepala pemain, chat lebih panjang, prefix/suffix, fancy,
proteksi koordinat, simpan riwayat) berjalan di ketiga versi; pesan Void (`[Void]`) memakai emblem Void sebagai
kepala, dan tombol *[SEND ANYWAY]* proteksi koordinat langsung mengirim pesan tanpa sistem command Meteor.
Notebot memutar lagu `.nbs` (Note Block Studio) dan `.txt` dari folder `config/void_client/notebot`: daftar lagu
(Preview / Play), Pause/Resume, Stop, Align Center, dan lagu acak ada di panel modul pada dashboard. Swarm (host/worker
lewat socket) bisa di-Start/Stop dari dashboard dan dikendalikan dengan `/vc swarm` (follow/goto/scatter memakai
Baritone). Macro (`/vc macro`) dan Profile (`/vc profiles`) juga ikut; `/vc waypoint` memakai waypoint Void,
dan `/vc locate` memindai chunk yang sudah dimuat (dengan Baritone, mode eye of ender juga mengikuti mata yang dilempar).
Tombak (spear) dan enchant Lunge di Kill Aura, Hitboxes, dan Attribute Swap hanya ada di 1.21.11 ke atas.

GUI Move membiarkan pemain bergerak saat inventory atau dashboard Void terbuka (mode *GUI* = dashboard Void), dan
otomatis berhenti selama kamu mengetik di kolom teks dashboard. Timer ikut di-port lebih awal karena dipakai Speed,
Fast Climb, dan No Slow.

### 🧾 HUD (Meteor)

HUD Meteor ikut di-port dengan ke-16 elemennya: **Text** (dengan preset FPS, TPS, Ping, Speed, Game mode, Durability,
Position, Opposite Position, Looking at, Breaking progress, Server, Weather, Biome, World/Real time, Rotation, Module
enabled, Watermark), **Item**, **Inventory**, **Compass**, **Armor**, **Hole**, **Player Model**, **Active Modules**,
**Lag Notifier**, **Player Radar**, **Module Infos**, **Potion Timers**, **Combat**, **Map**, dan **Keyboard** (preset
Movement / Clicks / Actions / Hotbar / Keyboard / Custom).

- Teks memakai **[Starscript](https://github.com/MeteorDevelopment/starscript)** seperti di Meteor, misalnya
  `FPS: #1{fps}` atau `{player.health} HP`. Semua variabel Meteor tersedia (`player.*`, `server.*`, `camera.*`,
  `crosshair_target.*`, `meteor.is_module_active("kill-aura")`, ...); variabel `baritone.*` tersedia kalau Baritone
  terpasang. `/vc say` dan Macro juga memproses template Starscript.
- Halaman **HUD** baru di sidebar dashboard berisi sakelar *HUD active*, pengaturan global (skala teks, warna teks
  `#0`–`#3`, border, jarak snapping, bind), daftar elemen (nyala/mati, hapus, pengaturan per elemen), dan daftar
  **Add element** beserta presetnya.
- **Editor** (tombol *Editor* di halaman HUD): geser elemen dengan mouse (snapping ke elemen lain dan ke tepi layar),
  seret di area kosong untuk memilih banyak elemen, klik untuk menyalakan/mematikan, klik kanan pada elemen untuk
  membuka pengaturannya di dashboard, dan klik kanan di area kosong untuk menambah elemen di posisi itu.
  `Delete` menghapus, panah menggeser 1 px (`Ctrl` = 10 px), dan `Ctrl+A` memilih semua.
- HUD **mati dan kosong secara bawaan** agar tidak menumpuk dengan overlay Void. Tombol *Meteor layout* (atau
  `/vc reset hud`) memuat tata letak bawaan Meteor dengan watermark "Void Client". `/vc toggle hud [on|off]`
  menyalakan atau mematikan HUD, dan Profile bisa ikut menyimpan HUD.

### 👤 Akun (Meteor)

Pengelola akun Meteor ikut di-port dengan keempat jenis akunnya: **Cracked** (nama offline), **Microsoft** (login lewat
browser dengan kode perangkat, memakai [MinecraftAuth](https://github.com/RaphiMC/MinecraftAuth) yang dibundel),
**Session** (access token), dan **TheAltening** (token alt).

- Halaman **Accounts** baru di sidebar dashboard: daftar akun dengan kepala skin, jenis akun, tombol *Login*, salin
  token, dan hapus (klik dua kali), plus baris *Add* untuk tiap jenis akun. Akun yang sedang dipakai ditandai hijau.
- Layar **Multiplayer** mendapat tombol **Accounts** di pojok kanan atas (membuka halaman Accounts dan kembali ke
  Multiplayer saat ditutup) serta tulisan *Logged in as* (ikut Name Protect).
- Akun disimpan di `config/void_client/accounts.nbt`. Token tersimpan di file itu, jadi jangan dibagikan.

### 🧭 Baritone (opsional)

Void Client **tidak membundel Baritone**. Pasang build Baritone api-fabric yang cocok dengan versi Minecraft-mu (fork
Meteor), dan fitur berikut otomatis aktif:

- Modul **Excavator** (pilih dua sudut lalu gali area), Swarm `follow` / `goto` / `scatter`, dan tombol path ke stash
  pada notifikasi **Stash Finder**.
- **Freecam**: klik kiri (opsi *click-to-path*, bisa wajib klik dua kali) untuk menyuruh Baritone berjalan ke blok atau
  entitas yang dilihat kamera; `#come` berjalan ke posisi kamera Freecam.
- Koordinat di pesan chat Void bisa diklik untuk menjadikannya tujuan Baritone, dan pesan berprefix Baritone (`#`) tidak
  diproses Better Chat / Macro.
- Halaman **Baritone** di sidebar dashboard berisi seluruh setting Baritone (checkbox, angka, teks, warna, daftar blok
  dan item) dengan tombol simpan ke `settings.txt` Baritone.

Tanpa Baritone, semua fitur di atas diam (Excavator tidak terdaftar dan halaman Baritone hanya menampilkan petunjuk).

Xray, Wall Hack, dan No Render juga bekerja dengan **[Sodium](https://modrinth.com/mod/sodium)** (opsional): mixin
kompatibilitasnya hanya aktif kalau Sodium terpasang. Dengan shader Iris aktif, blok yang disembunyikan Xray tidak digambar
sama sekali (tanpa transparansi).

> ⚠️ Beberapa modul (ESP, Tracers, Reach, Speed Mine, Flight, Speed, No Fall, Velocity, Timer, dan sejenisnya) bisa dianggap curang dan terdeteksi anticheat di server multiplayer.
> Gunakan sesuai aturan server.

---

## 👥 Multiplayer & Izin

- Mod ini dipasang di **client** (untuk dashboard, HUD, dan Auto Pilot) dan juga di **server / host** (untuk fitur yang mengubah dunia).
- Di **singleplayer** dan **LAN** (sebagai host) semua fitur langsung jalan.
- Di dedicated server yang memasang mod ini, hanya **operator** yang boleh memakai Void Client, kecuali server mengizinkan semua pemain.

---

## 🛠️ Build dari Source

Butuh **JDK 21+**. Jalankan dari root repository:

```bash
# Linux / macOS
./gradlew build

# Windows (PowerShell / CMD)
.\gradlew.bat build
```

Project ini memakai [Stonecutter](https://stonecutter.kikugie.dev/) untuk build banyak versi Minecraft dari satu source
(mapping **Mojang**). `./gradlew build` membangun semua versi; hasilnya ada di `versions/<versi>/build/libs/`, mis.
`versions/26.1.2/build/libs/void-client-fabric-2.0.0+26.1.2.jar`, `versions/1.21.11/build/libs/void-client-fabric-2.0.0+1.21.11.jar`,
dan `versions/1.21.10/build/libs/void-client-fabric-2.0.0+1.21.10.jar`. Build untuk 26.1.x butuh **JDK 25**.

Build satu versi saja: `./gradlew :1.21.10:build`.

> **Kode khusus versi:** source di `src/` selalu ditulis untuk versi aktif (`1.21.11`). Perbedaan kecil (nama class/paket
> yang pindah) ditangani lewat `replacements` di [`stonecutter.gradle.kts`](stonecutter.gradle.kts); perbedaan logika memakai
> komentar Stonecutter, contoh:
>
> ```java
> //? if >=1.21.11 {
> return camera.yRot();
> //?} else {
> /*return camera.getYRot();
> *///?}
> ```
>
> Pengaturan per versi (versi Fabric API, rentang Minecraft) ada di `versions/<versi>/gradle.properties`.
> Sebelum commit, pastikan versi aktif kembali ke `1.21.11` (`stonecutter active "1.21.11"` di `stonecutter.gradle.kts`).

Setiap push dan pull request otomatis di-build oleh GitHub Actions ([`.github/workflows/build.yml`](.github/workflows/build.yml)),
dan file `.jar`-nya bisa diunduh dari halaman run tersebut.
Workflow [`audit.yml`](.github/workflows/audit.yml) menjalankan client sungguhan (Xvfb) di ketiga versi, dengan dan tanpa
Sodium, lalu menerapkan semua mixin — mixin yang target-nya hilang di salah satu versi langsung membuat CI gagal, bukan crash di game.

> **Aturan compat:** API Minecraft yang berubah antar versi (mis. game rule, izin operator, kamera `yRot()`,
> `pose().pushMatrix()`, sampler tekstur, `KeyMapping.Category`) hanya boleh dipanggil dari `compat/` — kode lain memakai `McCompat` / `GuiCompat` / `ClientCompat`.
> CI menjalankan [`.github/scripts/check-compat.sh`](.github/scripts/check-compat.sh) dan gagal kalau aturan ini dilanggar.

> **Menambah toggle / slider sederhana:** cukup satu baris `toggle(...)` / `slider(...)` di
> [`SettingsRegistry`](src/main/java/com/axell/voidclient/state/settings/SettingsRegistry.java), plus field bernama sama
> di `PlayerProfile` dan `ClientStateSnapshot`, lalu gambar kartunya di tab dashboard. Aksi, toast, simpan, dan sinkronisasi
> otomatis. CI ([`check-settings.sh`](.github/scripts/check-settings.sh)) memastikan field-nya ada di kedua sisi.

<details>
<summary><b>📂 Struktur project</b></summary>

```
src/
├── main/java/com/axell/voidclient/      # Kode server & bersama
│   ├── VoidMod.java                     #   Entrypoint utama
│   ├── feature/                         #   Logika setiap fitur (Protection, Vein Miner, Time Stop, …)
│   ├── autopilot/  builder/  item/      #   Data Auto Pilot, House Builder, item kustom
│   ├── command/    network/  state/     #   /vc, sinkronisasi client-server, penyimpanan data per world
│   ├── state/settings/                  #   SettingsRegistry: daftar toggle/slider dashboard (1 baris per setting)
│   ├── compat/                          #   McCompat (API Minecraft yang beda antar versi) + migrasi Hardcore Tools
│   └── mixin/                           #   Mixin server
├── client/java/com/axell/voidclient/client/
│   ├── VoidModClient.java               #   Entrypoint client & keybind
│   ├── autopilot/                       #   AI Auto Pilot (pathfinding, combat, crafting, kursor palsu)
│   ├── compat/                          #   GuiCompat, ClientCompat (API client yang beda antar versi)
│   ├── gui/                             #   Tema & layar-layar GUI (Backpack, Radial Wheel, System Quest, …)
│   │   └── dashboard/                   #   Dashboard: VoidDashboardScreen (kerangka) + 1 kelas per tab
│   ├── render/                          #   Hologram & efek visual
│   └── mixin/                           #   Mixin client
├── main/resources/
│   ├── fabric.mod.json
│   └── assets/void_client/              #   Ikon, tekstur, model, shader, suara, terjemahan
versions/<mc>/gradle.properties          # Pengaturan per versi Minecraft (Fabric API, rentang versi)
stonecutter.gradle.kts                   # Versi aktif + replacement nama class antar versi
```

</details>

---

## 🔄 Migrasi dari Hardcore Tools / Void Sovereign

Sejak **v2.0.0**, mod ID berubah dari `hardcore_tools` menjadi `void_client`. World lama tetap aman:

- Item lama (`hardcore_tools:wheel_of_adaptation`, `builder_wand`, `blueprint_scanner`) otomatis dialihkan ke ID baru.
- `hardcore_tools_state.json` otomatis diganti namanya menjadi `void_client_state.json` saat world dibuka.
- `config/hardcore_tools/custom_blueprints` otomatis dipindah ke `config/void_client/custom_blueprints`.
- Command lama `/vs` dan `/hc` sekarang diganti **`/vc`**.
- Keybind perlu diatur ulang **satu kali** (kategori kontrolnya sekarang bernama **Void Client**).

---

## ❓ FAQ

<details>
<summary><b>Apakah bisa dipakai di Minecraft Bedrock / Pocket Edition?</b></summary>

Tidak. Void Client adalah mod **Fabric untuk Java Edition** dan hanya jalan di Minecraft Java `1.21.9` – `1.21.11` dan `26.1` – `26.1.2`.

</details>

<details>
<summary><b>Tombol <code>H</code> tidak membuka apa-apa.</b></summary>

Cek apakah Fabric API sudah terpasang, lalu cek bentrok tombol di *Options → Controls → Key Binds → Void Client*.
Kamu juga bisa membuka dashboard dengan `/vc`.

</details>

<details>
<summary><b>Auto Pilot diam saja / tidak menambang.</b></summary>

Pastikan minimal satu jenis bijih aktif dan masih ada dalam radius serta batas Y. Bawa pickaxe, atau bahan untuk membuatnya.
Auto Pilot juga pause selama ada menu yang terbuka.

</details>

<details>
<summary><b>Apakah aman dipakai di server publik?</b></summary>

**Tidak.** Banyak fitur termasuk cheat dan bisa membuat akunmu di-ban. Pakai di singleplayer atau LAN bersama teman.

</details>

---

## 📄 Lisensi

```
Void Client — Copyright (C) 2026 xVoid Axell

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without
even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
See the GNU General Public License for more details.
```

Void Client dirilis di bawah **[GNU General Public License v3.0](LICENSE)** (GPL-3.0-or-later). Ringkasnya:

| ✅ Boleh | 📌 Wajib | ❌ Tidak ada |
|---|---|---|
| Memakai untuk apa saja, termasuk komersial | Menyertakan pemberitahuan hak cipta & teks lisensi | Jaminan apa pun — disediakan "apa adanya" |
| Memodifikasi kode | Membuka source code saat menyebarkan (asli maupun modifikasi) | Tanggung jawab penulis atas kerugian |
| Menyebarkan ulang (asli maupun modifikasi) | Memakai lisensi yang sama (**GPL-3.0**) untuk versi modifikasi | |
| | Menandai bagian yang diubah | |

Artinya, siapa pun yang membuat dan menyebarkan versi modifikasi Void Client (*fork*, *repack*, dll.) **wajib
merilisnya juga sebagai open source di bawah GPL-3.0**. Mereka tidak boleh menutup kodenya atau menghapus kredit
penulis asli. Teks lengkap yang berlaku secara hukum ada di file [`LICENSE`](LICENSE).

> Minecraft adalah merek dagang Mojang Studios / Microsoft. Void Client adalah proyek penggemar yang **tidak berafiliasi**
> dengan, dan tidak didukung oleh, Mojang Studios maupun Microsoft.
