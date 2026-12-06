/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Parameter;
import java.util.HashSet;
import java.util.Set;

/**
 * Checks that each by-name override, {@code objectOverride(ownerType, name, generator)}, names a member of
 * its owner type, so that a misspelled name fails instead of being ignored.
 *
 * <p>The check runs when generation first builds an object of the owner type or of one of its subclasses,
 * the objects the override can reach, and before any member of that object is generated. A member is a
 * field that the owner type declares or inherits, a record component, or a parameter of one of its
 * constructors, by name or as {@code constructorArg<index>}. A field that a JDK class declares is none, since
 * generation leaves it as the constructor set it. A type that a construction adapter builds names
 * its members its own way, so its overrides are not checked.
 */
final class ByNameOverrides {

    private ByNameOverrides() {}

    /**
     * Checks the by-name overrides of {@code builtType} and of each of its superclasses that this generator
     * has not checked yet.
     *
     * @throws IllegalArgumentException if an override names no member of its owner type
     */
    static void check(ObjectGeneratorConfig config, UniqueFieldTracker tracker, Class<?> builtType) {
        for (Class<?> owner = builtType; owner != null; owner = owner.getSuperclass()) {
            if (tracker.checkedByNameOverrides(owner)) {
                continue;
            }
            Set<String> names = config.getByNameOverrideNames(owner);
            if (!names.isEmpty() && !namesItsOwnMembers(owner, tracker)) {
                Set<String> members = memberNames(owner);
                for (String name : names) {
                    if (!members.contains(memberOf(name))) {
                        throw new IllegalArgumentException("objectOverride(" + owner.getName() + ", \"" + name
                                + "\") matches no member of " + owner.getName()
                                + ": name a field it declares or inherits, a record component or a constructor"
                                + " parameter");
                    }
                }
            }
            tracker.markCheckedByNameOverrides(owner);
        }
    }

    /**
     * The member an override name addresses: the name itself, or the member whose elements it names, such
     * as {@code children} for {@code children[]} and {@code prices} for {@code prices.value}.
     */
    static String memberOf(String name) {
        int end = name.length();
        for (int index = 0; index < name.length(); index++) {
            char c = name.charAt(index);
            if (c == '[' || c == '.') {
                end = index;
                break;
            }
        }
        return name.substring(0, end);
    }

    /**
     * Whether an override name addresses a parameter of one of the type's own constructors by its compiled
     * name. Such an override is the constructor's, and does not reach a field of that name that a superclass
     * declares.
     */
    static boolean namesConstructorParameter(Class<?> owner, String name) {
        String member = memberOf(name);
        for (Constructor<?> constructor : owner.getDeclaredConstructors()) {
            for (Parameter parameter : constructor.getParameters()) {
                if (parameter.getName().equals(member)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether a construction adapter builds the type, and so gives its members names of its own. */
    private static boolean namesItsOwnMembers(Class<?> owner, UniqueFieldTracker tracker) {
        return tracker.constructionAdapter(owner, ObjectGenerator::constructionAdapterFor)
                        .isPresent()
                || ObjectGenerator.requiresKotlinConstructionAdapter(owner);
    }

    private static Set<String> memberNames(Class<?> owner) {
        // A record component has a field of its name, so the fields name every component.
        Set<String> names = new HashSet<>();
        // Up to the first JDK class, whose fields generation does not fill.
        for (Class<?> type = owner; type != null && type.getClassLoader() != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                names.add(field.getName());
            }
        }
        for (Constructor<?> constructor : owner.getDeclaredConstructors()) {
            Parameter[] parameters = constructor.getParameters();
            for (int index = 0; index < parameters.length; index++) {
                // As ObjectGenerator names a constructor parameter: by name, or by position without -parameters.
                names.add(parameters[index].getName());
                names.add("constructorArg" + index);
            }
        }
        return names;
    }
}
