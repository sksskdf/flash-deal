import { useState, useEffect } from 'react';
import { fetchProducts, fetchProduct, fetchInventoryByProduct, fetchOrdersByUser } from './queries';
import { Deal, DealStatus, mockDeals } from '../mock-data';

// 백엔드 Product → 프론트엔드 Deal 변환
function mapProductToDeal(p: any): Deal {
  const imageSpec = p.specs?.find((s: any) => s.key === 'imageUrl');
  const statusMap: Record<string, DealStatus> = {
    UPCOMING: 'upcoming',
    ACTIVE: 'active',
    SOLDOUT: 'soldout',
    ENDED: 'ended',
  };
  return {
    id: p.productId,
    title: p.title,
    subtitle: p.description ?? undefined,
    image: imageSpec?.value ?? 'https://images.unsplash.com/photo-1505740420928-5e560c06d30e?w=800&q=80',
    price: {
      original: p.price.original,
      sale: p.price.sale,
      rate: p.price.discountRate ?? Math.round((1 - p.price.sale / p.price.original) * 100),
    },
    status: statusMap[p.status] ?? 'active',
    startsAt: new Date(p.schedule.startsAt),
    endsAt: new Date(p.schedule.endsAt),
    inventoryLevel: 'mid',
    category: p.category ?? '기타',
    description: p.description ?? undefined,
    specs: p.specs?.map((s: any) => `${s.key}: ${s.value}`) ?? [],
  };
}

export function useProducts(status?: DealStatus | 'all', category?: string) {
  const [deals, setDeals] = useState<Deal[]>(mockDeals);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<Error | null>(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);

    const gqlStatus = status && status !== 'all' ? status.toUpperCase() : undefined;
    const gqlCategory = category && category !== 'All' ? category : undefined;

    fetchProducts({ status: gqlStatus, category: gqlCategory })
      .then((data: any) => {
        if (!cancelled && data.products?.length > 0) {
          setDeals(data.products.map(mapProductToDeal));
        }
      })
      .catch((err: Error) => {
        if (!cancelled) {
          setError(err);
          // API 실패 시 mock data 유지
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => { cancelled = true; };
  }, [status, category]);

  return { deals, loading, error };
}

export function useProduct(id: string) {
  const [deal, setDeal] = useState<Deal | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<Error | null>(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);

    fetchProduct(id)
      .then((data: any) => {
        if (!cancelled && data.product) {
          setDeal(mapProductToDeal(data.product));
        }
      })
      .catch((err: Error) => {
        if (!cancelled) {
          setError(err);
          // fallback to mock
          const { mockDeals } = require('../mock-data');
          const found = mockDeals.find((d: Deal) => d.id === id);
          if (found) setDeal(found);
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => { cancelled = true; };
  }, [id]);

  return { deal, loading, error };
}

export function useInventory(productId: string) {
  const [available, setAvailable] = useState<number | null>(null);
  const [isLowStock, setIsLowStock] = useState(false);
  const [isOutOfStock, setIsOutOfStock] = useState(false);

  useEffect(() => {
    if (!productId) return;
    let cancelled = false;

    fetchInventoryByProduct(productId)
      .then((data: any) => {
        if (!cancelled && data.inventoryByProduct) {
          const inv = data.inventoryByProduct;
          setAvailable(inv.stock.available);
          setIsLowStock(inv.isLowStock);
          setIsOutOfStock(inv.isOutOfStock);
        }
      })
      .catch(() => { /* API 미연결 시 무시 */ });

    return () => { cancelled = true; };
  }, [productId]);

  return { available, isLowStock, isOutOfStock };
}

export function useOrders(userId?: string) {
  const [orders, setOrders] = useState<any[]>([]);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!userId) return;
    let cancelled = false;
    setLoading(true);

    fetchOrdersByUser(userId)
      .then((data: any) => {
        if (!cancelled && data.ordersByUser) {
          setOrders(data.ordersByUser);
        }
      })
      .catch(() => { /* fallback to local state */ })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => { cancelled = true; };
  }, [userId]);

  return { orders, loading };
}
