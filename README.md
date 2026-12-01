# PartyOverview

_Collects what the source systems report about a party (a person or an organization) and serves it as one overview._

The service is not the master of any data. Source systems publish events on RabbitMQ about their own objects, in their
own model, and this service translates and stores what arrives. It never calls a source system.

So far it handles assets from party-assets.

## How it works

1. A source system publishes an event on its own exchange, e.g. `api-fabriken.party-assets`.
2. The service consumes it from a queue of its own for that source, e.g. `api-fabriken.party-overview.party-assets`.
3. The source's translator turns the event into an `ObjectChange`, the service's own model. From there on every source
   is handled alike.
4. Each version of an object is kept once in the `event` table, as the history of the object.
5. The newest version of each object is kept in a table of its own (`asset` so far), linked to its parties.
6. `GET /{municipalityId}/parties/{partyId}/overview` reads the newest versions.

## Sources

Each source has a package of its own under `integration/source`, with a listener and a translator. The translator also
holds what the source does not know itself, such as which committee (nämnd) a namespace belongs to or which role means
applicant. The rest of the service knows nothing about the sources.

The service keeps a copy of each source's event contract in `src/main/resources/integrations` and generates its models
from it with the [ZenWave SDK](https://www.zenwave360.io/zenwave-sdk/) Maven plugin. The copy is the source's AsyncAPI
document exactly as the source publishes it, so updating it means copying the file again. party-assets keeps its
document in `src/integration-test/resources/api/asyncapi.yaml` in its own repository. Fields the service does not read
are ignored.

|    Source    |          Exchange           |              Event contract               |                Skipped                 |
|--------------|-----------------------------|-------------------------------------------|----------------------------------------|
| party-assets | `api-fabriken.party-assets` | `integrations/party-assets-asyncapi.yaml` | Drafts, like party-assets' own listing |

A source publishes in its own model, but the service relies on a few things from every source:

- An event carries the whole object, not the change. The service has nowhere to fetch the rest.
- An object and a version identify a change. The version grows with every change of the object, including changes that
  are not shown. Events may arrive out of order: an older version is kept as history but does not replace a newer one.
- The same version received again replaces what is stored, both the object and its history. A redelivery is therefore
  harmless, and the AMQP message id is kept for tracing only. It must be a UUID.
- A deletion is published, and it is final: the source never reuses the id of the object. The service removes the
  history of the object, keeps the object as a tombstone without any personal data, and ignores every later event for
  it.
- An object concerns at least one party, given by partyId, since the service makes no lookups of its own.
- The source can publish everything it has again on request. That is how the service is loaded the first time, and how
  it recovers if a translator has had a bug. Publishing again corrects the newest version of each object, in the
  overview and in the history. Older versions in the history stay as they were translated, unless the source can
  publish those versions again too.

An event that breaks these rules is dead-lettered, so the dead letter queue of each source needs an alert. A deletion
that ends up there leaves personal data behind until someone moves it back.

## Message contract

party-overview owns the format that every source publishes in. The AsyncAPI 3.0 document
[src/main/resources/api/party-overview-messages.yaml](src/main/resources/api/party-overview-messages.yaml) defines it,
with `ObjectMessage` as the message, and the service serves it at `/api-docs/asyncapi.yaml`. The service generates its
message classes from the file into `generated.se.sundsvall.partyoverview`, with the same plugin and options as the
sources.

The contract is changed in the file, and `info.version` is bumped as described under "Versioning the contract".
`MessageContractTest` fails when an object type or an operation has no channel. A rule that a source has to follow goes
in the description of an object or an enum, not next to a `$ref`. JSON Schema draft-07, which AsyncAPI 3.0 builds on,
ignores the keywords next to a `$ref`, and jsonschema2pojo leaves them out of the generated classes too.
`MessageContractTest` also fails when a `$ref` points to nothing, since jsonschema2pojo would then generate the
property as `Object`, without its type and rules.

party-overview checks more than the generated classes do. `MessageValidationConfiguration` adds the rules that the
generated classes lack. The municipality code must exist, `activities[].type` must hold more than whitespace, no list
may hold `null`, and a role is at most 64 characters. `@ValidObjectMessage` checks the rules that depend on another field,
which are listed under "Publishing in the contract".

The party-assets listener above still reads party-assets' own format. It moves to this contract later.

### Publishing in the contract

A source copies the file into its own repository and generates its models from it with the ZenWave SDK Maven
plugin and these options:

```xml
<plugin>
	<groupId>io.zenwave360.sdk</groupId>
	<artifactId>zenwave-sdk-maven-plugin</artifactId>
	<version>2.8.1</version>
	<dependencies>
		<dependency>
			<groupId>io.zenwave360.sdk.plugins</groupId>
			<artifactId>asyncapi-jsonschema2pojo</artifactId>
			<version>2.8.1</version>
		</dependency>
	</dependencies>
	<executions>
		<execution>
			<id>party-overview-messages</id>
			<goals>
				<goal>generate</goal>
			</goals>
			<phase>generate-sources</phase>
			<configuration>
				<generatorName>jsonschema2pojo</generatorName>
				<inputSpec>${project.basedir}/src/main/resources/integrations/party-overview-messages.yaml</inputSpec>
				<configOptions>
					<modelPackage>generated.se.sundsvall.partyoverview</modelPackage>
					<jsonschema2pojo.includeAdditionalProperties>false</jsonschema2pojo.includeAdditionalProperties>
					<jsonschema2pojo.initializeCollections>false</jsonschema2pojo.initializeCollections>
					<jsonschema2pojo.includeJsr303Annotations>true</jsonschema2pojo.includeJsr303Annotations>
					<jsonschema2pojo.useJakartaValidation>true</jsonschema2pojo.useJakartaValidation>
					<jsonschema2pojo.formatTypeMapping>int64=java.lang.Long</jsonschema2pojo.formatTypeMapping>
					<jsonschema2pojo.dateTimeType>java.time.OffsetDateTime</jsonschema2pojo.dateTimeType>
					<jsonschema2pojo.dateType>java.time.LocalDate</jsonschema2pojo.dateType>
				</configOptions>
			</configuration>
		</execution>
	</executions>
</plugin>
```

The date options give `OffsetDateTime` and `LocalDate`, and `formatTypeMapping` makes `version` a `Long`.
party-overview generates the same classes, and `MessageModelTest` checks that a message with every field set passes
through them unchanged.

`initializeCollections` must be `false`. By default jsonschema2pojo starts every list as an empty list, and the models
then write `"parties": []` when the source forgets to set the parties. In an `UPDATE` that means the object has no
parties left. party-overview removes every engagement in the object and deletes the customers that have nothing else
left, and nobody notices. With the option off, a list that is not set is left out of the message. An `UPDATE` without
`parties` breaks the contract and is dead-lettered, so the alert goes off instead.

The generated models carry the rule of each field, so a source can validate a message before it publishes it. They do
not check that the municipality code exists, that `activities[].type` holds more than whitespace, that no list holds
`null`, or that a role is at most 64 characters. They only cover the body, and the source also has to:

- publish with `Dept44RabbitPublisher` from dept44-starter-rabbitmq, dept44 8.2.0 or later. The starter sets
  `content-type` to `application/json` and adds `x-request-id`.
- give each message a new UUID with `withMessageId`, and the same UUID in `cloudEvents:id`
- set the other CloudEvents headers with `withHeader`: `cloudEvents:specversion` to `1.0`, `cloudEvents:source` to its
  source name in the table below and `cloudEvents:type` to the routing key. `cloudEvents:time` is `sourceModified` and
  `cloudEvents:subject` is `objectId`, each when the message has it.
- publish on its own exchange in the table below, with the routing key `<objectType>.<operation>` in lower case, e.g.
  `errand.update` or `contact_setting.delete`
- follow the rules that only the descriptions state, since one field decides whether another is required:
  - `sourceModified` and `parties` for `UPDATE`
  - `objectId` for every object type except `CUSTOMER`
  - exactly one party for `CUSTOMER`, also for `DELETE`, and exactly one party, with `partyId`, for a
    `CONTACT_SETTING` `UPDATE`
  - `partyType` when a party has a `partyId` or a `legalId`, except in `CONTACT_SETTING`

|      Source       |             Exchange              | `cloudEvents:source` |
|-------------------|-----------------------------------|----------------------|
| SupportManagement | `api-fabriken.support-management` | `SUPPORT_MANAGEMENT` |
| party-assets      | `api-fabriken.party-assets`       | `PARTY_ASSETS`       |
| contract          | `api-fabriken.contract`           | `CONTRACT`           |
| Casedata          | `api-fabriken.case-data`          | `CASE_DATA`          |
| ContactSettings   | `api-fabriken.contact-settings`   | `CONTACT_SETTINGS`   |

The source declares its exchange as a topic exchange in its own deployment configuration. Its AMQP user can write to
the exchange but not configure it, so the source's code declares nothing.

A message that breaks the contract is dead-lettered. `legalId` is the exception. The source removes hyphens, and a
leading `16` on an organization number with 12 digits. A number that still breaks the format in the description is not
sent, and the party is sent without ids. When a `legalId` does break the format, party-overview skips that party and
applies the rest of the message.

### Versioning the contract

The contract has a version of its own, `info.version` in the file. It is not the service's version, so a change of
the REST API does not look like a change of the contract.

The sources adapt to the contract, so what decides the bump is whether a source that has not been updated keeps
working:

- Minor: a new optional field, a new enum value, a rule that gets looser, or a removed field. party-overview ignores
  properties it does not know, so a source that still sends a removed field keeps working. party-overview ships the
  change first, and a source starts using it when party-overview runs that version in the environment. Until then a new
  enum value, or a value that only the looser rule allows, is dead-lettered, and a new field is ignored.
- Major: a new required field, a rule that gets stricter or a removed enum value. party-overview dead-letters the
  messages of a source that has not been updated, so every source ships the change before party-overview does.

A field is not renamed in one step, since whichever side ships first breaks the other. The new field is added as a
minor change, every source starts sending it, and then the old field is removed. If the field is required, making the
new one required is a major change that every source already meets.

## Getting started

### Prerequisites

- Java 25
- Maven
- MariaDB
- RabbitMQ

### Run

```bash
mvn spring-boot:run
```

`mvn verify` needs a `.git` directory with at least one commit, for the git-commit-id plugin. In a fresh clone without
commits, add `-Dmaven.gitcommitid.skip=true`.

## Configuration

|                    Property                     |                   Description                   |
|-------------------------------------------------|-------------------------------------------------|
| `dept44.rabbitmq.enabled`                       | `true` starts the listeners. Off by default     |
| `integration.party-assets.queue`                | The queue for party-assets' events              |
| `spring.rabbitmq.host`, `port`, `virtual-host`  | The broker                                      |
| `spring.rabbitmq.username`, `password`          | The service's AMQP user, from rabbitmq-topology |
| `spring.datasource.url`, `username`, `password` | The database                                    |
| `spring.flyway.enabled`                         | `true` to run the migrations at startup         |

The service never declares exchanges, queues or bindings. They are declared in
[rabbitmq-topology](https://github.com/Sundsvallskommun/rabbitmq-topology), and the AMQP user has no configure
permission.

Each source's queue is bound to the source's exchange, has a dead letter queue of its own, and must be declared with
`x-single-active-consumer: true`. The argument cannot be added to a quorum queue afterwards, so it has to be there when
the queue is first created. Single active consumer keeps two replicas from handling the same object at once. During
the short overlap around a redelivery it still can happen, and then the consumer that commits last collides on the
object's lock version or unique key. Its listener requeues the message, and handling it again reads what the other
consumer committed.

### RabbitMQ

The listeners run on `dept44-starter-rabbitmq`. It reads each message as the type of the listener's parameter, retries
a failure that may pass, such as a database that does not answer, and dead-letters the rest. Its README has the details.
With `dept44.rabbitmq.enabled` off, the default, the service does not connect to the broker and the events wait in the
queues.

## API documentation

The OpenAPI specification is served at `/api-docs` and kept in
[src/integration-test/resources/api/openapi.yaml](src/integration-test/resources/api/openapi.yaml). The AsyncAPI
document of the message contract is served at `/api-docs/asyncapi.yaml` and kept in
[src/main/resources/api/party-overview-messages.yaml](src/main/resources/api/party-overview-messages.yaml).

## License

This project is licensed under the [MIT License](LICENSE).

## Code status

[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-party-overview&metric=alert_status)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-party-overview)
[![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-party-overview&metric=reliability_rating)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-party-overview)
[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-party-overview&metric=security_rating)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-party-overview)
[![Maintainability Rating](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-party-overview&metric=sqale_rating)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-party-overview)
[![Vulnerabilities](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-party-overview&metric=vulnerabilities)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-party-overview)
[![Bugs](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-party-overview&metric=bugs)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-party-overview)

Copyright (c) 2026 Sundsvalls kommun
