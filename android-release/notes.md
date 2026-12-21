## Multi Muse untuk Android ARM64

Versi uji ini memperbaiki masalah saat tombol **Connect** di Muse membuka beranda sehingga permintaan izin penyedia hilang.

- Google, Microsoft, dan relay OAuth yang memenuhi pemeriksaan dibuka dengan permintaan asli di tab browser dari Multi Muse. Aplikasi mengutamakan Chrome.
- Konektor yang menggunakan jendela dalam aplikasi tetap memakai profil Muse dan jendela asal.
- Aplikasi tidak menambahkan tombol baru atau mengubah label Connected. Penyedia tetap menentukan akses.
- Formulir POST dan tahap pemilihan akun yang tidak dapat diteruskan dengan aman bisa memerlukan proses melalui situs resmi Muse.

## Pengujian

471 pemeriksaan Kotlin, 11 tes Node, 31 kasus halaman Chromium, dan 15 simulasi dua sesi lulus. Simulasi memeriksa pembacaan data uji dengan izin dan penolakan tanpa izin. Belum ada pengujian akses produksi di HP fisik.

## Cara memeriksa

Pasang APK sebagai pembaruan lalu tekan **Connect** di Muse. Selesaikan persetujuan penyedia dan kembali ke percakapan yang sama. Contoh untuk Drive, minta Muse membaca isi berkas uji yang telah diizinkan tanpa memberi tahu isinya. Jangan kirim kode masuk atau data pribadi.

SHA-256 `2dafd2ac19e934e70c20b906f6c2eb4ece0c293a0415d232f3d97e661f54624d`
