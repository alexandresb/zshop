package com.zshop.paymentprocessing.messaging.reply;

import io.eventuate.tram.commands.consumer.CommandReplyToken;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/*entité JPA d'infrastructure permettant de persister et reconstruire le replyToken
pour que la réponse de ce participant puisse être envoyée de manière différée
à l'orchestrateur après réception de la requête webhook émise par le PSP*/
@Entity
@Table(name="payment_reply_contexts")
public class PaymentReplyContext {
    @Id
    @Column(name="payment_id")
    private Long paymentId;

    //pas de relation @OneToOne vers Payment car cet entité PaymentReplyContext n'est pas une entité métier
    // on n'a pas besoin de naviguer vers Payment, entité métier.

    @Column(name = "reply_channel", nullable = false)
    private String replyChannel;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "reply_headers")
    private Map<String, String> replyHeaders;

    @Column(name = "reply_enqueued")
    private boolean replyEnqueued;

    @Version
    @Column(name = "version")
    private Long version;

    protected PaymentReplyContext() {}

    private PaymentReplyContext(Long paymentId, CommandReplyToken token){
        this.paymentId = paymentId;
        this.replyChannel = Objects.requireNonNull(token.getReplyChannel()); // check que la réf à la ReplyChannel n'est pas nulle
        this.replyHeaders = new HashMap<>(Objects.requireNonNull(token.getReplyHeaders()));
    }

    //méthode statique de contruction d'une instance PaymentReplyContext à partir d'un token
    public static PaymentReplyContext create(Long paymentId, CommandReplyToken token){
        return new PaymentReplyContext(paymentId, token);
    }

    //Reconstruction du token depuis l'entité
    public CommandReplyToken totReplyToken(){
        return new CommandReplyToken( new HashMap<>(replyHeaders), replyChannel);
    }

    //méthode permettant d'éviter d'insérer une réply déjà présente dans la table d'outbox
    //permet donc d'empêcher plusieurs émission d'une même réponse (reply)
    public Boolean markReplyEnqueued(){
        //si la réponse est déjà dans la table eventuate.message
        if(replyEnqueued){
            //alors on indique qu'elle n'a pas besoin d'être insérée dans cette table
            // = on ne "marque" pour indiquer une insertion.
            return false;
        }
        //sinon elle doit l'être
        replyEnqueued = true;
        return true;
    }

    public Long getPaymentId() {
        return paymentId;
    }

    public boolean isReplyEnqueued() {
        return replyEnqueued;
    }

    //pas utile pour gérer le verouillage optimiste mais utile pour tester ou observer les changement
    public Long getVersion() {
        return version;
    }
}
