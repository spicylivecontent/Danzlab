# DansLab – Android + Rust

En svensk Android-prototyp för API-baserade, granskade icke-sexuella videor med valbar dansfiltrering och valbar minsta och högsta längd (standard: 15 minuter och uppåt).
Videonalyserna körs lokalt och är **helt separata** från Bluetooth-kontrollen.

## Vad ingår?
- Förinstallerad, kostnadsfri Wikimedia Commons-källa med ett litet urval längre, fritt licensierade dansframträdanden. Katalogmetadatans licens kontrolleras; källan och licensen visas i spelaren. Inga videofiler bäddas in i APK:n. Via **Gratis dansvideor (Wikimedia)** behövs varken API-nyckel eller egen server.
- Videokatalog över HTTPS. Endast innehåll klassificerat som `nonsexual_dance` eller `nonsexual_video` med känd positiv längd hämtas; spelaren kontrollerar dessutom den faktiska rapporterade videolängden mot det valda filtret. Standard är 15 minuter och uppåt, enbart dans och längsta först.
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

## Danzlab 0.6: bibliotek, kategorier och filter
Appen har fem sidor: Bibliotek, Spelare, Källor, Enhet och Filter. Skriv flera dansstilar separerade med komma eller semikolon och tryck **Spara kategorier**. Upp till 40 sparade kategorier lagras lokalt. Tryck på en sparad kategori för att lägga till eller ta bort den som aktivt filter; flera kan vara aktiva samtidigt. Håll inne en kategori för att ta bort den från den sparade listan. **Rensa kategorier** behåller de sparade kategorierna. Metadata matchas av Rust, inte av en semantisk klassificerare av själva videobilden.

### Styr filtreringen direkt i appen
Öppna **Filter** eller **Alla filter** i biblioteket. Slå av **Visa bara dansvideor** om du vill söka i andra icke-sexuella kategorier. Välj minsta och högsta längd (0 eller tomt = ingen vald gräns; giltig positiv känd videolängd krävs), flera kategorier med alla- eller någon-matchning, inkluderade och uteslutna ord/fraser i titel och dansstil, vilka källor som ska visas samt sortering. Alla inkluderade ord kan behöva matcha eller bara något; uteslutna ord går alltid före. Välj längsta, kortaste, titel A–Ö/Ö–A eller en slumpmässig ordning. Tryck **Spara och visa resultat**. Inställningarna lagras på telefonen. **Återställ till standard** återställer standardlängden 15 minuter, alla källor och längsta först, och behåller listan med sparade kategorier. En extern källa kan fortfarande ha egna begränsningar, och visas endast om den skickar kompatibla data. Innehållsklassificeringen och grundläggande HTTPS-validering kan inte stängas av.

## Videokällor och GitHub-moduler
På fliken **Källor** kan du klistra in en HTTPS-adress, hämta och spara den, samt hantera **Mina källor**. **Hämta alla** sammanfogar de sparade katalogerna och Wikimedia utan dubbletter. Källan kan vara ett blandat video-API, inte bara en danstjänst. Appen läser metadata och visar klassificerade icke-sexuella videor som matchar dina sparade filter. Dansfiltret är valbart.

Välj **Installera GitHub-källa / modul**, klistra in ett offentligt repos HTTPS-adress (även .git går bra), tryck **Undersök**, granska adress och modulkonfiguration och godkänn. Danzlab letar efter en fil i repots rot som heter `danzlab.json`:

```json
{"schema":"danzlab-source-v1","name":"Min danskälla","catalog":"api/catalog.json"}
```

En driftad tjänst kan istället ange `"endpoint": "https://din-server.se/v1/videos"` (utelämna då catalog). Katalogfilen måste följa det dokumenterade videoformatet. Utan manifest kontrolleras `catalog.json` och `api/catalog.json`. GitHub-JSON-filer är begränsade till 1 MB. Det egna repot har en avsiktligt tom testkatalog.

### Anslut ett färdigt API utan att skriva kod
Välj **Källor → Anslut färdigt API** och ange en HTTPS-URL som returnerar JSON. Appen undersöker svarets struktur och föreslår en fältmappning. Du kan ändra den i appen, testa och spara en intern adapter. Detta stöder blandade videokataloger, även sådana utan exakt Danzlab-schema. Direkt spelbara HTTPS-videolänkar och numerisk längd (sekunder, millisekunder eller minuter) krävs. API:er som kräver inloggning, DRM eller särskilda spelare stöds inte automatiskt.

Du kan mappa ett fält som har värdet `nonsexual_dance` eller `nonsexual_video`, **eller** både kategorifält och innehålls-/åldersklassning (t.ex. `dance` och `general`). Okänd innehållsklassning filtreras bort. Annan klassificerad icke-sexuell kategori kan visas när dansfiltret är avstängt. Kontroll sker på metadata, inte faktisk visuell innehållsanalys. Använd bara källor vars klassificering du litar på.

### API-adaptermoduler som installeras inuti Danzlab
Ett API med annan JSON-struktur kan paketera sin fältmappning i repots `danzlab.json`:

```json
{
  "schema": "danzlab-adapter-v2",
  "name": "Min dansadapter",
  "endpoint": "https://example.org/dance",
  "mapping": {
    "items": "data.results",
    "title": "name",
    "stream_url": "media.url",
    "duration_seconds": "duration",
    "content_class": "classification",
    "dance_style": "style"
  }
}
```

Fälten är relativa JSON-nyckelvägar med punktnotation; `items` kan vara `$` om svaret är ett array i roten. `dance_style` är valfritt. `items`, `title`, `stream_url` och `duration_seconds` krävs. Använd `content_class` för den explicita klassificeringen `nonsexual_dance` eller `nonsexual_video`, eller `category` och `safety_rating` för en blandad katalog. Exempel: `"category":"category","safety_rating":"rating"`. `duration_unit` kan vara `seconds`, `minutes` eller `milliseconds`. Modulen kan inte sätta en konstant klassificering, köra script eller ändra dina valda filter. Adressen i exemplet är en platshållare. Modulen sparas inuti appen efter ditt godkännande, visas i Mina källor, och kan tas bort där. En godtycklig källkodsrepo kan inte automatiskt omvandlas till en fungerande adapter och behöver ett driftat API.

### Installera publicerade Android-appar från GitHub
För ett repo som publicerar färdigbyggda APK-filer: **Källor → Installera GitHub-app → Lägg till repo**. Välj en APK i senaste stabila releasen (upp till 100 MiB). Godkänn hämtningen, granska version, app-ID, SHA-256 och information om signeringscertifikatet. Appen kontrollerar GitHubs SHA-256 när den finns, visar när den saknas, och använder Androids vanliga paketinstallerare. Du måste själv godkänna systemets installationsruta och eventuellt först tillåta installation från Danzlab. APK-filen installeras som en **separat Android-app**, aldrig som exekverbar kod i Danzlab. Inga ZIP-filer, källkodsskript, split APK-paket eller tysta installationer stöds. Danzlabs eget paket kan inte ersättas via denna funktion. En checksumma eller signatur är inte en säkerhetsgranskning. Installera endast APK-filer från betrodda utgivare; stäng gärna av tillståndet för installation från okända källor efteråt.

## Direkt Bluetooth för Solace Pro
GitHub-byggflödet hämtar SDK-version 1.7.0 direkt från Lovenses officiella nedladdningslänk och kompilerar SDK-adaptern utan att lägga SDK-filen eller en token i Git-repot. Innehållet i SDK:t kan vara föremål för Lovenses villkor. Appen kräver fortfarande en personlig utvecklartoken som anges i gränssnittet; använd knappen **Skaffa utvecklartoken**. Manuell kontroll beror på vilka kommandon som rapporteras av enheten. Fysisk testning krävs.
1. Hämta Lovenses officiella Android SDK (AAR) från [SDK-dokumentationen](https://developer.lovense.com/docs/native-sdks/android-native-sdk) och lägg den som `app/libs/lovense.aar`.
2. Ta din egen utvecklartoken från Lovenses utvecklarportal. Den ska inte läggas in i källkod eller skickas till någon annan.
3. Kör `python3 tools/prepare_sdk.py`. Skriptet läser klassnamn ur AAR och skapar Java-adaptern. Bygg därefter APK på nytt med `bash tools/build_android.sh`.
4. Välj Bluetooth i appen, bevilja behörighet, ange token och välj din Solace Pro. Appen begär inga kommandon automatiskt från videoanalysen.
5. Manuell kontroll blir tillgänglig endast om SDK:t rapporterar det dokumenterade THRUST-kommandot. Om modellen/firmware har en annan kommandolista stannar appen i anslutningsläge; den gissar inte protokollet.
6. Manuell nivå är begränsad till 0–20 och stoppsignal begärs efter 1,8 sekunder, vid STOPP eller när sidan lämnas. Det är inte en garanti: vid avbruten Bluetooth eller appavslut ska enhetens fysiska avstängning användas.

SDK-adaptern byggs i GitHub Actions med det officiella SDK:t. **Fysisk testning med hårdvaran har inte genomförts.** Kontrollera SDK:ts demoprojekt och kommandostöd innan fysisk testning. Anpassa vid ändrade klassnamn eller metodsignaturer; demobygget kräver inte AAR. Lovenses SDK kräver egen token och kan kommunicera med sina tjänster oberoende av att analysen är lokal.

## Rust-tester
```sh
cargo test --manifest-path rust/Cargo.toml
cargo test --manifest-path api/Cargo.toml
```
Testerna omfattar bildförändring, ljusförändring, tystnad, enkel rytm och längdfilter.
GitHub Actions kör Rust-tester, lokala Android-enhetstester och verifierar debug-APK:ns signatur.

## Integritet och begränsningar
Ljudanalys kräver Android-behörigheten RECORD_AUDIO och läser endast spelarens aktiva ljudsession (Visualizer). Det är inte mikrofonanalys. Inga ljudprover lagras. BPM och rörelsegrad är heuristiska, inte exakta. API-adressen sparas lokalt; token lagras inte av DansLab. SDK:t kan ha egna lagrings- och nätverksbeteenden. Videoservern som du väljer får vanliga streamingförfrågningar.
