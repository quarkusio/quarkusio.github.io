# Quarkus 4.0.2 - Maintenance release, Camel Quarkus back in the Platform

Today, we released Quarkus 4.0.2, a maintenance release for our 4.0 release train.

This release contains bugfixes and documentation improvements. It should be a safe upgrade for anyone already using 4.0.

It is also an important release for the Quarkus Platform as several Platform members that were still being migrated when we released Quarkus 4.0 are now back.

## Back in the Quarkus Platform

The following Platform members have been ported to Quarkus 4 and are back in the Quarkus Platform:

- Camel Quarkus 4.0.0, based on Camel 4.24 ([announcement](https://camel.apache.org/blog/2026/12/camel-quarkus-release-4.0.0/), [release notes](https://camel.apache.org/releases/q-4.0.0/))
- Quarkus Operator SDK 8.0.0
- Quarkus HTTP Problem 4.0.0
- Quarkus MCP Server 3.0.0.Alpha1

Camel Quarkus 4.0.0 comes with breaking changes: make sure you read the [Camel Quarkus 4.0.0 migration guide](https://camel.apache.org/camel-quarkus/next/migration-guide/4.0.0.html) before upgrading.

Quarkus Flow, Quarkus Google Cloud Services, and Blaze-Persistence are still being migrated and will be added back to the Platform soon.

## Update

To update to Quarkus 4.0, we recommend updating to the latest version of the Quarkus CLI and run:

```bash
quarkus update --stream=4.0
```

Note that `quarkus update` can update your applications from any version of Quarkus (including 2.x) to Quarkus 4.0.

For more information about the adjustments you need to make to your applications, please refer to the [Quarkus 4.0 migration guide](https://github.com/quarkusio/quarkus/wiki/Migration-Guide-4.0).

## Full changelog

You can get the full changelog of [4.0.2](https://github.com/quarkusio/quarkus/releases/tag/4.0.2) on GitHub.

## Come Join Us

We value your feedback a lot so please report bugs, ask for improvements... Let's build something great together!

If you are a Quarkus user or just curious, don't be shy and join our welcoming community:

- provide feedback on [GitHub](https://github.com/quarkusio/quarkus/issues);
- craft some code and [push a PR](https://github.com/quarkusio/quarkus/pulls);
- discuss with us on [Zulip](https://quarkusio.zulipchat.com/) and on the [mailing list](https://groups.google.com/d/forum/quarkus-dev);
- ask your questions on [Stack Overflow](https://stackoverflow.com/questions/tagged/quarkus).
