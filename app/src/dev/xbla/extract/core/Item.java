package dev.xbla.extract.core;

/** A single file or directory inside a package or ISO image. */
public interface Item {

    String path();

    long size();

    boolean isDir();
}
