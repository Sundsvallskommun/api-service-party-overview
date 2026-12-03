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
4. Every change is kept in the `event` table, as the history of the object it describes.
5. The newest version of each object is kept in a table of its own (`asset` so far), linked to its parties.
6. `GET /{municipalityId}/parties/{partyId}/overview` reads the newest versions.

## Sources

This section describes how the service reads party-assets' own event format today. Every source moves to the message
contract below, and its rules replace the ones here. Until then the rules here hold for party-assets only.

Each source has a package of its own under `integration/source`, with a listener and a translator. The translator also
holds what the source does not know itself, such as which committee (nämnd) a namespace belongs to or which role means
applicant. The rest of the service knows nothing about the sources.

The service keeps a copy of each source's event format in `src/main/resources/integrations` and generates its models
from it, as for any other integration. The copy holds the fields the service reads. Other fields are ignored.

|    Source    |          Exchange           |              Event format               |
|--------------|-----------------------------|-----------------------------------------|
| party-assets | `api-fabriken.party-assets` | `integrations/party-assets-events.yaml` |

A source publishes in its own model, but the service relies on a few things from every source:

- An event carries the whole object, not the change. The service has nowhere to fetch the rest.
- The AMQP message id is a UUID and identifies the event. A redelivered event is recognized by it and skipped.
- A version grows with every change of an object. Events may arrive out of order: an older version is kept as history
  but does not replace a newer one. The same version does replace the stored object, so that publishing again corrects
  it.
- A deletion is published, and it is final: the source never reuses the id of the object. The service removes the object
  and all of its history, keeps a tombstone without any personal data, and ignores every later event for the object.
- The parties an object concerns are given by partyId, since the service makes no lookups of its own.
- The source can publish everything it has again on request. That is how the service is loaded the first time, and how
  it recovers if a translator has had a bug. Each event published again needs a new message id, or the service takes it
  for a redelivery and skips it. Only the newest version is corrected that way. The history of older versions stays as
  it was translated, unless the source can publish those versions again too.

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
property as `Object`, without its type and rules. The same test fails when an example breaks its schema. Quote an
example that YAML could read as something other than a string. SnakeYAML reads YAML 1.1, where an unquoted
`2026-01-01` is a timestamp, `85230` a number and `NO` false.

party-overview checks more than the generated classes do. The municipality code must exist, `objectId` and
`activities[].type` must hold more than whitespace, no list may hold `null`, and a role is at most 64 characters.
`MessageValidationConfiguration` adds these rules, and `@ValidObjectMessage` checks the blank `objectId` and the rules
that depend on another field, which are listed under "Publishing in the contract". The ids of a `CUSTOMER` party are
the exception: a message without them is ignored, not rejected.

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
					<jsonschema2pojo.includeToString>false</jsonschema2pojo.includeToString>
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
through them unchanged. It also compares the plugin, the generator dependency, the generator and the options above
with `pom.xml`. It reads only the first dependency and the first execution, so an extra one in `pom.xml` goes
unnoticed.

`initializeCollections` must be `false`. By default jsonschema2pojo starts every list as an empty list, and the models
then write `"parties": []` when the source forgets to set the parties. In an `UPDATE` that means the object has no
parties left. party-overview removes every engagement in the object and deletes the customers that have nothing else
left, and nobody notices. With the option off, a list that is not set is left out of the message. An `UPDATE` without
`parties` breaks the contract and is dead-lettered, so the alert goes off instead.

`includeToString` must be `false` too. The generated `toString()` writes every field, so a message in a log line
would show the `legalId`, the names and the addresses.

The generated models carry the rule of each field, so a source can validate a message before it publishes it. They do
not check that the municipality code exists, that `objectId` and `activities[].type` hold more than whitespace, that
no list holds `null`, or that a role is at most 64 characters. They only cover the body, and the source also has to:

- publish with `Dept44RabbitPublisher` from dept44-starter-rabbitmq, dept44 8.2.0 or later. The starter sets
  `content-type` to `application/json` and adds `x-request-id`.
- give each message a new UUID with `withMessageId`, and the same UUID in `cloudEvents:id`
- set the other CloudEvents headers with `withHeader`: `cloudEvents:specversion` to `1.0`, `cloudEvents:source` to its
  source name in the table below and `cloudEvents:type` to the routing key. `cloudEvents:time` is `sourceModified` and
  `cloudEvents:subject` is `objectId`, each when the message has it. Give `cloudEvents:time` as a string formatted with
  `DateTimeFormatter.ISO_OFFSET_DATE_TIME`. An `OffsetDateTime` is written with `toString()`, which leaves out seconds
  that are zero.
- publish on its own exchange in the table below, with the routing key `<objectType>.<operation>` in lower case, e.g.
  `errand.update` or `contact_setting.delete`
- publish the changes of an object in the order they were made. A message with an older version than the stored one
  changes nothing, and its activities are lost.
- keep every text field within its `maxLength` and send at most 10 addresses per party. One value that is too long
  dead-letters the whole message.
- agree with party-overview on how its role codes are classified, also the empty role that a party without roles
  has. A role that party-overview has not classified raises an alarm there. Until it is classified, a party with only
  such roles does not become a customer, and an existing engagement stays as it was.
- follow every rule in the descriptions, in particular these, where one field decides whether another is required:
  - `sourceModified` and `parties` for `UPDATE`
  - `objectId` for every object type except `CUSTOMER`
  - exactly one party for `CUSTOMER`, also for `DELETE`, with a `partyId` or a `legalId` that is not blank.
    party-overview ignores a `CUSTOMER` message whose party has neither.
  - exactly one party, with `partyId`, for a `CONTACT_SETTING` `UPDATE`
  - `partyType` when a party has a `partyId` or a `legalId` that is not blank, except in `CONTACT_SETTING`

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
sent, and the party is sent without ids. A `CUSTOMER` message with such a party is ignored. When a `legalId` does
break the format, party-overview skips that party and applies the rest of the message. A blank `legalId` counts as no
`legalId`, so the party is a party without ids.

### Versioning the contract

The contract has a version of its own, `info.version` in the file. It is not the service's version, so a change of
the REST API does not look like a change of the contract. A source sees which version party-overview runs in an
environment in `info.version` from `/api-docs/asyncapi.yaml` there.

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

|                    Property                     |                 Description                 |
|-------------------------------------------------|---------------------------------------------|
| `dept44.rabbitmq.enabled`                       | `true` starts the listeners. Off by default |
| `integration.party-assets.queue`                | The queue for party-assets' events          |
| `spring.rabbitmq.host`, `port`, `virtual-host`  | The broker                                  |
| `spring.rabbitmq.username`, `password`          | The service's AMQP user                     |
| `spring.datasource.url`, `username`, `password` | The database                                |
| `spring.flyway.enabled`                         | `true` to run the migrations at startup     |

The service never declares exchanges, queues or bindings. They are declared in the service's own deployment
configuration with the rabbitmq-topology Helm chart, together with the AMQP user, which has no configure permission.

Each source's queue is bound to the source's exchange, has a dead letter queue of its own, and must be declared with
`x-single-active-consumer: true`. The service takes no locks when it stores an event, so with two replicas consuming at
once an older version of an object could overwrite a newer one. The argument cannot be added to a quorum queue
afterwards, so it has to be there when the queue is first created.

### RabbitMQ starter

`dept44-starter-rabbitmq` is released with dept44 8.2.0, but the party-assets listener still runs on
`spring-boot-starter-amqp`. That means it has no retries or dead-lettering of its own and cannot read JSON messages.
The listener moves to the starter together with the message contract:

1. Replace `spring-boot-starter-amqp` with `dept44-starter-rabbitmq` in `pom.xml`.
2. Remove `@ConditionalOnProperty` from the listeners under `integration/source`.
3. Remove `management.health.rabbit.enabled` from `application.yml`.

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
