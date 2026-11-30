# Text Editor

![Logo Text Editor](artwork/logo.png)

Editor teks untuk Android yang dibuat dengan Kotlin, Jetpack Compose, dan Material 3. Pola arsitekturnya MVVM: `EditorViewModel` memegang seluruh state tab, sementara UI hanya mengirim aksi dan mengamati `StateFlow`/`SharedFlow`.

Aplikasi ini tidak meminta izin penyimpanan. Semua berkas dibuka dan disimpan lewat Storage Access Framework (SAF).

## Fitur

- **Multi-tab** sampai 20 tab, masing-masing punya riwayat undo/redo, posisi kursor, dan posisi scroll sendiri.
- **Autosave draf** ke penyimpanan internal aplikasi. Saat aplikasi dibuka lagi, tab, isi teks, bahasa, dan mode tampilan dipulihkan.
- **Syntax highlighting** untuk Kotlin, Java, JSON, XML/HTML, CSS, JavaScript, Python, dan Markdown. Bisa dipilih otomatis dari ekstensi atau ditentukan manual lewat status bar. Highlight otomatis dimatikan untuk berkas di atas 200 KB.
- **Cari & ganti** dengan opsi case-sensitive dan kata utuh, lengkap dengan navigasi hasil dan hitungan kecocokan.
- **Pratinjau Markdown** dengan tiga mode: Edit, Preview, dan Split. Split memakai tata letak berdampingan di layar lebar dan bertumpuk di layar sempit. Parser Markdown dan perender `AnnotatedString` ditulis sendiri, tanpa WebView.
- **Ekspor PDF** memakai `PdfDocument` bawaan Android. Heading, kutipan, dan blok kode diberi gaya berbeda; batasnya 500 halaman.
- **Terima berkas dari aplikasi lain** lewat intent filter `ACTION_VIEW` untuk berkas teks, JSON, XML, JavaScript, dan YAML, serta `ACTION_SEND` untuk teks atau berkas dari menu Bagikan.
- **Pengaturan**: ukuran font 10–28 sp, tema sistem/terang/gelap, word wrap, dan tampilan nomor baris.
- Status bar menampilkan nomor baris/kolom, jumlah kata, jumlah karakter, bahasa, dan jenis line ending (LF atau CRLF).

Semua teks UI ada di `app/src/main/res/values/strings.xml`.

## Teknologi

| Komponen | Versi |
| --- | --- |
| Kotlin | 2.0.20 |
| Android Gradle Plugin | 8.5.2 |
| Compose BOM | 2024.09.00 |
| Material 3 | dari Compose BOM |
| androidx.core:core-ktx | 1.13.1 |
| androidx.activity:activity-compose | 1.9.2 |
| androidx.lifecycle | 2.8.6 |
| androidx.datastore:datastore-preferences | 1.1.1 |

Min SDK 24, target SDK 34, Java 17. Versi aplikasi `0.6` (versionCode 2).

Dependensi hanya pustaka AndroidX resmi. Parser Markdown, pewarna sintaks, dan ekspor PDF dibuat sendiri supaya tidak menambah pustaka pihak ketiga.

## Build

Butuh Android Studio atau Android SDK dengan API 34 dan JDK 17. Buat `local.properties` di akar proyek jika belum ada:

```properties
sdk.dir=/path/ke/Android/Sdk
```

Lalu:

```bash
./gradlew :app:assembleDebug      # APK debug
./gradlew :app:assembleRelease    # APK release
./gradlew test                    # bila ada tes
```

Untuk menghasilkan APK release yang ditandatangani, siapkan `keystore.properties` di akar proyek:

```properties
storeFile=/path/ke/texteditor-release.jks
storePassword=...
keyAlias=texteditor
keyPassword=...
```

Berkas keystore dan `keystore.properties` sengaja tidak disimpan di repo. Tanpa keduanya, `assembleRelease` memakai debug signing supaya APK tetap bisa dipasang. Dengan keduanya, APK memakai sertifikat rilis.

## Tes dan CI

Tes unit berjalan di JVM tanpa emulator: `./gradlew :app:testDebugUnitTest`. Cakupannya meliputi parser Markdown, riwayat undo/redo, pencarian dan penggantian, serta kompatibilitas sesi lama. Tes instrumented untuk jalur DataStore + berkas draf ada di `src/androidTest` dan dijalankan di perangkat atau emulator.

GitHub Actions menjalankan tes unit dan `assembleDebug` pada setiap push ke `main` serta pull request. Workflow release dipicu oleh tag `v*`: ia menjalankan tes, membangun APK rilis dengan fallback debug signing, memverifikasi tanda tangannya, lalu membuat GitHub Release. Tidak ada repository Secrets yang perlu diisi; workflow hanya memakai `GITHUB_TOKEN` bawaan GitHub.

Catatan: APK dari CI memakai sertifikat debug, jadi tidak bisa menimpa instalasi lama yang memakai sertifikat rilis. Uninstall dulu kalau mau pindah ke build CI. Rilis lokal dengan `keystore.properties` tetap memakai sertifikat produksi.

Cara membuat rilis berikutnya: `git tag v0.9 && git push origin v0.9`.

## Struktur utama

```
app/src/main/java/com/example/texteditor/
├── MainActivity.kt              # entry point + penanganan intent masuk
├── data/                        # model, DocState, repositori DataStore, baca/tulis SAF
├── export/PdfExporter.kt        # tata letak dan penulisan PDF
├── markdown/                    # model blok + parser Markdown
├── syntax/                      # deteksi bahasa + tokenizer
├── ui/                          # Scaffold, editor, pratinjau, tab bar, tema
└── viewmodel/EditorViewModel.kt # state tab, autosave, highlight, find, PDF, intent
```

## Batasan

- Berkas dibaca sebagai UTF-8 ketat; berkas lebih dari 5 MB ditolak dan berkas di atas 1 MB memicu peringatan.
- Teks dinormalisasi ke LF di memori; CRLF dikembalikan saat menulis jika berkas asal memakai CRLF.
- Pratinjau Markdown memotong dokumen di atas 200.000 karakter dan menampilkan pemberitahuan.
- Ekspor PDF berhenti di halaman ke-500 dan menandainya lewat pesan snackbar.

## Unduh

APK release yang sudah ditandatangani tersedia di [GitHub Releases](https://github.com/arifstia/text-editor-android/releases/latest).
