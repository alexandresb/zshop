package com.zshop.checkout.messaging;

//indique une violation technique du protocole entre l'orchestrateur et un participant dans le cas d'une reply
//protection contre les cas peu probables de replies incohérentes. Cela protège l'intégrité locale
// la saga sera donc bloquée à une étape précédente. Elle ne progressera plus
//nécessitant par exemple une analyse de la situation et une intervention externe pour débloquer.
public class InconsistentReplyException extends RuntimeException {
    public InconsistentReplyException(String message) {
        super(message);
    }
}
