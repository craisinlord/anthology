package com.craisinlord.anthology.multipart;

public interface PassableParts {
    static boolean passable(Object owner) {
        return owner instanceof PassableParts;
    }
}
