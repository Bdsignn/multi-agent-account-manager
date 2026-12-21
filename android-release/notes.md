## Multi Muse 0.9.11 untuk Android ARM64

Versi uji untuk masalah Google Drive yang masih menampilkan **Connect** sesudah kembali dari browser. Pasang sebagai pembaruan tanpa menghapus data.

- Multi Muse membuka halaman resmi Muse di Chrome bila tersedia agar login Muse, izin Google, dan penyelesaian koneksi berlangsung di browser yang sama.
- APK memeriksa ulang halaman konektor saat kembali dari Chrome. Pemeriksaan juga mencakup kunjungan langsung ke Chrome dan halaman yang dipulihkan dari memori.
- APK mempertahankan tombol Connect bawaan Muse. Status terhubung mengikuti data dari Muse. Pemilihan email saja belum membuktikan akses Drive.

## Cara menguji

1. Di aplikasi, buka **Settings → Connectors** pada akun dan agen Muse yang ingin digunakan.
2. Jika Drive sudah terhubung di Chrome, pertahankan koneksinya. Jika belum, gunakan **Connect** di situs Muse dalam Chrome dengan akun dan agen yang sama. Selesaikan izin sampai Muse mengonfirmasi koneksi.
3. Kembali melalui Aplikasi Terbaru. Periksa **Settings → Connectors** di APK, lalu minta Muse menemukan satu berkas uji yang tidak sensitif. Jika status belum berubah, simpan draf dan tekan **Refresh** sekali.

## Hasil pemeriksaan

Lulus 235 pemeriksaan Kotlin, 11 tes Node, 26 skenario halaman, dan 11 simulasi dua sesi browser. Tanda tangan APK cocok dengan build sebelumnya. Koneksi Google Drive pada HP fisik masih memerlukan verifikasi.
