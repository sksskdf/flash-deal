import { gqlClient } from './graphql-client';

// === 상품 쿼리 ===

export const GET_PRODUCTS = `
  query GetProducts($status: DealStatus, $category: String) {
    products(status: $status, category: $category) {
      productId
      title
      description
      category
      status
      price {
        original
        sale
        discountRate
        currency
      }
      schedule {
        startsAt
        endsAt
      }
      specs {
        key
        value
      }
    }
  }
`;

export const GET_PRODUCT = `
  query GetProduct($id: ID!) {
    product(id: $id) {
      productId
      title
      description
      category
      status
      price {
        original
        sale
        discountRate
        currency
      }
      schedule {
        startsAt
        endsAt
      }
      specs {
        key
        value
      }
    }
  }
`;

export const GET_INVENTORY_BY_PRODUCT = `
  query GetInventoryByProduct($productId: ID!) {
    inventoryByProduct(productId: $productId) {
      inventoryId
      productId
      stock {
        total
        reserved
        available
        sold
      }
      isLowStock
      isOutOfStock
    }
  }
`;

export const GET_ORDERS_BY_USER = `
  query GetOrdersByUser($userId: ID!) {
    ordersByUser(userId: $userId) {
      orderId
      userId
      status
      createdAt
      pricing {
        subtotal
        shipping
        discount
        total
        currency
      }
      items {
        productId
        snapshot {
          title
          image
          price {
            original
            sale
            discountRate
            currency
          }
        }
        quantity
        status
      }
    }
  }
`;

export const GET_ORDER = `
  query GetOrder($id: ID!) {
    order(id: $id) {
      orderId
      userId
      status
      createdAt
      pricing {
        subtotal
        shipping
        discount
        total
        currency
      }
      shipping {
        method
        recipient {
          name
          phone
        }
        address {
          street
          city
          state
          zipCode
          country
          detailAddress
        }
      }
      payment {
        method
        status
        transactionId
      }
      items {
        productId
        snapshot {
          title
          image
          price {
            original
            sale
            discountRate
            currency
          }
        }
        quantity
        status
      }
    }
  }
`;

// === 쿼리 실행 함수 ===

export async function fetchProducts(variables?: { status?: string; category?: string }) {
  return gqlClient.request(GET_PRODUCTS, variables);
}

export async function fetchProduct(id: string) {
  return gqlClient.request(GET_PRODUCT, { id });
}

export async function fetchInventoryByProduct(productId: string) {
  return gqlClient.request(GET_INVENTORY_BY_PRODUCT, { productId });
}

export async function fetchOrdersByUser(userId: string) {
  return gqlClient.request(GET_ORDERS_BY_USER, { userId });
}

export async function fetchOrder(id: string) {
  return gqlClient.request(GET_ORDER, { id });
}
