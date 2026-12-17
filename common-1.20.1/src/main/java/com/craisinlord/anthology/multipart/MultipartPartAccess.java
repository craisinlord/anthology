package com.craisinlord.anthology.multipart;

public interface MultipartPartAccess {
    void anthology$syncFromParent();

    default void anthology$syncFromParent(MultipartFrame frame) {
        this.anthology$syncFromParent();
    }
}
