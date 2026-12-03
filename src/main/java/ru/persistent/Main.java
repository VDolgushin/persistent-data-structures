package ru.persistent;

import ru.persistent.array.PersistentArray;

public class Main {
    public static void main(String[] args) {
        PersistentArray<Integer> v1 = PersistentArray.of(1, 2, 3);
        System.out.println(v1);
        PersistentArray<Integer> v2 = v1.plus(7);
        System.out.println(v1);
        System.out.println(v2);
        v1.set(1,7);
    }
}
