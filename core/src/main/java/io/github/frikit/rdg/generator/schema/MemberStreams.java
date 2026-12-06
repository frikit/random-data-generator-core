/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.schema;

import io.github.frikit.rdg.internal.StreamSeeds;
import java.nio.charset.StandardCharsets;

/**
 * The random sources of the members of one nested object.
 *
 * <p>In a seeded schema, whose values draw from named streams, each member draws from a stream of its own,
 * which one draw from the object's stream and the member's name seed: the stream that
 * {@code GenerationRecipe.deriveChildSeed(draw, "schema|member=" + name.length() + ':' + name)} seeds. A
 * member's value then depends neither on the order of the members nor on which others there are, and two
 * objects that draw from one stream in turn, such as the items of a list, still differ. Elsewhere there is no
 * seed to derive from, and the members share the object's source and draw from it in turn.
 */
final class MemberStreams {

    private static final byte[] PREFIX = "schema|member=".getBytes(StandardCharsets.UTF_8);

    private final SchemaContext context;
    private final boolean named;
    private final long prefix;

    /**
     * The sources of the members of the object that a context's source gives, which takes one draw from a
     * named stream and none from any other source.
     */
    MemberStreams(SchemaContext context) {
        this.context = context;
        this.named = context.random() instanceof Schema.FieldStream;
        this.prefix =
                named ? StreamSeeds.fold(StreamSeeds.start(context.random().nextLong()), PREFIX) : 0L;
    }

    /** The part of a member's stream identity that follows the prefix, which a provider keeps for each member. */
    static byte[] identity(String name) {
        return (name.length() + ":" + name).getBytes(StandardCharsets.UTF_8);
    }

    /** The context that a member's provider draws from: its own stream, or the object's shared source. */
    SchemaContext member(byte[] identity) {
        return named
                ? new SchemaContext(
                        context.locale(),
                        new Schema.FieldStream(StreamSeeds.finish(StreamSeeds.fold(prefix, identity))),
                        context.recordIndex())
                : context;
    }
}
