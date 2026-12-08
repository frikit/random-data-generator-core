---
layout: page
title: Scala
permalink: /scala/
---

# random-data-generator for Scala

Scala code can call `random-data-generator-core` directly. The
[random-data-generator-scala](https://github.com/frikit/random-data-generator-scala) repository adds a Scala 3 API,
which also lets object generation build case classes, and ScalaTest and MUnit integrations that give each test a seed
and report it on failure.

No version is released yet; the first of each module will be `0.1.0`. Every module is compiled with Scala 3.3, the LTS
line that newer Scala 3 compilers read, for Java 17, and runs on Java 17 or later.

## Modules

| Artifact | What it adds |
|:---|:---|
| `random-data-generator-scala_3` | `rdg[A]`, `rdgList[A](n)` and `rdgGenerator[A]` over an `Rdg` session, seeded or not, syntax on core's `Generator`, and the construction adapter that builds case classes and case objects |
| `random-data-generator-scalatest_3` | `RdgSuite`, a session per test of a synchronous ScalaTest suite, with the seed and replay commands printed on failure |
| `random-data-generator-munit_3` | `RdgSuite` for MUnit's `FunSuite`, with the same contract |

These modules version on their own; this page names their version. Each brings `random-data-generator-core`; the 0.1.x
line depends on core 0.1.x. The ScalaTest module brings `scalatest-core` and the MUnit module `munit`, at the versions
they are built and tested with. No bill of materials covers these modules, so declare each module's version.

sbt:

```scala
libraryDependencies ++= Seq(
  "io.github.frikit" %% "random-data-generator-scala" % "0.1.0" % Test,
  "io.github.frikit" %% "random-data-generator-scalatest" % "0.1.0" % Test, // or:
  "io.github.frikit" %% "random-data-generator-munit" % "0.1.0" % Test
)
```

Mill:

```scala
def mvnDeps = Seq(mvn"io.github.frikit::random-data-generator-scala:0.1.0")
```

Releases: [random-data-generator-scala releases](https://github.com/frikit/random-data-generator-scala/releases).

## Scala API

```scala
import io.github.frikit.rdg.generator.GeneratorConfig
import io.github.frikit.rdg.scaladsl.*

final case class Address(street: String, city: String)
final case class User(name: String, email: String, address: Option[Address], tags: List[String], country: String = "NL")

given Rdg = Rdg.seeded(42L)   // every call below draws from this session

val user = rdg[User]          // email is an email address; country keeps its default
val users = rdgList[User](10) // the next ten users of the same stream
val next = rdgGenerator[User] // the session's generator: sample, take(n), lazyList

// A field override, through core's configuration:
val ada: io.github.frikit.rdg.generator.Generator[String] = () => "Ada"
val config = GeneratorConfig.builder().seed(42L).objectOverride(classOf[User], "name", ada).build()
val named = rdg[User](using Rdg(config))
```

A session (`Rdg(config)`, `Rdg.seeded(seed)`, `Rdg.unseeded()`) holds a core `GeneratorConfig` and one core
`ObjectGenerator` per class, so repeated calls continue one stream and the same seed repeats the sequence. Without a
given `Rdg`, each call uses a new unseeded session. A session is not thread-safe.

A case class is built through its constructor, with core's name semantics, constraints, overrides and annotations;
a case object is its one instance. `Option`, `List`, `Vector`, `Seq`, `Set`, `Map`, `BigDecimal` and `BigInt` are
generated through their Java counterparts. A generated `Set` or `Map` iterates in the order the seed gave its
entries, in every JVM run, and is serializable when its entries are. A default parameter value is kept unless an
override names the parameter or its type. A type override for a Scala type, such as
`objectOverride(classOf[BigDecimal], generator)`, gives every value of that type, also inside an `Option` or a
collection. Core's generators take the session's configuration: `Generators.ofEmail(session.config)`.

## ScalaTest and MUnit

```scala
import io.github.frikit.rdg.scaladsl.*
import io.github.frikit.rdg.scalatest.RdgSuite // or io.github.frikit.rdg.munitsupport.RdgSuite with munit.FunSuite

class CheckoutSpec extends org.scalatest.funsuite.AnyFunSuite with RdgSuite {
  test("rejects a duplicate customer") {
    val user = rdg[User] // this test's session
    ...
  }
}
```

Each test gets its own session, seeded with the replay setting when one is set, else the suite's `rdgSeed`
(`override protected def rdgSeed = Some(42L)`), else a random seed. A failing test prints its seed and sbt and Mill
commands that replay it. The replay setting is `rdg.scalatest.seed` (ScalaTest's config map, then the system
property, then `RDG_SCALATEST_SEED`) or `rdg.munit.seed` (the system property, then `RDG_MUNIT_SEED`).

```text
random-data-generator: test 'rejects a duplicate customer' of demo.CheckoutSpec failed with seed 8504434773308442864. Override rdgSeed with Some(8504434773308442864L) in the suite to pin it in source.
Replay with sbt: sbt 'testOnly demo.CheckoutSpec -- -t "rejects a duplicate customer" -Drdg.scalatest.seed=8504434773308442864'
Replay with Mill: mill app.test.testOnly 'demo.CheckoutSpec' -- -t "rejects a duplicate customer" -Drdg.scalatest.seed=8504434773308442864
```

The first line always starts with `random-data-generator: test '<test>' of <suite> failed with seed <seed>`; for
the suite's pin it goes on with `, pinned by rdgSeed.`, and for a replay setting with `, set by <where>.`. The
commands select the failing test alone: ScalaTest by its exact name (`-t`), MUnit by `"<suite>.<test>"`. They
run the whole suite instead where the test's name holds a quote, a backslash, a `$` or a backtick, and MUnit's
also where the name holds a character that MUnit's runner writes as an escape, such as a tab, or where its
selector could run another test of the suite, as for one of two tests of one name.

A test that did not fail is not reported: not a cancelled or a pending ScalaTest test, nor an MUnit test that an
assumption skips, also when a teardown after it fails. A test that passed is reported when a teardown after it
fails, since the teardown may have failed on the test's data: MUnit's `afterEach`, of the suite or of a fixture,
and in ScalaTest the `afterEach` of a `BeforeAndAfterEach` that comes before `RdgSuite`
(`with BeforeAndAfterEach with RdgSuite`).

A helper outside the suite sees the test's session only if it takes one:
`def customer()(using Rdg): Customer = rdg[Customer]`. The session exists on the test's thread only, so in an
`IO`, a `Future` or another thread `rdgSession` fails rather than give another test's seed: read it on the test's
thread and pass it in, as in `val session = rdgSession` and then `IO(rdg[Customer](using session))`.

## Limits of this version

`rdg[A]` knows only the class of `A`, so `rdg[List[User]]` fails: use `rdgList[User](n)`. Primitive type arguments
such as `Option[Int]` are erased to `Object` in the class file and fail; declare `Option[java.lang.Integer]` or give
the field an override. Recursive case classes, generic case classes, tuples and `Either` as parameters, and Scala 3
enums other than those that extend `java.lang.Enum` are not supported, and fail with a message that names the limit
and the way out. A sealed trait or an abstract class is not generated on its own, because nothing says which
subclass to build: name it with `objectSubtype(classOf[Payment], classOf[Card])`, or register a type override,
for the root and for a parameter alike. A `private var` of a case class, and a private field of a superclass that
no setter writes, keep what the class gave them, so a value that the class memoizes stays right; two fields of
one name in a case class and its superclass that need different treatment fail with a message that names both
classes. The [README](https://github.com/frikit/random-data-generator-scala#limits-of-this-version) lists
every limit, including those that do not fail, such as an `Option`'s content, which is generated without name
semantics.

## Examples

[`examples/`](https://github.com/frikit/random-data-generator-scala/tree/main/examples) of
random-data-generator-scala: an sbt build with ScalaTest and a Mill build with MUnit, which also show the replay
command that a failing test prints.

Showcases: [random-data-generator-scala-examples](https://github.com/frikit/random-data-generator-scala-examples),
small projects that use the Scala modules the way a team would: an HTTP service on http4s tested with ScalaTest
(sbt), and a bank ledger tested with MUnit (Mill).
