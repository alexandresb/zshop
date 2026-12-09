#!/usr/bin/env bash
#
# A exécuter APRÈS le démarrage de ZShop.
# Ne démarre ni n'arrête les services/containers. Aucune écriture SQL directe.
# Les GET HTTP et SELECT SQL servent À OBSERVER les participants.
# les commandes et réponses de la Saga circulent via Eventuate Tram Sagas (outbox -> CDC -> Kafka).
#
# Usage :
#   ./scripts/ets-saga-testing.sh           # menu, puis prompt : Entrée ou all pour lancer les 5 scénarios, ou ciblage scénarios
#   ./scripts/ets-saga-testing.sh all       # tous, sans demande interactive
#   ./scripts/ets-saga-testing.sh 1 2 3     # sélection explicite
#
# Prérequis : bash, curl, jq, docker, Postgres/Kafka/ZooKeeper/CDC + les microservices démarrés.
#
# Articles de tests : figurine Kamen Rider et biographie Michael Mann.
# Ces 2 articles sont créés par le bean ItemDataLoader de catalog-management, s'il est activé via propriété de configuration,
# par exemple, lors du lancement de catalog-management via bootRun
# Le scénario 1 consomme deux unités de stock à chaque exécution :
# les exécutions répétées ne sont pas idempotentes.
set -uo pipefail

API_HOST="${API_HOST:-localhost}"
CATALOG_URL="${CATALOG_URL:-http://${API_HOST}:9001}"
CHECKOUT_URL="${CHECKOUT_URL:-http://${API_HOST}:9002}"
PAYMENT_URL="${PAYMENT_URL:-http://${API_HOST}:9003}"
ORDER_URL="${ORDER_URL:-http://${API_HOST}:9004}"

POSTGRES_CONTAINER="${POSTGRES_CONTAINER:-zshop-postgres}"
POSTGRES_USER="${POSTGRES_USER:-zshop}"
WAIT_TIMEOUT="${WAIT_TIMEOUT:-90}"
POLL_INTERVAL="${POLL_INTERVAL:-1}"

ITEM_FIGURINE="${ITEM_FIGURINE:-}"
ITEM_BOOK="${ITEM_BOOK:-}"
MISSING_ITEM_ID="${MISSING_ITEM_ID:-999999}"

REPLY_CHANNEL="com.zshop.checkout.messaging.saga.CheckoutSaga-reply"
SAGA_TYPE="com.zshop.checkout.messaging.saga.CheckoutSaga"

PASS=0
FAIL=0
CHECKOUT_ID=""
ORDER_ID=""
PAYMENT_ID=""
RESERVATION_ID=""
HTTP_BODY=""
HTTP_STATUS=""

info()  { printf '  [INFO] %s\n' "$*"; }
ok()    { printf '  [ OK ] %s\n' "$*"; }
warn()  { printf '  [WARN] %s\n' "$*" >&2; }
error() { printf '  [FAIL] %s\n' "$*" >&2; return 1; }
step()  { printf '\n  -- %s\n' "$*"; }

# Valeur absente : affichage explicite plutôt que le symbole ∅ (ambigu à la lecture).
# Les données de tests sont normalisées en chaîne vide pour null / champ absent.
display_value() {
    if [[ -n "$1" ]]; then
        printf '%s' "$1"
    else
        printf '%s' 'non renseigné (null/absent)'
    fi
}

# Colonnes booléennes PostgreSQL via psql : t / f.
display_boolean() {
    case "$1" in
        t) printf '%s' 'true' ;;
        f) printf '%s' 'false' ;;
        *) printf '%s' "$1" ;;
    esac
}

# LABEL doit expliciter la provenance de la valeur (service et HTTP/SQL).
require_equals() {
    local expected="$1" actual="$2" label="$3"
    if [[ "$actual" == "$expected" ]]; then
        ok "$label = $(display_value "$actual")"
    else
        error "$label : attendu=[$(display_value "$expected")], obtenu=[$(display_value "$actual")]"
    fi
}

require_positive_id() {
    [[ "$1" =~ ^[1-9][0-9]*$ ]] || error "$2 invalide : [$1]"
}

service_for_db() {
    case "$1" in
        zshop_checkout_db) printf 'checkout-orchestrator' ;;
        zshop_order_db)    printf 'order-placement' ;;
        zshop_catalog_db)  printf 'catalog-management' ;;
        zshop_payment_db)  printf 'payment-processing' ;;
        *)                 printf '%s' "$1" ;;
    esac
}

# SELECT uniquement ; -i n'alloue pas de terminal dans le container.
sql() {
    local database="$1" statement="$2"
    docker exec -i "$POSTGRES_CONTAINER" \
        psql -X -q -t -A -v ON_ERROR_STOP=1 \
        -U "$POSTGRES_USER" -d "$database" -c "$statement" |
        tr -d '\r\n'
}

# Met à jour HTTP_STATUS et HTTP_BODY sans sous-shell.
http() {
    local method="$1" url="$2" body="${3-}" response
    local -a args=(
        -sS --connect-timeout 5 --max-time 15
        -X "$method" -H "Accept: application/json"
        -w $'\n%{http_code}'
    )
    if [[ "$method" != "GET" ]]; then
        args+=(-H "Content-Type: application/json" --data "$body")
    fi
    response="$(curl "${args[@]}" "$url")" || return 1
    HTTP_STATUS="${response##*$'\n'}"
    HTTP_BODY="${response%$'\n'*}"
}

json_value() {
    printf '%s' "$1" | jq -er "$2"
}

stock_of() {
    local item_id="$1" stock
    http GET "${CATALOG_URL}/items/${item_id}" || return 1
    if [[ "$HTTP_STATUS" != "200" ]]; then
        warn "[catalog-management][HTTP GET] /items/$item_id → $HTTP_STATUS"
        return 1
    fi
    stock="$(json_value "$HTTP_BODY" '.availableQuantity')" || return 1
    [[ "$stock" =~ ^[0-9]+$ ]] || return 1
    printf '%s' "$stock"
}

start_checkout() {
    local customer="$1" item="$2" quantity="$3" amount="$4" body
    body="$(jq -nc \
        --arg customer "$customer" \
        --argjson item "$item" \
        --argjson quantity "$quantity" \
        --arg amount "$amount" \
        '{customerId:$customer,itemId:$item,quantity:$quantity,totalAmount:($amount|tonumber)}')" || return 1

    info "[checkout-orchestrator][HTTP POST][Requête] /checkouts : customerId=$customer, itemId=$item, quantity=$quantity, totalAmount=$amount"
    http POST "${CHECKOUT_URL}/checkouts" "$body" || return 1
    require_equals "202" "$HTTP_STATUS" "[checkout-orchestrator][HTTP POST][Réponse] statut HTTP" || return 1

    # Contrat de saga : un seul champ checkoutId (sans checkoutStatus).
    printf '%s' "$HTTP_BODY" | jq -e '
        (keys | sort) == ["checkoutId"] and
        (.checkoutId | type == "string" and test("^[0-9a-fA-F-]{36}$"))
    ' >/dev/null || { error "[checkout-orchestrator][HTTP POST][Réponse] corps inattendu : $HTTP_BODY"; return 1; }

    CHECKOUT_ID="$(json_value "$HTTP_BODY" '.checkoutId')" || return 1
    info "[checkout-orchestrator][HTTP POST][Réponse] checkoutId = $CHECKOUT_ID"
}

# Observation HTTP de l'Order.
wait_order() {
    local expected="$1" expected_reason="$2" started="$SECONDS"
    local last="réponse absente" status reason returned_id checkout
    info "[order-placement][HTTP GET][Requête] /orders/by-checkout/$CHECKOUT_ID ; attente status=$expected"
    while (( SECONDS - started < WAIT_TIMEOUT )); do
        if http GET "${ORDER_URL}/orders/by-checkout/${CHECKOUT_ID}"; then
            if [[ "$HTTP_STATUS" == "200" ]]; then
                status="$(printf '%s' "$HTTP_BODY" | jq -r '.status // ""')" || return 1
                reason="$(printf '%s' "$HTTP_BODY" | jq -r '.rejectionReason // ""')" || return 1
                last="$status / $reason"
                if [[ "$status" == "$expected" ]]; then
                    returned_id="$(json_value "$HTTP_BODY" '.orderId')" || return 1
                    checkout="$(json_value "$HTTP_BODY" '.checkoutId')" || return 1
                    require_positive_id "$returned_id" "[order-placement][HTTP GET][Réponse] orderId" || return 1
                    require_equals "$CHECKOUT_ID" "$checkout" \
                        "[order-placement][HTTP GET][Réponse] checkoutId" || return 1
                    require_equals "$expected_reason" "$reason" \
                        "[order-placement][HTTP GET][Réponse] rejectionReason" || return 1
                    ORDER_ID="$returned_id"
                    ok "[order-placement][HTTP GET][Réponse] orderId=$ORDER_ID ; status=$status"
                    return 0
                fi
            else
                last="HTTP $HTTP_STATUS"
            fi
        fi
        sleep "$POLL_INTERVAL"
    done
    error "[order-placement][HTTP GET] attente Order $expected : timeout (dernier=$last)"
}

# Observation HTTP du Payment.
wait_payment() {
    local expected="$1" expected_reason="$2" started="$SECONDS"
    local last="réponse absente" status reason returned_id checkout redirect
    info "[payment-processing][HTTP GET][Requête] /payments/by-checkout/$CHECKOUT_ID ; attente paymentStatus=$expected"
    while (( SECONDS - started < WAIT_TIMEOUT )); do
        if http GET "${PAYMENT_URL}/payments/by-checkout/${CHECKOUT_ID}"; then
            if [[ "$HTTP_STATUS" == "200" ]]; then
                status="$(printf '%s' "$HTTP_BODY" | jq -r '.paymentStatus // ""')" || return 1
                reason="$(printf '%s' "$HTTP_BODY" | jq -r '.failureReason // ""')" || return 1
                last="$status / $reason"
                if [[ "$status" == "$expected" ]]; then
                    returned_id="$(json_value "$HTTP_BODY" '.paymentId')" || return 1
                    checkout="$(json_value "$HTTP_BODY" '.checkoutId')" || return 1
                    redirect="$(printf '%s' "$HTTP_BODY" | jq -r '.redirectUrl // ""')" || return 1
                    require_positive_id "$returned_id" "[payment-processing][HTTP GET][Réponse] paymentId" || return 1
                    require_equals "$CHECKOUT_ID" "$checkout" \
                        "[payment-processing][HTTP GET][Réponse] checkoutId" || return 1
                    require_equals "$expected_reason" "$reason" \
                        "[payment-processing][HTTP GET][Réponse] failureReason" || return 1
                    PAYMENT_ID="$returned_id"
                    ok "[payment-processing][HTTP GET][Réponse] paymentId=$PAYMENT_ID ; paymentStatus=$status"
                    info "[payment-processing][HTTP GET][Réponse] redirectUrl=$(display_value "$redirect")"
                    return 0
                fi
            else
                last="HTTP $HTTP_STATUS"
            fi
        fi
        sleep "$POLL_INTERVAL"
    done
    error "[payment-processing][HTTP GET] attente Payment $expected : timeout (dernier=$last)"
}

require_stock() {
    local item_id="$1" expected="$2" actual
    info "[catalog-management][HTTP GET][Requête] /items/$item_id ; lecture availableQuantity"
    actual="$(stock_of "$item_id")" ||
        { error "[catalog-management][HTTP GET] lecture du stock itemId=$item_id"; return 1; }
    require_equals "$expected" "$actual" \
        "[catalog-management][HTTP GET][Réponse] itemId=$item_id ; availableQuantity"
}

require_reservations() {
    local expected="$1" actual
    actual="$(sql zshop_catalog_db "
        SELECT count(*) FROM stock_reservations
        WHERE checkout_id = '${CHECKOUT_ID}'::uuid;")" || return 1
    require_equals "$expected" "$actual" \
        "[catalog-management][SQL] stock_reservations ; nombre de lignes pour checkoutId=$CHECKOUT_ID"
}

# Récupère reservationId.
require_reserved_details() {
    local item_id="$1" quantity="$2" details count reservation_id found_item found_quantity
    details="$(sql zshop_catalog_db "
        SELECT count(*) || '|' ||
               COALESCE(min(reservation_id)::text, '') || '|' ||
               COALESCE(min(item_id)::text, '') || '|' ||
               COALESCE(min(quantity)::text, '')
        FROM stock_reservations
        WHERE checkout_id = '${CHECKOUT_ID}'::uuid;")" || return 1
    IFS='|' read -r count reservation_id found_item found_quantity <<< "$details"
    require_equals "1" "$count" \
        "[catalog-management][SQL] nombre de réservations du checkout" || return 1
    require_positive_id "$reservation_id" "[catalog-management][SQL] reservationId" || return 1
    require_equals "$item_id" "$found_item" \
        "[catalog-management][SQL] stock_reservations.item_id" || return 1
    require_equals "$quantity" "$found_quantity" \
        "[catalog-management][SQL] stock_reservations.quantity" || return 1
    RESERVATION_ID="$reservation_id"
    info "[catalog-management][SQL] reservationId=$RESERVATION_ID ; itemId=$found_item ; quantity=$found_quantity"
}

# Attendre la persistance de la réservation : Order PENDING ne suffit pas
# à garantir que ReserveStockCommand a déjà été consommée (Kafka asynchrone).
wait_reserved_details() {
    local item_id="$1" quantity="$2" started="$SECONDS" count=""
    while (( SECONDS - started < WAIT_TIMEOUT )); do
        count="$(sql zshop_catalog_db "
            SELECT count(*) FROM stock_reservations
            WHERE checkout_id = '${CHECKOUT_ID}'::uuid;")" || return 1
        if [[ "$count" == "1" ]]; then
            require_reserved_details "$item_id" "$quantity"
            return $?
        fi
        if [[ "$count" != "0" ]]; then
            error "[catalog-management][SQL] nombre inattendu de réservations : $count"
            return 1
        fi
        sleep "$POLL_INTERVAL"
    done
    error "[catalog-management][SQL] timeout : aucune réservation du checkout trouvée"
}

require_no_payment() {
    local count
    info "[payment-processing][HTTP GET][Requête] /payments/by-checkout/$CHECKOUT_ID ; vérifier absence de Payment"
    http GET "${PAYMENT_URL}/payments/by-checkout/${CHECKOUT_ID}" || return 1
    require_equals "404" "$HTTP_STATUS" \
        "[payment-processing][HTTP GET][Réponse] statut HTTP (Payment inexistant)" || return 1
    count="$(sql zshop_payment_db "
        SELECT count(*) FROM payments
        WHERE checkout_id = '${CHECKOUT_ID}'::uuid;")" || return 1
    require_equals "0" "$count" \
        "[payment-processing][SQL] payments ; nombre de lignes pour checkoutId"
}

# Source de vérité : colonnes eventuate.saga_instance
wait_saga_end() {
    local expected_comp="$1" expected_reason="$2" expected_outcome="$3"
    local started="$SECONDS" row="" ended="" comp="" failed="" reason="" outcome=""
    local saga_order="" saga_reservation="" saga_payment=""
    while (( SECONDS - started < WAIT_TIMEOUT )); do
        row="$(sql zshop_checkout_db "
          SELECT
            (CASE WHEN end_state IS TRUE THEN 't' ELSE 'f' END) || '|' ||
            (CASE WHEN compensating IS TRUE THEN 't' ELSE 'f' END) || '|' ||
            (CASE WHEN failed IS TRUE THEN 't' ELSE 'f' END) || '|' ||
            COALESCE(saga_data_json::jsonb ->> 'failureReason', '') || '|' ||
            COALESCE(saga_data_json::jsonb ->> 'paymentOutcome', '') || '|' ||
            COALESCE(saga_data_json::jsonb ->> 'orderId', '') || '|' ||
            COALESCE(saga_data_json::jsonb ->> 'stockReservationId', '') || '|' ||
            COALESCE(saga_data_json::jsonb ->> 'paymentId', '')
          FROM eventuate.saga_instance
          WHERE saga_type = '$SAGA_TYPE'
          AND saga_data_json::jsonb ->> 'checkoutId' = '$CHECKOUT_ID'
          LIMIT 1;")" || return 1
        IFS='|' read -r ended comp failed reason outcome saga_order saga_reservation saga_payment <<< "$row"
        if [[ "$ended" == "t" ]]; then
            info "[checkout-orchestrator][SQL] saga_instance : end_state=$(display_boolean "$ended"), compensating=$(display_boolean "$comp"), failed=$(display_boolean "$failed")"
            info "[checkout-orchestrator][SQL] SagaData : orderId=$(display_value "$saga_order"), stockReservationId=$(display_value "$saga_reservation"), paymentId=$(display_value "$saga_payment")"
            info "[checkout-orchestrator][SQL] SagaData : paymentOutcome=$(display_value "$outcome"), failureReason=$(display_value "$reason")"
            require_equals "$(display_boolean "$expected_comp")" "$(display_boolean "$comp")" \
                "[checkout-orchestrator][SQL] compensating" || return 1
            require_equals "false" "$(display_boolean "$failed")" \
                "[checkout-orchestrator][SQL] failed" || return 1
            require_equals "$expected_reason" "$reason" \
                "[checkout-orchestrator][SQL] SagaData.failureReason" || return 1
            require_equals "$expected_outcome" "$outcome" \
                "[checkout-orchestrator][SQL] SagaData.paymentOutcome" || return 1
            require_equals "$ORDER_ID" "$saga_order" \
                "[checkout-orchestrator][SQL] SagaData.orderId vs order-placement" || return 1
            if [[ -n "$PAYMENT_ID" ]]; then
                require_equals "$PAYMENT_ID" "$saga_payment" \
                    "[checkout-orchestrator][SQL] SagaData.paymentId vs payment-processing" || return 1
            else
                require_equals "" "$saga_payment" \
                    "[checkout-orchestrator][SQL] SagaData.paymentId absent" || return 1
            fi
            if [[ "$expected_outcome" == "AUTHORIZED" || "$expected_outcome" == "DECLINED" ||
                  "$expected_reason" == "PSP_SESSION_CREATION_FAILED" ]]; then
                require_positive_id "$saga_reservation" \
                    "[checkout-orchestrator][SQL] SagaData.stockReservationId" || return 1
                if [[ -n "$RESERVATION_ID" ]]; then
                    require_equals "$RESERVATION_ID" "$saga_reservation" \
                        "[checkout-orchestrator][SQL] SagaData.stockReservationId vs catalog-management" || return 1
                fi
            else
                require_equals "" "$saga_reservation" \
                    "[checkout-orchestrator][SQL] SagaData.stockReservationId absent" || return 1
            fi
            return 0
        fi
        sleep "$POLL_INTERVAL"
    done
    error "[checkout-orchestrator][SQL] attente saga terminée : timeout (dernier état=$row)"
}

require_commands() {
    local expected="$1" actual
    actual="$(sql zshop_checkout_db "
      SELECT COALESCE(string_agg(
        regexp_replace(headers::jsonb ->> 'command_type', '^.*[.]', ''),
        ',' ORDER BY dbid
      ), '')
      FROM eventuate.message
      WHERE headers::jsonb ->> 'command_saga_type' = '$SAGA_TYPE'
      AND payload::jsonb ->> 'checkoutId' = '$CHECKOUT_ID';")" || return 1
    info "[checkout-orchestrator][SQL outbox] commandes Eventuate, dans l'ordre : $actual"
    require_equals "$expected" "$actual" \
        "[checkout-orchestrator][SQL outbox] séquence des commandes"
}

require_reply_count() {
    local db="$1" reply_class="$2" outcome="$3" expected="$4" count service
    service="$(service_for_db "$db")"
    count="$(sql "$db" "
      SELECT count(*) FROM eventuate.message
      WHERE destination = '$REPLY_CHANNEL'
      AND payload::jsonb ->> 'checkoutId' = '$CHECKOUT_ID'
      AND headers::jsonb ->> 'reply_type' = '$reply_class'
      AND headers::jsonb ->> 'reply_outcome-type' = '$outcome';")" || return 1
    require_equals "$expected" "$count" \
        "[$service][SQL outbox] reply ${reply_class##*.} ($outcome) ; nombre"
}

require_payment_once() {
    local context versions total_replies
    context="$(sql zshop_payment_db "
      SELECT reply_enqueued::text || '|' || version::text
      FROM payment_reply_contexts WHERE payment_id = $PAYMENT_ID;")" || return 1
    versions="$(sql zshop_payment_db "
      SELECT version::text FROM payments WHERE id = $PAYMENT_ID
      AND checkout_id = '${CHECKOUT_ID}'::uuid;")" || return 1

    info "[payment-processing][SQL] payments.id=$PAYMENT_ID ; JPA version=$versions"
    info "[payment-processing][SQL] payment_reply_contexts.payment_id=$PAYMENT_ID ; reply_enqueued=${context%%|*} ; version=${context##*|}"
    require_equals "true" "${context%%|*}" \
        "[payment-processing][SQL] payment_reply_contexts.reply_enqueued" || return 1
    require_equals "1" "${context##*|}" \
        "[payment-processing][SQL] payment_reply_contexts.version (une seule émission)" || return 1
    require_equals "1" "$versions" \
        "[payment-processing][SQL] payments.version (une seule transition)" || return 1

    total_replies="$(sql zshop_payment_db "
      SELECT count(*) FROM eventuate.message
      WHERE destination = '$REPLY_CHANNEL'
      AND payload::jsonb ->> 'checkoutId' = '$CHECKOUT_ID';")" || return 1
    require_equals "1" "$total_replies" \
        "[payment-processing][SQL outbox] replies Eventuate (tous types) ; nombre"
}

# Deux requêtes SUCCESSIVES.
# Le deuxième POST démarre après la réponse du premier (transaction commitée).
# PAS d'attente entre les deux : la saga peut encore être en cours.
send_sequential_webhooks() {
    local status="$1" reason="$2" body url i
    url="${PAYMENT_URL}/payments/${PAYMENT_ID}/webhook"
    body="$(jq -nc --arg s "$status" --arg r "$reason" \
        '{status:$s,reason:(if $s=="AUTHORIZED" then null else $r end)}')" || return 1

    for i in 1 2; do
        info "[payment-processing][HTTP POST][Requête #$i] /payments/$PAYMENT_ID/webhook : status=$status ; reason=$(if [[ "$status" == "AUTHORIZED" ]]; then printf null; else display_value "$reason"; fi)"
        http POST "$url" "$body" || {
            error "[payment-processing][HTTP POST][Réponse #$i] erreur réseau"
            return 1
        }
        require_equals "204" "$HTTP_STATUS" \
            "[payment-processing][HTTP POST][Réponse #$i] statut HTTP" || {
            warn "[payment-processing][HTTP POST][Réponse #$i] corps : $HTTP_BODY"
            return 1
        }
    done
    ok "[payment-processing][HTTP POST] deux webhooks identiques traités séquentiellement (sans attendre la fin de la saga)"
}

check_items_for_tests() {
    info "[catalog-management][HTTP GET][Requête] /items ; affichage des articles pour les tests"
    http GET "${CATALOG_URL}/items" || return 1
    require_equals "200" "$HTTP_STATUS" "[catalog-management][HTTP GET][Réponse] statut HTTP" || return 1
    catalog_response="$HTTP_BODY"

    if [[ -z "$ITEM_FIGURINE" ]]; then
        ITEM_FIGURINE="$(printf '%s' "$HTTP_BODY" |
            jq -er '[.[] | select(.name == "figurine Kamen Rider") | .itemId] | first')" ||
            { error "[catalog-management][HTTP GET] article figurine introuvable"; return 1; }
    fi
    if [[ -z "$ITEM_BOOK" ]]; then
        ITEM_BOOK="$(printf '%s' "$HTTP_BODY" |
            jq -er '[.[] | select(.name == "biographie Michael Mann") | .itemId] | first')" ||
            { error "[catalog-management][HTTP GET] article livre introuvable"; return 1; }
    fi
    [[ "$ITEM_FIGURINE" =~ ^[1-9][0-9]*$ && "$ITEM_BOOK" =~ ^[1-9][0-9]*$ ]] ||
        { error "[catalog-management] identifiants d'articles invalides"; return 1; }

    # Noms réels récupérés dans le corps du GET /items, même si les IDs
    # sont fournis via ITEM_FIGURINE / ITEM_BOOK.
    local figurine_name book_name
    figurine_name="$(printf '%s' "$catalog_response" |
        jq -er --argjson id "$ITEM_FIGURINE" '[.[] | select(.itemId == $id) | .name] | first')" ||
        { error "[catalog-management][HTTP GET] nom de l'article $ITEM_FIGURINE introuvable"; return 1; }
    book_name="$(printf '%s' "$catalog_response" |
        jq -er --argjson id "$ITEM_BOOK" '[.[] | select(.itemId == $id) | .name] | first')" ||
        { error "[catalog-management][HTTP GET] nom de l'article $ITEM_BOOK introuvable"; return 1; }

    info "[catalog-management][HTTP GET][Réponse] article testé : $figurine_name (itemId=$ITEM_FIGURINE)"
    info "[catalog-management][HTTP GET][Réponse] article testé : $book_name (itemId=$ITEM_BOOK)"
}

scenario_1() {
    local before
    step "1. Paiement AUTHORIZED : Order APPROVED, stock réservé"

    info "[catalog-management][HTTP GET][Requête] /items/$ITEM_BOOK ; stock initial"
    before="$(stock_of "$ITEM_BOOK")" || return 1
    info "[catalog-management][HTTP GET][Réponse] itemId=$ITEM_BOOK ; availableQuantity initiale=$before"
    (( before >= 2 )) || { error "Stock insuffisant pour scénario 1 (>= 2 requis)"; return 1; }
    start_checkout "cust-001" "$ITEM_BOOK" 2 "44.00" || return 1

    # Ces en-têtes décrivent le déroulement Eventuate, pas des appels REST.
    step "CreateOrderCommand [Saga/Eventuate → order-placement] — observation Order :"
    wait_order "PENDING" "" || return 1

    step "ReserveStockCommand [Saga/Eventuate → catalog-management] — observation stock/réservation :"
    wait_reserved_details "$ITEM_BOOK" 2 || return 1
    require_stock "$ITEM_BOOK" "$((before - 2))" || return 1

    step "CreatePendingPaymentCommand [Saga/Eventuate → payment-processing] — observation Payment :"
    wait_payment "PENDING" "" || return 1

    step "Webhook PSP simulé [HTTP POST → payment-processing] — test d’idempotence :"
    send_sequential_webhooks "AUTHORIZED" "" || return 1

    step "ApproveOrderCommand [Saga/Eventuate → order-placement] — résultat et contrôles :"
    wait_order "APPROVED" "" || return 1
    wait_payment "AUTHORIZED" "" || return 1
    wait_saga_end "f" "" "AUTHORIZED" || return 1
    require_stock "$ITEM_BOOK" "$((before - 2))" || return 1
    require_reservations "1" || return 1
    require_payment_once || return 1
    require_reply_count zshop_payment_db \
        "com.zshop.contract.paymentprocessing.reply.PaymentAuthorizedReply" SUCCESS 1 || return 1
    require_commands \
        "CreateOrderCommand,ReserveStockCommand,CreatePendingPaymentCommand,ApproveOrderCommand"
}

scenario_2() {
    local before
    step "2. Paiement DECLINED : stock libéré, Order REJECTED"

    info "[catalog-management][HTTP GET][Requête] /items/$ITEM_FIGURINE ; stock initial"
    before="$(stock_of "$ITEM_FIGURINE")" || return 1
    info "[catalog-management][HTTP GET][Réponse] itemId=$ITEM_FIGURINE ; availableQuantity initiale=$before"
    (( before >= 1 )) || { error "Stock insuffisant pour scénario 2"; return 1; }
    start_checkout "cust-002" "$ITEM_FIGURINE" 1 "299.99" || return 1

    step "CreateOrderCommand [Saga/Eventuate → order-placement] — observation Order :"
    wait_order "PENDING" "" || return 1

    step "ReserveStockCommand [Saga/Eventuate → catalog-management] — observation stock/réservation :"
    wait_reserved_details "$ITEM_FIGURINE" 1 || return 1
    require_stock "$ITEM_FIGURINE" "$((before - 1))" || return 1

    step "CreatePendingPaymentCommand [Saga/Eventuate → payment-processing] — observation Payment :"
    wait_payment "PENDING" "" || return 1

    step "Webhook PSP simulé [HTTP POST → payment-processing] — test d’idempotence :"
    send_sequential_webhooks "DECLINED" "CARD_DECLINED" || return 1

    step "ReleaseStockCommand puis RejectOrderCommand [Saga/Eventuate] — résultat et contrôles :"
    wait_order "REJECTED" "CARD_DECLINED" || return 1
    wait_payment "DECLINED" "CARD_DECLINED" || return 1
    wait_saga_end "f" "CARD_DECLINED" "DECLINED" || return 1
    require_stock "$ITEM_FIGURINE" "$before" || return 1
    require_reservations "0" || return 1
    require_payment_once || return 1
    require_reply_count zshop_payment_db \
        "com.zshop.contract.paymentprocessing.reply.PaymentDeclinedReply" SUCCESS 1 || return 1
    require_commands \
        "CreateOrderCommand,ReserveStockCommand,CreatePendingPaymentCommand,ReleaseStockCommand,RejectOrderCommand"
}

scenario_3() {
    local before
    step "3. Échec PSP : compensation Stock + Order"

    info "[catalog-management][HTTP GET][Requête] /items/$ITEM_BOOK ; stock initial"
    before="$(stock_of "$ITEM_BOOK")" || return 1
    info "[catalog-management][HTTP GET][Réponse] itemId=$ITEM_BOOK ; availableQuantity initiale=$before"
    (( before >= 2 )) || { error "Stock insuffisant pour scénario 3 (>= 2 requis)"; return 1; }
    start_checkout "cust-001" "$ITEM_BOOK" 2 "10000.00" || return 1

    step "CreateOrder → ReserveStock → CreatePendingPayment → compensations [Saga/Eventuate]"
    info "[Saga/Eventuate] échec PSP simulé si montant >= 10000 ; états intermédiaires potentiellement trop rapides pour les GET"
    wait_order "REJECTED" "PSP_SESSION_CREATION_FAILED" || return 1
    wait_saga_end "t" "PSP_SESSION_CREATION_FAILED" "" || return 1

    step "Contrôles des participants et de l’outbox :"
    require_stock "$ITEM_BOOK" "$before" || return 1
    require_reservations "0" || return 1
    require_no_payment || return 1
    require_reply_count zshop_payment_db \
        "com.zshop.contract.paymentprocessing.reply.PaymentCreationFailedReply" FAILURE 1 || return 1
    require_commands \
        "CreateOrderCommand,ReserveStockCommand,CreatePendingPaymentCommand,ReleaseStockCommand,RejectOrderCommand"
}

scenario_4() {
    local before quantity
    step "4. INSUFFICIENT_STOCK : compensation Order"

    info "[catalog-management][HTTP GET][Requête] /items/$ITEM_BOOK ; stock initial"
    before="$(stock_of "$ITEM_BOOK")" || return 1
    (( before < 2147483647 )) || { error "Stock au maximum INTEGER : impossible de le dépasser"; return 1; }
    quantity=$((before + 1))
    (( quantity < 5 )) && quantity=5
    info "[catalog-management][HTTP GET][Réponse] itemId=$ITEM_BOOK ; availableQuantity=$before ; quantité demandée=$quantity"
    start_checkout "cust-003" "$ITEM_BOOK" "$quantity" "110.00" || return 1

    step "CreateOrder → ReserveStock (FAILURE) → RejectOrder [Saga/Eventuate]"
    wait_order "REJECTED" "INSUFFICIENT_STOCK" || return 1
    wait_saga_end "t" "INSUFFICIENT_STOCK" "" || return 1

    step "Contrôles des participants et de l’outbox :"
    require_stock "$ITEM_BOOK" "$before" || return 1
    require_reservations "0" || return 1
    require_no_payment || return 1
    require_reply_count zshop_catalog_db \
        "com.zshop.contract.catalogmanagement.reply.StockReservationFailedReply" FAILURE 1 || return 1
    require_commands "CreateOrderCommand,ReserveStockCommand,RejectOrderCommand"
}

scenario_5() {
    step "5. ITEM_NOT_FOUND : compensation Order"

    info "[catalog-management][HTTP GET][Requête] /items/$MISSING_ITEM_ID ; vérifier l’absence de l’article"
    http GET "${CATALOG_URL}/items/${MISSING_ITEM_ID}" || return 1
    require_equals "404" "$HTTP_STATUS" \
        "[catalog-management][HTTP GET][Réponse] itemId=$MISSING_ITEM_ID inexistant ; statut HTTP" || return 1
    start_checkout "cust-004" "$MISSING_ITEM_ID" 1 "22.00" || return 1

    step "CreateOrder → ReserveStock (FAILURE) → RejectOrder [Saga/Eventuate]"
    wait_order "REJECTED" "ITEM_NOT_FOUND" || return 1
    wait_saga_end "t" "ITEM_NOT_FOUND" "" || return 1

    step "Contrôles des participants et de l’outbox :"
    require_reservations "0" || return 1
    require_no_payment || return 1
    require_reply_count zshop_catalog_db \
        "com.zshop.contract.catalogmanagement.reply.StockReservationFailedReply" FAILURE 1 || return 1
    require_commands "CreateOrderCommand,ReserveStockCommand,RejectOrderCommand"
}

show_menu() {
    cat <<'MENU'

================================================================
 ZShop Saga — Tests fonctionnels
================================================================
  1  Payment AUTHORIZED  → Order APPROVED
  2  Payment DECLINED    → restitution stock + Order REJECTED
  3  Échec PSP           → compensation stock + Order
  4  INSUFFICIENT_STOCK  → compensation Order
  5  ITEM_NOT_FOUND      → compensation Order

  Entrée ou all : lancer les cinq scénarios
  1 2 3         : lancer uniquement les scénarios 1, 2 et 3

  [Saga/Eventuate]     = commande asynchrone via outbox / CDC / Kafka
  [service][HTTP ...]  = appel émis par le script (Requête / Réponse)
  [service][SQL]       = état persistant lu dans la base du service
  Valeur « non renseignée » = null, champ absent ou valeur vide.
  Endpoint /payments/{paymentId}/webhook : testé uniquement avec un paymentId existant dans les scénarios 1 et 2
================================================================
MENU
}

main() {
    local selection token number result=0
    local -a requested=()
    local -A seen=()

    show_menu
    if (( $# > 0 )); then
        selection="$*"
        info "Scénarios fournis en arguments : $selection (aucune saisie demandée)"
    else
        read -r -p "Choix [all] : " selection || selection=""
    fi
    selection="${selection:-all}"

    if [[ "${selection,,}" == "all" ]]; then
        requested=(1 2 3 4 5)
    else
        for token in $selection; do
            [[ "$token" =~ ^[1-5]$ ]] ||
                { error "Choix inconnu : $token (attendu : all ou 1..5)"; return 2; }
            if [[ -z "${seen[$token]+x}" ]]; then
                requested+=("$token")
                seen[$token]=1
            fi
        done
    fi
    ((${#requested[@]} > 0)) || { error "Aucun scénario sélectionné"; return 2; }
    info "Scénarios retenus : ${requested[*]}"
   check_items_for_tests || return 2

    for number in "${requested[@]}"; do
        CHECKOUT_ID="" ORDER_ID="" PAYMENT_ID="" RESERVATION_ID=""
        printf '\n================================================================\n'
        if "scenario_$number"; then
            ok "SCÉNARIO $number : RÉUSSI (checkoutId=$CHECKOUT_ID)"
            ((PASS+=1))
        else
            warn "SCÉNARIO $number : ÉCHEC (checkoutId=${CHECKOUT_ID:-non créé})"
            ((FAIL+=1))
            result=1
        fi
    done

    printf '\n================================================================\n'
    printf ' BILAN : %d réussi(s), %d en échec\n' "$PASS" "$FAIL"
    printf ' Les services et containers restent DÉMARRÉS.\n'
    printf '================================================================\n'
    return "$result"
}

main "$@"
