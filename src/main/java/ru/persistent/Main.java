package ru.persistent;

import ru.persistent.array.PersistentArray;
import ru.persistent.list.PersistentLinkedList;

import java.util.LinkedList;
import java.util.List;

public class Main {
    public static void main(String[] args) {
//        var v1 = PersistentArray.of(1, 2, 3);
//        System.out.println(v1);
//        var v2 = v1.minus(1);
//        var v3 = v1.plus(1,9);
//        System.out.println(v1);
//        System.out.println(v2);
//        System.out.println(v3);
        var v1 = new PersistentLinkedList<Integer>();
        System.out.println(v1);
        var v2 = v1.plus(0,0);
        var v3 = v2.plus(1,1);
        var v4 = v3.plus(2,2);
        var v5 = v4.minus(0);
        System.out.println(v1);
        System.out.println(v2);
        System.out.println(v3);
        System.out.println(v4);
        System.out.println(v5);
    }
}
