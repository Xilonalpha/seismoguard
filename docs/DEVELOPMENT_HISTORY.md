# SeismoGuard — monitorizare experimentală offline
Detectează vibrații locale cu accelerometrul, folosind timestampurile senzorului și eliminarea aproximativă a gravitației pe trei axe. Pragurile sunt euristice, necalibrate seismic. Barometrul este informativ. Locația opțională este ultima poziție disponibilă (maximum 5 minute), nu epicentrul. Timpul UTC este aproximat din ceasul sistemului, nu sincronizat GNSS. Nu calculează magnitudinea și nu trimite SMS automat. Nu garantează monitorizarea cu ecranul stins. Nu este sistem de avertizare seismică validat.
## Build
Importă în Android Studio cu SDK 34 și Gradle compatibil cu configurația proiectului. Arhiva originală nu include executabilele Gradle wrapper. Testarea pe telefon și calibrarea cu date seismice independente rămân necesare.

## Etapa 2
Analiză FFT pe 128 eșantioane, fereastră Hann, interpolare temporală, RMS, rata măsurată de eșantionare și raport energetic STA/LTA (1 s / 10 s fără suprapunere). Indicatorii sunt informativi, nu clasifică undele P/S și nu confirmă cutremure. Teste sintetice JVM, nu validare seismologică. APK netestat.

## V3
Grafic experimental XYZ (abatere față de primul eșantion din fereastră, scalare independentă pe axe, nu seismogramă calibrată). Buffer de 1500 eșantioane brute; la declanșare se salvează istoricul disponibil până la declanșare, fără segment ulterior. Export CSV prin FileProvider, numai la cererea utilizatorului. Timp monoton al senzorului, nu UTC. Fișiere private, fără backup automat. Teste JVM WaveformTest; integrarea Android nu a fost compilată. Nu există încă retenție automată a fișierelor, catalog seismic sau clasificare P/S.

## V4
Înregistrare înainte și după declanșare: fereastră ulterioară experimentală de 20 s de la debut, limită 10000 eșantioane, salvare parțială la oprirea normală a serviciului. CSV include timestampul declanșării și UTC aproximativ, plus indicatorul de atingere a duratei (nu garantează lipsa golurilor). O singură înregistrare activă; oprirea forțată a procesului poate pierde datele nesalvate. Catalogul seismic și sincronizarea GNSS rămân neimplementate. APK necompilat.

## V5
Catalog USGS global 24h, la cerere, prin HTTPS; fără transmiterea locației telefonului. Nu confirmă vibrațiile locale. Limită răspuns 8 MB, timeout, erori explicite, deduplicare. Resetare analiză la discontinuitate, înregistrare parțială la gol >500 ms, validare istoric și coordonate, serializare CSV în fundal și fsync. Pragul de gol este experimental. Cinci programe de test JVM executate cu succes (31 verificări declarate); integrarea Android și accesul live USGS nu au fost testate. APK necompilat.

## V6
Catalog selectabil USGS / INGV / EMSC (endpointuri și parsare experimentală, nevalidate live). Corelare orientativă cu ultimul eveniment primit în activitatea curentă: distanță Haversine, fereastră -10..300 s și rază 1000 km; nu confirmă originea seismică. CSV include coordonatele stației când sunt disponibile, precizia, frecvența efectivă, intervalul maxim, jitter și duratele pre/post. Coordonatele lipsă rămân goale. Teste JVM: 43 verificări raportate de cele șase programe de test. APK și parsarea Android org.json netestate. Exportul CSV include locația dacă a fost disponibilă; verificați înainte de distribuire.

## V7
Device-relative covariance polarization and experimental energy onset candidates are exported with recordings. Neither identifies P/S phases. Thresholds 0.5 s / 5 s, ratio 4 and rearm 1.5 are experimental. Duplicate alerts when recording cannot start are suppressed; invalid pressure samples are rejected. Eight standalone Kotlin checks passed; Android build and GNSS synchronization remain unvalidated/not implemented respectively.

## V8 – cataloage FDSN
USGS GeoJSON: https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/all_day.geojson
INGV: https://webservices.ingv.it/fdsnws/event/1/query
EMSC: https://www.seismicportal.eu/fdsnws/event/1/query
GFZ: https://geofon.gfz.de/fdsnws/event/1/query
Ultimele trei utilizează format=text, conform FDSN. Magnitudinea, tipul, autorul și tipul evenimentului sunt păstrate când sunt disponibile. EMSC: CC BY 4.0, https://www.seismicportal.eu/terms.html. Datele sunt raportate separat pe instituții; nu se presupune independența lor. Testul FdsnTextTest: 14 verificări offline cu date de test. Conexiunile live și buildul Android nu sunt validate. WebSocket, cache persistent și asocierea inter-catalog nu sunt implementate.

## V9
SQLite cache (7 days), combined four-source refresh, conservative candidate association (20 s, 30 km, 40 km depth). No authoritative cross-catalog identity. Android build and live endpoints not tested.

## V10
Sincronizare opțională WorkManager la interval nominal de 30 minute, numai cu rețea disponibilă; Android poate amâna execuția. Migrare SQLite 1→2 fără ștergerea evenimentelor, stare per sursă, cache consultabil fără cereri HTTP, serializarea actualizărilor manuale și automate, retry limitat. Nu este avertizare timpurie. WebSocket și GNSS rămân neimplementate.

## V11
- Permission callback verifies actual grants; duplicate service start no longer replaces active notification; stopped service ignores sensor callbacks.
- Catalog parsers reject partially malformed responses; exhausted worker retries report failure.
- ClockAnchor brackets wall-clock read with monotonic clock, rejects future or >60 s old sensor timestamps; UTC remains approximate. Agreement check is available for future drift monitoring, not wired to GNSS.
- ArrivalLocator is a standalone research solver using at least four distinct non-collinear stations, supplied velocity/depth, weighted grid search, residual RMS and boundary flag. No network, UI integration, real picks or validated uncertainty yet. Coordinates are local Cartesian km, not geographic. Never use as an alert.
- Run `bash validation/run.sh` with Kotlin/JDK for 15 deterministic checks. Synthetic picks are test-only. Android build and live catalog tests not run.

## V12 — experimental station timing and exchange
- GPS-provider last known location time paired with elapsed realtime, maximum anchor age 30 s. No active GNSS acquisition; no absolute UTC accuracy claim. Missing values remain blank. Reported elapsed realtime uncertainty is only one component.
- CSV recordings include per-sample GNSS-derived UTC estimate, reported uncertainty component and anchor age.
- StationExchange parses bounded CSV of externally reviewed P picks (`station,latitude,longitude,utc_ms,sigma_s,phase`), rejects duplicate stations and unreviewed phases. Review label is an assertion, not authentication. Local geographic projection limited to 100 km; boundary solutions rejected. Explicit velocity and depth required. Research library only, no UI or network transport yet.
- Validation: `bash validation/run.sh` passed 26 checks (15 existing, 11 new). Android build and live GNSS not tested.

## V13 – import și localizare experimentală
Din meniul catalogului selectați Import stații CSV. Formatul este `station,latitude,longitude,utc_ms,sigma_s,phase`, cu faza `P_REVIEWED` furnizată de cercetător; aplicația nu o verifică independent. Importul este limitat la 64 KiB UTF-8 și 100 stații. Introduceți explicit viteza, adâncimea, raza și pasul modelului. Calculul rulează în fundal. Reziduul RMS nu este o incertitudine geografică. Nu este un sistem de avertizare. 32 verificări JVM trecute; Android și transportul între telefoane rămân nevalidate/neimplementate.

## V14 – flux EMSC experimental
- WebSocket oficial `wss://www.seismicportal.eu/standing_order/websocket`, pornire/oprire din meniul catalogului, oprit la ieșirea din prim-plan.
- TLS, ping la 30 s, reconectare 2–60 s, validare ID/coordonate/timp, salvare SQLite. Nu transmite măsurători locale.
- Mesajele create/update sunt acceptate; ștergerile nu sunt procesate. Identificatorii REST și live nu sunt verificați ca echivalenți; reviziile pot fi suprascrise de sincronizarea REST. Nu este un sistem de avertizare.
- 42 verificări JVM trecute (32 anterioare + 10 noi pentru politica de validare). Parserul JSON live, transportul și integrarea Android nu au fost compilate/testate. Limita mesajului se aplică după recepție; nu limitează alocarea internă OkHttp.

## V15 – authenticated research exchange
SignedStationBatch provides ECDSA SHA-256 signatures, public-key fingerprints, station binding, sequence and freshness checks, and strict CSV validation. It is an offline library, not a network transport. The caller must pin trusted public keys, persist sequence counters atomically and protect private keys; Android Keystore and UI integration are not yet implemented. Signatures establish provenance, not physical accuracy. The 24-hour freshness window is an experimental policy. StationExchange now centers longitude using a circular mean and rejects duplicate station IDs on direct calls. Validation: `bash validation/run.sh` (54 checks passed). No APK or live transport test performed.

## V16 – identitate și import autentificat
Android Keystore P-256, registru SQLite separat, autorizare manuală prin amprentă verificată independent, revocare, import binar SG1 cu limită 67000 octeți și protecție persistentă împotriva replay în aceeași tranzacție cu salvarea. Meniul Stații autentificate permite consultarea identității și importul. Datele nu sunt trimise automat. Revocarea șterge și istoricul secvenței; reautorizarea trebuie tratată ca o nouă relație de încredere. Ultima măsurătoare per stație nu constituie automat un grup seismic. Exportul semnat și transportul LAN nu sunt integrate. Validare JVM: 63 verificări; Android Keystore, SQLite și UI nevalidate pe dispozitiv.

## V17
Export semnat al unei sosiri P revizuite importate (ID-ul trebuie să coincidă cu cheia locală), secvență persistentă înainte de distribuire prin Android Sharesheet, revocare cu păstrarea secvenței și migrare SQLite v1–v2. Localizare din stații autorizate în interval UTC ales explicit (maximum 300 s, minimum patru stații). Nu este asociere automată și nu validează fazele. Fișierele exportate conțin coordonate și rămân temporar în cache până la curățarea acestuia. Revocările efectuate înainte de migrare nu pot fi recuperate. 70 verificări JVM trecute; Android, Keystore, migrarea și transportul nu au fost testate. Nu există încă transport automat LAN.

## V18 – transport LAN experimental
Din meniul stațiilor: generează un secret LAN aleator de 256 biți, distribuie-l privat, autorizează cheia publică a expeditorului prin amprentă verificată separat. Pe receptor selectează recepția și introdu IP-ul local propriu și secretul; pe expeditor selectează transmiterea, IP-ul receptorului, același secret și CSV-ul revizuit. TCP 38471, AES-256-GCM, semnătură ECDSA și protecție persistentă anti-replay. Recepția este unică, cu așteptare 30 s și timeout de citire 5 s; nu există confirmare de acceptare la expeditor, descoperire automată sau serviciu permanent. Nu expune portul la internet. Nu este un sistem de avertizare validat. Testele JVM verifică criptarea și formatul, nu conectivitatea Android.

## V19 – LAN v2
Confirmed encrypted acknowledgements bind a random 16-byte challenge and the exact request to the acceptance result. Both phones must use V19. Receiver handles up to 32 sequential connections during a nominal 60-second session; individual socket operations can extend this interval. Shared-secret holders can forge acknowledgements; this is not individual receiver authentication. Maximum signed payload is 66984 bytes. Transport failures may occur after database commit; do not assume rejection. Counts of transport failures can overlap accepted/rejected counts. No automatic discovery or background listener yet. Android and live phone transport not tested.

## V20 — incertitudine condiționată
Elipsa liniarizată de 95% folosește matricea informației ponderate și elimină timpul de origine ca parametru perturbator. Presupune erori temporale independente, aproximativ normale, viteză și adâncime fixe. Nu include eroarea grilei, a coordonatelor sau a modelului de propagare. Geometria degenerată produce rezultat indisponibil. Recepția LAN limitează timeout-ul de citire la timpul rămas al sesiunii (nu este un termen absolut pentru întregul mesaj). Descoperirea automată nu este implementată în această versiune. APK netestat.

## V21 – descoperire LAN
Android NSD/DNS-SD publică serviciul `_seismoguard._tcp.` numai după bind TCP și îl retrage la terminarea sesiunii. Meniul stațiilor permite căutarea adreselor IPv4 private, cu rezoluție serializată și maximum 64 de nume. Descoperirea nu autentifică stațiile; secretul LAN și registrul de încredere rămân obligatorii. IP-ul descoperit se introduce manual în dialogul de transmitere. Nu există recepție permanentă sau transmitere automată. NSD nu a fost testat pe Android; suita JVM existentă a fost rulată. 

## V22
Selecție directă a stațiilor NSD din interfață, fără copierea IP-ului; eliminarea stațiilor pierdute și ignorarea rezolvărilor tardive. Descoperirea nu autentifică destinatarul. Secretul comun și CSV revizuit rămân necesare. Referințe: https://developer.android.com/develop/connectivity/wifi/use-nsd și https://developer.android.com/develop/background-work/background-tasks/data-transfer-options . Serviciul permanent și coada persistentă sunt încă propuneri. Validare JVM: 95 verificări existente; Android NSD netestat.

## V23
Receptor LAN persistent pornit explicit din meniul stațiilor, serviciu foreground connectedDevice, notificare cu oprire, sesiuni repetate de maximum 300 secunde, anulare cooperativă și păstrarea secretului doar în memorie. Nu repornește automat după terminarea procesului. Android SDK necesar pentru validarea serviciului. Documentație: https://developer.android.com/about/versions/14/changes/fgs-types-required ; https://developer.android.com/develop/background-work/services/fgs/timeout .

### V24 — retransmisie idempotentă LAN
Migrare SQLite 3: amprenta SHA-256 a ultimului mesaj acceptat este salvată atomic cu secvența și măsurătoarea. Doar LAN poate reconfirma ultimul mesaj identic, încă valid și autorizat, fără rescriere. Revocarea șterge amprenta. Importul manual rămâne strict. Expeditorul semnează o singură dată și reîncearcă la IOException de maximum trei ori, cu pauze 500/1000 ms. Refuzurile explicite nu se repetă. Contorul LAN include reconfirmări. Nu există încă o coadă persistentă; o secvență ulterioară poate face imposibilă reconfirmarea celei vechi. Referință: https://aws.amazon.com/builders-library/making-retries-safe-with-idempotent-APIs/ (principiu aplicat local, fără AWS/cloud).

### V25 — Coada persistentă LAN
Mesajele CSV aprobate explicit sunt semnate o singură dată, stocate atomic în directorul noBackup și criptate AES-GCM cu o cheie Android Keystore. WorkManager primește numai UUID-ul, reîncearcă erorile I/O cu backoff exponențial fără plafon de încercări, până la expirarea existentă de 24 h. Mesajele respinse nu sunt retransmise. Meniul permite inspectarea numărului de mesaje și anularea. Recuperarea fișierelor neprogramate se face la deschiderea aplicației. Destinația IP rămâne fixă; ordinea între mesaje diferite nu este garantată, iar receptorul V24 poate respinge secvențe vechi. Confirmarea este bazată pe secretul comun. Android Keystore, WorkManager și transferul fizic necesită teste Android. Nu este un sistem de avertizare validat.
Referință: https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work

### V26 — destinații dinamice LAN
DNS-SD publică amprenta stației în TXT `station`. Selectarea unei stații V26 salvează `station:<sha256>` în coada criptată; fiecare încercare redescoperă IP-ul. Destinațiile IPv4 vechi rămân compatibile. Rezoluția are o fereastră de 15 secunde, urmată de retry WorkManager. TXT nu autentifică destinatarul: folosiți secret distinct per destinatar, verificat separat. Receptorul încă necesită IP local la pornire. Nu traversează NAT sau rețele separate. Android NSD necesită testare fizică.
Referință: https://developer.android.com/reference/android/net/nsd/NsdManager

### V27 — receptor fără IP manual
Socket wildcard (https://developer.android.com/reference/java/net/InetSocketAddress), cu filtrare IPv4 privată atât pentru sursă cât și pentru destinație înainte de citirea mesajului. Recepția persistentă reîncearcă erorile I/O după două secunde. Nu este o restricție la o singură interfață Wi-Fi: VPN sau alte interfețe private pot fi accesibile. Secretul comun și autorizarea semnăturilor rămân obligatorii. Testarea Android și schimbarea DHCP pe dispozitive fizice rămân necesare.

### V28 — Research grouping
User-selected spatial and temporal thresholds, greedy complete-link grouping of latest authenticated reviewed picks, minimum four distinct stations. Haversine distance handles antimeridian. Groups are candidates only; no alert or automatic phase validation. Not DBSCAN, no active-station denominator, may miss overlapping groups. Existing database retains latest pick per station. Research inspiration: https://doi.org/10.1007/s00024-019-02337-7 and https://arxiv.org/abs/1909.08136. Tests use synthetic fixtures only, never production data.

### V29
SQLite v4 adds append-only accepted-pick history keyed by station and signed sequence, indexed by issue time. Migration preserves the latest available legacy pick; overwritten older picks cannot be recovered. Revocation deletes history. Research grouping reads the 24-hour issue-time history, deduplicates identical picks and never counts a station twice in a group. Manual time-window location rejects ambiguous repeated stations rather than choosing arbitrarily. Greedy grouping remains experimental, not DBSCAN or an alert. History has no automatic deletion policy yet. Reference: https://sqlite.org/lang_createtable.html and https://developer.android.com/topic/performance/sqlite-performance-best-practices

### V30 – experimental onset refinement
Variance change-point search on three raw acceleration components around each energy candidate. CSV adds variance ratio and objective improvement at refined sample; neither is a probability or a P/S label. Default search ±1 s, minimum eight samples per side, reject gaps above 100 ms. No model weights or calibrated phase classification included. Research: https://doi.org/10.1093/gji/ggy423 and https://doi.org/10.1029/2020GL088651 (domain adaptation). Synthetic fixtures are tests only.

### V31 — contract experimental de intrare PhaseNet
`PhaseNetInput` pregătește ferestre de 3001 eșantioane la 100 Hz, cu interpolare locală pentru jitter și standardizare pe fiecare componentă. Respinge goluri, canale constante, valori nefinite, ferestre incomplete și rate incompatibile. Intrarea trebuie să fie deja calibrată și orientată ZNE; MotionSample.x/y/z reprezintă aici Z/N/E, nu axele brute ale telefonului. Modulul nu este conectat la fluxul Android și nu execută inferență. Nu include ponderi. Pentru rate mai mari este necesară filtrarea anti-alias înainte de decimare. Pragurile de jitter sunt decizii inginerești, nu validate seismologic.
Surse: https://doi.org/10.1093/GJI/GGY423 ; https://seisbench.readthedocs.io/en/stable/pages/documentation/models/waveform_models.html ; https://seisbench.readthedocs.io/en/stable/pages/models/pretrained_models.html

### V32 — orientare geografică experimentală
GeographicMotion aplică bias și gain măsurate extern, matrice de rotație ENU magnetică și declinație explicită (pozitivă spre est), apoi reordonează ZNE pentru PhaseNetInput. Respinge matricile neortonormale, reflexiile și valorile invalide. Nu presupune calibrare implicită. prepareFixed este numai pentru orientare fixă verificată extern; nu elimină gravitația din accelerație și nu convertește accelerația în viteză. Nu este conectat la serviciul Android, nu include ponderi neuronale și nu validează compatibilitatea instrumentală. Toleranța numerică 0.001 este un criteriu de verificare a matricei, nu precizie instrumentală. Referință: https://developer.android.com/reference/android/hardware/SensorManager

### V33 – achiziție multisenzor
Accelerometrul solicită 100 Hz (10.000 µs), frecvența reală rămâne măsurată. Vectorul de rotație, giroscopul și gravitația sunt opționale. CSV păstrează măsurătorile brute și contextul cauzal cu timestamp separat; datele absente sau mai vechi de 50 ms rămân goale. Matricea este în referința magnetică Android, nu ZNE calibrat. Nu se pretinde inferență PhaseNet. Bufferul brut a fost mărit la 4000 eșantioane. Contextul este limitat la 20000 rânduri pentru memorie. Referință: https://developer.android.com/reference/android/hardware/SensorManager și https://developer.android.com/reference/android/hardware/SensorEvent .

### V33
Requests 100 Hz accelerometer and rotation vector; actual rates remain hardware dependent. Raw samples are preserved; event CSV adds timestamp-matched magnetic ENU raw acceleration and orientation age, blank when unavailable or older than 50 ms. No gravity removal, true-north correction, calibration or PhaseNet inference is claimed. Orientation history is bounded to 90 seconds/20000 frames. Android device validation pending.

### V34
Gravity compensation uses Android's measured/estimated gravity vector and a causal rotation sample, each at most 50 ms old. CSV adds three uncalibrated linear acceleration components (up, magnetic north, magnetic east); missing or invalid context leaves fields blank. Removed duplicate rotation registration and duplicate event branch. No true-north correction or neural inference is claimed. Gravity sensor fusion may attenuate seismic signals; physical validation is required. JVM validation: 191 checks. Android build not executed.

### V35 — ONNX experimental
Import local via meniul cataloagelor. Modelul recomandat: https://github.com/swiss-seismological-service/scdlrtpicker (models/phasenet_ethz.onnx). Ponderile nu sunt incluse: descărcarea în mediul de dezvoltare a eșuat DNS. Contract strict ZNE, 100 Hz, 3001, std, P/S/N. Motorul de inferență este disponibil în cod, dar nu este conectat automat la senzorii încă necalibrați. Scorurile nu reprezintă probabilități calibrate pentru telefoane. Android build și inferența reală nu sunt validate.

### V36
Recorded vibration windows now invoke the installed ONNX model on the existing background executor. Magnetic ZNE is corrected using Android GeomagneticField only with a real location including altitude. A 30-second window starts 10 seconds before trigger; incomplete or incompatible data is rejected. Experimental scores are saved alongside the original CSV and broadcast to the UI. No automatic alert or station pick is produced. Model weights remain external; phone calibration and Android runtime validation remain outstanding. ONNX Java API: https://onnxruntime.ai/docs/api/java/ai/onnxruntime/OrtSession.html

### V37 — instalare online PhaseNet ETHZ
Catalog → Descarcă PhaseNet ETHZ. HTTPS direct către depozitul SED, fără redirecturi, cu validarea lungimii (dacă este declarată), SHA-256 informativ și verificarea contractului ONNX înainte de înlocuirea modelului. Hash-ul nu este comparat cu un digest independent publicat; URL-ul main este mutabil. Modelul nu este inclus în arhivă; accesul DNS din mediul de dezvoltare a eșuat. Descărcarea și inferența Android nu au fost validate. Sursa: https://github.com/swiss-seismological-service/scdlrtpicker

### V38 – physical association filter
The grouping UI requires an explicit homogeneous P velocity. Each pair must satisfy |dt| <= distance/v + 3*hypot(sigma1,sigma2). This is a necessary approximate condition, not proof of a shared source; the spherical surface distance is used conservatively, and heterogeneous geology and correlated timing errors are not modeled. Greedy grouping remains experimental. Reference: https://doi.org/10.1029/2021JB023249 (conceptual motivation, not an implementation of GaMMA).

## V39
Batch localization of authenticated historical picks with explicit model, RMS and conditional ellipse criteria. User initiates analysis; no automatic alert. Greedy grouping and homogeneous fixed-depth model remain experimental.

### V40 — automatic collective research analysis
Opt in from the trusted stations menu, entering all eight model and quality parameters. The persistent LAN receiver runs a separate analysis thread, checking authenticated history every 15 seconds and recomputing only when configuration or history changes. A quiet notification reports experimental candidate counts, not earthquake alerts. Disable from the menu or stop the receiver. No automatic phase promotion or new synthetic operational data. Android lifecycle and notification integration remain untested; JVM validation covers configuration and existing solver.

### V41 – diagnostic instrumental descriptiv
Fiecare înregistrare salvată primește un raport .motion.txt cu RMS și vârf ale accelerației centrate pe medie, acoperirea giroscopului asociat cauzal și RMS/vârf ale vitezei unghiulare. Aceste valori nu constituie calibrare absolută sau clasificare seismică. Datele brute rămân intacte. Referințe: https://developer.android.com/develop/sensors-and-location/sensors/sensors_motion și https://doi.org/10.3390/s23177609 (calibrare statică în șase poziții, necesită referință fizică).

### V42 — six-face calibration research core
SixFaceCalibration.fit estimates diagonal bias and gain from six explicitly labelled static raw accelerometer recordings, with caller-provided local gravity, minimum duration, noise and residual criteria. Rejects incomplete, noisy, reversed or inconsistent measurements. No calibration is applied automatically; Android acquisition UI and physical validation remain pending. Does not estimate cross-axis coupling or temperature drift. Reference: https://doi.org/10.3390/s23177609 . Synthetic fixtures are tests only.

### V43
Guided foreground six-face acquisition via SensorManager (100 Hz requested, 3 s per face). User supplies reference gravity. Profile is saved only after successful fit; raw data pipeline remains unchanged. Experimental thresholds: 0.08 m/s² noise, 0.2 m/s² residual, 2 s minimum duration. Profile is not yet applied to recordings. Android integration requires device validation. Reference: https://developer.android.com/reference/android/hardware/SensorManager

### V44 — experimental calibration integration
Load measured profile at monitoring start, reject malformed profiles, apply differential gain to raw-minus-Android-gravity before geographic rotation. Bias cancels only under the common-bias assumption; this is not independently validated for composite gravity sensors. Raw CSV and detector remain unchanged. A calibration sidecar records coefficients and residual; restart monitoring after calibration. Reference: https://developer.android.com/develop/sensors-and-location/sensors/sensors_motion . Android build and physical validation pending.

### V45: vibration features
Exports a separate descriptive feature report: demeaned acceleration norm IQR, maximum axis zero-crossing rate (zeros skipped), trapezoidal integral of norm, duration and maximum sampling gap. Inspired by Kong et al. (2016), https://doi.org/10.1126/sciadv.1501055; not an exact reproduction of their feature pipeline or trained classifier. No source classification or alert is inferred. Irregular sampling and device orientation can affect features.

### V46 — Research annotations
The latest local recording can be annotated from Export. Labels are human self-reports, not verified ground truth. The sidecar includes SHA-256 of the unchanged CSV, annotation UTC, label and required observation note. Export is explicit and warns about location/time disclosure. Re-annotation replaces the sidecar; no classifier is trained or enabled. Independent event matching and device-separated evaluation remain necessary.

## V47
Local recording catalog evidence: strict consistent CSV metadata, SHA-256 linkage, historical cache time query and separate export. Broad proximity is not ground truth; empty cache or no match is not a negative label. Manual action, no live fetch or automatic classifier.

## V48
Added Android CI build, lint and unit-test gate and physical device validation protocol. No APK is claimed until CI succeeds.

## V49
Android API 24 minimum, API 36 target and compile SDK; AGP 8.11.1, Gradle 8.13. Android 7.0+ intended; runtime compatibility not yet validated. V50 adds core library desugaring and API-compatible LAN notifications and service startup.
