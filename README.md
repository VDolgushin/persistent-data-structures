# Persistent Data Structures

Библиотека персистентных структур данных на Java.

## О проекте

Проект посвящён реализации персистентных структур данных, которые сохраняют предыдущие состояния после изменения.

Поддерживается **полная персистентность**: читать и изменять можно любую версию, предыдущие версии остаются неизменными, версии образуют дерево. Исключение — `PersistentHashMap`, словарь базового уровня на fat-node: изменять можно только его последнюю версию.

## Реализованные структуры данных

- **PersistentArray** — массив с чтением и заменой по индексу, вставкой и удалением в любом месте. Дерево с 32 ветвями и копированием пути.
- **PersistentLinkedList** — двусвязный список с добавлением, заменой и удалением по индексу, обходом вперёд и назад. Построен на fat-node с метками версий.
- **PersistentHamtMap** — словарь с поиском, добавлением, заменой и удалением по ключу. Дерево с 32 ветвями по хэшу ключа и копированием пути.
- **PersistentHashMap** — словарь базового уровня: хэш-таблица с цепочками на fat-node.

## Сборка и запуск

Откройте корневую папку проекта в VS Code. В терминале PowerShell выполните команды ниже. Понадобится JDK 17. Gradle Wrapper при первом запуске скачает Gradle и зависимости.

```powershell
.\gradlew.bat clean build javadoc
java -cp build/classes/java/main ru.persistent.Main
java -cp build/classes/java/main ru.persistent.BaseDemo
```

Для повторной сборки на подготовленном компьютере используйте `.\gradlew.bat clean build javadoc --offline`. В Linux и macOS команда сборки — `./gradlew clean build javadoc`.

| Результат | Где открыть после сборки |
|---|---|
| Библиотека | `build/libs/persistent-data-structures-1.0.0.jar` |
| Отчёт JUnit | `build/reports/tests/test/index.html` |
| Справка по классам и методам | `build/docs/javadoc/index.html` |

## Две редакции документа

`Main` показывает добавление в двусвязный список и удаление из него. В `BaseDemo` раздел документа с ключом `"intro"` содержит список из трёх строк. Вызов `original.minus(1)` убирает среднюю строку из новой версии списка. Вызов `document.plus("intro", edited)` сохраняет этот список в новой версии словаря.

```text
[A, B, C]
[A, C]
C
A
```

Первая строка — раздел в исходном документе, вторая — тот же раздел после правки. Последние две строки получены обходом нового списка от хвоста к голове.

Для последовательностей доступны `plus(element)`, `plus(index, element)`, `with(index, element)`, `minus(index)`. Для словаря — `get(key)`, `plus(key, value)`, `minus(key)`. Обычные методы изменения из Java List и Map бросают `UnsupportedOperationException`. Попытка изменить устаревшую версию `PersistentHashMap` бросает `IllegalStateException`.

[Принятое техническое задание](docs/specification.pdf). Уточнённые даты сдачи — 4 декабря 2026 года для базового уровня и 25 декабря для дополнительного.

## Дополнительный уровень

| Требование | Что сделано | Где |
|---|---|---|
| Д1. Полная персистентность | У каждой версии списка есть метка начала и метка конца в общем упорядоченном списке меток. Правка пишет новое значение в метку начала и прежнее — в метку конца, поэтому соседние ветви её не видят. Массив и HAMT-словарь полностью персистентны за счёт копирования пути | `internal/VersionTimeline.java`, `internal/BranchField.java`, `list/PersistentLinkedList.java` |
| Д2. Undo-redo для всех структур | `History<T>` хранит текущую версию и два стека: отмены и повтора. `undo` и `redo` работают за O(1), версии не копируются; `apply` добавляет к самой правке O(1). Новая правка после `undo` очищает стек повтора. Один `undo` отменяет и правку внутри вложенной структуры | `history/History.java` |
| Д3. Вложенность | `update(key, f)` у словаря и `update(index, f)` у списка: типы проверяет компилятор на каждом уровне. `getIn(path)`, `getIn(path, Class<T>)`, `updateIn(path, f)` — по пути из ключей и индексов, для разнородных данных | `PersistentMap`, `PersistentList`, `nested/Paths.java` |
| Д4. Массив без fat-node | `PersistentArray` — дерево с 32 ветвями. Внутренний узел хранит накопленные размеры поддеревьев и находит по ним ветвь с нужным индексом. Замена, вставка и удаление копируют только путь от корня до листа | `array/PersistentArray.java` |
| Д4. Словарь без fat-node | `PersistentHamtMap` — HAMT: дерево с 32 ветвями по 5 бит хэша и копированием пути. Полностью персистентный: изменять можно любую версию. Время чтения не зависит от числа версий | `map/PersistentHamtMap.java`, `MapBenchmark.java` |

```powershell
.\gradlew.bat clean build javadoc --offline
java -cp build/classes/java/main ru.persistent.ExtraDemo
java -cp build/classes/java/main ru.persistent.MapBenchmark
```

`ExtraDemo` редактирует документ: меняет строку раздела `intro`, добавляет раздел `outro`, делает два `undo` и один `redo`, затем новую правку — раздел `notes`. После новой правки повторять нечего.

```text
start: {intro=[A, B, C]}
edit intro[1]: {intro=[A, B2, C]}
add outro: {intro=[A, B2, C], outro=[Z]}
undo: {intro=[A, B2, C]}
undo: {intro=[A, B, C]}
redo: {intro=[A, B2, C]}
add notes: {notes=[N], intro=[A, B2, C]}
can redo: false
getIn [intro, 1] = B2
start is unchanged: {intro=[A, B, C]}
```

`MapBenchmark` сравнивает чтение из двух словарей. В каждом 1000 ключей, каждый ключ перед чтением изменён 1 или 1000 раз. Числа зависят от компьютера:

```text
updates per key     1: fat-node   36,3 ns per get, HAMT   13,1 ns per get
updates per key  1000: fat-node   70,2 ns per get, HAMT   13,5 ns per get
```

В fat-node словаре каждое поле хранит историю, и чтение ищет в ней двоичным поиском, поэтому оно замедляется с ростом числа изменений. HAMT при изменении копирует путь от корня до ключа и читает не больше семи уровней дерева (плюс узел коллизий, если у ключей совпал весь хэш), сколько бы версий ни было.

Новая правка после `undo` применяется к более ранней версии. Массив, двусвязный список и `PersistentHamtMap` её принимают, в том числе внутри вложенной структуры. `PersistentHashMap` бросает `IllegalStateException`, и история не меняется.
