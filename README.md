# Persistent Data Structures

Библиотека персистентных структур данных на Java.

## О проекте

Проект посвящён реализации персистентных структур данных, которые сохраняют предыдущие состояния после изменения.

Поддерживается **частичная персистентность**:

- читать можно любую существующую версию;
- изменять можно только последнюю версию;
- предыдущие версии остаются неизменными.

## Реализованные структуры данных

- **PersistentArray** — персистентный массив с поддержкой чтения и изменения элементов, вставки и удаления с сохранением предыдущих версий
- **PersistentLinkedList** — двусвязный список с добавлением, заменой и удалением по индексу, обходом вперёд и назад.
- **PersistentHashMap** — словарь с поиском, добавлением, заменой и удалением по ключу. Использует хэш-таблицу с цепочками.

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

`Main` показывает добавление в массив. В `BaseDemo` раздел документа с ключом `"intro"` содержит список из трёх строк. Вызов `original.minus(1)` убирает среднюю строку из новой версии списка. Вызов `document.plus("intro", edited)` сохраняет этот список в новой версии словаря.

```text
[A, B, C]
[A, C]
C
A
```

Первая строка — раздел в исходном документе, вторая — тот же раздел после правки. Последние две строки получены обходом нового списка от хвоста к голове.

Для последовательностей доступны `plus(element)`, `plus(index, element)`, `with(index, element)`, `minus(index)`. Для словаря — `get(key)`, `plus(key, value)`, `minus(key)`. Обычные методы изменения из Java List и Map бросают `UnsupportedOperationException`. Попытка продолжить устаревшую версию бросает `IllegalStateException`.

[Принятое техническое задание](docs/specification.pdf). Уточнённые даты сдачи — 4 декабря 2026 года для базового уровня и 25 декабря для дополнительного.

## Дополнительный уровень: Д2, Д3, Д4 для словаря

| Требование | Что сделано | Где |
|---|---|---|
| Д2. Undo-redo для всех структур | `History<T>` хранит текущую версию и два стека: отмены и повтора. `undo` и `redo` работают за O(1), версии не копируются; `apply` добавляет к самой правке O(1). Новая правка после `undo` очищает стек повтора. Один `undo` отменяет и правку внутри вложенной структуры | `history/History.java` |
| Д3. Вложенность | `update(key, f)` у словаря и `update(index, f)` у списка: типы проверяет компилятор на каждом уровне. `getIn(path)`, `getIn(path, Class<T>)`, `updateIn(path, f)` — по пути из ключей и индексов, для разнородных данных | `PersistentMap`, `PersistentList`, `nested/Paths.java` |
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

Новая правка после `undo` применяется к более ранней версии. `PersistentHamtMap` это умеет уже сейчас. Структуры на fat-node (`PersistentArray`, `PersistentLinkedList`, `PersistentHashMap`) разрешают менять только последнюю версию, поэтому без полной персистентности (Д1) такая правка бросает `IllegalStateException`, а история не меняется. В документе с корнем `PersistentHamtMap` правка внутри списка падает, только если у этого списка уже есть более новая версия: например, после `undo` правки самого списка.
