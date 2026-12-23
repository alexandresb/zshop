# Prototype ZShop

ZShop est un proof of concept (POC) à vocation pédagogique, basé sur Java / Spring Boot intégrant Eventuate Tram Sagas et Spring Cloud Gateway

### Note sur la réalisation du POC

La conception et la réalisation s'inscrivent dans une démarche itérative d'exploration, d'expérimentation et de validation de solutions techniques.

ChatGPT (OpenAI) a été utilisé comme assistant à la conception, au développement, à l'analyse des mécanismes internes des frameworks et à la rédaction de la documentation.

Les orientations pédagogiques, les choix d'architecture et d'implémentation ainsi que la validation des solutions restent sous la responsabilité de son auteur.


## Architecture

| Microservice | Responsabilité | Port HTTP |
|---|---|---:|
| `zshop-edge` | API Gateway : routage HTTP des clients ZShop et des webhooks du PSP simulé | 9000 |
| `zshop-checkout-orchestrator` | Orchestration de `CheckoutSaga` | 9002 |
| `zshop-order-placement` | Gestion des commandes | 9004 |
| `zshop-catalog-management` | Gestion du catalogue et des réservations de stock | 9001 |
| `zshop-payment-processing` | Gestion des paiements et simulation du PSP | 9003 |

Les quatre microservices métier et la gateway sont des projets Gradle indépendants. Les microservices métier utilisent Spring Boot 3.5.14 et possèdent chacun leur propre base logique PostgreSQL. La gateway utilise Spring Boot 4.2.0 et Spring Cloud Gateway Server WebFlux 5.1.0. Elle ne possède pas de base métier. Les commandes et replies de la saga transitent via Eventuate Tram, avec le mécanisme outbox, Eventuate CDC et Kafka ; elles ne passent pas par la gateway.

Le répertoire `zshop-deployment` contient les fichiers Docker Compose, les scripts de démarrage et d'arrêt ainsi que le script de tests fonctionnels.

La gateway constitue un point d'entrée HTTP commun aux clients ZShop et au PSP simulé. Les ports des microservices restent volontairement publiés sur l'hôte pour les besoins de l'expérimentation et des tests. La sécurité OAuth2/OIDC, la validation serveur du montant et les mécanismes de résilience de la gateway ne font pas encore partie du jalon courant.


## Prérequis

- Linux ou Ubuntu sous WSL2 (environnement de référence : Windows 11, WSL2 et Docker Desktop, sur une machine disposant de 16 Go de RAM).
- JDK 21.
- Docker avec Docker Compose v2, accessible depuis le terminal utilisé.
- Git, Bash, `curl` et `jq`.
- Accès réseau pour récupérer les dépendances Gradle et les images Docker.

Gradle est fourni par le Gradle Wrapper de chaque projet ; aucune installation globale de Gradle n'est nécessaire.

Vérifier que les ports 5432, 2181, 9092, 29092, 8099 et 9000 à 9004 sont disponibles.

## Démarrage

Deux modes de déploiement sont proposés. Ils sont **exclusifs** : arrêter le premier avant de démarrer le second.

### Mode 1 — Microservices locaux, infrastructure conteneurisée

Depuis la racine du dépôt :

```bash
cd zshop-deployment
./scripts/start-zshop-local.sh
```

Ce script démarre PostgreSQL, ZooKeeper et Kafka, lance les cinq applications Spring Boot avec `bootRun`, puis démarre Eventuate CDC après vérification de leur disponibilité.

Arrêt depuis `zshop-deployment` :

```bash
./scripts/stop-zshop-local.sh
```

### Mode 2 — Déploiement entièrement conteneurisé

Depuis la racine du dépôt, construire les cinq images applicatives avec les Cloud Native Buildpacks (Paketo) :

```bash
(
  for project in zshop-catalog-management zshop-checkout-orchestrator \
                 zshop-payment-processing zshop-order-placement zshop-edge
  do
    (cd "$project" && ./gradlew bootBuildImage) || exit 1
  done
)
```

Puis démarrer l'ensemble de l'architecture :

```bash
cd zshop-deployment/docker
docker compose up -d
docker compose ps
```

Les images Docker des applications Spring Boot doivent être reconstruites après modification du code ou de la configuration embarquée de l'application correspondante.

Arrêt depuis `zshop-deployment/docker` :

```bash
docker compose down -v
```

**Attention :** l'arrêt nominal des deux modes supprime les volumes Docker associés. L'environnement est conçu pour la démonstration et les tests, pas pour conserver durablement des données.

## Tester la saga

Après démarrage des services et du CDC, depuis le répertoire `zshop-deployment`.

### Via l'API Gateway

```bash
CATALOG_URL=http://localhost:9000 \
CHECKOUT_URL=http://localhost:9000 \
ORDER_URL=http://localhost:9000 \
PAYMENT_URL=http://localhost:9000 \
./scripts/ets-saga-testing.sh all
```

Tous les appels HTTP métier du script transitent alors par la gateway, y compris les consultations de paiement et les webhooks du PSP simulé. Les lectures SQL de vérification restent directes.

### En accès direct aux microservices

Avec les URL par défaut du script :

```bash
./scripts/ets-saga-testing.sh all
```

### Vérifications communes

Le script peut également être lancé sans argument (menu interactif) ou avec une sélection de scénarios (`1 2 3`, par exemple).

| Scénario | Résultat attendu pour la commande |
|---|---|
| 1 — Paiement autorisé | `APPROVED` |
| 2 — Paiement refusé | `REJECTED` |
| 3 — Échec de création de session PSP | `REJECTED` |
| 4 — Stock insuffisant | `REJECTED` |
| 5 — Article inexistant | `REJECTED` |

Le script vérifie les états des participants, les stocks, les réservations et les données techniques de la saga. Il ne démarre ni n'arrête les services. Les cinq scénarios via la gateway ont été validés dans les deux modes de déploiement (5 réussites, 0 échec dans chaque mode).

Le scénario 1 consomme du stock à chaque exécution. Pour retrouver les données initiales, effectuer un arrêt nominal puis redémarrer l'environnement.

## Documentation technique

- [Cadre de référence technique et fonctionnel de la saga](docs/ZSHOP_CADRE_DE_REFERENCE_SAGA.md) : contrats HTTP et interservices, invariants métier, orchestration, compensations, infrastructure Eventuate et tests.
- [Cadre de référence technique de l'API Gateway](docs/ZSHOP_CADRE_DE_REFERENCE_GATEWAY.md) : choix technologiques, routage HTTP, configuration, dimensionnement et validation.

Les identifiants de connexion fournis sont destinés uniquement à l'environnement local de démonstration. Ce POC n'est pas destiné à un déploiement en production.

## Ressources documentaires

La [bibliographie et webographie](docs/biblio.md) recense les principales ressources utilisées pour la conception et la réalisation de ce POC.