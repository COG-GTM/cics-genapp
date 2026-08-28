package com.coggtm.airlift.mirror;

import java.nio.file.Path;

public final class ReferenceCli {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            throw new IllegalArgumentException("usage: ReferenceCli fixtures output");
        }
        new ReferenceEngine().run(Path.of(args[0]), Path.of(args[1]));
    }

    private ReferenceCli() {
    }
}
