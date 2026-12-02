# Void Sovereign — Fabric 1.21.11 Edition

Mod **Void Sovereign v1.7.5** (*oleh xVoid Axell*) untuk **Minecraft Java Edition `1.21.11` (Fabric)** dengan **Modern Frosted Dashboard GUI (5 Tema, Ultra-Thin Borders)**, **True 3D World-Space Manhwa System Quest (`J` — Surprise Auto-Awakening, `Z` Shadow Extraction `« ARISE »`, `X` Rune Skills, Secret `[ TITLES ]`, Hunter Rank, Stat Allocation, Randomized Multi-Tier Daily Quests + Reroll, Rotating Hunter Bounty Contracts, Multi-Branch Main Scenarios, Dynamic Urgent World Anomalies & System Store)**, **Wheel of Adaptation (3D Halo + Expandable Helmet Sub-Slot)**, **Chrono Time Stop (`V` — Hybrid Shockwave + Monochrome World Freeze)**, **Live Weapon Damage & Combat Aim Studio**, **Transparent Quick Radial Wheel (`R`)**, **Arcane Gacha Spin Item Upgrader + Divine Pity**, dan **Return by Death (`60s` True Chrono World Rewind)**.

## Persyaratan
- **Minecraft Java Edition**: `1.21.11`
- **Java**: `JDK / JRE 21+`
- **Fabric Loader**: `0.17.3+` (kompatibel di `0.17.3`, `0.18.x`, `0.19.x`, `0.20.1+`)
- **Fabric API**: `0.141.6+1.21.11` (atau versi Fabric API `1.21.11` apa pun)

## Cara Build `.jar`
Jalankan perintah berikut dari dalam folder `Hardcore Tools Fabric`:

- **Windows (PowerShell / CMD)**:
  ```bat
  .\gradlew.bat build
  ```
- **Linux / macOS**:
  ```bash
  ./gradlew build
  ```

File `.jar` siap pakai akan dihasilkan di:
`build/libs/void-sovereign-fabric-1.7.5+1.21.11.jar`
*(Salin file `.jar` tersebut — bukan yang berakhiran `-sources.jar` — ke dalam folder `.minecraft/mods/` bersama `fabric-api`).*

## Cara Membuka Menu di Dalam Game
- Tekan tombol **`H`** untuk membuka **Dashboard Utama** *(bisa diubah kapan saja di `Options → Controls → Key Binds → Void Sovereign`)*,
- Tekan tombol **`J`** untuk membuka **Jendela Hologram 3D System Quest (`[ ! ] SYSTEM`)** *(setelah System bangkit otomatis! Berisi 5 Tab: `STATUS`, `QUESTS`, `SHADOWS`, `SKILLS` [Rune Stones & Secret Titles], dan `STORE` — juga bisa dimatikan 100% ke Vanilla lewat Master Toggle di `H → System Quest`)*,
- Tekan tombol **`Z`** di dekat roh monster yang baru dikalahkan untuk mengekstrak prajurit bayangan (**`« ARISE »`**) **atau** memanggil / menyimpan **Shadow Army**,
- Tekan tombol **`X`** untuk melancarkan **Active Hunter Rune Skill** (*`Bloodlust`, `Quicksilver Dash`, `Shadow Stealth`, `Ruler's Authority`*),
- Tekan tombol **`R`** sekali (tanpa ditahan) untuk membuka **Quick Radial Wheel**,
- Tekan tombol **`V`** untuk **Hentikan / Jalankan Waktu Dunia (*Time Stop*)** setelah menyalakan toggle **Time Stop** di menu **Protection**,
- Tekan tombol **`G`** untuk toggle **Fullbright**, **atau**
- Ketik command **`/vs`**, **`/vs config`**, **`/hc`**, atau **`/hc:config`** *(langsung jalan di dunia **Hardcore** maupun **Survival** tanpa perlu menyalakan Cheat / Open to LAN!)*.
- Shortcut cepat kustomisasi damage senjata di tangan: **`/vs damage <angka> [speed]`** atau **`/vs damage reset`**.
