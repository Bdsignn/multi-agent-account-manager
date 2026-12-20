# Multi Muse

Pengelola akun dan ruang kerja AI untuk Windows. Dikembangkan dari [Multi-Agent Account Manager Community Edition v0.9.5](https://github.com/ldjx7/multi-agent-account-manager/tree/v0.9.5). [Komunitas Telegram](https://t.me/airdropnexgenid) · [Rilis Multi Muse](https://github.com/Bdsignn/multi-agent-account-manager/releases) · [Lisensi](LICENSE)

## Mulai menggunakan aplikasi

Gunakan Windows 10 atau 11 x64 dengan [Microsoft Edge WebView2 Runtime](https://developer.microsoft.com/microsoft-edge/webview2/). Jika memakai paket portabel, ekstrak semua berkas ke satu folder dan buka **Multi Muse.exe** di dalamnya. Profil akun disimpan terpisah dari aplikasi asal di folder data pengguna Windows. Menghapus program tidak menghapus profil.

1. Pilih ChatGPT, Gemini, Grok, atau Instinct di layar pertama. Buka **+** untuk layanan lain. ChatGPT dan Dot memiliki entri terpisah. Kemampuan setiap layanan dan ketersediaan login mengikuti penyedianya.
2. Di **Tambah situs AI**, tempel URL HTTPS. Pengenalan nama dan ikon memakai katalog lokal 18 layanan. Untuk domain lain, periksa nama hasil deteksi dan ubah bila perlu. Aplikasi menampilkan inisial bila logo tidak tersedia. Penambahan situs membuka tampilan web dan tidak membuat integrasi API.
3. Buka **+ → Lokasi browser** atau **Pengaturan → Lokasi browser**. Cari negara atau wilayah, pilih di daftar atau peta, lalu tekan **Aktifkan lokasi**. Saat aktif, pemilihan berikutnya langsung diterapkan. Gunakan **Gunakan lokasi perangkat** untuk kembali.
4. Lokasi berlaku sampai proses aplikasi ditutup, termasuk tab akun yang baru dibuka. Situs perlu izin lokasi dan mungkin harus meminta ulang posisi. Peta memakai titik perwakilan per wilayah. IP, zona waktu, GPS sistem dan permintaan API di luar WebView2 tidak berubah.
5. Pengaturan bahasa menyediakan bahasa Indonesia, Inggris, dan Mandarin. Sebagian pesan dinamis bawaan serta konten layanan masih menggunakan bahasa asal.

## Pengembangan

Gunakan Node.js 24, Rust stable, Visual Studio Build Tools dengan Desktop development with C++ dan Windows SDK. Jalankan dari direktori utama.

```powershell
npm ci
node --test tests/multi-muse.test.mjs
npm run build
node scripts/fetch-sing-box.mjs --targets x86_64-pc-windows-msvc
npm run tauri -- build --target x86_64-pc-windows-msvc --bundles nsis --config src-tauri/tauri.desktop.conf.json
```

Installer Tauri ada di direktori target Rust, di bawah release/bundle/nsis. Untuk pengembangan gunakan npm run tauri -- dev. Paket lintas platform Windows GNU dapat dikemas menggunakan skrip NSIS tambahan dalam direktori packaging bila WebView2Loader.dll dan sing-box.exe sudah tersedia.

| Berkas | Fungsi |
| --- | --- |
| src/multi/appearance.css | Warna, ukuran, fokus, dan panel adaptif |
| src/multi/sites.ts | Daftar layanan, logo, dan pencocokan nama domain |
| src/locales/id.ts | Terjemahan antarmuka |
| src/multi/location.ts | Panel lokasi yang dimuat saat dibuka |
| src/multi/regions.json | Nama dan bentuk peta lokal untuk 250 negara dan wilayah |
| src-tauri/src/browser_location.rs | Status lokasi dan penerapan di WebView2 |
| src-tauri/src/updater.rs | Pemeriksaan rilis milik fork |

Mode hemat sumber daya aktif secara default untuk profil baru. Mode ini melewati pembuatan efek lensa dan buram. Profil lama tetap mengikuti pengaturannya. Angka perubahan CPU, RAM, dan kecepatan mulai memerlukan pengukuran di komputer Windows yang sama.

## Server dan pembaruan

Aplikasi memakai konfigurasi server yang disediakan kode sumber. Alamat bawaan untuk DIEHAO_SERVER_URL dan MAAM_RELAY_URL kosong pada edisi publik. Pengelola yang memiliki alamat layanan dapat menyediakannya saat build. Pembaruan otomatis memakai rilis repositori Bdsignn/multi-agent-account-manager dan memerlukan versi lebih baru. Build lokal tidak membuat rilis publik.

Lihat [NOTICE](NOTICE) untuk atribusi dan perubahan, [dokumentasi sumber](README.upstream.md) untuk materi asli serta [panduan bahasa Inggris sumber](README.en.md) untuk referensi fitur. Tautan rilis dan komunitas pada dokumentasi sumber merujuk ke proyek asal.
