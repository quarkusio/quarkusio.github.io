# Quarkus 4: fewer releases, same fixes

In 2026, we cut 80 Quarkus releases: one every four days. 17 of them were emergency releases, so about one every three weeks, outside any plan.

Each release is an upgrade that someone has to evaluate, test and roll out. Each emergency release lands on top of what your team had planned, and on top of what ours had planned.

Quarkus 4 comes with a new release cadence. It started with 4.0, on November 25th.

**TL;DR**

- **If you follow the latest release:** a feature release every 2 months instead of every month. Each one gets two patch releases, 2 and 6 weeks after it ships.
- **If you run an LTS:** the rhythm does not change. A new LTS every 6 months, maintained for 12 months, patched every 2 months. Its base release is now 2 months old instead of 1.
- **If you are on 3.x:** 3.40 is the last 3.x release. It stays an LTS, patched every 2 months, until the end of September 2027.
- **For everyone:** fixes are merged and backported as before. They ship in the next scheduled release.

## One release every four days

Until now, Quarkus shipped a minor release every month and a micro release every week. On top of that came LTS micro releases, and emergency releases whenever a CVE showed up, in Quarkus or in one of its dependencies.

![Tally marks: 80 Quarkus releases in 2026, 17 of them emergency releases, against about 30 a year with the new cadence](/assets/images/posts/release-cadence-4/releases.webp)
*Every Quarkus release in 2026, one mark each, in release order. Red marks are emergency releases. Below: one year with the new cadence.*

The emergency releases are the four-part versions, such as 3.33.4.1. We shipped 6 of them in 2025, and 17 in 2026. The volume of CVEs, in Quarkus and in its dependencies, keeps growing. A release for each one does not scale.

There are other reasons:

- **Quarkus is mature.** Most users value predictability more than a monthly flow of features. We keep innovating: features still land on `main` every day and ship six times a year, in fewer, larger releases.
- **Many organizations cannot follow a monthly minor.** The LTS exists for them, but the monthly train still sets the pace for everyone else.
- **Every release costs.** Each one takes days of work from the release team, and it adds artifacts to Maven Central, which is not free to run (see [Sonatype's statement](https://www.sonatype.com/blog/open-publishing-commercial-scale)).

So the question was: how do we release less often, in a predictable way, without slowing down fixes or weakening the LTS? The answer is in [ADR 0010](https://github.com/quarkusio/quarkus/blob/main/adr/0010-quarkus4-release-cadence.adoc). Here is what it means for you.

## One cycle, eight weeks

Everything revolves around a two-month cycle. Take 4.0:

![Timeline of one 8-week cycle: 4.0.1, the first public 4.x release, at week 0, 4.0.2 at week 2, 4.0.3 at week 6, 4.1.0 at week 8. Fixes merged in weeks 0 to 2 ship in 4.0.2, weeks 2 to 6 in 4.0.3, weeks 6 to 8 in the next feature release. Longest wait: 4 weeks.](/assets/images/posts/release-cadence-4/cycle.webp)
*One feature release cycle. Fixes are merged as soon as they are ready, and ship in the next release on the timeline.*

- **Week 0:** 4.0.1 ships. It is the first public 4.x release: 4.0.0 was not published.
- **Week 2:** 4.0.2. Early adopters upgrade in the first days, so most regressions show up here. This patch fixes them fast.
- **Week 6:** 4.0.3. Many users wait for the first patch before they upgrade. This patch fixes what they find.
- **Week 8:** 4.1.0 ships. No patch in the last two weeks: the next feature release replaces it.

> [!NOTE]
> The figures count in weeks to keep things simple. The real calendar counts in months: a feature release ships every two months, on a fixed day. So a cycle lasts 8 or 9 weeks, and the extra days fall at the end of the cycle.

That gives 6 feature releases a year instead of 11.

## If you follow the latest release

### Your fix is merged. When does it ship?

- A fix (bug, CVE, dependency bump) is merged on `main`.
- It is backported to the latest feature release, and to the affected LTS branches.
- It ships in the next scheduled release.

| Fix merged in... | Ships in... | Longest wait |
| --- | --- | --- |
| weeks 0 to 2 | the first patch (week 2) | 2 weeks |
| weeks 2 to 6 | the second patch (week 6) | 4 weeks |
| weeks 6 to 8 | the next feature release (week 8) | 2 weeks |

The longest wait is 4 weeks.

### The next dates

| Date | Release |
| --- | --- |
| November 26th, 2026 | 4.0.1 |
| December 9th, 2026 | 4.0.2 |
| January 6th, 2027 | 4.0.3 |
| January 27th, 2027 | 4.1.0 |
| February 10th, 2027 | 4.1.1 |
| March 10th, 2027 | 4.1.2 |
| March 31st, 2027 | 4.2.0 (LTS) and 4.3.0 |
| April 14th, 2027\* | 4.3.1 |
| May 12th, 2027\* | 4.3.2 |
| May 26th, 2027\* | 4.4.0 |

*\** Projected. These are Platform release dates. The [Release Planning page](https://github.com/quarkusio/quarkus/wiki/Release-Planning) has the current calendar.

## If you run an LTS

Almost nothing changes:

- a new LTS every 6 months, at the end of March and at the end of September;
- each LTS is maintained for 12 months, and gets a patch release every 2 months;
- an LTS is still cut from the previous feature release, not from `main`.

The difference is the age of that base release. It used to be one month old. It is now two months old, and patched twice: twice the hardening time.

On LTS day, two releases ship together. At the end of March 2027, 4.2, the LTS, is cut from the 4.1 branch, and 4.3 ships from `main`. That is why the feature releases go 4.1, 4.3, 4.4...

## If you are still on 3.x

3.40 is the last 3.x release. There will be no more 3.x feature releases.

- **3.33 LTS** ends at the end of March 2027. Move to 3.40.
- **3.40 LTS** is patched every 2 months, until the end of September 2027. Move to 4.2 LTS, released at the end of March 2027.

![Gantt chart of LTS releases: 3.33 until March 2027, 3.40 until September 2027, 4.2 March 2027 to March 2028, 4.6 September 2027 to September 2028, 4.10 March 2028 to March 2029, 4.14 from September 2028. Consecutive LTS releases overlap for 6 months.](/assets/images/posts/release-cadence-4/lts.webp)
*LTS releases, past and projected. Each one lives 12 months. Two consecutive LTS releases overlap for 6 months: that is your migration window.*

## When it can't wait

Emergency releases still exist. They are rare, and decided case by case.

| What happens | Latest feature release | LTS |
| --- | --- | --- |
| The core framework is critically broken | Emergency release | Emergency release |
| Critical CVE in Quarkus code | Emergency release | Emergency release |
| Other CVE in Quarkus code | Next scheduled release | Next LTS patch |
| CVE in a third-party dependency | Next scheduled release | Next LTS patch |
| Critical third-party CVE, exploitable in a Quarkus application without specific configuration or code | Emergency release | Emergency release |

This table is a guideline, not a contract. No two CVEs are alike: we always look at the context, such as severity, how exploitable it is in a typical Quarkus application, and the mitigations available, and decide case by case.

Most third-party CVEs need a specific setup to be exploitable. Those ship in the next scheduled release: at most 4 weeks for the latest feature release, 2 months for an LTS. Until then, you can override the dependency version: see [the FAQ below](#dependency-override).

Embargoed CVEs are prepared privately, as before. When we can, we align the disclosure with an LTS patch date.

There is one uncomfortable case. Sometimes the fixed version of a dependency breaks compatibility, or the dependency is no longer maintained. LTS users may then get the fix only by moving to a newer feature release. We document the issue and the available mitigations. That was already the case before.

## What this costs

This cadence is a trade-off. Here is what you give up:

- **Fewer patch releases per feature release.** Two, instead of a weekly micro. A bug found in week 3 waits until week 6.
- **More dependency overrides on your side.** A third-party CVE that is not critical waits for the next release. If your security scanner disagrees, you override the version yourself.

And here is what you get: fewer upgrades to plan, 8 minor versions a year instead of 11, regressions fixed within two weeks of a feature release, and an LTS built on a release that has been public for two months.

## What we promise

- **Every 2 months:** a new feature release.
- **2 and 6 weeks after each feature release:** a patch release.
- **Every 6 months:** a new LTS, hardened for 2 months, maintained for 12 months, and patched every 2 months.
- **Always:** fixes are merged and backported in the open.
- **When it matters:** an emergency release for critical issues, decided case by case.

## What if?

*What if I want a feature in the next LTS?*

Get it into the feature release the LTS is cut from. For 4.2 LTS, that is 4.1, at the end of January 2027. Don't wait for the last day: reviews take time, and CI is busy before a release.

*What if I want a feature in an existing LTS?*

No. Features go into feature releases. The next LTS will have it.

<a id="dependency-override"></a>*What if a CVE in a dependency can't wait for the next release?*

If it is critical, it gets an emergency release: see the table above. Otherwise, you can override the version in your build. In Maven, a version you declare in your own `dependencyManagement` wins over the one the Quarkus BOM imports. For example, with SnakeYAML:

```xml
<dependencyManagement>
  <dependencies>
    <!-- Declared here, so this version wins over the Quarkus BOM -->
    <dependency>
      <groupId>org.yaml</groupId>
      <artifactId>snakeyaml</artifactId>
      <version>2.x</version> <!-- the version with the fix -->
    </dependency>
    <dependency>
      <groupId>${quarkus.platform.group-id}</groupId>
      <artifactId>${quarkus.platform.artifact-id}</artifactId>
      <version>${quarkus.platform.version}</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>
```

Do this only for plain libraries. Do not override the versions of dependencies that Quarkus integrates deeply, such as Netty, Vert.x or Hibernate ORM: wait for the Quarkus release. Remove the override when the next Quarkus release ships. *Does the Quarkus Platform follow the same cadence?*

Yes. The dates in this post are Platform release dates.

*Where do I find the dates?*

On the [Release Planning page](https://github.com/quarkusio/quarkus/wiki/Release-Planning).
