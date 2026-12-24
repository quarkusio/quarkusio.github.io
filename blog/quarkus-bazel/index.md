# Introducing Bazel support for Quarkus

In August 2019, someone asked [how to build a Quarkus application with Bazel](https://github.com/quarkusio/quarkus/issues/3741). At the time, Quarkus had a Maven plugin and a Gradle plugin. Over the next seven years, people kept asking about Bazel.

At [Splio](https://splio.com/), the question came up when we wanted to bring our multi languages projects, including Quarkus, together in a monorepo. I was using Gradle for Quarkus. Could we build everything with [Bazel](https://bazel.build) and still get live reload in Quarkus dev mode?

Today we can. For an application named `greeting`, starting dev mode takes one command, `bazel run //:greeting_dev`.

The rules that grew out of that work now live in [quarkusio/quarkus-bazel-rules](https://github.com/quarkusio/quarkus-bazel-rules). You can find them on the Bazel Central Registry as [`rules_quarkus`](https://registry.bazel.build/modules/rules_quarkus). Version 2.0.0 adds support for Quarkus 4.

## Why Bazel?

Say you have a Quarkus service and a Go command-line tool in the same repository. You run `bazel test //...` to test both. Then you fix a typo in the help message of the Go tool. Do you need to start Quarkus again to run the very same tests?

Bazel knows which files and libraries each target depends on. If none of the inputs to your Quarkus tests have changed, Bazel can reuse the previous results. With a [remote cache](https://bazel.build/remote/caching), your colleagues and your CI builds can reuse them too.

## Why does Quarkus need its own rules?

Bazel already knows how to compile Java. Quarkus still has work to do after compilation.

During *augmentation*, Quarkus reads your compiled classes and configuration, runs the build steps of your extensions, and generates bytecode. In a Maven or Gradle build, the Quarkus plugin takes care of this step.

You could run Gradle or Maven inside Bazel. That works, but Bazel cannot cache or parallelize the individual steps inside that build.

`rules_quarkus` calls the Quarkus build API directly. There is no Maven or Gradle build behind the scenes. Bazel sees augmentation as a separate build step, called an *action*. It knows which inputs the action uses and can cache the result.

## Running Quarkus in dev mode

Let's take a small REST application with a single `/hello` endpoint. If you're already using Bazel, the Java code can stay in its usual `java_library` target, called `lib` here. With the rules configured, add `quarkus_app` to your root `BUILD.bazel` file.

```python
load("@quarkus//:defs.bzl", "quarkus_app")

quarkus_app(
    name = "greeting",
    version = "1.0.0",
    deps = [":lib"],
)
```

`quarkus_app` runs augmentation, packages the application, and creates a `greeting_dev` target for dev mode.

```shell
bazel run //:greeting_dev  # start dev mode
bazel build //:greeting    # package the application
bazel run //:greeting      # run it in production mode
```

You get live reload, the Dev UI, and Dev Services. When you save a Java file, Bazel recompiles it and Quarkus reloads the application.

For continuous testing, add a `quarkus_test` target named `test` and set `continuous_test = ":test"` on `quarkus_app`. The [first service in the monorepo example](https://github.com/quarkusio/quarkus-bazel-rules/blob/main/examples/monorepo/services/svc01/BUILD.bazel) shows the two targets together. You can also run the tests directly with `bazel test //...`.

<details>
<summary>Workspace setup for the greeting application</summary>

Declare the rules, extensions, and Quarkus version in `MODULE.bazel`.

```python
bazel_dep(name = "rules_java", version = "9.6.1")
bazel_dep(name = "rules_jvm_external", version = "7.0")
bazel_dep(name = "rules_quarkus", version = "2.0.0")

maven = use_extension("@rules_jvm_external//:extensions.bzl", "maven")
maven.install(
    artifacts = [
        "io.quarkus:quarkus-arc",
        "io.quarkus:quarkus-rest",
    ],
    boms = ["io.quarkus.platform:quarkus-bom:4.0.2.1"], # <1>
    excluded_artifacts = [ # <2>
        "jakarta.enterprise:jakarta.enterprise.cdi-api",
        "jakarta.enterprise:jakarta.enterprise.lang-model",
    ],
    lock_file = "//:maven_install.json",
)
use_repo(maven, "maven")

quarkus = use_extension("@rules_quarkus//quarkus:extensions.bzl", "quarkus")
quarkus.toolchain(
    lock_file = "//:maven_install.json",
    quarkus_version = "4.0.2.1",
)
use_repo(quarkus, "quarkus")
```

1. The same platform BOM as in a Maven project.
2. For Quarkus 4, exclude the old CDI coordinates because Coursier cannot resolve their relocation. Quarkus already brings in the new artifacts.

Quarkus 4 requires Java 21 or later. These settings in `.bazelrc` select Java 21.

```properties
common --java_language_version=21
common --java_runtime_version=remotejdk_21
common --tool_java_language_version=21
common --tool_java_runtime_version=remotejdk_21
```

Here is the `lib` target used above. Add it to the same `BUILD.bazel` file, keeping both `load` statements at the top.

```python
load("@rules_java//java:java_library.bzl", "java_library")

java_library(
    name = "lib",
    srcs = glob(["src/main/java/**/*.java"]),
    resources = glob(["src/main/resources/**"]),
    deps = [
        "@maven//:io_quarkus_quarkus_arc",
        "@maven//:io_quarkus_quarkus_rest",
        "@maven//:jakarta_ws_rs_jakarta_ws_rs_api",
    ],
)
```

You declare the runtime extensions you use, just as you would in a `pom.xml`. The rules read each extension's descriptor to find its deployment artifact.

Finally, generate the dependency lock file and check it into version control.

```shell
touch maven_install.json
REPIN=1 bazel run @maven//:pin
```

</details>

## One contract, two languages

Now suppose the Go tool needs to display the name of an item returned by your Quarkus service. Say you add a `name` field to the `Item` message in `item.proto`. How do you get that change into both applications?

In the [monorepo example](https://github.com/quarkusio/quarkus-bazel-rules/blob/main/examples/monorepo/contracts/BUILD.bazel), the Quarkus gRPC extension and the Go rules read the same file. Here's the relevant part of `contracts/BUILD.bazel`, with most of the Java dependencies omitted.

```python
quarkus_java_library( # <1>
    name = "contracts_java",
    codegen_srcs = ["src/main/proto/item.proto"],
    deps = [
        "@maven//:io_quarkus_quarkus_grpc",
        # ...
    ],
)

proto_library(
    name = "contracts_proto",
    srcs = ["src/main/proto/item.proto"],
)

go_proto_library( # <2>
    name = "contracts_go",
    importpath = "acme.org/contracts",
    proto = ":contracts_proto",
)
```

1. Quarkus generates the Java classes, with its own gRPC extension.
2. The standard Go rules generate the Go package.

Run `bazel build //contracts/...` in the example to generate both libraries. The [Go tool](https://github.com/quarkusio/quarkus-bazel-rules/blob/main/examples/monorepo/tools/cli/main.go) depends on `//contracts:contracts_go` and calls `item.GetName()`. A Quarkus service can use `//contracts:contracts_java` the same way.

Once you have tests for both consumers, run `bazel test //...` after editing the contract. Bazel can follow the dependencies from that one file to the affected tests in both languages. There is no artifact to publish between the two, and no version to keep in sync.

## What happens when you change one service?

The example monorepo contains ten small Quarkus services. Each has a REST endpoint and a `@QuarkusTest`, and all ten use the same library. The benchmark script asks Bazel to build all ten applications every time.

These timings come from a MacBook Air with an Apple M5 running Bazel 9.4.0, `rules_quarkus` 2.0.0, and Quarkus 4.0.2.1.

| What changed since the last build? | Time | Augmentations |
| --- | --- | --- |
| Clean build with an empty disk cache | 22 s | 10 |
| Nothing | 0.1 s | 0 |
| One service | 2 s | 1 |
| The shared library | 11 s | 10 |
| Clean build with a populated disk cache | 2 s | 0, all from the cache |

Both edits changed a single string. Changing `"svc01"` in one REST endpoint triggered one augmentation, and the build took 2 seconds. Changing `"Hello from "` in the shared library triggered all ten, and the build took 11 seconds. The cost of a build depends on what your change affects, not on the size of the repository.

For the last build, the script ran `bazel clean` but kept the local disk cache. Bazel fetched all ten applications from the cache. A CI runner can do the same with a shared remote cache, although transferring the files over the network takes time.

Tests follow the same logic. After a change in one service, `bazel test //services/...` ran one test out of ten and reused the nine other results from the cache.

> [!NOTE]
> These services are tiny, and the dependencies were already downloaded. The timings show how much work Bazel does after each edit. They don't tell you how it compares with Maven or Gradle.

You can try it yourself by running `./benchmark.sh` in the [monorepo example](https://github.com/quarkusio/quarkus-bazel-rules/tree/main/examples/monorepo).

## Packaging, testing, and extensions

By default, `bazel build //:greeting` produces a Fast JAR. You can also build an Uber JAR, a mutable JAR, a legacy JAR, or an AOT JAR. For a native executable, you can use a local GraalVM installation or run the build in a container.

You can run `@QuarkusTest` and `@QuarkusIntegrationTest` tests and collect coverage with `bazel coverage`. The rules also support extensions that generate Java sources, such as gRPC and Avro. If you write your own Quarkus extensions, you can build them alongside the applications that use them or publish them for others to use.

## Supported versions

At the time of writing, there are two release lines.

| rules_quarkus | Quarkus | Java |
| --- | --- | --- |
| 2.x | 4.0.2.1 | 21+ |
| 1.x | 3.33.5.1 LTS and 3.40.2.1 LTS | 17+ |

Both release lines support Bazel 7, 8, and 9 and require Bzlmod, Bazel's module system.

All the Quarkus applications in a workspace share one Quarkus version. Before you upgrade, check that a release of `rules_quarkus` supports the exact version you want to use.

## Known limitations

- A Fast JAR built on two machines with a different time zone or locale is [not yet identical byte for byte](https://github.com/quarkusio/quarkus-bazel-rules/issues/195). Quarkus itself has [made great progress on reproducible builds](/blog/quarkus-insights-263-quarkus-build-reproducibility/), and the rules have to catch up.
- `bazel test --test_filter` [is ignored](https://github.com/quarkusio/quarkus-bazel-rules/issues/201) by `quarkus_test`, and Lombok [needs a fix](https://github.com/quarkusio/quarkus-bazel-rules/issues/198).
- We run CI on Linux. We haven't tested Windows.

## Should you switch to Bazel?

If you have one application, or a few of them, probably not. Maven and Gradle work very well with Quarkus, and [they got faster this year](/blog/building-large-applications/). Bazel asks you to write `BUILD` files and list your dependencies target by target.

Bazel can be particularly useful when several teams share code across projects written in different languages. If your company already uses Bazel, you can now add a Quarkus service without adding a second build tool.

## Thanks

Thanks to [Max Rydahl Andersen](https://github.com/maxandersen), who encouraged me to [start a discussion with the Quarkus team](https://github.com/quarkusio/quarkus/discussions/54762) when we met at Devoxx France early in the project.

Thanks to [Clement Escoffier](https://github.com/cescoffier), who invited me to present the project at a Quarkus community call.

Thanks to [George Gastaldi](https://github.com/gastaldi) and [Guillaume Smet](https://github.com/gsmet), who [set up the project](https://github.com/quarkusio/quarkus/issues/57182) in the `quarkusio` organization.

Thanks also to [Alexey Loubyansky](https://github.com/aloubyansky), whose feedback led me to rework how the rules resolve dependencies, and to everyone who joined the discussion.

## Try it on your machine

If you have [Bazelisk](https://github.com/bazelbuild/bazelisk) and JDK 21 or later installed, you can try dev mode without writing a single `BUILD` file. Bazelisk runs the Bazel version that the example asks for. The first start takes longer, because Bazel has to download the dependencies.

```shell
git clone https://github.com/quarkusio/quarkus-bazel-rules.git
cd quarkus-bazel-rules/examples/monorepo
bazel run //services/svc01:svc01_dev
```

Open [/hello](http://localhost:8080/hello). You should see `Hello from svc01`.

Now change `Hello from` to `Hello again from` in the shared library's [`Greetings.java`](https://github.com/quarkusio/quarkus-bazel-rules/blob/main/examples/monorepo/common/src/main/java/org/acme/common/Greetings.java) and refresh the page. You should see `Hello again from svc01`. That's the same change that affected all ten applications in the build above.

The [Getting Started guide](https://github.com/quarkusio/quarkus-bazel-rules/blob/main/docs/getting-started.md) walks you through setting up your own application. The [examples](https://github.com/quarkusio/quarkus-bazel-rules/tree/main/examples) cover gRPC, PostgreSQL, native executables, container images, and a custom extension.

If you're already using Bazel, how do you build your Quarkus applications today? What's missing from the rules? Join the discussion on [Zulip](https://quarkusio.zulipchat.com/) or [open an issue on GitHub](https://github.com/quarkusio/quarkus-bazel-rules/issues).
