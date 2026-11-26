# Copycat Lamp Redstone

NeoForge 1.21.1. Дополнение для **Create: Copycats+**: если на **Copycat Byte** наложена
**Redstone Lamp** (или любая лампа-наследник `RedstoneLampBlock`), она загорается от
редстоун-сигнала так же, как обычная лампа, вместе со светом.

## Какие лампы поддерживаются
- ванильная Redstone Lamp и любые блоки-наследники `RedstoneLampBlock` (большинство ламп из модов);
- медная лампочка (Copper Bulb) — переключается по фронту сигнала, как в ванили;
- любой блок со свойством `lit`, в id которого есть `lamp` (и нет `powered`);
- всё остальное можно добавить в тег `copycatlamp:redstone_lamps` датапаком.

## Сборка
Залей папку в GitHub-репозиторий — workflow `.github/workflows/build.yml` соберёт jar
(Actions → Build mod jar → artifact `copycatlamp-jar`). Локально: `gradle build`.

## Установка
`copycatlamp-1.1.0.jar` в папку `mods` рядом с Create и Create: Copycats+.

## Отладка
Если лампа не реагирует, посмотри на байт и выполни
`/data get block <x> <y> <z>` — в выводе у материала-лампы должно быть
`Name: "minecraft:redstone_lamp"`; пришли этот вывод.
