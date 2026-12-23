# ZShop — Cadre de référence technique et fonctionnel de la saga
*Ce document couvre uniquement la partie saga orchestrée de ZShop.*

## 1. Périmètre et principes

Le périmètre couvre uniquement le POC Java/Spring Boot d'**orchestration de saga** avec **Eventuate Tram Sagas**, autour d'un processus de checkout. Il contient **une unique saga**, `CheckoutSaga`, et **quatre microservices**. L'objectif est de démontrer la coordination distribuée et les compensations, sans ajouter de mécanismes de production non nécessaires.

Décisions établies :

- Le modèle est une **saga orchestrée** (Simple Saga DSL), pas une chorégraphie par événements métiers.
- Les participants communiquent avec l'orchestrateur par **commandes et replies Eventuate**, transportées via outbox/CDC/Kafka.
- Chaque service possède sa **base PostgreSQL logique** ; aucun partage direct d'entité métier.
- Le service orchestrateur **ne possède pas d'agrégat `Checkout` JPA ni de table métier `checkouts`**. Il conserve les données techniques de saga gérées par Eventuate.
- Le `checkoutId` est un **UUID de corrélation** généré par la façade de l'orchestrateur. Il est distinct du `sagaId` technique Eventuate.
- **Une unique saga orchestrée (`CheckoutSaga`), couvrant cinq scénarios fonctionnels validés.**
- Deux modes de déploiement alternatifs validés : microservices locaux (`bootRun`) ou entièrement conteneurisés ; mêmes contrats métier et mêmes tests fonctionnels.
- La gestion exhaustive des pannes, supervision, relance manuelle, DLQ, authentification PSP et autres sujets de résilience ne font **pas** partie de cette version.

## 2. Arborescence de travail
*L'arborescence présente uniquement les éléments impliqués dans la saga.*

```text
zshop/
├── .gitignore
├── .gitattributes
├── README.md
├── docs/
│   └── ZSHOP_CADRE_DE_REFERENCE_SAGA.md
├── zshop-checkout-orchestrator/
├── zshop-order-placement/
├── zshop-catalog-management/
├── zshop-payment-processing/
└── zshop-deployment/
    ├── docker/
    │   ├── docker-compose.yaml          # déploiement intégral Docker
    │   ├── docker-compose-local.yaml    # infrastructure seule
    │   ├── .env
    │   └── postgres/init/...
    └── scripts/
        ├── start-zshop-local.sh
        ├── stop-zshop-local.sh
        └── ets-saga-testing.sh
```

Les quatre applications sont des **projets Gradle distincts**, avec leur propre `build.gradle`.

### Versions et socle technique

| Élément | Référence                                                                                     |
|---|-----------------------------------------------------------------------------------------------|
| Java | **21**                                                                                        |
| Spring Boot | **3.5.14**                                                                                    |
| Gradle Wrapper | **8.14.4**                                                                                    |
| Eventuate | BOM `io.eventuate.platform:eventuate-platform-dependencies:2026.0.RELEASE`                    |
| Tram Core / Tram Sagas | Versions utilisées : **0.37.0.RELEASE / 0.26.0.RELEASE**, pilotées par le BOM                 |
| Persistance | PostgreSQL **16**, Spring Data JPA / Hibernate ; Flyway                                       |
| Messagerie | Kafka, ZooKeeper, Eventuate CDC **polling** |
| Déploiement | Docker Compose, Cloud Native Buildpacks (Paketo), `bootBuildImage` |
| Santé applicative | Spring Boot Actuator, Tiny Health Checker (THC) pour les conteneurs |
| Tests | JUnit 5, Mockito / `@MockitoBean`, `@WebMvcTest`, Testcontainers PostgreSQL, Bash + curl + jq |

Les dépendances, paramètres et propriétés de configuration sont ceux des `build.gradle`, `application.yaml`, des deux fichiers Compose et du `.env` du dépôt.

## 3. Architecture applicative

### Services, ports et responsabilités

| Service | Port hôte | Base | Responsabilité                                                      |
|---|---:|---|---------------------------------------------------------------------|
| `zshop-checkout-orchestrator` | **9002** | `zshop_checkout_db` | Démarrer et piloter `CheckoutSaga`                                  |
| `zshop-order-placement` | **9004** | `zshop_order_db` | Agrégat `Order`, transitions `PENDING` → `APPROVED`/`REJECTED`      |
| `zshop-catalog-management` | **9001** | `zshop_catalog_db` | Agrégat `Item`, stock disponible et `StockReservation`              |
| `zshop-payment-processing` | **9003** | `zshop_payment_db` | Agrégat `Payment`, simulation de l'invocation PSP et reply différée |

### Vue logique des interactions applicatives

![Scénario nominal de la saga ZShop](./zshop-saga-workflow.svg)

Vue logique des interactions applicatives dans le cadre du scénario nominal de la saga. Les interactions principales sont numérotées. Les replies des participants sont représentées par des relations de type Flow. Le sens des flèches indique le sens de circulation des messages. Les mécanismes de communication sous-jacents (Eventuate Tram et Kafka) ne sont volontairement pas représentés.
Le PSP n'est pas implémenté dans le POC. La création de la session de paiement (étape 5) est simulée au sein de Payment Processing. L'acte de paiement (étape 7) n'est pas implémenté. La notification du résultat du paiement par le PSP (étape 8) est simulée par une requête HTTP POST vers le webhook de Payment Processing.
cette vue logique présente uniquement les interactions de la saga.

### Flux conceptuel de l'orchestration

```text
Client HTTP
    │ POST /checkouts
    ▼
Checkout Orchestrator (CheckoutSaga)
    ├── CreateOrderCommand ─────────► Order Placement
    ├── ReserveStockCommand ────────► Catalog Management
    ├── CreatePendingPaymentCommand ► Payment Processing
    │                                  ▲
    │                                  │ POST /payments/{id}/webhook
    │                                  └── PSP simulé / appel de test
    └── ApproveOrder / ReleaseStock / RejectOrder selon les replies
```

**Attention :** les flèches portant des commandes Saga sont des échanges **Eventuate**, non des appels REST entre microservices. Les GET HTTP exposés par les participants servent notamment à l'observation et aux tests.

### Canaux de commandes et de replies

- `order-destination`
- `catalog-destination`
- `payment-destination`

Canal de reply de l'orchestrateur :  
`com.zshop.checkout.messaging.saga.CheckoutSaga-reply`.

## 4. Contrats HTTP existants

### Checkout Orchestrator

`POST http://localhost:9002/checkouts`

```json
{
  "customerId": "cust-001",
  "itemId": 2,
  "quantity": 2,
  "totalAmount": 44.00
}
```

**Réponse : `202 Accepted`**, corps contenant **uniquement** :

```json
{"checkoutId": "UUID"}
```

Contraintes du record `CheckoutRequest` : `customerId` non blanc, au plus 255 caractères ; `itemId` et `quantity` positifs ; `totalAmount` positif et au plus deux décimales (`@Digits(integer=17, fraction=2)`). Une requête invalide donne `400`.

### Order Placement — consultation uniquement

- `GET /orders/{orderId}`
- `GET /orders/by-checkout/{checkoutId}`

Réponse `200` : `orderId`, `checkoutId`, `status`, `rejectionReason`. Ressource inexistante : `404`.

**La création, l'approbation et le rejet de l'Order utilisés par la saga passent par les commandes Eventuate**, pas par des endpoints POST/PUT métier.

### Catalog Management — administration et observation

- `POST /items` → `201 Created`, corps `ItemResponse` et en-tête `Location`
- `GET /items` → `200`, liste des articles
- `GET /items/{itemId}` → `200` ou `404`
- `PATCH /items/{itemId}` → `200` ou erreur

`ItemResponse` expose `itemId`, `name`, `price`, `availableQuantity`.

Le `PATCH` accepte facultativement `name`, `price` et `stockAdjustment`. Une propriété absente reste inchangée ; le DTO impose qu'au moins une propriété soit présente. **`stockAdjustment` est un delta**, pas une affectation de quantité absolue. Un ajustement conduisant hors des bornes de l'entier donne un `409 Conflict` ; un conflit optimiste HTTP est également traité en `409`.

`availableQuantity` désigne le **stock encore disponible à la réservation**, et non le stock physique total. Une lecture HTTP n'est pas une garantie de réservation future.

### Payment Processing

- `GET /payments/by-checkout/{checkoutId}` → `200` avec `paymentId`, `checkoutId`, `paymentStatus`, `redirectUrl`, `failureReason`, ou `404`
- `POST /payments/{paymentId}/webhook` → `204 No Content` si le webhook est accepté

Exemples de webhooks :

```json
{"status":"AUTHORIZED","reason":null}
```

```json
{"status":"DECLINED","reason":"CARD_DECLINED"}
```

Validation : `status` obligatoire ; `reason` non vide pour `DECLINED`. Les deux webhooks **identiques et successifs** sont acceptés sans double transition ni double reply.

**Simulation PSP :** un montant `>= 10000` provoque `PSP_SESSION_CREATION_FAILED` lors de la création de session, avant la création d'un `Payment`. Le `redirectUrl` de démonstration n'est pas la preuve de l'intégration d'un véritable PSP.

## 5. Agrégats, états et invariants

### `Order` — Order Placement

- États : `PENDING`, `APPROVED`, `REJECTED`.
- Création : statut `PENDING`, unicité SQL du `checkout_id`.
- Approbation ou rejet uniquement depuis `PENDING` (sauf répétition cohérente déjà traitée).
- Un rejet répété avec une **raison identique** est idempotent ; avec raison contradictoire, il est refusé.
- La reply `OrderRejectedReply` reprend **la raison réellement persistée**.
- `OrderApplicationService.createOrder()` retourne l'Order déjà existant pour le même `checkoutId` ; aucune validation supplémentaire de `customerId`/`totalAmount` en cas de répétition n'a été retenue pour le POC.
- `@Version` JPA, audit JPA activé dans `config/JpaAuditingConfiguration`.

### `Item` / `StockReservation` — Catalog Management

- `Item` contient `availableQuantity`, `price`, `name`, `@Version`.
- `reserve()` décrémente le stock ; `restore()` le restitue.
- `reserveStock()` reste idempotent par `checkoutId`, avec vérification de cohérence `itemId` et `quantity` lorsqu'une réservation existe.
- `releaseStock()` est un **no-op** si la réservation est déjà absente ; contradiction sur un `reservationId` existant → exception de cohérence.
- `INSUFFICIENT_STOCK` et `ITEM_NOT_FOUND` sont convertis en `StockReservationFailedReply` (`FAILURE`).
- Le participant inclut `OptimisticLockingDecoratorConfiguration` pour les conflits optimistes sur les commandes Eventuate.
- Les modifications REST du stock passent par `CatalogApplicationService.updateItem()` et `Item.adjustStock()` ; **le retry Eventuate ne s'applique pas aux requêtes HTTP**.
- Les données de démonstration sont chargées par `ItemDataLoader` lorsque `zshop.catalog.testdata.enabled=true` ; `bootRun` active cette propriété en mode local ; `ZSHOP_CATALOG_TESTDATA_ENABLED: "true"` l'active dans le Compose intégral. Le loader supprime les articles existants puis recrée les deux articles de démonstration à chaque démarrage activé.

### `Payment` / `PaymentReplyContext` — Payment Processing

- États `PENDING`, `AUTHORIZED`, `DECLINED`.
- Un paiement créé et en attente ne produit **pas** de reply finale immédiatement.
- `PaymentReplyContext` persiste le `CommandReplyToken` (canal et en-têtes) pour permettre la reply **après webhook**.
- `Payment.authorize()` / `decline()` renvoient un booléen de changement ; un second webhook identique déclenche un **no-op**.
- `Payment.decline(reason)` interdit une raison absente ou blanche.
- `PaymentReplyContext.replyEnqueued`, `@Version`, et l'outbox évitent la double mise en queue de la reply.
- `PaymentDeclinedReply` est envoyée avec outcome **`SUCCESS`** : le refus du paiement est un **résultat métier obtenu correctement** ; la branche forward libère alors le stock et rejette l'Order.
- `PaymentCreationFailedReply` pour l'échec PSP est envoyée avec **`FAILURE`** et déclenche les compensations natives.
- `@Version` sur `Payment` et `PaymentReplyContext` ; audit JPA activé dans `config/JpaAuditingConfiguration`.

## 6. Définition et cinq parcours de `CheckoutSaga`

**Données persistées de saga (`CheckoutSagaData`) :** `checkoutId`, `customerId`, `itemId`, `quantity`, `totalAmount`, `orderId`, `stockReservationId`, `paymentId`, `paymentOutcome`, `failureReason`.

La DSL effectue : `CreateOrder` → `ReserveStock` → `CreatePendingPayment` → branche conditionnelle selon la reply Payment.

| N° | Déclencheur | Commandes / effets essentiels | Order final | Saga |
|---:|---|---|---|---|
| **1** | Paiement autorisé | CreateOrder → ReserveStock → CreatePendingPayment → ApproveOrder ; réservation conservée | `APPROVED` | `end_state=true`, `compensating=false`, `failed=false` |
| **2** | Paiement refusé | CreateOrder → ReserveStock → CreatePendingPayment → **ReleaseStock → RejectOrder** (forward conditionnel) | `REJECTED`, `CARD_DECLINED` | `end_state=true`, `compensating=false`, `failed=false` |
| **3** | Échec simulation PSP (`amount >= 10000`) | CreateOrder → ReserveStock → CreatePendingPayment (`FAILURE`) → compensation ReleaseStock → RejectOrder | `REJECTED`, `PSP_SESSION_CREATION_FAILED` | `end_state=true`, `compensating=true`, `failed=false` |
| **4** | Stock insuffisant | CreateOrder → ReserveStock (`FAILURE`) → compensation RejectOrder ; pas de Payment | `REJECTED`, `INSUFFICIENT_STOCK` | `end_state=true`, `compensating=true`, `failed=false` |
| **5** | Article inexistant | CreateOrder → ReserveStock (`FAILURE`) → compensation RejectOrder ; pas de réservation ni Payment | `REJECTED`, `ITEM_NOT_FOUND` | `end_state=true`, `compensating=true`, `failed=false` |

**Important :** `failed=false` n'est **pas** synonyme de réussite du processus. Pour détecter la compensation, consulter la **colonne** `eventuate.saga_instance.compensating`, pas uniquement le JSON `state_name`.

`CheckoutSaga` vérifie la corrélation des replies (`checkoutId`) et les identifiants/attributs pertinents (Order, réservation, Payment, quantités, raisons). Les replies incohérentes lèvent `InconsistentReplyException` ; il n'existe **pas** de compensation automatique pour ces anomalies techniques.

## 7. Données et infrastructure

Quatre bases logiques PostgreSQL, toutes initialisées par migrations Flyway :

| Base | Tables métier | Tables techniques notables |
|---|---|---|
| `zshop_checkout_db` | Aucune table `checkouts` | `eventuate.message`, `eventuate.received_messages`, `eventuate.saga_instance` et tables associées |
| `zshop_order_db` | `orders` | `eventuate.message`, `eventuate.received_messages` |
| `zshop_catalog_db` | `items`, `stock_reservations` | `eventuate.message`, `eventuate.received_messages` |
| `zshop_payment_db` | `payments`, `payment_reply_contexts` | `eventuate.message`, `eventuate.received_messages` |

### 7.1. Infrastructure commune

| Service Docker | Image / tag (configuration actuelle) | Ports hôte |
|---|---|---|
| `zshop-postgres` | `postgres:16` | 5432 |
| `zshop-zookeeper` | `eventuateio/eventuate-zookeeper:latest` | 2181 |
| `zshop-kafka` | `eventuateio/eventuate-kafka:0.21.0.BUILD-SNAPSHOT` | 9092, 29092 |
| `zshop-cdc` | `eventuateio/eventuate-cdc-service:0.19.0.RELEASE` | 8099 → 8080 |

Les tags des trois images Eventuate sont définis dans `docker/.env`. Kafka utilise ZooKeeper (pas KRaft). Via le listener `LX`, le broker communique l'adresse `localhost:9092` aux clients s'exécutant localement sur l'hôte ; via le listener `LC`, il communique l'adresse `zshop-kafka:29092` aux clients s'exécutant au sein du réseau Docker.

Le script `postgres/init/create-database.sql` crée les quatre bases logiques. Chaque microservice reste propriétaire de ses migrations Flyway, y compris les tables techniques Eventuate.

Le CDC unique comporte quatre readers `polling` et quatre pipelines `eventuate-tram`, ciblant chacun `eventuate.message` dans la base correspondante.

| Reader | Pipeline | Base | Outbox ID | `leadershipLockPath` |
|---|---|---|---:|---|
| `checkoutreader` | `checkoutpipeline` | `zshop_checkout_db` | 1 | `/eventuatelocal/cdc/leader/checkout` |
| `orderreader` | `orderpipeline` | `zshop_order_db` | 2 | `/eventuatelocal/cdc/leader/order` |
| `catalogreader` | `catalogpipeline` | `zshop_catalog_db` | 3 | `/eventuatelocal/cdc/leader/catalog` |
| `paymentreader` | `paymentpipeline` | `zshop_payment_db` | 4 | `/eventuatelocal/cdc/leader/payment` |

### 7.2. Architecture résultante — dépendances techniques directes

```mermaid
flowchart TD
    MS["4 microservices<br/>Checkout orchestrator · Order placement · Catalog management· Payment processing"]
    PG[("PostgreSQL<br/> 1 base par service")]
    K["Kafka"]
    CDC["Eventuate CDC<br/>4 readers polling"]
    ZK["ZooKeeper"]

    MS -->|JDBC| PG
    MS -->|Kafka API| K
    CDC -->|Polling JDBC| PG
    CDC -->|Publication| K
    K -->|Métadonnées / coordination| ZK
    CDC -->|Leadership des readers| ZK
```

Les flèches vont du composant dépendant vers la ressource utilisée. ZooKeeper reste nécessaire au broker Kafka et au mécanisme de leadership du CDC, y compris en mono-instance. **Les quatre microservices ne configurent plus de connexion directe à ZooKeeper**, ni dans `application.yaml`, ni dans leur service Compose.

La dépendance d'initialisation du CDC envers les quatre microservices (création des tables par Flyway) est distincte de ces dépendances techniques.

### 7.3. Configuration commune des applications

Les quatre `application.yaml` conservent les adresses locales. En mode entièrement conteneurisé, Compose les surcharge par variables d'environnement.

| Propriété | Mode local | Mode Docker |
|---|---|---|
| `spring.datasource.url` | `jdbc:postgresql://localhost:5432/<base>` | `jdbc:postgresql://zshop-postgres:5432/<base>` |
| `eventuatelocal.kafka.bootstrap.servers` | `localhost:9092` | `zshop-kafka:29092` |
| Ports HTTP | 9001 / 9002 / 9003 / 9004 | Identiques, publiés sur l'hôte |

Les quatre projets déclarent `spring-boot-starter-actuator`. Configuration commune :

```yaml
management:
  endpoint:
    health:
      probes:
        enabled: true
      group:
        readiness:
          include: readinessState, db
          show-details: always
```

- `/actuator/health/liveness` : `livenessState` (sans contrôle PostgreSQL).
- `/actuator/health/readiness` : `readinessState` et `db` ; HTTP 200 si `UP`, HTTP 503 si `DOWN`.
- La sonde readiness sert de barrière avant le démarrage du CDC ; elle ne sonde ni Kafka ni le CDC. Elle indique si le service est prêt à recevoir du trafic

### 7.4. Deux modes de déploiement validés - périmètre saga

Pour les procédures de déploiement global de ZShop, incluant la gateway, se référer au [README](../README.md). Les éléments suivants décrivent les spécificités du périmètre saga.


| | Mode local | Mode entièrement conteneurisé |
|---|---|---|
| Compose | `docker-compose-local.yaml` | `docker-compose.yaml` |
| Conteneurs du périmètre saga | 4 (infrastructure) | 8 (infrastructure + applications métier) |
| Applications | `./gradlew bootRun` | Images OCI construites localement |
| Orchestration du démarrage | `start-zshop-local.sh` | Docker Compose |
| Sonde applicative | curl, HTTP 200 | THC, code de retour 0 |
| Démarrage CDC | Après les readiness applicatives(la gateway zshop-edge est démarrée dans le script global) | Après les quatre `service_healthy` |
| Arrêt nominal | `stop-zshop-local.sh` | `docker compose down -v` |

Les modes sont **exclusifs**.
#### Mode entièrement conteneurisé

Chaque `build.gradle` configure `bootBuildImage` avec le nom du projet (image `<nom-du-projet>:latest`), `BP_JVM_VERSION=21.*`, `BP_HEALTH_CHECKER_ENABLED=true` et les deux Buildpacks :

```groovy
buildpacks = [
    "urn:cnb:builder:paketo-buildpacks/java",
    "docker.io/paketobuildpacks/health-checker:latest"
]
```

Les services applicatifs utilisent `pull_policy: never`. Chaque conteneur configure `THC_PORT` avec son port HTTP et `THC_PATH: /actuator/health/readiness`.

```yaml
healthcheck:
  test: ["CMD", "/workspace/health-check"]
  interval: 5s
  timeout: 3s
  retries: 12
  start_period: 30s
```

Dépendances Compose :

| Service dépendant | Condition `service_healthy` | Condition `service_started` |
|---|---|---|
| Kafka | — | ZooKeeper |
| Chaque microservice | PostgreSQL | Kafka |
| CDC | PostgreSQL et les microservices | Kafka et ZooKeeper |

Les dépendances techniques directes du CDC restent déclarées malgré leur redondance transitive pour l'ordre nominal de démarrage. Les quatre dépendances applicatives assurent l'attente de l'initialisation Flyway.

PostgreSQL : `pg_isready -h 127.0.0.1 -U zshop -d postgres` ; intervalle 10 s, timeout 5 s, 10 tentatives. Aucun healthcheck supplémentaire pour Kafka, ZooKeeper ou CDC : leur état `Started` ne garantit pas la disponibilité effective de leur service.

Pour la construction des images, depuis la racine du dépôt local (à renouveler après modification des applications), se référer au [README](../README.md).

Démarrage et arrêt, depuis `zshop-deployment/docker` :

```bash
docker compose up -d
# arrêt nominal et suppression des volumes
docker compose down -v
```

#### Mode de développement local

Depuis `zshop-deployment/` :

```bash
./scripts/start-zshop-local.sh
# arrêt nominal et suppression des volumes
./scripts/stop-zshop-local.sh
```

`start-zshop-local.sh` sélectionne explicitement `docker-compose-local.yaml` avec `-f`. Séquence :

1. Vérification de `curl`, des ports HTTP libres (9000 à 9004 dans le script global) et de l'absence de CDC déjà en cours d'exécution.
2. PostgreSQL, ZooKeeper et Kafka sont démarrés (`up -d --wait --wait-timeout 120`), puis leurs ports TCP (5432, 2181 et 9092) sont contrôlés (120 s par attente).
3. Les microservices Spring Boot sont lancés en arrière-plan avec `bootRun` ; les PID sont enregistrés dans `.pids/` et les logs dans les projets (`bootRun.log`).
4. Le script attend la réponse HTTP 200 des endpoints readiness (180 s par application, requêtes curl bornées à 5 s) avant de démarrer le CDC Eventuate depuis le même fichier Compose. Le script global attend également la réponse de la readiness de `zshop-edge`.

Le script d'arrêt envoie un signal d'arrêt aux PID enregistrés et supprime les logs, arrête l'infrastructure avec `docker compose -f "$COMPOSE_FILE" down -v` et nettoie `.pids/`. Les procédures globales et les spécificités de la gateway figurent dans le [README](../README.md) et le [cadre de référence API Gateway](./ZSHOP_CADRE_DE_REFERENCE_GATEWAY.md).

### 7.5. Cycle de vie des données

Environnement de démonstration **jetable** : aucun volume PostgreSQL durable dédié n'est déclaré ; les scripts SQL d'initialisation sont montés dans le conteneur. L'arrêt nominal inclut `down -v` afin de supprimer les volumes associés et de repartir de bases vierges.

`ItemDataLoader` est conservé en l'état. Un simple `restart` ne réinitialise pas les données : le redémarrage isolé du Catalog avec des réservations existantes peut provoquer une violation de clé étrangère (au niveau de stock_reservations) lors de la suppression des articles. Ce cas ne fait pas partie du cycle nominal.

### 7.6. Dimensionnement des ressources

Le dimensionnement est adapté à un environnement de développement
et de démonstration sous Windows 11 Pro, WSL 2 (Ubuntu) et Docker Desktop,
sur une machine disposant de 16 Go de RAM.

#### Limites mémoire des conteneurs - périmètre saga

Les limites sont déclarées dans les fichiers Compose via
`deploy.resources.limits.memory`.

| Conteneur | Limite mémoire |
|---|---:|
| Checkout Orchestrator | 768 Mio |
| Order Placement | 768 Mio |
| Catalog Management | 768 Mio |
| Payment Processing | 768 Mio |
| PostgreSQL | 512 Mio |
| Kafka | Non définie |
| ZooKeeper | Non définie |
| Eventuate CDC | Non définie |

Aucune limitation CPU n'est configurée.
Les paramètres internes de PostgreSQL restent inchangés.

#### Dimensionnement des JVM applicatives

Les quatre conteneurs applicatifs déclarent les variables
d'environnement runtime Paketo suivantes :

- `BPL_JVM_THREAD_COUNT: "100"`
- `BPL_JVM_HEAD_ROOM: "10"`

Le Java Memory Calculator de Paketo dimensionne automatiquement
la mémoire JVM à partir de la limite mémoire du conteneur.
Aucune valeur explicite de `-Xmx` n'est configurée.
`BPL_JVM_THREAD_COUNT` représente le nombre prévisionnel de threads
utilisé pour le calcul du budget mémoire JVM, et non une limite
du nombre de threads pouvant être créés à l'exécution.

#### Dimensionnement des pools applicatifs

Configuration commune aux quatre `application.yaml`,
applicable aux deux modes de déploiement :

| Propriété | Valeur |
|---|---:|
| `spring.datasource.hikari.minimum-idle` | 1 |
| `spring.datasource.hikari.maximum-pool-size` | 5 |
| `server.tomcat.threads.min-spare` | 2 |
| `server.tomcat.threads.max` | 20 |

Le graceful shutdown du serveur HTTP repose sur le comportement
par défaut de Spring Boot 3.5.14.

## 8. Tests et non-régression
Les tests peuvent également être exécutés via la gateway **zshop-edge** ; se référer au [README](../README.md).

### Tests Java présents dans le dépôt

- **Checkout orchestrator :** `CheckoutControllerTests` (`@WebMvcTest`), `CheckoutFacadeTests`.
- **Catalog management:** `OptimisticLockingDecoratorTests`, `CatalogOptimisticLockingIntegrationTests` (PostgreSQL 16 via Testcontainers, conflit réel et retry), et test de contexte.
- **Order placement :** `OrderTests` (transitions et idempotence du rejet).
- **Payment processing:** `PaymentProcessingControllerTests` (`@WebMvcTest`), `PaymentTests`.

### Test fonctionnel de l'application

Script unique : `zshop-deployment/scripts/ets-saga-testing.sh`.

```bash
cd zshop-deployment
./scripts/ets-saga-testing.sh          # menu interactif
./scripts/ets-saga-testing.sh all      # les 5 scénarios
./scripts/ets-saga-testing.sh 1 2 3    # sélection
```

- Identique dans les deux modes, exécuté sur l'hôte ; ne démarre ni n'arrête l'application. Appels HTTP métier et lectures SQL de vérification.
- Trace la provenance des informations (`[service][HTTP]`, `[service][SQL]`, `[Saga/Eventuate]`), le déroulement et les identifiants.
- Vérifie les états participants, stocks, réservations, état de saga, outbox des commandes et replies.
- Pour 1 et 2 : **deux requêtes webhook identiques successives**, puis contrôle d'**une seule reply Payment**.
- Le script retrouve par défaut les articles de démonstration **par leurs noms** (`figurine Kamen Rider`, `biographie Michael Mann`), sauf si `ITEM_FIGURINE`/`ITEM_BOOK` sont fournis. Il suppose donc un jeu de données présent ou une configuration explicite.
- Le scénario 1 consomme deux unités de stock **par exécution** : la répétition de l'ensemble du scénario n'est pas idempotente.

