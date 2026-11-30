# WatchKeep — Simpan Catatan Teks & Checklist Offline di Xiaomi Watch S4

Aplikasi pendamping HP + aplikasi jam mandiri untuk menyimpan **catatan teks, jadwal, daftar belanja, poin presentasi, maupun checklist interaktif** secara **100% offline** di **Xiaomi Watch S4** (HyperOS 2 / Xiaomi Vela, layar bulat `466×466` AMOLED) yang diunggah dan dikontrol penuh lewat HP Android!

Repository ini terdiri dari **2 komponen**:
1. **`android-app/` (`WatchKeep.apk`)** — Aplikasi Android bergaya Google Keep dark mode untuk menulis catatan, memilih 6 warna kartu, mengaktifkan **Mode Checklist**, menyematkan (**Pin**) catatan penting, mengatur urutan (**`▲ Naik` / `▼ Turun`**), mengedit, menghapus, serta menerima **Share Teks** langsung dari WhatsApp / Google Keep / Browser.
2. **`watch-app/` (`WatchKeep.rpk`)** — Aplikasi QuickApp untuk **Xiaomi Watch S4** yang menyimpan semua catatan secara permanen di memori internal jam (`@system.storage`), lengkap dengan pembaca scroll mulus, pengatur ukuran huruf (**`Aa S / M / L`**), dan **checklist yang bisa dicentang langsung di layar jam**.

---

## Fitur Utama

- **100% Offline di Jam (`@system.storage`):**
  - Sekali tekan **`SYNC DARI HP`**, semua catatan tersimpan permanen di memori Xiaomi Watch S4.
  - Tetap bisa dibuka & dibaca kapan saja meski Bluetooth terputus atau tanpa sinyal internet.
- **3 Mode Catatan (v1.1.0 — Kini Mendukung Rumus Matematika LaTeX / KaTeX!):**
  - **Mode Rumus LaTeX (`KaTeX Offline` persis seperti Gemini & ChatGPT):** Paste langsung jawaban rumus dari Gemini/GPT (`$$...$$`, `$...$`, `\[...\]`, `\(...\)`, pecahan `\frac`, akar `\sqrt`, integral `\int`, sigma `\sum`, matriks, dll.) + lihat **Live Preview KaTeX** di HP. Saat disimpan, HP merender rumus menjadi potongan gambar tajam `368px` yang bisa di-scroll mulus **100% offline** di Xiaomi Watch S4 (plus tombol **`TEKS` / `RUMUS`** untuk beralih tampilan).
  - **Catatan Teks:** Mendukung teks panjang multi-baris (scroll mulus + pengatur ukuran huruf `Aa S / M / L` langsung dari jam).
  - **Mode Checklist:** Setiap baris teks otomatis menjadi item daftar centang (`☐` / `☑`) yang **bisa di-tap langsung di jam** dan status centangnya tersimpan offline.
- **Kontrol Penuh dari HP (`WatchKeep.apk`):**
  - Tulis catatan baru (**`+ CATATAN BARU`**) atau **Share teks** dari WhatsApp / Google Keep / Browser langsung ke **WatchKeep**.
  - **6 Warna Kartu + Pin ke Atas (`★`)** agar catatan penting selalu muncul paling atas di jam.
  - **`▲ Naik` / `▼ Turun`**, **`Edit`**, dan **`Hapus`** — catatan yang dihapus di HP otomatis terhapus dari jam saat `SYNC`.
- **Sinkronisasi Hybrid Direct-IP + Cloud (Anti-Putus & Tanpa Batas Kuota):**
  - **Jalur Utama (Direct HP `:18767`):** Jam mengambil catatan langsung dari server HTTP lokal di HP lewat jembatan Bluetooth SPP (cepat, tanpa DNS berulang, tanpa rate-limit `429`).
  - **Discovery & Cadangan Cloud (`textdb.dev`):** Otomatis menemukan IP HP saat berpindah Wi-Fi ↔ 4G/5G sekaligus menjadi cadangan cloud yang menimpa data secara in-place.

---

## Aplikasi & Alat yang Dibutuhkan

### Di PC / Laptop (untuk Build)
1. **Node.js** (v18+) & `npm`
2. **`aiot-toolkit` (`2.0.5`)** — compiler resmi Xiaomi Vela QuickApp untuk build `WatchKeep.rpk`
3. **JDK 11 / 21** (`javac`, `keytool`) + **Android SDK** (`platforms/android-35`, `build-tools/35.0.0`, dan `adb`) untuk build `WatchKeep.apk`

### Di HP Android
1. **WatchKeep (`WatchKeep.apk`)** — aplikasi pengelola catatan hasil build dari folder `android-app/`.
2. **Notify for Xiaomi (Mi Band 8–11 / Watch S4)** — digunakan untuk **memasang (sideload) file `WatchKeep.rpk`** ke Xiaomi Watch S4 *(karena Mi Fitness resmi belum menyediakan menu pasang `.rpk` dari file lokal)*.
3. **Mi Fitness** *(untuk pemakaian harian)*:
   - Saat memasang `.rpk` lewat Notify, nonaktifkan/tutup sementara Mi Fitness agar koneksi Bluetooth SPP tidak bentrok.
   - Setelah `WatchKeep.rpk` terpasang di jam, kamu bisa **kembali mengaktifkan Mi Fitness** (dan menonaktifkan Notify sementara) — aplikasi tetap ada di jam dan sinkronisasi tetap berjalan stabil lewat Mi Fitness!

---

## Konfigurasi `.env` (Wajib Sebelum Build)

Token channel sinkronisasi (`KEEP_TOPIC`) disimpan di file `.env` lokal agar bersifat privat untuk masing-masing pengguna dan **tidak ikut ter-commit ke Git**.

1. Clone repository ini:
   ```bash
   git clone https://github.com/Nurdiansyah-Pratama/WatchKeep.git
   cd WatchKeep
   ```
2. Salin `.env.example` menjadi `.env`:
   ```bash
   cp .env.example .env
   ```
   *(Windows PowerShell: `Copy-Item .env.example .env`)*
3. Buka `.env` lalu ganti `KEEP_TOPIC` dengan string acak unik milik kamu sendiri:
   ```env
   KEEP_TOPIC=watchkeep_acak_unik_12345abcde
   KEEP_PORT=18767
   ```
4. Generate konfigurasi untuk Jam & HP sekaligus:
   ```bash
   node scripts/gen-config.js
   ```
   Perintah ini otomatis membuat `watch-app/src/config.js` dan `android-app/src/com/watchkeep/app/KeepConfig.java` (keduanya otomatis di-ignore Git).

---

## Cara Build

### 1. Build Aplikasi Jam (`WatchKeep.rpk`)
```bash
cd watch-app
npm install
npm run build
```
Hasil build ada di:
```text
watch-app/dist/com.watchkeep.s4.debug.1.1.0.rpk
```
*(Bisa di-rename menjadi `WatchKeep.rpk` agar mudah dicari di HP.)*

### 2. Build Aplikasi Android (`WatchKeep.apk`)
Pastikan `node scripts/gen-config.js` sudah dijalankan, lalu compile dengan Android SDK (`aapt2`, `javac`, `d8`, `zipalign`, `apksigner`):

```powershell
# Contoh di Windows PowerShell (sesuaikan lokasi Android SDK kamu)
$sdk  = "$env:LOCALAPPDATA\Android\Sdk"
$bt   = "$sdk\build-tools\35.0.0"
$jar  = "$sdk\platforms\android-35\android.jar"
$root = ".\android-app"

New-Item -ItemType Directory -Force "$root\build\gen","$root\build\classes","$root\build\dex","$root\dist" | Out-Null
& "$bt\aapt2.exe" compile --dir "$root\res" -o "$root\build\res.zip"
& "$bt\aapt2.exe" link -I $jar --manifest "$root\AndroidManifest.xml" --java "$root\build\gen" -o "$root\build\unsigned.apk" "$root\build\res.zip" --auto-add-overlay

$java = Get-ChildItem -Recurse "$root\src","$root\build\gen" -Filter "*.java" | Select-Object -ExpandProperty FullName
javac --release 11 -classpath $jar -d "$root\build\classes" $java
$cls  = Get-ChildItem -Recurse "$root\build\classes" -Filter "*.class" | Select-Object -ExpandProperty FullName
& "$bt\d8.bat" --min-api 24 --lib $jar --output "$root\build\dex" $cls

# Masukkan classes.dex & assets/katex/ memakai path POSIX ('/') agar WebView bisa memuat file:///android_asset/katex/render.html di Windows
python -c "import os, zipfile; z=zipfile.ZipFile(r'$root\build\unsigned.apk','a',zipfile.ZIP_DEFLATED); z.write(r'$root\build\dex\classes.dex','classes.dex'); [z.write(os.path.join(r,f),'assets/'+os.path.relpath(os.path.join(r,f),r'$root\assets').replace(os.sep,'/')) for r,_,fs in os.walk(r'$root\assets') for f in sorted(fs)]; z.close()"

& "$bt\zipalign.exe" -f -p 4 "$root\build\unsigned.apk" "$root\build\aligned.apk"
keytool -genkeypair -keystore "$root\build\debug.keystore" -storepass android -alias watchkeep -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=WatchKeep,O=WatchKeep,C=ID"
& "$bt\apksigner.bat" sign --ks "$root\build\debug.keystore" --ks-pass pass:android --key-pass pass:android --out "$root\dist\WatchKeep.apk" "$root\build\aligned.apk"
```

---

## Tata Cara Pemasangan

### A. Pasang `WatchKeep.apk` di HP Android
1. Salin `android-app/dist/WatchKeep.apk` ke HP lalu install (atau jalankan `adb install -r android-app/dist/WatchKeep.apk`).
2. Buka **WatchKeep** dan izinkan notifikasi agar server lokal (`port 18767`) berjalan mulus saat sinkronisasi.

### B. Pasang `WatchKeep.rpk` di Xiaomi Watch S4
1. Salin `WatchKeep.rpk` ke folder **`Download`** di HP.
2. Buka **Notify for Xiaomi** *(pastikan Mi Fitness ditutup sementara)* dan pastikan jam berstatus **Tersambung**.
3. Masuk ke tab **Perangkat → Perbarui firmware → Aplikasi pihak ketiga (rpk)**.
4. Pilih **`WatchKeep.rpk`** → setelah muncul **"File aplikasi valid!"**, tekan **Pasang** sampai **100% ("Pembaharuan berhasil")**.
5. *(Opsional)* Setelah terpasang, kamu bisa menonaktifkan Notify dan mengaktifkan kembali **Mi Fitness** untuk pemakaian harian.

---

## Cara Penggunaan Sehari-hari

1. Buka **WatchKeep** di HP → tekan **`+ CATATAN BARU`** (atau **Share teks** dari aplikasi lain ke **WatchKeep**).
2. Tulis judul & isi catatan, pilih warna kartu, centang **Mode Checklist** / **Pin** bila perlu, lalu tekan **`SIMPAN & UPLOAD`**.
3. Buka **WatchKeep** di **Xiaomi Watch S4** → tekan **`SYNC DARI HP`** (catatan & rumus langsung tersimpan offline di jam!).
4. Tap kartu catatan untuk membaca:
   - Gunakan bar **`−` · `100%` · `+`** di layar jam untuk **Zoom Out / Zoom In** rumus LaTeX (`65%`–`200%` + geser 2D dengan jari) maupun teks/checklist (`70%`–`155%`), dan tap angka persen untuk reset ke `100%`.
   - Tap **`FULL`** saat membaca rumus LaTeX untuk tampilan **Fullscreen 466×466** dengan zoom & geser 2D layar penuh, **`TEKS` / `RUMUS`** untuk ganti mode tampilan, **`◀` / `▶`** untuk pindah catatan, atau tap baris checklist untuk mencentang langsung di jam.

---

## Project Xiaomi Watch S4 Lainnya

- **NothingAI (AI Chat Model GPT):** [Nurdiansyah-Pratama/NothingAI](https://github.com/Nurdiansyah-Pratama/NothingAI)
- **GeminiAI (AI Chat Model Gemini):** [Nurdiansyah-Pratama/AI-for-smartwatch](https://github.com/Nurdiansyah-Pratama/AI-for-smartwatch)
- **WatchNav (Navigasi Google Maps + Peta Jalur Live):** [Nurdiansyah-Pratama/Navigation-For-Smartwatch](https://github.com/Nurdiansyah-Pratama/Navigation-For-Smartwatch)
- **WatchVault (Simpan QRIS, Tiket QR & Foto Offline):** [Nurdiansyah-Pratama/WatchVault-Xiaomi-Watch-S4](https://github.com/Nurdiansyah-Pratama/WatchVault-Xiaomi-Watch-S4)
