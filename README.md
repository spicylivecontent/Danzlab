# DansLab – Android + Rust

En svensk Android-prototyp för API-baserade, granskade dansvideor (minst 15 minuter).
Videonalyserna körs lokalt och är **helt separata** från Bluetooth-kontrollen.

## Vad ingår?
- Förinstallerad, kostnadsfri Wikimedia Commons-källa med ett litet urval längre, fritt licensierade dansframträdanden. Katalogmetadatans licens kontrolleras; källan och licensen visas i spelaren. Inga videofiler bäddas in i APK:n. Via **Gratis dansvideor (Wikimedia)** behövs varken API-nyckel eller egen server.
- Videokatalog över HTTPS. Endast innehåll märkt `nonsexual_dance` med minst 900 sekunders längd antas; spelaren kontrollerar dessutom den faktiska rapporterade videolängden. Längsta klippen visas först.
- Android-spelare med paus, sökning, föregående/nästa video.
- Rust/JNI: förändring mellan videorutor, ljudnivå, transienta ljud och ett grovt estimat av BPM utifrån ljudenergin. Rörelsegrad mäter bildförändring, inte specifika kroppsdelar eller pose.
- Separat direkt Bluetooth-integration via Lovenses officiella Android SDK, som kräver AAR och egen utvecklartoken. Demobygget utan SDK spelar video men kan inte ansluta/styra enheten.
- Ett eget Rust-API med en tydlig katalogadapter. Ingen vuxenleverantör, scraper, striptease-kategori eller video-till-enhet-automatik ingår.

## Bygg en Android-APK
Krav: JDK 17, Android SDK 35, Build Tools 35.0.0, NDK 27.2.12479018, Rust/Cargo, Gradle 8.9, Python 3.

```sh
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk --locked
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.2.12479018"
bash tools/build_android.sh
```

Byggresultat: `app/build/outputs/apk/debug/app-debug.apk`. Installera debug-APK på Android om du litar på källkoden. Alternativt: lägg projektet i ett eget privat GitHub-repo och kör workflow **Build Android demo**; ladda ner artefakten.
Ingen APK har byggts i leveransmiljön eftersom Rust och Android SDK/Gradle saknas där.

## Kör det egna Rust-API:et
```sh
cd api
cargo run --release
```
API: `GET /v1/videos`. Standardport 8080, endast loopback. Sätt en vanlig HTTPS-reverse proxy framför tjänsten för att använda den från Android. Konfigurera `DANSLAB_CATALOG` om manifestet har annat namn.
`api/catalog.json` är avsiktligt tomt: exempelvideor eller licensierade medier medföljer inte. Lägg bara in material som du har rätt att streama och som har verifierats som icke-sexuell dans.

En post i manifestet:
```json
{
  "id": "jazz-001",
  "title": "Jazz – 20 min dansklass",
  "duration_seconds": 1200,
  "stream_url": "https://example.org/your-authorized-dance-video.mp4",
  "content_class": "nonsexual_dance",
  "dance_style": "Jazz"
}
```
Länken ovan är en platshållare, inte en riktig video. Android kräver en direkt spelbar HTTPS-länk och API-formatet `{"videos":[...]}`.

## Anslut videokällor i appen
På fliken Videor klistrar du in API-adressen och trycker **Hämta**. Välj **Spara källa** för att ge den ett namn. **Mina källor** öppnar sparade API:er eller tar bort en källa. **Hämta alla** sammanfogar de sparade katalogerna, utan dubbletter och med 15-minutersfiltret kvar. Det behövs ingen kodändring för ett API som redan följer kontraktet. Skriv kategorin direkt i sökfältet, t.ex. "hiphop, salsa". Rust matchar vanliga svenska/engelska kategorisynonymer och metadata från katalogen. Okända termer matchas ordagrant i metadata; det är inte en semantisk klassificerare av själva videobilden.

## Importera GitHub-repo direkt i Android
Öppna **Videor → Importera GitHub-repo**, klistra in repots offentliga HTTPS-adress (även .git går bra), tryck **Undersök**, granska den hittade adressen och tryck **Spara och hämta**. Ingen kod från repot körs eller installeras.

Danzlab letar efter en fil i repots rot som heter `danzlab.json` med formatet:
```json
{"schema":"danzlab-source-v1","name":"Min danskälla","catalog":"api/catalog.json"}
```
Om källan är en driftad tjänst kan du istället ange `"endpoint": "https://din-server.se/v1/videos"` (utelämna då catalog). Katalogfilen måste vara granskat dansvideodata enligt kontraktet ovan, som en videos-lista eller ett JSON-array. Utan manifest kontrolleras `catalog.json` och `api/catalog.json`. Endast offentliga repor, HTTPS och JSON-filer upp till 1 MB stöds; ingen GitHub-token krävs. GitHub kan begränsa anropsfrekvensen.

Detta repo innehåller ett testmanifest med en tom katalog, så importflödet kan testas utan mediefiler. Ett vanligt repo med en scraper eller serverkod blir inte automatiskt en fungerande katalog – den måste leverera ett kompatibelt, granskat dansvideo-API.

## Adaptrar från GitHub
För kompatibla, tillåtna dansvideokällor: implementera `DanceCatalog` i Rust-API:t eller bygg en separat adapter som levererar det dokumenterade JSON-formatet. Granska licens, källans villkor och den faktiska katalogen innan publicering. Godtyckliga GitHub-repon laddas inte ner eller körs på Android; det är medvetet för att undvika att okänd kod och nycklar hamnar på telefonen. Appen klassificerar inte video semantiskt – klassificeringen kommer från den granskade katalogen.

## Direkt Bluetooth för Solace Pro
GitHub-byggflödet hämtar SDK-version 1.7.0 direkt från Lovenses officiella nedladdningslänk och kompilerar SDK-adaptern utan att lägga SDK-filen eller en token i Git-repot. Innehållet i SDK:t kan vara föremål för Lovenses villkor. Appen kräver fortfarande en personlig utvecklartoken som anges i gränssnittet; använd knappen **Skaffa utvecklartoken**. Manuell kontroll beror på vilka kommandon som rapporteras av enheten. Fysisk testning krävs.
1. Hämta Lovenses officiella Android SDK (AAR) från [SDK-dokumentationen](https://developer.lovense.com/docs/native-sdks/android-native-sdk) och lägg den som `app/libs/lovense.aar`.
2. Ta din egen utvecklartoken från Lovenses utvecklarportal. Den ska inte läggas in i källkod eller skickas till någon annan.
3. Kör `python3 tools/prepare_sdk.py`. Skriptet läser klassnamn ur AAR och skapar Java-adaptern. Bygg därefter APK på nytt med `bash tools/build_android.sh`.
4. Välj Bluetooth i appen, bevilja behörighet, ange token och välj din Solace Pro. Appen begär inga kommandon automatiskt från videoanalysen.
5. Manuell kontroll blir tillgänglig endast om SDK:t rapporterar det dokumenterade THRUST-kommandot. Om modellen/firmware har en annan kommandolista stannar appen i anslutningsläge; den gissar inte protokollet.
6. Manuell nivå är begränsad till 0–20 och stoppsignal begärs efter 1,8 sekunder, vid STOPP eller när sidan lämnas. Det är inte en garanti: vid avbruten Bluetooth eller appavslut ska enhetens fysiska avstängning användas.

SDK-adaptern är förberedd men **inte kompilerad eller verifierad med det privata SDK:t eller hårdvaran**. Kontrollera SDK:ts demoprojekt och kommandostöd innan fysisk testning. Anpassa vid ändrade klassnamn eller metodsignaturer; demobygget kräver inte AAR. Lovenses SDK kräver egen token och kan kommunicera med sina tjänster oberoende av att analysen är lokal.

## Rust-tester
```sh
cargo test --manifest-path rust/Cargo.toml
cargo test --manifest-path api/Cargo.toml
```
Testerna omfattar bildförändring, ljusförändring, tystnad, enkel rytm och längdfilter.
Utvecklingsmiljön där projektet skrevs hade inte Rust-kompilator eller Android-byggverktyg, så tester och APK-byggning återstår att köra.

## Integritet och begränsningar
Ljudanalys kräver Android-behörigheten RECORD_AUDIO och läser endast spelarens aktiva ljudsession (Visualizer). Det är inte mikrofonanalys. Inga ljudprover lagras. BPM och rörelsegrad är heuristiska, inte exakta. API-adressen sparas lokalt; token lagras inte av DansLab. SDK:t kan ha egna lagrings- och nätverksbeteenden. Videoservern som du väljer får vanliga streamingförfrågningar.
