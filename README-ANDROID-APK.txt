ŘEMESLNÍK ZA ROHEM - PLNOHODNOTNÁ NATIVNÍ ANDROID APLIKACE (KOTLIN + JETPACK COMPOSE)
==========================================================================================

Co aplikace obsahuje (žádný WebView obal, ale plnohodnotné nativní obrazovky v Jetpack Compose):
- Poptávky v regionu (živá synchronizace každých 25 s + WorkManager na pozadí s notifikacemi)
- Detail poptávky s ochranou kontaktů a odesláním reakce pro přihlášeného řemeslníka
- Nativní zadání poptávky ZDARMA bez registrace
- Seznam ověřených řemeslníků s ARES odznaky a hodnocením
- Přihlášení řemeslníka přes REST API (Bearer token)
- Přímý OTA aktualizátor APK z vašeho webu (/api/app-version -> Download + FileProvider instalace)

JAK ZÍSKAT HOTOVÝ SOUBOR remeslnik-za-rohem.apk:
Možnost A (automaticky přes GitHub Actions, bez instalace Android Studia):
1. Nahrajte rozbalenou složku do nového GitHub repozitáře.
2. GitHub Actions automaticky spustí .github/workflows/build-apk.yml a vygeneruje remeslnik-za-rohem.apk v Artifacts.

Možnost B (lokálně v Android Studiu):
1. Otevřete tuto složku v Android Studiu.
2. V app/build.gradle.kts nastavte PORTAL_URL na vaši doménu (např. https://remeslnikzarohem.cz).
3. Zvolte Build -> Build Bundle(s) / APK(s) -> Build APK(s) a výsledek přejmenujte na remeslnik-za-rohem.apk.

NASAZENÍ PRO STAŽENÍ PŘES QR KÓD Z VAŠICH STRÁNEK:
1. Nahrajte remeslnik-za-rohem.apk na váš hosting do složky public/downloads/remeslnik-za-rohem.apk
   (nebo v živém náhledu do složky storage/remeslnik-za-rohem.apk).
2. Stránka /aplikace automaticky zobrazí QR kód pro stažení APK a aktivuje přímé stažení po naskenování mobilem.
