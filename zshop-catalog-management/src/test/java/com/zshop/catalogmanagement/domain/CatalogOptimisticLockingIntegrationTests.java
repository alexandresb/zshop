package com.zshop.catalogmanagement.domain;

import io.eventuate.tram.consumer.common.MessageHandlerDecorator;
import io.eventuate.tram.consumer.common.MessageHandlerDecoratorChain;
import io.eventuate.tram.messaging.common.SubscriberIdAndMessage;
import io.eventuate.tram.spring.optimisticlocking.OptimisticLockingDecoratorConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * Test d'intégration PostgreSQL + JPA/ Hibernate  + décorateur Eventuate, sans Kafka.
 *
 * T1 lit Item(version=0).
 * Une transaction T2, distincte (REQUIRES_NEW), met à jour l'Item et valide version=1.
 * T1 tente ensuite de flusher, sa modification devenue obsolète : rollback et retry de T1.
 * La nouvelle tentative lit le stock actualisé.
 *
 * L'INSERT dans received_messages est volontairement simulé dans la chaîne :
 * il permet de vérifier son rollback, mais ne teste PAS le détecteur Eventuate.
 */


@Testcontainers //Pour Gérer le cycle de vie des containers
@DataJpaTest //Charge les composants JPA/Hibernate et les repositories
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // pour éviter de substituer H2 à PostgreSQL
@Transactional(propagation = Propagation.NOT_SUPPORTED) //Pour éviter une transaction englobante autour de la méthode de test
@Import(OptimisticLockingDecoratorConfiguration.class) //Charge le décorateur Eventuate et active Spring Retry
public class CatalogOptimisticLockingIntegrationTests {

    //déclaration du container Postgres piloté par JUnit utilisé pour les tests d'intégration
    @Container // déclare que postgres est géré par Testscontainers
    @ServiceConnection //Fournit automatiquement la connexion PostgreSQL à Spring
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16");

    //injections des beans nécessaires dans le contexte de test
    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    @Qualifier("optimisticLockingDecorator")
    private MessageHandlerDecorator decorator;

    @Test
    void optimisticConflictRollsBackAndRetriesWithFreshItem() {
        //création d'un item pour les tests - on récupère l'id
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        Long itemId = transaction.execute(status ->
                itemRepository.saveAndFlush(
                        Item.create("item_test", new BigDecimal("1.00"), 2)
                ).getId()
        );
        assertNotNull(itemId);

        // définition d'un transaction indépendante T2, commitée avant le flush de la transaction T1 (tentative 1).
        TransactionTemplate competingTransaction2 = new TransactionTemplate(transactionManager);
        competingTransaction2.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        //déclaration des données pour insérer dans received_message
        String consumerId = "catalog-retry-test";
        String messageId = "test-" + UUID.randomUUID();

        //tentative de retry
        AtomicInteger attempts = new AtomicInteger();
        //marqueur d'un stock insuffisant lors du nouvelle tentative
        AtomicBoolean insufficientStockOnRetry = new AtomicBoolean();

        //mock de l'argument passé à la chaine de décorateurs
        SubscriberIdAndMessage message = mock(SubscriberIdAndMessage.class);

        //définition du comportement de l'invocation de la chaine de décorateurs au sein de optimisticLockingDecorator.accept()
        MessageHandlerDecoratorChain chain = received -> {
            assertSame(message, received);
            int attempt = attempts.incrementAndGet(); //1ere tentative
            // Simule l'insertion dans received_messages d'un message consommé dans la transaction T1.
            // La T1 doit annuler cet INSERT lors de son rollback.
            jdbcTemplate.update("""
                    INSERT INTO eventuate.received_messages
                        (consumer_id, message_id, creation_time)
                    VALUES (?, ?, ?)
                    """, consumerId, messageId, System.currentTimeMillis());
            //la T1 lit l'item
            Item item = itemRepository.findById(itemId).orElseThrow();

            if (attempt == 1) { //la transaction 2 (T2) concurrente n'est exécutée que lors de la première tentative
                assertEquals(2, item.getAvailableQuantity());//il doit y avoir 2 items dispo
                //la T2 réserve de manière concurrente 2 items alors que la T1 n'est pas encore terminée
                competingTransaction2.executeWithoutResult(status -> {
                    Item competitor = itemRepository.findById(itemId).orElseThrow();
                    competitor.reserve(2);
                    itemRepository.flush(); // T2 valide version=1 au commit
                });
            }

            try {
                //la T1 tente de réserver 2 items
                //lors de la première tentative la T1 lit bien 2 items - pas de catch
                item.reserve(2);
            } catch (InsufficientStockException exception) {
                // Simule le comportement du CommandHandler qui transforme
                // cette issue métier en reply FAILURE
                insufficientStockOnRetry.set(true);
            }

            // Tentative 1 : stale version dans T1 -> exception optimiste traduite par Spring.
            // Tentative 2 : Nouvelle transaction 3  - Item rechargé à 0, aucune modification.
            itemRepository.flush();
        };

        try {
            //c'est ici que les 2 tentatives sont exécutées
            //est annotée @Retryable - s'execute dans un contexte transactionnel
            decorator.accept(message, chain);

            assertEquals(2, attempts.get(), "Une tentative en échec + un retry");
            assertTrue(insufficientStockOnRetry.get());
            Item item = itemRepository.findById(itemId).orElseThrow();
            assertEquals(0, item.getAvailableQuantity());
            assertEquals(1L, item.getVersion());

            Integer markers = jdbcTemplate.queryForObject("""
                    SELECT count(*) FROM eventuate.received_messages
                    WHERE consumer_id = ? AND message_id = ?
                    """, Integer.class, consumerId, messageId);
            assertEquals(1, markers, "Un seul INSERT doit survivre au rollback");
        } finally {
            jdbcTemplate.update("""
                    DELETE FROM eventuate.received_messages
                    WHERE consumer_id = ? AND message_id = ?
                    """, consumerId, messageId);
            itemRepository.deleteById(itemId);
        }

    }
}
