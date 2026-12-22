# 13. Risker och öppna frågor

Del av [arkitekturen för party-overview](README.md).

## 13.1 Öppna frågor

| #  |                                                                                                                                                 Fråga                                                                                                                                                 |                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                 Förslag tills den är besvarad                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  |
|----|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 1  | Får Casedatas namespaces `SBK_PARKING_PERMIT` och `ANGE_PARKING_PERMIT` publiceras, och party-assets parkeringstillstånd för rörelsehindrade (`PARKINGPERMIT`, `PARKING_PERMIT`)? Parkeringstillstånd och färdtjänst kan avslöja hälsorelaterade förhållanden, och engagemang syns för hela kommunen. | Nej, inte förrän dataskyddsombudet har svarat ([beslut 37], [beslut 50]).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| 2  | Ändringskön för företag och personer finns inte ännu, och dess meddelandemodell är inte fastställd ([§5.5]). Vem förvaltar den, och vad heter kontraktet i rabbitmq-topology?                                                                                                                         | Kraven i [§5.5]: partyId, partens typ, vad som har hänt och ett id per meddelande, enligt CloudEvents ([beslut 62]). C14, C15 och T3 kan inte avslutas innan kön finns. Förvaltarens tjänst publicerar i `api-fabriken` och står i rabbitmq-topologys `services.yaml`, eftersom kontraktet deklareras där. Kontraktet har `kind: events`, så ett meddelande hamnar i `api-fabriken.unroutable` om party-overviews kö saknas ([beslut 118]). Förvaltarens publicerare använder publisher confirms och behåller och skickar om ett meddelande som nackas, eftersom kön har `reject-publish` ([§3.2]). Utan confirms kastar brokern meddelandet tyst när kön är full, och ett tappat meddelande om ett företag lagas inte av den nattliga kontrollen ([§5.5]). En full ändringskö nackar också förvaltarens publiceringar till exchangens andra konsumenter. Tills dess skrivs profilen när kunden skapas och av den nattliga kontrollen, som hämtar en saknad profil och hämtar om varje profil en gång per `protection.profile-refresh-interval` ([beslut 59]). |
| 3  | Hur länge ska den tekniska loggen sparas ([beslut 60])?                                                                                                                                                                                                                                               | Fem år, tills arkivfunktionen och dataskyddsombudet har svarat.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| 4  | Kan LegalEntity ge företagets egna SNI-koder, rangordnade som i SCB:s företagsregister?                                                                                                                                                                                                               | Fråga LegalEntitys förvaltare. Tills dess räknas koderna fram ur arbetsställenas ([§5.5]).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| 5  | Kan LegalEntity ge varje SNI-kods sökväg, med kod och namn för varje nivå från avdelningen till koden (F3)? Ger LegalEntity koderna i SNI 2025, som gäller sedan december 2025?                                                                                                                       | Fråga LegalEntitys förvaltare, tillsammans med fråga 4. Tills dess har alla koder en tom sökväg ([§5.5]), och C18 kan inte avslutas. Trädet följer den version som LegalEntity ger ([beslut 72]).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| 6  | Vilka uppgifter om kunderna ska gallras, och efter hur lång tid?                                                                                                                                                                                                                                      | Inga kunduppgifter gallras på ålder, utom tombstones för `CUSTOMER` i `source_object`, som har kundens partyId och gallras efter 30 dagar ([beslut 101]). Alla tabeller har `created`, och de vars rader ändras också `modified`, så att kandidaterna kan väljas ut när reglerna finns ([beslut 77]). Den tekniska loggen gallras efter sin lagringstid ([beslut 60]).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| 7  | Vad innehåller `identity.code`, `identity.type` och `relations[]` i LegalEntitys engagemangsanrop, `GET /{municipalityId}/engagements/organization/{organizationNumber}`? Funktionärerna hämtas därifrån, eftersom `officers` i svaret för företaget är fritext ([beslut 70]).                        | C3 verifierar det i testmiljön. Är `identity.code` inte funktionärens personnummer eller organisationsnummer tas [beslut 70] upp igen innan C3 görs klar ([§5.5]).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 8  | Får ByggR:s ärendetyper publiceras, och får en anmälare (`ANM`) synas som part? Engagemangen syns för hela kommunen ([§11.7]).                                                                                                                                                                        | Nej, inte i produktion förrän dataskyddsombudet har svarat. Startlistorna i [§11.7] gäller i testmiljön, och svaret ändrar bara byggr-integrators konfiguration ([beslut 83], [beslut 84]).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| 9  | Vilken information om fakturan ska meddelandet bära, och hur ([§11.8])? Allt utöver de generiska fälten i `object` strider mot princip 1 i [§2] och [beslut 3], där party-overview bara sparar envelope-data och hämtar resten från källan.                                                           | Hålls öppen tills beställaren har utrett den. Förslaget är bara de generiska fälten, med `reference` som fakturanummer, `status` som betalstatus, `validFrom` som fakturadatum och `validTo` som förfallodatum. Frontend hämtar detaljerna från invoice-cache med `objectId`, som för andra källor ([§11.8]). Det som de generiska fälten inte täcker är beloppet i kundvyns lista. Det hämtar frontend antingen för en hel sida i ett anrop med flera fakturanummer, eller så står det i meddelandet. Alternativen är en lista med nycklar och värden, som party-overview sparar och lämnar ut utan att tolka, och ett typat fakturablock. Aktiviteter som `STATUS_CHANGED` ingår i frågan. C21, IC2 och IC3 påbörjas inte innan frågan är besvarad.                                                                                                                                                                                                                                                                                                          |
| 10 | Får fakturor till privatpersoner och enskilda firmor publiceras till party-overview? En enskild firma har ägarens personnummer, och engagemangen syns för hela kommunen ([§11.8]).                                                                                                                    | Nej, inte i produktion förrän dataskyddsombudet har svarat. Ett nej till privatpersoner ändrar bara vilka partstyper som står i invoice-caches konfiguration ([beslut 104]). En enskild firma skickas som `ENTERPRISE`, som i de andra källorna ([§11.1]), så ett nej till enskilda firmor kräver en ändring i invoice-cache innan IC2 publicerar i produktion.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |

## 13.2 Förutsättningar före driftsättning

|                                                                                                                                      Förutsättning                                                                                                                                       |                                                                            Behövs för                                                                             |
|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| party-overviews applikation i WSO2 är registrerad som behörig för `ShowClassified=true` i Metakatalogens tabell ([§5.4], T4).                                                                                                                                                            | Meddelandeflödet (C11), noteringar och kontaktpersoner som skapar kunder (C8, C16) och den nattliga skyddskontrollen (C10). Utan behörigheten svarar Citizen 401. |
| OAuth2-klienter och prenumerationer i WSO2 för Citizen och LegalEntity, med URL och sealed secrets per miljö ([§12], T4).                                                                                                                                                                | Allt som anropar Citizen eller LegalEntity (C3 och de uppgifter som bygger på den)                                                                                |
| En egen OpenSearch-container per miljö (T2).                                                                                                                                                                                                                                             | Sökningen (C12, C13)                                                                                                                                              |
| Exchangen och kön i rabbitmq-topology (T1).                                                                                                                                                                                                                                              | Meddelandeflödet (C11)                                                                                                                                            |
| Ändringskön i rabbitmq-topology (T3).                                                                                                                                                                                                                                                    | Ändringskön (C14, C15)                                                                                                                                            |
| Partsrollerna är satta via REST innan lyssnarna slås på ([§12]). SM:s roller och Casedatas övriga roller i `SBK_MEX` klassas utifrån produktionens data, tillsammans med verksamheterna. ByggR:s roller på byggr-integrators vitlista klassas tillsammans med bygglovsverksamheten (T5). | Meddelandeflödet (C11). Utan rollerna blir ingen part kund.                                                                                                       |
| Dataskyddsombudet har svarat om ByggR:s ärendetyper och rollen `ANM` ([§13.1], fråga 8).                                                                                                                                                                                                 | Publiceringen av ByggR i produktion (BY3, BY4)                                                                                                                    |
| OAuth2-klient och prenumeration i WSO2 för api-service-party i byggr-integrator, med URL och sealed secrets per miljö. Party slår upp en enskild firmas personnummer med tolv siffror (T6).                                                                                              | Uppslaget av partyId i byggr-integrator (BY2)                                                                                                                     |
| `max_allowed_packet` är minst 128 MB i party-overviews databas i varje miljö ([§12]).                                                                                                                                                                                                    | Noteringarnas bilagor (C20). Med förvalet, 16 MB, kan större filer inte sparas.                                                                                   |
| invoice-cache som publicerare i rabbitmq-topology (T7).                                                                                                                                                                                                                                  | Publiceringen av fakturor (IC2)                                                                                                                                   |
| Partsrollen `DEBTOR` för `INVOICE_CACHE` är satt via REST innan invoice-caches publicering slås på ([§12], [beslut 33]).                                                                                                                                                                 | Fakturorna. Utan rollen blir ingen fakturamottagare kund.                                                                                                         |
| Dataskyddsombudet har svarat om fakturor till privatpersoner och enskilda firmor ([§13.1], fråga 10).                                                                                                                                                                                    | Publiceringen av fakturor i produktion (IC2, IC3)                                                                                                                 |
| PDF:erna för fakturor som bara finns i R2 ligger på Samba-sharen, med R2:s `KUNDID` i filnamnet ([beslut 111]).                                                                                                                                                                          | PDF:en för de fakturorna i invoice-caches API och i kundvyn                                                                                                       |
| party-overview med C22 är driftsatt i miljön innan SM:s publicering slås på där för något namespace, och innan SM:s grundladdning körs ([§11.2], [beslut 124]).                                                                                                                          | Publiceringen av SM:s ärenden (SM1, SM2). En version utan C22 ignorerar `object.restricted` och visar historiken för ett begränsat ärende.                        |

## 13.3 Risker

- Behörigheten för `ShowClassified=true` saknas eller försvinner. Då svarar Citizen 401, och alla meddelanden som skapar
  nya privatkunder dead-letteras.

  **Hantering:** Behörigheten kontrolleras före driftsättningen ([§13.2]). Larmet för dead letters gör att felet syns
  direkt. Meddelandena flyttas tillbaka när behörigheten finns ([§7.2]).

- OpenSearch-containern har inte samma drift och backup som ett riktigt kluster.

  **Hantering:** Indexet byggs alltid om från databasen med `POST /search/reindex-jobs`, så att förlora det kostar
  bara en reindexering.

- Stora företagskunder ger stora sökdokument, eftersom alla engagemangsreferenser indexeras. Det tar tid att bygga om
  dem.

  **Hantering:** Titlar och noteringar har tak ([§6.2]). Kön slår ihop ändringar per kund, så dokumentet byggs om högst
  en gång per relaykörning.

- Meddelandekontraktet har inget tak för `parties`, `roles`, `contactChannels` och `activities`, bara för
  `addresses`. Ett objekt med många parter, t.ex. ett bygglov med många grannar, ger en stor transaktion med många
  kunder att låsa, kontaktrader att jämföra och historik att skriva.

  **Hantering:** Ett meddelande skrivs i en transaktion och låser bara sina egna kunder. Kön står still medan det skrivs
  ([§3.7]). Visar driften att meddelandena blir för stora får kontraktet tak, som en major-ändring som publicerarna
  måste följa ([§3.1]).

- Dead letter-köerna innehåller personuppgifter (legalId, partyId, namn, adresser, kontaktuppgifter och vem som
  utförde en aktivitet) och har ingen TTL.

  **Hantering:** Publicerarna skickar partyId när de kan. Dead letters läses bara i RabbitMQ och kopieras aldrig till
  ärenden, chatt eller e-post (README). Utöver drift och utvecklare har bara party-overviews
  AMQP-användare åtkomst. Den har read på dead letter-kön för den passiva deklarationen ([§12.1]), och med den kan
  dead letters också konsumeras och därmed tas bort. Lösenordet finns i secreten i party-overviews namespace ([§3.2]).
  Larmet ([§12.1]) gör att köerna töms snabbt.

- Grundladdningen av SupportManagement (cirka 800 000 ärenden) går via en enda konsument.

  **Hantering:** Prefetch 1 och 10–20 ms per meddelande ger 50–100 meddelanden/s, så grundladdningen tar 2–5 timmar. Det
  blir långsammare när nya privatkunder kräver ett Citizen-anrop, och när nya företagskunder kräver anrop till
  LegalEntity för profilen och funktionärerna, uppslag av funktionärernas nummer och Citizen-anrop för deras skydd
  ([§3.3]).
  Grundladdningen körs utanför kontorstid, och tiden mäts i test först, med företagskunder. Casedata (cirka 5 000) tar
  några minuter.

- Den nattliga skyddskontrollen belastar Citizen: antalet personer i `registry_person`, delat med 100, anrop per natt.
  Varje person kontrolleras en gång, oavsett hur många kunder och kontaktrader som pekar på den ([beslut 90]).

  **Hantering:** `batch-size` är konfigurerbar. Belastningen stäms av med den som förvaltar Citizen.

- Om Citizen inte svarar får nya privatkunder och kontaktpersoner skyddsstatusen `UNKNOWN` tills den nattliga kontrollen
  har fått svar ([§5.4]).

  **Hantering:** Avsiktligt ([beslut 48]). Uppgifterna sparas, frontend hanterar `UNKNOWN` som skyddat tills statusen
  är känd, och köerna står inte still medan Citizen är nere.

- Uppgifter om skyddade kunder och kontaktpersoner sparas, går att söka på och returneras av API:t, också
  envelope-data och noteringar ([beslut 27]). Att de inte lämnas ut utan prövning beror på att varje konsument visar och
  respekterar skyddsnivån. Läsningar loggas inte särskilt ([beslut 35]).

  **Hantering:** Skyddsnivån och Citizens flaggor finns på kunden, på varje kontaktperson och i varje sökträff, och
  sökträffen visar med `hasProtectedContacts` om en kontaktperson är skyddad ([§6.2]). OpenAPI-specen beskriver vad
  fälten betyder ([§5.4]). Åtkomsten till API:t avgör vem som kan läsa uppgifterna ([beslut 30]).

- Den tekniska loggen växer under lagringstiden, som är fem år som förval.

  **Hantering:** Indexen klarar stora volymer, och gallringen raderar äldre rader varje natt ([§8.2]).

- Om skyddet tillkommer i folkbokföringen för en befintlig kund eller kontaktperson, ser party-overview det först när
  ändringskön säger att personen har ändrats, eller vid nästa nattliga kontroll. Fram till dess visas den gamla nivån.

  **Hantering:** Med ändringskön är fönstret några minuter. Utan den är det ungefär ett dygn, och högst 28 timmar när
  jobbet blir klart i tid ([§12.3]), eftersom kontrollen tar med alla privatkunder, enskilda firmor och kontaktpersoner
  varje natt ([§5.4], [§5.5]). Uteblir kontrollen av en person larmar `ProtectionRefreshHealthIndicator` ([§12.3]).
  Ingen publicerare skickar i dag `protection`, så skyddet kommer bara från folkbokföringen ([§11.1]). En kund som
  skapas medan personens rad skrivs kan få den gamla nivån till nästa natt, också med ändringskön, eftersom bara de
  kunder som redan finns låses. Kontrollen räknar om nivån för alla kunder som pekar på personen ([§5.4]).

- När opt-in stängs av för ett namespace i SM eller Casedata, en asset-typ tas bort från party-assets vitlista eller en
  partstyp tas bort ur invoice-caches konfiguration, ligger engagemangen kvar i party-overview.

  **Hantering:** Publiceraren kör grundladdningen för namespacet eller typen, och relayn publicerar `DELETE` för
  objekten, eftersom de inte ska synas ([§11.1], SM2, CD2, PA2, IC3). Slås opt-in på igen, eller läggs typen tillbaka,
  kommer ett objekt tillbaka först när dess version har ökat, eftersom tombstonen har samma version ([§3.4]). En typ
  eller ett namespace som aldrig har publicerats har inga tombstones och kommer in direkt. En radering publiceras
  alltid, också innan grundladdningen har körts ([§11.1]). Det ger tombstones även för objekt som aldrig har
  publicerats, och de sparas för alltid men innehåller inga personuppgifter.

- När Citizen eller LegalEntity inte svarar får nya kunder och kontaktpersoner `UNKNOWN` ([§5.3], [§5.4]). Den
  nattliga kontrollen ersätter nivån i personernas rader i `registry_person`, och kundernas nivå räknas om. En
  kontaktperson med `ENTERPRISE` där det inte gick att avgöra om det är en enskild firma saknar `registry_party_id` och
  får `UNVERIFIED`, som står kvar tills objektet ändras i källan ([beslut 48]). Via REST blir det i stället 503,
  eftersom ingen källa skriver om en kontaktperson från REST.

  **Hantering:** Varje sådant fel loggas på WARN med källan och antalet berörda kunder och kontaktpersoner ([§7.2]).
  En ny grundladdning av källan ger de kvarvarande kontaktraderna rätt nivå. README beskriver det.

- En kö eller AMQP-användare som saknas stoppar inte tjänsten ([beslut 68]). Saknas användaren väntar meddelandena i kön
  tills den finns. Saknas kön når meddelandena inte party-overview och måste publiceras om ([beslut 114]).

  **Hantering:** `DeadLetterHealthIndicator` är `DOWN`, med köns namn när en kö saknas och med brokerns fel när
  användaren saknas, och Spring Boot Admin larmar ([§12.1]). Kön driftsätts med rabbitmq-topology innan party-overview
  driftsätts ([§3.2]). Har en dead letter-kö redan meddelanden är indikatorn redan `DOWN`, och då larmar en kö eller
  användare som försvinner inte för sig. Det syns i detaljerna och accepteras, eftersom det är osannolikt.

- Varje meddelande på källornas kö ger dept44-starterns loggrad på INFO, också ett från en källa som hoppas över
  ([beslut 116]). Raden bär producentens `X-Sent-By` i MDC-fältet `sent_by`, t.ex. ett AD-konto eller en persons
  partyId, och MDC-fält maskeras inte ([§12]). party-overviews logg får alltså den som utförde varje ändring som
  publiceras på `api-fabriken.crm-object`.

  **Hantering:** Accepteras. `X-Sent-By` får synas i loggen, också när värdet är ett partyId.

- dept44 skickar meddelandets `X-Sent-By` vidare till Citizen och LegalEntity. Har värdet tecken utanför ASCII vägrar
  HTTP-klienten (OkHttp) headern. Meddelandet dead-letteras, och circuit breakern räknar felet, så många sådana
  meddelanden kan öppna den för alla källor.

  **Hantering:** Accepteras. Källorna skickar bara ASCII i `X-Sent-By`.

- Ett brott mot en unik nyckel som `DeadlockRetry` inte löser, vilket kräver en bugg eller tre misslyckade försök i
  rad, ger MariaDB:s meddelande `Duplicate entry '…'` i stacktracen. För kunder och personer är värdet ett partyId, och
  stacktraces maskeras inte ([§12]).

  **Hantering:** Accepteras, eftersom det är sällsynt. Meddelandet hamnar i dead letter-kön ([§3.7]).

- En publicerare kan sätta en annan källas namn i `cloudEvents:source`, av misstag eller med avsikt. Alla publicerare
  har write på samma exchange, och brokern kontrollerar inte headern ([beslut 17]). Meddelandet tillämpas då som den
  andra källans och kan ändra eller radera den källans objekt.

  **Hantering:** Bara tjänster som står som publicerare i `contracts/crm-object.yaml` får write på exchangen, och en
  ändring där granskas i rabbitmq-topology-repot ([§3.2]).

- En källa som publicerar innan dess rad i `integration.sources` är driftsatt, eller med ett felstavat namn i
  `cloudEvents:source`, tappar sina meddelanden. Lyssnaren ackar dem utan att tillämpa dem ([beslut 116]).

  **Hantering:** Lyssnaren loggar en okänd källa på WARN första gången efter start, för högst 100 källor
  ([beslut 116]). En källa börjar publicera först när raden är driftsatt ([§12]), och en grundladdning av källan hämtar
  det som gick förlorat.

- Alla källors meddelanden kommer på samma kö, med single-active-consumer. Ett meddelande som görs om stoppar alla
  källor, i cirka 8 minuter vid 5xx. Vid ett avbrott läggs meddelandet tillbaka i kön tills `delivery-limit` är nådd, så
  kön kan stå still i cirka 50 minuter per meddelande ([§3.7]). Under ett avbrott hos Citizen, LegalEntity eller
  databasen står alla källor still. En grundladdning från en källa köar framför de andra källornas ändringar
  ([beslut 112]).

  **Hantering:** Fel som inte blir bättre av ett nytt försök görs inte om ([§3.7]). En grundladdning planeras till en
  tid med lite trafik från de andra källorna.

- Ett meddelande som inte matchar någon bindning hamnar i `api-fabriken.unroutable`, och publiceraren får ett ack
  ([beslut 114]). Relayn tar bort raden, och meddelandet finns bara kvar i högst sju dagar, kortare när den kön är full.
  Det händer bara när party-overviews kö saknas, t.ex. om den tas bort för hand.

  **Hantering:** De källor som publicerade under tiden gör en republish ([§11.1]). Ett larm på djupet i
  `api-fabriken.unroutable` hör hemma i rabbitmq-topology.

- En full kö hos någon konsument av `crm-object` gör att brokern nackar varje publicering på exchangen, från alla
  källor, också när party-overviews kö har plats. De andra köerna har ändå fått meddelandet, och varje nytt försök ger
  dem en kopia ([beslut 112]).

  **Hantering:** Relayn avbryter körningen vid första nacken, och sedan försöker bara den schemalagda körningen igen
  ([beslut 115]). En kopia med samma version tillämpas som en rättning, utan dubblerad historik ([§3.4]). Har objektet
  ändrats innan ett nytt försök lyckas, får meddelandet en högre version och alla väntande aktiviteter, och den första
  ändringens aktiviteter skrivs en gång till i historiken ([§11.1]). Det accepteras. Det gäller bara objektet vars
  publicering nackades, eftersom relayn avbryter körningen där, och bara om objektet ändras medan kön är full. En ny
  konsument av `crm-object` har larm på sin kös djup.

- En full dead letter-kö tar inte emot fler meddelanden. Ett meddelande som ska dead-letteras ligger då kvar i källornas
  kö och räknas mot dess gränser, så att kön till slut blir full och alla publiceringar nackas ([§3.2]).

  **Hantering:** `DeadLetterHealthIndicator` larmar vid det första meddelandet i dead letter-kön ([§12.1]). Dead
  letter-kön töms, genom att meddelandena flyttas tillbaka eller raderas, när orsaken är åtgärdad. Gränsen är
  1 000 000 meddelanden och 2 GiB ([beslut 113]).

- En reindexering som avbryts, t.ex. av en omstart, lämnar ett halvbyggt index.

  **Hantering:** Låset släpps inom fem minuter, och jobbet visas då med `INTERRUPTED` ([§6.2]).
  `OpenSearchHealthIndicator` är `RESTRICTED` tills en reindexering har fått `COMPLETED`, så Spring Boot Admin larmar
  ([beslut 119]). README beskriver att reindexeringen då körs igen.

- OpenSearch slutar ta emot skrivningar, t.ex. med ett `cluster_block_exception` när disken är full eller 429 på varje
  omgång. Relayn räknar då inga försök, och ändringarna når inte sökningen.

  **Hantering:** `OpenSearchHealthIndicator` blir `RESTRICTED` när en rad har väntat längre än
  `search.relay.unhealthy-after` ([beslut 119]), och relayn kommer ikapp när felet är åtgärdat ([§6.2]).

- Varje namespace ger upp till sex fält i sökindexet (`contacts_ns_`, `engagements_ns_`, `notes_ns_`, `labels_ns_`,
  `phones_ns_` och `references_ns_`). OpenSearch tillåter förvalt 1 000 fält per index, och namespacet för
  noteringar, kontaktpersoner och etiketter väljs av anroparen. En sökning utan filter söker dessutom i fyra fält per
  namespace, och varje ord blir en delfråga per fält. Med 10 ord och `max_clause_count` 4096 räcker det till omkring
  90 namespaces ([beslut 25b]).

  **Hantering:** Antalet namespaces är några tiotal. `index.mapping.total_fields.limit` höjs i indexinställningarna om
  det behövs, och ett mappningsfel syns som `attempts ≥ 5` i `OpenSearchHealthIndicator`. Blir namespacena fler än
  taket på delfrågor räcker till, ger en lång fråga utan filter 400 och en WARN i loggen ([§6.2]). Då höjs
  `max_clause_count` i containern (T2).

- En kund som bara har noteringar syns för alla verksamheter, och den tekniska loggen visar vem som skapade den. Den
  som kan anropa API:t kan skapa en notering eller en kontaktperson på ett partyId och sedan läsa kundens namn,
  adress, skyddsnivå och Citizens värden, också för en skyddad person ([§7.2]). Uppslaget ger 404 för den
  som inte är kund ([§6.1]), men en kontaktperson kan anges med ett personnummer som `legalId`. Svaret visar då om
  numret finns (400 eller 201), och personens skyddsnivå och Citizens värden, för vilket personnummer som helst
  ([§5.3]).

  **Hantering:** Accepteras ([beslut 6]). Kunden behöver namn och adress för att synas i kundvyn och i sökningen, och
  skyddade uppgifter får sparas ([beslut 27]). Åtkomsten till API:t avgör vem som kan göra det ([beslut 30]). Varje
  notering och kontaktperson loggas i den tekniska loggen med `performed_by` ([§8.1]).

- Utan filter returnerar API:t alla verksamheters kontaktuppgifter, kontaktpersoner och noteringar för en kund, och
  sökningen söker i dem alla. Noteringar och kontaktpersoner kan läsas, ändras och raderas av alla som kan anropa
  API:t, oavsett namespace ([§5.1]).

  **Hantering:** Accepteras ([beslut 7]). Namespace är ett attribut och ett filter, inte en behörighet. Frontend
  filtrerar på verksamhetens namespace där det behövs. Den tekniska loggen och noteringarnas historik visar vem som
  gjorde vad ([§8.1]), och åtkomsten till API:t avgör vem som kan göra det ([beslut 30]).

- Datakvaliteten i Casedata: `personId` som inte är UUID, och ärenden utan `updated`.

  **Hantering:** Räknas i produktion innan CD2 körs. Sådana parter skickas utan partyId ([§11.5]).

- OpenSearch innehåller personuppgifter: namn, adress, kontaktuppgifter och noteringar.

  **Hantering:** Containern har ingen inloggning och ingen Route. Nätverkspolicyerna släpper bara in poddar i
  party-overviews namespace, och drift når den via OpenShift ([beslut 38]). Den tar inga snapshots. Ett riktigt
  kluster och dess snapshots begränsas som databasen. En raderad kund tas bort ur indexet via kön. Loggar innehåller
  bara antal och `customer.id`.

- Noteringarnas bilagor kontrolleras inte mot skadlig kod, och alla filtyper tas emot ([beslut 79]).

  **Hantering:** Accepteras. API:t lämnar bara ut en bilaga som nedladdning, med `Content-Disposition: attachment` och
  `X-Content-Type-Options: nosniff`, så webbläsaren visar eller kör den aldrig ([§6.1]). Den som öppnar filen behandlar
  den som en fil från en okänd avsändare. Krävs en kontroll läggs den till innan filen sparas.

- Bilagorna gör databasen och dess säkerhetskopior större. En notering kan ha tio filer på 50 MB. Filerna ligger i
  minnet medan de skrivs och läses, och kunden är låst medan en fil skrivs, så ett meddelande om samma kund väntar så
  länge.

  **Hantering:** Taket per notering och minnesbudgeten ([§12]). Bilagorna har `created` och kan gallras när reglerna
  finns ([beslut 77], [§13.1]). Databasens storlek följs i driften.

- Sökningen är tom medan reindexering pågår.

  **Hantering:** Det tar några minuter och sker sällan, på begäran.

- Under grundladdningen hinner relayn inte med, trots att den körs efter varje commit. Kön växer men slås ihop per kund.

  **Hantering:** `search.relay.batch-size` är konfigurerbar. Efter grundladdningen kan reindexering köras, och den
  tömmer kön på det som lades till före starten ([§6.2]).

- En senare version av Hibernate Search kan sluta kasta ett fel när en explicit indexeringsplan med `writeSync`
  misslyckas. Då tas köraden bort trots att indexeringen misslyckades.

  **Hantering:** Spiken i C12 visade att felet kastas. `SearchIndexIT` testar det, så bygget fallerar om det ändras
  ([§10]).

- Det tar lång tid att radera en stor företagskund, eftersom alla rader försvinner i en transaktion.

  **Hantering:** Accepteras. Kaskaden görs av databasen och låser bara kundens rader.

- Namn och adresser kan skilja sig mellan källor. Kunden har adresserna från det senaste meddelandet, så en källa som
  bara har en postadress tar bort en fakturaadress som en annan källa skickade tidigare.

  **Hantering:** "Nyast vinner" på `sourceModified` ger ett deterministiskt resultat ([beslut 21]). Källorna bör vårda
  sina uppgifter.

- Ett meddelande som är äldre än lagrad version tappar sina aktiviteter.

  **Hantering:** Single-active-consumer och outbox per objekt ger ordning. Det kan bara hända om ett meddelande läggs
  tillbaka efter ett fel.

- Index i Flyway och entiteter glider isär.

  **Hantering:** `SchemaParityTest`.

- En kund som raderats väcks till liv av ett nytt engagemang.

  **Hantering:** Avsiktligt, eftersom källan är master. Vid radering enligt GDPR måste även källorna radera.

- Det tar tid innan en ändring av partsrollerna slår igenom.

  **Hantering:** Dokumenterat ([§5.3]). En grundladdning från källan räknar om allt.

- En roll som saknas i partsrollerna gör att parten ignoreras. Är det en kundroll får en ny kund inte engagemanget, och
  ett nytt objekt där ingen part har en kundroll syns inte alls. Ett befintligt engagemang står kvar oförändrat, så
  aktiviteterna i meddelandena under tiden skrivs aldrig, ett nytt skydd från källan gäller inte och kontaktpersoner
  som har tagits bort i källan står kvar. En grundladdning skickar inga aktiviteter, så den historiken kommer aldrig
  tillbaka. Det gäller särskilt SupportManagement, där rollen är fritext i namespaces utan rollvalidering och
  verksamheterna kan börja använda nya roller ([beslut 15]).

  **Hantering:** Varje roll som saknas sparas som `UNCLASSIFIED`, och `UnclassifiedRoleHealthIndicator` är `RESTRICTED`
  tills den har klassats. Larmet till Slack går när tjänstens status ändras, så en ny roll larmar inte för sig medan en
  annan väntar ([§12.2]). T5 klassar rollerna som finns i produktionen innan lyssnarna slås på. När
  rollen har klassats räknas objektet om vid nästa ändring i källan eller vid en grundladdning ([§5.3]).

- En kontaktperson i en privatpersons ärende, t.ex. en anhörig eller ett ombud, sparas och är sökbar. En sökning på
  kontaktpersonens namn ger den kund vars ärende personen är kontaktperson i ([beslut 15]).

  **Hantering:** Accepteras. Kontaktpersonen har sin egen skyddsnivå, och träffen visar `hasProtectedContacts` ([§6.2]).
  Kontaktpersonen visas bara på ärendets engagemang, inte på kunden.

- party-overview sparar kontaktinställningar från ContactSettings också för personer som inte är kunder ([§5.6]).

  **Hantering:** Accepteras ([beslut 71]). Den som har en inställning med partyId har en koppling till kommunen. Raden
  följer ContactSettings och tas bort när inställningen tas bort där, eller när personen raderas med `CUSTOMER DELETE`
  eller via REST.

- Ett företags funktionärer sparas med namn och funktion, och de är sökbara ([§5.5]). En sökning på en styrelseledamots
  namn ger företaget.

  **Hantering:** Accepteras ([beslut 70]). Uppgifterna är offentliga hos Bolagsverket. Personnumret sparas aldrig, och
  en skyddad funktionär visas med sin skyddsnivå.

- party-overview slår upp organisationsnummer mot LegalEntity med numret i URL:en
  (`GET /{municipalityId}/{organizationNumber}/guid`). För en enskild firma är numret ett personnummer, som då kan
  hamna i gatewayens och LegalEntitys loggar.

  **Hantering:** Accepteras ([beslut 32]). Anropet undantas från party-overviews payload-logg, och PII-maskningen är
  påslagen ([§7.1]).

- En kontaktperson utan partyId och legalId kan inte kontrolleras mot folkbokföringen. Den sparas med `UNVERIFIED`,
  som inte räknas i sökträffens `hasProtectedContacts` ([§5.3], [beslut 48]). En sådan kontaktperson kan ändå ha
  skyddade personuppgifter.

  **Hantering:** Accepteras. Publicerarna skickar partyId när de har det, och en källa som vet om skyddet anger det i
  `protection`. Frontend visar `UNVERIFIED` som okontrollerat.

- För en enskild firma med ett tiosiffrigt organisationsnummer framgår inte århundradet, som Citizens uppslag av
  personnummer behöver. party-overview antar att ägaren är yngre än 100 år ([§5.4]).

  **Hantering:** Accepteras. En ägare som är 100 år eller äldre får fel århundrade. Då hittas ingen ägare, och kunden
  får `UNKNOWN`. I värsta fall hittas en annan person med samma nummer i ett annat århundrade.

- En företagsprofil är inaktuell om ett meddelande i ändringskön har dead-letterats. Tills kön finns kan den vara upp
  till `protection.profile-refresh-interval` gammal, eller äldre om LegalEntity inte svarade på profilens natt, och
  funktionärer som har lämnat företaget står kvar som kontaktpersoner under tiden ([§5.5], [beslut 59]).

  **Hantering:** Dead letter-kön larmar ([§12.1]), och meddelandet kan flyttas tillbaka när LegalEntity svarar igen.
  `fetched` visar hur gammal profilen är. Utan kön hämtas ungefär en trettiondel av företagskunderna om varje natt,
  spritt på kundens id också efter en grundladdning. Varje profil utom en enskild firmas kräver två anrop till
  LegalEntity, för företaget och för funktionärerna, och belastningen stäms av med LegalEntitys förvaltare.

- Ändringskön innehåller alla företag och personer, och det mesta berör inte party-overview.

  **Hantering:** Ett meddelande som inte berör någon kund eller kontaktrad kastas efter en indexuppslagning, utan anrop
  till LegalEntity eller Citizen ([§5.5]).

- En kontaktperson som källan fortfarande anger försvinner från andra kunders engagemang när personen raderas
  automatiskt som kund, och kommer tillbaka först när objektet ändras i källan ([§3.6]). Det gäller också inom ett
  meddelande: en part som går från kund till kontaktperson i ett objekt, och inget annat har kvar, raderas i steg f, och
  då försvinner kontaktraden som samma meddelande skrev i steg d ([§3.3]).

  **Hantering:** Accepteras ([beslut 52]).

- Företagets SNI-koder räknas fram ur arbetsställenas, eftersom LegalEntity inte ger företagets egna. För ett företag
  med flera arbetsställen kan ordningen skilja sig från SCB:s, som bygger på andelar av omsättningen ([beslut 58]).

  **Hantering:** Accepteras. För ett företag med ett arbetsställe är koderna desamma. Om LegalEntity börjar ge
  företagets koder används de i stället.

- Ett företag kan ha hundratals arbetsställen. Profilen ersätts då som helhet med alla arbetsställen, deras adresser och
  SNI-koder, under kundens lås, och ett meddelande om samma kund väntar under tiden ([§5.5]).

  **Hantering:** Accepteras, utan tak ([beslut 58]). Profilen skrivs bara om när den har ändrats, och raderna skrivs i
  JDBC-batchar. C5 testar en profil med 2 000 arbetsställen.

- SNI-kodernas sökväg kräver en ändring i LegalEntity (F3). Innan den finns har alla koder en tom sökväg. Efter
  ändringen får en kod sin sökväg först när ett företag med koden hämtas, och ett företag vars koder ingen annan har
  väntar tills dess profil hämtas igen ([§5.5]). Utan ändringskön sker det inom `protection.profile-refresh-interval`,
  och med kön när företaget ändras.

  **Hantering:** Accepteras. Alla kunder delar trädet, så de vanliga koderna får sin sökväg snabbt. Kommer F3 före
  driftsättningen finns ingen lucka.

- När SNI byter version kan en kod få en ny betydelse. Nästa hämtning med koden skriver över noden, och ett företag vars
  profil fortfarande har den gamla versionens kod visas då med den nya sökvägen tills profilen hämtas igen
  ([beslut 72]).

  **Hantering:** Accepteras. SNI byter version sällan, och kodens eget namn på arbetsstället följer alltid profilen.

- LegalEntitys svar innehåller personnummer och namn på företagets funktionärer, både i svaret för företaget och i
  engagemangsanropet.

  **Hantering:** Funktionärerna från engagemangsanropet blir kontaktpersoner med partyId, och numren slås upp och kastas
  utan att sparas eller loggas ([beslut 70], [§7.2]). `fullSignatureDescription` och `officers` mappas aldrig. C3
  verifierar det.

- Etiketternas namn är fritext som verksamheterna själva skriver, och en etikett på en kund är en uppgift om kunden. En
  etikett som "Hotfull" kan vara en känslig bedömning av en person. Alla som kan anropa API:t ser kundens etiketter,
  kan skapa nya och kan radera en etikett för alla kunder i kommunen, i alla namespaces ([§5.7]).

  **Hantering:** Accepteras, som för noteringar. Den tekniska loggen visar vem som lade på och tog bort varje etikett,
  också när en etikett raderades för alla kunder ([§8.1]). Vilka etiketter som får skapas bestäms av verksamheterna.
  Etikettnamnen skrivs aldrig till applikationsloggen.

- En etikett som raderas för alla kunder raderas i en transaktion, med en rad i den tekniska loggen och en markering i
  sökindexets kö per kund ([§5.7]). En etikett på tusentals kunder håller då köns radlås för de kunderna tills
  transaktionen är klar.

  **Hantering:** Accepteras. Att radera en etikett är en sällsynt administrativ åtgärd, markeringarna skrivs i
  `customer_id`-ordning, och ett deadlock gör om anropet ([§3.6]).

- Den tekniska loggen raderas inte med kunden. Efter en radering enligt GDPR visar den under lagringstiden att personen
  har haft en viss skyddsnivå och vilka etiketter den har haft, eftersom etikettens id pekar på ett namn i katalogen
  ([beslut 29]).

  **Hantering:** Accepteras. Den som hanterar en begäran enligt GDPR prövar om loggen ska raderas på partyId
  ([§8.2]), och loggen gallras efter lagringstiden.

- En publicering vars utfall är okänt, t.ex. efter `TIMEOUT`, görs om. Har objektet hunnit ändras under tiden får
  meddelandet en högre version och alla väntande aktiviteter, och då skrivs den första ändringens aktiviteter en gång
  till i historiken ([§3.4], [§11.1]).

  **Hantering:** Accepteras. Det kräver en utebliven bekräftelse och en ändring av samma objekt innan relayn försöker
  igen, och följden är en dubblerad rad i engagemangets historik.

- En kontaktinställning för en person som inte är kund markerar en kund som skapas samtidigt först efter commit, utanför
  indexeringskön ([§5.6], [beslut 25]). Dör podden innan markeringen skrivs saknar kundens sökdokument
  inställningens kanaler.

  **Hantering:** Accepteras. Det kräver att kunden skapas samtidigt som inställningen, och nästa ändring av kunden eller
  en reindexering rättar dokumentet ([§6.2]).

- En kund som har skapats från ett legalId kan inte raderas med `CUSTOMER DELETE` om källan saknar partyId och legalId
  inte längre går att mappa. Meddelandet ignoreras ([§3.5]).

  **Hantering:** Kunden raderas via REST ([§6.1]). Publicerarna skickar partyId när de har det ([§3.1]).

- Ger Citizen ett fel för ett enskilt nummer i batchsvaret, svarar api-service-party att numret inte finns
  ([beslut 82]). byggr-integrator skickar då parten utan id, och party-overview tar bort kundens engagemang i ärendet,
  och kunden om den inte har något annat kvar ([§3.6]). Engagemanget kommer tillbaka först när ärendet ändras i ByggR
  igen, eftersom integratorn läser ärendet först då.

  **Hantering:** C3 verifierar om Citizen ger tillfälliga fel per nummer eller 5xx på hela anropet. Ger den fel per
  nummer tas [beslut 82] upp igen. En sync över ärendets period återställer parten ([§11.7]).

- Ett fel från api-service-party stoppar byggr-integrators körningar tills felet är borta ([beslut 82]). Kommer
  felet alltid för samma nummer publiceras inga ByggR-ärenden alls.

  **Hantering:** Jobbets health blir `RESTRICTED`, så felet syns ([§11.7]). Uppslaget av en enskild firmas
  personnummer med tolv siffror fungerar via api-service-party, och T6 verifierar det.

- ByggR anger bara dagen för en ändring, så ett ByggR-ärendes `sourceModified` är midnatt ([beslut 86]). Inom samma dag
  sorteras det under ärenden från andra källor, och ByggR:s namn och adresser förlorar mot en annan källas ändring samma
  dag ([§5.2]). Har två ByggR-ärenden för samma person samma datum vinner det meddelande som tillämpas sist.

  **Hantering:** Godtas ([beslut 86]). Felet gäller högst en dag.

- Ett datum i framtiden i ByggR ger ett `sourceModified` i framtiden ([beslut 86]). Ärendet ligger då överst i
  kundvyn, och ByggR:s namn och adresser vinner över andra källors tills datumet har passerats.

  **Hantering:** Godtas ([beslut 86]).

- byggr-integrator förutsätter att ByggR tar med ett ärende i `GetUpdatedArenden`, och flyttar dess `uppdateradDatum`,
  vid varje ändring av ärendet, också av intressenterna ([§11.7]). Stämmer det inte blir parterna inaktuella tills
  ärendet ändras igen.

  **Hantering:** Godtas. En sync över perioden läser om ärendena.

- Byggs byggr-integrators databas om är kopian tom, och jobbet läser ingen historik. Det som har ändrats i ByggR sedan
  databasen försvann, också raderingar, når då inte party-overview.

  **Hantering:** Databasen återställs från en backup, eller byggs om med en sync över hela historiken. Ett gallrat eller
  makulerat ärende blir en tombstone också när det inte finns i kopian, så båda vägarna ger varje `DELETE`
  ([beslut 87]). Versionen är epoch-millisekunder, så ändringar efter backupen tillämpas ändå.

- byggr-integrators kopia innehåller namn, adresser, kontaktuppgifter och partyId för intressenterna ([beslut 81]).

  **Hantering:** Kopian har aldrig personnummer eller organisationsnummer. En tombstone har inga parter, och ett ärende
  blir en tombstone när det gallras eller makuleras eller när dess typ tas bort från vitlistan. En part vars roller
  tas bort från vitlistan försvinner när republish körs ([§11.7]).

- En ändring i ByggR syns i party-overview upp till 16 minuter senare med förvalet, och upp till 31 minuter med det
  glesaste intervallet. Under en grundladdning syns den först när synken är klar, eftersom jobbet väntar ([§11.7]).

  **Hantering:** Godtas. Intervallet står i konfigurationen.

- En enskild firmas nummer är ägarens personnummer. Det står i URL:en mot api-service-party och syns i dess och
  gatewayens loggar ([beslut 82]).

  **Hantering:** Godtas, som för party-overviews anrop till LegalEntity ([beslut 32]). byggr-integrator undantar
  anropen från sin egen payload-logg och kastar om IO-fel utan URL ([§11.7]).

- `Location` i svaren 201, 202 och 303 är en sökväg i tjänsten, t.ex. `/2281/labels/{id}`. Bakom WSO2 har den
  externa URL:en ett prefix för API:t, så en klient som följer `Location` kan hamna fel. En klient som följer 303
  efter `POST /labels` gör det automatiskt ([beslut 99]).

  **Hantering:** Det provas genom gatewayen i testmiljön innan etiketterna tas i bruk ([§14]). Skriver WSO2 inte om
  `Location`, byggs den från `X-Forwarded-Prefix` med Spring Boots `server.forward-headers-strategy`, om WSO2 skickar
  headern, och annars från en konfigurerad bas-URL.

- En ny eller ändrad roll eller ärendetyp i ByggR märks bara i loggen ([beslut 83]). Byter ByggR t.ex. ut `SOK`
  försvinner de sökande från varje ändrat ärende utan larm, och party-overview tar bort deras engagemang.

  **Hantering:** Koden läggs till på vitlistan, och en sync över perioden fyller i det som missades ([beslut 83]).

- Raindance laddar om sitt lager medan invoice-cache läser, och den nattliga körningen lyckas med för få fakturor.

  **Hantering:** Spärren stoppar jämförelsen, och ingenting ändras ([§11.8]). En stor minskning som är riktig stoppar
  också körningen, tills någon har kontrollerat den och sänkt andelen i konfigurationen. En läsning som saknar färre än
  2 % av fakturorna släpps igenom. De fakturorna publiceras som `DELETE` och kommer tillbaka natten efter, och en kund
  som bara har fakturor förlorar då sina etiketter ([§3.6]).

- En ändring i invoice-caches SQL eller mappning ändrar varje hash, och nästa natt publiceras alla fakturor.

  **Hantering:** Det är som en grundladdning och tar lika lång tid. Ändringen driftsätts med det i åtanke.

- Ändras namn eller adress för många kunder samma dag, får alla deras fakturor en ny hash och publiceras som `UPDATE`,
  fast kundens namn och adress inte finns i meddelandet ([beslut 108]). I R2 ändrades 3 489 kunder samma dag i
  december 2026.

  **Hantering:** Blir det många sådana meddelanden skrivs outbox-raden bara när något i meddelandet har ändrats. Det
  avgörs när fråga 9 är besvarad ([§13.1]).

- När RK tas bort ur invoice-caches SQL, tidigast i mitten av 2028, försvinner alla RK-fakturor som fortfarande är inom
  fönstret.

  **Hantering:** Spärren stoppar körningen. RK tas bort först när dess fakturor har lämnat fönstret.

- Grundladdningen av fakturorna ger cirka 250 000 meddelanden. Med 50–100 meddelanden per sekund tar den 40–85
  minuter, plus invoice-caches uppslag mot api-service-party för varje kund som inte har slagits upp tidigare. Under
  tiden köar de andra källornas ändringar bakom fakturorna ([beslut 112]).

  **Hantering:** Republish körs utanför kontorstid, och tiden mäts i test först.

- Party gör ett fel per element hos Citizen till att personen inte finns ([beslut 82]). Fakturans kund skickas då utan
  id, och fakturan får inget engagemang.

  **Hantering:** Kunden slås upp igen när fakturan ändras och vid nästa republish ([beslut 108]).

- En person som är 100 år eller äldre och har ett tiosiffrigt personnummer i RK får fel århundrade och hittas inte
  ([beslut 108]). Fakturan får då ingen kund.

  **Hantering:** Godtas.

- Byggs invoice-caches cache om från Raindance i stället för att återställas från en backup, får fakturor som försvann
  under tiden aldrig något `DELETE`.

  **Hantering:** Cachen återställs från en databasbackup.

- En fakturas `sourceModified` är tidpunkten då ändringen upptäcktes ([beslut 109]), så ett jobb som har stått still
  stämplar gamla ändringar som nya.

  **Hantering:** Godtas. Det påverkar bara ordningen i kundvyn.

- En kund med adresskydd saknar sina fakturor i kundvyn ([beslut 110]). Filtret bygger på att Raindance skriver
  `Adresskydd` först i kundens namn, eller i R2 sätter kundreskontratypen `A6` eller `A7` på fakturan. Får en kund i R2
  en faktura av en annan typ, utan att namnet börjar med `Adresskydd`, publiceras den fakturan. I produktion har ingen
  kund det i dag. Får en kund adresskydd efter att fakturorna har publicerats, raderas de först vid nästa nattliga
  körning.

  **Hantering:** Godtas. Fram till dess har party-overview fakturan och kunden, med namn och adress från Citizen eller
  LegalEntity ([§5.4]).

- Cirka 165 000 fakturor lämnar fönstret varje år, och var och en lämnar en tombstone i `source_object` för alltid
  ([beslut 12]). Ingen annan källa raderar i den takten.

  **Hantering:** Tombstonen har inga personuppgifter, eftersom `objectId` är fakturanumret
  ([§11.8]). Växer tabellen för mycket tas [beslut 12] upp igen för `INVOICE`.

[§3.4]: 03-meddelanden.md#34-versionsmatrisen
[§5.3]: 05-synlighet-och-kunddata.md#53-kunder-kontaktpersoner-och-kontaktuppgifter
[§5.4]: 05-synlighet-och-kunddata.md#54-skyddad-identitet
[§6.2]: 06-rest-api.md#62-kundsökning-opensearch
[§14]: 14-uppgifter.md
[beslut 99]: 00-beslutslogg.md#beslut-99-api-designen-följer-rest-på-nivå-2
[§7.2]: 07-integrationer.md#72-citizen-och-legalentity
[§8.2]: 08-teknisk-logg.md#82-radering-av-den-tekniska-loggen
[§11.1]: 11-publicerare.md#111-gemensamt-för-alla-publicerare
[§11.5]: 11-publicerare.md#115-casedata-errand-källan-case_data
[§10]: 10-teststrategi.md
[§12]: 12-drift.md
[§12.1]: 12-drift.md#121-larm-för-dead-letter-köer
[beslut 15]: 00-beslutslogg.md#beslut-15-partsrollerna-avgör-vem-som-är-kund-och-kontaktperson
[beslut 30]: 00-beslutslogg.md#beslut-30-de-administrativa-endpoints-ligger-i-samma-api
[beslut 32]: 00-beslutslogg.md#beslut-32-organisationsnummer-slås-upp-direkt-mot-legalentity
[beslut 48]: 00-beslutslogg.md#beslut-48-okänd-skyddsstatus-när-citizen-inte-svarar
[beslut 27]: 00-beslutslogg.md#beslut-27-skyddad-identitet-med-tre-nivåer
[beslut 35]: 00-beslutslogg.md#beslut-35-ingen-särskild-loggning-av-läsningar-av-skyddade-kunder
[§13.2]: #132-förutsättningar-före-driftsättning
[beslut 37]: 00-beslutslogg.md#beslut-37-casedata-publicerar-bara-sbk_mex-tills-vidare
[beslut 38]: 00-beslutslogg.md#beslut-38-egen-opensearch-container-per-miljö
[beslut 50]: 00-beslutslogg.md#beslut-50-party-assets-publicerar-bara-asset-typer-på-en-vitlista
[§7.1]: 07-integrationer.md#71-uppslag-av-partyid
[beslut 21]: 00-beslutslogg.md#beslut-21-namn-och-adress-nyast-vinner
[§5.5]: 05-synlighet-och-kunddata.md#55-företagsuppgifter
[beslut 58]: 00-beslutslogg.md#beslut-58-företagsuppgifter-lagras-i-en-egen-profil
[beslut 60]: 00-beslutslogg.md#beslut-60-den-tekniska-loggen-gallras-efter-en-lagringstid
[beslut 62]: 00-beslutslogg.md#beslut-62-meddelandeformaten-följer-cloudevents
[§3.6]: 03-meddelanden.md#36-kundradering
[beslut 52]: 00-beslutslogg.md#beslut-52-kontaktpersoner-kontrolleras-mot-skyddad-identitet
[§6.1]: 06-rest-api.md#61-endpoints
[§8.1]: 08-teknisk-logg.md#81-utfall-i-den-tekniska-loggen
[beslut 6]: 00-beslutslogg.md#beslut-6-en-notering-på-en-okänd-kund-skapar-kunden
[§5.1]: 05-synlighet-och-kunddata.md#51-synlighet-per-namespace
[beslut 7]: 00-beslutslogg.md#beslut-7-synlighet-för-engagemang-kontaktuppgifter-och-noteringar
[beslut 68]: 00-beslutslogg.md#beslut-68-lyssnarna-använder-direct-containern
[§5.6]: 05-synlighet-och-kunddata.md#56-kontaktinställningar
[beslut 71]: 00-beslutslogg.md#beslut-71-kontaktinställningarna-sparas-för-alla-med-partyid
[beslut 70]: 00-beslutslogg.md#beslut-70-ett-företags-funktionärer-blir-kontaktpersoner
[beslut 72]: 00-beslutslogg.md#beslut-72-sni-kodernas-sökväg-kommer-från-legalentity-och-lagras-som-ett-träd
[§5.7]: 05-synlighet-och-kunddata.md#57-etiketter
[§3.3]: 03-meddelanden.md#33-flödet-genom-tjänsten
[beslut 25]: 00-beslutslogg.md#beslut-25-fritextsökning-med-hibernate-search-och-en-indexeringskö
[beslut 25b]: 00-beslutslogg.md#beslut-25b-begränsad-frågesyntax-och-kontaktfält-per-namespace
[beslut 29]: 00-beslutslogg.md#beslut-29-den-tekniska-loggen-raderas-inte-automatiskt-vid-gdpr-radering
[beslut 59]: 00-beslutslogg.md#beslut-59-ändringskön-uppdaterar-företagsprofilen-och-kontrollerar-personers-skydd
[beslut 77]: 00-beslutslogg.md#beslut-77-alla-tabeller-har-tidsstämplar-för-gallring
[beslut 101]: 00-beslutslogg.md#beslut-101-en-raderad-kund-får-en-tombstone-i-30-dagar
[§12.2]: 12-drift.md#122-larm-för-oklassade-partsroller
[§13.1]: #131-öppna-frågor
[beslut 79]: 00-beslutslogg.md#beslut-79-noteringarnas-bilagor-lagras-i-databasen
[§3.1]: 03-meddelanden.md#31-krav-på-det-gemensamma-formatet
[§3.5]: 03-meddelanden.md#35-tillämpning
[§11.7]: 11-publicerare.md#117-byggr-via-byggr-integrator-errand-källan-byggr
[§5.2]: 05-synlighet-och-kunddata.md#52-namn-och-adress
[beslut 81]: 00-beslutslogg.md#beslut-81-byggr-integrator-publicerar-byggrs-ärenden
[beslut 82]: 00-beslutslogg.md#beslut-82-byggr-integrator-slår-upp-partyid-via-api-service-party
[beslut 83]: 00-beslutslogg.md#beslut-83-byggr-integrator-skickar-bara-intressenter-med-roller-på-en-vitlista
[beslut 84]: 00-beslutslogg.md#beslut-84-byggr-integrator-publicerar-bara-ärendetyper-på-en-vitlista
[beslut 86]: 00-beslutslogg.md#beslut-86-byggrs-sourcemodified-är-ärendets-datum
[beslut 87]: 00-beslutslogg.md#beslut-87-byggr-integrators-outbox-avviker-från-111
[beslut 90]: 00-beslutslogg.md#beslut-90-folkbokföringens-status-lagras-en-gång-per-person
[§12.3]: 12-drift.md#123-larm-för-den-nattliga-kontrollen
[§3.7]: 03-meddelanden.md#37-felhantering
[§2]: 02-principer.md
[§11.8]: 11-publicerare.md#118-invoice-cache-invoice
[beslut 3]: 00-beslutslogg.md#beslut-3-källsystemen-är-master-och-payloaden-lagras-aldrig
[beslut 12]: 00-beslutslogg.md#beslut-12-versionsvakt-i-ett-register-per-källobjekt
[beslut 33]: 00-beslutslogg.md#beslut-33-partsrollerna-sätts-via-rest-vid-driftsättning
[beslut 104]: 00-beslutslogg.md#beslut-104-invoice-cache-publicerar-raindances-kundfakturor
[beslut 108]: 00-beslutslogg.md#beslut-108-invoice-cache-slår-upp-partyid-och-skickar-kunden-utan-namn-och-adress
[beslut 109]: 00-beslutslogg.md#beslut-109-invoice-caches-sourcemodified-är-tidpunkten-då-ändringen-upptäcks
[beslut 110]: 00-beslutslogg.md#beslut-110-fakturor-till-kunder-med-adresskydd-publiceras-inte
[beslut 111]: 00-beslutslogg.md#beslut-111-fakturanumret-är-fakturans-nyckel-och-r2-går-före-rk
[beslut 17]: 00-beslutslogg.md#beslut-17-en-lyssnare-och-en-mappning-för-alla-källor
[beslut 112]: 00-beslutslogg.md#beslut-112-en-gemensam-exchange-för-alla-källor
[§3.2]: 03-meddelanden.md#32-topologi
[beslut 115]: 00-beslutslogg.md#beslut-115-relayn-avbryter-körningen-vid-första-misslyckade-publicering
[beslut 113]: 00-beslutslogg.md#beslut-113-källornas-kö-rymmer-en-grundladdning
[beslut 114]: 00-beslutslogg.md#beslut-114-crm-object-behåller-alternate-exchange
[beslut 116]: 00-beslutslogg.md#beslut-116-lyssnaren-hoppar-över-en-källa-den-inte-känner
[beslut 118]: 00-beslutslogg.md#beslut-118-ändringskön-får-ett-eget-kontrakt-med-kind-events
[beslut 119]: 00-beslutslogg.md#beslut-119-sökindexets-larm-ger-restricted
[§11.2]: 11-publicerare.md#112-supportmanagement-errand
[beslut 124]: 00-beslutslogg.md#beslut-124-begränsade-ärenden-i-sm-publiceras-maskerade

