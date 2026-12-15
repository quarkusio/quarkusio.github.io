# Quarkus Insights #272: Optimizing Santa's travels with Timefold

This summary was generated using AI, reviewed by humans - [watch the video](https://www.youtube.com/watch?v=5kqf7eaPhEw) for the full story.

## Quarkus Insights #272: Optimizing Santa's travels with Timefold

Santa has a serious logistics problem: toys to make, elf shifts to schedule, and one night to reach every child on the nice list. In episode 272, the last episode of the year, hosts Holly Cummins and Eric Deandrea welcome Tom Cools, organizer of the [Belgian Java user group](https://bejug.github.io/), [Java Champion](https://dev.java/community/jcs/), and engineer at [Timefold](https://timefold.ai/). Tom uses Santa's route to show why planning problems are so hard, why intuitive approaches break down, and how a solver lets Java developers describe a problem instead of writing the algorithm.

<iframe width="560" height="315" src="https://www.youtube.com/embed/5kqf7eaPhEw" title="YouTube video player" frameborder="0" allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share" referrerpolicy="strict-origin-when-cross-origin" allowfullscreen></iframe>

> [!TIP]
> Want to try it yourself? The [Timefold quickstarts](https://github.com/TimefoldAI/timefold-quickstarts) are open source Quarkus-based example applications. Tom's Santa demo is a modified version of the vehicle routing quickstart.

## Quarkus News

Holly recapped a busy year, with Quarkus 4 released and preparations for the Quarkus:Dev conference in early February moving along as the team works through the submissions. This is the last Quarkus Insights of 2026, and because of the holiday season there will be no feature release in December. Both return in 2027. Eric, who had reviewed all the proposals, said there are many good ones, and apologized for failing to upload a snowy virtual background.

## Santa's Three Planning Problems

Tom framed Santa's operation as three planning problems:

- **Toy production:** Toys have to be made before they can be delivered.
- **Elf shift scheduling:** Elves need shifts, and they should not be working around the clock.
- **Santa's route:** Santa must visit every child during a night time window, ideally without being seen.

Each one tries to optimize a goal, such as minimizing travel time or overtime, with limited time and resources and a set of constraints. The episode focused on the route. Santa's magical sleigh flies, so Tom could use straight lines on a map instead of roads, though the same approach works with real road networks. The domain model is as small as it gets: a vehicle with a departure time, a location, and a list of visits. The whole exercise is deciding the order of that list.

## Why Greedy and Brute Force Fall Short

Tom built a small browser demo to compare approaches:

- **Greedy:** Always go to the nearest unvisited stop. It is easy to write and fast, and it scales, but it ignores long-term effects and leaves a long, costly leg at the end.
- **Brute force:** Try every possible route and keep the best. It guarantees the optimum, but the search space explodes. Five stops give 120 routes and ten give about 3.6 million. Tom pointed out that a thousand stops would give far more combinations than there are atoms in the observable universe. In the demo, 12 stops took about two minutes, 20 stops would take roughly 30,000 years (after Eric insisted on the correction from 3,000), and 25 stops would outlast the universe.
- **Humans:** Even with 10 stops, the hosts could not find the shortest path by eye, and at work nobody managed the right order for 24 stops, even people who solve planning problems for a living.

## Mathematical Optimization with Timefold Solver

Tom described mathematical optimization as a family of techniques for finding the best inputs for a function, which in practice means finding the best solution in the time you give it. Timefold Solver is an open source (Apache licensed) library for the JVM that lets you define this with plain Java domain code.

Instead of writing the algorithm, you annotate your classes:

- **`@PlanningEntity`:** Plays a role similar to `@Entity` in [Jakarta Persistence (JPA)](https://jakarta.ee/specifications/persistence/), marking a class that Timefold is allowed to change.
- **`@PlanningListVariable`:** Marks the list of visits that Timefold may add to, remove from, and reorder.
- **A planning solution class:** Wraps all vehicles and visits into the single object you hand to the solver, and the solver returns it with a score.

Tom added a small UI to a Quarkus application by dropping HTML and JavaScript into the `META-INF` resources folder, then pressed solve. Within seconds the route lines rearranged themselves, and the longer the solver ran, the better the route became. Each visit carries a location, demand, a minimum start time, a maximum end time, and a service duration, which could be longer if the family left out cookies or if there is reindeer food to deal with.

### How the Solver Works

Underneath the annotations, Timefold uses metaheuristics, in two phases:

1. **Construction heuristic:** Quickly builds a rough initial solution, like tipping puzzle pieces on the floor and shoving them roughly into place.
2. **Local search:** Explores alternatives by moving things around, typically about 100,000 moves per second, scoring each one and keeping improvements.

The result is near-optimal rather than provably optimal, which Tom described as the best balance when brute force is impossible. Algorithm tuning is available, and the documentation explains each one, mostly using the classic [eight queens](https://en.wikipedia.org/wiki/Eight_queens_puzzle) puzzle.

## Constraints Turn Travel Time into a Real Plan

Minimizing travel time is a common academic framing, but real problems need more. Tom first showed an easy score calculator that sums driving time, then explained why it becomes unmanageable as rules overlap. Timefold's constraint streams API reads like a mix of the [Java Streams API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/stream/package-summary.html) and SQL: for each vehicle, penalize the total driving time, or group visits by vehicle, count the gifts, filter where the count exceeds capacity, and penalize the excess.

Constraints are modular and named, so they read like business rules and can be discussed with business owners. They also bring an explainable score and incremental score calculation, where only the parts of the plan affected by a move are re-scored, which is hard to build by hand.

## Demo: Santa Learns About Bedtimes

Tom's demo started with Santa visiting children across Finland. With only a travel time constraint, several visits were marked with a fire because Santa arrived at 6:28 while the family was awake. Enabling two more constraints fixed it:

- **Vehicle capacity:** A sleigh can carry only so many gifts.
- **Service finished after max end time:** Santa must be done before people wake up.

After a live reload in dev mode, the route looked odd, but everyone got a gift and nobody tried to slide down a burning chimney. In response to Eric's question, Tom said bedtimes were hardcoded for the demo, though real-time data could feed a similar model. The score analysis view shows how much each constraint contributed, which helps when a plan has 20 or more rules.

Next he tried multiple Santas, which divides 500 visits across five sleighs while following the same rules. Finally he switched to world capitals, with no code changes. Because arrival time is an `OffsetDateTime`, time zones are handled correctly, and Tom advised using it rather than `LocalDateTime` for global scheduling. He asked Claude Code to add a day and night overlay, and the animation showed Santa moving through the night around the globe. Tom noted that the flat map makes some routes look strange because the Earth is round.

## Why Not Just Ask an LLM?

Tom explained that planning is not a simple sequence of decisions. Language models generate tokens one after the other, and when he tried this a year earlier they behaved greedily. Moving one stop changes the arrival times of every later stop, and the search space is enormous. Reasoning models tend to make the same mistakes humans do. Tom's point is that "AI" has become shorthand for generative AI, while classic techniques such as machine learning and optimization are also AI, and Timefold is the old-school kind. A good approach is to use generative AI to write code on a solid foundation: Quarkus for the application and Timefold for the planning problem. Both are well documented, so coding agents handle them well.

## Audience Questions

- **How customizable is the algorithm?** Eric asked how the solver knows it is solving a vehicle routing problem. It does not. It is the constraints that make it one. A built-in way to calculate travel times can connect to real routing engines such as Google Maps. You can tune the built-in algorithms, and you can add custom moves in local search that change several things at once, for example when a trainer and trainee must always be paired, or when two elves are needed to lift one heavy gift.
- **Conference scheduling:** Holly noted that conferences use Timefold to avoid sending a speaker to two talks at opposite ends of the venue. The conference scheduling quickstart includes constraints for speaker conflicts, language diversity, rooms by talk type, beginner talks in the morning, and favorite talks in bigger rooms. Tom joked that the solver can group talks by topic and create an unofficial Quarkus room.

## Key Takeaways

1. **Planning is harder than it looks:** Even small routes defeat intuition, and the number of possibilities grows far faster than hardware can keep up.
2. **Greedy is fast but poor, and brute force is exact but impossible:** A solver finds a near-optimal plan in the time you can afford.
3. **Describe the problem, not the algorithm:** Annotations and a domain model are enough to start, and metaheuristics do the searching.
4. **Constraints are business rules:** Capacity, time windows, and time zones can be added one named rule at a time, and score analysis explains the result.
5. **Use the right tool:** Generative AI is not a planner, but it can help you write code that uses a proper solver.
6. **Plans are about people:** Better optimization means gifts, medication, and parcels on time, and fairer schedules for the people who work them.

## Conclusion

Tom invited everyone to give the gift of optimization this holiday season by trying the open source solver, whether on a school timetable or a shift roster. The hosts thanked him for a festive and surprisingly practical episode, and Holly reminded viewers that instead of home-rolling these algorithms, you can bring in Timefold and get a better plan. Quarkus Insights will return in January 2027.

###### Watch the full episode on the [Quarkus YouTube channel](https://www.youtube.com/quarkusio).
