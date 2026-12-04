# Persistent Data Structures

Учебная библиотека на Java 17 для курса «Современные методы программирования». В ней три коллекции с историей изменений: массив, двусвязный список и словарь. Если сохранить ссылку на старую версию, её можно читать и после следующих правок.

```java
import ru.persistent.array.PersistentArray;

var first = PersistentArray.of("A", "B", "C");
var second = first.minus(1);

System.out.println(first);   // [A, B, C]
System.out.println(second);  // [A, C]
```

Это **частичная персистентность**. Следующее изменение можно сделать через `second`. Попытка вызвать `first.plus("D")` в этом примере приведёт к `IllegalStateException`.

## Коллекции

| Класс | Устройство | Операции |
| --- | --- | --- |
| `PersistentArray<E>` | Расширяемый массив | Чтение и замена по индексу, вставка, удаление |
| `PersistentLinkedList<E>` | Двусвязный список | Вставка и удаление с обоих концов и по индексу, обход вперёд и назад |
| `PersistentHashMap<K, V>` | Хеш-таблица с цепочками | Поиск, добавление, замена и удаление по ключу |

Массив и список реализуют `List`, словарь — `Map`. Для чтения доступны стандартные методы Java. Новую версию последовательности создают методы `plus(element)`, `plus(index, element)`, `with(index, element)` и `minus(index)`. У словаря это `plus(key, value)` и `minus(key)`. Обычные изменяющие методы, например `List.add` и `Map.put`, выбрасывают `UnsupportedOperationException`.

Все три коллекции используют общий механизм *fat node*. Изменяемое поле хранит историю пар «номер версии — значение». Например, после удаления узла из списка его сосед в старой версии по-прежнему указывает на этот узел. [Реализация поля с историей](src/main/java/ru/persistent/internal/FatField.java)

## Сборка и запуск

Понадобится JDK 17. Команды выполняются из корня репозитория. При первой сборке Gradle Wrapper скачает Gradle и зависимости.

**Windows (PowerShell)**

```powershell
.\gradlew.bat build
java -cp build/classes/java/main ru.persistent.BaseDemo
```

**Linux и macOS**

```sh
./gradlew build
java -cp build/classes/java/main ru.persistent.BaseDemo
```

`build` запускает тесты JUnit и собирает библиотеку. Пример `BaseDemo` печатает раздел документа до и после удаления строки, а затем обходит отредактированный список с конца.

```text
[A, B, C]
[A, C]
C
A
```

Пример с массивом запускается командой `java -cp build/classes/java/main ru.persistent.Main`. После первой успешной сборки к команде Gradle можно добавить `--offline` для работы без сети.

| Результат | Где найти |
| --- | --- |
| Библиотека | `build/libs/persistent-data-structures-1.0.0.jar` |
| Отчёт JUnit | `build/reports/tests/test/index.html` |
| Справка по API | `build/docs/javadoc/index.html` после `.\gradlew.bat javadoc` или `./gradlew javadoc` |

## Задание курса

Базовый уровень включает три коллекции с частичной персистентностью. Срок сдачи базового уровня — 4 декабря 2026 года, дополнительного — 25 декабря. [Принятое техническое задание](docs/specification.pdf)
