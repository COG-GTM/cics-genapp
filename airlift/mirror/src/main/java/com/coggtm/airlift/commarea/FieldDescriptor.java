package com.coggtm.airlift.commarea;

public record FieldDescriptor(String name, String pic, int offset, int length, Kind kind) {
    public enum Kind {
        CHAR, ZONED, COMP
    }
}
