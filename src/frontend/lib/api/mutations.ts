import { gqlClient } from './graphql-client';

export const CREATE_ORDER = `
  mutation CreateOrder($input: CreateOrderInput!) {
    createOrder(input: $input) {
      orderId
      status
      pricing {
        subtotal
        shipping
        discount
        total
        currency
      }
      createdAt
    }
  }
`;

export const CANCEL_ORDER = `
  mutation CancelOrder($id: ID!, $reason: String) {
    cancelOrder(id: $id, reason: $reason) {
      orderId
      status
    }
  }
`;

export const COMPLETE_PAYMENT = `
  mutation CompletePayment($id: ID!, $transactionId: String!) {
    completePayment(id: $id, transactionId: $transactionId) {
      orderId
      status
      payment {
        method
        status
        transactionId
      }
    }
  }
`;

// === 뮤테이션 실행 함수 ===

export interface CreateOrderInput {
  userId: string;
  items: Array<{ productId: string; quantity: number }>;
  shipping: {
    method: string;
    recipient: { name: string; phone: string };
    address: {
      street: string;
      city: string;
      state?: string;
      zipCode: string;
      country: string;
      detailAddress?: string;
    };
    instructions?: string;
  };
  idempotencyKey: string;
  discount?: number;
}

export async function createOrder(input: CreateOrderInput) {
  return gqlClient.request(CREATE_ORDER, { input });
}

export async function cancelOrder(id: string, reason?: string) {
  return gqlClient.request(CANCEL_ORDER, { id, reason });
}

export async function completePayment(id: string, transactionId: string) {
  return gqlClient.request(COMPLETE_PAYMENT, { id, transactionId });
}
