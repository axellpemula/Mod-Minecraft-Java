# Void Client — Fabric 1.21.11 Edition

Mod **Void Client v2.0.0** (*oleh xVoid Axell*) untuk **Minecraft Java Edition `1.21.11` (Fabric)** dengan **Modern Frosted Dashboard GUI (5 Tema, Ultra-Thin Borders)**, **True 3D World-Space Manhwa System Quest (`J` — Surprise Auto-Awakening, `Z` Shadow Extraction `« ARISE »`, `X` Rune Skills, Secret `[ TITLES ]`, Hunter Rank, Stat Allocation, Randomized Multi-Tier Daily Quests + Reroll, Rotating Hunter Bounty Contracts, Multi-Branch Main Scenarios, Dynamic Urgent World Anomalies & System Store)**, **Wheel of Adaptation (3D Halo + Expandable Helmet Sub-Slot)**, **Chrono Time Stop (`V` — Hybrid Shockwave + Monochrome World Freeze)**, **Live Weapon Damage & Combat Aim Studio**, **Transparent Quick Radial Wheel (`R`)**, **Arcane Gacha Spin Item Upgrader + Divine Pity**, dan **Return by Death (`60s` True Chrono World Rewind)**.

## Persyaratan
- **Minecraft Java Edition**: `1.21.11`
- **Java**: `JDK / JRE 21+`
- **Fabric Loader**: `0.17.3+` (kompatibel di `0.17.3`, `0.18.x`, `0.19.x`, `0.20.1+`)
- **Fabric API**: `0.141.6+1.21.11` (atau versi Fabric API `1.21.11` apa pun)

## Cara Build `.jar`
Jalankan perintah berikut dari root repository ini:

- **Windows (PowerShell / CMD)**:
  ```bat
  .\gradlew.bat build
  ```
- **Linux / macOS**:
  ```bash
  ./gradlew build
  ```

File `.jar` siap pakai akan dihasilkan di:
`build/libs/void-client-fabric-2.0.0+1.21.11.jar`
*(Salin file `.jar` tersebut — bukan yang berakhiran `-sources.jar` — ke dalam folder `.minecraft/mods/` bersama `fabric-api`).*

## Cara Membuka Menu di Dalam Game
- Tekan tombol **`H`** untuk membuka **Dashboard Utama** *(bisa diubah kapan saja di `Options → Controls → Key Binds → Void Client`)*,
- Tekan tombol **`J`** untuk membuka **Jendela Hologram 3D System Quest (`[ ! ] SYSTEM`)** *(setelah System bangkit otomatis! Berisi 5 Tab: `STATUS`, `QUESTS`, `SHADOWS`, `SKILLS` [Rune Stones & Secret Titles], dan `STORE` — juga bisa dimatikan 100% ke Vanilla lewat Master Toggle di `H → System Quest`)*,
- Tekan tombol **`Z`** di dekat roh monster yang baru dikalahkan untuk mengekstrak prajurit bayangan (**`« ARISE »`**) **atau** memanggil / menyimpan **Shadow Army**,
- Tekan tombol **`X`** untuk melancarkan **Active Hunter Rune Skill** (*`Bloodlust`, `Quicksilver Dash`, `Shadow Stealth`, `Ruler's Authority`*),
- Tekan tombol **`R`** sekali (tanpa ditahan) untuk membuka **Quick Radial Wheel**,
- Tekan tombol **`V`** untuk **Hentikan / Jalankan Waktu Dunia (*Time Stop*)** setelah menyalakan toggle **Time Stop** di menu **Protection**,
- Tekan tombol **`G`** untuk toggle **Fullbright**, **atau**
- Ketik command **`/vc`**, **`/vc config`**, atau **`/vc:config`** *(langsung jalan di dunia **Hardcore** maupun **Survival** tanpa perlu menyalakan Cheat / Open to LAN!)*.
- Shortcut cepat kustomisasi damage senjata di tangan: **`/vc damage <angka> [speed]`** atau **`/vc damage reset`**.

## Auto Critical
Dashboard → tab **Weapons** → **🎯 Aim & FOV** → toggle **Auto Critical**.
- Setiap pukulan melee ke mob/pemain jadi **critical hit** (damage ×1.5, suara & partikel crit) tanpa perlu lompat.
- Berlaku juga untuk pukulan spam-klik (damage-nya tetap kecil karena cooldown belum penuh, tapi tetap ×1.5).
- Seperti vanilla, pukulan critical tidak memicu *sweep attack* pedang.
- Diproses di server: jalan di singleplayer & LAN (host), dan di server yang memasang mod ini.

## Auto Pilot (AI Miner)

Buka dashboard → tab **Vein & Tree** → bagian **Auto Pilot**.

- AI menggerakkan karakter seperti pemain asli: jalan, gali tangga, lihat-lihat, buka inventory, makan.
- Tahu lokasi ore di chunk yang sudah termuat, lalu cari rute pintar (pakai gua bila ada, gali bila perlu).
- Menghindari lava, air, dan lubang. Melawan mob, kabur saat HP rendah, *kiting* saat dikeroyok / ada creeper.
- Buang sampah (cobble, dirt, gravel…) dan simpan loot ke **Void Backpack**.
- Ore: klik sekali = ON, klik lagi = ★ Prioritas, klik lagi = OFF.
- Kamera bebas (F5 tetap jalan). Matikan toggle untuk berhenti. Pause otomatis saat menu dibuka.
- **Auto Craft:** kalau pickaxe rusak/habis, AI membuat yang baru sendiri: kayu → planks → stick → crafting table → pickaxe.
  Kalau ada raw iron, AI membuat furnace, melebur iron, lalu membuat iron pickaxe. 3 diamond langsung dijadikan diamond pickaxe.
  Obor juga dibuat sendiri dari coal + stick. Table dan furnace diambil lagi setelah dipakai.
  Semua dilakukan lewat menu asli dengan kursor yang terlihat bergerak. Tekan **Esc** untuk menginterupsi.
  Bawa beberapa **log/planks** — di bawah tanah tidak ada kayu.
- **Input asli:** semua aksi lewat keybind sungguhan — WASD/jump ditahan, klik kiri ditahan untuk menambang,
  klik kiri sekali untuk memukul (hanya saat crosshair benar-benar di mob), klik kanan untuk pasang blok/obor/ember,
  tombol 1–9 untuk ganti slot, **E** untuk buka inventory. Klik mouse kamu sendiri diabaikan selama AI bermain.
- **Kamera manusiawi:** gerak kamera punya akselerasi & pengereman (maks ±180°/detik), tidak berputar-putar,
  tidak gonta-ganti target, dan diam saat sudah pas.
- **Skill blok (otomatis, tanpa toggle baru):** memakai blok sampah (cobble, dirt, netherrack, deepslate…).
  - Jembatan: jongkok di tepi lalu pasang blok untuk menyeberangi lubang/lava di rute.
  - Naik dengan blok: kalau terjebak di lubang atau ada dinding 2+ blok yang tidak bisa/tidak aman digali,
    AI lompat sambil pasang blok di bawah kaki (*towering*) lalu naik ke atas. Kalau sudah mencoba naik tapi tetap
    nyangkut, AI otomatis menumpuk 1 blok lalu mencari rute ulang.
  - Ore tinggi di dinding/atap gua: AI menumpuk blok sampai bisa menjangkau ore, menambangnya, lalu turun lagi
    dengan menggali pillar-nya sendiri (hanya kalau di bawahnya ada lantai aman). Drop yang jatuh ke bawah dipungut.
  - Kabur di terowongan: menutup lorong di belakangnya (2 blok) supaya mob tidak bisa mengejar.
  - Creeper mendesis & tidak bisa kabur: pasang blok penghalang ke arah creeper.
  - Terpojok saat HP rendah: *pillar up* 2 blok, menunggu HP pulih, lalu turun lagi.
  - Satu stack blok bangunan selalu disimpan (tidak ikut dibuang sebagai sampah).
- **Keamanan combat (otomatis, tanpa toggle baru):**
  - **Shield:** setelah punya iron pickaxe, AI membuat shield (6 planks + 1 iron) dan memasangnya di off hand (tombol **F**).
    Shield diangkat (klik kanan ditahan) saat creeper mendesis di dekatnya (ledakan diblok penuh), saat skeleton menarik
    busur, dan di sela pukulan melawan zombie dkk. Shield diturunkan 1 tick sebelum memukul, sama seperti pemain.
    Totem of Undying di off hand tidak pernah diganti.
  - **Armor:** AI membuat armor iron (chestplate → leggings → helmet → boots) dari iron yang ditambang, dan otomatis
    memakai armor yang lebih bagus dari inventory (klik kanan). Iron disimpan untuk ini, tidak dimasukkan ke backpack.
  - **Creeper:** dipukul sambil sprint (knockback jauh) lalu mundur sampai jarak aman. Kalau mendesis: angkat shield,
    atau lari — sebisa mungkin ke balik dinding/tikungan (creeper yang kehilangan pandangan batal meledak).
    Tanpa shield dan HP rendah, creeper tidak dilawan, hanya dijaga jaraknya. Tidak pernah *pillar up* dekat creeper.
  - **Skeleton:** saat busur ditarik AI bergerak menyamping terus (skeleton tidak memprediksi gerakan), lalu sprint
    mendekat saat skeleton reload. Panah yang sudah meluncur ke arah AI dihindari dengan *side-step*. Skeleton yang
    tidak bisa didekati (di tebing, seberang jurang) dihindari dengan bersembunyi dari pandangannya.
  - Kabur saat HP rendah memilih arah yang tertutup dari pandangan skeleton/creeper.
  - Makan lebih awal saat terluka (food < 18) supaya HP beregenerasi.
- **MLG water bucket:** kalau jatuh dari ketinggian berbahaya dan punya ember air, AI menunduk, memasang air tepat
  sebelum mendarat, lalu mengambil airnya lagi. (Tidak di Nether.)

## Migrasi dari Void Sovereign / Hardcore Tools
Sejak v2.0.0 mod ID berubah dari `hardcore_tools` menjadi `void_client`. World lama tetap aman:
- Item lama (`hardcore_tools:wheel_of_adaptation`, `builder_wand`, `blueprint_scanner`) otomatis dialihkan ke ID baru.
- File state world `hardcore_tools_state.json` otomatis di-rename menjadi `void_client_state.json` saat world dibuka.
- Folder `config/hardcore_tools/custom_blueprints` otomatis dipindah ke `config/void_client/custom_blueprints`.
- Command lama `/vs` dan `/hc` diganti dengan **`/vc`**.
- Keybind perlu diatur ulang satu kali (kategori kontrol sekarang bernama **Void Client**).
