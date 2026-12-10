<div align="center">

# 🎧 В ухо

**Живой голосовой перевод любого звука на Android прямо в наушники.**
Без субтитров поверх видео: в ухо приходит только голос перевода.

[![Release](https://img.shields.io/github/v/release/arkh1episkop/vukho?label=release&color=2ea44f)](https://github.com/arkh1episkop/vukho/releases/latest)
[![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)](#требования)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.5-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![License: PolyForm Noncommercial 1.0.0](https://img.shields.io/badge/License-PolyForm%20Noncommercial%201.0.0-orange.svg)](LICENSE)

[Скачать APK](https://github.com/arkh1episkop/vukho/releases/latest) · [Установка](#установка) · [English](#english)

</div>

---

## Что это

«В ухо» слушает звук, который уже играет на телефоне (видео, игры, звонки в браузере), отправляет его в модель живого перевода **Gemini Live** и сразу проговаривает перевод голосом в наушники. Экран остаётся чистым: никаких субтитров на пол-экрана.

Включается одной плиткой в шторке, как фонарик.

## Возможности

- 🔊 **Голосовой перевод, а не субтитры.** Модель `gemini-4-live-translate` переводит речь в речь в реальном времени.
- ⚡ **Плитка в шторке.** Одно нажатие включает перевод, второе выключает.
- 🫧 **Плавающий пузырь.** Висит в углу, его можно перетащить. Нажатие открывает короткие настройки, при этом пузырь не перехватывает нажатия и жест «назад» у приложения под ним.
- 🎛️ **Настройки в стиле macOS.** Скруглённые блоки, аккуратные переключатели, тёмная тема.
- 🌍 **79 языков** оригинала и перевода.
- 🗣️ **Выбор голоса.** По умолчанию голос повторяет манеру говорящего, либо один из 8 готовых голосов (Kore, Puck, Charon и другие).
- 🎼 **Приглушение музыки за голосом.** Перед отправкой в Gemini широко разведённая по стерео музыка и низкочастотный гул ослабляются, голос по центру остаётся. Плюс выравнивание громкости тихой речи.
- 🔉 **Раздельная громкость.** Необязательная служба специальных возможностей «В ухо: раздельная громкость» даёт переводу собственную громкость, отдельную от громкости медиа. Она не читает экран и не получает никаких событий.
- 🩺 **Экран «Последняя ошибка».** Если что-то упало, при следующем запуске виден стек с кнопкой «Копировать». Ошибки ключа и сети показываются в пузыре, приложение от них не падает.
- 🔒 **Ключ остаётся на телефоне.** Хранится в Android Keystore через EncryptedSharedPreferences. Никакой аналитики и сторонних серверов, только Gemini.

## Требования

- Android **10 (API 29)** или новее. Проверялось на стоковом Android 17 (Pixel).
- Свой **бесплатный ключ Gemini API** из [Google AI Studio](https://aistudio.google.com/apikey). Ключ вводится в настройках самого приложения.
- Интернет.

## Установка

1. Скачайте `vukho-<версия>.apk` со страницы [Releases](https://github.com/arkh1episkop/vukho/releases/latest).
2. Откройте скачанный файл. Если Android спросит, разрешите установку из этого источника.
3. Откройте «В ухо» и вставьте ключ из [Google AI Studio](https://aistudio.google.com/apikey) в поле «Ключ Gemini».
4. Выдайте разрешения: «Поверх других окон», уведомления, микрофон. Микрофон нужен и для звука телефона: на актуальном Android захват чужого воспроизведения без `RECORD_AUDIO` не выдают.
5. Добавьте плитку: дважды потяните шторку, нажмите карандаш и перетащите «В ухо».

### «Ограниченные настройки» на Android 13+

Приложения, поставленные из APK, а не из Google Play, Android блокирует от некоторых разрешений (например, «Поверх других окон» и службы специальных возможностей) окном «Ограниченная настройка». Это не поломка:

1. Закройте окно.
2. Откройте **Настройки → Приложения → В ухо**.
3. Нажмите **⋮** справа сверху → **Разрешить ограниченные настройки**, подтвердите PIN или отпечатком.
4. Вернитесь и снова включите нужное разрешение.

Если пункта ⋮ нет, проверьте, не включена ли «Расширенная защита» (Advanced Protection) в настройках безопасности.

## Как пользоваться

1. Нажмите плитку «В ухо» в шторке.
2. Android покажет системное окно захвата экрана. Включите в нём **запись звука** и выберите **весь экран**, а не одно приложение. Иначе перевод услышит только выбранное приложение или тишину. Это окно появляется при каждом включении, постоянного разрешения на это нет.
3. Слушайте перевод в наушниках. Настройки (язык, голос, источник, громкость, приглушение музыки) открываются через пузырь.
4. Остановить можно плиткой, выключателем в пузыре или кнопкой в уведомлении.

Чтобы оригинал можно было сделать тише, не убавляя перевод, включите **Настройки → Специальные возможности → «В ухо: раздельная громкость»**.

## Ограничения

- Приложения с DRM (Netflix и подобные) или с `android:allowAudioPlaybackCapture="false"` отдают тишину. Это ограничение системы.
- Захват звука других приложений Android разрешает только через системное окно записи экрана, поэтому оно появляется при каждом включении. Картинка при этом не записывается, берётся только звук.
- **Пока перевод включён, звук с телефона уходит в Google** (Gemini API) под вашим ключом. На бесплатном тарифе AI Studio Google может использовать данные для улучшения своих продуктов, на платном нет.
- Сессия модели длится до 60 минут, затем приложение открывает новую. Без звука дольше двух минут Google закрывает соединение, поэтому паузы тоже отправляются и расходуют квоту.
- Микрофон как источник слышит комнату, а не «внутренний» звук наушников.
- Наушники Bluetooth с абсолютной громкостью могут убавлять перевод вместе с оригиналом.

## Сборка из исходников

Нужны **JDK 17+** и **Android SDK Platform 37.2**. `compileSdk` и `targetSdk` — 37.

```bash
git clone https://github.com/arkh1episkop/vukho.git
cd vukho
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew test assembleRelease
```

Готовый APK: `app/build/outputs/apk/release/app-release.apk`. Сборка `release` подписана отладочным ключом, чтобы её можно было поставить без своего keystore. Для публикации в магазине нужен отдельный ключ. Ключ API в сборку не вшивается: приложение всегда берёт его из своих настроек. `local.properties` в репозиторий не входит.

## Лицензия

Код распространяется по лицензии [PolyForm Noncommercial 1.0.0](LICENSE).

- Бесплатно пользоваться приложением и изменять его можно для личных и некоммерческих целей.
- Продавать приложение, а также использовать его или его код в коммерческих целях запрещено.
- Для коммерческой лицензии напишите автору через [Issues](https://github.com/arkh1episkop/vukho/issues) в этом репозитории.

Шрифт [Inter](https://github.com/rsms/inter) в `app/src/main/res/font/` распространяется по SIL Open Font License 1.1, текст лицензии лежит в [`third_party/inter/LICENSE.txt`](third_party/inter/LICENSE.txt).

Gemini и Google AI Studio — продукты Google. Проект не связан с Google и не одобрен им.

---

## English

**Vukho («В ухо», “Into the ear”)** is an Android app that listens to the audio already playing on your phone and speaks a live translation into your earbuds. No subtitles covering the screen, just a voice.

- Turn it on with a **Quick Settings tile**, like the flashlight. A small draggable **floating bubble** opens quick settings.
- Powered by Google's **`gemini-4-live-translate`** speech-to-speech model. 79 languages, voice cloning of the speaker or 8 preset voices.
- Optional **music/noise suppression** before the audio reaches Gemini, and an optional accessibility service that gives the translation its **own volume**, separate from media.
- macOS-style settings. Your **Gemini API key stays on the device** (Android Keystore). No analytics, no third-party servers.

**Requirements:** Android 10+, your own free [Google AI Studio](https://aistudio.google.com/apikey) API key, internet.

**Install:** download the APK from [Releases](https://github.com/arkh1episkop/vukho/releases/latest), allow installing from this source, paste your key in the app. If Android shows “Restricted setting”, open **Settings → Apps → В ухо → ⋮ → Allow restricted settings**.

**Limitations:** DRM apps (e.g. Netflix) output silence. Android asks for screen-capture consent every session (only audio is used). While translation is on, the captured audio is sent to Google's Gemini API under your key.

**License:** [PolyForm Noncommercial 1.0.0](LICENSE). Free for personal and non-commercial use and modification. Selling the app or using it or its code commercially is prohibited. For a commercial license, contact the author via [GitHub Issues](https://github.com/arkh1episkop/vukho/issues).
