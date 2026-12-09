# Hibernate Accessor in Quarkus

Hibernate projects use the Hibernate Accessor library to read and write fields, invoke methods, and create objects through constructors. The [Hibernate Accessor README](https://github.com/hibernate/hibernate-accessor/blob/main/README.md) describes the library and its access strategies.

Quarkus integrates Hibernate Accessor with [Hibernate ORM](/guides/hibernate-orm/index.md), [Hibernate Validator](/guides/validation/index.md), [Hibernate Search with Hibernate ORM](/guides/hibernate-search-orm-elasticsearch/index.md), and [Hibernate Search Standalone](/guides/hibernate-search-standalone-elasticsearch/index.md).

Quarkus analyzes application metadata during the build and generates accessors for the members it discovers. Generated accessors let Hibernate libraries perform these operations without the overhead of reflective access. Most applications need no configuration. The default strategy, `generated-with-fallback`, uses generated accessors when available and reflection otherwise.

## Disable reflection fallback

Disable reflection fallback if you want to enforce generated access and identify missing accessors that would otherwise be handled by reflection. Set the following property and rebuild your application:

```properties
quarkus.hibernate-accessor.strategy=generated
```

With this strategy, a request for a missing accessor fails when Hibernate needs it, which can happen during application startup or later at runtime.

## Register members explicitly

Quarkus may miss members referenced only in XML or programmatic mappings. Use the annotations in `io.quarkus.hibernate.accessor` to tell Quarkus which fields, methods, and constructors need generated accessors. This is called *explicit registration*. With the default `generated-with-fallback` strategy, explicit registration avoids reflection for those members. With the `generated` strategy, explicit registration prevents failures for those members that were not automatically discovered by Quarkus but are required by a Hibernate library.

To register an individual member, choose the annotation that matches it.

- `@GeneratedFieldAccessor` on an instance field. Its `access` attribute accepts `FieldAccess.READ` (the default), `FieldAccess.WRITE`, or `FieldAccess.READ_WRITE`.
- `@GeneratedMethodAccessor` on an instance method. A reader (getter) must have no parameters and a non-void return type. A writer (setter) must have exactly one parameter; its return value is ignored.
- `@GeneratedConstructorAccessor` on a constructor of a concrete, non-enum class.

For example, register only the constructor and field reader required for a model class:

```java
import io.quarkus.hibernate.accessor.GeneratedConstructorAccessor;
import io.quarkus.hibernate.accessor.GeneratedFieldAccessor;

public class Book {
    @GeneratedFieldAccessor
    private final String title;

    @GeneratedConstructorAccessor
    public Book(String title) {
        this.title = title;
    }
}
```

To register a type's declared members together, use `@GeneratedAccessor`. By default, it registers instance fields for reading, methods matching the reader or writer signatures rules described above, and constructors of concrete, non-enum classes. It does not register inherited members; annotate their declaring types or members separately.

You can configure each member category and override those settings on individual members:

```java
import io.quarkus.hibernate.accessor.FieldAccess;
import io.quarkus.hibernate.accessor.GeneratedAccessor;
import io.quarkus.hibernate.accessor.GeneratedConstructorAccessor;
import io.quarkus.hibernate.accessor.GeneratedFieldAccessor;
import io.quarkus.hibernate.accessor.GeneratedMethodAccessor;

@GeneratedAccessor(
        fields = @GeneratedFieldAccessor(access = FieldAccess.READ_WRITE),
        methods = @GeneratedMethodAccessor(enabled = false),
        constructors = @GeneratedConstructorAccessor(enabled = false))
public class Book {
    private String title;

    @GeneratedFieldAccessor(enabled = false)
    private String internalNotes;

    @GeneratedMethodAccessor
    public String title() {
        return title;
    }
}
```

Here, `title` has both a field reader and a field writer, `internalNotes` is excluded from annotation-based registration, and `title()` is registered despite methods being disabled at the type level. Member annotations override the type-level settings for that member. Setting `enabled = false` does not cancel registrations requested independently by the extension.

The configured strategy still determines how annotated members are accessed. With `reflection`, the annotations register members for reflection instead of generating bytecode accessors.

> [!IMPORTANT]
> Generated field writers remove `final` from ordinary instance fields; the `reflection` strategy leaves field modifiers unchanged. Requesting write access to a record field fails the build with every strategy. Explicitly enabling a member annotation on a static field, a static method, a method with an unsupported signature, or a constructor of an abstract class or enum also fails the build.

## Examples of explicit registration

### Hibernate Validator constraints in XML

Quarkus discovers fields and getters from validation annotations in the application metadata. Suppose your application already lists a constraint mapping in `META-INF/validation.xml`.

```xml
<validation-config xmlns="https://jakarta.ee/xml/ns/validation/configuration" version="3.0">
    <constraint-mapping>META-INF/car-constraints.xml</constraint-mapping>
</validation-config>
```

In this example, `META-INF/car-constraints.xml` declares a `@NotNull` constraint on `Car.manufacturer`.

```xml
<constraint-mappings xmlns="https://jakarta.ee/xml/ns/validation/mapping" version="3.0">
    <bean class="org.acme.Car">
        <field name="manufacturer">
            <constraint annotation="jakarta.validation.constraints.NotNull"/>
        </field>
    </bean>
</constraint-mappings>
```

Hibernate Validator reads the XML mapping at startup. Because the constraint is declared only in XML, Quarkus does not register a reader for `manufacturer` during the build. Add `@GeneratedFieldAccessor` to the field to generate the reader Hibernate Validator needs.

```java
package org.acme;

import io.quarkus.hibernate.accessor.GeneratedFieldAccessor;

public class Car {
    @GeneratedFieldAccessor
    private String manufacturer;
}
```

### Hibernate Search Standalone programmatic mapping

Quarkus uses built-in and custom Search mapping annotations to discover types and their supertypes. It registers accessors for eligible members of those types, including members without mapping annotations.

In this example, `Author` has no Search mapping annotations. The mapping configurer marks it for indexing with `indexed()` and attaches a binder that asks Search for a reader for the `name` property.

```java
@SearchExtension
public class AuthorMapping implements StandalonePojoMappingConfigurer {
    @Override
    public void configure(StandalonePojoMappingConfigurationContext context) {
        var author = context.programmaticMapping().type(Author.class);
        author.searchEntity();
        author.indexed();
        author.property("id").documentId();
        author.binder(new NameBinder());
    }
}

public class NameBinder implements TypeBinder {
    @Override
    public void bind(TypeBindingContext context) {
        PojoElementAccessor<String> name = context.bridgedElement().property("name").createAccessor(String.class);
        context.dependencies().use("name");
        var field = context.indexSchemaElement().field("name", f -> f.asString()).toReference();
        context.bridge(Author.class, (target, author, bridgeContext) -> target.addValue(field, name.read(author)));
    }
}
```

Quarkus does not discover `Author` from Search annotations in this mapping. Add `@GeneratedMethodAccessor` to `getName()` for the binder and `@GeneratedFieldAccessor` to `id` for the document ID mapping.

```java
import io.quarkus.hibernate.accessor.GeneratedFieldAccessor;
import io.quarkus.hibernate.accessor.GeneratedMethodAccessor;

public class Author {
    @GeneratedFieldAccessor
    private final int id;
    private final String name;

    public Author(int id, String name) {
        this.id = id;
        this.name = name;
    }

    @GeneratedMethodAccessor
    public String getName() {
        return name;
    }
}
```

### Hibernate ORM identifier classes in XML

Quarkus registers accessors for the managed model and for ID classes referenced by `@IdClass`. Suppose your application maps the `Purchase` entity in `META-INF/orm.xml` and refers to `PurchaseId` only through the `<id-class>` element.

```xml
<entity-mappings xmlns="https://jakarta.ee/xml/ns/persistence/orm" version="3.1">
    <entity class="org.acme.Purchase" access="FIELD">
        <id-class class="org.acme.PurchaseId"/>
        <attributes>
            <id name="shopId"/>
            <id name="purchaseNumber"/>
        </attributes>
    </entity>
</entity-mappings>
```

Quarkus discovers `Purchase` from the XML mapping. But it does not follow the `<id-class>` reference to discover `PurchaseId`. Add `@GeneratedAccessor` to the ID record to register its canonical constructor and readable members.

```java
package org.acme;

import io.quarkus.hibernate.accessor.GeneratedAccessor;

@GeneratedAccessor
public record PurchaseId(int shopId, int purchaseNumber) {
}
```

<a id="configuration-reference"></a>
## Configuration reference

[lock] Configuration property fixed at build time - All other configuration properties are overridable at runtime

|  |  |  |
| --- | --- | --- |
| <mark>Configuration property</mark> | Type | Default |
| [lock] <a id="quarkus-hibernate-accessor_quarkus-hibernate-accessor-strategy"></a> [`quarkus.hibernate-accessor.strategy`](#quarkus-hibernate-accessor_quarkus-hibernate-accessor-strategy) config_property_copy_button:+++quarkus.hibernate-accessor.strategy+++[]<br><br>The accessor strategy to use.<br><br>**`generated`**\<br>use generated bytecode accessors, throw on unrecognized members.<br><br>**`generated-with-fallback` (default)**\<br>use generated bytecode accessors, fall back to reflection for unrecognized members.<br><br>**`reflection`**\<br>use pure reflection-based accessors, no bytecode generation.<br><br>Environment variable: env_var_with_copy_button:+++QUARKUS_HIBERNATE_ACCESSOR_STRATEGY+++[] | tooltip:generated[Uses generated accessors and rejects members that were not registered at build time.], tooltip:generated-with-fallback[Uses generated accessors where available and falls back to reflection for other members.], tooltip:reflection[Uses reflection for all members and disables accessor bytecode generation.] | tooltip:generated-with-fallback[Uses generated accessors where available and falls back to reflection for other members.] |
