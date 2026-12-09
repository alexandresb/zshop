package com.zshop.catalogmanagement.messaging;

import com.zshop.catalogmanagement.domain.Item;
import io.eventuate.tram.consumer.common.MessageHandlerDecorator;
import io.eventuate.tram.consumer.common.MessageHandlerDecoratorChain;
import io.eventuate.tram.messaging.common.SubscriberIdAndMessage;
import io.eventuate.tram.spring.optimisticlocking.OptimisticLockingDecoratorConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

//chargement de la configuration dans le contexte de test
@SpringJUnitConfig(classes = OptimisticLockingDecoratorTests.TestConfig.class)
public class OptimisticLockingDecoratorTests {

    @Autowired
    @Qualifier("optimisticLockingDecorator")
    private MessageHandlerDecorator decorator;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void configureTransactionManager() {
        reset(transactionManager);
        // Chaque tentative "ouvre" une transaction distincte (simulée).
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenAnswer(invocation -> new SimpleTransactionStatus());
    }

    @Test
    void retriesOnceAfterOptimisticLockingFailure() {
        //simulation du message passé au décorateur ETS et de la chaine invoquée dans sa méthode accept()
        SubscriberIdAndMessage message = mock(SubscriberIdAndMessage.class);
        MessageHandlerDecoratorChain chain = mock(MessageHandlerDecoratorChain.class);

        // instruction du comportement du mock Chain :
        // Quand chain.invokeNext() est invoquée au sein de decorator.accept()
        //la premiere fois, déclenchement d'une exeception signalant un conflit dans le cas d'un verouillage optimiste,
        //la deuxième fois, aucune opération
        doThrow(new ObjectOptimisticLockingFailureException(Item.class, 1L))
                .doNothing()
                .when(chain).invokeNext(message);

        //invocation du décorateur
        decorator.accept(message, chain);

        /* vérification du retry et du comportement du TM en cas d'exception "optimiste" */
        //vérification que la chain a été appelée deux fois
        verify(chain, times(2)).invokeNext(message);
        //vérification que 2 transactions ont été déclenchées
        verify(transactionManager, times(2))
                .getTransaction(any(TransactionDefinition.class));
        //vérification qu'il y a eu un rollback et un commit
        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager).commit(any(TransactionStatus.class));
    }

    @Test
    void propagatesExceptionAfterTenAttempts() {
        //création des mocks
        SubscriberIdAndMessage message = mock(SubscriberIdAndMessage.class);
        MessageHandlerDecoratorChain chain = mock(MessageHandlerDecoratorChain.class);

        ObjectOptimisticLockingFailureException failure =
                new ObjectOptimisticLockingFailureException(Item.class, 1L);

        //l'invocation du mock chain déclenche l'exception
        doThrow(failure).when(chain).invokeNext(message);

        //contrôle que l'appel du décorateur laisse passer (esquive) l'exception
        ObjectOptimisticLockingFailureException thrown = assertThrows(
                ObjectOptimisticLockingFailureException.class,
                () -> decorator.accept(message, chain)
        );

        //contrôle que l'exception n'est pas "transformée" dans la pile decorator.accept() - chain.invokeNext()
        assertSame(failure, thrown);
        //vérification que la chain est invoquée 10 fois donc que la méthode accept() est retentée 10 fois
        verify(chain, times(10)).invokeNext(message);
        //vérification que le TM est appelé 10 fois
        verify(transactionManager, times(10))
                .getTransaction(any(TransactionDefinition.class));

        //vérification que toutes les Tsx sont rollback
        verify(transactionManager, times(10))
                .rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    //classe interne de configuration
    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    @Import(OptimisticLockingDecoratorConfiguration.class)
    static class TestConfig {

        @Bean
        PlatformTransactionManager transactionManager() {
            return mock(PlatformTransactionManager.class);
        }
    }
}
