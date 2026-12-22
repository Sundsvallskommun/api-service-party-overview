# 3. Meddelanden

Del av [arkitekturen för party-overview](README.md).

## 3.1 Krav på det gemensamma formatet

Formatet definieras i AsyncAPI-dokumentet `party-overview-messages.yaml` i party-overview ([beslut 76]). Tabellerna här
sammanfattar det. Ett fält markerat **krav** måste finnas, och ett meddelande som bryter mot kraven dead-letteras
direkt.

**AMQP-egenskaper**

|    Egenskap    |                                         Krav                                          |
|----------------|---------------------------------------------------------------------------------------|
| `message-id`   | **krav**, UUID. Sparas i den tekniska loggen för spårbarhet.                          |
| `content-type` | `application/json`                                                                    |
| `x-request-id` | Sätts av dept44-starter-rabbitmq och lagras i den tekniska loggen.                    |
| Routing key    | `<objektTyp>.<operation>` med gemener, t.ex. `errand.update` eller `customer.delete`. |

Kuvertet följer CloudEvents 1.0 i AMQP-bindningens binära läge ([beslut 62]), med applikationsegenskaperna:

- `cloudEvents:specversion`: **krav**, `1.0`
- `cloudEvents:id`: **krav**, samma som `message-id`
- `cloudEvents:source`: **krav**, källan
- `cloudEvents:type`: **krav**, routing key
- `cloudEvents:time`: `sourceModified`, när det finns
- `cloudEvents:subject`: `objectId`, när det finns

Lyssnaren kontrollerar ett meddelande i den här ordningen:

1. Saknas `cloudEvents:source`, eller är den blank, dead-letteras meddelandet.
2. Är `cloudEvents:source` inte en källa i `integration.sources` ackar lyssnaren meddelandet utan att tillämpa det,
   kontrollera de andra headrarna eller läsa kroppen. Källans namn loggas på WARN första gången efter start, tvättat
   och för högst 100 källor ([§12], [beslut 17], [beslut 116]).
3. Saknas `message-id` eller någon av de andra obligatoriska headrarna dead-letteras meddelandet. Detsamma gäller när
   `message-id` inte är ett UUID, `cloudEvents:id` inte är samma värde eller `cloudEvents:specversion` inte är `1.0`.
4. Kroppen läses och kontrolleras mot kraven nedan ([§3.7]). Stämmer `cloudEvents:type` inte med `objectType` och
   `operation` i kroppen dead-letteras meddelandet (C11).

Routing key, `cloudEvents:time` och `cloudEvents:subject` kontrolleras inte ([beslut 80]).

party-overview läser bara fälten i tabellerna här, och ett annat fält ignoreras. En källa som fortfarande skickar ett
borttaget fält fungerar därför.

**Kropp**

|                                     Fält                                      |                                        Typ                                        |                                  Krav                                  |                                                                                                                                              Beskrivning                                                                                                                                              |
|-------------------------------------------------------------------------------|-----------------------------------------------------------------------------------|------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `operation`                                                                   | `UPDATE` \| `DELETE`                                                              | **krav**                                                               | `UPDATE` innebär hela tillståndet och används även vid grundladdning.                                                                                                                                                                                                                                 |
| `objectType`                                                                  | `ERRAND` \| `ASSET` \| `CONTRACT` \| `INVOICE` \| `CUSTOMER` \| `CONTACT_SETTING` | **krav**                                                               |                                                                                                                                                                                                                                                                                                       |
| `municipalityId`                                                              | sträng                                                                            | **krav**                                                               | Valideras med `@ValidMunicipalityId`.                                                                                                                                                                                                                                                                 |
| `namespace`                                                                   | sträng                                                                            | valfri                                                                 | Följer mönstret `^[\w-]{2,32}$`, samma som `@ValidNamespace`. Saknas den räknas objektet och dess kontaktuppgifter som globala.                                                                                                                                                                       |
| `objectId`                                                                    | sträng                                                                            | **krav** utom för `CUSTOMER`                                           | Objektets id i källan, aldrig ett personnummer. Får inte vara blankt.                                                                                                                                                                                                                                 |
| `version`                                                                     | heltal (long)                                                                     | **krav**                                                               | Ökar vid varje publicerad ändring av objektet. En `DELETE` bär minst den senaste versionen.                                                                                                                                                                                                           |
| `sourceModified`                                                              | tidpunkt med zon                                                                  | **krav** vid `UPDATE`                                                  | När objektet senast ändrades i källan. Sorteringsnyckel och mått för "nyast vinner".                                                                                                                                                                                                                  |
| `activities[]`                                                                | lista                                                                             | valfri                                                                 | Det som hände i den här ändringen. Listan är tom vid grundladdning.                                                                                                                                                                                                                                   |
| `activities[].type`                                                           | sträng                                                                            | **krav**                                                               | T.ex. `CREATED`, `UPDATED`, `STATUS_CHANGED`. Källan bestämmer värdena. Får inte vara blank.                                                                                                                                                                                                          |
| `activities[].description`                                                    | sträng ≤ 1024                                                                     | valfri                                                                 | Kort text utan personuppgifter.                                                                                                                                                                                                                                                                       |
| `activities[].performedBy.type`                                               | sträng                                                                            | valfri                                                                 | T.ex. `AD_ACCOUNT`, `PARTY_ID` eller `SYSTEM`.                                                                                                                                                                                                                                                        |
| `activities[].performedBy.value`                                              | sträng                                                                            | valfri                                                                 | Den som utförde ändringen, från `X-Sent-By` i källan.                                                                                                                                                                                                                                                 |
| `activities[].occurredAt`                                                     | tidpunkt med zon                                                                  | **krav**                                                               |                                                                                                                                                                                                                                                                                                       |
| `object.reference`                                                            | sträng                                                                            | valfri                                                                 | Visningsid, t.ex. ärendenummer, `assetId` eller `contractId`.                                                                                                                                                                                                                                         |
| `object.title`                                                                | sträng                                                                            | valfri                                                                 |                                                                                                                                                                                                                                                                                                       |
| `object.category`                                                             | sträng                                                                            | valfri                                                                 | Typ eller klassificering i källan.                                                                                                                                                                                                                                                                    |
| `object.status`                                                               | sträng                                                                            | valfri                                                                 | Källans statuskod. Frontend översätter den.                                                                                                                                                                                                                                                           |
| `object.validFrom`, `object.validTo`                                          | datum                                                                             | valfri                                                                 | Första och sista dagen objektet gäller. `validTo` ingår.                                                                                                                                                                                                                                              |
| `object.sourceCreated`                                                        | tidpunkt med zon                                                                  | valfri                                                                 |                                                                                                                                                                                                                                                                                                       |
| `object.restricted`                                                           | boolean                                                                           | valfri                                                                 | Sant när åtkomsten till objektet är begränsad i källan. Meddelandet är då maskerat och tillämpas enligt [§3.5] ([beslut 124]). Saknas fältet räknas det som falskt.                                                                                                                                   |
| `object.sensitive`                                                            | boolean                                                                           | valfri                                                                 | Sant när objektet är markerat som känsligt i källan. Det är bara en upplysning och döljer inget. Skickas aldrig i ett maskerat meddelande. Saknas fältet räknas det som falskt.                                                                                                                       |
| `parties[]`                                                                   | lista                                                                             | **krav** vid `UPDATE` (kan vara tom), för `CUSTOMER` även vid `DELETE` | Objektets parter. För `CUSTOMER` exakt en, med partyId eller ett legalId som inte är blankt, och den pekar ut kunden. Saknar den båda ignoreras meddelandet ([§3.5]). För `CONTACT_SETTING UPDATE` exakt en, med partyId, och den pekar ut personen. En `CONTACT_SETTING DELETE` behöver inga parter. |
| `parties[].partyId`                                                           | UUID                                                                              | valfri                                                                 | Bör alltid skickas när publiceraren har det. Ett värde som inte är ett UUID, även en tom sträng, dead-letteras ([§3.7]).                                                                                                                                                                              |
| `parties[].legalId`                                                           | sträng                                                                            | valfri                                                                 | Personnummer eller organisationsnummer enligt reglerna under tabellen. Används bara när partyId saknas, och party-overview mappar det och kastar det sedan. Ett blankt legalId räknas som att det saknas.                                                                                             |
| `parties[].partyType`                                                         | `PRIVATE` \| `ENTERPRISE`                                                         | **krav** när partyId eller legalId finns, utom för `CONTACT_SETTING`   | En part vars typ publiceraren inte kan mappa skickas utan id ([§11.1]). ContactSettings känner inte partytypen ([§11.6]).                                                                                                                                                                             |
| `parties[].roles[]`                                                           | strängar                                                                          | valfri                                                                 | Källans rollkoder. party-overview klassar parten efter dem, och en part utan roller har den tomma rollen `""`. I `CUSTOMER` och `CONTACT_SETTING` används rollerna inte ([§5.3]).                                                                                                                     |
| `parties[].name`                                                              | sträng                                                                            | valfri                                                                 | Visningsnamn: för- och efternamn, eller organisationsnamn.                                                                                                                                                                                                                                            |
| `parties[].addresses[]`                                                       | lista, högst 10                                                                   | valfri                                                                 | Partens adresser ([§5.2]).                                                                                                                                                                                                                                                                            |
| `parties[].addresses[].type`                                                  | `POSTAL_ADDRESS` \| `VISITING_ADDRESS` \| `INVOICE_ADDRESS`                       | **krav**                                                               | Publiceraren mappar källans adresstyper till de här värdena ([§11.1]).                                                                                                                                                                                                                                |
| `parties[].addresses[].careOf`, `.street`, `.postalCode`, `.city`, `.country` | sträng                                                                            | valfri                                                                 |                                                                                                                                                                                                                                                                                                       |
| `parties[].contactChannels[]`                                                 | lista                                                                             | valfri                                                                 | Partens kontaktkanaler.                                                                                                                                                                                                                                                                               |
| `parties[].contactChannels[].type`                                            | `EMAIL` \| `PHONE`                                                                | **krav**                                                               | Publiceraren mappar källans kanaltyper till de här värdena ([§11.1]).                                                                                                                                                                                                                                 |
| `parties[].contactChannels[].value`                                           | sträng                                                                            | **krav**                                                               | E-postadressen eller telefonnumret.                                                                                                                                                                                                                                                                   |
| `parties[].protection`                                                        | `SECRECY_MARKING` \| `PROTECTED_REGISTRATION`                                     | valfri                                                                 | Sätts när källan vet att parten har skyddade personuppgifter. Uppgifterna skickas ändå ([§5.4]).                                                                                                                                                                                                      |

En part som saknar både partyId och legalId kan bara bli kontaktperson ([§5.3]). Annars ignoreras den. I ett
`CUSTOMER`-meddelande ignoreras då hela meddelandet ([§3.5]).

En `UPDATE` utan `parties` är ett valideringsfel och dead-letteras. En tom lista betyder att objektet inte har några
parter. Då tas varje engagemang i objektet bort, och kunder som inte har något annat kvar raderas automatiskt
([§3.6]). Publiceraren skickar därför aldrig en tom lista som standardvärde ([§11.1]). Undantaget är ett maskerat
meddelande, som aldrig tar bort något engagemang, inte heller med en tom lista.

Ett meddelande med `object.restricted = true` är **maskerat** ([beslut 124]). Det har `object.reference`,
`object.status` och titeln `Begränsad åtkomst`, men inte `object.category`, `object.validFrom`, `object.validTo`,
`object.sourceCreated` eller `object.sensitive`. Parterna har bara id, `partyType` och `roles`, och aktiviteterna saknar
`performedBy`. `version` och `sourceModified` är desamma som för andra meddelanden. [§3.5] beskriver hur party-overview
tillämpar det.

legalId skrivs utan bindestreck, och formatet beror på partytypen ([beslut 54]):

- `PRIVATE`: ett personnummer med 12 siffror (`ÅÅÅÅMMDDNNNN`), som dept44:s `ValidPersonalNumber`.
- `ENTERPRISE`: ett organisationsnummer med 10 siffror, som dept44:s `ValidOrganizationNumber`, eller för en enskild
  firma ägarens personnummer med 10 eller 12 siffror. `ValidOrganizationNumber` räcker inte ensam, eftersom den kräver
  att tredje siffran är 2–9, och i ett personnummer är den 0 eller 1.
- Kontrollsiffran ska stämma (Luhn på de tio sista siffrorna).

Publiceraren normaliserar, och ett värde som ändå inte följer formatet skickas inte. party-overview kontrollerar samma
format och slår upp ett `PRIVATE`-nummer mot Citizen och ett `ENTERPRISE`-nummer mot LegalEntity ([§7.1]).

Textfälten har maxlängder, som valideras med `@Size` och motsvarar kolumnerna i [§4.3]. Ett längre värde är ett
valideringsfel. Publiceraren håller sig därför inom gränserna och kortar en titel som blir för lång.

- 16: `postalCode`
- 32: `activities[].performedBy.type`
- 64: `activities[].type`, `parties[].roles[]`
- 255: `objectId`, `object.reference`, `object.category`, `object.status`, `activities[].performedBy.value`,
  `parties[].name`, adressfälten utom `postalCode`, `contactChannels[].value`
- 512: `object.title`
- 1 024: `activities[].description`

Exempel:

```json
{
  "operation": "UPDATE",
  "objectType": "ERRAND",
  "municipalityId": "2281",
  "namespace": "CONTACTCENTER",
  "objectId": "f0882f1d-06bc-47fd-b017-1d8307f5ce95",
  "version": 12,
  "sourceModified": "2026-11-20T10:15:30.123+01:00",
  "activities": [
    {
      "type": "STATUS_CHANGED",
      "description": "Status ändrad till ONGOING",
      "performedBy": { "type": "AD_ACCOUNT", "value": "joe01doe" },
      "occurredAt": "2026-11-20T10:15:30.123+01:00"
    }
  ],
  "object": {
    "reference": "KC-26110001",
    "title": "Fråga om bygglov",
    "category": "BUILDING_PERMIT",
    "status": "ONGOING",
    "sourceCreated": "2026-11-18T08:00:00.000+01:00"
  },
  "parties": [
    {
      "partyId": "8e2c9f0b-5a3d-4c11-9d0e-2f1b7a6c4d21",
      "partyType": "ENTERPRISE",
      "roles": ["APPLICANT"],
      "name": "Företaget AB",
      "addresses": [
        { "type": "POSTAL_ADDRESS", "street": "Box 123", "postalCode": "85102", "city": "Sundsvall" },
        { "type": "VISITING_ADDRESS", "street": "Storgatan 1", "postalCode": "85230", "city": "Sundsvall" }
      ],
      "contactChannels": [{ "type": "EMAIL", "value": "info@foretaget.se" }]
    },
    {
      "partyType": "PRIVATE",
      "roles": ["CONTACT_PERSON"],
      "name": "Anna Andersson",
      "addresses": [{ "type": "VISITING_ADDRESS", "street": "Storgatan 1", "postalCode": "85230", "city": "Sundsvall" }],
      "contactChannels": [{ "type": "PHONE", "value": "070-1234567" }]
    }
  ]
}
```

Formatet är AsyncAPI-dokumentet `src/main/resources/api/party-overview-messages.yaml`, med `ObjectMessage` som
meddelandets kropp ([beslut 76]). party-overview publicerar det på `/api-docs/asyncapi.yaml`. Dokumentet har en egen
version, `info.version`, som inte är tjänstens version. party-overview genererar sina modeller från dokumentet med
ZenWave SDK ([§9]), och publicerarna kopierar det och genererar sina med samma inställningar. Varje fälts egen regel
finns i schemat. De regler som de genererade klasserna saknar, som att kommunkoden finns och att en lista inte har
`null`, lägger party-overview till med `MessageValidationConfiguration`. Regler som beror på ett annat fält, som
`sourceModified` vid `UPDATE`, står bara i beskrivningarna, och party-overview validerar dem själv med
`@ValidObjectMessage`.

## 3.2 Topologi

Alla källor publicerar på samma exchange, `api-fabriken.crm-object`, av typen `topic` ([beslut 112]). Exchangen bär bara
meddelanden enligt kontraktet i [§3.1], som party-overview äger ([beslut 76]). Exchangen själv ägs inte av någon tjänst.
Publicerare och konsumenter är många-till-många. Varje publicerare av kontraktet publicerar på exchangen, och varje
tjänst som lyssnar binder en egen kö till den. party-overviews kö är `api-fabriken.party-overview.crm-object`
([beslut 1]), och den tar emot alla källors meddelanden.

|        Publicerare        |   Källa (`source`)   |
|---------------------------|----------------------|
| SupportManagement         | `SUPPORT_MANAGEMENT` |
| party-assets              | `PARTY_ASSETS`       |
| contract                  | `CONTRACT`           |
| Casedata                  | `CASE_DATA`          |
| ContactSettings           | `CONTACT_SETTINGS`   |
| byggr-integrator (ByggR)  | `BYGGR`              |
| invoice-cache (Raindance) | `INVOICE_CACHE`      |

Källan står i headern `cloudEvents:source`, och party-overview tar den därifrån ([beslut 17]). byggr-integrator
publicerar källan `BYGGR` ([§11.7]). Brokern kontrollerar inte headern, så en publicerare kan sätta en annan källas namn
([§13.3]).

Topologin deklareras i rabbitmq-topology-repot (`argocd/helm/rabbitmq-topology` i GitLab), med en fil per kontrakt.
`contracts/crm-object.yaml` listar exchangen, publicerarna och konsumenterna, och Argo CD driftsätter repot i varje
kluster. Varken party-overview eller publicerarna deklarerar topologi, i koden eller i sin egen driftkonfiguration.

Kön är en quorum-kö. Bara det som inte går att sätta med en policy är kö-argument ([beslut 66]):

- `x-queue-type: quorum`
- `x-single-active-consumer: true`. Det går inte att lägga till på en befintlig kö och måste finnas när kön skapas.

Resten sätts med en policy för kön:

- `dead-letter-exchange` och `dead-letter-routing-key`, som leder till köns egen dead letter-kö (`….dlq`)
- `delivery-limit: 5`
- `dead-letter-strategy: at-least-once` och `overflow: reject-publish`. Utan dem är dead-letteringen i en quorum-kö
  at-most-once, och ett meddelande kan försvinna på vägen till dead letter-kön.
- `max-length: 1000000` och `max-length-bytes: 2147483648` (2 GiB), så att en grundladdning ryms ([beslut 113]). En full
  kö tar inte emot fler meddelanden, och publiceraren får en nack. Gränserna är rabbitmq-topologys förval för alla köer.

Policyns mönster matchar bara köns eget namn, `^api-fabriken\.party-overview\.crm-object$`, så att dead letter-kön inte
får den. En kö har bara en policy åt gången, den med högst prioritet. Därför står alla värden i samma policy, och den
har högre prioritet än rabbitmq-topologys grundpolicy, som matchar alla api-fabrikens köer och ger dead letter-kön samma
gränser och `overflow: reject-publish`, men ingen dead-lettering.

Kön binds till exchangen med `#` och tar emot alla objekttyper från alla källor. Kontraktet har `kind: events`, så
exchangen har alternate exchange `api-fabriken.unroutable`. Ett meddelande som inte matchar någon bindning hamnar där,
och publiceraren får ett ack. Det sparas i högst sju dagar ([beslut 114]).

Dead letter-kön har ingen TTL. Den kan innehålla personuppgifter, t.ex. ett legalId eller namn, och därför har bara
drift och utvecklare åtkomst, utöver party-overviews AMQP-användare. Det larmas när den inte är tom ([§12.1]).

rabbitmq-topology skapar en AMQP-användare per tjänst, med lösenordet i en secret i tjänstens namespace. Varje
publicerare får write på exchangen. party-overview får read på sin kö, för att konsumera den, och på sin dead letter-kö,
eftersom en passiv deklaration kräver en rättighet på kön ([§12.1]). Ingen får configure, och party-overview deklarerar
ingen topologi själv.

Ändringskön för företag och personer ([§5.5]) deklareras också i rabbitmq-topology, i ett eget kontrakt med förvaltarens
tjänst som publicerare och party-overview som konsument. Kontraktet har `kind: events`, som `crm-object` ([beslut 118]).
Kön har en egen policy men inte `x-single-active-consumer`. Vem som förvaltar kön och vad kontraktet heter är fråga 2 i
[§13.1].

## 3.3 Flödet genom tjänsten

```
MessageListener (källornas kö)                       ingen transaktion
  └─ MessageService.handle(source, messageId, message)
       1. validera (@Valid i en @Validated-böna) och mappa till ObjectChange  ─ ogiltigt → dead letter direkt
       2. läs partsrollerna för (kommun, källa)
       3. legalId → partyId för alla parter utom de vars roller alla är IGNORED (§7.1): PRIVATE via
          Citizen (batch), ENTERPRISE via LegalEntity
                                                             ─ saknas eller fel format → parten hoppas över
                                                               (WARN utan PII)
       4. slå ihop parter med samma partyId och klassa dem som kunder och kontaktpersoner (§5.3).
          Roller som saknas sparas som UNCLASSIFIED, i en egen transaktion med DeadlockRetry.
          för nya ENTERPRISE-kunder, och ENTERPRISE-kontaktpersoner som inte finns som kunder:
          organisationsnumret från meddelandet eller LegalEntity, och ägarens partyId om det är en
          enskild firma (§5.4)                               ─ svarar inte → UNKNOWN, för en
                                                               kontaktperson UNVERIFIED
          för nya ENTERPRISE-kunder hämtas LegalEntity även när numret finns i meddelandet,
          eftersom svaret också ger företagsprofilen (§5.5)  ─ svarar inte → ingen profil
          funktionärerna med engagemangsanropet, och deras
          nummer → partyId (§5.5)                            ─ svarar inte → ingen profil
       5. folkbokföringens skyddsstatus för varje registry_party_id, hos nya kunder, kontaktpersoner och
          funktionärer, vars person saknas i registry_person eller har UNKNOWN: personen själv, eller
          ägaren till en enskild firma (CitizenIntegration, batch, ShowClassified=true, §5.3, §5.4)
                                                             ─ svarar inte eller 5xx → UNKNOWN
       6. MessageWriter.apply(change)                         med DeadlockRetry (READ COMMITTED, §3.6)
            a. lås källobjektet (source_object: SELECT … FOR UPDATE, och saveAndFlush om raden saknas)
            b. avgör enligt versionsmatrisen (§3.4)           ─ inaktuellt → bara teknisk logg
            c. lås alla berörda kunder i partyId-ordning, före alla kontroller: meddelandets kundparter
               (FOR UPDATE, och saveAndFlush om kunden saknas), och kunderna med engagemang i objektet,
               kontaktpersonerna som finns som kunder och kunderna som pekar på personerna med svar från
               steg 5 (bara FOR UPDATE)
            d. tillämpa UPDATE eller DELETE (§3.5), och skriv engagemangens kontaktrader till databasen.
               Kontaktraderna hos andra kunder raderas för de kunder som ska raderas automatiskt (§3.6).
               Svaren från steg 5 skrivs i registry_person med ordningsvakten (§5.4), och en saknad rad
               skapas med UNKNOWN. Nya företagskunder får sin profil (§5.5). Sist räknas kundernas
               skyddsnivå om (§5.4).
            e. skriv teknisk logg för varje berörd kund och markera kunden för sökindexering
               (search_index_queue, §6.2)
            f. radera de kunder som ska raderas automatiskt (§3.6)
```

- Feign-anropen görs utanför transaktionen, så att en långsam Citizen eller LegalEntity inte håller lås i databasen.
- Ett `CONTACT_SETTING`-meddelande hoppar över steg 2–5 och tillämpas enligt [§5.6].
- Ett `CUSTOMER`-meddelande hoppar över steg 2 och klassningen i steg 4, eftersom parten alltid är kunden ([§3.5]).
  Ett `CUSTOMER UPDATE` slås annars upp som kundparten i andra meddelanden. Ett `CUSTOMER DELETE` mappar bara legalId i
  steg 3. I steg 6a låses då alla källors rader i `source_object` för `CUSTOMER` med kundens partyId, i källornas
  ordning, och källans rad skapas som en tombstone om den saknas ([§3.4]). Sedan låses kunden, bara med
  `FOR UPDATE`. Har en annan källa hunnit spara en ny rad för kunden när kunden är låst, körs transaktionen om av
  `DeadlockRetry` ([§3.6]) och låser den raden också. Ett `CUSTOMER UPDATE` som inte har sparat sin rad då tillämpas
  efter raderingen och skapar kunden på nytt.
- Kunderna med engagemang i objektet läses efter att `source_object` har låsts. Låset hindrar andra meddelanden om
  samma objekt, men inte en kundradering via REST eller `CUSTOMER DELETE`, som tar bort engagemangen genom kaskaden.
  Därför låses de kunderna bara med `FOR UPDATE`, och en kund som har hunnit raderas hoppas över i stället för att
  skapas på nytt. Objektets engagemang läses om efter kundlåsen, och steg d–f utgår från den läsningen.
- Ett legalId som inte finns hos Citizen eller LegalEntity, eller som har fel format, ger ingen part, men resten av
  meddelandet tillämpas, även steg 5 i [§3.5], enligt [beslut 16]. Ett tillfälligt fel görs om ([§3.7]) och når aldrig
  tillämpningen.
- Kontaktradernas skyddsnivå skrivs inte. Den räknas fram när raden läses ([§5.3]). Varje `registry_party_id` på en
  kund eller en kontaktrad får en rad i `registry_person`, och saknas ett svar från steg 5 skapas den med `UNKNOWN`.
  De kunder som pekar på en person vars rad får ett svar låses i steg c, också i andra kommuner, så att deras nivå
  räknas om ([§5.4], [beslut 90]). Låset på en kontaktperson som finns som kund gör att raden inte skrivs medan
  personens kontaktrader raderas ([§3.6]).
- En `ENTERPRISE`-kontaktperson som finns som kund i kommunen, utan `registry_party_unknown`, slås inte upp i steg 4.
  Raden får kundens `registry_party_id`, eller `fallback_protection = NONE` när kunden är ett företag som inte är en
  enskild firma ([§5.3]). Har kunden `registry_party_unknown` slås kontaktpersonen upp som om den inte var kund.
- `MessageWriter` körs med READ COMMITTED, som SM:s `ProcessEventRelay`. Med MariaDB:s förval REPEATABLE READ läser en
  vanlig fråga ögonblicksbilden från transaktionens första läsning. En kontroll efter en låsväntan skulle då missa det
  som en annan transaktion hann skriva, t.ex. ett nytt engagemang på en kund som annars raderas automatiskt och tar det
  nya engagemanget med sig i kaskaden.
- `MessageListener` tar källan ur headern `cloudEvents:source` och kontrollerar att den finns i `integration.sources`
  ([§12], [beslut 17]). Annars ackar den meddelandet utan att tillämpa det ([beslut 116]).
- En rad som saknas, som källobjektet, en kund eller personens rad i `registry_person`, skapas med `saveAndFlush` direkt
  efter `FOR UPDATE`, så att den låses i samma ordning som de andra raderna. Har ett annat meddelande skapat samma rad
  samtidigt görs transaktionen om av `DeadlockRetry`, som då hittar raden ([beslut 92]). `MessageWriter` är en egen
  bean, som `MessageService` anropar genom `DeadlockRetry`.

## 3.4 Versionsmatrisen

`s` är versionen i `source_object`, och `v` är meddelandets version.

| Lagrat `source_object` |                                           `UPDATE` med version v                                            |                                    `DELETE` med version v                                    |
|------------------------|-------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------|
| saknas                 | Tillämpa. Raden skapas med version v.                                                                       | Spara en tombstone (`deleted = true`, version v).                                            |
| aktivt, version s      | `v < s`: inaktuellt.<br/>`v = s`: tillämpa som rättning, utan historik.<br/>`v > s`: tillämpa med historik. | `v < s`: inaktuellt.<br/>`v ≥ s`: radera objektets engagemang och markera raden som raderad. |
| raderat, version s     | `v ≤ s`: inaktuellt.<br/>`v > s`: objektet väcks till liv. Tillämpa med historik.                           | `v ≤ s`: inaktuellt.<br/>`v > s`: höj versionen, inget mer.                                  |

- Ett inaktuellt meddelande ändrar ingenting utom den tekniska loggen (`STALE_MESSAGE_IGNORED`).
- För `CUSTOMER` är `object_id` kundens partyId. En `DELETE` som inte är inaktuell raderar kunden om den finns, också
  när källans rad saknas eller är en tombstone, eftersom kunden kan ha skapats av engagemang från andra källor
  ([§3.5]). Den gör alla källors rader för `CUSTOMER` med partyId:t till tombstones med sina versioner, källans egen
  med meddelandets version, och skapar källans rad som en tombstone om den saknas, också när kunden saknas. Ett äldre
  `CUSTOMER UPDATE` som hanteras efter raderingen, t.ex. ett som flyttas tillbaka från en dead letter-kö, är då
  inaktuellt och skapar inte kunden igen ([beslut 101]). En `CUSTOMER DELETE` är inaktuell bara när `v < s`, också
  när källans rad är en tombstone, eftersom en annan källas `DELETE` gör raden till en tombstone utan att höja dess
  version.
- Om samma meddelande levereras igen blir det en rättning med samma version, och därmed ingen dubblerad historik.
  Därför behövs inget register över message-id. Görs en publicering med okänt utfall om tillsammans med en senare
  ändring har meddelandet en högre version, och då skrivs den första ändringens aktiviteter en gång till ([§11.1],
  [§13.3]).
- En grundladdning medan publiceraren är i drift är ofarlig. Tombstonen stoppar en ögonblicksbild som är äldre än en
  DELETE.
- Raderade `source_object`-rader (tombstones) sparas för alltid och innehåller inga personuppgifter, utom de för
  `CUSTOMER`, som har kundens partyId. De gallras av den nattliga kontrollen när de har varit tombstones i 30 dagar
  ([§5.4], [beslut 101]). Ett äldre `CUSTOMER UPDATE` som hanteras efter det skapar kunden igen, så ett `CUSTOMER
  UPDATE` i en dead letter-kö vars `sourceModified` är 30 dagar gammalt eller äldre flyttas aldrig tillbaka, utan
  raderas ([§12.1]).

## 3.5 Tillämpning

**UPDATE för `ERRAND`, `ASSET`, `CONTRACT` och `INVOICE`**

1. För varje kundpart ([§5.3]):
   - Skapa kunden om den saknas (`CUSTOMER_CREATED`). En ny privatkund eller enskild firma får folkbokföringens nivå
     från personens rad i `registry_person`, som steg 5 i [§3.3] hämtar från Citizen när raden saknas eller har
     `UNKNOWN`. En ny kund vars första nivå inte är `NONE` loggas också som `PROTECTION_CHANGED` ([§5.4]).
2. Gör upsert av engagemangsraden per kund, nycklad på `(municipality_id, object_type, object_id, source, customer_id)`:
   - envelope-fälten, roller, namespace och `party_protection` (partens `protection`)
   - `ENGAGEMENT_CREATED` om raden är ny, annars `ENGAGEMENT_UPDATED`
3. Räkna om kundens skyddsnivå ([§5.4]), och uppdatera namn och adresser enligt "nyast vinner" ([§5.2]). Radens
   kontaktuppgifter ersätts ([§5.3]).
4. Skriv meddelandets `activities` som historik på raden, men bara om raden är ny eller om `v > s`.
5. Radera engagemangsrader för kunder som inte längre är parter (`ENGAGEMENT_REMOVED`), och räkna om skyddsnivån för
   dem som har engagemang kvar. En kund som finns kvar i objektet med roller som saknas i `party_role` behåller sitt
   engagemang oförändrat ([§5.3]).
6. Sätt `source_object.version = v` och `deleted = false`, och `restricted` och `sensitive` från meddelandet. Ett fält
   som saknas ger falskt.
7. Radera de kunder från steg 5 som ska raderas automatiskt ([§3.6]).

En kund som förekommer flera gånger i `parties` blir en enda rad, och rollerna slås ihop. Rollerna trimmas och jämförs
skiftlägeskänsligt, som `engagement_role.role` gör ([§4.2]), så `Applicant` och `APPLICANT` blir två rader. En part
utan roller och en blank roll har den tomma rollen `""` ([§5.3]). Den klassas men sparas inte i `engagement_role`.

**Maskerat UPDATE** (`object.restricted = true`, [beslut 124])

Det tillämpas som ett annat `UPDATE`, efter samma versionsmatris ([§3.4]), men med de här skillnaderna:

- **Hela objektet maskeras.** Meddelandets namespace, referens och status skrivs på varje engagemang i objektet, också
  hos kunder som inte finns i meddelandet. Titeln blir `Begränsad åtkomst`, och `category`, `source_created`,
  `valid_from` och `valid_to` blir null, oavsett vad meddelandet har i de fälten.
- **Kontaktraderna töms** på varje engagemang i objektet: kundens egna kanaler och objektets kontaktpersoner ([§5.3]).
  Meddelandet ger inga nya.
- **Rollerna** skrivs bara för kunderna i meddelandet. Övriga kunders engagemang behåller sina.
- **`party_protection`** ändras inte på ett engagemang som finns, eftersom ett maskerat meddelande saknar `protection`.
  En begränsning sänker därför aldrig kundens skyddsnivå.
- **Namn och adresser** ändras aldrig ([§5.2]), så steg 3 räknar bara om skyddsnivån.
- **`source_modified`** ändras inte på ett engagemang som finns. Ett nytt engagemang får tidpunkten då meddelandet
  tillämpades. Kundvyn visar därför inte när någon senast arbetade med objektet, och objektet flyttas inte i listan.
- **Steg 5 och 7 görs inte.** Inget engagemang tas bort och ingen kund raderas, inte heller när meddelandet saknar
  parter.
- **Aktiviteterna** skrivs som i steg 4, på engagemangen för kunderna i meddelandet. Historiken för alla engagemang i
  objektet är dold så länge `source_object.restricted` är sant, också den som sparades tidigare ([§6.1]). Den raderas
  inte.
- **`ENGAGEMENT_UPDATED`** loggas för varje kund vars engagemang fanns, också dem som inte finns i meddelandet. Därmed
  indexeras alla objektets kunder om ([§6.2]). Raderna i den tekniska loggen får `restricted = true` ([§8.1]).
- **`sensitive`** blir falskt, oavsett vad meddelandet har.

Begränsningen hävs av ett `UPDATE` med högre version utan `restricted`, eller med `false`. Det tillämpas som vanligt:
engagemangen får tillbaka sina uppgifter ur meddelandet, historiken visas igen och parterna stäms av enligt steg 5. En
part som lades till under begränsningen får då sitt engagemang, och en part som togs bort förlorar sitt.

**DELETE för `ERRAND`, `ASSET`, `CONTRACT` och `INVOICE`**

Radera objektets alla engagemangsrader (`ENGAGEMENT_REMOVED` för varje kund), räkna om skyddsnivån för kunder som har
engagemang kvar och markera `source_object` som raderat med version v. Radera sist de kunder som ska raderas
automatiskt ([§3.6]).

**UPDATE för `CUSTOMER`**

- Parten är alltid kunden och klassas inte på roller som i [§5.3]. Den behöver partyId eller ett legalId som går att
  mappa, annars ignoreras meddelandet, och WARN loggas med källan och `message-id`, men utan legalId ([§3.7]).
- Skapa kunden om den saknas (`CUSTOMER_CREATED`). En ny kund vars första nivå inte är `NONE` loggas också som
  `PROTECTION_CHANGED` ([§5.4]).
- Sätt källans rad i `customer_asserted_protection` till partens `protection`, eller ta bort raden om `protection`
  saknas, och räkna om skyddsnivån ([§5.4]). En annan källas skydd påverkas inte.
- Uppdatera namn och adresser enligt "nyast vinner" ([§5.2]).
- Ersätt kundens kontaktuppgifter från den här källan (rader med `engagement_id is null` och samma `source`). De får
  meddelandets namespace, och saknas det blir de globala.
- Logga `CUSTOMER_UPDATED`.

Versionsvakten nycklas på kundens partyId, efter en eventuell mappning från legalId. En rättning (`v = s`) tillämpas
som en ny version, eftersom kunden inte har någon historik.

**DELETE för `CUSTOMER`**

Saknar parten både partyId och ett legalId som går att mappa ignoreras meddelandet, som vid `UPDATE`.

Radera kunden med allt den äger ([§3.6]), om den finns, och logga `CUSTOMER_DELETED`. Det gäller i varje cell i
versionsmatrisen som inte är inaktuell ([§3.4]). Alla källors rader i `source_object` för `CUSTOMER` med partyId:t
blir tombstones, och källans rad skapas som en tombstone om den saknas, också när kunden saknas ([beslut 101]). De
gallras efter 30 dagar ([§5.4]). Personens kontaktrader hos andra kunder i kommunen raderas
från alla källor, också när kunden saknas. Det gäller även kontaktpersonerna från REST ([§5.3]) och funktionärsraderna
från LegalEntity ([§5.5]). Personens rad i `contact_setting` raderas också ([§5.6]).

**UPDATE och DELETE för `CONTACT_SETTING`**

Tillämpas enligt [§5.6]. Ingen kund skapas eller raderas.

## 3.6 Kundradering

En kund raderas i följande fall:

|                                                                                      Orsak                                                                                      | Kanal i loggen |          Objekttyp i loggen          |
|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|----------------|--------------------------------------|
| Ett `CUSTOMER DELETE`-meddelande                                                                                                                                                | `MESSAGE`      | `CUSTOMER`                           |
| `DELETE /{municipalityId}/customers/{partyId}`                                                                                                                                  | `REST`         | —                                    |
| Sista engagemanget är borta, och kunden har varken noteringar, kontaktpersoner från REST eller `CUSTOMER`-data                                                                  | `MESSAGE`      | det objekt som tog bort engagemanget |
| Sista noteringen eller sista kontaktpersonen från REST raderas, och kunden har inget annat kvar: varken engagemang, noteringar, kontaktpersoner från REST eller `CUSTOMER`-data | `REST`         | —                                    |
| Den nattliga kontrollen hittar en kund som inte har något kvar ([§5.4], [beslut 69])                                                                                            | `SCHEDULER`    | —                                    |

De tre sista är automatisk radering. Kontaktpersoner från REST är raderna i `contact` med `source = REST` ([§5.3]).
`CUSTOMER`-data betyder att kunden har en rad i `source_object` för `CUSTOMER` som inte är en tombstone, alltså att
någon källa har skickat ett `CUSTOMER UPDATE` för den efter den senaste raderingen. Raden bär källans kontaktuppgifter
och skydd ([§3.5]), och de ska inte försvinna för att kundens sista engagemang gör det.

- Raderingen görs som en bulk-delete (`@Modifying(flushAutomatically = true, clearAutomatically = true)`). Databasens
  kaskad tar resten. Hibernate får inte ha barnrader laddade som det sedan försöker skriva tillbaka.
- Raderingen görs sist i transaktionen, efter `source_object` och all omräkning. `clearAutomatically` kopplar loss alla
  laddade entiteter, så en ändring som görs på en entitet efter raderingen skrivs aldrig.
- Den tekniska loggraden `CUSTOMER_DELETED` skrivs i samma transaktion som raderingen.
- Vid varje radering, också en automatisk, raderas personens kontaktrader från källornas objekt hos andra kunder i
  kommunen (`contact.party_id`, [§5.3]). Vid en automatisk radering är det raderna vars källa inte är `LEGAL_ENTITY`
  eller `REST`, utom raderna på engagemangen i det objekt som meddelandet gäller, eftersom meddelandet just har skrivit
  dem. Anger källan fortfarande personen som kontaktperson kommer raden tillbaka nästa gång objektet ändras i källan
  ([beslut 52]). Vid en automatisk radering raderas raderna före skrivningen i `registry_person`. Då låses de i samma
  ordning som när ett annat meddelande skriver om kontaktraderna på ett engagemang, före personernas rader.
- Personens rader som funktionär hos andra kunder (`contact` med `source = LEGAL_ENTITY`) raderas bara när personen
  raderas med `CUSTOMER DELETE` eller via REST ([§5.5], [beslut 70]).
- Personens kontaktpersoner från REST hos andra kunder (`contact` med `source = REST`) raderas bara när personen
  raderas med `CUSTOMER DELETE` eller via REST, aldrig vid en automatisk radering ([beslut 65]). En kund som på det
  sättet förlorar sin sista kontaktperson från REST, och inget annat har kvar, raderas av den nattliga kontrollen
  ([§5.4], [beslut 69]).
- Personens rad i `contact_setting` raderas bara när personen raderas med `CUSTOMER DELETE` eller via REST ([§5.6]).
  Den håller ingen kund kvar, så en kund som bara har den raderas automatiskt som andra.
- Etiketter håller inte heller någon kund kvar. En kund som bara har etiketter raderas automatiskt som andra, och dess
  rader i `customer_label` raderas med den. Etiketterna själva finns kvar i katalogen ([§5.7]).
- Varje kund som förlorar kontaktrader loggas som `CONTACT_REMOVED`, med en rad per källa ([§8.1]).
- En radering av en person raderar inte de enskilda firmor som personen äger. En firma är en egen part med eget
  partyId, även om dess uppgifter är uppgifter om ägaren ([§5.5]). Omfattar en begäran enligt GDPR firman raderas den
  för sig, efter ett uppslag med ägarens personnummer och `ENTERPRISE` ([§6.1]). README beskriver det.
- Den nattliga kontrollen raderar personens rad i `registry_person` när varken någon kund eller någon kontaktrad pekar
  på den längre ([§5.4]).
- Vid ett `CUSTOMER DELETE` och en radering via REST blir kundens rader i `source_object` för `CUSTOMER` tombstones,
  så att ett äldre `CUSTOMER UPDATE` inte skapar kunden igen ([§3.4], [beslut 101]). En automatisk radering rör dem
  inte, eftersom en kund med `CUSTOMER`-data aldrig raderas automatiskt.
- Ett senare meddelande som nämner kunden skapar den på nytt. Det är avsiktligt, eftersom källsystemet är master. Ett
  `CUSTOMER UPDATE` gör det bara när dess version är högre än tombstonens ([§3.4]).
- En kund som bara har `CUSTOMER`-data raderas aldrig automatiskt, bara av ett `CUSTOMER DELETE` eller via REST.
- En radering via REST låser först kundens rader i `source_object` för `CUSTOMER` och sedan kunden, i samma ordning och
  med samma omförsök som meddelandeflödet ([§3.3]).
- När en notering eller en kontaktperson skapas via REST låses kunden först med `FOR UPDATE`, och saknas den skapas den
  med `saveAndFlush` ([beslut 92]). När en notering eller kontaktperson ändras eller raderas, när en notering får eller
  förlorar en bilaga och när kunden får eller förlorar en etikett, låses kunden bara med `FOR UPDATE`, och saknas kunden
  blir svaret 404, så att en raderad kund inte skapas på nytt. Transaktionen körs med READ COMMITTED, som i [§3.3].
  Annars kan ett meddelande hinna ge kunden ett engagemang som kontrollen inte ser, eller radera kunden medan en ny
  notering väntar på sin FK-kontroll.
- Varje transaktion som låser kunder eller kan skapa en rad som en annan transaktion skapar samtidigt körs med
  `DeadlockRetry`: REST-anropen som skriver, den nattliga kontrollen, ändringskön och meddelandeflödets transaktioner.
  En låsväntan ger lock timeout efter 10 s ([§12]). `DeadlockRetry` gör om transaktionen vid deadlock och lock timeout
  (`PessimisticLockingFailureException`) och vid en dubblerad nyckel från en rad som en annan transaktion skapade
  samtidigt ([beslut 92]), så att den körs högst tre gånger. Omförsöket görs utanför transaktionen, så att hela
  transaktionen körs om. Faller alla tre försöken kastas det sista felet. Är det en deadlock eller lock timeout gör
  startern om meddelandet ([§3.7]). Är det en dubblerad nyckel efter ett låsfel i ett tidigare försök kastas den som
  `ConcurrencyFailureException`, som startern gör om på samma sätt. En dubblerad nyckel i alla tre försöken är en bugg,
  eftersom nästa försök hittar en rad som en annan transaktion har skapat, och kastas som den är.

## 3.7 Felhantering

dept44-starter-rabbitmq klassar felen (`TransientFailures`):

|                                                                                        Fel                                                                                         |                                                                                                                                         Följd                                                                                                                                         |
|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Valideringsfel (`ConstraintViolationException`), okänd objekttyp eller kanaltyp, ett värde av fel typ, saknad version                                                              | Dead letter direkt                                                                                                                                                                                                                                                                    |
| Ett legalId finns inte hos Citizen eller LegalEntity, eller har fel format och skickas därför aldrig ([§7.1]), utom i ett `CUSTOMER`-meddelande                                    | Parten hoppas över och resten av meddelandet tillämpas, även raderingen av engagemang för kunder som inte längre är parter ([beslut 16]). WARN loggas med källa och `objectId`, men utan legalId. Kontrolltecken i `objectId` loggas som mellanslag.                                  |
| Ett `CUSTOMER`-meddelande vars part saknar både partyId och ett legalId som går att mappa                                                                                          | Meddelandet ignoreras, eftersom felet finns i källans data ([beslut 16]). WARN loggas med källa och `message-id`, men utan legalId.                                                                                                                                                   |
| 5xx från Citizen eller LegalEntity, eller ett svar som bryts av, när partyId slås upp (`ServerProblem`, eller `IntegrationOutageException` med ett IO-fel som inte är ett avbrott) | Omförsök i cirka 8 minuter, sedan dead letter. Utan partyId kan parten inte tillämpas.                                                                                                                                                                                                |
| Citizen eller LegalEntity svarar inte, svarar 429 eller 408, eller har öppen circuit breaker när partyId slås upp                                                                  | Avbrott: omförsök, sedan tillbaka till kön. Integrationen gör om svaret till ett avbrott, eftersom startern annars dead-letterar en 4xx direkt.                                                                                                                                       |
| Citizen svarar inte, svarar 5xx, 429 eller 408, eller har öppen circuit breaker när skyddsstatusen hämtas                                                                          | Inget fel. En person som saknas i `registry_person` får en rad med `UNKNOWN`, och meddelandet tillämpas ([§5.4]).                                                                                                                                                                     |
| LegalEntity eller Citizen svarar inte, svarar 5xx, 429 eller 408, eller har öppen circuit breaker när en ny företagskunds organisationsnummer eller ägare hämtas                   | Inget fel. Kunden får `registry_party_unknown` och därmed `UNKNOWN`, och den nattliga kontrollen gör om uppslaget ([§5.4]).                                                                                                                                                           |
| LegalEntity svarar inte, svarar 5xx, 429 eller 408, eller har öppen circuit breaker när profilen hämtas för en ny företagskund vars organisationsnummer finns i meddelandet        | Inget fel. Kunden skapas utan företagsprofil, och den nattliga kontrollen hämtar den ([§5.5]).                                                                                                                                                                                        |
| Citizen eller LegalEntity svarar inte, svarar 5xx, 429 eller 408, eller har öppen circuit breaker när funktionärerna hämtas eller deras nummer slås upp för en ny företagskund     | Inget fel. Kunden skapas utan företagsprofil, och den nattliga kontrollen hämtar den ([§5.5]).                                                                                                                                                                                        |
| Citizen svarar 401                                                                                                                                                                 | Dead letter direkt (`ClientProblem`), så att larmet går. Behörigheten i Metakatalogen saknas ([§7.2]). När 401:orna har öppnat circuit breakern för Citizen ([§12]) följer anropen i stället raderna om öppen circuit breaker ovan, tills den släpper igenom ett anrop igen ([§5.4]). |
| Databasen svarar inte                                                                                                                                                              | Avbrott: omförsök, sedan tillbaka till kön, räknas mot `delivery-limit`                                                                                                                                                                                                               |
| Deadlock eller lock timeout (`TransientDataAccessException`)                                                                                                                       | Omförsök, först i `DeadlockRetry` ([§3.6]) och sedan av startern                                                                                                                                                                                                                      |
| Dubblerad nyckel från en rad som en annan transaktion skapade samtidigt                                                                                                            | Omförsök i `DeadlockRetry`, som då hittar raden ([beslut 92]). Kommer den i sista försöket efter ett låsfel gör startern om meddelandet ([§3.6])                                                                                                                                      |
| Annan `DataIntegrityViolationException`, eller en dubblerad nyckel i alla tre försöken                                                                                             | Dead letter direkt. Det är en bugg.                                                                                                                                                                                                                                                   |

Ett meddelande som misslyckas rullas tillbaka helt och syns inte i den tekniska loggen. Det syns i dead letter-kön och
i loggraderna med meddelandets request-id: starterns rad med kö och utfall, och en WARN med orsaken. När lyssnaren
själv avvisar meddelandet, för headrarna eller kroppen, står orsaken i stacktracen till Spring AMQP:s WARN, och
containern skriver dessutom en ERROR med samma stacktrace men utan request-id ([§12]).

Omförsöken görs i lyssnarens tråd. Källornas kö har en konsument, med single-active-consumer, så under ett omförsök står
kön still för alla källor ([§13.3]). Ändringskön har en egen konsument i en direct-container, och startern kör varje
konsument i en egen virtuell tråd ([§9], [§12]), så ändringskön står inte still under ett omförsök på källornas kö.

[§3.3]: #33-flödet-genom-tjänsten
[§3.4]: #34-versionsmatrisen
[§3.5]: #35-tillämpning
[§3.6]: #36-kundradering
[§4.3]: 04-datamodell.md#43-tabellerna
[§5.2]: 05-synlighet-och-kunddata.md#52-namn-och-adress
[§5.3]: 05-synlighet-och-kunddata.md#53-kunder-kontaktpersoner-och-kontaktuppgifter
[§5.4]: 05-synlighet-och-kunddata.md#54-skyddad-identitet
[§11.1]: 11-publicerare.md#111-gemensamt-för-alla-publicerare
[§12]: 12-drift.md
[§12.1]: 12-drift.md#121-larm-för-dead-letter-köer
[§7.2]: 07-integrationer.md#72-citizen-och-legalentity
[§9]: 09-kodstruktur.md
[§7.1]: 07-integrationer.md#71-uppslag-av-partyid
[beslut 16]: 00-beslutslogg.md#beslut-16-personnummer-och-organisationsnummer-mappas-till-partyid
[beslut 54]: 00-beslutslogg.md#beslut-54-enskilda-firmor-kontrolleras-mot-folkbokföringen
[§3.7]: #37-felhantering
[§5.5]: 05-synlighet-och-kunddata.md#55-företagsuppgifter
[§13.1]: 13-risker-och-oppna-fragor.md#131-öppna-frågor
[§8.1]: 08-teknisk-logg.md#81-utfall-i-den-tekniska-loggen
[beslut 52]: 00-beslutslogg.md#beslut-52-kontaktpersoner-kontrolleras-mot-skyddad-identitet
[beslut 62]: 00-beslutslogg.md#beslut-62-meddelandeformaten-följer-cloudevents
[beslut 76]: 00-beslutslogg.md#beslut-76-meddelandeformatet-definieras-i-ett-asyncapi-dokument
[beslut 66]: 00-beslutslogg.md#beslut-66-köernas-inställningar-sätts-med-policyer
[beslut 65]: 00-beslutslogg.md#beslut-65-verksamheter-lägger-till-egna-kontaktpersoner-via-rest
[beslut 69]: 00-beslutslogg.md#beslut-69-den-nattliga-kontrollen-raderar-kunder-utan-innehåll
[§5.6]: 05-synlighet-och-kunddata.md#56-kontaktinställningar
[§11.6]: 11-publicerare.md#116-contactsettings-contact_setting
[beslut 70]: 00-beslutslogg.md#beslut-70-ett-företags-funktionärer-blir-kontaktpersoner
[§5.7]: 05-synlighet-och-kunddata.md#57-etiketter
[§6.1]: 06-rest-api.md#61-endpoints
[§13.3]: 13-risker-och-oppna-fragor.md#133-risker
[§4.2]: 04-datamodell.md#42-gemensamt-för-alla-tabeller
[beslut 80]: 00-beslutslogg.md#beslut-80-lyssnaren-kontrollerar-inte-routing-key
[beslut 1]: 00-beslutslogg.md#beslut-1-namnet-party-overview-behålls
[§11.7]: 11-publicerare.md#117-byggr-via-byggr-integrator-errand-källan-byggr
[beslut 90]: 00-beslutslogg.md#beslut-90-folkbokföringens-status-lagras-en-gång-per-person
[beslut 92]: 00-beslutslogg.md#beslut-92-rader-skapas-med-spring-data-och-en-samtidig-dubblett-görs-om
[beslut 101]: 00-beslutslogg.md#beslut-101-en-raderad-kund-får-en-tombstone-i-30-dagar
[beslut 17]: 00-beslutslogg.md#beslut-17-en-lyssnare-och-en-mappning-för-alla-källor
[beslut 112]: 00-beslutslogg.md#beslut-112-en-gemensam-exchange-för-alla-källor
[§3.1]: #31-krav-på-det-gemensamma-formatet
[beslut 113]: 00-beslutslogg.md#beslut-113-källornas-kö-rymmer-en-grundladdning
[beslut 114]: 00-beslutslogg.md#beslut-114-crm-object-behåller-alternate-exchange
[beslut 116]: 00-beslutslogg.md#beslut-116-lyssnaren-hoppar-över-en-källa-den-inte-känner
[beslut 118]: 00-beslutslogg.md#beslut-118-ändringskön-får-ett-eget-kontrakt-med-kind-events
[§6.2]: 06-rest-api.md#62-kundsökning-opensearch
[beslut 124]: 00-beslutslogg.md#beslut-124-begränsade-ärenden-i-sm-publiceras-maskerade

