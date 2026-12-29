# LokaGPS

Aplikasi Android native untuk **mock location** yang bisa berjalan terus (screen off / background / setelah UI crash) dengan dua mode:

- **Normal** — kunci GPS di satu titik lokasi, bisa dipindah saat sesi aktif.
- **Routes** — rute A → B ala Google Maps: cari tempat, pilih alternatif rute, waypoint, mode Jalan/Kendaraan, `One Trip` / `Roundtrip` dengan jumlah `Times`, speed slider 0–150 km/jam, `Enhance Realism`, dan `Hold At End`.
- **My Favorites** — simpan titik (`Location`) dan rute (`Route`) secara lokal.

Stack: Kotlin, Jetpack Compose + Material 3, MapLibre (OpenFreeMap/OSM), Valhalla routing, Photon geocoding, Room, kotlinx.serialization.

## Menjalankan

Prasyarat: JDK 17, Android SDK 35, perangkat/emulator Android 8+ (API 26+).

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Setup pertama kali (wajib untuk mock location)

1. Aktifkan **Developer options** di HP.
2. Buka **Developer options → Select mock location app → LokaGPS**.
3. Buka aplikasi → chip perisai (**Perlindungan**) → lengkapi:
   - Izin lokasi
   - Izin notifikasi
   - Optimasi baterai dimatikan
   - Alarm & pengingat diizinkan
4. Sangat disarankan menjaga **Hold At End = ON** bila sesi ditinggal tanpa pengawasan. Dengan OFF, mock memang dilepas saat rute selesai.

## Arsitektur anti-putus

```
:ui         Compose, MapLibre, search, routing, favorites
:injector   MockService (foreground) — pemilik LocationManager test providers,
            fallback fix terakhir 1 Hz, wake lock, watchdog, notification
:engine     EngineService — simulasi murni + checkpoint atomik tiap tick
:watchdog   alarm heartbeat + boot/update receiver
```

- **UI crash** tidak menyentuh mock.
- **Engine crash** → injector tetap menyuntikkan fix terakhir (speed 0, timestamp baru) sambil menyalakan ulang engine dari checkpoint.
- **Injector crash** → `START_STICKY` + alarm watchdog menyalakan ulang service; service menyuntikkan fix terakhir dulu sebelum memulihkan engine.
- **Checkpoint rusak** → tetap menahan fix terakhir dan memberi peringatan; mock tidak dilepas otomatis.
- Mock hanya dilepas saat **Stop** eksplisit atau rute selesai dengan **Hold At End OFF**.

## Penyedia online (prototipe)

- Peta: `https://tiles.openfreemap.org/styles/liberty`
- Geocoding: `https://photon.komoot.io`
- Routing: `https://valhalla1.openstreetmap.de` (Valhalla, costing `auto` / `pedestrian`, alternatif hingga 2 rute)

Endpoint publik dipakai untuk prototipe dan bisa dibatasi/berubah. Untuk produksi, ganti URL/penyedia di repository (`ValhallaRoutingRepository`, `PhotonGeocodingRepository`, style URL di UI) atau self-host.

## Batasan

- Tanpa root, lokasi tetap ditandai `isMock` oleh Android; aplikasi anti-mock tetap bisa mendeteksinya.
- Force stop dari Settings, izin mock yang dicabut, baterai habis, atau kernel/ROM failure tidak bisa dilawan oleh aplikasi biasa.
- Resume otomatis setelah reboot bersifat best-effort dan bergantung pada ROM.
- Belum termasuk: multi-destination terpisah, hindari tol, lalu lintas real-time, navigasi suara, peta offline penuh, sinkronisasi cloud.
