# FİKO Android — ilkin işlək MVP

## Nə var?
- Kotlin Android tətbiqi, minimal qara/sarı interfeys.
- Groq Chat Completions ilə FİKO cavabları.
- Groq `whisper-large-v3-turbo` ilə səsdən mətnə çevirmə.
- Android TextToSpeech ilə cavabları səsləndirmə.
- Türk/Azərbaycan dili üçün avtomatik cavab dili təlimatı.
- Mikrofon düyməsi: basıb danış, yenidən basıb göndər.
- Söhbət balonları və Groq API açarı üçün ayarlar.

## Açmaq
1. ZIP-i çıxart.
2. Android Studio-da `FIKO-Android` qovluğunu aç.
3. Gradle sync et.
4. Telefonu USB ilə qoş və Run et.
5. İlk açılışda Groq API key daxil et.

## Groq
Chat: `openai/gpt-oss-20b`
STT: `whisper-large-v3-turbo`
API key: https://console.groq.com/keys

## Vacib məhdudiyyətlər
Bu MVP-də daimi “Hey Fiko” wake-word dinləməsi və ekran kilidli halda avtomatik cavab hələ YOXDUR.
Bu, ayrıca on-device wake-word mühərriki və Android microphone foreground service tələb edir. Android 12+ və xüsusilə Android 14+ mikrofon foreground-service başlanmasına məhdudiyyətlər qoyur. Tətbiq daxilində istifadəçi mikrofonu başladanda işləyən səsli söhbət hazırlanıb.
Android TTS-in Azərbaycan/Türk səs keyfiyyəti telefonda quraşdırılmış mühərrik və dil paketindən asılıdır. Səsin real insan kimi olmasına zəmanət verilmir.

## Təhlükəsizlik
Bu demo Groq API açarını cihazın SharedPreferences yaddaşında saxlayır. APK yayımlanacaqsa, API açarını mobil tətbiqə yerləşdirmək təhlükəsiz deyil: öz backend proxy/server istifadə et və açarı serverdə saxla. Bu layihəni şəxsi test üçün istifadə et, açarı paylaşma.

## Sonrakı mərhələ
- On-device wake-word (məsələn, Porcupine) və mikrofon foreground service.
- Ekran kilidində bildirişdən söhbəti davam etdirmə.
- EncryptedSharedPreferences və ya backend proxy.
- Dil seçimi və cihazın mövcud TTS səslərinin yoxlanması.
- Android 13–16 cihazlarında real cihaz testləri.


## FİKO loqosu
- Launcher icon əlavə edilib: `mipmap-*` qovluqlarında `ic_launcher.png` və `ic_launcher_round.png`.
- Tətbiqin əsas ekranında sarı-qızılı FİKO orb loqosu göstərilir: `drawable/fiko_orb.png`.
- Tam loqo `branding/FIKO-full-logo.png` faylındadır.
- AndroidManifest.xml daxilində launcher icon təyin olunub. APK build ediləndə ikon tətbiqdə görünəcək.
