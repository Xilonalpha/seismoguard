# SeismoGuard

**Monitorizare instrumentală mobilă, analiză seismică experimentală și cercetare distribuită pentru Android.**

[Verificări automate și APK-uri](https://github.com/Xilonalpha/seismoguard/actions)

Dezvoltat de **XilonDev**. Versiunea 50.0 (versionCode 50).

> SeismoGuard nu este un sistem certificat de avertizare seismică, nu prezice cutremure și nu înlocuiește avertizările autorităților. Vibrațiile telefonului și scorurile neuronale nu confirmă singure un cutremur.

## Funcționalități

| Modul | Capacități | Limitări |
|---|---|---|
| Monitor | Accelerometru XYZ, barometru opțional, grafice, înregistrare locală | Rata efectivă depinde de dispozitiv |
| Analiză | FFT, Welch, RMS, STA/LTA, filtrare, energie, polarizare, caracteristici descriptive | Indicatori experimentali |
| Calibrare | Achiziție ghidată în șase poziții, profil instrumental, compensarea gravitației și orientare | Necesită referință fizică și verificare |
| Catalog | USGS, INGV, EMSC, GFZ, cache, sincronizare, flux EMSC | Rapoarte instituționale, nu confirmări ale vibrațiilor locale |
| Hartă | Glob interactiv rotativ, contururi geografice Natural Earth, marcaje și filtre | Marcajele reprezintă rapoarte de catalog |
| AI | PhaseNet ETHZ, ONNX Runtime local, import și descărcare, diagnostic și autotest | Scoruri necalibrate pentru telefoane |
| Stații | Schimb semnat, registru de încredere, LAN, descoperire dinamică, coadă persistentă | Necesită autorizare și configurare |
| Cercetare | Asociere, localizare experimentală, releu HTTPS configurabil, evaluare pe date externe | Nu constituie serviciu public de avertizare |
| Export | Înregistrări CSV, rapoarte și adnotări, instrumente de cercetare MiniSEED | Verificați informațiile sensibile înainte de distribuire |

## Instalare și cerințe

- Android 7.0 (API 24) sau mai recent; compileSdk și targetSdk 36.
- Accelerometru obligatoriu; barometru, giroscop, orientare și localizare în funcție de hardware și permisiuni.
- Internet pentru cataloage, descărcarea modelului și comunicațiile configurate. Analiza locală nu necesită cloud după instalarea modelului.
- APK de test: [GitHub Actions](https://github.com/Xilonalpha/seismoguard/actions/runs/48280944948). Descărcați artefactul Android și extrageți APK-ul. Acesta nu este un AAB semnat pentru producție.

## Ghid de utilizare

### Monitorizare
1. Așezați telefonul pe o suprafață stabilă.
2. Acordați permisiunile necesare și porniți monitorizarea.
3. Consultați graficele și indicatorii. O vibrație locală poate proveni din trafic, manipulare sau alte surse.
4. Opriți monitorizarea când nu mai este necesară. Android poate limita activitatea în fundal.

### PhaseNet local
1. În Setări, deschideți Model AI local și descărcați PhaseNet ETHZ sau importați un model compatibil.
2. Executați autotestul. Acesta folosește un tensor de zerouri exclusiv pentru verificarea motorului, fără a genera observații seismice.
3. Efectuați calibrarea ghidată, cu referință fizică adecvată, și reporniți monitorizarea.
4. Asigurați contextul senzorilor, poziția recentă cu altitudine și stabilitatea dispozitivului.
5. În Monitor, deschideți PhaseNet — P / S / ms. Consultați starea, numărul de ferestre procesate, scorurile, durata și vechimea ultimei analize.

Modelul utilizează ferestre ZNE de 3001 eșantioane la 100 Hz, cu verificări de compatibilitate și normalizare. Descărcarea este legată de o versiune upstream și verificată prin SHA-256 configurat; importul manual verifică structura, nu autenticitatea ponderilor. Scorurile P/S nu sunt probabilități calibrate de cutremur și nu sunt promovate automat la sosiri revizuite.

### Cataloage și glob
Selectați sursa, actualizați catalogul, rotiți globul sau utilizați filtrele. Datele lipsă nu trebuie interpretate ca absența cutremurelor. Sincronizarea periodică poate fi amânată de Android.

### Stații și cercetare
Autorizați cheile stațiilor prin amprente verificate separat. Utilizați descoperirea LAN și schimbul autentificat numai cu participanți de încredere. Descoperirea nu autentifică stațiile. Releul de cercetare necesită infrastructură proprie, HTTPS, credențiale și parametri științifici expliciți. Nu expuneți receptorul LAN direct la internet.

## Surse și referințe

- [USGS](https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/all_day.geojson)
- [INGV FDSN](https://webservices.ingv.it/fdsnws/event/1/query)
- [EMSC Seismic Portal](https://www.seismicportal.eu/) — [condiții](https://www.seismicportal.eu/terms.html)
- [GFZ GEOFON](https://geofon.gfz.de/fdsnws/event/1/query)
- [Natural Earth](https://www.naturalearthdata.com/)
- [PhaseNet ETHZ / SED](https://github.com/swiss-seismological-service/scdlrtpicker)
- [PhaseNet — Zhu & Beroza](https://doi.org/10.1093/GJI/GGY423)
- [MyShake — Kong et al.](https://doi.org/10.1126/sciadv.1501055)
- [ONNX Runtime](https://onnxruntime.ai/)
- [Android SensorManager](https://developer.android.com/reference/android/hardware/SensorManager)

Respectați licențele și atribuirea fiecărei surse și dependențe. Acest README nu acordă o licență suplimentară asupra codului sau ponderilor.

## Arhitectură

```text
Senzori Android → SeismoService → achiziție / analiză / înregistrări
                         └→ calibrare / orientare → LivePhaseWindow → NeuralPicker
Cataloage externe → cache local → glob / listă / filtre
Stații autorizate → schimb semnat / LAN / releu → analiză colectivă experimentală
MainActivity → Monitor / Catalog / Stații / Setări
tools/ → achiziție și evaluare științifică
server/deploy/ → configurare releu de cercetare
validation/ → verificări deterministe
```

## Build

Kotlin, Android Gradle Plugin 8.11.1, Gradle 8.13, SDK 36, JDK 17 recomandat. ONNX Runtime Android 1.20.0, OkHttp 4.12.0, WorkManager 2.9.0. Configurați Android SDK și utilizați Gradle compatibil:

```sh
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
bash validation/run.sh
```

Pentru distribuție, configurați semnarea în afara depozitului și construiți `gradle :app:bundleRelease`. Nu publicați cheile sau parolele. Nu se afirmă că există deja un AAB semnat.

## Validare și reproductibilitate

La commitul [dbd46e6](https://github.com/Xilonalpha/seismoguard/commit/dbd46e629bf6db6d3204b158132ac718aa84b003), toate cele patru verificări automate au trecut:

| Verificare | Rezultat |
|---|---|
| [Android și APK debug](https://github.com/Xilonalpha/seismoguard/actions/runs/48280944948) | PASS |
| [Referință științifică](https://github.com/Xilonalpha/seismoguard/actions/runs/48280944617) | PASS |
| [MiniSEED independent](https://github.com/Xilonalpha/seismoguard/actions/runs/48280944614) | PASS |
| [Răspuns instrumental](https://github.com/Xilonalpha/seismoguard/actions/runs/48280944662) | PASS |

Testele sintetice sunt exclusiv pentru validarea codului. Instrumentele de cercetare permit achiziția de forme de undă externe, păstrarea provenienței și evaluarea temporală a fazelor. Ferestrele duplicate nu reprezintă evenimente independente. Nu se publică aici valori de precizie neconfirmate. Testele CI nu demonstrează sensibilitatea, rata alarmelor false sau timpul de avertizare pe telefoane.

## Confidențialitate și securitate

Înregistrările locale sunt păstrate în spațiul aplicației, cu backup Android dezactivat. Exportul explicit poate include coordonate și timestampuri. Accesul la internet deservește funcțiile online; schimbul de cercetare configurat poate transmite observații și coordonate. Identitatea stațiilor folosește semnături, iar mecanismele LAN folosesc criptare și protecție anti-replay. Aceste măsuri nu constituie audit independent de securitate. Revizuiți permisiunile, exporturile și destinatarii.

## Limbi

Română, engleză, italiană, franceză, spaniolă, germană, japoneză și chineză simplificată. Unele etichete tehnice pot rămâne în engleză.

## Stadiul lansării

- [x] Funcționalități principale implementate
- [x] Ultima compilare și cele patru verificări automate confirmate
- [ ] Validarea fizică a ultimului APK, inclusiv PhaseNet și funcționarea în fundal
- [ ] Verificarea integrală a traducerilor și compatibilității dispozitivelor
- [ ] AAB semnat, documentație de confidențialitate și verificare Google Play
- [ ] Validare seismologică independentă pe telefoane, necesară înaintea oricărei afirmații de avertizare operațională

## Istoric și contribuții

[Istoricul dezvoltării V1–V50](docs/DEVELOPMENT_HISTORY.md) este păstrat ca document istoric; limitările descrise acolo reflectă etapele respective, nu neapărat versiunea actuală.

Raportați probleme prin [GitHub Issues](https://github.com/Xilonalpha/seismoguard/issues), incluzând versiunea, modelul telefonului, Android, pașii de reproducere și loguri fără date personale.

**XilonDev — SeismoGuard**
