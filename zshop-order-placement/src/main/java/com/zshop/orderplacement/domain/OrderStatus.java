package com.zshop.orderplacement.domain;

// PENDING joue le rôle de verrou sémantique (semantic lock) durant la saga :
// les opérations métier concurrentes doivent respecter cet état.
public enum OrderStatus {
    PENDING,
    APPROVED,
    REJECTED
}
