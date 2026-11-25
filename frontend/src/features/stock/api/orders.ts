import { apiDelete, apiGet, apiPost } from "./httpClient";
import { subscribeTopic } from "./socketClient";

export type OrderSide = "BUY" | "SELL";
export type OrderType = "MARKET" | "LIMIT";
export type OrderCreateStatus = "ACCEPTED" | "PENDING";
export type OrderResultStatus = "FILLED" | "REJECTED";
export type OrderRejectReason = "INSUFFICIENT_BALANCE" | "INSUFFICIENT_HOLDING" | "MARKET_DATA_UNAVAILABLE";

export const ORDER_REJECT_MESSAGES: Record<OrderRejectReason, string> = {
    INSUFFICIENT_BALANCE: "잔액이 부족해요.",
    INSUFFICIENT_HOLDING: "보유 수량이 부족해요.",
    MARKET_DATA_UNAVAILABLE: "현재가를 조회할 수 없어요. 잠시 후 다시 시도해주세요.",
};

// 예약(PENDING)으로 접수된 주문의 orderId만 모아둔다. `/user/queue/orders`로 오는 체결 결과 이벤트엔
// 주문 유형 정보가 없어서, 시장가 즉시체결(폼이 로컬로 처리)과 지정가 예약 체결(전역 알림 필요)을
// 구분할 다른 방법이 없다 — 이 Set에 있으면 예약 건, 없으면 즉시체결 건으로 간주한다.
const trackedPendingOrderIds = new Set<string>();

/** 예약 주문 체결/거부 전역 알림(`PendingOrderFillNotifier`)이 이벤트 소비 시 호출한다.
 * 추적 중이었으면 제거하고 true, 즉시체결 등 추적 대상이 아니었으면 false를 반환한다. */
export function consumeTrackedPendingOrder(orderId: string): boolean {
    return trackedPendingOrderIds.delete(orderId);
}

interface OrderCreateResponseDto {
    orderId: string;
    status: string;
}

export interface OrderCreateResult {
    orderId: string;
    status: OrderCreateStatus;
}

export interface OrderResultEvent {
    orderId: string;
    stockId: number;
    side: OrderSide;
    quantity: number;
    status: OrderResultStatus;
    executedPrice?: number;
    executedAt?: string;
    reason?: OrderRejectReason;
}

interface PlaceOrderOptions {
    orderType?: OrderType;
    limitPrice?: number;
}

/**
 * 매수/매도 주문을 접수한다. 시장가는 `status: "ACCEPTED"`(체결 대기, 체결 결과는 `/user/queue/orders`로 옴),
 * 지정가는 `status: "PENDING"`(접수만 되고 즉시 체결 이벤트 없음 — 가격 도달 시에만 `/user/queue/orders`로 옴).
 */
export async function placeOrder(
    stockId: number,
    side: OrderSide,
    quantity: number,
    options?: PlaceOrderOptions,
): Promise<OrderCreateResult> {
    const orderId = crypto.randomUUID();
    const data = await apiPost<OrderCreateResponseDto>("/api/v1/orders", {
        orderId,
        stockId,
        side,
        quantity,
        orderType: options?.orderType,
        limitPrice: options?.limitPrice,
    });
    if (data.status === "PENDING") trackedPendingOrderIds.add(data.orderId);
    return { orderId: data.orderId, status: data.status as OrderCreateStatus };
}

/** 내 주문 체결 결과를 구독한다. `orderId`가 지정되면 해당 주문 결과만 콜백을 호출한다. */
export function subscribeOrderResults(onMessage: (event: OrderResultEvent) => void): () => void {
    return subscribeTopic<OrderResultEvent>("/user/queue/orders", onMessage);
}

/**
 * 자산 현황(주문가능금액 등) 변동 알림을 구독한다. 페이로드 스펙이 아직 확정되지 않아
 * 값을 파싱하지 않고, 수신 시 재조회하라는 트리거로만 쓴다.
 */
export function subscribePortfolioUpdates(onUpdate: () => void): () => void {
    return subscribeTopic<unknown>("/user/queue/portfolio", () => onUpdate());
}

export interface PendingOrder {
    orderId: string;
    stockId: number;
    side: OrderSide;
    quantity: number;
    limitPrice: number;
    createdAt: string;
    expiresAt: string;
}

interface PendingOrderDto {
    orderId: string;
    stockId: number;
    side: OrderSide;
    orderType: OrderType;
    quantity: number;
    limitPrice: number;
    createdAt: string;
    expiresAt: string;
}

/** 내 미체결 예약(PENDING) 주문 목록을 최신순으로 조회한다. `orderType`은 항상 `LIMIT`이라 응답에서 뺀다. */
export async function getPendingOrders(): Promise<PendingOrder[]> {
    const data = await apiGet<PendingOrderDto[]>("/api/v1/orders/pending");
    const orders = data.map((dto) => ({
        orderId: dto.orderId,
        stockId: dto.stockId,
        side: dto.side,
        quantity: dto.quantity,
        limitPrice: dto.limitPrice,
        createdAt: dto.createdAt,
        expiresAt: dto.expiresAt,
    }));
    // 새로고침 직후처럼 이번 세션에서 접수하지 않은(=placeOrder를 안 거친) 기존 예약도 추적 대상에
    // 포함시켜, 그 주문이 나중에 체결/거부될 때 전역 알림이 뜨게 한다.
    orders.forEach((order) => trackedPendingOrderIds.add(order.orderId));
    return orders;
}

/** 예약(PENDING) 주문을 취소한다. 멱등이라 이미 취소된 주문에 다시 호출해도 에러가 아니다. */
export function cancelOrder(orderId: string): Promise<void> {
    trackedPendingOrderIds.delete(orderId);
    return apiDelete(`/api/v1/orders/${orderId}`);
}
