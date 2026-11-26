# Copycat Lamp Redstone

NeoForge 1.21.1. Дополнение для **Create: Copycats+**: если на **Copycat Byte** наложена
**Redstone Lamp** (или любая лампа-наследник `RedstoneLampBlock`), она загорается от
редстоун-сигнала так же, как обычная лампа, вместе со светом.

## Сборка
Залей папку в GitHub-репозиторий — workflow `.github/workflows/build.yml` соберёт jar
(Actions → Build mod jar → artifact `copycatlamp-jar`). Локально: `gradle build`.

## Установка
`copycatlamp-1.0.0.jar` в папку `mods` рядом с Create и Create: Copycats+.

## Отладка
Если лампа не реагирует, посмотри на байт и выполни
`/data get block <x> <y> <z>` — в выводе у материала-лампы должно быть
`Name: "minecraft:redstone_lamp"`; пришли этот вывод.
