# Сборка и подпись APK · Drunken Goddess Reflux RU 5.0.3

[Установка игры и управление](../README.md)

В репозитории находятся Java-код оболочки, сенсорное управление, скрипт подготовки заставок,
перевод меню F1 и сборщик APK. Исходники самой игры и полный проект Winlator в комплект не входят.
Сборщик берёт готовые компоненты игры и Winlator из указанного APK.

Приложение **Drunken Goddess Reflux RU** использует ID `com.drunkengoddess.reflux.ru`.
Игровые файлы распаковываются в `/sdcard/Games/DrunkenGoddessReflux-RU/`.
При сборке из Ludashi скрипт `tools/android_identity.py` меняет ID, разрешение, адреса поставщиков данных
и название приложения. При пересборке из APK этого релиза скрипт проверяет эти значения.

## Требования

- Windows x64, Python 3.12 и JDK 17. Команды `python`, `java` и `javac` должны быть в PATH.
- Android SDK Platform 34 и Build Tools 33.0.2. Укажите путь к SDK в `ANDROID_HOME`
  или используйте стандартную папку `%LOCALAPPDATA%\Android\Sdk`.
- Для полной сборки понадобится FFmpeg с поддержкой анимированного WebP через libwebp.
  Для обычной пересборки оболочки FFmpeg не нужен.

## Быстрый способ

Все команды выполняйте в PowerShell из корня репозитория, где находится [build.py](../build.py).
Поместите `DrunkenGoddessReflux-5.0.3-RU-CheatMenu-GVH.apk` рядом с `build.py` или на уровень выше.
Отдельно скачивать моды для этого способа не нужно.

~~~powershell
python -X utf8 build.py
~~~

Эта команда компилирует код из `src/java` и обновляет оба профиля из `config/controls-5.icp`.
Готовые игровые файлы, озвучка, меню и четыре заставки берутся из APK.
Для изменения перевода панели или заставок используйте полную сборку.

## Сборка из исходного APK Ludashi

1. Возьмите исходный APK 5.0.3 из [проекта Haicu256][base].
   Сохраните его рядом с `build.py` под именем `DrunkenGoddessReflux-Ludashi-AllInOne.apk`.
2. Создайте папку `mods`. Поместите в неё ZIP [Fam’s Love 301201][bundle] с [PukeyCheatMenu][panel].
   Из комплекта сборщик берёт панель F1 и её зависимости. Он исключает папку `PukeyStoryPatch`
   и удаляет её запись из `mods.txt`. Отдельный ZIP панели имеет другой состав.
3. Туда же положите [установщик GVH][voice] или `VoiceGVH.zip`. Сборщик читает EXE как архив.
   Запускать установщик не нужно.
4. Добавьте FFmpeg в PATH и выполните команду.

~~~powershell
python -X utf8 build.py --apk .\DrunkenGoddessReflux-Ludashi-AllInOne.apk
~~~

Для нестандартных путей используйте `--mods` и `--ffmpeg`.
Сборщик сохранит 15 языков игры, выберет русский при первом запуске и подготовит четыре заставки.
Строки меню находятся в [localization/cheat_menu/ru.json](../localization/cheat_menu/ru.json).
При переводе сохраняйте ключи и подстановки.

В Java остались имена настроек и пути обновления для старых установок.
В текущем APK в `assets/fams-ru/` лежат только перевод панели и файл с размером дополнения.
Оболочка не восстанавливает удалённый сценарий.

## Подпись

По умолчанию в `build` появится выровненный APK без подписи. Для установки понадобится ваш собственный ключ.
Если ключа ещё нет, создайте его один раз. Сохраните файл и пароль для следующих обновлений.

~~~powershell
keytool -genkeypair -keystore "$HOME\dgr-local.p12" -alias dgr -keyalg RSA -keysize 3072 -validity 10000
python -X utf8 build.py --keystore "$HOME\dgr-local.p12"
~~~

В режиме полной сборки добавьте `--keystore` к команде с `--apk`.
Сборщик запросит пароль и проверит подпись. Ключ опубликованной версии в комплект не входит.
Android не установит APK с другим ключом поверх релиза. Сохраните прогресс перед сменой сборки.

## Контрольные суммы входных файлов

| Файл | SHA-256 |
| --- | --- |
| APK Android RU | `1c04e9a3e78a29a6d8151a54284bf28b2f937a27f09c4f63b47277a2f96121c5` |
| APK Ludashi | `83f6e25c577f83a40c9cace8266ba79214cdd7dc023e0dd4d9159f91fc05b248` |
| ZIP Fam’s Love | `862f84990e8b779eac7c7f4bf1d7d6580253d035d4a1117aa142ff7a25c7523f` |

[base]: https://github.com/Haicu256/drunken-goddess-reflux-ludashi-android
[bundle]: https://vgtimes.ru/games/pukey-goddess-shot-trick/files/102230-fams-love-sjuzhetnoe-rasshirenie-i-chit.html
[panel]: https://github.com/ckccbaize/PukeyCheatMenu
[voice]: https://www.playground.ru/pukey_goddes_shot_trick/file/pukey_goddess_polnaya_russkaya_ozvuchka-1899972
