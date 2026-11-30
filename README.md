# Copycat Lamp Redstone

NeoForge 1.21.1. Дополнение для **Create: Copycats+**: если на **Copycat Byte** наложена
**Redstone Lamp** (или любая лампа-наследник `RedstoneLampBlock`), она загорается от
редстоун-сигнала так же, как обычная лампа, вместе со светом.

## Какие блоки
Работает не только Copycat Byte, а все блоки из тега `create:copycat`, а также блоки модов из `copycatNamespaces`
(по умолчанию `copycats`) и теги из `copycatTags` в конфиге `copycatlamp-common.toml`.

## Какие лампы поддерживаются
- ванильная Redstone Lamp и любые блоки-наследники `RedstoneLampBlock` (большинство ламп из модов);
- медная лампочка (Copper Bulb) — переключается по фронту сигнала, как в ванили;
- любой блок мода из списка `lampNamespaces` в конфиге `copycatlamp-common.toml` (по умолчанию `more_lights`) со свойствами `lit` / `powered` / `on` / `active` / `enabled`;
- любой блок не из ванили с такими свойствами, в id которого есть `lamp`, `light`, `lantern`, `bulb`, `led`, `glow`;
- всё остальное можно добавить в тег `copycatlamp:redstone_lamps` датапаком.

## Сборка
Залей папку в GitHub-репозиторий — workflow `.github/workflows/build.yml` соберёт jar
(Actions → Build mod jar → artifact `copycatlamp-jar`). Локально: `gradle build`.

## Установка
`copycatlamp-1.3.0.jar` в папку `mods` рядом с Create и Create: Copycats+.

## Отладка
Если лампа не реагирует, посмотри на байт и выполни
`/data get block <x> <y> <z>` — в выводе у материала-лампы должно быть
`Name: "minecraft:redstone_lamp"`; пришли этот вывод.
