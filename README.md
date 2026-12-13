# YourMusic

YourMusic превращает аудио из интернета и файлы Ogg Vorbis в музыкальные пластинки Minecraft. Установите его на сервер Paper или Forge. Игроки получают аудио, когда принимают серверный ресурспак в Minecraft.

Доступные сайты, откуда можно скачать аудио: https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md (в основном рекомендую скачивать с ютуба)

Сайт не должен запрашивать авторизацию, а также плагин должен получить доступ к длительности аудио.

Максимальная длительность трека - 10 минут.

## Установка Java

Для запуска Paper и Forge на Minecraft 26.x нужна Java 25. На Paper 1.21.11 YourMusic работает с Java 21.

Установите Java 25, вставив в Powershell команду
`winget install EclipseAdoptium.Temurin.25.JDK`

## Устанка forge клиента для одиночной игры

1. Скачайте [forge нужной версии](https://files.minecraftforge.net/net/minecraftforge/forge/)
2. Положите в папку mods [forge-jar нужной версии](https://github.com/TreysDJ/mc-your-music/releases)

## Запуск сервера

### Paper

1. Создайте папку сервера.
2. Скачайте [Paper](https://papermc.io/downloads/paper) нужной версии, положите его в созданную папку, переименуйте его название на `server.jar`
3. Создайте `start.bat` в той же папке, измените его содержимое на 'java -Xms2G -Xmx4G -jar server.jar nogui
   pause'
4. Запустите `start.bat`. После первого запуска появится файл `eula.txt`. Если принимаете условия EULA, укажите `eula=true`.
5. Скачайте JAR для Paper под вашу версию Minecraft из [релизов YourMusic](https://github.com/TreysDJ/mc-your-music/releases), положите его в `plugins/` и снова запустите сервер. При необходимости создайте папку `plugins/`.

### Forge

1. Скачайте [установщик Forge](https://files.minecraftforge.net/net/minecraftforge/forge/) и выберите **Install server**.
2. Скачайте JAR из [релиза YourMusic для Forge](https://github.com/TreysDJ/mc-your-music/releases) и положите его в `mods/` сервера.
3. Запустите `run.bat` на Windows или `./run.sh` на Linux и macOS. После первого запуска укажите `eula=true` в `eula.txt`, если принимаете условия EULA, и снова запустите сервер.

Приятного прослушивания!

## Важный нюанс

Если сервер работает на хостинге, попросите выделить второй публичный TCP-порт для раздачи ресурспака. На Paper укажите его в `plugins/YourMusic/config.yml`.

```yaml
storage:
  local-http:
    bind-host: "0.0.0.0"
    port: 8080 # Сюда вписать порт, который вам выдал хостинг.
    public-url: "" # Доступный игрокам URL, например http://192.168.1.10:8080
```

На Forge те же настройки находятся в `config/yourmusic/yourmusic.properties` под именами `http.bind-host`, `http.port` и `http.public-url`. После изменения перезапустите сервер.

## Cookies

Если при скачивании музыки выбрасывает ошибку и сайт требует cookies, установите расширение Cookie-editor на ваш браузер, экспортируйте файл в формате Netscape и положите `cookies.txt` в `plugins/YourMusic/yt_dlp/` на Paper или в `config/yourmusic/yt_dlp/` на Forge.

[Инструкция yt-dlp по cookies YouTube](https://github.com/yt-dlp/yt-dlp/wiki/Extractors#exporting-youtube-cookies)

## Импорт файла

Админ сервера может положить файл Ogg Vorbis в `plugins/YourMusic/import/` на Paper или в `config/yourmusic/import/` на Forge и вызвать команду в майнкрафт `/music import "название.ogg" название`. При необходимости создайте папку `import`. Плагин читает файл средствами Java, поэтому импорт работает и на хостингах, где запрещён запуск внешних программ. Чтобы отключить автоматическую загрузку медиапрограмм, укажите `media.auto-install: false` в конфиге Paper или `media.auto-install=false` в конфиге Forge.

## Раздача ресурспаков по сети

Игрокам должны быть доступны порт Minecraft и HTTP-порт раздачи ресурспаков, по умолчанию `8080`. На Paper по умолчанию используется адрес, через который игрок подключился. Если за прокси или при пробросе порта нужен другой адрес, укажите полный URL в `storage.local-http.public-url`. На Forge по умолчанию указан `http://localhost:8080`, поэтому для игроков с других компьютеров задайте доступный им URL в `http.public-url`.

## Дальность звучания пластинок

Громкость плавно падает с расстоянием до проигрывателя. По умолчанию пластинку слышно в радиусе 40 блоков. В конфиге Paper или Forge можно задать `playback.radius-blocks` от 1 до 64. После изменения перезапустите сервер, примите обновлённый ресурспак и снова вставьте пластинку.

## Запуск и сборка из исходников
Для локальной разработки Paper на ветке `master` сохраните JAR Paper 26.3 как `server/yourmusic.jar` и выполните в PowerShell следующую команду.

```powershell
.\gradlew.bat runServer
```

На Linux и macOS используйте `./gradlew runServer`. Команда соберёт плагин и скопирует его в `server/plugins/`. После первого запуска Paper укажите `eula=true` в `server/eula.txt`, если принимаете условия EULA. Запустите сервер снова и подключитесь к `localhost:25565`.

Для сборки JAR, который можно передать другим администраторам, выполните `.\gradlew.bat shadowJar` на Windows или `./gradlew shadowJar` на Linux и macOS. К релизу на GitHub прикрепите файл `build/libs/mc-your-music-<version>-all.jar`.

Для разработки Forge используйте ветку [`forge/26.3`](https://github.com/TreysDJ/mc-your-music/tree/forge/26.3). На Windows выполните `.\gradlew.bat runForgeServer`, на Linux и macOS — `./gradlew runForgeServer`. Рабочая папка сервера — `forge/build/run/`. Для сборки мода используйте задачу `:forge:shadowJar`. Готовый JAR появится в `forge/build/libs/`.
