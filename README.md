# BBMe 1.0 — demo Android
Proyek independen berdasarkan PinChatUI.kt dari pengguna; bukan BBM resmi atau modifikasi APK BBM. Identitas, palet teal/navy, dan ikon baru.
## Build
Buka folder ini pada Android Studio dengan JDK 17, Android SDK 35, Gradle 8.9, dan akses repositori Google/Maven. Sync Gradle, lalu Build > Build APK(s). Atau dengan Gradle 8.9 terpasang: gradle :app:assembleDebug. Gradle wrapper tidak disertakan. APK belum dibangun atau diuji karena lingkungan pembuatan tidak memiliki Android SDK/Gradle.
## Fitur demo
Chat lokal, PIN contoh, grup lokal, D/R berbasis timer, PING simulasi, broadcast, profil foto, timeline/like, emoji/stiker, mini game, channels, panggilan simulasi, pemilih file lokal, lokasi dan uang simulasi; Story foto/video lokal dengan validasi durasi video maksimal 30 detik. Data sementara selama sesi; tidak ada komunikasi antar HP. Tidak meminta izin internet, kamera, mikrofon, atau notifikasi lain.
## Tahap selanjutnya
Implementasi server signaling WSS terautentikasi, WebRTC DataChannel dan panggilan, penyimpanan Room, PIN unik, identitas dan enkripsi terverifikasi, transfer file, antrean offline, sinkronisasi story/grup/profil, serta pengujian dua HP. Jangan gunakan sebagai aplikasi komunikasi rahasia atau transaksi nyata.
