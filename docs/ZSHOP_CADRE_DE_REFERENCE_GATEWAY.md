# ZShop — Cadre de référence technique de l'API Gateway

*Ce document couvre le composant `zshop-edge` et son intégration dans ZShop. La logique métier et l'orchestration de saga sont décrites dans le [cadre de référence de la saga](./ZSHOP_CADRE_DE_REFERENCE_SAGA.md).*

## 1. Périmètre et principes retenus

L'API Gateway est introduite en frontal des quatre microservices métier de ZShop .

Décisions établies :

- `zshop-edge` est une application Spring Boot indépendante, dédiée au routage HTTP.
- La gateway constitue un point d'entrée commun aux clients ZShop et au PSP simulé.
- Les chemins, les méthodes HTTP et les contenus métier sont conservés lors du routage. Seul l'en-tête de réponse Location est réécrit lors de la création d'un article afin de masquer l'adresse du microservice aval.
- Les interactions asynchrones Eventuate Tram (commandes et replies via outbox/CDC/Kafka) ne transitent pas par la gateway.
- Les ports des microservices restent accessibles directement depuis l'hôte pour l'expérimentation et les tests. La gateway n'est pas encore un point d'entrée exclusif au niveau réseau.
- Ni la gestion des identités et des accès, ni la résilience, ni le calcul ou la validation du prix ne sont implémentés dans la gateway à ce stade.

## 2. Socle technique

| Élément | Référence |
|---|---|
| Projet Gradle | `zshop-edge` |
| Java | 21 |
| Spring Boot | 4.2.0 |
| Spring Cloud | BOM `org.springframework.cloud:spring-cloud-dependencies:2026.0.0` (Paddington) |
| Spring Cloud Gateway | 5.1.0 |
| Framework web / serveur | Spring WebFlux / Reactor Netty |
| Santé applicative | Spring Boot Actuator |
| Déploiement | Gradle, Cloud Native Buildpacks (Paketo), Docker Compose |
| Port HTTP | 9000 |

Le modèle réactif WebFlux est retenu pour traiter les entrées-sorties réseau sans mobiliser un thread de traitement bloquant pour chaque requête en attente de réponse d'un service aval. Reactor Netty assure la réception des requêtes HTTP et les appels vers les services avals.

La gateway utilise les starters suivants :

```groovy
implementation 'org.springframework.cloud:spring-cloud-starter-gateway-server-webflux'
implementation 'org.springframework.boot:spring-boot-starter-actuator'
```

La compatibilité de Spring Boot 4.2.0 avec Spring Cloud 2026.0.0 est indépendante des versions Spring Boot 3.5.14 utilisées par les services métier : les applications sont déployées séparément et interagissent par HTTP. La gateway ne dépend ni d'Eventuate ni des bases PostgreSQL de la saga.

## 3. Architecture applicative

![Positionnement de l'API Gateway dans ZShop](./zshop_api_gateway.svg)

Vue logique du routage HTTP depuis les clients ZShop et le PSP vers les quatre microservices métier. Les flèches représentent le sens des appels HTTP. Les échanges internes de la saga ne sont pas représentés.

Le PSP externe n'est pas implémenté dans cette version : les appels de notification du résultat du paiement sont simulés par une requête POST webhook. La consultation du paiement permet de récupérer un `redirectUrl` simulé, sans exécuter de véritable transaction de paiement.

## 4. Définition des routes HTTP

Dans `zshop-edge/src/main/resources/application.yaml`, les routes sont définies sous `spring.cloud.gateway.server.webflux.routes`.

| Identifiant | Méthode | Prédicat Path | Variable d'environnement | Port aval |
|---|---|---|---|---:|
| `catalog-route` | GET | `/items`, `/items/**` | `CATALOG_MANAGEMENT_URL` | 9001 |
| `catalog-create-route` | POST | `/items` | `CATALOG_MANAGEMENT_URL` | 9001 |
| `catalog-update-route` | PATCH | `/items/{itemId}` | `CATALOG_MANAGEMENT_URL` | 9001 |
| `checkout-route` | POST | `/checkouts` | `CHECKOUT_ORCHESTRATOR_URL` | 9002 |
| `order-route` | GET | `/orders/**` | `ORDER_PLACEMENT_URL` | 9004 |
| `payment-route` | GET | `/payments/by-checkout/{checkoutId}` | `PAYMENT_PROCESSING_URL` | 9003 |
| `payment-webhook-route` | POST | `/payments/{paymentId}/webhook` | `PAYMENT_PROCESSING_URL` | 9003 |

Les prédicats `Path` et `Method` d'une même route sont combinés par un ET logique. Les URI des services avals sont définies avec une adresse locale par défaut et sont surchargées par des variables d'environnement dans le mode entièrement conteneurisé.

Exemple de configuration pour les deux routes de paiement :

```yaml
spring:
  cloud:
    gateway:
      server:
        webflux:
          routes:
            - id: payment-route
              uri: ${PAYMENT_PROCESSING_URL:http://localhost:9003}
              predicates:
                - Path=/payments/by-checkout/{checkoutId}
                - Method=GET

            - id: payment-webhook-route
              uri: ${PAYMENT_PROCESSING_URL:http://localhost:9003}
              predicates:
                - Path=/payments/{paymentId}/webhook
                - Method=POST
```

Les deux routes ciblent le même service, mais sont distinctes pour permettre ultérieurement des politiques de sécurité et de résilience différentes. La consultation du paiement est destinée au client ZShop ; le webhook est destiné au PSP.

Les opérations de consultation et d'administration du catalogue font l'objet de routes distinctes afin de permettre ultérieurement l'application de politiques de résilience spécifiques. Les contrats HTTP des microservices métier restent décrits dans le [cadre de référence de la saga](./ZSHOP_CADRE_DE_REFERENCE_SAGA.md) .
À ce stade, les opérations d'administration ne sont pas protégées par un mécanisme d'authentification ou d'autorisation.

La route `catalog-create-route` utilise le filtre `RewriteLocationResponseHeader` pour réécrire l'entête `Location` de la réponse HTTP en remplaçant l'adresse du service aval  par celle de la gateway.

## 5. Configuration et dimensionnement de Reactor Netty

Reactor Netty s'appuie sur un ensemble de boucles événementielles (Event Loop Group) pour gérer les entrées-sorties réseau de manière non bloquante. Chaque Event Loop s'exécute sur un thread worker et peut prendre en charge les événements de plusieurs connexions réseau.

Par défaut, les ressources de l'Event Loop Group sont partagées entre le serveur HTTP Reactor Netty, qui gère les échanges avec les clients de la gateway, et le client HTTP Reactor Netty, qui gère les échanges avec les microservices avals.

En l'absence de configuration explicite, le nombre de workers correspond au nombre de processeurs disponibles à la JVM, avec un minimum de quatre.

Le nombre de workers est fixé à quatre pour les deux modes de déploiement, via la propriété système JVM `reactor.netty.ioWorkerCount`. Ce paramètre ne limite pas la gateway à quatre requêtes simultanées ; il dimensionne le groupe de threads réseau, pas le nombre de requêtes concurrentes.

Mode local, dans `build.gradle` :

```groovy
tasks.named('bootRun') {
    systemProperty 'reactor.netty.ioWorkerCount', '4'
}
```

Mode entièrement conteneurisé, dans l'environnement du service `zshop-edge` :

```yaml
JAVA_TOOL_OPTIONS: "-Dreactor.netty.ioWorkerCount=4"
BPL_JVM_THREAD_COUNT: "100"
BPL_JVM_HEAD_ROOM: "10"
```

| Paramètre | Valeur |
|---|---|
| Workers Reactor Netty configurés | 4 |
| Selector dédié | Aucun (configuration par défaut) |
| Limite mémoire du conteneur | 768 Mio |
| Nombre prévisionnel de threads pour Paketo | 100 |
| Headroom Paketo | 10 % |

`BPL_JVM_THREAD_COUNT` sert au calcul du budget mémoire des piles de threads par le Java Memory Calculator. Ce n'est pas une limite effective du nombre de threads JVM.

Le dimensionnement est adapté à l'environnement de démonstration Windows / WSL2 / Docker Desktop (16 Go de RAM). Il n'est pas issu d'un test de charge et le nombre effectif de workers à l'exécution n'a pas été mesuré.

## 6. Intégration dans les deux modes de déploiement

Se référer au [README](../README.md) pour les procédures de construction, de démarrage, d'arrêt et de test de l'ensemble de ZShop.

### 6.1. Adresses des services avals

| Variable | Mode local (valeur par défaut) | Mode entièrement conteneurisé |
|---|---|---|
| `CATALOG_MANAGEMENT_URL` | `http://localhost:9001` | `http://zshop-catalog-management:9001` |
| `CHECKOUT_ORCHESTRATOR_URL` | `http://localhost:9002` | `http://zshop-checkout-orchestrator:9002` |
| `ORDER_PLACEMENT_URL` | `http://localhost:9004` | `http://zshop-order-placement:9004` |
| `PAYMENT_PROCESSING_URL` | `http://localhost:9003` | `http://zshop-payment-processing:9003` |

En mode conteneurisé, les noms de services sont résolus par le DNS du réseau Docker Compose. Il n'existe pas encore de mécanisme de découverte de services de type Eureka.

### 6.2. Mode hybride

Le script `start-zshop-local.sh` vérifie la disponibilité du port 9000 en complément des ports des microservices. Il lance `zshop-edge` avec `bootRun`, enregistre son PID et attend sa disponibilité via `/actuator/health/readiness`, avant le démarrage du CDC (avec les autres applications).

Le script `stop-zshop-local.sh` arrête la gateway avant les services métier, puis supprime notamment son fichier `bootRun.log`.

### 6.3. Mode entièrement conteneurisé

L'image `zshop-edge:latest` est construite avec `bootBuildImage` et les Buildpacks Paketo Java et Health Checker. Le paramètre de build `BP_HEALTH_CHECKER_ENABLED=true` permet d'intégrer le binaire de vérification Health Checker.

Le service Compose publie le port 9000, utilise les URI configurées dans la section 6.1 et déclare `pull_policy: never`. Il n'a pas de `depends_on` envers les quatre services métier : son démarrage et sa disponibilité applicative ne sont pas conditionnés à leur état de santé.

La vérification de santé du conteneur utilise `/workspace/health-check`, avec `THC_PORT=9000` et `THC_PATH=/actuator/health/readiness`.

### 6.4. Actuator

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,gateway
  endpoint:
    gateway:
      access: read-only
```

Les groupes liveness et readiness sont activés par défaut sous Spring Boot 4.2. La readiness de la gateway indique la disponibilité de l'application elle-même ; elle ne vérifie pas automatiquement la disponibilité des quatre services avals.

L'endpoint `/actuator/gateway/routes` permet de consulter les routes chargées. Le mode `read-only` empêche leur modification via cet endpoint, sans fournir pour autant une authentification des appelants.

## 7. Vérification et non-régression

### Contrôle de la gateway

Commandes de contrôle de la gateway après démarrage, utilisables dans les deux modes :

```bash
curl -s http://localhost:9000/actuator/health | jq
curl -s http://localhost:9000/actuator/gateway/routes | jq
curl -s http://localhost:9000/items | jq
```
### Test fonctionnel saga avec la gateway frontale

Les cinq scénarios existants sont exécutés avec le même script `ets-saga-testing.sh`, en surchargeant les quatre URL de sorte que tous les appels HTTP métier passent par le port 9000 (voir [README](../README.md)). Aucune adaptation de la logique de la saga ni du script fonctionnel n'a été nécessaire.

### Création d'un article via la gateway

```bash
curl -i -X POST http://localhost:9000/items \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Article de test gateway",
    "price": 49.99,
    "initialQuantity": 10
  }'
```

Résultats attendus :

- Statut HTTP `201 Created`.
- Présence de l'en-tête `Location` référençant l'URI de l'article créé via la gateway (par exemple `http://localhost:9000/items/3`).
- Corps de réponse contenant l'article créé, son identifiant,
  son prix et sa quantité disponible (10).

### Modification d'un article via la gateway

Remplacer l'identifiant 3 par celui de l'article créé lors du test précédent.

```bash
curl -i -X PATCH http://localhost:9000/items/3 \
  -H "Content-Type: application/json" \
  -d '{
    "price": 59.99,
    "stockAdjustment": 5
  }'
```

Résultats attendus :

- Statut HTTP `200 OK`.
- Prix de l'article : 59,99 €.
- Quantité disponible : 15 (ajustement du stock de +5).