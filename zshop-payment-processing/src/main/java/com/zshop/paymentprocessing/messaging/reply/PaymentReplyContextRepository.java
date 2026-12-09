package com.zshop.paymentprocessing.messaging.reply;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentReplyContextRepository extends JpaRepository<PaymentReplyContext, Long> {
}
