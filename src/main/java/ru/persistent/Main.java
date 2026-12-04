package ru.persistent;

import ru.persistent.array.PersistentArray;

import java.util.List;

public class Main {
    public static void main(String[] args) {
        PersistentArray<Integer> v1 = PersistentArray.of(1, 2, 3);
        var s1 = v1.subList(0,3);
        var s2 = s1.subList(0,3);
        var it = s2.iterator();
        it.next();
        it.remove();
        System.out.println(it.next());

//        System.out.println(v1);
//        PersistentArray<Integer> v2 = v1.plus(7);
//        System.out.println(v1);
//        System.out.println(v2);
    }
}
