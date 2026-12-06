/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.extension;

/**
 * Explicit, configuration-scoped extension module.
 *
 * <p>Modules are installed with {@code GeneratorConfig.builder().install(module)}. random-data-generator never
 * scans the classpath for modules, and contributions are visible only to APIs using the resulting
 * configuration. Implementations should be immutable and keep {@link #configure(ExtensionModuleContext)}
 * deterministic and free of global side effects: it runs when a configuration that installs the module is
 * built, and again when another module is installed on a copy of that configuration. Other copies, such
 * as a child stream or a {@code toBuilder()} copy with the same modules, keep the contributions and do
 * not run it.
 */
public interface ExtensionModule {

    /**
     * Returns the stable module identifier used for conflict detection and diagnostics.
     *
     * @return non-blank, single-line identifier
     */
    String id();

    /**
     * Contributes providers and semantic aliases to one configuration. Called once for each build of a
     * builder on which a module was installed, never for a copy with the same modules.
     *
     * @param context scoped contribution context
     */
    void configure(ExtensionModuleContext context);
}
