/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.io.InputStream;
import java.lang.module.ModuleDescriptor;
import java.net.URL;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Exported packages are null-marked")
class ExportedPackagesNullMarkedTest {

    @Test
    @DisplayName("every package the module exports declares @NullMarked")
    void everyExportedPackageIsNullMarked() throws IOException {
        ModuleDescriptor module = coreModule();
        TreeSet<String> exported = new TreeSet<>();
        module.exports().forEach(export -> exported.add(export.source()));
        assertFalse(exported.isEmpty());

        List<String> unmarked =
                exported.stream().filter(name -> !isNullMarked(name)).toList();

        assertEquals(List.of(), unmarked, "exported packages without @NullMarked");
    }

    /** The descriptor of this library among the ones the class path holds. */
    private static ModuleDescriptor coreModule() throws IOException {
        List<URL> descriptors =
                Collections.list(GeneratorConfig.class.getClassLoader().getResources("module-info.class"));
        for (URL descriptor : descriptors) {
            try (InputStream in = descriptor.openStream()) {
                ModuleDescriptor module = ModuleDescriptor.read(in);
                if (module.name().equals("io.github.frikit.rdg")) {
                    return module;
                }
            }
        }
        throw new IllegalStateException("no module-info.class of io.github.frikit.rdg among " + descriptors);
    }

    private static boolean isNullMarked(String packageName) {
        try {
            return Class.forName(packageName + ".package-info").isAnnotationPresent(NullMarked.class);
        } catch (ClassNotFoundException noPackageInfo) {
            return false;
        }
    }
}
