import { createContext, useContext, useState, useEffect, ReactNode } from 'react';
import { Deal } from './mock-data';
import { createOrder as apiCreateOrder, CreateOrderInput } from './api/mutations';
import { getToken, removeToken } from './api/graphql-client';

interface CartItem extends Deal {
  quantity: number;
}

interface User {
  id: string;
  name: string;
  email: string;
}

interface Order {
  id: string;
  items: CartItem[];
  total: number;
  status: 'processing' | 'confirmed' | 'failed';
  createdAt: Date;
}

export interface ShippingInfo {
  recipientName: string;
  phone: string;
  street: string;
  city: string;
  state?: string;
  zipCode: string;
  country: string;
  detailAddress?: string;
}

interface AppContextType {
  user: User | null;
  login: (email: string, password: string) => void;
  logout: () => void;
  signup: (name: string, email: string, password: string) => void;
  cart: CartItem[];
  addToCart: (deal: Deal) => void;
  removeFromCart: (dealId: string) => void;
  clearCart: () => void;
  orders: Order[];
  placeOrder: (items: CartItem[], shippingInfo: ShippingInfo) => Promise<Order>;
}

const AppContext = createContext<AppContextType | undefined>(undefined);

export function AppProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [cart, setCart] = useState<CartItem[]>([]);
  const [orders, setOrders] = useState<Order[]>([]);

  useEffect(() => {
    const token = getToken();
    const savedUser = localStorage.getItem('flashdeal_user');
    if (token && savedUser) {
      setUser(JSON.parse(savedUser));
    }
  }, []);

  const login = (email: string, _password: string) => {
    // TODO: 실제 인증 API 연동 시 JWT 발급 처리
    const mockUser = { id: crypto.randomUUID(), name: email.split('@')[0], email };
    setUser(mockUser);
    localStorage.setItem('flashdeal_user', JSON.stringify(mockUser));
  };

  const logout = () => {
    setUser(null);
    setCart([]);
    removeToken();
    localStorage.removeItem('flashdeal_user');
  };

  const signup = (name: string, email: string, _password: string) => {
    // TODO: 실제 회원가입 API 연동
    const mockUser = { id: crypto.randomUUID(), name, email };
    setUser(mockUser);
    localStorage.setItem('flashdeal_user', JSON.stringify(mockUser));
  };

  const addToCart = (deal: Deal) => {
    setCart(prev => {
      const existing = prev.find(item => item.id === deal.id);
      if (existing) {
        return prev.map(item =>
          item.id === deal.id ? { ...item, quantity: item.quantity + 1 } : item
        );
      }
      return [...prev, { ...deal, quantity: 1 }];
    });
  };

  const removeFromCart = (dealId: string) => {
    setCart(prev => prev.filter(item => item.id !== dealId));
  };

  const clearCart = () => {
    setCart([]);
  };

  const placeOrder = async (items: CartItem[], shippingInfo: ShippingInfo): Promise<Order> => {
    const total = items.reduce((sum, item) => sum + item.price.sale * item.quantity, 0);
    const idempotencyKey = crypto.randomUUID();

    const input: CreateOrderInput = {
      userId: user?.id ?? 'guest',
      items: items.map(item => ({ productId: item.id, quantity: item.quantity })),
      shipping: {
        method: 'Standard',
        recipient: { name: shippingInfo.recipientName, phone: shippingInfo.phone },
        address: {
          street: shippingInfo.street,
          city: shippingInfo.city,
          state: shippingInfo.state,
          zipCode: shippingInfo.zipCode,
          country: shippingInfo.country,
          detailAddress: shippingInfo.detailAddress,
        },
      },
      idempotencyKey,
      discount: 0,
    };

    try {
      const result = await apiCreateOrder(input) as { createOrder: { orderId: string } };
      const order: Order = {
        id: result.createOrder.orderId,
        items,
        total,
        status: 'processing',
        createdAt: new Date(),
      };
      setOrders(prev => [...prev, order]);
      clearCart();
      return order;
    } catch (error) {
      const fallbackOrder: Order = {
        id: idempotencyKey,
        items,
        total,
        status: 'failed',
        createdAt: new Date(),
      };
      setOrders(prev => [...prev, fallbackOrder]);
      throw error;
    }
  };

  return (
    <AppContext.Provider
      value={{
        user,
        login,
        logout,
        signup,
        cart,
        addToCart,
        removeFromCart,
        clearCart,
        orders,
        placeOrder,
      }}
    >
      {children}
    </AppContext.Provider>
  );
}

export function useApp() {
  const context = useContext(AppContext);
  if (!context) {
    throw new Error('useApp must be used within AppProvider');
  }
  return context;
}
