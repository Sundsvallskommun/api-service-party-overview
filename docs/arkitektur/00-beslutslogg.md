# 0. Beslutslogg

Del av [arkitekturen för party-overview](README.md).

## Beslut 1: Namnet party-overview behålls

Tjänsten behåller namnet party-overview: repot `api-service-party-overview`, paketet `se.sundsvall.partyoverview` och
kön `api-fabriken.party-overview.crm-object`.

**Valdes bort:** Byta namn till crm.

**Skäl:** Repot och namnet finns redan, så ett namnbyte vore bara kostnad.

## Beslut 2: POC-koden skrotas

POC-koden skrotas och `V1_0__create_tables.sql` skrivs om från grunden.

**Valdes bort:** En `V1_1` som tar bort POC-tabellerna.

**Skäl:** V1_0 har aldrig körts mot någon miljö.

## Beslut 3: Källsystemen är master, och payloaden lagras aldrig

Källsystemen är master för engagemang och kunddata. party-overview lagrar envelope-data men aldrig meddelandets payload.

**Valdes bort:** Att lagra hela payloaden, som POC:en gjorde.

**Skäl:** Tjänsten ska vara lättviktig, och en payload kan innehålla personuppgifter som inte behövs.

## Beslut 4: Kunddata kommer bara från meddelanden

Kunddata (namn, adresser, kontaktuppgifter och kontaktpersoner) kommer från meddelanden och går bara att läsa via REST.
Undantagen är namn och adress från Citizen och LegalEntity när en notering eller en kontaktperson från REST skapar
kunden ([beslut 6]), och när den nattliga kontrollen fyller i dem för en kund som aldrig har fått några ([§5.4]).
Dessutom håller den nattliga kontrollen och ändringskön en privatkunds adress från Citizen aktuell, också när kunden
har namn och adresser från meddelanden ([beslut 21]). Företagsprofilen och företagets funktionärer kommer från
LegalEntity ([beslut 58], [beslut 70]), och kontaktinställningarna från ContactSettings ([beslut 71]).
Kontaktpersoner som läggs till via REST ägs av party-overview ([beslut 65]).

**Valdes bort:** Att party-overview är master för kunddata.

**Skäl:** Källsystemen har redan datan, och det ska bara finnas en skrivväg.

## Beslut 5: Noteringar ägs av party-overview och kan höra till ett namespace

Noteringar ägs av party-overview och skapas, ändras och raderas via REST. En notering kan höra till ett namespace, som
anges i kroppen när den skapas. En notering utan namespace är global. Noteringarna läses med namespace som filter
([beslut 7]).

**Valdes bort:**

- Noteringar från källsystem, t.ex. api-service-notes. Deras noteringar är ärendedata, inte envelope-data.
- Att varje notering måste ha ett namespace.

**Skäl:** Noteringar är kundvyns egna anteckningar. En verksamhet ser sina egna genom att filtrera på sitt namespace,
och en notering som gäller hela kunden behöver inget namespace.

## Beslut 6: En notering på en okänd kund skapar kunden

En notering på en kund som inte finns skapar kunden. Citizen eller LegalEntity avgör partytypen och ger namn och adress
([§7.2]).

**Valdes bort:** Att svara 404 för okända kunder.

**Skäl:** Handläggaren ska kunna anteckna om en kund som inget källsystem har nämnt än.

## Beslut 7: Synlighet för engagemang, kontaktuppgifter och noteringar

En kund har inget namespace. Namespace finns på engagemang, kontaktuppgifter, kontaktpersoner, noteringar och
etiketter, och det är alltid valfritt: något utan namespace är globalt. Ingen sökväg har namespace. Vid läsning är
`namespace` ett valfritt filter som kan anges flera gånger, och det ger de angivna namespacena plus det globala. Utan
filter returneras allt. När en notering, kontaktperson eller etikett skapas anges namespace i kroppen ([§5.1], [§6.1]).

**Valdes bort:**

- Namespace i sökvägen, som anroparens verksamhet och som en gräns för vad den ser.
- Att begränsa engagemang till eget namespace, eller att göra synligheten konfigurerbar.

**Skäl:** En kund tillhör ingen verksamhet. Den kan ha ärenden, assets och kontrakt från många namespaces, och alla
anropare hör inte till en verksamhet. Namespace hör till det som en verksamhet äger, och den som läser väljer själv
vilka namespaces den vill se. Vem som får läsa styrs av åtkomsten till API:t ([beslut 30]). Kundvyn ska ge helheten.
Engagemang kan synas för hela kommunen, eftersom det som är känsligt aldrig publiceras. SupportManagement publicerar
bara namespaces som har slagit på det ([beslut 19]) och aldrig namespaces med åtkomstkontroll ([beslut 51]). Casedata
publicerar inte sekretessmarkerade ärenden ([beslut 34]) och tills vidare bara `SBK_MEX` ([beslut 37]). party-assets
publicerar bara asset-typer på en vitlista ([beslut 50]).

## Beslut 8: En engagemangsrad per kund

Ett engagemang lagras som en rad per kund. Ett ärende med tre kunder blir tre rader.

**Valdes bort:** En delad rad med kopplingstabell.

**Skäl:** Bara med en rad per kund raderar `DELETE FROM customer` direkt i databasen allt som kunden äger, utan att
lämna föräldralösa rader med personuppgifter. Det som dupliceras är bara envelope-data. Personens kontaktrader hos andra
kunder ägs av de kunderna och raderas via `contact.party_id` ([beslut 52]).

## Beslut 9: En tabell för alla engagemangstyper

En gemensam tabell, `engagement`, med en typkolumn för ärenden, assets och kontrakt.

**Valdes bort:** En tabell per typ.

**Skäl:** Typerna har samma envelope, och kundvyns lista sorterad på "senast ändrad" blir en enda indexerad fråga i
stället för en UNION.

## Beslut 10: En historiktabell per förälder

Historiken ligger i en tabell per förälder, `engagement_history` och `note_history`, med FK och `on delete cascade`.

**Valdes bort:** En gemensam polymorf tabell.

**Skäl:** En polymorf tabell kan inte ha FK, och då försvinner kaskaden.

## Beslut 11: Den tekniska loggen har ingen FK till kunden

Den tekniska loggen har ingen FK till kunden. Den finns kvar efter en kundradering, tills den gallras efter sin
lagringstid ([beslut 60]) eller raderas manuellt via REST ([§8.2]).

**Valdes bort:** Mjukradering, eller att loggen kaskadraderas med kunden.

**Skäl:** Loggen ska kunna visa att kunden raderades, också efter raderingen.

## Beslut 12: Versionsvakt i ett register per källobjekt

Versionsvakten ligger i ett register per källobjekt, `source_object`, som saknar FK till kunderna. En DELETE lämnar en
tombstone, och en senare UPDATE med högre version väcker objektet till liv igen. Tombstones sparas för alltid, utom för
`CUSTOMER`, vars rader har kundens partyId och gallras efter 30 dagar ([beslut 101]).

**Valdes bort:** En vakt på engagemangsraderna, ett register över message-id, eller gallring av andra tombstones än de
för `CUSTOMER`.

**Skäl:** När objektet är raderat finns inga engagemangsrader kvar att jämföra mot, och en gammal UPDATE från en
grundladdning skulle då väcka det till liv. Övriga tombstones innehåller inga personuppgifter.

## Beslut 13: Radlås och single-active-consumer

Samtidighet hanteras med radlås på `source_object` och kunder (`SELECT … FOR UPDATE`, kunderna i partyId-ordning, och en
rad som saknas skapas med `saveAndFlush`, [beslut 92]) med READ COMMITTED, plus `x-single-active-consumer` på källornas
kö.

**Valdes bort:** Att lita enbart på single-active-consumer, som POC:en gjorde.

**Skäl:** Källornas kö, ändringskön och REST kan skriva till samma kund. Single-active-consumer behövs ändå för att
objektets historik ska komma i rätt ordning.

## Beslut 14: Tre sätt att radera en kund

En kund raderas av ett CUSTOMER DELETE-meddelande, av REST DELETE eller automatiskt när kunden saknar engagemang,
noteringar, kontaktpersoner från REST och data från `CUSTOMER`-meddelanden ([§3.6]). Den automatiska raderingen görs
direkt när kundens sista engagemang försvinner eller dess sista notering eller kontaktperson från REST raderas. När
kunden förlorar sin sista kontaktperson från REST för att personen raderas, görs den av den nattliga kontrollen
([beslut 69]).

**Valdes bort:** —

**Skäl:** Beställarens krav.

## Beslut 15: Partsrollerna avgör vem som är kund och kontaktperson

party-overview klassar varje part i ett meddelande efter dess roller i källan. Klassningen konfigureras per kommun,
källa och roll via REST: `CUSTOMER`, `CONTACT_PERSON` eller `IGNORED` ([§5.3]).

- En part med en kundroll blir kund, också när den har en kontaktroll.
- En part med en kontaktroll blir kontaktperson i objektet. Den visas på objektets engagemang hos varje kund, både
  privatkunder och företag, men aldrig på kunden, och blir aldrig själv kund.
- En part utan någon av dem ignoreras. En roll som saknas i konfigurationen loggas på WARN.
- Roller och namespace jämförs utan hänsyn till skiftläge. En klassning gäller ett namespace, eller källans alla
  namespaces när den saknar namespace, och en klassning för objektets namespace går före.
- En part utan roller klassas med den tomma rollen `""`.
- En roll som saknas sparas med klassningen `UNCLASSIFIED`, och en hälsoindikator larmar tills den har klassats
  ([§12.2], [beslut 96]).

Kundens egna kontaktpersoner är ett företags funktionärer från LegalEntity och de som läggs till via REST ([beslut 65],
[beslut 70]).

byggr-integrator skickar bara roller på en vitlista, så en ny roll i ByggR når aldrig party-overview och ger inget larm
([beslut 83]).

**Valdes bort:**

- Att bara konfigurera kontaktrollerna och låta alla andra parter bli kunder.
- Att publiceraren klassar parterna.
- Att en kontaktperson i ett objekt också blir kontaktperson på kunden.
- Att kontaktpersoner bara gäller företagskunder.
- En lista i `application.yml`.
- Partsroller utan namespace.
- Att skilja på stora och små bokstäver i namespace.
- Att en part utan roller alltid ignoreras.
- Ett mätvärde för roller som saknas.

**Skäl:** Kunden är den som objektet gäller, och det är säkrare att ange vem det är än undantagen. En roll som saknas
ger då en uppgift som saknas och ett larm, inte en kund med uppgifter som sparas och blir sökbara. En kontaktperson i
ett ärende är kontakt för just det ärendet, oavsett om kunden är en person eller ett företag. I SupportManagement är
rollerna metadata per namespace utan uppgift om vad de betyder, så publiceraren kan inte klassa dem, och en ny roll ska
inte kräva en deploy. Med `IGNORED` ger en känd roll som inte ska med inget larm, så larmet visar bara roller som
saknas. I SupportManagement är rollen dessutom fritext när namespacet saknar rollvalidering, vilket är förvalet. En tom
roll godkänns alltid, rollnamnen är unika bara inom ett namespace och de jämförs utan hänsyn till skiftläge. Samma namn
kan alltså betyda olika saker i olika namespaces, och i ett namespace utan roller skulle annars ingen part bli kund.
Två namespaces som bara skiljer sig i skiftläge är i praktiken samma namespace, skrivet på två sätt. Den unika nyckeln
skiljer dem inte åt ([§4.3]), och sökindexet skriver namespace med gemener ([§6.2]). Skilde koden på dem skulle ett
`PUT` med båda ge ett databasfel i stället för 400, och ett meddelande skulle varken hitta klassningen eller kunna spara
rollen som `UNCLASSIFIED`.
Medan en roll saknas står objektets engagemang still, så det måste märkas. dept44 exporterar inga mätvärden, men
hälsoindikatorerna notifierar redan Slack via Spring Boot Admin ([§12.1]).

## Beslut 16: Personnummer och organisationsnummer mappas till partyId

Publicerarna skickar partyId när de har det. Det som ändå kommer som personnummer eller organisationsnummer mappar
party-overview till partyId via Citizen och LegalEntity ([§7.1]). Sådana nummer lagras och loggas aldrig. En part vars
nummer inte finns, eller har fel format, hoppas över, och resten av meddelandet tillämpas, även raderingen av
engagemang för kunder som inte längre är parter ([§3.5]). Ett `CUSTOMER`-meddelande vars part saknar både partyId och
ett legalId som går att mappa ignoreras på samma sätt, med WARN, och dead-letteras inte ([§3.7]).

**Valdes bort:** Att bara party-overview mappar, eller att bara publicerarna gör det. Att hoppa över raderingen av
engagemang när en part inte gick att mappa. Att dead-lettera ett `CUSTOMER`-meddelande vars part saknar id.

**Skäl:** Personnummer ska färdas över köerna så sällan som möjligt, men kravtexten gäller fortfarande. Ett nummer som
inte finns blir inte bättre av omförsök. Ett nummer som aldrig går att mappa skulle annars för alltid hindra att
engagemang raderas för parter som har lämnat objektet. Tillfälliga fel görs om och når aldrig tillämpningen
([§3.7]). En part utan id i ett `CUSTOMER`-meddelande kommer av ett fel i en enskild post i källan, t.ex. ett nummer som
publiceraren inte kan normalisera och därför skickar utan id ([§11.1]). Felet rättas i källan och blir inte bättre i en
dead letter-kö. Ett fel i publicerarens kod, som ett fält av fel typ, dead-letteras fortfarande. En publicerare som av
en bugg aldrig sätter id på sina `CUSTOMER`-meddelanden syns däremot bara som WARN.

## Beslut 17: En lyssnare och en mappning för alla källor

En lyssnarklass och en mappning hanterar alla källors meddelanden, som kommer på samma kö ([beslut 112], [§9]). Källan
bestäms av headern `cloudEvents:source`, som ska vara en av källorna i `integration.sources` ([§3.1], [§12]). Ett
meddelande från en annan källa hoppas över ([beslut 116]). Ändringskön har en egen lyssnare ([§5.5]).

**Valdes bort:**

- Ett paket och en översättare per källa, som i POC:en.
- Att källan bestäms av kön, med en exchange och en kö per källa ([beslut 112]).
- Att party-overview kräver AMQP-egenskapen `user_id`, som brokern kontrollerar, på meddelanden från sina källor.

**Skäl:** Det gemensamma formatet gör översättarna onödiga. Alla källor publicerar på samma exchange, så kön säger inte
vem som skickade meddelandet. Brokern kontrollerar `user_id` bara när publiceraren sätter den, så party-overview skulle
kunna kräva den för sina egna källor utan att andra publicerare berörs. party-overview skulle då behöva varje källas
AMQP-användare i `integration.sources`, i takt med användarna i rabbitmq-topology. Dead letters skulle inte heller kunna
flyttas tillbaka som i [§12.1]. Den som flyttar dem publicerar med sin egen användare. Behåller meddelandet sitt
`user_id` avvisar brokern det, om inte användaren har taggen `impersonator`, och utan `user_id` dead-letteras det igen.
Brokern kontrollerar därför inte källan, och en publicerare med write på exchangen kan sätta en annan källas namn. Det
är en accepterad risk, eftersom bara publicerarna i rabbitmq-topologys kontrakt har write ([§13.3]).

## Beslut 18: Historiken kommer från källans aktiviteter

Historiken byggs bara av de aktiviteter meddelandet bär (vad som hände och vem som gjorde det). Ett meddelande från en
grundladdning bär inga aktiviteter.

**Valdes bort:** Att party-overview själv härleder CREATED och UPDATED.

**Skäl:** Bara källan vet vad som hände och vem som gjorde det.

## Beslut 19: SupportManagement publicerar bara namespaces med opt-in

SupportManagement publicerar bara ärenden från namespaces som har slagit på det i `namespace_config`.

**Valdes bort:** Att alltid publicera, eller att publicera utan titel.

**Skäl:** SM har åtkomstkontroll per namespace, och party-overview får inte kringgå den. Namespaces med åtkomstkontroll
per ärende publiceras inte alls ([beslut 51]).

## Beslut 20: Transaktionell outbox hos varje publicerare

Varje publicerare har en transaktionell outbox och en relay som körs direkt efter commit och schemalagt med ShedLock.
Grundladdningen går genom samma outbox. byggr-integrators och invoice-caches relayer körs bara schemalagt
([beslut 87], [beslut 107]).

**Valdes bort:** En gemensam outbox i dept44, eller att publicera efter commit utan outbox.

**Skäl:** Inga meddelanden får tappas, och mönstret finns redan i SM.

## Beslut 21: Namn och adress: nyast vinner

Namn och adresser följer regeln "nyast vinner", mätt på källans `sourceModified`. De ersätts som helhet, så kunden har
namnet och adresserna från det senaste meddelandet som hade något av dem ([§5.2]). En privatkunds adress från Citizen
står kvar, eftersom ett meddelande bara ersätter källornas adresstyper. Den är personens särskilda postadress när
personen har en, och annars folkbokföringsadressen. Den nattliga kontrollen och ändringskön håller den aktuell
([§5.4]).

**Valdes bort:**

- Att den som skrev senast vinner.
- Att slå ihop adresserna per typ eller per källa.
- Att ett meddelande också ersätter adressen från Citizen.
- Att spara både folkbokföringsadressen och den särskilda postadressen.
- Att bara fylla i adressen från Citizen när kunden saknar namn och adresser.

**Skäl:** Resultatet blir deterministiskt oavsett i vilken ordning meddelandena kommer, även vid grundladdning. Slogs
adresserna ihop per typ eller källa skulle en adress som källan har tagit bort ligga kvar för alltid, eftersom inget
meddelande säger att den ska bort. Adressen från Citizen är ett undantag. Ingen källa kan skicka den, eftersom
kontraktet saknar typerna, så ett meddelande säger aldrig något om den. Ersattes den skulle den försvinna så fort en
källa skickade t.ex. en postadress. Den särskilda postadressen går före, eftersom personen har anmält att posten ska
dit. Citizen är den enda källan för adressen, och hölls den inte aktuell skulle den bli fel efter en flytt.

## Beslut 22: Kontaktuppgifter lagras per engagemang

Kontaktuppgifterna i ett objekt, kundens egna kanaler och objektets kontaktpersoner, lagras per engagemang och ersätts
som helhet varje gång ett meddelande appliceras. De visas bara på engagemanget och slås aldrig ihop till kunden, men de
är sökbara på kunden ([§5.3], [§6.2]). Kundens egna kontaktpersoner följer [beslut 15].

**Valdes bort:**

- Ett separat kontaktregister per kund.
- Att slå ihop kontaktuppgifterna från kundens objekt och visa dem på kunden.

**Skäl:** Uppgifterna följer källobjektet och försvinner med det. Det finns aldrig några inaktuella kontaktuppgifter att
städa bort. En kund kan ha många ärenden, och ett ärende många kontaktpersoner. Ihopslagna på kunden blir de en lista
som inte går att överblicka, och de gäller ärendet, inte kunden.

## Beslut 23: contract och party-assets publicerar utan namespace

contract och party-assets publicerar utan namespace. Deras engagemang och kontaktuppgifter blir därmed globala.

**Valdes bort:** Ett fast namespace per publicerare.

**Skäl:** Ingen av källorna har namespace, och beställaren valde förslaget.

## Beslut 24: Uppslag på personnummer eller organisationsnummer

party-overview kan slå upp en kund på personnummer eller organisationsnummer via `POST …/customers/lookup`, med numret i
kroppen. Numret mappas till partyId via Citizen eller LegalEntity och kastas sedan.

**Valdes bort:** Att bara ta emot partyId.

**Skäl:** Tredjepartstjänster som anropar party-overview har inte alltid partyId. Numret ska inte ligga i URL:en.

## Beslut 25: Fritextsökning med Hibernate Search och en indexeringskö

Kunder kan sökas med fritext via OpenSearch, med Hibernate Search som i SupportManagement ([§6.2]). Hibernate Search
sköter mappning, schema, fråge-DSL och MassIndexer, men dess automatiska lyssnare är avstängda. I stället markerar
tjänsten kunder för indexering i tabellen `search_index_queue`, i samma transaktion som ändringen. En relay skriver till
indexet. Undantaget är en kontaktinställning för en person som inte är kund när inställningen tillämpas. Då markeras en
kund som har skapats under tiden efter commit ([§5.6], [§13.3]).

**Valdes bort:**

- SM:s asynkrona lyssnare med nattlig reindexering, eller opensearch-java utan Hibernate Search.
- Att bygga om indexet bakom ett alias, så att sökningen fungerar under en reindexering.

**Skäl:** Lyssnarna ser varken bulk-delete eller databasens kaskad. Asynkron indexering utan kö kan tappa ändringar. Kön
ger leveransgaranti och slår ihop ändringar per kund, vilket behövs vid grundladdning. En reindexering sker sällan och
tar några minuter, så det är godtagbart att sökningen är tom under tiden. En kontaktinställning för en person som inte
är kund tillämpas utan kundlås, och en kund som skapas samtidigt kan ha indexerats innan inställningen committades.
Markeringen efter commit fångar det utan att låsa en kund som inte finns.

## Beslut 25a: Ingen databastrigger för raderingar i sökindexet

Ingen databastrigger fångar raderingar för sökindexet. Tjänsten markerar sina egna raderingar. En kund som raderas
direkt i databasen filtreras bort ur sökträffarna och försvinner ur indexet vid nästa reindexering.

**Valdes bort:** En `after delete`-trigger på `customer`.

**Skäl:** En trigger kräver särskilda databasrättigheter och syns inte i `schema.sql`. Att radera direkt i databasen är
en manuell undantagsåtgärd.

## Beslut 25b: Begränsad frågesyntax och kontaktfält per namespace

Sökfrågan är `simple_query_string` med AND och bara flaggorna `AND`, `OR`, `PHRASE`, `PRECEDENCE`, `WHITESPACE` och
`ESCAPE`. Klienten kan alltså varken använda full Lucene-syntax, negation, prefix eller fuzzy. Frågan har högst 10 ord,
filtret högst 10 namespaces, och OpenSearchs `indices.query.bool.max_clause_count` är 4096 ([§6.2]). Telefonfälten
söks bara när frågan ser ut som ett telefonnummer. Referensfälten söks alltid, och hela frågan måste vara lika med
referensen. En fråga som bara är `*` skickas som `\*`, eftersom Lucene läser en ensam `*` som alla dokument oavsett
flaggor.
Kontaktuppgifter, engagemang, noteringar och etiketter indexeras i ett fält per namespace, t.ex.
`contacts_ns_<namespace>`, och i ett globalt fält, inte som `nested`.

**Valdes bort:**

- SM:s fulla Lucene-syntax och `nested`-dokument.
- `simple_query_string` med förvalda flaggor.
- OpenSearchs förvalda tak på 1 024 delfrågor.
- Att söka i telefonfälten för varje fråga.
- Att bara söka i referensfälten när frågan saknar blanksteg.

**Skäl:** Full syntax kostade SM ett 40-tal rättelser. Med ett fält per namespace blir filtret en del av frågan, och
AND fungerar över namn och kontaktuppgifter. Med de förvalda flaggorna matchar `-x` och `*` alla kunder i kommunen, och
prefix och fuzzy expanderas över alla fält. Varje ord blir en delfråga per fält, och utan filter söks elva fält plus
fyra per namespace. Med taken ryms frågan med omkring 90 namespaces, och med 1 024 skulle en adress med namn räcka för
att överskrida gränsen redan med 30. Telefonklausulen står bredvid textklausulen som should, och normalizern tar bort
bokstäverna, så för en fråga med andra ord skulle den träffa alla med numret, oavsett övriga ord. Referensen är ett
keyword, så en fråga med fler ord än referensen träffar inte. ByggR:s diarienummer har ett blanksteg, t.ex.
`BYGG 2026-000123`, och skulle inte gå att hitta om blanksteg uteslöt referensfälten.

## Beslut 26: SupportManagement publicerar inte utkast

SupportManagement publicerar inte utkast (`lifecycle = DRAFT`).

**Valdes bort:** Att publicera utkast.

**Skäl:** Ett utkast är inget engagemang än.

## Beslut 27: Skyddad identitet med tre nivåer

Skyddad identitet ([§5.4]) är ett attribut på kunden och på varje kontaktperson, med tre nivåer: `NONE`,
`SECRECY_MARKING` och `PROTECTED_REGISTRATION`. Kundens effektiva nivå är den högsta av folkbokföringens (Citizen),
CUSTOMER-meddelandenas (en per källa, [beslut 53]) och engagemangsmeddelandenas. När folkbokföringens status inte är
känd används värdet `UNKNOWN`, som ska hanteras som skyddat ([beslut 48]). En kontaktperson vars skydd inte går att
kontrollera, t.ex. för att den saknar id, har värdet `UNVERIFIED` ([§5.3]). Citizens värden för `classified` och
`protectedNR` sparas som de kom ([beslut 41]).

Namn, adresser, kontaktuppgifter, kontaktpersoner och företagsprofil sparas, indexeras och returneras av API:t oavsett
nivå. Nivån visar att uppgifterna inte får lämnas ut utan prövning, och konsumenten ansvarar för prövningen.

**Valdes bort:**

- Att inte spara namn, adresser och kontaktuppgifter för skyddade kunder, och att inte spara skyddade kontaktpersoner.
- Att spara uppgifterna men dölja dem i API:et.
- Att bara lita på publicerarnas flagga.

**Skäl:** Uppgifterna får sparas, och verksamheten behöver dem också för skyddade personer. En sekretessmarkering är en
varningssignal om att en prövning krävs innan uppgifterna lämnas ut, och skyddet ska vara tydligt utmärkt i varje vy
och hållas uppdaterat från folkbokföringens flaggor. Med Citizens egna värden kan verksamheten avgöra hanteringen utan
att förlita sig på party-overviews tolkning.

## Beslut 28: Skyddsstatus från Citizen vid skapandet och varje natt

Folkbokföringens skyddsstatus hämtas från Citizen (`ShowClassified=true`) när en privatkund eller enskild firma skapas
och personen saknas i `registry_person` eller har `UNKNOWN`, och varje natt för personerna i `registry_person`
([beslut 90]). Natten tar med varje person vars senaste kontroll är äldre än körningens start, och gör om uppslaget av
ägaren för de företag där det inte gick att avgöra om de är enskilda firmor eller vem som äger dem ([§5.4]). Ett företag
som LegalEntity har svarat 404 för väntar enligt [beslut 64].

**Valdes bort:** Att bara kontrollera vid skapandet, eller att bara lita på meddelandena. Att välja personer vars
senaste kontroll är äldre än en fast ålder, t.ex. ett dygn.

**Skäl:** Skyddet kan tillkomma eller upphöra när som helst, och vägledningen kräver att uppgifterna hålls uppdaterade.
En fast ålder skulle missa personer vars rad skapades eller kontrollerades under dagen före körningen.

## Beslut 29: Den tekniska loggen raderas inte automatiskt vid GDPR-radering

Den tekniska loggen raderas inte automatiskt när en kund raderas på begäran enligt GDPR. Den gallras efter sin
lagringstid ([beslut 60]) och kan raderas manuellt, t.ex. på partyId när en begäran enligt GDPR omfattar den ([§8.2]).
Utöver partyId innehåller loggen den nya skyddsnivån vid `PROTECTION_CHANGED` och etikettens id vid `LABEL_ADDED` och
`LABEL_REMOVED`, och id:t pekar på ett namn i katalogen ([§8.1]).

**Valdes bort:** Att radera loggen direkt.

**Skäl:** Loggen visar vad som har hänt med kunden och vem som gjorde det, också efter raderingen. partyId är ett
pseudonymt id, men nivån och etiketterna är uppgifter om personen. Därför prövas en radering av loggen i varje begäran,
och loggen gallras efter lagringstiden ([§13.3]).

## Beslut 30: De administrativa endpoints ligger i samma API

De administrativa endpoints (kundradering, teknisk logg och partsroller) ligger i samma API som resten.

**Valdes bort:** En egen API-produkt i gatewayen.

**Skäl:** API:et är internt, och användarna är förvaltningen själv.

## Beslut 31: Dead letter-köer utan TTL, med larm

Dead letter-köerna har ingen TTL, och drift och utvecklare har åtkomst. En health-indikator i party-overview blir `DOWN`
när någon av dem innehåller meddelanden, och Spring Boot Admin larmar då till Slack ([§12.1]).

**Valdes bort:** TTL på köerna, eller larm i brokerns egen övervakning.

**Skäl:** Inget meddelande får försvinna utan att någon har tittat på det. Spring Boot Admin med Slack-notifiering
används redan.

## Beslut 32: Organisationsnummer slås upp direkt mot LegalEntity

Organisationsnummer mappas till partyId med LegalEntitys `GET /{municipalityId}/{organizationNumber}/guid`, med numret
i URL:en. Anropet undantas från dept44:s payload-logg ([§7.1]).

**Valdes bort:** En ny POST-endpoint i api-service-party med numren i kroppen.

**Skäl:** LegalEntity saknar ett uppslag med numret i kroppen och är inte vår tjänst. En POST-endpoint i Party skulle
ändå anropa LegalEntity med numret i URL:en. Den skulle bara flytta URL:en ett steg och kräva en ändring i en annan
tjänst. För en enskild firma är numret ägarens personnummer. Det hålls borta från party-overviews payload-logg. Att det
syns i gatewayens och LegalEntitys loggar är en accepterad risk ([§13.3]).

## Beslut 33: Partsrollerna sätts via REST vid driftsättning

Partsrollerna sätts via REST vid driftsättning, för varje källa ([§12]):

- contract: avtalsparternas roller som kundroller, `CONTACT_PERSON` som kontaktroll, och `SIGNATORY` och
  fullmaktsrollerna (`POWER_OF_ATTORNEY_*`) som `IGNORED`, eftersom en avtalspart skickas med alla sina roller ([§11.4])
- Casedata: `APPLICANT` och `FELLOW_APPLICANT` som kundroller och `CONTACT_PERSON` som kontaktroll. Övriga roller i
  `SBK_MEX` klassas utifrån produktionens data.
- party-assets: `OWNER` som kundroll ([§11.3])
- SupportManagement: de roller som stakeholders har i produktionen, per namespace och också den tomma rollen, klassade
  tillsammans med verksamheterna (T5)
- ByggR: rollerna på byggr-integrators vitlista, klassade tillsammans med bygglovsverksamheten (T5) ([§11.7])
- invoice-cache: `DEBTOR` som kundroll ([§11.8])

**Valdes bort:** Att lägga in startvärdena i en Flyway-migrering.

**Skäl:** Migreringarna ska vara oberoende av kommun.

## Beslut 34: Casedata publicerar ärenden, och sekretessärenden som DELETE

Casedata är en publicerare av `ERRAND` med källan `CASE_DATA` ([§11.5]). Ärenden med `confidential = true` publiceras
som `DELETE`.

**Valdes bort:** Att publicera sekretessmarkerade ärenden.

**Skäl:** Beställaren räknar Casedata som ärendekälla. Ett ärende markerat som sekretess ska inte synas för hela
kommunen.

## Beslut 35: Ingen särskild loggning av läsningar av skyddade kunder

Läsningar av skyddade kunder loggas inte särskilt i version 1.

**Valdes bort:** En egen åtkomstlogg.

**Skäl:** Utlämnandet prövas av konsumenten utifrån skyddsnivån ([beslut 27]). Läsningar kräver inte `X-Sent-By`, så
party-overview vet inte vilken användare som läser. Det står som risk i [§13.3].

## Beslut 36: En notering skapas bara med partyId

En notering kan bara skapas med partyId. En tjänst som bara har personnummer hämtar partyId från Party först.

**Valdes bort:** Att skapa en notering direkt med personnummer.

**Skäl:** Beställarens val.

## Beslut 37: Casedata publicerar bara SBK_MEX tills vidare

Casedata publicerar bara namespacet `SBK_MEX` tills dataskyddsombudet har tagit ställning till parkeringstillstånd och
färdtjänst.

**Valdes bort:** Att publicera alla namespaces från början.

**Skäl:** Parkeringstillstånd och färdtjänst kan avslöja hälsorelaterade förhållanden.

## Beslut 38: Egen OpenSearch-container per miljö

party-overview får en egen OpenSearch-container per miljö i väntan på ett riktigt kluster, som SupportManagement har.
Indexnamnet `customer` behöver därför inget miljöprefix. Containern kommer från `opensearch-chart` i tjänstens
deployment-chart och nås på port 9200 i party-overviews namespace. Som SM:s har den ingen inloggning:
säkerhetspluginen är avstängd, den har ingen Route, och nätverkspolicyerna släpper bara in poddar i party-overviews
namespace. Drift når den via OpenShift.

**Valdes bort:**

- Att dela kluster med SupportManagement.
- Säkerhetspluginen påslagen, med inloggningen som sealed secrets.

**Skäl:** Indexet byggs alltid om från databasen, så en enkel container räcker tills klustret finns. Chartet har varken
certifikat för transportlagret eller en intern användare. Plattformens policyer släpper in alla poddar i samma
namespace, och där kör bara party-overview och containern.
Hibernate Search tar användare, lösenord och https i konfigurationen, så tjänsten behöver ingen ändring när ett kluster
med inloggning finns.

## Beslut 39: Vad som är sökbart

Följande om kunden är sökbart: namn, adresser, kontaktuppgifter, kontaktpersonerna på kundens engagemang, ett företags
funktionärer ([beslut 70]) och kontaktpersonerna som lagts till via REST, med deras adresser, företagsprofilen och
arbetsställena, engagemangens referens, titel och kategori, noteringarna och kundens etiketter ([beslut 73]). Det
gäller också en skyddad kund, och träffen har kundens skyddsnivå ([§6.2]).

**Valdes bort:**

- Att bara söka på namn, adress och kontaktuppgifter.
- Att bara göra engagemangens referenser sökbara för en skyddad kund.

**Skäl:** Beställarens krav. Uppgifterna sparas också för skyddade kunder, och skyddsnivån i träffen gör att frontend
kan hantera dem som skyddade ([beslut 27]).

## Beslut 40: Sökindexets relay körs efter commit och var 10:e sekund

Sökindexets relay körs direkt efter varje commit som markerar kunder, och var 10:e sekund som skyddsnät. En ändring blir
sökbar inom någon sekund.

**Valdes bort:** Bara schemalagd körning.

**Skäl:** Med OpenSearch som eget system kan indexeringen inte ingå i databasens transaktion utan att meddelandeflödet
blir beroende av OpenSearch och håller lås medan det väntar. Med körning direkt efter commit blir fördröjningen ändå
kort.

## Beslut 41: Tolkningen av Citizens skyddsflaggor

`classified = "J"` i Citizen tolkas som sekretessmarkering, och `protectedNR = "J"` som skyddad folkbokföring.
`"N"` och inget värde betyder att flaggan inte är satt. Ett annat värde ger `UNKNOWN`, och personen får den högsta
av flaggornas nivåer. Värdena sparas också som Citizen gav dem, i `classified` och `protected_nr` i
`registry_person` ([§5.4]).

**Valdes bort:** Den omvända tolkningen, som api-service-caremanagement har i sin javadoc. Att bara spara den tolkade
nivån. Att allt utom `"J"` betyder att flaggan inte är satt.

**Skäl:** "NR" betyder folkbokföring (jämför fältet `nrDate`), och Citizen-dokumentationen skiljer på sekretessmarkerade
personer och personer med skyddad folkbokföring. Det verifieras mot testpersoner i C3. Med Citizens värden sparade kan
verksamheten avgöra hanteringen själv, också om tolkningen visar sig vara fel. Ett värde som tolkningen inte känner till
kan betyda ett skydd, så personen behandlas som skyddad tills tolkningen har uppdaterats.

## Beslut 42: Kontaktkanalens typ är en fast uppräkning

Kontaktkanalens typ är `EMAIL` eller `PHONE` i meddelandet och i API:et. Varje publicerare mappar sina egna typer och
skickar inte kanaler av andra typer.

**Valdes bort:** Att ta emot källans typ som fritext.

**Skäl:** Telefonsökningen ([§6.2]) och sammanslagningen av kontakter ([§5.3]) kräver en känd typ, och källorna använder
olika värden: fritext i SupportManagement, `CELLPHONE`/`PHONE`/`EMAIL` i Casedata och separata fält i contract.

## Beslut 43: Kommun-id bara där det används

`municipality_id` finns bara på kunden och på tabeller som läses utan att gå via en kund ([§4.2]).

**Valdes bort:** Kommun-id på alla barnrader.

**Skäl:** Ingen fråga på barnraderna använder det, och inget håller värdet i synk med kunden.

## Beslut 44: Objektets id i källan heter objectId

Objektets id i källsystemet heter `objectId` i meddelandet och API:et och `object_id` i tabellerna. Det bildar par med
`objectType`.

**Valdes bort:** `sourceId` och `source_id`.

**Skäl:** `source_id` läses som källans id och ser ut som en FK, t.ex. till `source_object`. Publicerarnas outbox kallar
redan värdet `object_id`.

## Beslut 45: RabbitMQ ingår inte i readiness

RabbitMQ:s health-indikator ingår i `/actuator/health` men inte i `readiness`.

**Valdes bort:** Att ta med `rabbit` i readiness.

**Skäl:** Readiness styr bara REST-trafiken. Läs-API:t fungerar utan brokern och ska inte gå ner när den gör det.

## Beslut 46: Sökfrågan skickas i kroppen

Kundsökningen är `POST …/customers/search` med frågan i kroppen. Etikettförslagen är på samma sätt
`POST …/labels/search` med texten i kroppen ([§5.7]).

**Valdes bort:** `GET` med frågan i URL:en.

**Skäl:** En sökfråga kan innehålla namn, adresser och personnummer, och en etikett kan vara en känslig bedömning av en
person. dept44:s payload-logg sparar hela URL:en, även query-strängen, och en URL kan också hamna i gatewayens loggar.
En kropp loggas bara med de fält som står i allowlisten.

## Beslut 47: Meddelandets id finns bara i den tekniska loggen

Meddelandets `message-id` lagras bara i `technical_log.message_id`. Engagemang, historik, kontakter och
versionsregistret har inget meddelande-id ([§4.2]).

**Valdes bort:** `message_id` och `last_message_id` på varje rad som ett meddelande skriver.

**Skäl:** Den tekniska loggen har redan id:t för varje meddelande och kund, även för inaktuella meddelanden.
Applikationsloggarna maskerar id:t, eftersom det är ett UUID ([§12]). Det är den tekniska loggen som knyter en ändring
till sitt meddelande. Kolumnerna på datatabellerna skulle inte ge någon spårbarhet utöver den.

## Beslut 48: Okänd skyddsstatus när Citizen inte svarar

Ett meddelande som skapar en kund eller skriver en kontaktperson tillämpas även om Citizen eller LegalEntity inte
svarar, svarar 5xx, har en öppen circuit breaker eller saknar en post för personen. Kunden eller kontaktpersonen får då
skyddsstatusen `UNKNOWN`, som ska hanteras som skyddad tills den nattliga kontrollen har fått svar ([§5.4]). När en
notering eller en kontaktperson från REST skapar kunden, och partytypen eller partyId:t inte går att avgöra, blir
svaret i stället 503 ([§7.2]). Skyddsstatus, funktionärerna och deras nummer ger aldrig 503. Vid 401 dead-letteras
meddelandet, eftersom det är ett konfigurationsfel. README, javadoc och OpenAPI-specen beskriver värdet.

En kontaktperson som inte kan kontrolleras alls, för att den saknar id eller för att det inte går att avgöra om ett
företag är en enskild firma, får i stället `UNVERIFIED` ([§5.3]). Den nattliga kontrollen ersätter inte det värdet. Det
ersätts bara när källan skriver om kontaktpersonen. Det räknas inte i sökträffens `hasProtectedContacts` ([§6.2]). En
kontaktperson från REST har ingen källa som skriver om den. Där blir svaret 503 när LegalEntity inte svarar, eller
Citizen inte svarar när en enskild firmas ägare slås upp, och 400 när LegalEntity inte känner partyId:t. Den får
därför `UNVERIFIED` bara när den saknar id eller när en enskild firmas ägare inte finns hos Citizen.

**Valdes bort:**

- Att göra om meddelandet tills Citizen svarar, och att sedan dead-lettera det.
- Att kontaktpersoner som inte kan kontrolleras får `UNKNOWN`.
- Att en kontaktperson från REST får `UNVERIFIED` när LegalEntity inte svarar.

**Skäl:** Med single-active-consumer skulle kön, och därmed alla källor, stå still i cirka 8 minuter per meddelande.
Meddelanden som flyttas tillbaka från dead letter-kön kommer i fel ordning och tappar sina aktiviteter. Uppgifterna
sparas, och `UNKNOWN` visar att de ska hanteras som skyddade tills statusen är känd. Ett eget värde visar att statusen
är okänd, i stället för en skyddsnivå som personen kanske inte har. `UNKNOWN` betyder alltid att den nattliga kontrollen
ersätter värdet. Kontaktpersoner utan id är vanliga. Med `UNKNOWN` för dem skulle `hasProtectedContacts` vara sant för
nästan alla företag och inte skilja ut dem som har skyddade kontaktpersoner. Via REST kan anroparen försöka igen, och
utan en källa skulle `UNVERIFIED` stå kvar för alltid.

## Beslut 49: contract publicerar bara avtalsparter

contract skickar bara stakeholders med minst en partsroll eller rollen `CONTACT_PERSON`, och aldrig stakeholders av
typen `MUNICIPALITY` ([§11.4]). Den som bara skriver under (`SIGNATORY`) eller har fullmakt (`POWER_OF_ATTORNEY_*`)
skickas inte.

**Valdes bort:** Att skicka alla stakeholders, eller att göra `SIGNATORY` och fullmaktsrollerna till kontaktroller.

**Skäl:** Kommunen själv kan vara part, t.ex. som `LESSOR`, och skulle då bli kund med ett engagemang per kontrakt. Den
som bara skriver under eller har fullmakt företräder en part och är inte själv kund. När de inte skickas hålls deras
personuppgifter borta från kön.

## Beslut 50: party-assets publicerar bara asset-typer på en vitlista

party-assets publicerar bara assets vars typ står på en vitlista i dess konfiguration. Parkeringstillstånd för
rörelsehindrade står inte på listan förrän dataskyddsombudet har svarat ([§11.3]).

**Valdes bort:** Att publicera alla asset-typer.

**Skäl:** Ett parkeringstillstånd för rörelsehindrade är en hälsouppgift, och engagemang syns för hela kommunen.
Casedatas parkeringsärenden hålls redan tillbaka ([beslut 37]), och party-assets får inte bli en väg runt det.

## Beslut 51: Namespaces med åtkomstkontroll i SM publiceras inte

Ett namespace i SupportManagement med `accessControl = true` kan inte slå på publiceringen till party-overview
([§11.2]).

**Valdes bort:** Att bara publicera ärenden utan åtkomstetiketter, och bara de fält som får läsas vid begränsad läsrätt.

**Skäl:** I sådana namespaces styr SM läsrätten per ärende med etiketter och trimmar fälten per roll. party-overview
visar engagemang för hela kommunen och kan inte återskapa den kontrollen.

## Beslut 52: Kontaktpersoner kontrolleras mot skyddad identitet

En kontaktperson sparas oavsett skydd och har en egen skyddsnivå med Citizens värden ([§5.3]). Kontaktraden sparar
partyId, källans `protection` och `registry_party_id`, som är personen själv eller, för en enskild firma, ägaren.
Folkbokföringens status lagras en gång per person i `registry_person`, också för kunderna ([beslut 90]), och hålls
aktuell av meddelandeflödet, den nattliga kontrollen och ändringskön. Nivån räknas fram när raden läses: den högsta
av källans `protection`, kundens nivå om kontaktpersonen är kund i kommunen, och personens status. Raderna från
källornas objekt tas bort när personen raderas, också automatiskt. Anger källan fortfarande personen som kontaktperson
kommer raden tillbaka nästa gång objektet ändras i källan. Funktionärernas rader tas bara bort när personen raderas med
`CUSTOMER DELETE` eller via REST ([beslut 70]).

**Valdes bort:**

- Att skyddet bara gäller kunden och inte kontaktpersonen.
- Att inte spara en skyddad kontaktperson.
- Att bara sätta nivån när raden skrivs, utan partyId på raden.
- Att kopiera personens status till varje kontaktrad.
- Att aldrig spara en enskild firma som kontaktperson.
- Att raderna ligger kvar när personen raderas automatiskt som kund.
- Att bara kundens nivå gäller när kontaktpersonen är kund.

**Skäl:** Vägledningen räknar arbetsgivare som en skyddsvärd uppgift, och en kontaktperson visar kopplingen till ett
företag eller en annan person. Uppgifterna får sparas, men nivån ska synas och vara aktuell ([beslut 27]). Utan partyId
på raden skulle varken ett nytt skydd eller en radering enligt GDPR nå personens kontaktrader, och utan ägaren skulle
ägarens skydd inte nå en enskild firmas rader. Med statusen kopierad till varje rad skulle ett äldre svar från Citizen
kunna skriva över ett nyare på alla personens rader, och en ny nivå skulle skriva om och låsa tusentals rader för en
person som är kontaktperson på många ärenden. Med en rad per person räcker en skrivning, och ordningsvakten gäller för
raden. Uppgifter sparas inte längre än de behövs, och källan anger personen igen när objektet ändras. Kundens nivå
räknas med, eftersom den också har källornas skydd för personen, så den högsta nivån gäller.

## Beslut 53: Skyddet från `CUSTOMER`-meddelanden lagras per källa

Varje källas skydd från ett `CUSTOMER`-meddelande lagras i en egen rad i `customer_asserted_protection`, och den
högsta gäller ([§4.3]).

**Valdes bort:** En kolumn på kunden, som det senaste meddelandet skriver över.

**Skäl:** Med en kolumn skulle ett meddelande utan skydd från en källa ta bort skyddet som en annan källa har angett,
och då skulle en skyddad person visas som oskyddad.

## Beslut 54: Enskilda firmor kontrolleras mot folkbokföringen

För en enskild firma, där organisationsnumret är ägarens personnummer, hämtas ägarens skydd från folkbokföringen på
samma sätt som för en privatkund, också i den nattliga kontrollen ([§5.4]). Ett legalId för `ENTERPRISE` får därför
vara ett personnummer med 10 eller 12 siffror, och det slås alltid upp mot LegalEntity ([§3.1]). Ett tiosiffrigt
nummer får det århundrade som gör ägaren yngre än 100 år. Numret sparas aldrig, utan mappas till partyId:t.

**Valdes bort:** Att bara kontrollera privatkunder. Att slå upp numret mot Citizen när det är ett personnummer.

**Skäl:** En enskild firmas namn och adress är ofta ägarens, och en skyddad ägare ska vara utmärkt också via sin firma.
Slogs numret upp mot Citizen skulle firmans engagemang hamna på ägarens privatkund. Hundraårsregeln är Skatteverkets
regel för skiljetecknet i ett tiosiffrigt personnummer.

## Beslut 55: Kommunikation i SM publiceras inte

SupportManagement publicerar bara när ärendet självt ändras. E-post, sms och webbmeddelanden till och från ärendet
publiceras inte ([§11.2]).

**Valdes bort:** Att publicera kommunikationen som aktiviteter i historiken.

**Skäl:** Kundbilden visar ärendet, inte meddelandena som skickas till och från det. Kommunikationen ökar inte ärendets
version, så den kan inte publiceras som en egen ändring.

## Beslut 56: party-overview anropar inte api-service-party

partyId slås upp direkt mot Citizen och LegalEntity, och partytypen avgörs med de anrop som ändå görs mot dem
([§7.1]). party-overview anropar inte api-service-party. Beslutet gäller party-overview. byggr-integrator och
invoice-cache slår upp partyId via api-service-party ([beslut 82], [beslut 108]).

**Valdes bort:** Att slå upp partyId och partytyp via api-service-party.

**Skäl:** api-service-party är ett tunt lager ovanpå Citizen och LegalEntity, och partyId är deras id: Citizens
`personId` för en person och LegalEntitys id för ett företag. Tjänsten anropar redan båda, så Party skulle bara ge ett
beroende till. Med direkta anrop syns fel per element i Citizens batchsvar, som Party gör om till att numret inte finns.
Partytypen avgörs också utan att personnummer hämtas.

## Beslut 57: En kund kan ha flera adresser, och en kontaktperson har en

En kund har noll eller flera adresser i en egen tabell, `customer_address`, var och en med en typ: postadress,
besöksadress, fakturaadress, folkbokföringsadress eller särskild postadress ([§5.2]). En kontaktperson har en adress
på sin kontaktrad, vald efter typ ([§5.3]). Formatet har en lista med adresser per part, och publicerarna skickar alla
adresser som källan har.

**Valdes bort:**

- Adresskolumner på `customer`, som bara rymmer en adress.
- En gemensam adresstabell för kunder och kontaktpersoner, som skulle ha en ägare av två slag och ingen FK med kaskad.
- Alla adresser för en kontaktperson.

**Skäl:** Casedata har flera adresser per part, och contract och LegalEntity skiljer på postadress och besöksadress. En
kontaktperson behöver bara en adress för att gå att nå, och färre adresser är färre personuppgifter.

## Beslut 58: Företagsuppgifter lagras i en egen profil

Uppgifterna om ett företag från LegalEntity, som storleksklass för anställda och omsättning, juridisk form, pågående
konkurs och arbetsställen, lagras i `enterprise_profile`, en rad per företagskund, med typade kolumner. Arbetsställena,
med sina adresser och SNI-koder, och de pågående förfarandena ligger i egna tabeller under profilen ([§5.5]).
Företagets SNI-koder räknas fram ur arbetsställenas när profilen läses, med huvudarbetsställets först. Kodernas sökväg i
SNI lagras i ett eget träd ([beslut 72]).

**Valdes bort:**

- Kolumner direkt på `customer`.
- En JSON-kolumn eller en tabell med nyckel och värde.
- Att spara företagets framräknade SNI-koder.
- Arbetsställets adresser som kolumner på arbetsställets rad.
- Firmateckningen (`fullSignatureDescription`).
- Organisationsnumret.
- Ett tak för antalet arbetsställen.

**Skäl:** Kundraden låses i varje meddelande och ska vara smal, och kolumnerna gäller inte privatkunder. Profilen hämtas
i en egen takt och ersätts som en helhet. Med typade kolumner ser schemakontrollen fälten, och SNI-koderna går att fråga
på. SCB:s företagsnivå är aggregerad från arbetsställena, men LegalEntity ger bara arbetsställenas koder, utan andelar.
Företagets koder följer av arbetsställenas, så att spara dem vore att spara samma uppgift två gånger. Arbetsställets
adresser har samma form som kundens och kontaktpersonens. Firmateckningen är fritext med namn och personnummer, och
funktionärerna sparas i stället som kontaktpersoner ([beslut 70]). Kunden identifieras med partyId:t, och ett
organisationsnummer mappas alltid till det ([beslut 54]). Ett tak skulle ge en lista som inte stämmer med antalet
arbetsställen, utan att det syns. Ett företag med hundratals arbetsställen skrivs om bara när profilen har ändrats, och
då i JDBC-batchar ([§13.3]).

## Beslut 59: Ändringskön uppdaterar företagsprofilen och kontrollerar personers skydd

party-overview lyssnar på en kö med ändringar av alla företag och personer. För ett meddelande om ett företag som är
kund hämtar party-overview företaget från LegalEntity och skriver profilen. Den senaste hämtningen vinner. Ett
meddelande om en person som är kund, äger en enskild firma som är kund eller är kontaktperson startar kontrollen av
skyddad identitet direkt ([§5.5]). Övriga meddelanden kastas.

Så länge ändringskön inte är konfigurerad hämtar den nattliga kontrollen i stället om varje profil en gång per
`protection.profile-refresh-interval` (förval `P30D`), den natt som kundens id avgör ([§5.4]). När kön är konfigurerad
görs det inte.

**Valdes bort:**

- Att läsa profilen ur meddelandet.
- Att hämta alla profiler med ett schemalagt jobb.
- Att bara låta den nattliga kontrollen fånga ändrat skydd för personer.
- Att inte hämta om profilerna innan kön finns.
- Att hämta om de profiler som är äldre än en högsta ålder.

**Skäl:** När LegalEntitys och Citizens svar avgör spelar meddelandenas ordning och dubbletter ingen roll, och
party-overview behöver bara partyId:t, partens typ och vad som har hänt. Ett schemalagt jobb skulle anropa LegalEntity
för varje företag, också de som inte har ändrats, och ändå visa en ändring först efter nästa körning. Ett nytt skydd
slår igenom inom minuter i stället för nästa natt. Utan kön skulle en profil aldrig hämtas igen, och funktionärer som
har lämnat företaget skulle ligga kvar som kontaktpersoner utan tidsgräns. Efter en grundladdning har nästan alla
profiler hämtats samma dag, så en högsta ålder skulle hämta om alla samma natt. Med en natt per kund, spridd på det
slumpmässiga id:t, hämtas ungefär en trettiondel av företagen varje natt.

## Beslut 60: Den tekniska loggen gallras efter en lagringstid

Rader i den tekniska loggen som är äldre än `technical-log.retention` raderas av ett schemalagt jobb varje natt
([§8.2]). Förvalet är fem år. Lagringstiden bestäms med arkivfunktionen och dataskyddsombudet ([§13.1]).

**Valdes bort:** Att loggen bara raderas manuellt.

**Skäl:** GDPR:s krav på lagringsbegränsning. Loggen innehåller partyId och vem som gjorde vad, och den behövs för
spårbarhet en längre tid men inte för alltid.

## Beslut 61: Noteringar ändras med optimistisk låsning

En notering har en version, som API:t returnerar som `ETag`. `PATCH` och `DELETE` kräver `If-Match` med den versionen
([§6.1]). `POST` har ingen idempotensnyckel.

**Valdes bort:**

- Att den som sparar sist vinner.
- En `Idempotency-Key` på `POST`.

**Skäl:** Utan versionen skriver den som sparar sist över en annans ändring utan att någon märker det. `If-Match` med
`ETag` är HTTP:s standard för det (RFC 9110). En notering som skapas två gånger syns och kan raderas, så en
idempotensnyckel är inte värd sin komplexitet.

## Beslut 62: Meddelandeformaten följer CloudEvents

Det gemensamma formatet (F1) och ändringskön (F2) följer CloudEvents, med AMQP-bindningen: `id` är meddelandets id,
`source` källan, `type` vad som har hänt, `time` när det hände och `subject` objektets eller partens id ([§3.1],
[§5.5]).

**Valdes bort:** Egna fältnamn för kuvertet.

**Skäl:** CloudEvents är branschstandarden för händelsekuvert, och AsyncAPI och de flesta verktyg stödjer den.

## Beslut 63: Primärnycklar är slumpmässiga UUID

Primärnycklarna är UUID version 4 från `@UuidGenerator`, som i organisationens andra tjänster ([§4.2]).

**Valdes bort:** Tidsordnade UUID (version 7).

**Skäl:** Tidsordnade nycklar ger InnoDB färre siddelningar, men volymerna är måttliga, och samma konvention som i
övriga tjänster gör förvaltningen enklare.

## Beslut 64: Den nattliga kontrollen väntar efter 404 från LegalEntity

När LegalEntity svarar 404 för en kund i den nattliga kontrollen anropas LegalEntity inte för kunden igen förrän den
natt då `protection.legal-entity-not-found-backoff` har gått, räknat i nätter från natten för 404:an, med förvalet en
vecka ([§5.4]). Kontrollen mot Citizen påverkas inte.

**Valdes bort:**

- Att anropa LegalEntity varje natt.
- Att aldrig anropa LegalEntity igen för kunden.

**Skäl:** Ett företag som LegalEntity inte känner skulle annars slås upp varje natt så länge kunden finns. Svarar
LegalEntity senare med företaget får kunden sin status och profil utan manuell åtgärd. Ett tillfälligt fel ger inte
404 och ger därför inget uppehåll.

## Beslut 65: Verksamheter lägger till egna kontaktpersoner via REST

Kontaktpersoner kan läggas till, ändras och raderas på en kund via REST ([§5.3], [§6.1]). Tillsammans med ett företags
funktionärer från LegalEntity är det kundens enda kontaktpersoner, eftersom kontaktpersonerna från källorna bara hör
till sitt objekt ([beslut 15], [beslut 70]). Namespace är valfritt och anges i kroppen, och en kontaktperson utan
namespace är global. Kundens kontaktpersoner från REST hämtas alla, eller filtrerade på ett eller flera namespaces, som
i [beslut 7]. Kontaktpersonerna lagras i `contact` med `source = REST`, bland kontaktpersonerna från källorna, och
ändras med optimistisk låsning, som en notering ([beslut 61]). Skyddsnivån räknas fram som för kontaktpersoner från
källorna ([beslut 52]). Finns kunden inte skapas den, som av en notering ([beslut 6]). En kund som har sådana
kontaktpersoner raderas inte automatiskt. En persons kontaktpersoner från REST hos andra kunder raderas bara när
personen raderas med `CUSTOMER DELETE` eller via REST, inte vid en automatisk radering, eftersom ingen källa kan skapa
dem igen ([§3.6]).

**Valdes bort:**

- Att kontaktpersoner bara kommer från källornas objekt.
- En egen tabell för kontaktpersonerna från REST, med en egen kanaltabell.
- Att namespace krävs.
- Att en kontaktperson aldrig kan vara global.

**Skäl:** Verksamheterna behöver kontaktpersoner som inget källsystem känner till, och varje verksamhet ska kunna ha
sina egna. Alla kontaktpersoner hör inte till en verksamhet, och den som läser ska kunna se alla eller välja
namespaces. En kontaktperson från REST har samma uppgifter som en från en källa och följer samma regler för skydd,
sökning och radering. I samma tabell räcker en kanaltabell, en fråga för kundens kontaktpersoner och en kontroll av
`registry_person`. Källan skiljer raderna åt. Meddelandena och LegalEntity ersätter bara ett engagemangs eller sin
egen källas rader, och en automatisk radering av en person lämnar raderna med `source = REST` orörda, som
funktionärernas.

## Beslut 66: Köernas inställningar sätts med policyer

Dead-lettering, `delivery-limit`, `dead-letter-strategy`, `overflow`, `max-length` och `max-length-bytes` sätts med en
policy per kö i rabbitmq-topology-repot ([beslut 112]). Bara kötypen och `x-single-active-consumer` är kö-argument
([§3.2]).

**Valdes bort:** Att sätta alla inställningar som kö-argument när kön skapas.

**Skäl:** En befintlig kö kan inte få nya eller ändrade argument utan att skapas om, och en kö som skapas om måste
först tömmas. En policy kan läggas till och ändras på en befintlig kö. Kötypen och single-active-consumer går inte att
sätta med en policy.

## Beslut 67: Utkast publiceras inte i party-assets och contract

En asset eller ett kontrakt med status `DRAFT` publiceras som `DELETE`, som andra objekt som inte ska synas
([§11.1]). När objektet lämnar `DRAFT` har versionen ökat, och det publiceras som `UPDATE`.

**Valdes bort:** Att publicera utkast som vanliga objekt.

**Skäl:** Ett utkast är inget engagemang än, som i SupportManagement ([beslut 26]). party-assets håller också utkast
utanför sin vanliga lista över assets (`GET /{municipalityId}/assets`).

## Beslut 68: Lyssnarna använder direct-containern

party-overviews lyssnare använder Spring AMQP:s direct-container med `missing-queues-fatal: false` ([§12]), i stället
för dept44:s förval, simple-containern. Saknas en kö eller AMQP-användaren försöker containern igen tills de finns.
`DeadLetterHealthIndicator` kontrollerar köerna och larmar under tiden ([§12.1]).

**Valdes bort:** Simple-containern. När den saknar sin kö eller sin användare stoppas den för gott, och dept44-startern
markerar då liveness som `BROKEN`, så att podden startas om.

**Skäl:** En omstart tar ner REST-API:t också, och tjänsten startar om i en loop tills kön eller användaren finns. En
felkonfigurerad kö ska larma, inte ta ner kundvyn för hela kommunen. Startern kör varje direct-konsument i en egen
virtuell tråd, så källornas kö och ändringskön väntar inte på varandra.

## Beslut 69: Den nattliga kontrollen raderar kunder utan innehåll

Den nattliga kontrollen raderar de kunder som inte har något kvar: varken engagemang, noteringar, kontaktpersoner från
REST eller `CUSTOMER`-data ([§3.6], [§5.4]). En sådan kund uppstår när en person raderas med `CUSTOMER DELETE` eller
via REST, och kunden därmed förlorar sin sista kontaktperson från REST ([beslut 65]). Raderingen är automatisk, som i
[beslut 14], och loggas med kanalen `SCHEDULER`.

**Valdes bort:**

- Att radera kunden direkt, i samma transaktion som personen.
- Att låta kunden ligga kvar.

**Skäl:** Personen kan vara kontaktperson hos många kunder. En direkt radering skulle låsa och kontrollera dem alla i
personens transaktion, med fler lås och större risk för deadlock. En kund som ligger kvar är sökbar med namn och
adress utan att ha något i kommunen, och ingenting skulle någonsin radera den. Kontrollen fångar också en kund som har
blivit tom på något annat sätt.

## Beslut 70: Ett företags funktionärer blir kontaktpersoner

När ett företags profil skrivs blir varje funktionär, t.ex. styrelseledamöter, firmatecknare och revisorer, en
kontaktperson på företagskunden, med namn och funktion ([§5.5]). Funktionärerna hämtas med LegalEntitys
engagemangsanrop, `GET /{municipalityId}/engagements/organization/{organizationNumber}`, som ger en post per funktionär
med namn, nummer och funktioner ([§7.2]). Anropet görs inte för en enskild firma. Funktionärens personnummer, eller
organisationsnummer för t.ex. ett revisionsbolag, slås upp till partyId och sparas aldrig. Skyddet kontrolleras som för
andra kontaktpersoner ([beslut 52]). Funktionärerna ersätts som helhet med profilen och är globala. En funktionärs rad
tas bara bort när personen raderas med `CUSTOMER DELETE` eller via REST, som en kontaktperson från REST.

**Valdes bort:**

- Att inte spara funktionärerna.
- Att visa kontaktpersonerna från kundens objekt på kunden ([beslut 22]).
- Att ta bort en funktionärs rad också när personen raderas automatiskt.
- Att läsa funktionärerna ur `officers` i LegalEntitys svar för företaget.

**Skäl:** Kundens kontaktpersoner ska vara de som företräder kunden, inte alla som förekommer i dess ärenden.
Funktionärerna företräder företaget enligt Bolagsverket och hålls aktuella med profilen. Numret behövs bara för
uppslaget av partyId, och med partyId fungerar skyddet och raderingen av en person som för andra kontaktpersoner.
Profilen skrivs bara om när den har ändrats, så en rad som togs bort automatiskt skulle inte komma tillbaka. `officers`
är en fritextsträng med namn, utan nummer och funktion, så den räcker inte för uppslaget. Engagemangsanropet kostar ett
anrop till per profil. En enskild firma företräds av ägaren, som redan är firmans `registry_party_id` ([beslut 54]).

## Beslut 71: Kontaktinställningarna sparas för alla med partyId

ContactSettings publicerar sina kontaktinställningar som objekttypen `CONTACT_SETTING`, med outbox och grundladdning som
de andra publicerarna ([§11.6]). party-overview sparar varje inställning som har ett partyId i `contact_setting`, också
för personer som inte är kunder. När personen är kund visas inställningens kanaler bland kundens kontaktuppgifter och
är sökbara ([§5.6]). En inställning skapar ingen kund och håller ingen kund kvar.

**Valdes bort:**

- Att läsa ContactSettings när kunden visas.
- Att bara spara inställningen när personen är kund, och hämta den från ContactSettings när kunden skapas.
- Att en inställning skapar en kund.

**Skäl:** Kontaktuppgifterna ska vara sökbara, och ändringar ska nå party-overview utan att varje läsning anropar
ContactSettings. Den som har en inställning med partyId har en koppling till kommunen, så uppgifterna får sparas också
innan personen är kund. Då behövs varken ett anrop när kunden skapas eller en nattlig hämtning, och inställningen syns
direkt när personen blir kund. En inställning är inget engagemang och gör ingen till kund.

## Beslut 72: SNI-kodernas sökväg kommer från LegalEntity och lagras som ett träd

Varje SNI-kod visas med sin sökväg i SNI, från avdelningen till koden själv, med alla fem nivåerna ([§5.5]). LegalEntity
ger sökvägen (F3, [§13.1]). party-overview sparar den som ett träd i `sni_classification`, med en nod per kod och en
pekare till föräldern ([§4.3]). Arbetsställets kod pekar på sin nod med koden, utan FK, och sökvägen slås upp när
profilen läses.

**Valdes bort:**

- SCB:s struktur för SNI, inläst i party-overview med Flyway.
- Sökvägen sparad på varje kodrad under arbetsstället.
- En FK från arbetsställets kod till trädet.
- Bara avdelning, huvudgrupp och koden.

**Skäl:** LegalEntity ger redan kodernas namn. Ger den också sökvägen behöver ingen klassifikation underhållas i
party-overview, inte heller när SNI byter version. Sökvägen hör till koden och inte till arbetsstället. I ett träd
lagras den en gång, en ändrad nod gäller direkt för alla kunder, och koderna går att gruppera i SQL på varje nivå. På
varje kodrad skulle samma sökväg upprepas för tusentals arbetsställen, och en ändring skulle bara nå de profiler som
skrivs om. Med en FK skulle varje kod behöva en nod innan dess sökväg är känd, och en kod som inte följer SNI:s form
skulle inte gå att spara. Med alla fem nivåerna väljer konsumenten vilka den visar.

## Beslut 73: Etiketter finns i en katalog som kunden pekar på

Verksamheterna sätter etiketter på kunder, som etiketter i Jira ([§5.7]). Etiketterna finns i `label`, en katalog per
kommun med valfritt namespace, och kunden pekar på sina etiketter i `customer_label` ([§4.3]). Båda FK:erna i
`customer_label` har `on delete cascade`, så referenserna raderas med kunden och med etiketten, både via Hibernate och
direkt i databasen. Namnet är unikt per kommun och namespace utan hänsyn till stora och små bokstäver, och ett `POST`
med ett namn som redan finns svarar 303 See Other till den befintliga etiketten ([beslut 99]). En etikett läggs på
kunden med `PUT` på kundens etikett. Det går inte att byta namn på en etikett. Namnet har högst
64 tecken, och en kund har högst 50 etiketter. Etiketter skapar ingen kund och håller ingen kund kvar ([§3.6]). Namnen
är sökbara i fritext ([§6.2]).

**Valdes bort:**

- Etikettens namn sparat direkt på kunden, utan katalog.
- `@ManyToMany` från kunden till etiketterna.
- En vanlig unik nyckel på `(municipality_id, namespace, name)`.
- 409 när etiketten redan finns.
- 200 med den befintliga etiketten.
- Att etiketter skapar kunden och håller den kvar, som noteringar.
- Namnbyte.

**Skäl:** Med en katalog får användaren förslag på de etiketter som redan finns, och en etikett raderas på ett ställe.
Utan katalog skulle samma etikett stavas på flera sätt, och en radering skulle behöva hitta och ändra varje kund. Med
`@ManyToMany` skulle Hibernate äga kopplingstabellen och kunden få en kollektion, vilket [§4.2] inte tillåter. MariaDB
räknar varje null som ett eget värde i en unik nyckel, så en vanlig nyckel skulle släppa igenom samma globala etikett
flera gånger. Två användare som skapar samma etikett samtidigt ska få samma, och då är den befintliga ett bättre svar
än ett fel. 303 är HTTP:s svar när ett `POST` motsvarar en resurs som redan finns (RFC 9110, avsnitt 9.3.3), och en
klient som följer omdirigeringen får etiketten med `GET`. En etikett beskriver kunden men är inget innehåll i sig, så
en kund som inget annat har raderas som andra. Ett namnbyte skulle ändra etiketten hos alla kunder i alla
namespaces, och det behövs inte i den första versionen.

## Beslut 74: En radering publiceras alltid

Publiceraren skriver en outbox-rad med version för varje radering, också i ett namespace utan opt-in och för en
asset-typ som inte står på vitlistan ([§11.1]). Är objektet borta när relayn körs, och saknar alla väntande rader
version, tar relayn bort raderna utan att publicera.
byggr-integrator skriver raden utan version, eftersom tombstonen i dess kopia bär den ([beslut 87]).

**Valdes bort:** Att bara publicera raderingar av objekt som ska synas.

**Skäl:** Objektet kan ha publicerats innan opt-in stängdes av eller typen togs bort från vitlistan, och
grundladdningen hittar det inte när det är raderat. Engagemanget skulle då ligga kvar i party-overview för alltid. En
tombstone för ett objekt som aldrig har publicerats är ofarlig och innehåller inga personuppgifter ([§3.4]). Eftersom
varje radering skriver en rad med version, har objektets `DELETE` redan publicerats när ingen väntande rad har version.

## Beslut 75: Engagemangets roller lagras i en egen tabell

Kundens roller i ett objekt lagras i `engagement_role`, en rad per engagemang och roll ([§4.3]). Engagemanget har
ingen kollektion, och rollerna ersätts med en bulk-delete när engagemangsraden skrivs ([§4.2]). Formatet sätter ingen
gräns för antalet roller och ställer inga krav på en rollkod utöver längden, högst 64 tecken ([§3.1]).

**Valdes bort:**

- Rollerna sorterade och kommaseparerade i en `varchar(1024)` på `engagement`, med en `AttributeConverter`.
- Samma kolumn, med högst 15 roller per part och inga kommatecken i en rollkod.
- En `@ElementCollection` på engagemanget, som `contact_channel` på `contact`.

**Skäl:** En rollkod med kommatecken skulle läsas tillbaka som två roller, och 16 roller på 64 tecken får inte plats i
1 024 tecken. Ett tak per part räcker inte, eftersom rollerna slås ihop när kunden förekommer flera gånger i
meddelandet ([§3.5]). Gränserna skulle dessutom dead-lettera meddelanden som är riktiga i källan, bara för att
kolumnen är för smal. I en egen tabell får varje roll plats. En kontaktrads kanaler skrivs bara när raden skapas, men
rollerna ändras på ett befintligt engagemang. De ska då ersättas som de andra barnraderna i [§4.2], med en
bulk-delete, och inte av Hibernate via en kollektion.

## Beslut 76: Meddelandeformatet definieras i ett AsyncAPI-dokument

Det gemensamma formatet (F1) definieras i AsyncAPI-dokumentet `src/main/resources/api/party-overview-messages.yaml` i
party-overview ([§3.1]). party-overview och publicerarna genererar sina modeller från dokumentet med ZenWave SDK, med
samma inställningar, och party-overview publicerar det på `/api-docs/asyncapi.yaml`. De regler som de genererade
klasserna saknar läggs till med Hibernate Validators programmatiska mappning, och reglerna som beror på ett annat fält
med `@ValidObjectMessage` ([§9]). Formatet har en egen version, `info.version` i dokumentet, skild från tjänstens
version. Publicerarna exponerar inget eget AsyncAPI-dokument ([§11.1]).

**Valdes bort:**

- Records i party-overview, med bean validation på varje fält, som AsyncAPI-dokumentet byggs från.
- Springwolf, som bygger dokumentet från lyssnarna.
- Att formatet har tjänstens version.
- Att varje publicerare exponerar ett eget AsyncAPI-dokument.

**Skäl:** Med records måste dokumentet byggas för hand bredvid klasserna, och formatet fanns då på två ställen. Med ett
dokument läser party-overview och publicerarna samma fil, och reglerna som records bar läggs på de genererade klasserna
i stället. Springwolf 2.9.0 bygger på Jackson 2, dokumenterar inte stöd för lyssnare som registreras programmatiskt,
som de i [§9], och gör kanaler av köer i stället för av routing keys. Med tjänstens version skulle en ändring i
REST-API:t se ut som en ändring av formatet för publicerarna. Konsumenten äger kontraktet. Ett dokument hos varje
publicerare vore formatet på ett ställe till, och dokumentet beskriver party-overviews mottagande operationer, inte
det publiceraren skickar.

## Beslut 77: Alla tabeller har tidsstämplar för gallring

Varje tabell i party-overview har `created`, och de tabeller vars rader ändras har också `modified`, så att kandidater
för gallring kan väljas ut när reglerna för gallringen finns ([§4.2], [§13.1]). Undantagen är kanaltabellerna
`contact_channel` och `contact_setting_channel` och ramverkens `shedlock` och `flyway_schema_history`.

- `created` är när party-overview skrev raden, och `modified` när party-overview senast ändrade den. `modified` är
  null tills raden ändras. Källornas egna tider står i `source_created` och `source_modified`, där de finns.
- En tabell vars rader skrivs en gång, eller ersätts som helhet, har bara `created`. En rad som ersätts får en ny
  `created`.
- Tidsstämplarna gäller raden själv. Kundens `modified` säger inte när kundens engagemang eller noteringar ändrades
  senast.
- I `search_index_queue` är `created` tiden för den första markeringen ([§6.2]).
- Inga index läggs till för gallringen. Gallringen lägger till de index som dess frågor behöver.

**Valdes bort:**

- `modified` också i tabeller vars rader aldrig ändras.
- Att sätta `modified` redan när raden skapas.
- Tidsstämplar också i kanaltabellerna.
- Index för gallringen redan nu.

**Skäl:** Med `created` i alla tabeller kan gallringen välja rader på ålder utan att schemat ändras. Den väljer på
`modified`, och på `created` där `modified` är null eller saknas. I en tabell vars rader aldrig ändras skulle `modified`
alltid vara null och inte användas. Ett null i `modified` visar att raden aldrig har ändrats. En kanal gallras aldrig
för sig, utan raderas med sin förälder, som har tidsstämplarna. Kanalerna är element i en `Set`, och Hibernate bygger
kollektionstabellens primärnyckel av elementets kolumner, så en tidsstämpel i elementet skulle ändra nyckeln. Ett index
kostar vid varje skrivning, och gallringens frågor är inte kända än.

## Beslut 78: En notering har inga deltagare

En notering har ämne, text och namespace, och vem som skapade och ändrade den, men ingen lista med deltagare ([§6.1]).

**Valdes bort:** En lista med deltagare, angivna med typ och värde.

**Skäl:** En notering i party-overview hör till en kund, och ingen använder deltagarna där. Deltagare behövs i
SupportManagements noteringar, som hör till ett ärende.

## Beslut 79: Noteringarnas bilagor lagras i databasen

En notering kan ha bilagor. Filerna lagras i MariaDB, med metadatan i `note_attachment` och innehållet i
`note_attachment_data` ([§4.3]). En fil är högst 50 MB, och en notering har högst tio bilagor. Alla filtyper tas emot,
och en bilaga lämnas bara ut som nedladdning ([§6.1]). En bilaga ändras aldrig, utan läggs till och raderas. Det ändrar
varken noteringens version eller dess `modified`.

**Valdes bort:**

- Extern objektlagring, t.ex. S3.
- En gräns på 10 MB per fil, under MariaDB:s förval för `max_allowed_packet`.
- En lista med tillåtna filtyper.
- Att en ny eller raderad bilaga ger noteringen en ny version och kräver `If-Match`.

**Skäl:** I databasen raderas filerna med noteringen och kunden av samma kaskad som allt annat, också vid en radering
direkt i databasen ([§2]), och ingen ny infrastruktur behövs. SupportManagement lagrar bilagor på samma sätt och har
samma gräns på 50 MB. Gränsen kräver att `max_allowed_packet` höjs och att minnet för filerna begränsas ([§12]). En
lista med filtyper kräver en kontroll av innehållet med ett nytt beroende, och en fil som bara lämnas ut som nedladdning
visas inte direkt i webbläsaren. Två handläggare som lägger till var sin bilaga krockar inte med varandra eller med en
ändring av texten, så en bilaga behöver ingen version.

## Beslut 80: Lyssnaren kontrollerar inte routing key

Lyssnaren kontrollerar att `cloudEvents:type` stämmer med `objectType` och `operation` i kroppen, men inte meddelandets
routing key ([§3.1]). Publiceraren skickar ändå routing key enligt [§3.1].

**Valdes bort:**

- Att också kontrollera att routing key stämmer med kroppen.
- Att läsa den ursprungliga routing key ur headern `x-death`.

**Skäl:** Ett meddelande i en dead letter-kö flyttas tillbaka till kön med RabbitMQ Management eller en shovel
([§12.1]). Det publiceras då på default exchange med könamnet som routing key, och en kontroll av routing key skulle
dead-lettera det igen. `cloudEvents:type` följer med meddelandet och kontrollerar publiceraren lika bra, så `x-death`
vore en kontroll till av samma sak.

## Beslut 81: byggr-integrator publicerar ByggR:s ärenden

ByggR:s ärenden blir engagemang med källan `BYGGR` ([§11.7]). ByggR har inga händelser och kan inte publicera själv.
byggr-integrator, som redan anropar ByggR, hämtar ändrade ärenden med `GetUpdatedArenden`, som förval var 15:e minut.
Den sparar en egen kopia av varje ärende den publicerar och publicerar när kopians hash ändras. Kopian har partyId,
partstyp, roller, namn, adresser och kontaktuppgifter för intressenterna, men aldrig personnummer eller
organisationsnummer.

**Valdes bort:**

- Att bara skicka partyId, partstyp och roller för intressenterna.

**Skäl:** Publicerarna skickar alla adresser som källan har ([beslut 57]), och kontaktpersoner och ombud saknar ofta
nummer. Utan namn och kanaler blir de inga kontaktpersoner ([§5.3]).

## Beslut 82: byggr-integrator slår upp partyId via api-service-party

byggr-integrator slår upp intressenternas partyId i api-service-party innan den sparar ärendet och skickar aldrig
legalId ([§11.7]). [beslut 56] gäller fortfarande party-overview.

- Personer slås upp i ett anrop per batch från ByggR, med numren i kroppen. Ett nummer som saknas i svaret finns inte.
- Företag, också enskilda firmor, slås upp ett i taget med numret i URL:en. 404 och 400 betyder att numret inte finns.
- En intressent vars nummer inte finns skickas utan id. Varje annat fel från Party, t.ex. 401 eller 5xx, stoppar
  körningen.

**Valdes bort:**

- Att skicka legalId och låta party-overview slå upp partyId ([beslut 16]).
- Att slå upp partyId direkt i Citizen och LegalEntity, som party-overview gör.
- Att slå upp en person som Party inte hittar en gång till som företag.

**Skäl:** Med legalId skulle personnummer gå över kön, ligga kvar i dead letter-köerna och finnas i integratorns kopia,
som skulle behöva dem för att kunna publicera om. Av skälen i [beslut 56] gäller bara ett för integratorn: med direkta
anrop syns Citizens fel för ett enskilt nummer i batchsvaret, och hanteringen kan ändras om C3 visar att sådana fel är
tillfälliga. Genom Party ser felet ut som att numret inte finns. Följden står i [§13.3], och visar C3 att Citizen ger
tillfälliga fel per nummer tas beslutet upp igen. Integratorn har ingen integration till Citizen eller LegalEntity, så
Party är en ny integration i stället för två. ByggR anger själv vilka intressenter som är företag (`arForetag`), så ett
andra uppslag skulle bara skicka fler personnummer i URL:er. En 400 på uppslaget av ett företag kommer av numret och
skulle annars stoppa varje körning i samma tidsfönster. Party svarar 404 när LegalEntity inte känner till numret, men
gör LegalEntitys 400 till 502, så integratorn skickar bara nummer med rätt format och kontrollsiffra. Att en enskild
firmas nummer, som är ägarens personnummer, syns i Party:s och gatewayens loggar är godtaget.

## Beslut 83: byggr-integrator skickar bara intressenter med roller på en vitlista

byggr-integrator skickar bara intressenter som har en roll på en vitlista i dess konfiguration, och bara med de
rollerna ([§11.7]). ByggR:s rollkoder kommer från `GetRoller`:

- **Startlistan:** `SOK` (sökande), `MSOK` (medsökande), `BH` (byggherre), `KPER` (kontaktperson) och `OMB` (ombud).
- **Verksamheten avgör i T5:** ägare, nyttjare, betalare, föreningar och yrkesroller: `FAG`, `FAFÖ`, `BÄG`, `TOMIN`,
  `AREN`, `BRU`, `VERK`, `BETA`, `SAMF`, `VÄGF`, `ORDB`, `ORDF`, `KOA`, `KAE`, `KAK`, `KAN`, `ENTR`, `FSÖK` och
  `FDFAG`.
- **Dataskyddsombudet avgör:** `ANM` (anmälare) ([§13.1]).
- **Skickas aldrig:** grannar och sakägare (`GRAN`, `SAKVAN`), anonyma, egeninitierade och interna anmälare (`AANM`,
  `ANEGI`, `ANMINT`), kommunens byggnadsinspektör, stadsarkitekt och mark (`BIR`, `ARK`, `FAGK`) och remissinstanser,
  kungörelser och annonser (`REMIN`, `KUDI`, `ANNO`).

Verksamhetens och dataskyddsombudets svar ändrar bara listan. Varje körning loggar på INFO vilka rollkoder och
ärendetyper den har hoppat över och hur många gånger. En ny eller ändrad kod i ByggR larmar inte, vilket avviker från
[beslut 15].

**Valdes bort:**

- Att skicka alla intressenter och låta party-overview klassa dem.
- Att skicka alla utom en lista med roller som aldrig ska skickas.
- Ett larm i integratorn för en kod som inte står på någon lista.

**Skäl:** Varje intressent som skickas kostar ett uppslag i Party, och dess namn och adress hamnar i integratorns kopia
och på kön. Grannar och sakägare kan vara många, och ärendet gäller någon annan. Med en vitlista kommer ingen ny roll
med av misstag. Med en lista över roller som aldrig skickas skulle en ny roll skickas innan någon har tagit ställning
till den. ByggR:s koder ändras nästan aldrig, så ett larm vore logik för något som inte händer. Saknas en kod läggs den
till, och en sync över perioden fyller i det som missades ([§11.7]).

## Beslut 84: byggr-integrator publicerar bara ärendetyper på en vitlista

byggr-integrator publicerar bara ärenden vars `arendetyp` står på en vitlista i dess konfiguration ([§11.7]). Listan
har typens kod och svenska namn, och namnet blir titel när ärendet saknar `beskrivning`. Startlistan är `BL`, `RL`,
`MARK`, `FÖRF`, `ATTANM`, `ANM`, `TIDS` och `DI`. Ärendetypen `ANM` är Anmälan och har inget med rollen `ANM` att göra.

- Ett pågående eller avslutat ärende av en annan typ sparas inte och slås inte upp, utom när det redan finns i kopian.
  Då blir det en tombstone och publiceras som `DELETE`.
- Ett gallrat eller makulerat ärende publiceras som `DELETE` oavsett typ, också när det inte finns i kopian
  ([beslut 74], [beslut 87]).

**Valdes bort:** Att publicera alla ärendetyper.

**Skäl:** Dataskyddsombudet har inte svarat om vilka ärendetyper som får synas för hela kommunen ([§13.1]). Med en
vitlista ändrar svaret bara konfigurationen, som för party-assets asset-typer ([beslut 50]). Ett ärende som inte
publiceras ska inte heller ge personuppgifter i kopian. Ett ärende i kopian som byter typ måste ändå få sin `DELETE`,
annars ligger engagemanget kvar i party-overview.

## Beslut 85: ByggR publicerar med namespacet SBK_BUILDING_PERMIT

byggr-integrator sätter namespacet `SBK_BUILDING_PERMIT` från sin konfiguration på varje meddelande ([§11.7]).
[beslut 23] gäller fortfarande bara contract och party-assets.

**Valdes bort:** Att publicera utan namespace, som contract och party-assets.

**Skäl:** Allt i ByggR hör till en verksamhet. Engagemangen, kontaktuppgifterna och kontaktpersonerna från ByggR syns
utan filter och med verksamhetens namespace, men inte när en annan verksamhet filtrerar på sitt ([§5.1]). Namespace är
ett filter och ingen behörighet.

## Beslut 86: ByggR:s sourceModified är ärendets datum

`sourceModified` är det senaste av ärendets `uppdateradDatum`, `slutDatum` och `ankomstDatum`, som midnatt svensk tid,
t.ex. `2026-05-14T00:00:00+02:00` ([§11.7]). Ett datum i framtiden används som det är. Aktiviteternas `occurredAt` får
samma värde, och datumet ingår i kopians hash.

**Valdes bort:** Tiden då byggr-integrator upptäckte ändringen.

**Skäl:** Samma data i ByggR ger samma värde i det schemalagda jobbet, i en sync och vid republish, så en felaktig regel
rättas med en ny sync. Ett jobb som har stått still stämplar inte gamla ändringar som nya, och ByggR:s namn och
adresser vinner då inte över nyare uppgifter från andra källor ([§5.2]). Flyttar ByggR datumet har ärendet ändrats,
också när ändringen inte syns i meddelandet, och då flyttas ärendet upp i kundvyn. Ett datum i framtiden kan ha ett skäl
i ByggR, och integratorn rättar inte källan. Priset är att ByggR bara anger dagen ([§13.3]).

## Beslut 87: byggr-integrators outbox avviker från §11.1

byggr-integrator har en outbox och en relay enligt [§11.1], med fem avvikelser ([§11.7]):

- `version` är epoch-millisekunder när ändringen sparas, alltid högre än den sparade.
- Integratorn skriver ärendet och outbox-raden i samma transaktion i sin servicekod.
- Relayn körs bara schemalagt, varje minut ([beslut 20]).
- Outboxen har ingen kolumn `version`. Ett ärende i kopian raderas aldrig. Är det gallrat eller makulerat, eller har
  dess typ tagits bort från vitlistan, blir det en tombstone med sin version och utan parter. Ett gallrat eller
  makulerat ärende som inte finns i kopian sparas också som en tombstone. Relayn bygger `DELETE` från tombstonen, och
  det uppfyller [beslut 74].
- Meddelandet har ingen `performedBy`.

**Valdes bort:**

- JPA:s `@Version` som version.
- En `BEFORE_COMMIT`-lyssnare som skriver outbox-raden.
- En relay som också körs direkt efter commit.
- En kolumn `version` i outboxen.
- `performedBy` med typen `SYSTEM`.
- Att bara publicera `DELETE` för ett gallrat eller makulerat ärende som finns i kopian.

**Skäl:** Kopian kan byggas om med en sync från ByggR eller återställas från en backup. En räknare börjar då under den
version som party-overview har, och party-overview ignorerar varje ändring som inaktuell ([§3.4]).
Epoch-millisekunder är alltid högre. Ett ärende som har publicerats efter backupen finns inte i en återställd kopia, men
måste ändå få sin `DELETE` när det gallras eller makuleras. En `DELETE` för ett ärende som aldrig har publicerats är
ofarlig ([beslut 74]), och en grundladdning skickar då en `DELETE` för varje gallrat eller makulerat ärende i
historiken. Lyssnaren i [§11.1] behövs för att Hibernates callbacks inte får skriva, och här skriver servicekoden själv.
En ändring kan redan vara ett helt intervall gammal när integratorn hittar den, så en minut till spelar ingen roll.
Tombstonen bär versionen, så outbox-raden behöver ingen. ByggR säger inte vem som ändrade ärendet, och `SYSTEM` vore fel
när en handläggare gjorde det.

## Beslut 88: ByggR-ärenden visas utan detaljer tills vidare

byggr-integrator har ingen endpoint som ger detaljerna om ett ärende. Kundvyn visar för ByggR bara det som står i
meddelandet: diarienummer, titel, typ, status och datum ([§1], [§11.7]).

**Valdes bort:** En endpoint i byggr-integrator som hämtar ärendet ur ByggR med `arendeId`.

**Skäl:** Endpointen är enkel att lägga till senare, och publiceringen behöver den inte.

## Beslut 89: byggr-integrators sync tar fram aktiviteter som det schemalagda jobbet

En sync behandlar ärendena som det schemalagda jobbet och tar fram aktiviteter på samma sätt ([§11.7]). Ett ärende som
är nytt i kopian och vars `ankomstDatum` är äldre än 31 dagar får ingen aktivitet, så en grundladdning av historiken
ger inga aktiviteter för gamla ärenden. Republish skriver outbox-rader utan aktiviteter, och det gör också en sync med
`activities=false`. Den körs när en roll eller ärendetyp har lagts till på en vitlista.

**Valdes bort:**

- En sync som alltid skriver outbox-rader utan aktiviteter, som [§11.1] punkt 7 säger.
- Att bara ge `UPDATED` när ärendets datum har flyttat sig.

**Skäl:** Synken och jobbet läser samma data ur ByggR, och aktiviteterna får ärendets eget datum ([beslut 86]), så en
aktivitet från en sync har samma datum som om jobbet hade tagit fram den. Med en väg för båda kan en sync inte svälja en
aktivitet som jobbet skulle ha tagit fram, och synkens period behöver ingen övre gräns. Ett gammalt ärende som dyker upp
i kopian för första gången har ingen tidigare status att jämföra med, och en `UPDATED` för varje ärende i historiken
vore brus i kundens historik. Efter en ny roll på vitlistan får ärenden som redan finns i kopian nya parter utan att
något har hänt i ärendet, och en `UPDATED` med ärendets gamla datum vore samma brus. Den som startar synken vet att
ändringen kommer från konfigurationen. Med en regel om datumet skulle en andra ändring samma dag inte ge någon
aktivitet.

## Beslut 90: Folkbokföringens status lagras en gång per person

Folkbokföringens status för en person, med nivån, Citizens värden och tiden för kontrollen, lagras bara i
`registry_person`, en rad per person. Kunden pekar på personen med `registry_party_id`, som kontaktraderna gör
([beslut 52]). Kundens `protection_level` räknas fram ur personens rad och kundens övriga källor och lagras på kunden
([§5.4]). Den som skriver personens rad låser först de kunder som pekar på personen, i partyId-ordning, och räknar om
deras nivå i samma transaktion. En kund som skapas medan raden skrivs kan få den gamla nivån, och den nattliga
kontrollen räknar om nivån för alla kunder som pekar på personen, också när svaret inte ändrar raden. En kund vars nivå
ändras för att personens rad har ändrats, men som meddelandet eller anropet inte gäller, loggas utan meddelandets eller
anropets källa, objekt och `performed_by` ([§8.1]). Ett företag där det inte gick att avgöra om det är en enskild firma,
eller vem som äger den, har `registry_party_unknown` och får `UNKNOWN` från folkbokföringen. När ett meddelande skapar
en kund anropas Citizen bara om personen saknas i `registry_person` eller har `UNKNOWN`, som för en kontaktperson
([§3.3]).

**Valdes bort:**

- Statusen i egna kolumner på kundraden, och i `registry_person` bara för kontaktpersoner.
- Att räkna fram kundens nivå när kunden läses, som för en kontaktperson.
- Att alltid anropa Citizen när ett meddelande skapar en kund.
- Att läsa kunderna som pekar på personen en gång till efter personens rad, så att också en kund som skapas samtidigt
  räknas om.

**Skäl:** Med statusen på två ställen skulle varje svar från Citizen skrivas två gånger, med två ordningsvakter, och den
nattliga kontrollen skulle gå igenom båda. En person som är kund i flera kommuner skulle ha statusen en gång per kommun,
och läsningen av en kontaktperson skulle behöva särskilda regler för när kundraden och personens rad skiljer sig åt. Med
en rad per person skrivs varje svar en gång. Kundens nivå används i sökindexet och i listor, och en ändrad nivå loggas
och leder till omindexering, så den lagras på kunden. Låsningen håller den aktuell när personens rad ändras. Kunderna
låses före personens rad, som i meddelandeflödet, så att samma ordning gäller överallt. En andra läsning av kunderna
efter personens rad skulle låsa i omvänd ordning och ge deadlocks med meddelandeflödet. En kund som skapas samtidigt är
sällsynt, och nästa nattliga kontroll rättar den, samma fönster som för ett ändrat skydd utan ändringskön
([§13.3]). Personens rad hålls aktuell av den nattliga kontrollen och ändringskön, så en ny kund får samma status som
personens övriga kunder och kontaktrader, utan ett eget anrop. Meddelandets eller anropets källa, objekt och handläggare
gäller dess egna kunder och loggas inte för andra kunder, som kan finnas i en annan kommun.

## Beslut 91: Tidsstämplar lagras i UTC

Tidsstämplarna är `datetime(6)` och lagras i UTC, med `hibernate.jdbc.time_zone: UTC`. Entiteternas
`@TimeZoneStorage(NORMALIZE)` och `hibernate.timezone.default_storage: NORMALIZE` normaliserar till den zonen, både i
entiteterna och i parametrarna till native satser ([§4.2]). Datum (`date`) påverkas inte.

**Valdes bort:**

- Lokal tid i JVM:ens zon, som i SupportManagement.
- `@TimeZoneStorage(NORMALIZE_UTC)` på varje fält.

**Skäl:** Driften kör i Europe/Stockholm. När sommartiden slutar upprepas timmen 02:00–02:59, och en lokal tid i den
timmen läses tillbaka som sommartid, en timme för tidigt. Det kan ge fel ordning där den senaste tiden vinner, som
personens kontroll, profilens hämtning och engagemangens `source_modified`. UTC har ingen sådan timme. En inställning
gäller alla tidsstämplar, också i native satser, medan en annotering måste finnas på varje nytt fält.

## Beslut 92: Rader skapas med Spring Data, och en samtidig dubblett görs om

En rad som flera transaktioner kan skapa samtidigt, som en kund, ett källobjekt, personens rad i `registry_person`, en
etikett, en SNI-nod eller en markering i `search_index_queue`, läses först och skapas med `saveAndFlush` om den saknas.
En rad som ska låsas läses med `SELECT … FOR UPDATE`. Repositories har bara Spring Data-metoder för det, utan SQL. En
entitet vars id sätts av anroparen ärver `AbstractAssignedIdEntity`, så att Spring Data skapar raden med `persist` och
inte med `merge` ([§9]). `saveAndFlush` skriver raden direkt, så att den låses i samma ordning som de andra raderna. En
låsande läsning av en rad som en annan transaktion just har skapat väntar tills den transaktionen är klar och hittar
sedan raden. Har båda transaktionerna läst innan någon av dem skapade raden får den andra en dubblerad nyckel. Varje
transaktion som kan skapa en sådan rad körs därför med `DeadlockRetry`, som gör om den, och i nästa försök hittar den
raden ([§3.6]).

**Valdes bort:**

- `INSERT … ON DUPLICATE KEY UPDATE` som native sats, som skapar och låser raden i ett steg, utan omförsök.
- Hibernates `insert … on conflict do nothing` i HQL, som MariaDB-dialekten skriver om till samma sats.

**Skäl:** Repositories utan SQL är lättare att läsa och ändra, och Hibernate sätter id och tidsstämplar som för andra
rader. En dubblerad nyckel kräver att två transaktioner läser samma saknade rad innan någon av dem har skapat den. Den
är därför sällsynt och kostar då ett omförsök. Med `save` i stället för `saveAndFlush` skulle raden skrivas först vid
commit och låsas efter de andra raderna, i fel ordning.

## Beslut 93: Citizen anropas med ShowClassified=true i alla anrop

Varje anrop till Citizen görs med `ShowClassified=true`, också `POST /{municipalityId}/guid/batch`, som inte har
parametern i Citizens specifikation ([§7.2]).

**Valdes bort:** Parametern bara i de anrop som ger personuppgifter.

**Skäl:** Filtrerar Citizen bort skyddade personer även i `guid/batch` utan parametern, får deras nummer inget partyId,
och just de skyddade personerna blir inte kunder. Med parametern i alla anrop betyder 401 samma sak i alla anrop: att
behörigheten i Metakatalogen saknas ([§5.4]). C3 verifierar i testmiljön att `guid/batch` ger `personId` för personer
med skyddade personuppgifter.

## Beslut 94: Alla anrop till Citizen och LegalEntity undantas från payload-loggen

`logbook.excluded.paths` undantar alla anrop till Citizen och LegalEntity, med deras URL:er från
`integration.citizen.url` och `integration.legalentity.url` ([§12]). Tjänsten startar inte om en URL är skriven på
ett annat sätt än Logbook skriver den, eftersom mönstret då inte skulle matcha anropen.

**Valdes bort:** Att bara undanta de anrop som har ett nummer i URL:en, LegalEntitys uppslag och engagemangsanrop.

**Skäl:** dept44 loggar Feign-anropens URL och kropp i loggern `se.sundsvall.dept44.payload`, som står på `TRACE`.
Kropparna har personnummer, namn och adresser, också för personer med skyddade personuppgifter, och URL:erna har
partyId. Inget ur Citizens eller LegalEntitys svar ska loggas ([§7.2]), och med anropen undantagna beror det inte på
vad PII-maskningen känner igen.

## Beslut 95: Partsrollerna läses och ersätts som hela listor

`GET /{municipalityId}/party-roles` returnerar kommunens alla partsroller utan sidindelning, grupperade per källa. Varje
källas `roles[]` har samma form som kroppen till `PUT /{municipalityId}/party-roles/{source}`, som ersätter källans alla
roller ([§6.1]). `GET /{municipalityId}/party-roles/{source}` returnerar en källas roller i just den formen. `role`
krävs i varje post. Den tomma rollen `""` måste skrivas ut, och en post utan `role` ger 400. Listan har högst 10 000
roller. En tom lista godtas också för en källa som inte finns i `integration.sources`, men källans namn ska alltid
följa mönstret för källnamn.

**Valdes bort:**

- `Page<T>`, som för andra listor.
- En platt lista med källan på varje roll.
- Att en post utan `role` räknas som den tomma rollen.
- Att en post med ett okänt fält ger 400.
- Ett lås per källa, så att två samtidiga `PUT` aldrig blandas.
- Att `UnclassifiedRoleHealthIndicator` bara räknar källor som finns i `integration.sources`.

**Skäl:** Den som klassar en roll läser källans roller, ändrar klassningen och skickar tillbaka listan ([§12.2]). Med
sidor skulle den som skickar tillbaka en enda sida radera resten av källans roller. Grupperad per källa går listan att
skicka tillbaka som den är, när varje `UNCLASSIFIED` har bytts ut. Listan är konfiguration och så kort att den inte
behöver delas upp. Den tomma rollen klassar alla parter utan roller. Ett felstavat fältnamn skulle annars tyst kunna
göra dem alla till kunder, med uppgifter som sparas och blir sökbara. Ett felstavat `namespace` ignoreras däremot, som
andra okända fält i dept44, och klassningen gäller då källans alla namespaces. Det accepteras, eftersom det syns i `GET`
och ett nytt `PUT` rättar klassningen. Två samtidiga `PUT` för samma källa kan lämna kvar roller från båda listorna, om
det andra börjar radera innan det första har skrivit sin lista. Ibland ger det en dubblerad nyckel, och då görs det ena
om ([beslut 92]), men inte alltid. Det accepteras, eftersom rollerna ändras sällan och av få personer, resultatet syns i
`GET` och ett nytt `PUT` rättar det. Taket på 10 000 roller gör antagandet om en kort lista till en regel. En källa med
90 namespaces har något tusental roller. En källa som har tagits bort ur konfigurationen kan ha lämnat oklassade roller,
som annars skulle hålla tjänsten `RESTRICTED` tills någon ändrade i databasen ([§12.2]). En tom lista kan bara radera,
så den godtas för vilken källa som helst. Räknade indikatorn bara konfigurerade källor skulle raderna ligga kvar i `GET`
utan att gå att ta bort. Kolumnen `source` jämförs med databasens förvalda kollation, utan hänsyn till skiftläge, så
`PUT` med `support_management` och en tom lista skulle radera rollerna för `SUPPORT_MANAGEMENT`. Mönstret för
källnamn stoppar det. Den som klassar en källa läser den med `GET` på källan och skickar tillbaka svaret med `PUT` på
samma URI ([beslut 99]).

## Beslut 96: En oklassad partsroll ger RESTRICTED

`UnclassifiedRoleHealthIndicator` är `RESTRICTED`, inte `DOWN`, så länge någon partsroll är oklassad ([§12.2]).

**Valdes bort:** `DOWN`, som för dead letters ([beslut 31]).

**Skäl:** Spring Boot Admin notifierar bara när tjänstens samlade status ändras. En oklassad roll kan vänta i dagar på
att verksamheten klassar den. Vore tjänsten `DOWN` under tiden skulle ett dead letter eller en broker som inte svarar
inte ändra statusen, och inget larm skulle gå till Slack. dept44 rankar `RESTRICTED` under `DOWN`, så den första
oklassade rollen larmar, och ett allvarligare fel larmar också. Tjänsten fungerar dessutom som den ska medan rollen
väntar, och dept44 använder `RESTRICTED` för sådant som behöver ses över, t.ex. ett schemalagt jobb som har misslyckats.
Nackdelen är att det som också ger `RESTRICTED` inte larmar för sig medan en roll är oklassad: en ny oklassad roll, ett
misslyckat jobb eller en öppen circuit breaker. Det syns i `/actuator/health`, och det accepteras, eftersom `DOWN`
skulle dölja både det och de allvarligare felen. Den nattliga kontrollen av skyddad identitet har ett eget larm, som ger
`DOWN` ([beslut 97]).

## Beslut 97: Den nattliga kontrollen har ett eget larm

`ProtectionRefreshHealthIndicator` är `DOWN` när någon person i `registry_person` inte har kontrollerats mot
folkbokföringen inom `protection.unhealthy-after`, 30 timmar som förval ([§12.3]). Dessutom kastar jobbet ett undantag i
slutet av en körning där något har misslyckats, så att dess egen indikator i dept44 och tjänstens samlade status är
`RESTRICTED` tills en senare körning lyckas ([§5.4]).

**Valdes bort:**

- Att bara lita på den status som dept44 ger det schemalagda jobbet.
- Att bara ha indikatorn, utan undantaget.
- Att jobbet kör om misslyckade batchar i slutet av körningen.
- `RESTRICTED` för indikatorn, som för oklassade partsroller ([beslut 96]).

**Skäl:** Den som får skyddad identitet visas som oskyddad tills kontrollen har körts, så det måste märkas om den inte
fungerar. dept44 ger jobbet `RESTRICTED` bara när det kastar ett undantag eller tar för lång tid. Ett fel loggas, och
resten av körningen fortsätter ([§7.2]), så utan undantaget skulle jobbet se friskt ut också när alla batchar faller,
t.ex. för att behörigheten till Citizen saknas. Undantaget visar däremot inte att jobbet aldrig startar, och statusen
finns bara i minnet i den pod som körde jobbet. Åldern på den senaste kontrollen visar alla de felen, i varje pod, och
också en enskild batch som faller. Det är ett fel som ska åtgärdas, inte något som väntar på ett beslut, så indikatorn
är `DOWN` och larmar också medan en partsroll är oklassad. Indikatorn ser bara passet över `registry_person`. Ett fel i
de andra passen, t.ex. att LegalEntity vägrar eller att en kund inte går att radera, ändrar inget `checked` och syns
bara genom undantaget. Undantaget syns också direkt efter körningen, medan indikatorn larmar först när gränsen har
passerats. Nackdelen är att det räcker att något faller en natt för att tjänsten ska vara `RESTRICTED` från körningens
slut, och `DOWN` när gränsen har passerats, till nästa lyckade körning. Under tiden larmar inte ett annat fel som ger
samma status, t.ex. en oklassad partsroll eller ett dead letter. Det accepteras. Blir det ett problem kan jobbet köra om
de misslyckade batcharna. Ett företag där det inte gick att avgöra vem som äger det har ingen person att kontrollera och
omfattas inte. Det har `UNKNOWN` och hanteras som skyddat ([§5.4]).

## Beslut 98: En sida skrivs ut som Spring Datas PagedModel

En lista med sidindelning returneras som `Page<T>`, och Spring Data skriver ut sidan som `PagedModel`, med
`spring.data.web.pageable.serialization-mode: via-dto` ([§6], [§12]). Svaret har `content` med posterna och `page` med
`size`, `number`, `totalElements` och `totalPages`. Anropet är detsamma som förut: `page` från 0, `size` och `sort`.

**Valdes bort:**

- Att skriva ut `PageImpl` som den är, vilket är Spring Datas förval.
- dept44-models: en parameterklass med `page` från 1, `limit`, `sortBy` och `sortDirection`, och ett svar med listan
  och `PagingAndSortingMetaData`.

**Skäl:** Spring Data garanterar inte att formatet för `PageImpl` är stabilt, så det kan ändras när Spring Data
uppgraderas, och Spring loggar en varning om det. Det visar också tjänstens interna sortering, t.ex. `id` sist och
null-hanteringen för arbetsställenas namn. `PagedModel` har ett format som Spring Data håller stabilt. Det kräver bara
en inställning, och controllers, services och anrop är desamma. springdoc beskriver `PagedModel` i OpenAPI-specen.
dept44-models hade krävt en klass för svaret och en för anropet för varje lista, sidnummer från 1 och samma riktning för
alla sorteringsfält. Dess `@MaxPagingLimit` ger dessutom 400 för en för stor sida, medan en sida här begränsas till 100.

## Beslut 99: API-designen följer REST på nivå 2

API:t följer REST på nivå 2 i Richardsons modell ([§6]): resurser med egna URI:er, HTTP-metoderna med sin betydelse
och statuskoderna enligt RFC 9110. En resurs som går att ersätta eller radera går också att läsa på samma URI. Det ger:

- `GET /{municipalityId}/party-roles/{source}` på samma URI som `PUT` ([beslut 95]).
- Kundens etiketter läggs på med `PUT …/customers/{partyId}/labels/{labelId}`, som svarar 201 eller 204, och läses med
  `GET` på samlingen och på etiketten. En kund som redan har 50 etiketter ger 409 ([§5.7]).
- Den tekniska loggen raderas på samma resurs som den läses, `…/customers/{partyId}/technical-log` ([§8.2]).
- En ombyggnad av sökindexet är ett jobb. `POST /search/reindex-jobs` svarar 202 med `Location` till jobbet, som går
  att läsa med `GET` ([§6.2]).
- `POST /labels` med ett namn som redan finns svarar 303 See Other till den befintliga etiketten ([beslut 73]).

Uppslaget och sökningarna är undantagen: de är `POST` med frågan i kroppen och svarar 200 ([beslut 24], [beslut 46]).
Kommunens `DELETE /{municipalityId}/technical-log?createdBefore=` är också ett undantag. Den gallrar kommunens logg
efter ålder och har ingen `GET`, eftersom loggen läses per kund ([§8.2]). Svaren har inga länkar till andra resurser.

**Valdes bort:**

- `GET` med personnummer, sökfrågor och etikettnamn i URL:en.
- HTTP-metoden `QUERY` för uppslaget och sökningarna.
- Länkar i svaren (HATEOAS, nivå 3), t.ex. med HAL.
- `POST` på kundens etiketter med en lista med id:n.
- 400 när kunden redan har 50 etiketter.
- `DELETE` på den tekniska loggen med `partyId` som filter.
- `GET /{municipalityId}/technical-log` för hela kommunens logg.
- `POST /search/reindex` utan någon resurs för jobbet.

**Skäl:** När resurserna och metoderna följer HTTP går ett anrop att förstå utan tjänstens egna regler: `GET` ändrar
ingenting, `PUT` och `DELETE` kan göras om utan att resultatet ändras, och statuskoden säger vad som hände. Kundens
etiketter är en mängd, och att lägga på en etikett är idempotent, så det passar `PUT` på etikettens URI. En klient som
gör om anropet efter en timeout får 204 i stället för ett fel. 409 säger att anropet är giltigt men krockar med
resursens nuvarande tillstånd. Ett jobb med egen URI visar om ombyggnaden är klar, har misslyckats eller har avbrutits,
vilket annars bara syns i loggen. En `GET` på kommunens tekniska logg skulle lämna ut alla kunders händelser i ett
anrop, och loggen behövs bara för en kund i taget. Med `GET` skulle uppslaget och sökningarna lägga personnummer, namn
och bedömningar i URL:en, som loggas av dept44 och gatewayen ([beslut 46]). `QUERY` är gjord för en fråga med kropp, men
stödet i WSO2 och i klienterna är inte verifierat. Länkar i svaren används inte av någon konsument, och bakom gatewayen
skulle de peka på tjänstens interna adress. `Location` i 201, 202 och 303 har samma problem, och det är en risk
([§13.3]).

## Beslut 100: PATCH följer JSON Merge Patch

`PATCH` på noteringar och kontaktpersoner tar en JSON Merge Patch enligt RFC 7396, med
`Content-Type: application/merge-patch+json` ([§6]). Ett fält som saknas lämnas orört, `null` tömmer fältet, ett
objekt slås ihop med det sparade och en lista ersätter den sparade. Resultatet valideras som en kropp till `POST`.

**Valdes bort:**

- En egen tolkning, där `null` lämnar fältet orört och en tom sträng eller ett tomt objekt tömmer det.
- JSON Patch enligt RFC 6902.
- `PUT` med hela resursen.

**Skäl:** Med en standardiserad patch-typ säger `Content-Type` hur kroppen ska tolkas, och klienter och bibliotek kan
skapa den utan att känna till tjänstens regler, t.ex. som skillnaden mellan två versioner av resursen. En egen
tolkning skulle kräva att varje klient lär sig att en tom sträng tömmer ett fält men att `null` inte gör det. JSON
Patch kan uttrycka mer, t.ex. ändringar inne i en lista, men listorna här är korta och ersätts hela, och JSON Patch är
svårare att skriva och att validera. Med `PUT` skulle klienten skicka fält som den inte ändrar, och ett fält som den
inte känner till skulle tömmas. Nackdelen är att `null` inte kan vara ett värde, men inget fält har `null` som ett
värde skilt från tomt. Tjänsten måste skilja ett saknat fält från `null`, så kroppen läses som ett JSON-träd och läggs
på resursens nuvarande värden innan resultatet valideras.

## Beslut 101: En raderad kund får en tombstone i 30 dagar

Ett `CUSTOMER DELETE` och en radering via REST gör kundens rader i `source_object` för `CUSTOMER` till tombstones
([§3.4], [§3.6]). Ett äldre `CUSTOMER UPDATE` som hanteras efter raderingen är då inaktuellt och skapar inte kunden
igen. Ett `CUSTOMER DELETE` är inaktuellt bara när versionen är lägre än källans rad, också när raden är en tombstone.
Den nattliga kontrollen gallrar tombstonerna efter 30 dagar ([§5.4]).

**Valdes bort:**

- Ingen tombstone för `CUSTOMER`, med en kontroll mot senare raderingar i rutinen för dead letters.
- En kontroll mot den tekniska loggen innan ett äldre `CUSTOMER UPDATE` flyttas tillbaka.
- En tombstone som sparas för alltid, med partyId eller en hash av det.
- En tid som kan ändras i driftkonfigurationen.
- Ett `CUSTOMER DELETE` som är inaktuellt på en tombstone när versionen är lika med radens, som för andra objekt.
- En kolumn som skiljer källans egna tombstones från dem som en annan källas `DELETE` har skapat.

**Skäl:** Ett `CUSTOMER UPDATE` kan hamna i en dead letter-kö, t.ex. när Citizen svarar 401, och flyttas tillbaka
efter att källan har raderat kunden. Utan tombstone skapas kunden då igen, med de uppgifter som källan ville radera,
och en kontroll i rutinen är lätt att glömma. Tombstonen innehåller kundens partyId, som är en personuppgift, och en
hash av partyId är det också. Den sparas därför bara så länge som ett meddelande rimligen ligger i en dead letter-kö,
eftersom det larmar när en kö inte är tom ([§12.1]). Ett `CUSTOMER UPDATE` vars `sourceModified` är 30 dagar gammalt
eller äldre flyttas aldrig tillbaka, utan raderas, och källan publicerar kunden igen. En radering som gör det
inaktuellt har skett efter källans ändring, så med ett yngre `sourceModified` finns tombstonen kvar. Den tekniska
loggen räcker inte som kontroll, eftersom den kan ha raderats på personens begäran ([§8.2]). En annan källas `DELETE`
gör källans rad till en tombstone utan att höja versionen.
Med samma regel som för andra objekt skulle källans egen `DELETE` med versionen från dess senaste `UPDATE` då vara
inaktuell, och kunden finnas kvar om ett engagemang har skapat den igen. Om en begäran om radering utförs skulle då bero
på vad en annan källa har gjort. Samma `DELETE` levererad igen körs om, vilket bara ändrar något när ett
engagemang har skapat kunden igen, och då ska kunden raderas ([§3.4]).

## Beslut 102: IT-tester får täcka felfall

IT-tester täcker happy case för alla vägar och får också täcka felfall ([§10]). Varje felfall testas i ett JUnit- eller
resource-test, och ett IT-test kan dessutom visa felet genom hela stacken, t.ex. statuskoden, Problem-svaret eller att
ett värde inte loggas. De felfall som bara går att visa mot en riktig broker eller en riktig OpenSearch testas bara i
IT.

**Valdes bort:**

- IT-tester som bara täcker happy case.
- 404 i `*ResourceFailureTest`, med en mockad service som kastar ett Problem.

**Skäl:** Ett felfall genom hela stacken visar den statuskod och det Problem-svar som klienten får, med tjänstens egna
detaljer. Ett resource-test med en mockad service visar bara hur ett Problem som testet själv kastar mappas. Bara
Logbook i den riktiga stacken kan visa att numret i uppslaget aldrig loggas ([§6.1]). Att varje felfall också testas i
ett JUnit- eller resource-test håller logiken testad nära koden.

## Beslut 103: Engagemang och arbetsställen har kundens skyddsnivå

Varje engagemang och arbetsställe i API:et har kundens `protectionLevel`, samma som på kunden ([§6]). Nivån gäller också
kundens uppgifter i engagemanget och arbetsställets uppgifter, som för en enskild firma kan vara ägarens ([§5.4]).

**Valdes bort:**

- Nivån bara på kunden, som en konsument läser med ett eget anrop.
- Nivån på sidan, bredvid `content`.

**Skäl:** En konsument som visar ett engagemang eller ett arbetsställe ska se nivån i samma svar, utan ett andra anrop
som kan glömmas, och en genererad klient visar inte operationens beskrivning. Kunden läses redan för att ge 404, i samma
transaktion, så nivån kostar ingen extra fråga. En sida har bara `content` och `page` ([beslut 98]), och ett enskilt
engagemang har ingen sida.

## Beslut 104: invoice-cache publicerar Raindances kundfakturor

invoice-cache publicerar kundfakturorna i Raindance med objekttypen `INVOICE` och källan `INVOICE_CACHE`, på den
gemensamma exchangen `api-fabriken.crm-object` ([beslut 112], [§11.8]). Fakturorna publiceras utan namespace, som för
contract och party-assets ([beslut 23]). Meddelandet har fakturans metadata men aldrig PDF:en. Vilken metadata det är
står i fråga 9 ([§13.1]). Partstyperna som publiceras står i invoice-caches konfiguration, med både `PRIVATE` och
`ENTERPRISE` som förval. De följer samma regler som asset-typerna hos party-assets ([§11.1] punkt 7): en faktura vars
kund har en annan partstyp publiceras inte, och tas en typ bort publiceras typens fakturor som `DELETE`.

**Valdes bort:**

- Att frontend hämtar fakturorna från invoice-cache när en kund öppnas.
- Källan `RAINDANCE`.
- Namespacet `INVOICECACHE`.
- Att publicera `DELETE` för varje ny eller ändrad faktura vars partstyp inte står i konfigurationen.

**Skäl:** Kundvyn ska byggas med en fråga mot party-overviews databas och inte med anrop till andra tjänster. En källa
som heter efter Raindance när tjänsten heter invoice-cache skulle förvirra. Ett namespace står för en verksamhet, och
fakturorna kommer från hela kommunen. Med ett namespace skulle fakturorna försvinna ur kundvyn när en verksamhet
filtrerar på sitt eget ([§5.1]). Ett namespace kan läggas till senare. Partstyperna står i konfigurationen så att
dataskyddsombudets svar om privatpersoner bara ändrar den, som vitlistorna i [beslut 50] och [beslut 84]. Med `DELETE`
för varje ändrad faktura av en utesluten typ skulle fakturor som aldrig har publicerats få tombstones, och de skulle
inte komma tillbaka när typen läggs till ([§3.4]).

## Beslut 105: invoice-cache hittar ändringarna med en hash över hela fönstret

Varje natt läser invoice-cache alla fakturor i Raindance med förfallodag de senaste 18 månaderna till en stagingtabell,
och jämför varje fakturas hash med cachens ([§11.8]). Bara nya, ändrade och försvunna fakturor ger en ändring. Cachen
töms aldrig. En spärr stoppar jämförelsen när nattens läsning har för få fakturanummer jämfört med de fakturanummer i
cachen som ligger inom fönstret.

**Valdes bort:**

- Att krympa fönstret till den senaste månaden efter en grundladdning.
- Att tömma och läsa om cachen och publicera alla fakturor.
- Att jämföra i chunk-writern medan Raindance läses.
- En spärr som jämför med antalet rader i cachen.

**Skäl:** Raindance har ingen uppgift om när en faktura ändrades. Betalningar, påminnelser, inkasso, avskrivningar och
makuleringar kommer ofta månader efter förfallodagen och skulle aldrig upptäckas med ett mindre fönster. Fakturor som
försvinner, t.ex. när kunden får adresskydd, skulle inte heller upptäckas. Det mindre fönstret minskar bara läsningen
från Raindance, och den är inget problem. Att publicera alla fakturor ger cirka 250 000 meddelanden varje natt. I
chunk-writern ändras cachen medan Raindance läses, och då kan spärren inte stoppa en ofullständig läsning innan något
har skrivits. Utan spärr ger en läsning med för få rader, t.ex. medan Raindance laddar om sitt lager, tiotusentals
`DELETE` och lika många `UPDATE` natten efter. En kund som bara har fakturor raderas då och förlorar sina etiketter
([§3.6]). Antalet rader i cachen räknar med dubbletter från tiden före den första körningen och fakturor som har lämnat
fönstret. En spärr som jämför med det kan stoppa den första körningen och behöver en så låg andel att den släpper
igenom en läsning som saknar tiotusentals fakturor.

## Beslut 106: Fakturornas historik sparas i invoice-cache

Innan en faktura i cachen uppdateras kopieras den gamla raden till `invoice_history` i samma transaktion ([§11.8]).
Historiken raderas med fakturan och har inget API. party-overview får bara fakturans aktuella tillstånd.

**Valdes bort:**

- Historiken i party-overview.
- En ny rad per version i cachens fakturatabell.

**Skäl:** party-overview ska vara så enkel som möjligt och inte ha logik för en enskild källas historik. Med en rad per
version skulle varje fråga mot cachen behöva ett filter på den aktuella raden, och uppslaget på filnamn, som förutsätter
en rad per fil, skulle sluta fungera. Ett API för historiken läggs till när någon behöver läsa den.

## Beslut 107: invoice-caches outbox avviker från §11.1

invoice-cache har en outbox och en relay enligt [§11.1], med samma avvikelser som byggr-integrator ([beslut 87]) utom
för raderingar ([§11.8]):

- `version` är epoch-millisekunder när ändringen sparas, `max(nu, sparad version + 1)`.
- Jämförelsen skriver fakturan och outbox-raden i samma transaktion i sin egen kod.
- Relayn körs bara schemalagt.
- En faktura som försvinner ur Raindance raderas ur cachen, och outbox-raden får versionen. Det blir ingen tombstone.
  En radering skriver alltid en outbox-rad, också när publiceringen är avslagen ([beslut 74]).
- Relayn och dess health-indikator finns bara när `dept44.rabbitmq.enabled` är på. Raderingarna som skrivs medan
  publiceringen är avslagen publiceras när den slås på.
- Meddelandet har ingen `performedBy`.

**Valdes bort:** JPA:s `@Version` som version, en `BEFORE_COMMIT`-lyssnare, en relay som också körs direkt efter
commit, och tombstones i cachen som hos byggr-integrator.

**Skäl:** En räknare backar om cachen byggs om, och då ignorerar party-overview varje ändring som inaktuell ([§3.4]).
Epoch-millisekunder är alltid högre. En faktura som kommer tillbaka får därför en högre version utan tombstone, och
utan tombstones behöver frågorna mot cachen inget filter på raderade fakturor. Ändringen är redan upp till ett dygn
gammal när den upptäcks, så relayn behöver inte köras direkt efter commit. Republish läser bara cachen, så en radering
medan publiceringen är avslagen skulle annars aldrig nå party-overview. En `DELETE` för en faktura som party-overview
aldrig har fått ger bara en tombstone ([beslut 74]). Raindance säger inte vem som ändrade fakturan.

## Beslut 108: invoice-cache slår upp partyId och skickar kunden utan namn och adress

Relayn slår upp kundens partyId i api-service-party innan den publicerar fakturan och sparar varje funnet partyId med
numret och partstypen som nyckel ([§11.8]). Kunden skickas med partyId, partstyp och rollen `DEBTOR`, utan legalId,
namn och adress. Det avviker från [beslut 57], där publicerarna skickar alla adresser som källan har.

- Personer slås upp i batchar med en konfigurerbar storlek och företag ett i taget, som i [beslut 82]. Ett nummer som
  saknas i batchsvaret finns inte, och 404 och 400 på uppslaget av ett företag betyder att numret inte finns. Kunden
  skickas då utan id. Varje annat fel, också 400 på batchanropet, stoppar relayn, och raderna ligger kvar till nästa
  körning.
- Numret normaliseras enligt [§11.1] punkt 6. Ett nummer som ändå inte följer formatet i [§3.1], kontrollsiffran
  inräknad, slås inte upp, och kunden skickas utan id.
- SQL:en filtrerar inte bort nummer med `00` eller `90` på femte och sjätte platsen eller med `00` sist, som
  invoice-cache gör i dag.
- Partstypen kommer från numret och kundtypen, `KUND_TAB_MOT` i RK och `KUNDTYP` i R2. Ett organisationsnummer ger
  `ENTERPRISE`. Ett personnummer ger `PRIVATE` med 860 i RK och `K2` i R2, och `ENTERPRISE`, som en enskild firma, med
  850 eller 870 i RK och `K1` eller `K3` i R2. Ett personnummer med en annan kundtyp, eller utan kundtyp, ger en part
  utan id. Listan står i koden.
- R2:s tolvsiffriga personnummer slås upp som de är. RK:s nummer har tio siffror. Där får ett personnummer, också en
  enskild firmas, det århundrade som gör personen yngre än 100 år, som i [beslut 54].

**Valdes bort:**

- legalId på kön.
- Att slå upp partyId när fakturan sparas i cachen.
- Kundens namn och adress i meddelandet.
- Att låta bli att slå upp tiosiffriga personnummer för privatpersoner, som byggr-integrator gör.
- Att ge varje personnummer som inte har 860 eller `K2` partstypen `ENTERPRISE`.
- Kundtyperna i konfigurationen.
- Numret ensamt som nyckel för de funna partyId.
- Att behålla filtren `____00%`, `____90%` och `%00` i SQL:en.

**Skäl:** Med legalId skulle personnummer gå över kön och ligga kvar i dead letter-köerna ([beslut 82]). Slås partyId
upp när fakturan sparas, får en kund som Party inte hittade ett id först när fakturan ändras. Vid publiceringen slås
kunden upp igen vid nästa republish. [§5.2] ersätter kundens alla namn och adresser från källorna när ett meddelande
med namn eller adresser har ett nyare `sourceModified`, och invoice-caches `sourceModified` är tidpunkten då ändringen
upptäcks ([beslut 109]). Fakturorna skulle då skriva över nyare uppgifter från andra källor varje natt. En kund som
bara har fakturor får namn och adress från Citizen eller LegalEntity genom den nattliga kontrollen ([§5.4]). RK har
bara tiosiffriga nummer, så utan hundraårsregeln skulle ingen privatperson i RK kunna slås upp. Regeln för
partstypen bygger på värdena i produktion. I RK är nästan alla nummer med 860 personnummer, och med 870 och 850 nästan
alla organisationsnummer. I R2 är nästan alla nummer med `K2` personnummer, och med `K1` och `K3` nästan alla
organisationsnummer. R2 använder sin egen kundtyp och inte `TAB_MOT`, eftersom RK försvinner. En faktura ska hellre
sakna kund än hamna på fel kund. Gavs varje okänd kundtyp `ENTERPRISE`, skulle en privatpersons faktura hamna på
personens enskilda firma, synlig för hela kommunen och förbi ett nej till `PRIVATE` ([beslut 104]). I produktion har
personnummer med andra kundtyper omkring 4 400 fakturor för omkring 120 kunder inom fönstret, de flesta i RK. Listan
är kort och ändras sällan, så den står i koden. Party slår upp ett personnummer med `PRIVATE` i Citizen och med
`ENTERPRISE` i LegalEntity, och svaren är olika partyId ([beslut 54]). Med numret ensamt som nyckel skulle en privat
faktura kunna hamna på personens enskilda firma, eller tvärtom. Filtren `____00%`, `____90%` och `%00` tog i
produktion bort 552 nummer med giltig kontrollsiffra, med 7 231 fakturor inom fönstret, och bara 6 nummer med ogiltig.
De ogiltiga stoppas ändå av formatkontrollen före uppslaget.

## Beslut 109: invoice-caches sourceModified är tidpunkten då ändringen upptäcks

`sourceModified` är tidpunkten då den nattliga jämförelsen sparade ändringen ([§11.8]). Det avviker från [§3.1], där
`sourceModified` är när objektet senast ändrades i källan. Den första körningen har inte sett någon ändring, och
fakturorna den sparar får fakturadatumet som midnatt Europe/Stockholm, det vill säga när fakturan skapades.

**Valdes bort:**

- Ett av fakturans datum för en ändring.
- `SENAST_UPPDAT` i `R2_DIM_KUND`.
- Tidpunkten för den första körningen för de fakturor som redan finns.

**Skäl:** Raindance har ingen ändringstid för en faktura, och inget av fakturans datum ändras när den betalas eller
skrivs av. `SENAST_UPPDAT` är dagen då kundens rad i R2 senast ändrades, inte fakturan, och kolumnen finns inte i RK.
Värdena i produktion visar att den är en verklig ändringsdag per rad, med tusentals kunder samma dag vid vissa
tillfällen. Ett jobb som har stått still stämplar gamla ändringar som nya. Eftersom kunden skickas utan namn och adress
([beslut 108]) påverkar det bara ordningen i kundvyn. Med tidpunkten för den första körningen skulle alla fakturor i
fönstret få samma `sourceModified` och ligga överst i kundvyn tills de ändras eller lämnar fönstret.

## Beslut 110: Fakturor till kunder med adresskydd publiceras inte

invoice-cache läser inte fakturor till kunder med adresskydd ur Raindance: fakturor till kunder vars namn börjar med
`Adresskydd`, och i R2 också fakturor med kundreskontratypen `A6` eller `A7` ([§11.8]). Kundreskontratypen står på
fakturan och inte på kunden. En faktura som filtret börjar ta bort, t.ex. när kunden byter namn till `Adresskydd`,
försvinner ur cachen och publiceras som `DELETE`. Det avviker från princip 6 i [§2], där uppgifter om personer med
skyddad identitet sparas och skyddsnivån visas, och från [§11.1] punkt 6, där en publicerare som vet att en part är
skyddad skickar den med `protection`. En kund med adresskydd saknar därför sina fakturor i kundvyn.

**Valdes bort:**

- Att läsa fakturorna och skicka kunden med `protection`.
- Att i R2 filtrera bort alla fakturor till en kund som har en faktura med `A6` eller `A7`.

**Skäl:** invoice-caches API lämnar inte ut fakturor till kunder med adresskydd, och API:t ska inte ändras. Om cachen
sparade fakturorna skulle den behöva dölja dem i sitt eget API, annars skulle api-service-invoices börja få dem. I
produktion har ingen kund i R2 med en faktura av typen `A6` eller `A7` andra fakturor inom fönstret, utom de som
namnfiltret tar bort. Ett filter på kunden skulle därför inte ta bort fler fakturor.

## Beslut 111: Fakturanumret är fakturans nyckel, och R2 går före RK

Fakturans nyckel i invoice-cache och dess `objectId` är fakturanumret `NR`, som är unikt inom varje kundreskontra. En
faktura som finns i både RK och R2 läses bara från R2, men behåller RK:s filnamn ([§11.8]).

**Valdes bort:**

- Reskontran och fakturanumret som nyckel.
- RK:s rad när fakturan finns i båda.
- R2:s filnamn när fakturan finns i båda.

**Skäl:** I produktion fanns 26 098 fakturanummer inom fönstret i både RK och R2. Alla hade samma fakturadatum och
nästan alla samma belopp men olika `KUNDID`, och R2:s äldsta faktura är från februari 2024. Det är alltså samma
fakturor, som flyttades till R2 vid bytet. Med reskontran i nyckeln skulle varje sådan faktura synas två gånger. Efter
bytet hanteras fakturan i R2. Filnamnet är `Faktura_<NR>_to_<KUNDID>.pdf`, och PDF:erna för de flyttade fakturorna
ligger på Samba med RK:s `KUNDID`. I december 2026 fanns ingen PDF med R2:s `KUNDID` i namnet. Med R2:s filnamn skulle
PDF:erna för de flyttade fakturorna inte gå att hämta.

## Beslut 112: En gemensam exchange för alla källor

Alla källor publicerar på samma exchange, `api-fabriken.crm-object`. Exchangen bär meddelandekontraktet i [§3.1], som
party-overview äger ([beslut 76]), men exchangen själv ägs inte av någon tjänst. Publicerare och konsumenter är
många-till-många: varje publicerare av kontraktet publicerar på exchangen, och varje tjänst som lyssnar binder en egen
kö till den. party-overview har en kö, `api-fabriken.party-overview.crm-object`. Topologin deklareras i
rabbitmq-topology-repot, inte i tjänsternas egen driftkonfiguration ([§3.2]).

**Valdes bort:**

- En exchange per publicerare och en kö per källa, deklarerade i varje tjänsts driftkonfiguration.
- En dead letter-kö per källa, med en headers-exchange som dead letter-exchange som routar på `cloudEvents:source`.

**Skäl:** Exchangen delas av alla som publicerar och alla som lyssnar, så ingen enskild tjänst äger den. En ny
publicerare blir en rad i kontraktet, och en ny konsument en egen kö på samma exchange. party-overview behöver ingen ny
kö för en ny källa, bara källans namn i `integration.sources`. Priset är att alla källor står still när ett meddelande
görs om, och att en grundladdning köar framför de andra källornas ändringar ([§13.3]). En källa kan inte heller pausas
hos party-overview, bara hos publiceraren, och dead letter-kön har alla källors meddelanden ([§12.1], [§12.2]). En dead
letter-kö per källa skulle kräva ändringar i rabbitmq-topologys chart och en kö och ett larm per källa. Versionsvakten
gör att en flytt av alla källors dead letters tillbaka till kön nästan alltid är ofarlig ([§3.4]).

## Beslut 113: Källornas kö rymmer en grundladdning

rabbitmq-topologys förval för alla köers policy (`queuePolicy` i `values.yaml`) är `max-length: 1000000` och
`max-length-bytes: 2147483648` (2 GiB), och party-overviews kö får gränserna därifrån ([§3.2]).

**Valdes bort:**

- Förvalet 100 000 meddelanden och 256 MiB.
- Gränser per konsument i rabbitmq-topology, så att bara källornas kö får de högre gränserna.

**Skäl:** Alla källors grundladdningar går genom samma kö. SupportManagements är cirka 800 000 meddelanden och
fakturornas cirka 250 000 ([§13.3]). Med 100 000 blir kön full, och sedan får varje publicering från alla källor en
nack. De andra källornas ändringar blir då liggande i deras outboxar tills grundladdningen är tillämpad. 2 GiB ger cirka
2 KB per meddelande vid gränsen. Gränser per konsument skulle kräva en ny nyckel i chartet för en enda kö. Priset är att
varje kö, också dead letter-köerna, kan ta upp 2 GiB på brokerns disk. Blir det ett problem läggs gränser per konsument
till då.

## Beslut 114: crm-object behåller alternate exchange

Kontraktet `contracts/crm-object.yaml` har `kind: events`, som andra händelsekontrakt i rabbitmq-topology. Exchangen
`api-fabriken.crm-object` har därför alternate exchange `api-fabriken.unroutable` ([§3.2]). Ett meddelande som inte
matchar någon bindning hamnar där, och publiceraren får ett ack. Relayn tar bort raden ur outboxen, och meddelandet
finns bara kvar i `api-fabriken.unroutable`, i högst sju dagar och kortare när den kön är full ([§13.3]).

**Valdes bort:**

- `kind: commands`, utan alternate exchange, så att meddelandet returneras och ligger kvar i outboxen.
- En nyckel i rabbitmq-topologys chart som styr alternate exchange separat från `kind`.

**Skäl:** Meddelandena är händelser. De säger att något redan har hänt i källan. Ett kommando är en begäran till en
bestämd mottagare, och med `commands` skulle kontraktet säga fel sak om meddelandena och få det som chartet senare
lägger i `commands`. Ett meddelande hamnar i `api-fabriken.unroutable` bara när ingen kö alls är bunden till exchangen,
och party-overview binder `#`. Det händer i praktiken bara när party-overviews kö saknas, och då behövs en republish
ändå. Outboxen i [beslut 20] skyddar fram till att brokern har tagit emot meddelandet. En nyckel i chartet för det här
fallet ger mer att underhålla än den sparar.

## Beslut 115: Relayn avbryter körningen vid första misslyckade publicering

En relay som får ett `AmqpException` när den publicerar avbryter körningen. Det gäller ett `RabbitPublishException` från
dept44, vilken orsak det än har (`NACKED`, `RETURNED`, `TIMEOUT`, `BLOCKED` eller `INTERRUPTED`), och ett annat
`AmqpException`, som `Dept44RabbitPublisher` kastar när meddelandet inte alls kunde skickas, t.ex. när brokern inte går
att nå. `RabbitPublishException` ärver `AmqpException`. Raderna ligger kvar i outboxen, och nästa körning börjar om från
den äldsta ([§11.1]). Det gäller alla publicerare, också byggr-integrator och invoice-cache.

Körningen efter commit och den schemalagda körningen tar samma ShedLock-lås, och en körning efter commit hoppas över
när låset är taget. Efter en avbruten körning hoppar podden över körningarna efter commit i ett
schemaläggningsintervall, så att det bara är den schemalagda körningen som försöker igen. byggr-integrator och
invoice-cache körs bara schemalagt ([beslut 20]).

**Valdes bort:**

- Att försöka med alla väntande objekt i varje körning.
- Att bara avbryta vid `NACKED` och `RETURNED`, och fortsätta med nästa rad vid `TIMEOUT` och `BLOCKED`.
- Att bara avbryta vid `RabbitPublishException`.
- Att party-overview är den enda konsumenten av `crm-object`.
- En körning efter varje commit utan lås och utan paus efter ett fel.
- En körning efter commit i taget per pod, med ett lås i minnet och en begränsad executor.

**Skäl:** Ett sådant fel betyder nästan alltid att brokern, förbindelsen eller en kö har problem, inte meddelandet. Fler
försök i samma körning gör det bara värre. Vid `TIMEOUT` väntar varje rad 5 s på bekräftelsen medan relayn håller
objektets lås, och vid `BLOCKED` misslyckas varje rad på samma sätt. När brokern inte går att nå väntar varje objekt
på ett anslutningsförsök, också det medan relayn håller objektets lås. När en av flera konsumenters köer är full har de
andra köerna ändå fått meddelandet, och varje nytt försök ger dem en kopia ([§13.3]). Att begränsa `crm-object` till en
konsument skulle gå emot [beslut 112]. Undantaget är ett meddelande som är större än brokerns `max_message_size`, 16 MiB
som förval. Brokern stänger då kanalen, och dept44 ger `NACKED` vid varje körning. Raden stoppar publicerarens alla
objekt tills den hanteras för hand, och health-indikatorn för den äldsta raden larmar ([§11.1]). Att avbryta körningen
räcker inte när en körning startar efter varje commit. Varje commit skulle då göra ett nytt försök med den äldsta
raden medan felet varar, och vid `TIMEOUT` skulle körningarna köa i tjänstens executor snabbare än de blir klara.
Sökindexets relay gör på samma sätt ([§6.2]). Ett lås i minnet skulle bara gälla en pod.

## Beslut 116: Lyssnaren hoppar över en källa den inte känner

Lyssnaren kontrollerar källan först. Är `cloudEvents:source` inte en källa i `integration.sources` ackar lyssnaren
meddelandet utan att tillämpa det, kontrollera de andra headrarna eller läsa kroppen ([§3.1]). Källans namn loggas på
WARN första gången efter start, tvättat med dept44:s `LogUtils.sanitizeForLogging` och kortat till 64 tecken, den
längsta tillåtna längden för ett källnamn ([§12]). Lyssnaren minns högst 100 okända namn sedan start. När gränsen är
nådd loggar den det en gång på WARN och loggar sedan inga fler okända källor förrän podden startas om. Ett meddelande
som saknar `cloudEvents:source`, eller har ett blankt värde, dead-letteras, som när en annan obligatorisk header saknas.
En publicerare vars källnamn blev tomt syns då i dead letter-kön i stället för att tappa sina meddelanden.

**Valdes bort:**

- Att dead-lettera meddelandet.
- En regel om att varje publicerare på `api-fabriken.crm-object` står i `integration.sources`.
- En lista med källor som hoppas över, medan andra okända källor dead-letteras.
- En WARN för varje meddelande.
- Att minnas alla okända namn och logga dem som de är.

**Skäl:** party-overviews kö binder `#` och får alla källors meddelanden ([beslut 112]). En publicerare som bara en
annan konsument vill ha skulle annars fylla party-overviews dead letter-kö. När den är full stannar kön, och
publiceringarna på exchangen nackas ([§13.3]). Dess meddelanden kan följa en senare version av kontraktet, t.ex. med ett
nytt enum-värde, så kroppen läses inte förrän källan är känd. Brokern kan inte sortera på källa, eftersom källan bara
står i en header. En regel skulle binda alla konsumenter till party-overviews källor, och en lista måste ändras i
party-overview för varje ny publicerare. En WARN per meddelande skulle fylla loggen med andra konsumenters trafik.
dept44-starterns loggrad på INFO skrivs ändå för varje meddelande, också för ett som hoppas över, med producentens
`X-Sent-By` i MDC-fältet `sent_by`, som PII-maskningen inte rör ([§13.3]). Headern kontrolleras inte, och CloudEvents
tillåter en källa per objekt, t.ex. `/errands/123`. Utan tak skulle varje sådant meddelande ge en WARN, och mängden
skulle växa så länge podden körs. Ett värde som loggas som det är kan med en radbrytning se ut som en egen loggrad.
Priset är att en källa med ett felstavat namn, eller som publicerar innan dess rad är driftsatt, tappar sina
meddelanden, och att det bara syns som en WARN ([§13.3]). Den syns inte alls om 100 andra okända namn redan har loggats
sedan start.

## Beslut 117: En källa pausas med en brytare för relayn

Varje publicerare har egenskapen `integration.party-overview.outbox-publisher.enabled`, med `true` som förval. Med
`false` körs relayn inte, men outbox-raderna skrivs ändå, och när egenskapen slås på igen publiceras de i ordning
([§11.1]). Det är så en källa pausas ([§12.2]).

**Valdes bort:**

- Ingen paus per källa. Publiceraren stänger av RabbitMQ, och en grundladdning hämtar det som missades.
- Att ta bort publicerarens write-rättighet i rabbitmq-topology.
- En actuator eller ett REST-anrop som slår av och på relayn utan driftsättning.

**Skäl:** En källa behöver pausas t.ex. medan ett fel som dead-letterar dess meddelanden rättas. party-overview kan inte
pausa en källa själv, eftersom alla källor delar en kö ([beslut 112]). `dept44.rabbitmq.enabled=false` räcker inte. Hos
invoice-cache slutar den också skriva rader för nya och ändrade fakturor, så de ändringarna publiceras aldrig ([§11.8]).
En grundladdning efter varje paus tar lång tid, för SupportManagement cirka 800 000 ärenden. Att ta bort
write-rättigheten kräver att tjänsten tas bort ur kontraktet, och en tjänst som inte finns i något kontrakt måste också
bort ur `services.yaml`. Då raderas AMQP-användarens secret, och publicerarens pod startar inte. En brytare i minnet
gäller bara en pod och släpps vid en omstart, och ett tillstånd i databasen skulle kräva en tabell i varje publicerare.
En ändring i driftkonfigurationen tar några minuter men gäller alla repliker och finns kvar efter en omstart.

## Beslut 118: Ändringskön får ett eget kontrakt med `kind: events`

Ändringskön för företag och personer deklareras i rabbitmq-topology, i ett eget kontrakt med förvaltarens tjänst som
publicerare och party-overview som konsument ([§3.2]). Kontraktet har `kind: events`, så exchangen har alternate
exchange `api-fabriken.unroutable`, som `crm-object` ([beslut 114]).

**Valdes bort:**

- `kind: commands`, så att ett meddelande som inte matchar någon bindning returneras till förvaltaren.
- En kö i party-overviews driftkonfiguration, bunden till en exchange som förvaltaren äger.

**Skäl:** Meddelandena säger att något har hänt med ett företag eller en person och är händelser, som i [beslut 114].
Ett meddelande hamnar i `api-fabriken.unroutable` bara när ingen kö är bunden, i praktiken när party-overviews kö
saknas. Ändringsflödet har ingen republish, men den nattliga kontrollen hämtar en saknad profil och hämtar om varje
profil inom `protection.profile-refresh-interval` ([beslut 59]). rabbitmq-topology deklarerar alla köer och exchanges i
`api-fabriken`, och ingen tjänst får configure ([beslut 112]). Priset är att förvaltaren måste publicera i
`api-fabriken` och stå i rabbitmq-topologys `services.yaml` ([§13.1]).

## Beslut 119: Sökindexets larm ger RESTRICTED

`OpenSearchHealthIndicator` är `RESTRICTED`, inte `DOWN`, när sökindexet behöver ses över ([§6.2]):

- när OpenSearch inte svarar, klustret är rött eller indexet saknas
- när en kund inte har kunnat indexeras på fem försök
- när en rad i kön har väntat längre än `search.relay.unhealthy-after`, räknat från slutet av en reindexering som höll
  relayns lås under tiden
- när den senaste reindexeringen har `FAILED` eller `INTERRUPTED`
- när podden inte kunde uppdatera indexets mappning efter starten, tills en senare reindexering är klar

Indikatorn är `DOWN` bara när kön eller jobben inte går att läsa ur databasen.

Dessutom är det schemalagda relay-jobbets egen indikator i dept44 `RESTRICTED` när tre schemalagda körningar i rad i
samma pod har avbrutits för att OpenSearch eller databasen inte går att använda, tills en körning går igenom. Ett
enstaka avbrott, t.ex. ett 429, larmar alltså inte. Indikatorn sätts utan undantag, eftersom dept44 annars skulle logga
en stacktrace var tionde sekund så länge avbrottet varar.

**Valdes bort:**

- `DOWN`, som för dead letters ([beslut 31]).
- Att relay-jobbets indikator blir `RESTRICTED` redan vid den första avbrutna körningen.
- Att bara larma på `attempts ≥ 5`, så att en relay som står still eller en misslyckad reindexering bara syns i loggen.

**Skäl:** Samma som i [beslut 96]. Ett fel i sökindexet kan vara i timmar, t.ex. tills disken har fått mer plats eller
en reindexering har körts. Vore tjänsten `DOWN` under tiden skulle ett dead letter eller en broker som inte svarar inte
ändra den samlade statusen, och inget larm skulle gå till Slack. Resten av tjänsten fungerar utan sökningen, och `DOWN`
skulle dessutom ge 503 på `/actuator/health`. En relay som stannar för att OpenSearch inte tar emot skrivningar, t.ex.
vid ett `cluster_block_exception` när disken är full eller 429 på varje omgång, räknar inga försök, så ingen rad når
`attempts ≥ 5`. En reindexering som har misslyckats efter att kön tömdes har lämnat ett ofullständigt index, och inget i
kön visar det. Priset är detsamma som i [beslut 96]: medan sökindexet är `RESTRICTED` larmar inte en oklassad partsroll
eller ett misslyckat schemalagt jobb för sig.

## Beslut 120: Outboxens klasser och inställningar heter lika hos alla publicerare

Alla publicerare använder samma namn för outboxens delar: `PartyOverviewOutboxWriter` skriver raderna,
`PartyOverviewOutboxPublisher` publicerar dem och `PartyOverviewOutboxPublisherRunner` startar publiceringen.
Inställningarna ligger under `integration.party-overview.outbox-publisher` ([§11.1]). Dokumentationen kallar fortfarande
den del som publicerar för relayn, som i outbox-mönstret.

**Valdes bort:**

- `PartyOverviewRelay`, och inställningar under `integration.party-overview.relay`.
- `PartyOverviewPublisher`.

**Skäl:** Flera tjänster får samma mönster, och den som kan en av dem ska hitta i de andra. Namnet relay säger inte att
det är den klassen som publicerar meddelandena. `PartyOverviewPublisher` ser ut som något servicemetoderna anropar
direkt, och i SM är `ProcessEventPublisher` klassen som skriver till outboxen. Inget är driftsatt, så ett namnbyte
kostar minst nu.

## Beslut 121: Bara nekad åtkomst avslutar ett pass i den nattliga kontrollen

Ett pass avslutas när Citizen eller LegalEntity svarar 401 eller 403, eller när tjänsten nekas en token. Vid ett annat
4xx körs resten av passet. Svarar LegalEntity så hoppas bara det företaget över. Svarar Citizen 400 på en batch delas
anropet i två tills de personer som ger felet är hittade, så att övriga personer kontrolleras. Antalet delningar per
körning är begränsat. Svarar Citizen med ett annat 4xx hoppas de personer över som anropet gällde ([§5.4]).

**Valdes bort:**

- Att varje 4xx avslutar passet.
- Att hela batchen hoppas över när Citizen svarar 400.
- Att slå upp personerna en och en efter ett 400.

**Skäl:** Nekad åtkomst gäller alla anrop, så det är meningslöst att fortsätta. Ett annat 4xx gäller det som anropet
frågade efter. Avslutade det passet skulle en enda kund som alltid får 4xx hindra att de kunder och personer som kommer
efter den kontrolleras, natt efter natt. På samma sätt skulle en enda person som ger 400 hindra att upp till 99 andra i
batchen kontrolleras, och de kan ha fått skyddad identitet. Att halvera hittar en person av 100 med högst 14 extra
anrop. Gränsen för delningarna gör att ett fel som gäller alla anrop, t.ex. ett ändrat API, inte mångdubblar dem.

## Beslut 122: Den nattliga kontrollen namnger den kund eller person som ger ett fel

När en enskild kund eller person ger ett fel i den nattliga kontrollen står dess partyId i jobbets felmeddelande. Det
syns i loggen och i detaljerna för jobbets health-indikator, och därmed i Spring Boot Admin ([§12.3]). De första tio
tas med. Personerna i en batch som faller av ett annat skäl, eller som Citizen inte svarade för, namnges inte.

**Valdes bort:**

- Att bara visa antalet fel, utan partyId.
- Att visa id:t på raden i databasen i stället för partyId.

**Skäl:** Det är en avvägning. partyId räknas som personuppgift i applikationsloggar ([§2]), men utan det går det inte
att se vem som gav felet, och den personens skydd kontrolleras inte förrän felet är åtgärdat. Bara den som själv ger
ett fel namnges, så det blir få. Radens id kräver en sökning i databasen innan felet går att undersöka hos Citizen.

## Beslut 123: Sökningen hämtar kundernas id och läser träffarna själv

Sökningen hämtar bara kundernas `id` ur OpenSearch, med en `EntityManager` utan transaktion. Träffarna läses sedan ur
databasen i en egen read-only-transaktion, med en fråga per tabell och i OpenSearchs ordning ([§6.2]).

**Valdes bort:** Att Hibernate Search laddar träffarna som entiteter i samma transaktion som sökningen.

**Skäl:** En transaktion håller en databasanslutning från början. Den skulle då vara upptagen medan OpenSearch svarar,
upp till `search.timeout`, och när OpenSearch är långsamt skulle sökningarna kunna ta poolens anslutningar från
lyssnarna, de schemalagda jobben och resten av REST ([§12]). Träffen behöver också mer än kundens rad: personen i
`registry_person`, adresserna och kontaktpersonernas nivåer, som ändå läses med egna frågor för hela sidan.

## Beslut 124: Begränsade ärenden i SM publiceras maskerade

Ett ärende i SupportManagement med begränsad åtkomst publiceras som ett maskerat `UPDATE` med
`object.restricted = true`. Begränsningen ger aldrig i sig ett `DELETE`, men ett ärende som inte ska synas av ett annat
skäl publiceras som `DELETE` också när det är begränsat ([§11.2]). party-overview maskerar hela objektet ([§3.5]):

- Varje engagemang i objektet finns kvar med referens, status och titeln `Begränsad åtkomst`, också hos parter som inte
  är ärendeägare. De har ingen kategori, inga datum från källan och inga kontaktrader.
- Historiken döljs för alla, också den som sparades före begränsningen. Den raderas inte och visas igen när
  begränsningen hävs.
- Kundens namn och adresser ändras inte, skyddet från källan står kvar och inga engagemang tas bort.
- Den tekniska loggen lämnar inte ut versionen för ett maskerat meddelande, och meddelandet ändrar inte
  `sourceModified` på ett engagemang som finns.

Markeringen för känsligt ärende publiceras som `object.sensitive` och visas på engagemangen, men aldrig för ett
begränsat ärende. Namespaces med åtkomstkontroll publiceras fortfarande inte alls ([beslut 51]).

**Valdes bort:**

- Att publicera `DELETE`, som för sekretessärenden i Casedata ([beslut 34]).
- Att ta bort engagemangen för parter som inte är ärendeägare.
- Att låta historiken från före begränsningen synas.
- En egen version och en egen tidpunkt för de maskerade meddelandena.

**Skäl:** Verksamheten kräver att ett begränsat ärende syns i kundvyn, men maskerat, och att kopplingarna till
parterna syns för alla. Ett `DELETE` tar bort ärendet ur kundvyn. Raderas ett engagemang raderas dess historik för gott,
eftersom källan inte skickar gamla aktiviteter igen. Den gamla historiken beskriver ärendet och skulle visa det som
begränsningen döljer. Versionen ökar vid varje ändring av ärendet, så tillsammans med tidpunkten visar den hur ofta och
när någon arbetar med det. En egen version och tidpunkt måste SupportManagement lagra och hålla i ordning mot den
vanliga versionen. party-overview behöver bara låta bli att visa dem.

[§4.2]: 04-datamodell.md#42-gemensamt-för-alla-tabeller
[§5.3]: 05-synlighet-och-kunddata.md#53-kunder-kontaktpersoner-och-kontaktuppgifter
[§5.4]: 05-synlighet-och-kunddata.md#54-skyddad-identitet
[§6.2]: 06-rest-api.md#62-kundsökning-opensearch
[§8.2]: 08-teknisk-logg.md#82-radering-av-den-tekniska-loggen
[§11.5]: 11-publicerare.md#115-casedata-errand-källan-case_data
[§12.1]: 12-drift.md#121-larm-för-dead-letter-köer
[§11.4]: 11-publicerare.md#114-contract-contract
[beslut 15]: #beslut-15-partsrollerna-avgör-vem-som-är-kund-och-kontaktperson
[beslut 21]: #beslut-21-namn-och-adress-nyast-vinner
[beslut 19]: #beslut-19-supportmanagement-publicerar-bara-namespaces-med-opt-in
[beslut 34]: #beslut-34-casedata-publicerar-ärenden-och-sekretessärenden-som-delete
[beslut 37]: #beslut-37-casedata-publicerar-bara-sbk_mex-tills-vidare
[beslut 48]: #beslut-48-okänd-skyddsstatus-när-citizen-inte-svarar
[beslut 27]: #beslut-27-skyddad-identitet-med-tre-nivåer
[beslut 41]: #beslut-41-tolkningen-av-citizens-skyddsflaggor
[§3.6]: 03-meddelanden.md#36-kundradering
[§9]: 09-kodstruktur.md
[beslut 6]: #beslut-6-en-notering-på-en-okänd-kund-skapar-kunden
[beslut 61]: #beslut-61-noteringar-ändras-med-optimistisk-låsning
[beslut 65]: #beslut-65-verksamheter-lägger-till-egna-kontaktpersoner-via-rest
[§4.3]: 04-datamodell.md#43-tabellerna
[§11.2]: 11-publicerare.md#112-supportmanagement-errand
[§11.3]: 11-publicerare.md#113-party-assets-asset
[beslut 50]: #beslut-50-party-assets-publicerar-bara-asset-typer-på-en-vitlista
[beslut 51]: #beslut-51-namespaces-med-åtkomstkontroll-i-sm-publiceras-inte
[beslut 53]: #beslut-53-skyddet-från-customer-meddelanden-lagras-per-källa
[§7.1]: 07-integrationer.md#71-uppslag-av-partyid
[§7.2]: 07-integrationer.md#72-citizen-och-legalentity
[§13.3]: 13-risker-och-oppna-fragor.md#133-risker
[beslut 52]: #beslut-52-kontaktpersoner-kontrolleras-mot-skyddad-identitet
[§3.1]: 03-meddelanden.md#31-krav-på-det-gemensamma-formatet
[§3.5]: 03-meddelanden.md#35-tillämpning
[§3.7]: 03-meddelanden.md#37-felhantering
[§12]: 12-drift.md
[§6]: 06-rest-api.md
[beslut 24]: #beslut-24-uppslag-på-personnummer-eller-organisationsnummer
[beslut 46]: #beslut-46-sökfrågan-skickas-i-kroppen
[beslut 95]: #beslut-95-partsrollerna-läses-och-ersätts-som-hela-listor
[beslut 99]: #beslut-99-api-designen-följer-rest-på-nivå-2
[§5.2]: 05-synlighet-och-kunddata.md#52-namn-och-adress
[beslut 58]: #beslut-58-företagsuppgifter-lagras-i-en-egen-profil
[§5.5]: 05-synlighet-och-kunddata.md#55-företagsuppgifter
[beslut 54]: #beslut-54-enskilda-firmor-kontrolleras-mot-folkbokföringen
[beslut 64]: #beslut-64-den-nattliga-kontrollen-väntar-efter-404-från-legalentity
[beslut 60]: #beslut-60-den-tekniska-loggen-gallras-efter-en-lagringstid
[§13.1]: 13-risker-och-oppna-fragor.md#131-öppna-frågor
[§6.1]: 06-rest-api.md#61-endpoints
[beslut 30]: #beslut-30-de-administrativa-endpoints-ligger-i-samma-api
[§5.1]: 05-synlighet-och-kunddata.md#51-synlighet-per-namespace
[beslut 7]: #beslut-7-synlighet-för-engagemang-kontaktuppgifter-och-noteringar
[§3.2]: 03-meddelanden.md#32-topologi
[§11.1]: 11-publicerare.md#111-gemensamt-för-alla-publicerare
[beslut 26]: #beslut-26-supportmanagement-publicerar-inte-utkast
[beslut 14]: #beslut-14-tre-sätt-att-radera-en-kund
[beslut 69]: #beslut-69-den-nattliga-kontrollen-raderar-kunder-utan-innehåll
[beslut 70]: #beslut-70-ett-företags-funktionärer-blir-kontaktpersoner
[beslut 22]: #beslut-22-kontaktuppgifter-lagras-per-engagemang
[§11.6]: 11-publicerare.md#116-contactsettings-contact_setting
[§5.6]: 05-synlighet-och-kunddata.md#56-kontaktinställningar
[beslut 71]: #beslut-71-kontaktinställningarna-sparas-för-alla-med-partyid
[beslut 72]: #beslut-72-sni-kodernas-sökväg-kommer-från-legalentity-och-lagras-som-ett-träd
[beslut 73]: #beslut-73-etiketter-finns-i-en-katalog-som-kunden-pekar-på
[§5.7]: 05-synlighet-och-kunddata.md#57-etiketter
[§8.1]: 08-teknisk-logg.md#81-utfall-i-den-tekniska-loggen
[§3.4]: 03-meddelanden.md#34-versionsmatrisen
[§12.2]: 12-drift.md#122-larm-för-oklassade-partsroller
[§2]: 02-principer.md
[§1]: 01-oversikt.md
[§11.7]: 11-publicerare.md#117-byggr-via-byggr-integrator-errand-källan-byggr
[beslut 16]: #beslut-16-personnummer-och-organisationsnummer-mappas-till-partyid
[beslut 20]: #beslut-20-transaktionell-outbox-hos-varje-publicerare
[beslut 23]: #beslut-23-contract-och-party-assets-publicerar-utan-namespace
[beslut 56]: #beslut-56-party-overview-anropar-inte-api-service-party
[beslut 57]: #beslut-57-en-kund-kan-ha-flera-adresser-och-en-kontaktperson-har-en
[beslut 74]: #beslut-74-en-radering-publiceras-alltid
[beslut 82]: #beslut-82-byggr-integrator-slår-upp-partyid-via-api-service-party
[beslut 87]: #beslut-87-byggr-integrators-outbox-avviker-från-111
[beslut 86]: #beslut-86-byggrs-sourcemodified-är-ärendets-datum
[beslut 83]: #beslut-83-byggr-integrator-skickar-bara-intressenter-med-roller-på-en-vitlista
[beslut 90]: #beslut-90-folkbokföringens-status-lagras-en-gång-per-person
[beslut 92]: #beslut-92-rader-skapas-med-spring-data-och-en-samtidig-dubblett-görs-om
[beslut 31]: #beslut-31-dead-letter-köer-utan-ttl-med-larm
[beslut 96]: #beslut-96-en-oklassad-partsroll-ger-restricted
[§3.3]: 03-meddelanden.md#33-flödet-genom-tjänsten
[beslut 97]: #beslut-97-den-nattliga-kontrollen-har-ett-eget-larm
[§12.3]: 12-drift.md#123-larm-för-den-nattliga-kontrollen
[beslut 101]: #beslut-101-en-raderad-kund-får-en-tombstone-i-30-dagar
[beslut 98]: #beslut-98-en-sida-skrivs-ut-som-spring-datas-pagedmodel
[§10]: 10-teststrategi.md
[§11.8]: 11-publicerare.md#118-invoice-cache-invoice
[beslut 84]: #beslut-84-byggr-integrator-publicerar-bara-ärendetyper-på-en-vitlista
[beslut 107]: #beslut-107-invoice-caches-outbox-avviker-från-111
[beslut 108]: #beslut-108-invoice-cache-slår-upp-partyid-och-skickar-kunden-utan-namn-och-adress
[beslut 109]: #beslut-109-invoice-caches-sourcemodified-är-tidpunkten-då-ändringen-upptäcks
[beslut 104]: #beslut-104-invoice-cache-publicerar-raindances-kundfakturor
[beslut 112]: #beslut-112-en-gemensam-exchange-för-alla-källor
[beslut 76]: #beslut-76-meddelandeformatet-definieras-i-ett-asyncapi-dokument
[beslut 116]: #beslut-116-lyssnaren-hoppar-över-en-källa-den-inte-känner
[beslut 59]: #beslut-59-ändringskön-uppdaterar-företagsprofilen-och-kontrollerar-personers-skydd
[beslut 114]: #beslut-114-crm-object-behåller-alternate-exchange

